package dev.mathcraft.canvas;

/**
 * Paint remembers the block that was in the world before MathCraft, and the
 * block data string MathCraft wants there now. Delete restores {@code original}.
 */
public record Paint(String original, String material) {
}
