package dev.mathcraft.canvas;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * BlockLedger is the shared claim map for every figure's blocks. The first
 * figure to touch a cell stores the true pre-plugin block. Later figures may
 * repaint that cell, but they must not replace the saved original, or a delete
 * would restore MathCraft's own concrete and leave an orphan. All calls are
 * made on the server thread; the map is not synchronized.
 */
public final class BlockLedger {
    private final Map<String, Cell> cells = new LinkedHashMap<>();

    /**
     * One world cell. {@code paints} keeps insertion order and the last entry
     * is the material currently shown, so releasing a figure reveals the
     * previous figure instead of the original ground.
     */
    public static final class Cell {
        public final String world;
        public final int x;
        public final int y;
        public final int z;
        public final String original;
        public final LinkedHashMap<UUID, String> paints = new LinkedHashMap<>();

        Cell(String world, int x, int y, int z, String original) {
            this.world = world;
            this.x = x;
            this.y = y;
            this.z = z;
            this.original = original;
        }
    }

    /**
     * Claim {@code (x,y,z)} for {@code figure}. Returns the material the world
     * should display, which is {@code material}. The original is taken from
     * the first claim only.
     */
    public String paint(String world, int x, int y, int z, UUID figure, String original, String material) {
        Cell cell = cells.computeIfAbsent(key(world, x, y, z), ignored -> new Cell(world, x, y, z, original));
        cell.paints.remove(figure);
        cell.paints.put(figure, material);
        return material;
    }

    /**
     * Drop {@code figure}'s claim. Returns the block data the world should show
     * next, or null when this plugin never claimed the cell.
     */
    public String release(String world, int x, int y, int z, UUID figure) {
        String id = key(world, x, y, z);
        Cell cell = cells.get(id);
        if (cell == null) {
            return null;
        }
        cell.paints.remove(figure);
        if (cell.paints.isEmpty()) {
            cells.remove(id);
            return cell.original;
        }
        String last = cell.original;
        for (String material : cell.paints.values()) {
            last = material;
        }
        return last;
    }

    /** Saved original for a cell, or null when MathCraft has not claimed it. */
    public String original(String world, int x, int y, int z) {
        Cell cell = cells.get(key(world, x, y, z));
        return cell == null ? null : cell.original;
    }

    /** Whether any figure currently claims this cell. Break protection uses this. */
    public boolean claimed(String world, int x, int y, int z) {
        Cell cell = cells.get(key(world, x, y, z));
        return cell != null && !cell.paints.isEmpty();
    }

    /** Live claims, in insertion order. Storage walks this when saving. */
    public Map<String, Cell> cells() {
        return cells;
    }

    private static String key(String world, int x, int y, int z) {
        return world + "|" + x + "|" + y + "|" + z;
    }
}
