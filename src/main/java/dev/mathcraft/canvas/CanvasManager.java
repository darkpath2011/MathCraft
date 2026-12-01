package dev.mathcraft.canvas;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * CanvasManager owns figure identity, per-player limits, selection, and a
 * 20-step undo stack. It does not place blocks. The renderer does that, then
 * calls back here only to register or forget the figure. Reservations exist
 * so two async plots cannot both pass the limit check before either commits.
 */
public final class CanvasManager {
    private final Map<UUID, Figure> byId = new LinkedHashMap<>();
    private final Map<Integer, Figure> byNumber = new LinkedHashMap<>();
    private final Map<UUID, Integer> selected = new LinkedHashMap<>();
    private final Map<UUID, int[]> reserved = new LinkedHashMap<>();
    private final Map<UUID, Deque<Edit>> undo = new LinkedHashMap<>();
    private final Map<UUID, Deque<Edit>> redo = new LinkedHashMap<>();
    private int nextNumber = 1;
    private int undoLimit = 20;

    /** Remember how many undo steps to keep. Called again on reload. */
    public void undoLimit(int undoLimit) {
        this.undoLimit = Math.max(1, undoLimit);
    }

    /** Next public id. Storage sets this from the save file so ids do not restart at 1. */
    public void nextNumber(int nextNumber) {
        this.nextNumber = Math.max(this.nextNumber, nextNumber);
    }

    public int nextNumber() {
        return nextNumber;
    }

    /**
     * Hold a slot of the curve or surface cap. Returns false when the player
     * is already at the limit, including slots held by plots still sampling.
     */
    public boolean tryReserve(UUID owner, boolean surface, int maxCurves, int maxSurfaces) {
        int[] slots = reserved.computeIfAbsent(owner, ignored -> new int[2]);
        int used = count(owner, surface) + (surface ? slots[1] : slots[0]);
        int max = surface ? maxSurfaces : maxCurves;
        if (used >= max) {
            return false;
        }
        slots[surface ? 1 : 0]++;
        return true;
    }

    /** Release a slot reserved by {@link #tryReserve}. Safe to call once after success or failure. */
    public void cancelReserve(UUID owner, boolean surface) {
        int[] slots = reserved.get(owner);
        if (slots == null) {
            return;
        }
        int index = surface ? 1 : 0;
        if (slots[index] > 0) {
            slots[index]--;
        }
    }

    /** Insert a new figure and select it. The number is assigned here and never reused by new figures. */
    public void add(Figure figure) {
        byId.put(figure.id(), figure);
        byNumber.put(figure.number(), figure);
        selected.put(figure.owner(), figure.number());
        nextNumber = Math.max(nextNumber, figure.number() + 1);
    }

    /** Allocate a figure shell with a fresh public number. It is not visible until {@link #add}. */
    public Figure create(UUID owner, String ownerName, Recipe recipe) {
        return new Figure(UUID.randomUUID(), nextNumber++, owner, ownerName, recipe);
    }

    /** Drop a figure from the indexes. Block restoration is the renderer's job and happens first. */
    public void forget(Figure figure) {
        byId.remove(figure.id());
        byNumber.remove(figure.number());
        Integer current = selected.get(figure.owner());
        if (current != null && current == figure.number()) {
            selected.remove(figure.owner());
        }
    }

    public Figure byId(UUID id) {
        return byId.get(id);
    }

    public Figure byNumber(int number) {
        return byNumber.get(number);
    }

    public Figure selected(UUID owner) {
        Integer number = selected.get(owner);
        return number == null ? null : byNumber.get(number);
    }

    public void select(UUID owner, int number) {
        selected.put(owner, number);
    }

    public List<Figure> all() {
        return List.copyOf(byId.values());
    }

    /** Figures owned by one player, in creation order. */
    public List<Figure> owned(UUID owner) {
        List<Figure> list = new ArrayList<>();
        for (Figure figure : byId.values()) {
            if (figure.owner().equals(owner)) {
                list.add(figure);
            }
        }
        return list;
    }

    public int count(UUID owner, boolean surface) {
        int count = 0;
        for (Figure figure : owned(owner)) {
            boolean isSurface = figure.recipe().kind == Recipe.Kind.SURFACE || figure.recipe().kind == Recipe.Kind.SOLID;
            if (isSurface == surface) {
                count++;
            }
        }
        return count;
    }

    /** Record a newly created figure so undo can delete that exact id. */
    public void pushCreate(Figure figure) {
        push(figure.owner(), new Edit.Created(figure.copy()));
    }

    /** Record a figure that is about to be deleted so undo can rebuild it. */
    public void pushRemove(Figure figure) {
        push(figure.owner(), new Edit.Removed(figure.copy()));
    }

    /**
     * Pop the latest edit for this player. The caller erases a created figure
     * or rebuilds a removed snapshot, then may {@link #pushRedo}.
     */
    public Edit pollUndo(UUID owner) {
        Deque<Edit> stack = undo.get(owner);
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        return stack.removeLast();
    }

    public Edit pollRedo(UUID owner) {
        Deque<Edit> stack = redo.get(owner);
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        return stack.removeLast();
    }

    public void pushRedo(UUID owner, Edit edit) {
        Deque<Edit> stack = redo.computeIfAbsent(owner, ignored -> new ArrayDeque<>());
        stack.addLast(edit);
        while (stack.size() > undoLimit) {
            stack.removeFirst();
        }
    }

    /** Put an edit back on the undo stack. Redo passes false so it does not wipe the rest of the redo list. */
    public void pushUndo(UUID owner, Edit edit, boolean clearRedo) {
        Deque<Edit> stack = undo.computeIfAbsent(owner, ignored -> new ArrayDeque<>());
        stack.addLast(edit);
        while (stack.size() > undoLimit) {
            stack.removeFirst();
        }
        if (clearRedo) {
            redo.remove(owner);
        }
    }

    private void push(UUID owner, Edit edit) {
        pushUndo(owner, edit, true);
    }

    /** An undoable change. The snapshot is detached from the live maps. */
    public sealed interface Edit permits Edit.Created, Edit.Removed {
        /** A figure that was added. Undo deletes the live figure with this id. */
        record Created(Figure snapshot) implements Edit {
        }

        /** A figure that was removed. Undo rebuilds this snapshot. */
        record Removed(Figure snapshot) implements Edit {
        }
    }
}
