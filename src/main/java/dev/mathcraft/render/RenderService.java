package dev.mathcraft.render;

import dev.mathcraft.MathCraftPlugin;
import dev.mathcraft.canvas.BlockLedger;
import dev.mathcraft.canvas.BlockPos;
import dev.mathcraft.canvas.CanvasManager;
import dev.mathcraft.canvas.Figure;
import dev.mathcraft.canvas.Paint;
import dev.mathcraft.canvas.Recipe;
import dev.mathcraft.geom.Sample;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.TextDisplay;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * RenderService turns math samples into particles, blocks, and one text panel.
 * Block animation is a diff: cells the new frame no longer wants are restored,
 * and cells it newly wants are painted. The claim ledger keeps the original
 * block so a later delete cannot leave concrete behind. Particle curves are
 * redrawn on a short timer because dust particles die after about a second.
 * World edits stay on the server thread; this class never samples expressions.
 */
public final class RenderService {
    private final MathCraftPlugin plugin;
    private final CanvasManager canvas;
    private final BlockLedger ledger;
    private final ArrayDeque<Placement> queue = new ArrayDeque<>();
    private int particleTick;

    /**
     * Bind the plugin services. The canvas is read every tick so a figure
     * deleted mid-frame is skipped instead of resurrected by a stale job.
     */
    public RenderService(MathCraftPlugin plugin, CanvasManager canvas, BlockLedger ledger) {
        this.plugin = plugin;
        this.canvas = canvas;
        this.ledger = ledger;
    }

    /**
     * Place the current samples. {@code burst} lets the first frame exceed the
     * steady budget so a curve appears within a second; later animation frames
     * pass false and wait for the queue before advancing.
     */
    public void show(Figure figure, String info, boolean burst) {
        retarget(figure, burst);
        labels(figure, info, true);
    }

    /** Replace blocks to match the current samples, then refresh the info panel text. */
    public void retarget(Figure figure, String info, boolean burst) {
        retarget(figure, burst);
        labels(figure, info, false);
    }

    /**
     * True while this figure still has queued block edits from the current
     * generation. Animation does not advance until the queue catches up, or
     * the blocks from two frames would interleave.
     */
    public boolean busy(Figure figure) {
        for (Placement placement : queue) {
            if (placement.figure.equals(figure.id()) && placement.generation == figure.generation()) {
                return true;
            }
        }
        return false;
    }

    /** Restore every claimed block, remove text, and forget the figure. */
    public void erase(Figure figure) {
        figure.bump();
        List<Map.Entry<BlockPos, Paint>> paints = new ArrayList<>(figure.paints().entrySet());
        figure.paints().clear();
        World world = world(figure);
        for (Map.Entry<BlockPos, Paint> entry : paints) {
            BlockPos pos = entry.getKey();
            String material = ledger.release(figure.world(), pos.x(), pos.y(), pos.z(), figure.id());
            if (world != null && material != null) {
                set(world, pos, material);
            }
        }
        removeText(figure, world);
        canvas.forget(figure);
    }

    /**
     * Put a restored snapshot back into the world using the paints it saved.
     * The caller has already inserted the figure into the canvas.
     */
    public void rebuild(Figure figure, String info) {
        World world = world(figure);
        if (world == null) {
            return;
        }
        for (Map.Entry<BlockPos, Paint> entry : figure.paints().entrySet()) {
            BlockPos pos = entry.getKey();
            ledger.paint(figure.world(), pos.x(), pos.y(), pos.z(), figure.id(),
                    entry.getValue().original(), entry.getValue().material());
            set(world, pos, entry.getValue().material());
        }
        labels(figure, info, true);
    }

    /** Remove holograms but leave blocks. Shutdown uses this when figures are persisted. */
    public void stripText(Figure figure) {
        removeText(figure, world(figure));
    }

    /** Remove MathCraft text displays left behind by a crash before figures respawn. */
    public void cleanTaggedEntities() {
        for (World world : Bukkit.getWorlds()) {
            for (Entity entity : world.getEntities()) {
                if (entity.getScoreboardTags().contains("mathcraft")) {
                    entity.remove();
                }
            }
        }
    }

