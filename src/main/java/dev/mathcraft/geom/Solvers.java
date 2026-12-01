package dev.mathcraft.geom;

import java.util.ArrayList;
import java.util.List;
import java.util.function.DoubleUnaryOperator;

/**
 * Solvers holds the numeric tools that back /math root, /math area and
 * /math tangent. They are pure functions of a sampler-supplied closure, so
 * the same code path runs in unit tests and on the server. Roots that fail
 * to converge are omitted rather than reported as zero.
 */
public final class Solvers {
    private Solvers() {
    }

    /**
     * Roots of {@code fn} on [from, to]. Sign changes are refined by bisection.
     * {@code step} is the scan stride, not the accuracy; bisection then runs
     * until the bracket is narrower than 1e-7 or 60 iterations pass.
     */
    public static List<Double> roots(DoubleUnaryOperator fn, double from, double to, double step) {
        List<Double> found = new ArrayList<>();
        if (!(to > from) || !(step > 0)) {
            return found;
        }
        double previousX = from;
        double previousY = fn.applyAsDouble(from);
        if (isRoot(previousY)) {
            found.add(from);
        }
        int guard = 0;
        for (double x = from + step; x <= to + step * 0.5 && guard < 100_000; x += step, guard++) {
            double y = fn.applyAsDouble(x);
            if (isRoot(y)) {
                found.add(x);
            } else if (Double.isFinite(previousY) && Double.isFinite(y) && previousY * y < 0) {
                found.add(bisect(fn, previousX, x));
            }
            previousX = x;
            previousY = y;
        }
        return dedupe(found, step);
    }

    /**
     * Simpson integral of {@code fn} on [from, to]. {@code panels} is raised to
     * the next even number. A non-finite sample aborts the result as NaN so
     * the command can say the integral is undefined instead of quoting garbage.
     */
    public static double simpson(DoubleUnaryOperator fn, double from, double to, int panels) {
        if (!Double.isFinite(from) || !Double.isFinite(to) || !(to > from)) {
            return Double.NaN;
        }
        int n = Math.max(20, panels);
        if (n % 2 == 1) {
            n++;
        }
        double h = (to - from) / n;
        double sum = value(fn, from) + value(fn, to);
        if (!Double.isFinite(sum)) {
            return Double.NaN;
        }
        for (int i = 1; i < n; i++) {
            double sample = value(fn, from + i * h);
            if (!Double.isFinite(sample)) {
                return Double.NaN;
            }
            sum += (i % 2 == 0 ? 2 : 4) * sample;
        }
        return sum * h / 3.0;
    }

    /**
     * Symmetric-difference slope of {@code fn} at {@code x}. The step is 1e-4,
     * which is stable for the polynomials and trig functions this plugin plots.
     * Returns NaN when either neighbor is non-finite.
     */
    public static double slope(DoubleUnaryOperator fn, double x) {
        double h = 1e-4;
        double right = fn.applyAsDouble(x + h);
        double left = fn.applyAsDouble(x - h);
        if (!Double.isFinite(right) || !Double.isFinite(left)) {
            return Double.NaN;
        }
        return (right - left) / (2 * h);
    }

    private static double value(DoubleUnaryOperator fn, double x) {
        return fn.applyAsDouble(x);
    }

    private static boolean isRoot(double y) {
        return Double.isFinite(y) && Math.abs(y) < 1e-8;
    }

    private static double bisect(DoubleUnaryOperator fn, double left, double right) {
        double yLeft = fn.applyAsDouble(left);
        for (int i = 0; i < 60 && right - left > 1e-7; i++) {
            double mid = (left + right) / 2;
            double yMid = fn.applyAsDouble(mid);
            if (!Double.isFinite(yMid)) {
                return mid;
            }
            if (Math.abs(yMid) < 1e-10) {
                return mid;
            }
            if (yLeft * yMid <= 0) {
                right = mid;
            } else {
                left = mid;
                yLeft = yMid;
            }
        }
        return (left + right) / 2;
    }

    private static List<Double> dedupe(List<Double> roots, double step) {
        List<Double> unique = new ArrayList<>();
        double gap = Math.max(step * 0.5, 1e-4);
        for (double root : roots) {
            if (!Double.isFinite(root)) {
                continue;
            }
            boolean seen = false;
            for (double kept : unique) {
                if (Math.abs(kept - root) <= gap) {
                    seen = true;
                    break;
                }
            }
            if (!seen) {
                unique.add(root);
            }
        }
        return unique;
    }
}
