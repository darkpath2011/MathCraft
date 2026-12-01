package dev.mathcraft.canvas;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

/** BlockLedgerTest checks that deleting a figure restores the original block, not another figure's paint. */
class BlockLedgerTest {
    /** The second painter does not overwrite the original, and the last remaining painter is restored. */
    @Test
    void sharedCellRestoresTheEarlierFigureThenTheGround() {
        BlockLedger ledger = new BlockLedger();
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        assertEquals("minecraft:red_concrete",
                ledger.paint("world", 1, 2, 3, first, "minecraft:stone", "minecraft:red_concrete"));
        ledger.paint("world", 1, 2, 3, second, "minecraft:red_concrete", "minecraft:blue_concrete");
        assertEquals("minecraft:stone", ledger.original("world", 1, 2, 3));
        assertEquals("minecraft:red_concrete", ledger.release("world", 1, 2, 3, second));
        assertEquals("minecraft:stone", ledger.release("world", 1, 2, 3, first));
        assertFalse(ledger.claimed("world", 1, 2, 3));
        assertNull(ledger.release("world", 1, 2, 3, first));
    }
}
