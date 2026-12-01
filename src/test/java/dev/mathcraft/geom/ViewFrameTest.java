package dev.mathcraft.geom;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * ViewFrameTest checks that a board placed from the player's eyes stays in
 * front of them, above their feet, and inside the conservative view cone.
 */
class ViewFrameTest {
    /** A short sine window keeps nearly 1:1 scale and sits straight ahead. */
    @Test
    void sineBoardIsStraightAheadAndFullyVisible() {
        ViewLimits limits = ViewLimits.minecraftDefault();
        ViewFrame.RelativePose pose = ViewFrame.wall(-10, 10, -1.2, 1.2, 1.62, limits, 1);
        ViewFrame.Placed placed = ViewFrame.placeWall(0, 65, 0, 0, pose);
        assertEquals(1, placed.scale(), 0.02);
        assertEquals(0, placed.x(), 0.05);
        assertTrue(placed.z() > 4);
        assertCorners(placed, -10, 10, -1.2, 1.2, 0, 65, 0, 0f, 1.62, limits);
    }

    /** A tall window may shrink below the requested scale, but every corner stays visible. */
    @Test
    void tallWindowStaysInsideTheCone() {
        ViewLimits limits = ViewLimits.minecraftDefault();
        ViewFrame.RelativePose pose = ViewFrame.wall(-10, 10, -10, 10, 1.62, limits, 2);
        ViewFrame.Placed placed = ViewFrame.placeWall(10, 80, 10, 90, pose);
        assertTrue(placed.scale() <= 2);
        assertCorners(placed, -10, 10, -10, 10, 10, 80, 10, 90f, 1.62, limits);
    }

    private static void assertCorners(ViewFrame.Placed placed, double minX, double maxX, double minY, double maxY,
                                     double eyeX, double eyeY, double eyeZ, float yaw, double eyeHeight,
                                     ViewLimits limits) {
        Vec3 forward = Vec3.fromYaw(yaw);
        for (double x : new double[]{minX, maxX}) {
            for (double y : new double[]{minY, maxY}) {
                double[] world = placed.apply(x, y, 0);
                double dx = world[0] - eyeX;
                double dy = world[1] - eyeY;
                double dz = world[2] - eyeZ;
                double ahead = forward.x() * dx + forward.z() * dz;
                double lateral = Math.hypot(dx - forward.x() * ahead, dz - forward.z() * ahead);
                assertTrue(ahead > 3, "corner is not in front");
                assertTrue(Math.atan2(Math.abs(dy), ahead) <= limits.verticalHalfRadians() + 0.08);
                assertTrue(Math.atan2(lateral, ahead) <= limits.horizontalHalfRadians() + 0.08);
                assertTrue(world[1] >= eyeY - eyeHeight - 0.05, "corner went under the feet");
            }
        }
    }
}
