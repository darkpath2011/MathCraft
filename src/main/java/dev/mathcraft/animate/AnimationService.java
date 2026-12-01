package dev.mathcraft.animate;

import dev.mathcraft.MathCraftPlugin;
import dev.mathcraft.canvas.Figure;
import dev.mathcraft.canvas.Recipe;
import dev.mathcraft.command.Texts;
import dev.mathcraft.expression.Evaluator;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * AnimationService walks a parameter from one value to another and asks the
 * plotter to resample. Block figures are diffed by the renderer, so the player
 * sees concrete appear and disappear instead of a particle rewrite. A frame
 * does not advance while the previous frame still has blocks queued, which
 * keeps two generations from painting the same cell.
 */
public final class AnimationService {
    private final MathCraftPlugin plugin;
    private final Map<UUID, Track> tracks = new LinkedHashMap<>();

    /** Bind the plugin. Tracks are created later by /math param and experiments. */
    public AnimationService(MathCraftPlugin plugin) {
        this.plugin = plugin;
    }

    /**
     * Play {@code name} from {@code from} to {@code to}. Curves that were
     * particles are switched to blocks first, because this command is the
     * block animation the classroom demo uses. The first frame is drawn now.
     */
    public void play(Player player, String name, double from, double to, double step) {
        if (name.length() != 1 || "abcdhk".indexOf(name.charAt(0)) < 0) {
            Texts.error(player, "参数只能是 a b c d h k");
            return;
        }
        if (!(step > 0) || from == to) {
            Texts.error(player, "步长要大于 0，而且起点和终点不能相同");
            return;
        }
        List<Figure> figures = plugin.plots().using(player, name);
        if (figures.isEmpty()) {
            Texts.error(player, "没有包含参数 " + name + " 的图像");
            return;
        }
        List<UUID> ids = new ArrayList<>();
        for (Figure figure : figures) {
            if (figure.recipe().mode == Recipe.Mode.PARTICLE) {
                figure.recipe().mode = Recipe.Mode.BLOCK;
            }
            ids.add(figure.id());
        }
        double speed = 1;
        var pref = plugin.prefs().get(player.getUniqueId());
        if (pref.speed != null) {
            speed = pref.speed;
        }
        Track track = new Track(player.getUniqueId(), ids, name, from, to, step > 0 && to < from ? -step : step, from, speed);
        tracks.put(player.getUniqueId(), track);
        apply(track);
        Texts.info(player, "方块动画 " + name + "：" + Evaluator.format(from) + " → " + Evaluator.format(to)
                + "。/math animate stop 停止");
    }

    public void stop(Player player) {
        if (tracks.remove(player.getUniqueId()) == null) {
            Texts.info(player, "没有正在播放的动画");
            return;
        }
        Texts.info(player, "动画已停在当前这一帧");
    }

    public void pause(Player player, boolean paused) {
        Track track = tracks.get(player.getUniqueId());
        if (track == null) {
            Texts.info(player, "没有正在播放的动画");
            return;
        }
        track.paused = paused;
        Texts.info(player, paused ? "动画已暂停" : "动画继续");
    }

    public void speed(Player player, double speed) {
        double clamped = Math.max(0.1, Math.min(10, speed));
        plugin.prefs().get(player.getUniqueId()).speed = clamped;
        Track track = tracks.get(player.getUniqueId());
        if (track != null) {
            track.speed = clamped;
        }
        Texts.info(player, "动画速度 " + Evaluator.format(clamped) + " 倍");
    }

    public void stopAll() {
        tracks.clear();
    }

    /** Advance every running track whose block queue has drained. */
    public void tick() {
        Iterator<Map.Entry<UUID, Track>> iterator = tracks.entrySet().iterator();
        while (iterator.hasNext()) {
            Track track = iterator.next().getValue();
            if (track.paused || busy(track)) {
                continue;
            }
            track.accumulator += track.speed;
            if (track.accumulator < plugin.config().blockAnimationTicks()) {
                continue;
            }
            track.accumulator = 0;
            boolean forward = track.step > 0;
            track.value += track.step;
            if ((forward && track.value >= track.to) || (!forward && track.value <= track.to)) {
                track.value = track.to;
                apply(track);
                iterator.remove();
                Player player = plugin.getServer().getPlayer(track.player);
                if (player != null) {
                    Texts.info(player, "方块动画结束，停在 " + track.name + " = " + Evaluator.format(track.value));
                }
                plugin.storage().markDirty();
                continue;
            }
            apply(track);
        }
    }

    private void apply(Track track) {
        for (UUID id : track.figures) {
            Figure figure = plugin.canvas().byId(id);
            if (figure == null) {
                continue;
            }
            figure.params().put(track.name, track.value);
            String info = plugin.plots().resample(figure);
            plugin.render().retarget(figure, info, false);
        }
    }

    private boolean busy(Track track) {
        for (UUID id : track.figures) {
            Figure figure = plugin.canvas().byId(id);
            if (figure != null && plugin.render().busy(figure)) {
                return true;
            }
        }
        return false;
    }

    private static final class Track {
        private final UUID player;
        private final List<UUID> figures;
        private final String name;
        private final double from;
        private final double to;
        private final double step;
        private double value;
        private double speed;
        private double accumulator;
        private boolean paused;

        private Track(UUID player, List<UUID> figures, String name, double from, double to, double step, double value, double speed) {
            this.player = player;
            this.figures = figures;
            this.name = name;
            this.from = from;
            this.to = to;
            this.step = step;
            this.value = value;
            this.speed = speed;
        }
    }
}
