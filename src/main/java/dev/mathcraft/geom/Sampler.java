package dev.mathcraft.geom;

import java.util.ArrayList;
import java.util.List;
import java.util.function.DoubleBinaryOperator;
import java.util.function.DoubleUnaryOperator;

/**
 * Sampler turns a numeric function into math-space points. It coarsens the
 * step when the requested grid would exceed the sample cap, and it records
 * that decision in {@link Cloud#note()} so the player can see why a curve
 * looks less smooth. Decoration (axes, grid, fill, labels) is added only while
 * the cap still has room; the curve itself is never dropped to make room for
 * the grid. Non-finite values are skipped, which is how asymptotes stay holes
 * instead of spikes.
 */
public final class Sampler {
    private Sampler() {
    }

    /**
     * Points plus an optional note about coarsening or clipping. An empty list
     * means nothing finite was sampled and the caller must not create a figure.
     */
    public record Cloud(List<Sample> samples, String note) {
    }

    /**
     * Explicit curve y = f(x) on [-radius, radius]. Fill, when requested, draws
     * the vertical segment from 0 to f(x) inside the optional interval.
     */
    public static Cloud curve(DoubleUnaryOperator fn, double radius, double step, int maxSamples,
                              boolean axes, boolean grid, Double fillFrom, Double fillTo) {
        double span = radius * 2;
        double used = fit1D(span, step, Math.max(2, maxSamples));
        List<Sample> samples = new ArrayList<>();
        String note = used > step + 1e-9 ? "采样过密，步长已从 " + trim(step) + " 调到 " + trim(used) : "";
        for (double x = -radius; x <= radius + used * 0.5; x += used) {
            double y = fn.applyAsDouble(x);
            if (!Double.isFinite(y)) {
                continue;
            }
            samples.add(Sample.of(x, y, 0, Sample.Role.CURVE));
            if (wantsFill(x, fillFrom, fillTo, radius)) {
                addFill(samples, x, y, used, maxSamples);
            }
        }
        decorateWall(samples, radius, axes, grid, maxSamples);
        return new Cloud(List.copyOf(samples), note);
    }

    /**
     * Surface z = f(x, y) on the square [-radius, radius]^2. The grid side is
     * reduced so the point count stays under {@code maxSamples}.
     */
    public static Cloud surface(DoubleBinaryOperator fn, double radius, double step, int maxSamples,
                                boolean axes, boolean grid) {
        int sideCap = Math.max(2, (int) Math.floor(Math.sqrt(maxSamples)));
        double used = fit1D(radius * 2, step, sideCap);
        List<Sample> samples = new ArrayList<>();
        String note = used > step + 1e-9 ? "曲面采样过密，步长已调到 " + trim(used) : "";
        for (double x = -radius; x <= radius + used * 0.5; x += used) {
            for (double y = -radius; y <= radius + used * 0.5; y += used) {
                double z = fn.applyAsDouble(x, y);
                if (!Double.isFinite(z)) {
                    continue;
                }
                samples.add(Sample.of(x, y, z, Sample.Role.CURVE));
                if (samples.size() >= maxSamples) {
                    return finishSurface(samples, radius, axes, grid, maxSamples, note);
                }
            }
        }
        return finishSurface(samples, radius, axes, grid, maxSamples, note);
    }

