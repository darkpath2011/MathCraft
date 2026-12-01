package dev.mathcraft.function;

/**
 * Quadratic is ax^2+bx+c with the school formulas for the axis, vertex and
 * discriminant. It has no server types, so the same values are used by tests,
 * chat, holograms and the block markers on the graph.
 */
public record Quadratic(double a, double b, double c) {
    /** Value at x. This is the polynomial itself, not a rounded display value. */
    public double evaluate(double x) {
        return a * x * x + b * x + c;
    }

    /** Axis of symmetry x = -b/(2a). Caller must not use this when a is zero. */
    public double axis() {
        return -b / (2 * a);
    }

    /** Function value on the axis of symmetry. */
    public double vertexY() {
        return evaluate(axis());
    }

    /** Discriminant b^2-4ac. Sign decides how many x-intercepts exist. */
    public double discriminant() {
        return b * b - 4 * a * c;
    }

    /**
     * Number of distinct real roots: 2, 1 or 0. Values inside 1e-8 of zero
     * count as a repeated root so floating-point noise does not split it.
     */
    public int rootCount() {
        double delta = discriminant();
        if (delta > 1e-8) {
            return 2;
        }
        if (delta < -1e-8) {
            return 0;
        }
        return 1;
    }

    /** Smaller real root, or the repeated root. Empty when there is no real root. */
    public Double smallerRoot() {
        return root(false);
    }

    /** Larger real root, or the repeated root. Empty when there is no real root. */
    public Double largerRoot() {
        return root(true);
    }

    private Double root(boolean larger) {
        if (rootCount() == 0) {
            return null;
        }
        double delta = Math.max(0, discriminant());
        double sqrt = Math.sqrt(delta);
        double x = larger ? (-b + sqrt) / (2 * a) : (-b - sqrt) / (2 * a);
        return x;
    }
}
