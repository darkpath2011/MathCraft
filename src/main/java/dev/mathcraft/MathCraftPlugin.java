package dev.mathcraft;

import dev.mathcraft.animate.AnimationService;
import dev.mathcraft.canvas.BlockLedger;
import dev.mathcraft.canvas.CanvasManager;
import dev.mathcraft.canvas.Figure;
import dev.mathcraft.command.MathCommand;
import dev.mathcraft.listener.ProtectionListener;
import dev.mathcraft.plot.PlotService;
import dev.mathcraft.render.RenderService;
import dev.mathcraft.storage.MathConfig;
import dev.mathcraft.storage.PlayerPrefs;
import dev.mathcraft.storage.StorageService;

import java.util.ArrayList;

/**
 * MathCraftPlugin boots the math engine, the block renderer, and the command
 * tree. Sampling never touches the world from an async thread; the render tick
 * is the only place particles and queued blocks are submitted. On shutdown,
 * persisted boards keep their blocks and drop holograms, while a server with
 * persistence off puts every claimed cell back.
 */
public final class MathCraftPlugin extends org.bukkit.plugin.java.JavaPlugin {
    private MathConfig config = MathConfig.from(new org.bukkit.configuration.file.YamlConfiguration());
    private final PlayerPrefs prefs = new PlayerPrefs();
    private final BlockLedger ledger = new BlockLedger();
    private final CanvasManager canvas = new CanvasManager();
    private RenderService render;
    private PlotService plots;
    private AnimationService animation;
    private StorageService storage;

    /**
     * Load config, restore saved figures, and start the shared render and
     * animation ticks. One repeating task serves every figure, so a new plot
     * does not register another scheduler.
     */
    @Override
    public void onEnable() {
        saveDefaultConfig();
        reloadLocalConfig();
        render = new RenderService(this, canvas, ledger);
        plots = new PlotService(this);
        animation = new AnimationService(this);
        storage = new StorageService(this);
        render.cleanTaggedEntities();
        storage.load();
        MathCommand commands = new MathCommand(this);
        var command = getCommand("math");
        if (command != null) {
            command.setExecutor(commands);
            command.setTabCompleter(commands);
        }
        getServer().getPluginManager().registerEvents(new ProtectionListener(this), this);
        getServer().getScheduler().runTaskTimer(this, render::tick, 1L, 1L);
        getServer().getScheduler().runTaskTimer(this, animation::tick, 1L, 1L);
        getServer().getScheduler().runTaskTimer(this, storage::flush, 200L, 200L);
        getLogger().info("MathCraft " + getDescription().getVersion() + " enabled");
    }

    /** Stop animation, save, and either keep blocks or restore the world. */
    @Override
    public void onDisable() {
        if (animation != null) {
            animation.stopAll();
        }
        if (storage != null) {
            storage.save();
        }
        if (render == null) {
            return;
        }
        for (Figure figure : new ArrayList<>(canvas.all())) {
            if (config.persist()) {
                render.stripText(figure);
            } else {
                render.erase(figure);
            }
        }
    }

    /** Replace the config snapshot and the undo limit. Live figures stay. */
    public void reloadLocalConfig() {
        reloadConfig();
        config = MathConfig.from(getConfig());
        canvas.undoLimit(config.undoHistory());
    }

    public MathConfig config() {
        return config;
    }

    public PlayerPrefs prefs() {
        return prefs;
    }

    public BlockLedger ledger() {
        return ledger;
    }

    public CanvasManager canvas() {
        return canvas;
    }

    public RenderService render() {
        return render;
    }

    public PlotService plots() {
        return plots;
    }

    public AnimationService animation() {
        return animation;
    }

    public StorageService storage() {
        return storage;
    }
}