    /**
     * Parametric curve (x(t), y(t), z(t)) for t in [from, to]. A null z function
     * draws in the plane z = 0.
     */
    public static Cloud parametric(DoubleUnaryOperator xFn, DoubleUnaryOperator yFn, DoubleUnaryOperator zFn,
                                   double from, double to, double step, int maxSamples, boolean axes, boolean grid) {
        double span = Math.max(1e-6, to - from);
        double used = fit1D(span, step, Math.max(2, maxSamples));
        List<Sample> samples = new ArrayList<>();
        String note = used > step + 1e-9 ? "参数步长已调到 " + trim(used) : "";
        for (double t = from; t <= to + used * 0.5; t += used) {
            double x = xFn.applyAsDouble(t);
            double y = yFn.applyAsDouble(t);
            double z = zFn == null ? 0 : zFn.applyAsDouble(t);
            if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) {
                continue;
            }
            samples.add(Sample.of(x, y, z, Sample.Role.CURVE));
        }
        decorateBounds(samples, axes, grid, maxSamples);
        return new Cloud(List.copyOf(samples), note);
    }

    /**
     * Polar curve r = f(theta) for theta in [0, 2pi]. {@code step} is the angle
     * step in radians.
     */
    public static Cloud polar(DoubleUnaryOperator radiusFn, double step, int maxSamples, boolean axes, boolean grid) {
        double used = fit1D(Math.TAU, Math.max(step, 1e-3), Math.max(2, maxSamples));
        List<Sample> samples = new ArrayList<>();
        String note = "";
        for (double theta = 0; theta <= Math.TAU + used * 0.5; theta += used) {
            double radius = radiusFn.applyAsDouble(theta);
            if (!Double.isFinite(radius)) {
                continue;
            }
            samples.add(Sample.of(radius * Math.cos(theta), radius * Math.sin(theta), 0, Sample.Role.CURVE));
        }
        decorateBounds(samples, axes, grid, maxSamples);
        return new Cloud(List.copyOf(samples), note);
    }

    /**
     * Zero contour of f(x, y) on [-radius, radius]^2 using marching squares.
     * Each crossing becomes a curve point. Saddle cells contribute every
     * crossing, which is enough for a particle outline.
     */
    public static Cloud implicit(DoubleBinaryOperator fn, double radius, double step, int maxSamples) {
        int sideCap = Math.max(8, (int) Math.floor(Math.sqrt(Math.max(2, maxSamples))));
        double used = fit1D(radius * 2, step, sideCap);
        int n = Math.max(2, (int) Math.round(radius * 2 / used));
        double cell = radius * 2 / n;
        double[][] value = new double[n + 1][n + 1];
        for (int i = 0; i <= n; i++) {
            for (int j = 0; j <= n; j++) {
                value[i][j] = fn.applyAsDouble(-radius + i * cell, -radius + j * cell);
            }
        }
        List<Sample> samples = new ArrayList<>();
        for (int i = 0; i < n && samples.size() < maxSamples; i++) {
            for (int j = 0; j < n && samples.size() < maxSamples; j++) {
                addCrossings(samples, value, i, j, -radius, cell, maxSamples);
            }
        }
        String note = samples.isEmpty() ? "这个窗口里没有找到零点曲线" : "";
        return new Cloud(List.copyOf(samples), note);
    }

    /**
     * Vector field (P, Q) drawn as short arrows on a coarse lattice. The stride
     * is at least radius/6 so a default field stays readable.
     */
    public static Cloud field(DoubleBinaryOperator pFn, DoubleBinaryOperator qFn, double radius, double step, int maxSamples) {
        double stride = Math.max(step, radius / 6.0);
        List<Sample> samples = new ArrayList<>();
        for (double x = -radius; x <= radius + stride * 0.5 && samples.size() < maxSamples; x += stride) {
            for (double y = -radius; y <= radius + stride * 0.5 && samples.size() < maxSamples; y += stride) {
                double p = pFn.applyAsDouble(x, y);
                double q = qFn.applyAsDouble(x, y);
                double len = Math.hypot(p, q);
                if (!Double.isFinite(len) || len < 1e-8) {
                    continue;
                }
                double ux = p / len;
                double uy = q / len;
                double arrow = stride * 0.65;
                for (int k = 0; k <= 4; k++) {
                    double t = k / 4.0;
                    samples.add(Sample.of(x + ux * arrow * t, y + uy * arrow * t, 0, Sample.Role.CURVE));
                }
                samples.add(Sample.of(x + ux * arrow - uy * arrow * 0.15, y + uy * arrow + ux * arrow * 0.15, 0, Sample.Role.CURVE));
                samples.add(Sample.of(x + ux * arrow + uy * arrow * 0.15, y + uy * arrow - ux * arrow * 0.15, 0, Sample.Role.CURVE));
            }
        }
        return new Cloud(List.copyOf(samples), "");
    }

    /**
     * Surface of revolution of y = f(x) around the given axis name. x runs from
     * 0 to {@code radius} when the profile is a radius, which matches the usual
     * classroom setup of rotating a first-quadrant graph.
     */
    public static Cloud revolution(DoubleUnaryOperator profile, double radius, double step, int maxSamples, String axis) {
        double used = fit1D(radius, step, Math.max(8, (int) Math.sqrt(maxSamples)));
        double angleStep = Math.max(0.18, used);
        List<Sample> samples = new ArrayList<>();
        String around = axis == null ? "y" : axis;
        for (double x = 0; x <= radius + used * 0.5 && samples.size() < maxSamples; x += used) {
            double radial = profile.applyAsDouble(x);
            if (!Double.isFinite(radial)) {
                continue;
            }
            for (double theta = 0; theta < Math.TAU && samples.size() < maxSamples; theta += angleStep) {
                double c = radial * Math.cos(theta);
                double s = radial * Math.sin(theta);
                samples.add(switch (around) {
                    case "x" -> Sample.of(x, c, s, Sample.Role.CURVE);
                    case "z" -> Sample.of(c, s, x, Sample.Role.CURVE);
                    default -> Sample.of(c, x, s, Sample.Role.CURVE);
                });
            }
        }
        return new Cloud(List.copyOf(samples), "");
    }

    /**
     * The original curve plus the tangent line at x0 across [-radius, radius].
     * The slope is the symmetric difference from {@link Solvers#slope}.
     */
    public static Cloud tangent(DoubleUnaryOperator fn, double x0, double radius, double step, int maxSamples) {
        Cloud curve = curve(fn, radius, step, maxSamples, true, false, null, null);
        double y0 = fn.applyAsDouble(x0);
        double slope = Solvers.slope(fn, x0);
        List<Sample> samples = new ArrayList<>(curve.samples());
        if (Double.isFinite(y0) && Double.isFinite(slope)) {
            double used = fit1D(radius * 2, step, 200);
            for (double x = -radius; x <= radius + used * 0.5 && samples.size() < maxSamples; x += used) {
                samples.add(Sample.of(x, y0 + slope * (x - x0), 0, Sample.Role.TANGENT));
            }
            samples.add(Sample.of(x0, y0, 0, Sample.Role.MARKER));
        }
        return new Cloud(List.copyOf(samples), curve.note());
    }

    /**
     * Axis lines, tick marks, and optional full grid for a wall window.
     * Full grid lines are only emitted when {@code grid} is true. Tick marks
     * stay short so a 1:1 scale does not fill the whole blackboard.
     */
    public static List<Sample> coordinates(double minX, double maxX, double minY, double maxY, boolean grid) {
        List<Sample> samples = new ArrayList<>();
        addSegment(samples, minX, 0, 0, maxX, 0, 0, Sample.Role.AXIS_X, Integer.MAX_VALUE);
        addSegment(samples, 0, minY, 0, 0, maxY, 0, Sample.Role.AXIS_Y, Integer.MAX_VALUE);
        samples.add(new Sample(maxX, 0, 0, Sample.Role.LABEL, "x"));
        samples.add(new Sample(0, maxY, 0, Sample.Role.LABEL, "y"));
        samples.add(new Sample(0, 0, 0, Sample.Role.LABEL, "0"));
        int fromX = (int) Math.ceil(minX);
        int toX = (int) Math.floor(maxX);
        int fromY = (int) Math.ceil(minY);
        int toY = (int) Math.floor(maxY);
        for (int x = fromX; x <= toX; x++) {
            if (x == 0) {
                continue;
            }
            if (grid) {
                addSegment(samples, x, minY, 0, x, maxY, 0, Sample.Role.GRID, Integer.MAX_VALUE);
            } else {
                samples.add(Sample.of(x, 0.35, 0, Sample.Role.GRID));
                samples.add(Sample.of(x, -0.35, 0, Sample.Role.GRID));
            }
            if (Math.abs(x) == Math.max(Math.abs(fromX), Math.abs(toX)) || x % 5 == 0) {
                samples.add(new Sample(x, -0.8, 0, Sample.Role.LABEL, Integer.toString(x)));
            }
        }
        for (int y = fromY; y <= toY; y++) {
            if (y == 0) {
                continue;
            }
            if (grid) {
                addSegment(samples, minX, y, 0, maxX, y, 0, Sample.Role.GRID, Integer.MAX_VALUE);
            } else {
                samples.add(Sample.of(0.35, y, 0, Sample.Role.GRID));
                samples.add(Sample.of(-0.35, y, 0, Sample.Role.GRID));
            }
        }
        return samples;
    }

    /** Marker points, one per math coordinate triple. Invalid points are dropped. */
    public static List<Sample> markers(List<double[]> points) {
        List<Sample> samples = new ArrayList<>();
        for (double[] point : points) {
            if (point.length >= 2 && Double.isFinite(point[0]) && Double.isFinite(point[1])) {
                double z = point.length >= 3 && Double.isFinite(point[2]) ? point[2] : 0;
                samples.add(Sample.of(point[0], point[1], z, Sample.Role.MARKER));
            }
        }
        return samples;
    }

    /**
     * Step that yields at most {@code maxPoints} samples across {@code span}.
     * The requested step is kept when it is already coarse enough.
     */
    public static double fit1D(double span, double step, int maxPoints) {
        double safeStep = step > 1e-4 ? step : 1e-4;
        int count = (int) Math.floor(span / safeStep) + 1;
        if (count <= Math.max(2, maxPoints)) {
            return safeStep;
        }
        return span / (maxPoints - 1);
    }

    private static Cloud finishSurface(List<Sample> samples, double radius, boolean axes, boolean grid,
                                       int maxSamples, String note) {
        decorateSpace(samples, radius, axes, grid, maxSamples);
        return new Cloud(List.copyOf(samples), note);
    }

    private static boolean wantsFill(double x, Double from, Double to, double radius) {
        if (from == null && to == null) {
            return false;
        }
        double a = from == null ? -radius : from;
        double b = to == null ? radius : to;
        return x >= Math.min(a, b) - 1e-9 && x <= Math.max(a, b) + 1e-9;
    }

    private static void addFill(List<Sample> samples, double x, double y, double step, int maxSamples) {
        double gap = Math.max(step, 0.35);
        double start = Math.min(0, y);
        double end = Math.max(0, y);
        for (double yy = start; yy <= end + gap * 0.5 && samples.size() < maxSamples; yy += gap) {
            samples.add(Sample.of(x, yy, 0, Sample.Role.FILL));
        }
    }

    private static void decorateWall(List<Sample> samples, double radius, boolean axes, boolean grid, int maxSamples) {
        if (axes && samples.size() < maxSamples) {
            addSegment(samples, -radius, 0, 0, radius, 0, 0, Sample.Role.AXIS_X, maxSamples);
            addSegment(samples, 0, -radius, 0, 0, radius, 0, Sample.Role.AXIS_Y, maxSamples);
            addLabel(samples, radius, 0, 0, "x");
            addLabel(samples, 0, radius, 0, "y");
            addLabel(samples, 0, 0, 0, "0");
        }
        if (grid) {
            for (int i = (int) Math.ceil(-radius); i <= radius && samples.size() < maxSamples; i++) {
                if (i == 0) {
                    continue;
                }
                addSegment(samples, i, -radius, 0, i, radius, 0, Sample.Role.GRID, maxSamples);
                addSegment(samples, -radius, i, 0, radius, i, 0, Sample.Role.GRID, maxSamples);
            }
        }
    }

    private static void decorateSpace(List<Sample> samples, double radius, boolean axes, boolean grid, int maxSamples) {
        if (!axes || samples.size() >= maxSamples) {
            return;
        }
        addSegment(samples, -radius, 0, 0, radius, 0, 0, Sample.Role.AXIS_X, maxSamples);
        addSegment(samples, 0, -radius, 0, 0, radius, 0, Sample.Role.AXIS_Y, maxSamples);
        addSegment(samples, 0, 0, -radius, 0, 0, radius, Sample.Role.AXIS_Z, maxSamples);
        addLabel(samples, radius, 0, 0, "x");
        addLabel(samples, 0, radius, 0, "y");
        addLabel(samples, 0, 0, radius, "z");
    }

    private static void decorateBounds(List<Sample> samples, boolean axes, boolean grid, int maxSamples) {
        if (samples.isEmpty() || (!axes && !grid)) {
            return;
        }
        double max = 1;
        for (Sample sample : samples) {
            max = Math.max(max, Math.max(Math.abs(sample.x()), Math.abs(sample.y())));
        }
        decorateWall(samples, max, axes, grid, maxSamples);
    }

    private static void addSegment(List<Sample> samples, double x0, double y0, double z0,
                                   double x1, double y1, double z1, Sample.Role role, int maxSamples) {
        double length = Math.sqrt((x1 - x0) * (x1 - x0) + (y1 - y0) * (y1 - y0) + (z1 - z0) * (z1 - z0));
        int pieces = Math.max(1, (int) Math.ceil(length));
        for (int i = 0; i <= pieces && samples.size() < maxSamples; i++) {
            double t = i / (double) pieces;
            samples.add(Sample.of(x0 + (x1 - x0) * t, y0 + (y1 - y0) * t, z0 + (z1 - z0) * t, role));
        }
    }

    private static void addLabel(List<Sample> samples, double x, double y, double z, String text) {
        samples.add(new Sample(x, y, z, Sample.Role.LABEL, text));
    }

    private static void addCrossings(List<Sample> samples, double[][] value, int i, int j,
                                     double origin, double cell, int maxSamples) {
        double x0 = origin + i * cell;
        double y0 = origin + j * cell;
        double a = value[i][j];
        double b = value[i + 1][j];
        double c = value[i + 1][j + 1];
        double d = value[i][j + 1];
        cross(samples, x0, y0, x0 + cell, y0, a, b, maxSamples);
        cross(samples, x0 + cell, y0, x0 + cell, y0 + cell, b, c, maxSamples);
        cross(samples, x0 + cell, y0 + cell, x0, y0 + cell, c, d, maxSamples);
        cross(samples, x0, y0 + cell, x0, y0, d, a, maxSamples);
    }

    private static void cross(List<Sample> samples, double x0, double y0, double x1, double y1,
                              double v0, double v1, int maxSamples) {
        if (samples.size() >= maxSamples || !Double.isFinite(v0) || !Double.isFinite(v1)) {
            return;
        }
        if (Math.abs(v0) < 1e-9) {
            samples.add(Sample.of(x0, y0, 0, Sample.Role.CURVE));
            return;
        }
        if (v0 * v1 >= 0) {
            return;
        }
        double t = v0 / (v0 - v1);
        samples.add(Sample.of(x0 + (x1 - x0) * t, y0 + (y1 - y0) * t, 0, Sample.Role.CURVE));
    }

    private static String trim(double value) {
        return String.format(java.util.Locale.ROOT, "%.4g", value);
    }
}
