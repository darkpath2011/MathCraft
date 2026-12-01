package dev.mathcraft.expression;

import java.util.List;

/**
 * Node is the immutable abstract syntax tree produced by {@link Parser}.
 * Every node keeps the source index of its first character so later arity
 * checks can point at the call that failed instead of at the end of the input.
 */
public sealed interface Node permits Node.Num, Node.Var, Node.Unary, Node.Binary, Node.Call {

    /** Zero-based index of this node's first character in the original source. */
    int position();

    /** Numeric literal, already parsed as a double so the evaluator does no text work. */
    record Num(double value, int position) implements Node {}

    /** Variable or constant name in lower case, resolved later against the environment. */
    record Var(String name, int position) implements Node {}

    /** Unary negation. The operand may itself be a power, so -2^2 stays -(2^2). */
    record Unary(Node inner, int position) implements Node {}

    /** Binary arithmetic operator. Power is right-associative; the other operators are left-associative. */
    record Binary(Op op, Node left, Node right, int position) implements Node {}

    /** Builtin call. The name is lower case and the argument list is never null. */
    record Call(String name, List<Node> args, int position) implements Node {}

    /** Arithmetic operators the parser emits. Negation is a unary node, not an operator here. */
    enum Op {
        ADD, SUB, MUL, DIV, MOD, POW
    }
}
