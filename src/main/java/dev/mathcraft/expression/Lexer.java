package dev.mathcraft.expression;

import java.util.ArrayList;
import java.util.List;

/**
 * Lexer turns one math expression into a flat token list. It accepts the
 * school-text forms used in chat: unicode operators, θ, π and τ, and both
 * ^ and ** for powers. It does not evaluate anything, so a bad character
 * fails here before any world edit is possible.
 */
final class Lexer {
    private final String source;
    private final List<Token> tokens = new ArrayList<>();
    private int index;

    private Lexer(String source) {
        this.source = source;
    }

    /**
     * Tokenize {@code source}. The returned list always ends with an EOF token
     * whose index is the length of the source, so the parser can report
     * "unexpected end" at a real position.
     */
    static List<Token> tokenize(String source) throws ExprException {
        return new Lexer(source).run();
    }

    private List<Token> run() throws ExprException {
        while (index < source.length()) {
            char c = source.charAt(index);
            if (Character.isWhitespace(c)) {
                index++;
                continue;
            }
            int start = index;
            switch (c) {
                case '+', '＋' -> add(Token.Kind.PLUS, "+", start);
                case '-', '−', '–' -> add(Token.Kind.MINUS, "-", start);
                case '*', '×', '·' -> star(start);
                case '/', '÷' -> add(Token.Kind.SLASH, "/", start);
                case '%' -> add(Token.Kind.PERCENT, "%", start);
                case '^' -> add(Token.Kind.CARET, "^", start);
                case '(', '（' -> add(Token.Kind.LPAREN, "(", start);
                case ')', '）' -> add(Token.Kind.RPAREN, ")", start);
                case ',', '，' -> add(Token.Kind.COMMA, ",", start);
                default -> {
                    if (c == '.' || Character.isDigit(c)) {
                        number(start);
                    } else if (isIdentStart(c)) {
                        ident(start);
                    } else {
                        throw new ExprException(source, start, "不能识别的符号「" + c + "」");
                    }
                }
            }
        }
        tokens.add(new Token(Token.Kind.EOF, "", source.length()));
        return tokens;
    }

    private void add(Token.Kind kind, String text, int start) {
        index++;
        tokens.add(new Token(kind, text, start));
    }

    /** `*` is multiply, and `**` is an alternate spelling of `^` so both school habits work. */
    private void star(int start) {
        index++;
        if (index < source.length() && source.charAt(index) == '*') {
            index++;
            tokens.add(new Token(Token.Kind.CARET, "^", start));
            return;
        }
        tokens.add(new Token(Token.Kind.STAR, "*", start));
    }

    private void number(int start) throws ExprException {
        boolean dot = false;
        while (index < source.length()) {
            char c = source.charAt(index);
            if (Character.isDigit(c)) {
                index++;
            } else if (c == '.' && !dot) {
                dot = true;
                index++;
            } else {
                break;
            }
        }
        String text = source.substring(start, index);
        if (text.equals(".")) {
            throw new ExprException(source, start, "这里应该是数字");
        }
        tokens.add(new Token(Token.Kind.NUMBER, text, start));
    }

    private void ident(int start) {
        index++;
        while (index < source.length() && isIdentPart(source.charAt(index))) {
            index++;
        }
        String text = normalize(source.substring(start, index));
        tokens.add(new Token(Token.Kind.IDENT, text, start));
    }

    private static boolean isIdentStart(char c) {
        return Character.isLetter(c) || c == '_' || c == 'θ' || c == 'π' || c == 'τ' || c == 'Θ' || c == 'Π';
    }

    private static boolean isIdentPart(char c) {
        return isIdentStart(c) || Character.isDigit(c);
    }

    /** Fold greek letters and case so `θ`, `Theta` and `theta` share one variable. */
    private static String normalize(String raw) {
        String lower = raw.toLowerCase();
        return switch (lower) {
            case "θ", "ϑ" -> "theta";
            case "π" -> "pi";
            case "τ" -> "tau";
            default -> lower;
        };
    }

    /**
     * One lexeme. {@link Kind} lives inside the token so the parser can name
     * {@code Lexer.Token.Kind} without a second top-level type. A record header
     * cannot see a sibling enum, which is why this is a class.
     */
    static final class Token {
        enum Kind {
            NUMBER, IDENT, PLUS, MINUS, STAR, SLASH, PERCENT, CARET, LPAREN, RPAREN, COMMA, EOF
        }

        private final Kind kind;
        private final String text;
        private final int index;

        Token(Kind kind, String text, int index) {
            this.kind = kind;
            this.text = text;
            this.index = index;
        }

        Kind kind() {
            return kind;
        }

        String text() {
            return text;
        }

        int index() {
            return index;
        }
    }
}
