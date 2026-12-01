package dev.mathcraft.geom;

/**
 * ViewFrame places a math window on the horizontal ray in front of the player
 * so the whole window fits in a conservative slice of the default field of view.
 *
 * The player is the reference point. The math origin is moved onto that ray,
 * lifted so the bottom of a tall window sits at foot level instead of under
 * the ground, and scaled down only when a 1:1 block scale would push a corner
 * outside the view or past {@link ViewLimits#maxDistance()}. Pitch is not used:
 * looking at the floor must not bury the figure. Symmetric domains such as
 * x in [-r, r] keep the math origin straight ahead, which is the placement
 * players mean by "in front of me".
 */
public final class ViewFrame {
    private ViewFrame() {
    }

    /**
     * How far, in blocks, the math origin sits relative to the eyes.
     * {@code forward} and {@code right} are horizontal; {@code up} is world Y.
     * {@code scale} is blocks per math unit. It stays at or below the caller's
     * requested maximum, and it shrinks further when that maximum would push a
     * corner outside the view.
     */
    public record RelativePose(double scale, double forward, double up, double right) {
    }

    /**
     * A placed origin plus the images of the math X, Y, and Z axes. For a wall,
     * Y is world up. For a volume, Y runs forward and Z is world up.
     */
    public record Placed(double x, double y, double z, Vec3 axisX, Vec3 axisY, Vec3 axisZ, double scale) {
        /**
         * World coordinates of one math point. Scale is included, so callers
         * pass raw math units.
         */
        public double[] apply(double mx, double my, double mz) {
            double sx = mx * scale;
            double sy = my * scale;
            double sz = mz * scale;
            return new double[]{
                    x + axisX.x() * sx + axisY.x() * sy + axisZ.x() * sz,
                    y + axisX.y() * sx + axisY.y() * sy + axisZ.y() * sz,
                    z + axisX.z() * sx + axisY.z() * sy + axisZ.z() * sz
            };
        }
    }

    /**
     * Fit a vertical blackboard. Math X is horizontal and math Y is vertical.
     * {@code eyeHeight} is the distance from feet to eyes, used to keep the
     * bottom edge at or above the feet.
     */
    public static RelativePose wall(double minX, double maxX, double minY, double maxY,
                                    double eyeHeight, ViewLimits limits) {
        return wall(minX, maxX, minY, maxY, eyeHeight, limits, 1);
    }

    /**
     * Fit a wall, never exceeding {@code maxScale} blocks per math unit.
     * A max scale above 1 is honored only when the whole window still fits
     * in the view cone and inside the render distance.
     */
    public static RelativePose wall(double minX, double maxX, double minY, double maxY,
                                    double eyeHeight, ViewLimits limits, double maxScale) {
        double midX = (minX + maxX) / 2.0;
        double midY = (minY + maxY) / 2.0;
        double halfX = Math.max(0.25, (maxX - minX) / 2.0);
        double halfY = Math.max(0.25, (maxY - minY) / 2.0);
        double[] fit = largest((scale, out) -> wallFits(halfX, halfY, scale, eyeHeight, limits, out), maxScale);
        double scale = fit[0];
        return new RelativePose(scale, fit[1], fit[2] - midY * scale, -midX * scale);
    }

    /**
     * Fit a volume whose math X and Y form the ground footprint and whose math
     * Z is the vertical span. The footprint center is placed on the look ray.
     */
    public static RelativePose space(double minX, double maxX, double minY, double maxY,
                                     double minZ, double maxZ, double eyeHeight, ViewLimits limits) {
        return space(minX, maxX, minY, maxY, minZ, maxZ, eyeHeight, limits, 1);
    }

    /**
     * Fit a volume, never exceeding {@code maxScale}. The footprint center
     * stays on the look ray so the player sees the near and far edges together.
     */
    public static RelativePose space(double minX, double maxX, double minY, double maxY,
                                     double minZ, double maxZ, double eyeHeight, ViewLimits limits,
                                     double maxScale) {
        double midX = (minX + maxX) / 2.0;
        double midY = (minY + maxY) / 2.0;
        double midZ = (minZ + maxZ) / 2.0;
        double halfX = Math.max(0.25, (maxX - minX) / 2.0);
        double halfY = Math.max(0.25, (maxY - minY) / 2.0);
        double halfZ = Math.max(0.25, (maxZ - minZ) / 2.0);
        double[] fit = largest((scale, out) -> spaceFits(halfX, halfY, halfZ, scale, eyeHeight, limits, out), maxScale);
        double scale = fit[0];
        return new RelativePose(scale, fit[1] - midY * scale, fit[2] - midZ * scale, -midX * scale);
    }

