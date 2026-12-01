package dev.mathcraft.render;

import dev.mathcraft.geom.Sample;

/**
 * Colors maps a player color word onto a particle RGB and a concrete block.
 * Named dyes use their own concrete so "red" is exactly red concrete. A custom
 * RGB snaps to the nearest dye only for the block; the particle keeps the
 * exact color. Axes and markers ignore the curve color so the coordinate
 * system stays readable while the curve changes.
 */
public final class Colors {
    private Colors() {
    }

    /** One supported name, its particle color, and the block used in block mode. */
    public record Swatch(String name, int rgb, String block, String glow) {
    }

    private static final Swatch[] SWATCHES = {
            swatch("white", 236, 236, 236, "minecraft:white_concrete", "minecraft:sea_lantern"),
            swatch("orange", 230, 120, 40, "minecraft:orange_concrete", "minecraft:shroomlight"),
            swatch("magenta", 190, 70, 180, "minecraft:magenta_concrete", "minecraft:pearlescent_froglight"),
            swatch("light_blue", 90, 180, 220, "minecraft:light_blue_concrete", "minecraft:sea_lantern"),
            swatch("yellow", 240, 200, 40, "minecraft:yellow_concrete", "minecraft:ochre_froglight"),
            swatch("lime", 120, 200, 50, "minecraft:lime_concrete", "minecraft:verdant_froglight"),
            swatch("pink", 230, 140, 170, "minecraft:pink_concrete", "minecraft:pearlescent_froglight"),
            swatch("gray", 90, 90, 90, "minecraft:gray_concrete", "minecraft:sea_lantern"),
            swatch("light_gray", 180, 180, 180, "minecraft:light_gray_concrete", "minecraft:sea_lantern"),
            swatch("cyan", 40, 170, 170, "minecraft:cyan_concrete", "minecraft:sea_lantern"),
            swatch("purple", 140, 70, 190, "minecraft:purple_concrete", "minecraft:pearlescent_froglight"),
            swatch("blue", 50, 80, 190, "minecraft:blue_concrete", "minecraft:sea_lantern"),
            swatch("brown", 120, 80, 50, "minecraft:brown_concrete", "minecraft:shroomlight"),
            swatch("green", 70, 140, 50, "minecraft:green_concrete", "minecraft:verdant_froglight"),
            swatch("red", 220, 60, 55, "minecraft:red_concrete", "minecraft:shroomlight"),
            swatch("black", 30, 30, 30, "minecraft:black_concrete", "minecraft:sea_lantern"),
            swatch("gold", 240, 180, 40, "minecraft:gold_block", "minecraft:ochre_froglight"),
            swatch("aqua", 40, 210, 200, "minecraft:cyan_concrete", "minecraft:sea_lantern")
    };

    /**
     * Parse a name, #RRGGBB, or r,g,b. Unknown text throws IllegalArgumentException
     * with a Chinese reason the command can show directly.
     */
    public static Swatch parse(String text) {
        if (text == null || text.isBlank()) {
            throw new IllegalArgumentException("缺少颜色");
        }
        String key = text.trim().toLowerCase();
        String named = switch (key) {
            case "红" -> "red";
            case "蓝" -> "blue";
            case "绿" -> "green";
            case "黄" -> "yellow";
            case "白" -> "white";
            case "黑" -> "black";
            case "青" -> "cyan";
            case "紫" -> "purple";
            case "橙" -> "orange";
            case "粉" -> "pink";
            case "金" -> "gold";
            default -> key;
        };
        for (Swatch swatch : SWATCHES) {
            if (swatch.name().equals(named)) {
                return swatch;
            }
        }
        int rgb = custom(named);
        Swatch nearest = nearest(rgb);
        return new Swatch(named, rgb, nearest.block(), nearest.glow());
    }

    /** Particle color for a role. Structural roles keep a fixed color. */
    public static int particle(Sample.Role role, int curveRgb) {
        return switch (role) {
            case AXIS_X -> 0xE04040;
            case AXIS_Y -> 0x40C040;
            case AXIS_Z -> 0x4080E0;
            case GRID -> 0xC8C8C8;
            case MARKER -> 0x50C8FF;
            case VERTEX -> 0xFFD040;
            case TANGENT -> 0xFFA040;
            case FILL -> lighten(curveRgb);
            default -> curveRgb;
        };
    }

    /** Block data string for a role in the given mode. Labels are not blocks. */
    public static String block(Sample.Role role, RecipeMode mode, Swatch curve) {
        return switch (role) {
            case GRID -> "minecraft:light_gray_stained_glass";
            case FILL -> curve.block().contains("_concrete")
                    ? curve.block().replace("_concrete", "_stained_glass")
                    : "minecraft:white_stained_glass";
            case AXIS_X -> "minecraft:red_concrete";
            case AXIS_Y -> "minecraft:lime_concrete";
            case AXIS_Z -> "minecraft:blue_concrete";
            case MARKER -> "minecraft:diamond_block";
            case VERTEX -> "minecraft:gold_block";
            case TANGENT -> "minecraft:orange_concrete";
            case LABEL -> "minecraft:air";
            default -> mode == RecipeMode.GLOW ? curve.glow() : curve.block();
        };
    }

    /** Local stand-in so this class does not depend on the canvas recipe type. */
    public enum RecipeMode {
        PARTICLE, BLOCK, GLOW
    }

    private static Swatch swatch(String name, int r, int g, int b, String block, String glow) {
        return new Swatch(name, (r << 16) | (g << 8) | b, block, glow);
    }

    private static int custom(String text) {
        String hex = text.startsWith("#") ? text.substring(1) : text;
        if (hex.matches("[0-9a-f]{6}")) {
            return Integer.parseInt(hex, 16);
        }
        String[] parts = text.split(",");
        if (parts.length == 3) {
            int r = Integer.parseInt(parts[0].trim());
            int g = Integer.parseInt(parts[1].trim());
            int b = Integer.parseInt(parts[2].trim());
            if ((r | g | b) >= 0 && r <= 255 && g <= 255 && b <= 255) {
                return (r << 16) | (g << 8) | b;
            }
        }
        throw new IllegalArgumentException("不认识的颜色 " + text);
    }

    private static Swatch nearest(int rgb) {
        Swatch best = SWATCHES[0];
        int bestDistance = Integer.MAX_VALUE;
        int r = (rgb >> 16) & 255;
        int g = (rgb >> 8) & 255;
        int b = rgb & 255;
        for (Swatch swatch : SWATCHES) {
            int sr = (swatch.rgb() >> 16) & 255;
            int sg = (swatch.rgb() >> 8) & 255;
            int sb = swatch.rgb() & 255;
            int distance = (r - sr) * (r - sr) + (g - sg) * (g - sg) + (b - sb) * (b - sb);
            if (distance < bestDistance) {
                bestDistance = distance;
                best = swatch;
            }
        }
        return best;
    }

    private static int lighten(int rgb) {
        int r = Math.min(255, ((rgb >> 16) & 255) + 60);
        int g = Math.min(255, ((rgb >> 8) & 255) + 60);
        int b = Math.min(255, (rgb & 255) + 60);
        return (r << 16) | (g << 8) | b;
    }
}
