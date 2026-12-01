package dev.mathcraft.function;

import dev.mathcraft.expression.Evaluator;
import dev.mathcraft.expression.Expressions;
import dev.mathcraft.geom.Solvers;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** AnalysisTest locks the quadratic facts the delta and vertex commands report. */
class AnalysisTest {
    /** y=x^2-4 has vertex (0,-4), discriminant 16, and roots at ±2. */
    @Test
    void quadraticFacts() throws Exception {
        var node = Expressions.parse("y=x^2-4", 200).node();
        Evaluator evaluator = new Evaluator();
        Analysis.Report report = Analysis.of(x -> evaluator.eval(node, Map.of("x", x)));
        assertEquals(Analysis.Shape.QUADRATIC, report.shape());
        Quadratic quadratic = report.quadratic();
        assertEquals(16, quadratic.discriminant(), 1e-6);
        assertEquals(2, quadratic.rootCount());
        assertEquals(0, quadratic.axis(), 1e-6);
        assertEquals(-4, quadratic.vertexY(), 1e-6);
        assertEquals(-2, quadratic.smallerRoot(), 1e-6);
        assertEquals(2, quadratic.largerRoot(), 1e-6);
        var roots = Solvers.roots(x -> evaluator.eval(node, Map.of("x", x)), -5, 5, 0.25);
        assertEquals(2, roots.size());
        assertTrue(report.text().contains("两个交点"));
    }

    /** y=2x+3 is reported as a line with slope 2, not as a parabola. */
    @Test
    void linearFacts() throws Exception {
        var node = Expressions.parse("y=2x+3", 200).node();
        Evaluator evaluator = new Evaluator();
        Analysis.Report report = Analysis.of(x -> evaluator.eval(node, Map.of("x", x)));
        assertEquals(Analysis.Shape.LINEAR, report.shape());
        assertEquals(2, report.b(), 1e-6);
        assertEquals(3, report.c(), 1e-6);
    }
}
