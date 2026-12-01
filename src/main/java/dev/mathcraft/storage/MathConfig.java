package dev.mathcraft.storage;

import dev.mathcraft.canvas.Recipe;
import dev.mathcraft.geom.ViewLimits;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;

/**
 * MathConfig is one immutable snapshot of config.yml. Reload replaces the
 * plugin's reference; long-running tasks read it again each tick so the new
 * budgets apply without restarting the scheduler. Missing keys fall back to
 * the medium profile so a partial file still boots.
 */
public final class MathConfig {
    private final int particlesPerTick;
    private final int blocksPerTick;
    private final int maxSamples;
    private final int maxCurves;
    private final int maxSurfaces;
    private final int animationPeriod;
    private final int blockAnimationTicks;
    private final int maxExpressionLength;
    private final int undoHistory;
    private final int particleRefreshTicks;
    private final boolean persist;
    private final boolean boardProtect;
    private final double defaultRadius;
    private final double defaultStep;
    private final String defaultColor;
    private final Recipe.Mode defaultMode;
    private final ViewLimits view;

    private MathConfig(int particlesPerTick, int blocksPerTick, int maxSamples, int maxCurves, int maxSurfaces,
                       int animationPeriod, int blockAnimationTicks, int maxExpressionLength, int undoHistory,
                       int particleRefreshTicks, boolean persist, boolean boardProtect, double defaultRadius,
                       double defaultStep, String defaultColor, Recipe.Mode defaultMode, ViewLimits view) {
        this.particlesPerTick = particlesPerTick;
        this.blocksPerTick = blocksPerTick;
        this.maxSamples = maxSamples;
        this.maxCurves = maxCurves;
        this.maxSurfaces = maxSurfaces;
        this.animationPeriod = animationPeriod;
        this.blockAnimationTicks = blockAnimationTicks;
        this.maxExpressionLength = maxExpressionLength;
        this.undoHistory = undoHistory;
        this.particleRefreshTicks = particleRefreshTicks;
        this.persist = persist;
        this.boardProtect = boardProtect;
        this.defaultRadius = defaultRadius;
        this.defaultStep = defaultStep;
        this.defaultColor = defaultColor;
        this.defaultMode = defaultMode;
        this.view = view;
    }

    /** Read a Bukkit config. An unknown performance name falls back to medium. */
    public static MathConfig from(FileConfiguration config) {
        String performance = config.getString("performance", "medium");
        ConfigurationSection profiles = config.getConfigurationSection("profiles");
        ConfigurationSection chosen = profiles == null ? null : profiles.getConfigurationSection(performance);
        if (chosen == null && profiles != null) {
            chosen = profiles.getConfigurationSection("medium");
        }
        int particles = chosen == null ? 800 : chosen.getInt("particles-per-tick", 800);
        int blocks = chosen == null ? 100 : chosen.getInt("blocks-per-tick", 100);
        int samples = chosen == null ? 5000 : chosen.getInt("max-samples", 5000);
        int curves = chosen == null ? 10 : chosen.getInt("max-curves", 10);
        int surfaces = chosen == null ? 3 : chosen.getInt("max-surfaces", 3);
        int period = chosen == null ? 1 : chosen.getInt("animation-period-ticks", 1);
        Recipe.Mode mode = Recipe.Mode.parse(config.getString("default-mode", "block"));
        if (mode == null) {
            mode = Recipe.Mode.BLOCK;
        }
        ViewLimits view = ViewLimits.of(
                config.getDouble("view.horizontal-half-angle", 30),
                config.getDouble("view.vertical-half-angle", 20),
                config.getDouble("view.max-distance", 48),
                config.getDouble("view.min-distance", 4));
        return new MathConfig(particles, blocks, samples, curves, surfaces, period,
                Math.max(1, config.getInt("block-animation-ticks", 4)),
                config.getInt("max-expression-length", 200),
                config.getInt("undo-history", 20),
                Math.max(1, config.getInt("particle-refresh-ticks", 5)),
                config.getBoolean("persist-figures", true),
                config.getBoolean("board-protect", true),
                config.getDouble("default-radius", 8),
                config.getDouble("default-step", 0.25),
                config.getString("default-color", "red"),
                mode,
                view);
    }

    public int particlesPerTick() {
        return particlesPerTick;
    }

    public int blocksPerTick() {
        return blocksPerTick;
    }

    public int maxSamples() {
        return maxSamples;
    }

    public int maxCurves() {
        return maxCurves;
    }

    public int maxSurfaces() {
        return maxSurfaces;
    }

    public int animationPeriod() {
        return animationPeriod;
    }

    public int blockAnimationTicks() {
        return blockAnimationTicks;
    }

    public int maxExpressionLength() {
        return maxExpressionLength;
    }

    public int undoHistory() {
        return undoHistory;
    }

    public int particleRefreshTicks() {
        return particleRefreshTicks;
    }

    public boolean persist() {
        return persist;
    }

    public boolean boardProtect() {
        return boardProtect;
    }

    public double defaultRadius() {
        return defaultRadius;
    }

    public double defaultStep() {
        return defaultStep;
    }

    public String defaultColor() {
        return defaultColor;
    }

    public Recipe.Mode defaultMode() {
        return defaultMode;
    }

    public ViewLimits view() {
        return view;
    }
}
