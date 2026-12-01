package dev.mathcraft.expression;

/**
 * ExprException is a parse or arity failure that names the source index of the
 * offending character. Callers show {@link #lines()} and must not change the
 * world, because a rejected expression never reaches the sampler.
 */
public final class ExprException extends Exception {
    private final String source;
    private final int index;

    /**
     * ExprException records a human-readable failure at one source index.
     *
     * @param source full expression text the player typed, kept for the caret line
     * @param index  zero-based index of the bad character, clamped when printed
     * @param message reason that already names what was expected
     */
    public ExprException(String source, int index, String message) {
        super(message);
        this.source = source == null ? "" : source;
        this.index = index;
    }

    /** Index in {@link #source()} where the parser stopped, before clamping. */
    public int index() {
        return index;
    }

    /** Original expression text, which may be empty when the failure is a length cap. */
    public String source() {
        return source;
    }

    /**
     * Lines suitable for chat: the reason, the source, and a caret under the
     * failing character. Minecraft chat has no columns, so the caret line is
     * only a guide, but the index in the reason stays exact.
     */
    public java.util.List<String> lines() {
        int at = Math.max(0, Math.min(index, source.length()));
        String caret = " ".repeat(at) + "^";
        return java.util.List.of(getMessage() + "（第 " + (at + 1) + " 个字符）", source, caret);
    }
}
