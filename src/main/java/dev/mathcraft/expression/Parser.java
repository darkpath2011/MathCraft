package dev.mathcraft.expression;

import java.util.ArrayList;
import java.util.List;

/**
 * Parser builds an abstract syntax tree with school-math precedence.
 *
 * Power binds tighter than unary minus, so -2^2 is -(2^2) rather than (-2)^2,
 * and powers associate to the right, so 2^3^2 is 2^(3^2). Juxtaposition such
 * as 3x or 2sin(x) is multiplication at the same level as * and /, which keeps
 * x^2y^2 equal to (x^2)*(y^2) instead of x^(2y^2). The parser rejects unknown
 * trailing tokens and nests deeper than 64 so a long bracket chain cannot blow
 * the call stack. It never evaluates the tree.
 */
final class Parser {
    private static final int MAX_DEPTH = 64;

    private final String source;
    private final List<Lexer.Token> tokens;
    private int cursor;
    private int depth;

    private Parser(String source, List<Lexer.Token> tokens) {
        this.source = source;
        this.tokens = tokens;
    }

    /**
     * Parse a token list that already ends with EOF. Returns the root node.
     * Throws {@link ExprException} without producing a partial tree the caller
     * could sample, so a syntax error cannot leak into the world.
     */
    static Node parse(String source, List<Lexer.Token> tokens) throws ExprException {
        Parser parser = new Parser(source, tokens);
        Node root = parser.parseExpression();
        if (!parser.peek().kind().equals(Lexer.Token.Kind.EOF)) {
            throw parser.error("这里多出来的符号无法继续解析");
        }
        return root;
    }

    private Node parseExpression() throws ExprException {
        Node left = parseTerm();
        while (true) {
            if (match(Lexer.Token.Kind.PLUS)) {
                left = binary(Node.Op.ADD, left, parseTerm());
            } else if (match(Lexer.Token.Kind.MINUS)) {
                left = binary(Node.Op.SUB, left, parseTerm());
            } else {
                return left;
            }
        }
    }

    private Node parseTerm() throws ExprException {
        Node left = parsePow();
        while (true) {
            if (match(Lexer.Token.Kind.STAR)) {
                left = binary(Node.Op.MUL, left, parsePow());
            } else if (match(Lexer.Token.Kind.SLASH)) {
                left = binary(Node.Op.DIV, left, parsePow());
            } else if (match(Lexer.Token.Kind.PERCENT)) {
                left = binary(Node.Op.MOD, left, parsePow());
            } else if (startsPrimary()) {
                left = binary(Node.Op.MUL, left, parsePow());
            } else {
                return left;
            }
        }
    }

    /**
     * A power's base is a primary with optional leading signs. Its exponent is
     * another power, but that exponent does not swallow a following juxtaposed
     * factor; {@link #parseTerm()} owns juxtaposition.
     */
    private Node parsePow() throws ExprException {
        if (match(Lexer.Token.Kind.PLUS)) {
            return parsePow();
        }
        if (match(Lexer.Token.Kind.MINUS)) {
            int at = previous().index();
            return new Node.Unary(parsePow(), at);
        }
        Node base = parsePrimary();
        if (match(Lexer.Token.Kind.CARET)) {
            return binary(Node.Op.POW, base, parsePow());
        }
        return base;
    }

    private Node parsePrimary() throws ExprException {
        if (depth >= MAX_DEPTH) {
            throw error("括号或函数嵌套超过 " + MAX_DEPTH + " 层");
        }
        Lexer.Token token = peek();
        if (match(Lexer.Token.Kind.NUMBER)) {
            try {
                return new Node.Num(Double.parseDouble(token.text()), token.index());
            } catch (NumberFormatException ex) {
                throw new ExprException(source, token.index(), "数字格式无法读取");
            }
        }
        if (match(Lexer.Token.Kind.IDENT)) {
            if (match(Lexer.Token.Kind.LPAREN)) {
                return parseCall(token);
            }
            return new Node.Var(token.text(), token.index());
        }
        if (match(Lexer.Token.Kind.LPAREN)) {
            depth++;
            Node inner = parseExpression();
            depth--;
            if (!match(Lexer.Token.Kind.RPAREN)) {
                throw error("缺少右括号");
            }
            return inner;
        }
        throw error("这里应该是数字、变量或左括号");
    }

    private Node parseCall(Lexer.Token name) throws ExprException {
        depth++;
        List<Node> args = new ArrayList<>();
        if (!peek().kind().equals(Lexer.Token.Kind.RPAREN)) {
            args.add(parseExpression());
            while (match(Lexer.Token.Kind.COMMA)) {
                args.add(parseExpression());
            }
        }
        depth--;
        if (!match(Lexer.Token.Kind.RPAREN)) {
            throw error("函数 " + name.text() + " 缺少右括号");
        }
        if (args.isEmpty()) {
            throw new ExprException(source, name.index(), "函数 " + name.text() + " 至少需要一个参数");
        }
        return new Node.Call(name.text(), List.copyOf(args), name.index());
    }

    private Node binary(Node.Op op, Node left, Node right) {
        return new Node.Binary(op, left, right, left.position());
    }

    private boolean startsPrimary() {
        Lexer.Token.Kind kind = peek().kind();
        return kind == Lexer.Token.Kind.NUMBER || kind == Lexer.Token.Kind.IDENT || kind == Lexer.Token.Kind.LPAREN;
    }

    private boolean match(Lexer.Token.Kind kind) {
        if (peek().kind() != kind) {
            return false;
        }
        cursor++;
        return true;
    }

    private Lexer.Token peek() {
        return tokens.get(cursor);
    }

    private Lexer.Token previous() {
        return tokens.get(cursor - 1);
    }

    private ExprException error(String message) {
        return new ExprException(source, peek().index(), message);
    }
}
