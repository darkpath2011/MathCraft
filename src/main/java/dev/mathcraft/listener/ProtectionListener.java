package dev.mathcraft.listener;

import dev.mathcraft.MathCraftPlugin;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;

/**
 * ProtectionListener cancels breaks and placements on cells the ledger still
 * claims. A block animation would otherwise lose blocks to a stray punch, and
 * delete would restore the wrong original. Admins bypass it. The check is
 * skipped when board-protect is off.
 */
public final class ProtectionListener implements Listener {
    private final MathCraftPlugin plugin;

    /** Listen with the plugin that owns the ledger and the config flag. */
    public ProtectionListener(MathCraftPlugin plugin) {
        this.plugin = plugin;
    }

    /** Keep claimed cells intact for players who are not admins. */
    @EventHandler(ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        guard(event.getPlayer(), event.getBlock(), event);
    }

    /** Keep players from building into a live figure. */
    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        guard(event.getPlayer(), event.getBlock(), event);
    }

    private void guard(Player player, Block block, org.bukkit.event.Cancellable event) {
        if (!plugin.config().boardProtect() || player.hasPermission("mathcraft.admin")) {
            return;
        }
        String world = block.getWorld().getName();
        if (!plugin.ledger().claimed(world, block.getX(), block.getY(), block.getZ())) {
            return;
        }
        event.setCancelled(true);
        player.sendMessage(net.kyori.adventure.text.Component.text("[Math] 这块方块属于函数图像", net.kyori.adventure.text.format.NamedTextColor.RED));
    }
}