    /** Per-tick budget: finish queued blocks, and redraw particle curves on the refresh period. */
    public void tick() {
        int budget = Math.max(1, plugin.config().blocksPerTick());
        for (int i = 0; i < budget && !queue.isEmpty(); i++) {
            Placement placement = queue.poll();
            Figure figure = canvas.byId(placement.figure);
            if (figure == null || figure.generation() != placement.generation) {
                continue;
            }
            World world = world(figure);
            if (world != null) {
                remember(figure, placement.pos, placement.material, world);
                set(world, placement.pos, placement.material);
            }
        }
        particleTick++;
        int period = Math.max(1, plugin.config().particleRefreshTicks());
        if (particleTick % period != 0) {
            return;
        }
        List<Figure> figures = canvas.all();
        if (figures.isEmpty()) {
            return;
        }
        int particles = Math.max(1, plugin.config().particlesPerTick());
        int share = Math.max(1, particles / figures.size());
        for (Figure figure : figures) {
            spawnParticles(figure, share);
        }
    }

    private void retarget(Figure figure, boolean burst) {
        int generation = figure.bump();
        Map<BlockPos, String> desired = desiredBlocks(figure);
        List<BlockPos> remove = new ArrayList<>();
        for (BlockPos pos : figure.paints().keySet()) {
            if (!desired.containsKey(pos)) {
                remove.add(pos);
            }
        }
        List<Map.Entry<BlockPos, String>> place = new ArrayList<>();
        for (Map.Entry<BlockPos, String> entry : desired.entrySet()) {
            Paint existing = figure.paints().get(entry.getKey());
            if (existing == null || !existing.material().equals(entry.getValue())) {
                place.add(entry);
            }
        }
        World world = world(figure);
        for (BlockPos pos : remove) {
            figure.paints().remove(pos);
            String material = ledger.release(figure.world(), pos.x(), pos.y(), pos.z(), figure.id());
            if (world != null && material != null) {
                set(world, pos, material);
            }
        }
        int limit = burst ? Math.max(plugin.config().blocksPerTick(), 500) : plugin.config().blocksPerTick();
        int immediate = Math.min(Math.max(0, limit), place.size());
        for (int i = 0; i < place.size(); i++) {
            Map.Entry<BlockPos, String> entry = place.get(i);
            if (i < immediate && world != null) {
                remember(figure, entry.getKey(), entry.getValue(), world);
                set(world, entry.getKey(), entry.getValue());
            } else {
                queue.add(new Placement(figure.id(), generation, entry.getKey(), entry.getValue()));
            }
        }
    }

    private void remember(Figure figure, BlockPos pos, String material, World world) {
        Paint existing = figure.paints().get(pos);
        String original = existing != null ? existing.original() : ledger.original(figure.world(), pos.x(), pos.y(), pos.z());
        if (original == null && world != null) {
            original = world.getBlockAt(pos.x(), pos.y(), pos.z()).getBlockData().getAsString();
        }
        if (original == null) {
            original = "minecraft:air";
        }
        ledger.paint(figure.world(), pos.x(), pos.y(), pos.z(), figure.id(), original, material);
        figure.paints().put(pos, new Paint(original, material));
    }

