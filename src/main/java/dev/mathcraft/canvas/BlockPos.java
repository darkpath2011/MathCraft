package dev.mathcraft.canvas;

/** BlockPos is one claimed world cell. It does not store the world name; the figure does. */
public record BlockPos(int x, int y, int z) {
}
