package dev.mathcraft.canvas;

import dev.mathcraft.geom.Sample;
import dev.mathcraft.geom.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Figure is one drawn object: its recipe, the frozen pose in front of the
 * player, the current samples, and every block it has claimed. Parameter
 * animation replaces samples and then asks the renderer to diff the blocks.
 * The pose stays put, so the coordinate axes do not jump while the curve moves.
 * Copies used by undo do not share the sample list or the paint map.
 */
public final class Figure {
    private final UUID id;
    private final int number;
    private final UUID owner;
    private final String ownerName;
    private final Recipe recipe;
    private final Map<String, Double> params = new HashMap<>();
    private final Map<BlockPos, Paint> paints = new LinkedHashMap<>();
    private final List<UUID> displays = new ArrayList<>();
    private String world = "";
    private double originX;
    private double originY;
    private double originZ;
    private Vec3 axisX = new Vec3(1, 0, 0);
    private Vec3 axisY = new Vec3(0, 1, 0);
    private Vec3 axisZ = new Vec3(0, 0, 1);
    private double scale = 1;
    private double minX = -8;
    private double maxX = 8;
    private double minY = -8;
    private double maxY = 8;
    private double minZ;
    private double maxZ;
    private List<Sample> samples = List.of();
    private int cursor;
    private int generation;
    private boolean placed;
    private UUID infoDisplay;

    /**
     * Create an empty figure. The caller fills the pose and samples before
     * the renderer is allowed to touch the world.
     */
    public Figure(UUID id, int number, UUID owner, String ownerName, Recipe recipe) {
        this.id = id;
        this.number = number;
        this.owner = owner;
        this.ownerName = ownerName;
        this.recipe = recipe;
    }

    /** Detached copy for undo. Display entity ids are cleared so a restore spawns new ones. */
    public Figure copy() {
        Figure copy = new Figure(id, number, owner, ownerName, recipe.copy());
        copy.params.putAll(params);
        copy.paints.putAll(paints);
        copy.world = world;
        copy.originX = originX;
        copy.originY = originY;
        copy.originZ = originZ;
        copy.axisX = axisX;
        copy.axisY = axisY;
        copy.axisZ = axisZ;
        copy.scale = scale;
        copy.minX = minX;
        copy.maxX = maxX;
        copy.minY = minY;
        copy.maxY = maxY;
        copy.minZ = minZ;
        copy.maxZ = maxZ;
        copy.samples = new ArrayList<>(samples);
        copy.placed = placed;
        return copy;
    }

    /** Copy the frozen pose and window from another figure so overlays share one board. */
    public void copyPose(Figure other) {
        world = other.world;
        originX = other.originX;
        originY = other.originY;
        originZ = other.originZ;
        axisX = other.axisX;
        axisY = other.axisY;
        axisZ = other.axisZ;
        scale = other.scale;
        minX = other.minX;
        maxX = other.maxX;
        minY = other.minY;
        maxY = other.maxY;
        minZ = other.minZ;
        maxZ = other.maxZ;
        placed = true;
    }

    /**
     * Install a framed pose. Math (0,0,0) sits at the origin and the three
     * axes are the images of math X, Y and Z. Window bounds clip later samples.
     */
    public void place(String worldName, double x, double y, double z, Vec3 xAxis, Vec3 yAxis, Vec3 zAxis,
                      double blocksPerUnit, double minX, double maxX, double minY, double maxY) {
        this.world = worldName;
        this.originX = x;
        this.originY = y;
        this.originZ = z;
        this.axisX = xAxis;
        this.axisY = yAxis;
        this.axisZ = zAxis;
        this.scale = blocksPerUnit;
        this.minX = minX;
        this.maxX = maxX;
        this.minY = minY;
        this.maxY = maxY;
        this.placed = true;
    }

    /**
     * World coordinates of a math point. Scale is applied here, so callers pass
     * raw math units from the sampler.
     */
    public double[] world(double mx, double my, double mz) {
        double sx = mx * scale;
        double sy = my * scale;
        double sz = mz * scale;
        return new double[]{
                originX + axisX.x() * sx + axisY.x() * sy + axisZ.x() * sz,
                originY + axisX.y() * sx + axisY.y() * sy + axisZ.y() * sz,
                originZ + axisX.z() * sx + axisY.z() * sy + axisZ.z() * sz
        };
    }

    /**
     * True when a curve sample should still be drawn. Axes and labels are kept
     * even at the edge. Y is clipped to the frozen window so a parameter sweep
     * cannot build a tower of blocks outside the board the player is looking at.
     */
    public boolean inside(Sample sample) {
        if (sample.role() == Sample.Role.LABEL || sample.role() == Sample.Role.GRID
                || sample.role() == Sample.Role.AXIS_X || sample.role() == Sample.Role.AXIS_Y
                || sample.role() == Sample.Role.AXIS_Z) {
            return true;
        }
        double zMargin = Math.max(1, maxZ - minZ);
        return sample.x() >= minX - 0.2 && sample.x() <= maxX + 0.2
                && sample.y() >= minY - 0.2 && sample.y() <= maxY + 0.2
                && sample.z() >= minZ - zMargin && sample.z() <= maxZ + zMargin;
    }

    /** Bump the generation so queued block jobs from the previous frame do nothing. */
    public int bump() {
        return ++generation;
    }

    public UUID id() {
        return id;
    }

    public int number() {
        return number;
    }

    public UUID owner() {
        return owner;
    }

    public String ownerName() {
        return ownerName;
    }

    public Recipe recipe() {
        return recipe;
    }

    public Map<String, Double> params() {
        return params;
    }

    public Map<BlockPos, Paint> paints() {
        return paints;
    }

    public List<UUID> displays() {
        return displays;
    }

    public String world() {
        return world;
    }

    public double originX() {
        return originX;
    }

    public double originY() {
        return originY;
    }

    public double originZ() {
        return originZ;
    }

    public Vec3 axisX() {
        return axisX;
    }

    public Vec3 axisY() {
        return axisY;
    }

    public Vec3 axisZ() {
        return axisZ;
    }

    public double scale() {
        return scale;
    }

    public double minX() {
        return minX;
    }

    public double maxX() {
        return maxX;
    }

    public double minY() {
        return minY;
    }

    public double maxY() {
        return maxY;
    }

    public void verticalRange(double minZ, double maxZ) {
        this.minZ = minZ;
        this.maxZ = maxZ;
    }

    public double minZ() {
        return minZ;
    }

    public double maxZ() {
        return maxZ;
    }

    public List<Sample> samples() {
        return samples;
    }

    public void samples(List<Sample> samples) {
        this.samples = samples;
        this.cursor = 0;
    }

    public int cursor() {
        return cursor;
    }

    public void cursor(int cursor) {
        this.cursor = cursor;
    }

    public int generation() {
        return generation;
    }

    public boolean placed() {
        return placed;
    }

    public void placed(boolean placed) {
        this.placed = placed;
    }

    public UUID infoDisplay() {
        return infoDisplay;
    }

    public void infoDisplay(UUID infoDisplay) {
        this.infoDisplay = infoDisplay;
    }
}
