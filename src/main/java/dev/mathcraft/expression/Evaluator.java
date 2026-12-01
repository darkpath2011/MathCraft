package dev.mathcraft.expression;

import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Evaluator checks builtin arity and then evaluates an immutable tree.
 * Unknown names and wrong argument counts fail in {@link #check(Node)} before
 * sampling starts. During sampling, domain errors such as division by zero or
 * a negative square root become NaN so the sampler can skip that point without
 * aborting the rest of the curve.
 */
public final class Evaluator {
    private static final Set<String> CONSTANTS = Set.of("pi", "e", "tau");

    /**
     * Walk {@code node} and reject unknown functions or the wrong number of
     * arguments. Constants and free variables are allowed; the caller decides
     * which variable names a particular command may bind.
     */
    /**
     * Reject unknown functions and wrong arities. {@code source} is the text
     * the node positions refer to, so the caret in the exception lines up.
     */
    public void check(Node node, String source) throws ExprException {
        switch (node) {
            case Node.Num ignored -> {
            }
            case Node.Var ignored -> {
            }
            case Node.Unary unary -> check(unary.inner(), source);
            case Node.Binary binary -> {
                check(binary.left(), source);
                check(binary.right(), source);
            }
            case Node.Call call -> {
                if (!known(call.name())) {
                    throw new ExprException(source, call.position(), "没有函数 " + call.name());
                }
                int count = call.args().size();
                if (!arityOk(call.name(), count)) {
                    throw new ExprException(source, call.position(),
                            "函数 " + call.name() + " 的参数个数不对（收到 " + count + " 个）");
                }
                for (Node arg : call.args()) {
                    check(arg, source);
                }
            }
        }
    }

    /**
     * Names that must be supplied by the caller. Constants pi, e and tau are
     * excluded so a plot of sin(x) reports only x as a free variable.
     */
    public static Set<String> variables(Node node) {
        Set<String> names = new HashSet<>();
        collect(node, names);
        return Set.copyOf(names);
    }

    /**
     * Evaluate {@code node} with {@code env}. Missing variables and domain
     * errors return NaN. {@code env} is read only and may be shared across
     * sample points on the same thread.
     */
    public double eval(Node node, Map<String, Double> env) {
        return switch (node) {
            case Node.Num num -> num.value();
            case Node.Var var -> constantOrVariable(var.name(), env);
            case Node.Unary unary -> {
                double inner = eval(unary.inner(), env);
                yield Double.isFinite(inner) ? -inner : Double.NaN;
            }
            case Node.Binary binary -> binary(binary, env);
            case Node.Call call -> call(call, env);
        };
    }

    private static void collect(Node node, Set<String> names) {
        switch (node) {
            case Node.Num ignored -> {
            }
            case Node.Var var -> {
                if (!CONSTANTS.contains(var.name())) {
                    names.add(var.name());
                }
            }
            case Node.Unary unary -> collect(unary.inner(), names);
            case Node.Binary binary -> {
                collect(binary.left(), names);
                collect(binary.right(), names);
            }
            case Node.Call call -> {
                for (Node arg : call.args()) {
                    collect(arg, names);
                }
            }
        }
    }

    private static double constantOrVariable(String name, Map<String, Double> env) {
        return switch (name) {
            case "pi" -> Math.PI;
            case "e" -> Math.E;
            case "tau" -> Math.TAU;
            default -> {
                Double value = env.get(name);
                yield value == null ? Double.NaN : value;
            }
        };
    }

    private double binary(Node.Binary binary, Map<String, Double> env) {
        double left = eval(binary.left(), env);
        double right = eval(binary.right(), env);
        if (!Double.isFinite(left) || !Double.isFinite(right)) {
            return Double.NaN;
        }
        return switch (binary.op()) {
            case ADD -> left + right;
            case SUB -> left - right;
            case MUL -> left * right;
            case DIV -> Math.abs(right) < 1e-12 ? Double.NaN : left / right;
            case MOD -> Math.abs(right) < 1e-12 ? Double.NaN : left % right;
            case POW -> Math.pow(left, right);
        };
    }

    private double call(Node.Call call, Map<String, Double> env) {
        double[] args = new double[call.args().size()];
        for (int i = 0; i < args.length; i++) {
            args[i] = eval(call.args().get(i), env);
            if (!Double.isFinite(args[i]) && !call.name().equals("min") && !call.name().equals("max")) {
                return Double.NaN;
            }
        }
        return switch (call.name()) {
            case "sin" -> Math.sin(args[0]);
            case "cos" -> Math.cos(args[0]);
            case "tan" -> Math.tan(args[0]);
            case "asin" -> Math.asin(args[0]);
            case "acos" -> Math.acos(args[0]);
            case "atan" -> args.length == 1 ? Math.atan(args[0]) : Math.atan2(args[0], args[1]);
            case "sqrt" -> args[0] < 0 ? Double.NaN : Math.sqrt(args[0]);
            case "abs" -> Math.abs(args[0]);
            case "ln" -> args[0] <= 0 ? Double.NaN : Math.log(args[0]);
            case "log" -> log(args);
            case "exp" -> Math.exp(args[0]);
            case "floor" -> Math.floor(args[0]);
            case "ceil" -> Math.ceil(args[0]);
            case "round" -> Math.rint(args[0]);
            case "sign" -> Math.signum(args[0]);
            case "mod" -> Math.abs(args[1]) < 1e-12 ? Double.NaN : args[0] % args[1];
            case "min" -> minMax(args, true);
            case "max" -> minMax(args, false);
            default -> Double.NaN;
        };
    }

    /** log(x) is base 10. log(x, base) is the change-of-base form. */
    private static double log(double[] args) {
        if (args[0] <= 0) {
            return Double.NaN;
        }
        if (args.length == 1) {
            return Math.log10(args[0]);
        }
        if (args[1] <= 0 || Math.abs(args[1] - 1) < 1e-12) {
            return Double.NaN;
        }
        return Math.log(args[0]) / Math.log(args[1]);
    }

    private static double minMax(double[] args, boolean min) {
        double best = Double.NaN;
        for (double arg : args) {
            if (!Double.isFinite(arg)) {
                continue;
            }
            if (!Double.isFinite(best) || (min ? arg < best : arg > best)) {
                best = arg;
            }
        }
        return best;
    }

    private static boolean known(String name) {
        return switch (name) {
            case "sin", "cos", "tan", "asin", "acos", "atan", "sqrt", "abs", "ln", "log", "exp",
                    "floor", "ceil", "round", "sign", "mod", "min", "max" -> true;
            default -> false;
        };
    }

    private static boolean arityOk(String name, int count) {
        return switch (name) {
            case "atan" -> count == 1 || count == 2;
            case "log" -> count == 1 || count == 2;
            case "mod", "min", "max" -> count >= 2;
            default -> count == 1;
        };
    }

    /**
     * Format a finite value as an integer, a small fraction, or a short decimal.
     * The fraction search stops at denominator 12 so chat stays readable.
     */
    public static String format(double value) {
        if (!Double.isFinite(value)) {
            return "未定义";
        }
        if (Math.abs(value) < 1e-10) {
            return "0";
        }
        String pi = multipleOf(value, Math.PI, "pi");
        if (pi != null) {
            return pi;
        }
        if (Math.abs(value - Math.rint(value)) < 1e-8 && Math.abs(value) < 1e12) {
            return Long.toString(Math.round(value));
        }
        String fraction = fraction(value);
        if (fraction != null) {
            return fraction;
        }
        return String.format(Locale.ROOT, "%.6g", value);
    }

    private static String multipleOf(double value, double unit, String name) {
        double quotient = value / unit;
        if (Math.abs(quotient - Math.rint(quotient)) < 1e-6 && Math.abs(quotient) <= 12 && Math.abs(quotient) >= 1) {
            long k = Math.round(quotient);
            if (k == 1) {
                return name;
            }
            if (k == -1) {
                return "-" + name;
            }
            return k + "*" + name;
        }
        return null;
    }

    private static String fraction(double value) {
        int sign = value < 0 ? -1 : 1;
        double target = Math.abs(value);
        for (int den = 2; den <= 12; den++) {
            int num = (int) Math.round(target * den);
            if (num == 0) {
                continue;
            }
            if (Math.abs(target - (double) num / den) < 1e-6) {
                int g = gcd(num, den);
                num /= g;
                den /= g;
                if (den == 1) {
                    return Integer.toString(sign * num);
                }
                return (sign < 0 ? "-" : "") + num + "/" + den;
            }
        }
        return null;
    }

    private static int gcd(int a, int b) {
        while (b != 0) {
            int t = a % b;
            a = b;
            b = t;
        }
        return Math.abs(a);
    }
}
