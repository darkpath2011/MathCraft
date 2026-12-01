package dev.mathcraft.geom;

/**
 * Sample is one math-space point before it is placed in the world. Role selects
 * the color and whether the point becomes a label instead of a particle or block.
 * Coordinates are math units, not blocks; the figure scale is applied later.
 */
public record Sample(double x, double y, double z, Role role, String label) {
    /**
     * Sample with an empty label. Curve, fill, grid, and axis points use this
     * factory; only {@link Role#LABEL} needs text.
     */
    public static Sample of(double x, double y, double z, Role role) {
        return new Sample(x, y, z, role, "");
    }

    /**
     * Drawing role. The integer is the priority used when several roles fall
     * in the same block: a higher value keeps its material.
     */
    public enum Role {
        GRID(0),
        FILL(1),
        AXIS_X(2),
        AXIS_Y(3),
        AXIS_Z(4),
        CURVE(5),
        TANGENT(6),
        MARKER(7),
        VERTEX(8),
        LABEL(9);

        private final int priority;

        Role(int priority) {
            this.priority = priority;
        }

        /** Higher priority wins when two samples quantize to the same block. */
        public int priority() {
            return priority;
        }
    }
}
