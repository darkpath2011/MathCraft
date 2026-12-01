package dev.mathcraft.function;

import dev.mathcraft.expression.Evaluator;

import java.util.function.DoubleUnaryOperator;

/**
 * Analysis identifies a sampled curve as a line or a quadratic and writes the
 * classroom facts (slope, vertex, axis, discriminant) without calling Bukkit.
 * Recognition uses values at x = -1, 0, 1, 2 and 3, then checks that those
 * five points really lie on ax^2+bx+c. Anything else is left as an ordinary curve.
 */
public final class Analysis {
    private Analysis() {
    }

    /** Which closed form, if any, matches the sampled function. */
    public enum Shape {
        LINEAR, QUADRATIC, OTHER
    }

    /**
     * Closed form plus a multi-line Chinese summary for chat and the hologram.
     * Coefficients are zero when the shape is {@link Shape#OTHER}.
     */
    public record Report(Shape shape, double a, double b, double c, String text) {
        /** Quadratic view of this report, or null when the curve is not a parabola. */
        public Quadratic quadratic() {
            return shape == Shape.QUADRATIC ? new Quadratic(a, b, c) : null;
        }
    }

    /**
     * Fit {@code fn}. A non-finite sample, or a point that misses the fitted
     * polynomial by more than 1e-3, yields {@link Shape#OTHER} so a sine wave
     * is never described as a parabola.
     */
    public static Report of(DoubleUnaryOperator fn) {
        double y0 = fn.applyAsDouble(0);
        double y1 = fn.applyAsDouble(1);
        double ym = fn.applyAsDouble(-1);
        double y2 = fn.applyAsDouble(2);
        double y3 = fn.applyAsDouble(3);
        if (!finite(y0, y1, ym, y2, y3)) {
            return other();
        }
        double a = (y1 + ym) / 2.0 - y0;
        double b = (y1 - ym) / 2.0;
        double c = y0;
        if (Math.abs(a * 4 + b * 2 + c - y2) > 1e-3 || Math.abs(a * 9 + b * 3 + c - y3) > 1e-3) {
            return other();
        }
        if (Math.abs(a) < 1e-8) {
            return linear(b, c);
        }
        return quadratic(new Quadratic(a, b, c));
    }

    private static Report quadratic(Quadratic q) {
        double h = q.axis();
        double k = q.vertexY();
        double delta = q.discriminant();
        String roots = switch (q.rootCount()) {
            case 2 -> "两个交点";
            case 1 -> "与 x 轴相切";
            default -> "不与 x 轴相交";
        };
        String text = "y = " + poly(q.a(), q.b(), q.c())
                + "\n顶点 (" + Evaluator.format(h) + ", " + Evaluator.format(k) + ")"
                + "\n对称轴 x = " + Evaluator.format(h)
                + "\nΔ = " + Evaluator.format(delta) + "，" + roots
                + "\n与 y 轴交于 (0, " + Evaluator.format(q.c()) + ")";
        return new Report(Shape.QUADRATIC, q.a(), q.b(), q.c(), text);
    }

    private static Report linear(double slope, double intercept) {
        String mono = slope > 1e-8 ? "单调递增" : slope < -1e-8 ? "单调递减" : "水平直线";
        String cross = Math.abs(slope) < 1e-8
                ? "与 x 轴无交点"
                : "与 x 轴交于 (" + Evaluator.format(-intercept / slope) + ", 0)";
        String text = "y = " + poly(0, slope, intercept)
                + "\n斜率 k = " + Evaluator.format(slope)
                + "\n与 y 轴交于 (0, " + Evaluator.format(intercept) + ")"
                + "\n" + cross
                + "\n" + mono;
        return new Report(Shape.LINEAR, 0, slope, intercept, text);
    }

    private static Report other() {
        return new Report(Shape.OTHER, 0, 0, 0, "这不是一次或二次函数，仍可绘制和播放参数动画。");
    }

    /** ax^2+bx+c with zero terms omitted, using the chat formatter for coefficients. */
    public static String poly(double a, double b, double c) {
        StringBuilder out = new StringBuilder();
        appendTerm(out, a, "x^2");
        appendTerm(out, b, "x");
        if (out.isEmpty()) {
            return Evaluator.format(c);
        }
        if (Math.abs(c) > 1e-8) {
            if (c > 0) {
                out.append('+');
            }
            out.append(Evaluator.format(c));
        }
        return out.toString();
    }

    private static void appendTerm(StringBuilder out, double coefficient, String variable) {
        if (Math.abs(coefficient) < 1e-8) {
            return;
        }
        if (!out.isEmpty() && coefficient > 0) {
            out.append('+');
        }
        if (Math.abs(coefficient - 1) < 1e-8) {
            out.append(variable);
        } else if (Math.abs(coefficient + 1) < 1e-8) {
            out.append('-').append(variable);
        } else {
            out.append(Evaluator.format(coefficient)).append(variable);
        }
    }

    private static boolean finite(double... values) {
        for (double value : values) {
            if (!Double.isFinite(value)) {
                return false;
            }
        }
        return true;
    }
}
