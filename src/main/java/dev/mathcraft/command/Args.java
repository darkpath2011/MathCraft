package dev.mathcraft.command;

import dev.mathcraft.canvas.Recipe;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Args splits a math subcommand into an expression and options. Tokens that
 * start a known flag are options. A token such as -2:3 is an interval, not a
 * flag, because players write domains that begin with a minus sign. Expression
 * tokens are joined without spaces so "y = sin(x)" becomes y=sin(x). A bare
 * mode word such as block, particle, 方块, or 粒子 is stored as the mode option
 * and left out of that join, so it selects the renderer instead of breaking
 * the expression.
 */
public final class Args {
    private final String expression;
    private final List<String> parts;
    private final Map<String, String> options;
    private final Set<String> flags;

    private Args(String expression, List<String> parts, Map<String, String> options, Set<String> flags) {
        this.expression = expression;
        this.parts = parts;
        this.options = options;
        this.flags = flags;
    }

    /**
     * Parse everything after the subcommand. Unknown letter-flags are ignored
     * so a typo cannot be glued onto the expression and fail the parser later
     * with a confusing caret. A mode word anywhere in the list wins over an
     * earlier one, and also over a missing --mode flag.
     */
    public static Args parse(String[] args) {
        List<String> parts = new ArrayList<>();
        Map<String, String> options = new HashMap<>();
        java.util.HashSet<String> flags = new java.util.HashSet<>();
        for (int i = 0; i < args.length; i++) {
            String token = args[i];
            if (Recipe.Mode.parse(token) != null) {
                options.put("mode", token);
                continue;
            }
            if (token.startsWith("--") && token.contains("=")) {
                String[] pair = token.split("=", 2);
                options.put(pair[0].substring(2).toLowerCase(Locale.ROOT), pair[1]);
                continue;
            }
            if (token.equals("--grid") || token.equals("--axes") || token.equals("--flat") || token.equals("--bare")) {
                flags.add(token.substring(2));
                continue;
            }
            if (token.equals("--fill")) {
                flags.add("fill");
                if (i + 1 < args.length && !isLetterFlag(args[i + 1])) {
                    options.put("fill", args[++i]);
                }
                continue;
            }
            String key = flagKey(token);
            if (key != null) {
                if (i + 1 < args.length) {
                    options.put(key, args[++i]);
                }
                continue;
            }
            if (token.matches("[+-]?\\d+(?:\\.\\d+)?:[+-]?\\d+(?:\\.\\d+)?")) {
                options.put("interval", token);
                continue;
            }
            if (isLetterFlag(token)) {
                continue;
            }
            parts.add(token);
        }
        return new Args(String.join("", parts), List.copyOf(parts), options, Set.copyOf(flags));
    }

    public String expression() {
        return expression;
    }

    public List<String> parts() {
        return parts;
    }

    public boolean flag(String name) {
        return flags.contains(name);
    }

    public String option(String name) {
        return options.get(name);
    }

    /** Numeric option, or null when it is missing or not a number. */
    public Double decimal(String name) {
        String text = options.get(name);
        if (text == null) {
            return null;
        }
        try {
            return Double.parseDouble(text);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static String flagKey(String token) {
        return switch (token) {
            case "-r" -> "r";
            case "-t" -> "t";
            case "--step" -> "step";
            case "--color" -> "color";
            case "--mode" -> "mode";
            case "--origin" -> "origin";
            case "--scale" -> "scale";
            default -> null;
        };
    }

    private static boolean isLetterFlag(String token) {
        return token.startsWith("--") || (token.startsWith("-") && token.length() == 2 && Character.isLetter(token.charAt(1)));
    }
}