    /**
     * Blocks the frame should show. Particle-mode curves stay out of this map
     * so only axes, ticks, roots and vertices are solid. Block and glow modes
     * rasterize the curve so steep segments do not leave holes.
     */
    private Map<BlockPos, String> desiredBlocks(Figure figure) {
        Map<BlockPos, RoleCell> cells = new LinkedHashMap<>();
        Colors.Swatch swatch = Colors.parse(figure.recipe().colorName);
        Colors.RecipeMode mode = switch (figure.recipe().mode) {
            case PARTICLE -> Colors.RecipeMode.PARTICLE;
            case GLOW -> Colors.RecipeMode.GLOW;
            case BLOCK -> Colors.RecipeMode.BLOCK;
        };
        List<Sample> curves = new ArrayList<>();
        for (Sample sample : figure.samples()) {
            if (!figure.inside(sample) || sample.role() == Sample.Role.LABEL) {
                continue;
            }
            boolean structural = sample.role() != Sample.Role.CURVE && sample.role() != Sample.Role.FILL
                    && sample.role() != Sample.Role.TANGENT;
            if (!structural && figure.recipe().mode == Recipe.Mode.PARTICLE) {
                continue;
            }
            if (sample.role() == Sample.Role.CURVE) {
                curves.add(sample);
            }
            paintCell(figure, cells, sample, swatch, mode);
        }
        if (figure.recipe().mode != Recipe.Mode.PARTICLE) {
            for (int i = 1; i < curves.size(); i++) {
                Sample previous = curves.get(i - 1);
                Sample current = curves.get(i);
                if (gap(previous, current) > 1.6) {
                    continue;
                }
                connect(figure, cells, previous, current, swatch, mode);
            }
        }
        Map<BlockPos, String> materials = new LinkedHashMap<>();
        for (Map.Entry<BlockPos, RoleCell> entry : cells.entrySet()) {
            materials.put(entry.getKey(), entry.getValue().material);
        }
        return materials;
    }

    private void paintCell(Figure figure, Map<BlockPos, RoleCell> cells, Sample sample,
                           Colors.Swatch swatch, Colors.RecipeMode mode) {
        double[] at = figure.world(sample.x(), sample.y(), sample.z());
        BlockPos pos = new BlockPos((int) Math.floor(at[0]), (int) Math.floor(at[1]), (int) Math.floor(at[2]));
        String material = Colors.block(sample.role(), mode, swatch);
        RoleCell existing = cells.get(pos);
        if (existing == null || sample.role().priority() >= existing.priority) {
            cells.put(pos, new RoleCell(sample.role().priority(), material));
        }
    }

    private void connect(Figure figure, Map<BlockPos, RoleCell> cells, Sample from, Sample to,
                         Colors.Swatch swatch, Colors.RecipeMode mode) {
        double[] a = figure.world(from.x(), from.y(), from.z());
        double[] b = figure.world(to.x(), to.y(), to.z());
        int x0 = (int) Math.floor(a[0]);
        int y0 = (int) Math.floor(a[1]);
        int z0 = (int) Math.floor(a[2]);
        int x1 = (int) Math.floor(b[0]);
        int y1 = (int) Math.floor(b[1]);
        int z1 = (int) Math.floor(b[2]);
        int steps = Math.max(Math.abs(x1 - x0), Math.max(Math.abs(y1 - y0), Math.abs(z1 - z0)));
        String material = Colors.block(Sample.Role.CURVE, mode, swatch);
        for (int i = 0; i <= steps; i++) {
            double t = steps == 0 ? 0 : i / (double) steps;
            BlockPos pos = new BlockPos(
                    (int) Math.round(x0 + (x1 - x0) * t),
                    (int) Math.round(y0 + (y1 - y0) * t),
                    (int) Math.round(z0 + (z1 - z0) * t));
            RoleCell existing = cells.get(pos);
            if (existing == null || Sample.Role.CURVE.priority() >= existing.priority) {
                cells.put(pos, new RoleCell(Sample.Role.CURVE.priority(), material));
            }
        }
    }

