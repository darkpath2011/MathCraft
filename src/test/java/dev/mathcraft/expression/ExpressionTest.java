package dev.mathcraft.expression;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** ExpressionTest checks school precedence and the curves the classroom commands type. */
class ExpressionTest {
    private final Evaluator evaluator = new Evaluator();

    /** A bad token is rejected and the message points at a character. */
    @Test
    void rejectsGarbageWithoutEvaluating() {
        ExprException error = assertThrows(ExprException.class, () -> Expressions.parse("y=sin(", 200));
        assertTrue(error.lines().get(0).contains("字符"));
    }

    /** -2^2 is -(2^2), and 2^3^2 is 2^(3^2). Juxtaposition stays below powers. */
    @Test
    void powerAndJuxtapositionMatchSchoolMath() throws Exception {
        assertEquals(-4, eval("-2^2"), 1e-9);
        assertEquals(512, eval("2^3^2"), 1e-6);
        assertEquals(18, eval("a*x^2", Map.of("a", 2.0, "x", 3.0)), 1e-9);
        assertEquals(0, eval("x^2-3x+2", Map.of("x", 1.0)), 1e-9);
        assertEquals(7, eval("2x+3", Map.of("x", 2.0)), 1e-9);
    }

    /** Definitions strip the left-hand name and equations become a difference. */
    @Test
    void definitionsAndEquations() throws Exception {
        Expressions.Parsed curve = Expressions.parse("y=sin(x)", 200);
        assertEquals("y", curve.definedAs());
        assertEquals(0, evaluator.eval(curve.node(), Map.of("x", 0.0)), 1e-9);
        Expressions.Parsed circle = Expressions.parse("x^2+y^2=25", 200);
        assertTrue(circle.implicit());
        assertEquals(0, evaluator.eval(circle.node(), Map.of("x", 3.0, "y", 4.0)), 1e-6);
    }

    private double eval(String expression) throws Exception {
        return eval(expression, Map.of());
    }

    private double eval(String expression, Map<String, Double> env) throws Exception {
        return evaluator.eval(Expressions.parse(expression, 200).node(), env);
    }
}