    /**
     * Turn a wall pose into world axes. Y becomes world up and Z becomes the
     * horizontal look direction, so a curve stands like a blackboard.
     */
    public static Placed placeWall(double eyeX, double eyeY, double eyeZ, float yaw, RelativePose pose) {
        Axes axes = axes(yaw);
        double[] origin = origin(eyeX, eyeY, eyeZ, axes, pose);
        return new Placed(origin[0], origin[1], origin[2], axes.right(), Vec3.UP, axes.forward(), pose.scale());
    }

    /**
     * Turn a volume pose into world axes. Math Y runs forward and math Z is
     * world up, so a surface z=f(x,y) opens vertically in front of the player.
     */
    public static Placed placeSpace(double eyeX, double eyeY, double eyeZ, float yaw, RelativePose pose) {
        Axes axes = axes(yaw);
        double[] origin = origin(eyeX, eyeY, eyeZ, axes, pose);
        return new Placed(origin[0], origin[1], origin[2], axes.right(), axes.forward(), Vec3.UP, pose.scale());
    }

    private static double[] origin(double eyeX, double eyeY, double eyeZ, Axes axes, RelativePose pose) {
        Vec3 shift = axes.forward().scale(pose.forward()).add(axes.right().scale(pose.right()));
        return new double[]{eyeX + shift.x(), eyeY + pose.up(), eyeZ + shift.z()};
    }

    private static Axes axes(float yaw) {
        Vec3 forward = Vec3.fromYaw(yaw);
        Vec3 right = forward.cross(Vec3.UP).normalize();
        return new Axes(forward, right);
    }

    private record Axes(Vec3 forward, Vec3 right) {
    }

    private static boolean wallFits(double halfX, double halfY, double scale, double eyeHeight,
                                    ViewLimits limits, double[] out) {
        double halfW = halfX * scale;
        double halfH = halfY * scale;
        double lift = Math.max(0, halfH - eyeHeight);
        double top = lift + halfH;
        double bottom = halfH - lift;
        double distance = limits.minDistance();
        distance = Math.max(distance, halfW / limits.tanHorizontal());
        distance = Math.max(distance, top / limits.tanVertical());
        distance = Math.max(distance, bottom / limits.tanVertical());
        out[0] = distance;
        out[1] = lift;
        return distance <= limits.maxDistance() + 1e-6;
    }

    private static boolean spaceFits(double halfX, double halfY, double halfZ, double scale, double eyeHeight,
                                     ViewLimits limits, double[] out) {
        double hx = halfX * scale;
        double hy = halfY * scale;
        double hz = halfZ * scale;
        double lift = Math.max(0, hz - eyeHeight);
        double top = lift + hz;
        double bottom = hz - lift;
        double near = limits.minDistance();
        near = Math.max(near, hx / limits.tanHorizontal());
        near = Math.max(near, Math.max(top, bottom) / limits.tanVertical());
        double far = near + 2 * hy;
        out[0] = near + hy;
        out[1] = lift;
        return far <= limits.maxDistance() + 1e-6;
    }

    @FunctionalInterface
    private interface Fitter {
        boolean fits(double scale, double[] distanceAndLift);
    }

    /**
     * Largest scale at or below {@code maxScale}, in thousandths, whose corners
     * still fit. {@code maxScale} is clamped to 4 so a config typo cannot ask
     * for a multi-chunk board.
     */
    private static double[] largest(Fitter fitter, double maxScale) {
        double[] out = new double[2];
        int top = (int) Math.round(Math.min(4.0, Math.max(0.05, maxScale)) * 1000);
        for (int i = top; i >= 5; i--) {
            double scale = i / 1000.0;
            if (fitter.fits(scale, out)) {
                return new double[]{scale, out[0], out[1]};
            }
        }
        fitter.fits(0.005, out);
        return new double[]{0.005, Math.max(out[0], 4), out[1]};
    }
}
