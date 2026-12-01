package dev.mathcraft.storage;

import dev.mathcraft.MathCraftPlugin;
import dev.mathcraft.canvas.BlockPos;
import dev.mathcraft.canvas.Figure;
import dev.mathcraft.canvas.Paint;
import dev.mathcraft.canvas.Recipe;
import dev.mathcraft.geom.Vec3;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * StorageService writes figures.yml so a restart can rebuild a persisted board
 * or, when persistence is off, put the original blocks back after a crash.
 * Originals are stored per cell. Loading therefore never treats MathCraft's
 * own concrete as the block that delete should restore. Saves are coalesced
 * by a dirty flag flushed on a timer and on shutdown.
 */
public final class StorageService {
    private final MathCraftPlugin plugin;
    private final File file;
    private boolean dirty;

    /** Store figures beside the plugin data folder. The file is created on the first save. */
    public StorageService(MathCraftPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "figures.yml");
    }

    /** Mark the file out of date. The timer and shutdown both call {@link #flush}. */
    public void markDirty() {
        dirty = true;
    }

    /** Write the file when a command changed figures. A no-op when nothing is dirty. */
    public void flush() {
        if (dirty) {
            save();
        }
    }

    /** Write every live figure and preference. Failures are logged and do not throw to the tick loop. */
    public void save() {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("next-number", plugin.canvas().nextNumber());
        int index = 0;
        for (Figure figure : plugin.canvas().all()) {
            String path = "figures." + index++;
            yaml.set(path + ".id", figure.id().toString());
            yaml.set(path + ".number", figure.number());
            yaml.set(path + ".owner", figure.owner().toString());
            yaml.set(path + ".owner-name", figure.ownerName());
            yaml.set(path + ".world", figure.world());
            yaml.set(path + ".origin", List.of(figure.originX(), figure.originY(), figure.originZ()));
            yaml.set(path + ".axis-x", vec(figure.axisX()));
            yaml.set(path + ".axis-y", vec(figure.axisY()));
            yaml.set(path + ".axis-z", vec(figure.axisZ()));
            yaml.set(path + ".scale", figure.scale());
            yaml.set(path + ".window", List.of(figure.minX(), figure.maxX(), figure.minY(), figure.maxY()));
            yaml.set(path + ".expression", figure.recipe().expression);
            yaml.set(path + ".kind", figure.recipe().kind.name());
            yaml.set(path + ".mode", figure.recipe().mode.name());
            yaml.set(path + ".color", figure.recipe().colorName);
            yaml.set(path + ".rgb", figure.recipe().rgb);
            yaml.set(path + ".radius", figure.recipe().radius);
            yaml.set(path + ".step", figure.recipe().step);
            yaml.set(path + ".axes", figure.recipe().axes);
            yaml.set(path + ".grid", figure.recipe().grid);
            yaml.set(path + ".roots", figure.recipe().markRoots);
            yaml.set(path + ".vertex", figure.recipe().markVertex);
            yaml.set(path + ".wall", figure.recipe().wall);
            yaml.set(path + ".max-scale", figure.recipe().maxScale);
            List<String> params = new ArrayList<>();
            for (Map.Entry<String, Double> entry : figure.params().entrySet()) {
                params.add(entry.getKey() + "=" + entry.getValue());
            }
            yaml.set(path + ".params", params);
            List<String> cells = new ArrayList<>();
            for (Map.Entry<BlockPos, Paint> entry : figure.paints().entrySet()) {
                BlockPos pos = entry.getKey();
                cells.add(pos.x() + "," + pos.y() + "," + pos.z() + "\t" + entry.getValue().original()
                        + "\t" + entry.getValue().material());
            }
            yaml.set(path + ".cells", cells);
        }
        int prefIndex = 0;
        for (Map.Entry<UUID, PlayerPrefs.Pref> entry : plugin.prefs().all().entrySet()) {
            String path = "players." + entry.getKey();
            PlayerPrefs.Pref pref = entry.getValue();
            yaml.set(path + ".radius", pref.radius);
            yaml.set(path + ".step", pref.step);
            yaml.set(path + ".scale", pref.scale);
            yaml.set(path + ".speed", pref.speed);
            yaml.set(path + ".color", pref.color);
            yaml.set(path + ".mode", pref.mode == null ? null : pref.mode.name());
            prefIndex++;
        }
        if (prefIndex == 0) {
            yaml.set("players", Map.of());
        }
        try {
            yaml.save(file);
            dirty = false;
        } catch (IOException ex) {
            plugin.getLogger().warning("Could not save figures: " + ex.getMessage());
        }
    }

    /**
     * Load figures.yml. With persistence on, figures are resampled and shown.
     * With persistence off, every saved cell is put back to its original block
     * and the file is cleared, which removes orphans after a crash.
     */
    public void load() {
        if (!file.exists()) {
            return;
        }
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        plugin.canvas().nextNumber(yaml.getInt("next-number", 1));
        ConfigurationSection figures = yaml.getConfigurationSection("figures");
        if (!plugin.config().persist()) {
            restoreAndClear(figures);
            return;
        }
        readPrefs(yaml);
        if (figures == null) {
            return;
        }
        for (String key : figures.getKeys(false)) {
            ConfigurationSection section = figures.getConfigurationSection(key);
            if (section == null) {
                continue;
            }
            Figure figure = readFigure(section);
            if (figure == null) {
                continue;
            }
            rememberCells(figure, section.getStringList("cells"), false);
            plugin.canvas().add(figure);
            String info = plugin.plots().resample(figure);
            plugin.render().show(figure, info, true);
        }
    }

    private void restoreAndClear(ConfigurationSection figures) {
        if (figures != null) {
            for (String key : figures.getKeys(false)) {
                ConfigurationSection section = figures.getConfigurationSection(key);
                if (section == null) {
                    continue;
                }
                Figure figure = readFigure(section);
                if (figure == null) {
                    continue;
                }
                rememberCells(figure, section.getStringList("cells"), true);
            }
        }
        file.delete();
        dirty = false;
    }

    private void rememberCells(Figure figure, List<String> cells, boolean restoreNow) {
        World world = Bukkit.getWorld(figure.world());
        for (String cell : cells) {
            String[] parts = cell.split("\t");
            if (parts.length != 3) {
                continue;
            }
            String[] xyz = parts[0].split(",");
            if (xyz.length != 3) {
                continue;
            }
            BlockPos pos = new BlockPos(Integer.parseInt(xyz[0]), Integer.parseInt(xyz[1]), Integer.parseInt(xyz[2]));
            plugin.ledger().paint(figure.world(), pos.x(), pos.y(), pos.z(), figure.id(), parts[1], parts[2]);
            figure.paints().put(pos, new Paint(parts[1], parts[2]));
            if (restoreNow && world != null) {
                world.getBlockAt(pos.x(), pos.y(), pos.z()).setBlockData(Bukkit.createBlockData(parts[1]), false);
            }
        }
    }

    private Figure readFigure(ConfigurationSection section) {
        try {
            Recipe recipe = new Recipe();
            recipe.expression = section.getString("expression", "y=x");
            recipe.kind = Recipe.Kind.valueOf(section.getString("kind", "CURVE"));
            recipe.mode = Recipe.Mode.valueOf(section.getString("mode", "BLOCK"));
            recipe.colorName = section.getString("color", "red");
            recipe.rgb = section.getInt("rgb", 0xEB4646);
            recipe.radius = section.getDouble("radius", 8);
            recipe.step = section.getDouble("step", 0.25);
            recipe.axes = section.getBoolean("axes", true);
            recipe.grid = section.getBoolean("grid", false);
            recipe.markRoots = section.getBoolean("roots", false);
            recipe.markVertex = section.getBoolean("vertex", true);
            recipe.wall = section.getBoolean("wall", true);
            recipe.maxScale = section.getDouble("max-scale", 2);
            Figure figure = new Figure(UUID.fromString(section.getString("id")), section.getInt("number"),
                    UUID.fromString(section.getString("owner")), section.getString("owner-name", "player"), recipe);
            List<Double> origin = section.getDoubleList("origin");
            List<Double> window = section.getDoubleList("window");
            if (origin.size() == 3 && window.size() == 4) {
                figure.place(section.getString("world", ""), origin.get(0), origin.get(1), origin.get(2),
                        vec(section.getDoubleList("axis-x")), vec(section.getDoubleList("axis-y")),
                        vec(section.getDoubleList("axis-z")), section.getDouble("scale", 1),
                        window.get(0), window.get(1), window.get(2), window.get(3));
            }
            for (String param : section.getStringList("params")) {
                String[] pair = param.split("=", 2);
                if (pair.length == 2) {
                    figure.params().put(pair[0], Double.parseDouble(pair[1]));
                }
            }
            return figure;
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("Skipped a saved figure: " + ex.getMessage());
            return null;
        }
    }

    private void readPrefs(YamlConfiguration yaml) {
        ConfigurationSection players = yaml.getConfigurationSection("players");
        if (players == null) {
            return;
        }
        for (String key : players.getKeys(false)) {
            ConfigurationSection section = players.getConfigurationSection(key);
            if (section == null) {
                continue;
            }
            PlayerPrefs.Pref pref = plugin.prefs().get(UUID.fromString(key));
            if (section.contains("radius")) {
                pref.radius = section.getDouble("radius");
            }
            if (section.contains("step")) {
                pref.step = section.getDouble("step");
            }
            if (section.contains("scale")) {
                pref.scale = section.getDouble("scale");
            }
            if (section.contains("speed")) {
                pref.speed = section.getDouble("speed");
            }
            pref.color = section.getString("color");
            pref.mode = Recipe.Mode.parse(section.getString("mode"));
        }
    }

    private static List<Double> vec(Vec3 vec) {
        return List.of(vec.x(), vec.y(), vec.z());
    }

    private static Vec3 vec(List<Double> values) {
        if (values.size() != 3) {
            return new Vec3(1, 0, 0);
        }
        return new Vec3(values.get(0), values.get(1), values.get(2));
    }
}
