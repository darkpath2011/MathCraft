package dev.mathcraft.canvas;

/**
 * Recipe is the player-facing description of one figure: what to sample and
 * how to draw it. Plotting code fills it before the figure is placed. Later
 * edits change fields such as mode or step and then resample in place.
 */
public final class Recipe {
    /** Which sampler builds the math points. */
    public enum Kind {
        CURVE, SURFACE, PARAMETRIC, POLAR, IMPLICIT, FIELD, SOLID, POINT, ANNOTATION
    }

    /** How the curve itself is drawn. Axes and ticks are blocks in every mode. */
    public enum Mode {
        PARTICLE, BLOCK, GLOW;

        /** Parse a player word, or null when it is not a mode name. */
        public static Mode parse(String text) {
            if (text == null) {
                return null;
            }
            return switch (text.toLowerCase()) {
                case "particle", "particles", "粒子" -> PARTICLE;
                case "block", "blocks", "方块" -> BLOCK;
                case "glow", "发光" -> GLOW;
                default -> null;
            };
        }
    }

    public Kind kind = Kind.CURVE;
    public String expression = "";
    public String second = "";
    public String third = "";
    public double radius = 8;
    public double step = 0.25;
    public double tMin = 0;
    public double tMax = Math.TAU;
    public boolean grid;
    public boolean axes = true;
    public boolean flat;
    public boolean wall = true;
    public boolean markRoots;
    public boolean markVertex = true;
    public Double fillFrom;
    public Double fillTo;
    public String colorName = "red";
    public int rgb = 0xEB4646;
    public Mode mode = Mode.BLOCK;
    public String around = "y";
    public Double originX;
    public Double originY;
    public Double originZ;
    public Double windowMinX;
    public Double windowMaxX;
    public Double windowMinY;
    public Double windowMaxY;
    /** Preferred blocks per math unit. The framer never exceeds this, and may shrink it. */
    public double maxScale = 2;

    /** Copy the fields that resampling must keep. The copy does not share windows by accident. */
    public Recipe copy() {
        Recipe copy = new Recipe();
        copy.kind = kind;
        copy.expression = expression;
        copy.second = second;
        copy.third = third;
        copy.radius = radius;
        copy.step = step;
        copy.tMin = tMin;
        copy.tMax = tMax;
        copy.grid = grid;
        copy.axes = axes;
        copy.flat = flat;
        copy.wall = wall;
        copy.markRoots = markRoots;
        copy.markVertex = markVertex;
        copy.fillFrom = fillFrom;
        copy.fillTo = fillTo;
        copy.colorName = colorName;
        copy.rgb = rgb;
        copy.mode = mode;
        copy.around = around;
        copy.originX = originX;
        copy.originY = originY;
        copy.originZ = originZ;
        copy.windowMinX = windowMinX;
        copy.windowMaxX = windowMaxX;
        copy.windowMinY = windowMinY;
        copy.windowMaxY = windowMaxY;
        copy.maxScale = maxScale;
        return copy;
    }
}
