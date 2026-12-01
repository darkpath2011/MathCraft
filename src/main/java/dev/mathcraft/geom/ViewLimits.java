package dev.mathcraft.geom;

/**
 * ViewLimits is the conservative view cone used to frame a figure. The angles
 * are half-angles in radians. Tangents are cached because framing tests them
 * thousands of times while searching for a scale.
 */
public record ViewLimits(double horizontalHalfRadians, double verticalHalfRadians,
                         double maxDistance, double minDistance) {
    /**
     * Defaults that sit inside a 70 degree client field of view on a 16:9
     * window and inside a 48 block render distance.
     */
    public static ViewLimits minecraftDefault() {
        return new ViewLimits(Math.toRadians(30), Math.toRadians(20), 48, 4);
    }

    /**
     * Clamp a config-supplied cone so a bad config cannot place the figure
     * behind the player or demand an angle wider than the client can show.
     */
    public static ViewLimits of(double horizontalDegrees, double verticalDegrees,
                                double maxDistance, double minDistance) {
        double horizontal = Math.toRadians(clamp(horizontalDegrees, 10, 40));
        double vertical = Math.toRadians(clamp(verticalDegrees, 10, 35));
        double max = clamp(maxDistance, 12, 96);
        double min = clamp(minDistance, 2, Math.min(12, max / 2));
        return new ViewLimits(horizontal, vertical, max, min);
    }

    /** Tangent of the horizontal half-angle, shrunk slightly so corners are not on the exact edge. */
    public double tanHorizontal() {
        return Math.tan(horizontalHalfRadians) * 0.98;
    }

    /** Tangent of the vertical half-angle, shrunk slightly so the top row stays on screen. */
    public double tanVertical() {
        return Math.tan(verticalHalfRadians) * 0.98;
    }

    private static double clamp(double value, double min, double max) {
        if (Double.isNaN(value)) {
            return min;
        }
        return Math.max(min, Math.min(max, value));
    }
}
