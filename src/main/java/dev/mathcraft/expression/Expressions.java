package dev.mathcraft.expression;

import java.util.Set;

/**
 * Expressions is the front door of the expression module. It enforces the
 * length cap, splits a definition such as y=sin(x) from an equation such as
 * x^2+y^2=25, and returns one checked tree. A failure leaves the world
 * untouched because callers parse on the main thread before scheduling work.
 */
public final class Expressions {
    private Expressions() {
    }

    /**
     * Parsed is a checked tree plus the name on the left of a definition.
     * {@code definedAs} is null for a bare expression. {@code implicit} is true
     * when both sides of '=' were expressions and the tree is their difference.
     */
    public record Parsed(String source, Node node, String definedAs, boolean implicit, Set<String> variables) {
    }

    /**
     * Parse and check {@code source}. {@code maxLength} counts Java chars and
     * rejects anything longer before lexing, which blocks the abuse case of a
     * multi-kilobyte command. The returned tree is safe to evaluate off the
     * server thread because it retains no Bukkit state.
     */
    public static Parsed parse(String source, int maxLength) throws ExprException {
        String text = source == null ? "" : source.trim();
        if (text.isEmpty()) {
            throw new ExprException(text, 0, "表达式是空的");
        }
        if (text.length() > maxLength) {
            throw new ExprException(text, maxLength, "表达式超过 " + maxLength + " 个字符");
        }
        int eq = topLevelEquals(text);
        if (eq < 0) {
            Node node = compile(text);
            return new Parsed(text, node, null, false, Evaluator.variables(node));
        }
        String left = text.substring(0, eq).trim();
        String right = text.substring(eq + 1).trim();
        if (right.isEmpty()) {
            throw new ExprException(text, eq, "等号右边是空的");
        }
        if (topLevelEquals(right) >= 0) {
            throw new ExprException(text, eq, "表达式里只能有一个等号");
        }
        if (left.matches("[A-Za-zθπτΘΠ_][A-Za-z0-9θπτΘΠ_]*")) {
            Node node = compile(right);
            return new Parsed(text, node, normalizeName(left), false, Evaluator.variables(node));
        }
        if (left.isEmpty()) {
            throw new ExprException(text, eq, "等号左边是空的");
        }
        Node difference = new Node.Binary(Node.Op.SUB, compile(left), compile(right), eq);
        return new Parsed(text, difference, null, true, Evaluator.variables(difference));
    }

    /** Lex, parse, and arity-check one side. The exception source is that side only. */
    private static Node compile(String text) throws ExprException {
        Node node = Parser.parse(text, Lexer.tokenize(text));
        new Evaluator().check(node, text);
        return node;
    }

    /** Index of '=' that is not inside parentheses, or -1 when the text is not an equation. */
    private static int topLevelEquals(String text) {
        int depth = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '(' || c == '（') {
                depth++;
            } else if (c == ')' || c == '）') {
                depth = Math.max(0, depth - 1);
            } else if (c == '=' && depth == 0) {
                return i;
            }
        }
        return -1;
    }

    private static String normalizeName(String raw) {
        return switch (raw.toLowerCase()) {
            case "θ", "ϑ" -> "theta";
            case "π" -> "pi";
            case "τ" -> "tau";
            default -> raw.toLowerCase();
        };
    }
}
