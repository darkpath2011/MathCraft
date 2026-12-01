package dev.mathcraft.geom;

/**
 * Vec3 is a small immutable vector used by framing and by tests that must not
 * load Bukkit. The Minecraft yaw convention is encoded in {@link #fromYaw(float)}:
 * yaw 0 looks toward +Z, and yaw increases clockwise when viewed from above.
 */
public record Vec3(double x, double y, double z) {
    /** World up, shared by every placement because graphs are not rolled. */
    public static final Vec3 UP = new Vec3(0, 1, 0);

    /** Sum of this vector and {@code other}. Neither input is modified. */
    public Vec3 add(Vec3 other) {
        return new Vec3(x + other.x, y + other.y, z + other.z);
    }

    /** Scalar multiply. A negative scale reverses the vector. */
    public Vec3 scale(double factor) {
        return new Vec3(x * factor, y * factor, z * factor);
    }

    /** Standard right-handed cross product. Used to derive the player's right-hand axis. */
    public Vec3 cross(Vec3 other) {
        return new Vec3(
                y * other.z - z * other.y,
                z * other.x - x * other.z,
                x * other.y - y * other.x);
    }

    /** Dot product, used by tests to check that a point sits in front of the eyes. */
    public double dot(Vec3 other) {
        return x * other.x + y * other.y + z * other.z;
    }

    /** Euclidean length. Zero for the zero vector. */
    public double length() {
        return Math.sqrt(dot(this));
    }

    /**
     * Unit vector in the same direction. A near-zero input becomes +Z so a
     * player looking straight up still gets a defined "forward" on the ground.
     */
    public Vec3 normalize() {
        double len = length();
        if (len < 1e-8) {
            return new Vec3(0, 0, 1);
        }
        return scale(1.0 / len);
    }

    /**
     * Horizontal look direction for a Minecraft yaw in degrees. Pitch is
     * ignored on purpose: the figure is placed in front of the body, not along
     * a ray into the floor when the player looks down.
     */
    public static Vec3 fromYaw(float yawDegrees) {
        double yaw = Math.toRadians(yawDegrees);
        return new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
    }
}
