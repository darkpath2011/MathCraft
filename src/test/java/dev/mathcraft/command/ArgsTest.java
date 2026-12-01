package dev.mathcraft.command;

import dev.mathcraft.canvas.Recipe;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * ArgsTest checks that a mode word in a draw command selects the renderer and
 * stays out of the expression. Joining it onto y=x^2 would make the parser
 * reject a command the player meant as a display choice.
 */
class ArgsTest {
    /**
     * A trailing 方块 or a leading particle selects the mode and leaves the formula intact.
     * Omitting the word leaves the mode option empty so the player default still applies.
     */
    @Test
    void modeWordIsNotPartOfTheExpression() {
        Args blocks = Args.parse(new String[]{"y=x^2", "方块"});
        assertEquals("y=x^2", blocks.expression());
        assertEquals(Recipe.Mode.BLOCK, Recipe.Mode.parse(blocks.option("mode")));

        Args particles = Args.parse(new String[]{"粒子", "y=sin(x)"});
        assertEquals("y=sin(x)", particles.expression());
        assertEquals(Recipe.Mode.PARTICLE, Recipe.Mode.parse(particles.option("mode")));

        Args omitted = Args.parse(new String[]{"y=x^2"});
        assertNull(omitted.option("mode"));
    }
}