    private void spawnParticles(Figure figure, int share) {
        if (figure.recipe().mode != Recipe.Mode.PARTICLE) {
            return;
        }
        World world = world(figure);
        if (world == null) {
            return;
        }
        List<Sample> samples = figure.samples();
        if (samples.isEmpty()) {
            return;
        }
        int spawned = 0;
        int guard = 0;
        while (spawned < share && guard < samples.size()) {
            int index = Math.floorMod(figure.cursor(), samples.size());
            figure.cursor(index + 1);
            guard++;
            Sample sample = samples.get(index);
            if (sample.role() == Sample.Role.LABEL || !figure.inside(sample)) {
                continue;
            }
            double[] at = figure.world(sample.x(), sample.y(), sample.z());
            int rgb = Colors.particle(sample.role(), figure.recipe().rgb);
            float size = sample.role() == Sample.Role.CURVE ? 1.35f : 0.9f;
            world.spawnParticle(Particle.DUST, at[0] + 0.5, at[1] + 0.5, at[2] + 0.5,
                    1, 0, 0, 0, 0,
                    new Particle.DustOptions(Color.fromRGB((rgb >> 16) & 255, (rgb >> 8) & 255, rgb & 255), size),
                    true);
            spawned++;
        }
    }

    private void labels(Figure figure, String info, boolean rebuildStatic) {
        World world = world(figure);
        if (world == null) {
            return;
        }
        if (rebuildStatic) {
            removeText(figure, world);
            for (Sample sample : figure.samples()) {
                if (sample.role() != Sample.Role.LABEL || sample.label().isBlank()) {
                    continue;
                }
                double[] at = figure.world(sample.x(), sample.y(), sample.z());
                TextDisplay display = spawnText(world, at[0] + 0.5, at[1] + 0.6, at[2] + 0.5,
                        Component.text(sample.label(), NamedTextColor.WHITE), 1.2f);
                figure.displays().add(display.getUniqueId());
            }
        }
        double[] anchor = figure.world(figure.maxX(), figure.maxY(), 0);
        Component text = Component.text(info == null ? figure.recipe().expression : info, NamedTextColor.WHITE);
        Entity existing = figure.infoDisplay() == null ? null : world.getEntity(figure.infoDisplay());
        if (existing instanceof TextDisplay display && !rebuildStatic) {
            display.text(text);
            return;
        }
        if (existing != null) {
            existing.remove();
        }
        float size = (float) Math.max(1.4, Math.min(3.5, figure.scale() * 1.6));
        TextDisplay display = spawnText(world, anchor[0] + 1.2, anchor[1], anchor[2], text, size);
        figure.infoDisplay(display.getUniqueId());
    }

    private TextDisplay spawnText(World world, double x, double y, double z, Component text, float size) {
        return world.spawn(new Location(world, x, y, z), TextDisplay.class, entity -> {
            entity.text(text);
            entity.setBillboard(Display.Billboard.CENTER);
            entity.setSeeThrough(true);
            entity.setShadowed(true);
            entity.setDefaultBackground(false);
            entity.setBackgroundColor(Color.fromARGB(150, 12, 16, 20));
            entity.setAlignment(TextDisplay.TextAlignment.LEFT);
            entity.addScoreboardTag("mathcraft");
            entity.setPersistent(false);
            entity.setTransformation(new Transformation(
                    new Vector3f(0, 0, 0),
                    new Quaternionf(),
                    new Vector3f(size, size, size),
                    new Quaternionf()));
        });
    }

    private void removeText(Figure figure, World world) {
        if (world != null) {
            for (UUID id : figure.displays()) {
                Entity entity = world.getEntity(id);
                if (entity != null) {
                    entity.remove();
                }
            }
            if (figure.infoDisplay() != null) {
                Entity info = world.getEntity(figure.infoDisplay());
                if (info != null) {
                    info.remove();
                }
            }
        }
        figure.displays().clear();
        figure.infoDisplay(null);
    }

    private static void set(World world, BlockPos pos, String material) {
        Block block = world.getBlockAt(pos.x(), pos.y(), pos.z());
        block.setBlockData(Bukkit.createBlockData(material), false);
    }

    private static World world(Figure figure) {
        return figure.world() == null || figure.world().isBlank() ? null : Bukkit.getWorld(figure.world());
    }

    private static double gap(Sample left, Sample right) {
        double dx = left.x() - right.x();
        double dy = left.y() - right.y();
        double dz = left.z() - right.z();
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    private record RoleCell(int priority, String material) {
    }

    private record Placement(UUID figure, int generation, BlockPos pos, String material) {
    }
}
