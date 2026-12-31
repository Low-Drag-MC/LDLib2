package com.lowdragmc.lowdraglib2.uitest;

import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Where the world is seen from while a scenario has moved the camera away from the player, with
 * {@link ScenarioBuilder#camera}. Read by a mixin on the game's camera. Render thread only.
 */
public final class HarnessCamera {

    /** @param fov vertical field of view in degrees, {@code 0} for the player's own */
    public record View(Vec3 position, float yaw, float pitch, double fov) {

        /** The view from {@code from} with {@code to} in its middle. */
        public static View between(Vec3 from, Vec3 to, double fov) {
            var way = to.subtract(from);
            return new View(from, (float) Math.toDegrees(Math.atan2(-way.x, way.z)),
                    (float) -Math.toDegrees(Math.atan2(way.y, Math.hypot(way.x, way.z))), fov);
        }
    }

    @Nullable
    private static View view;

    private HarnessCamera() {
    }

    /** The view in place of the player's, or {@code null}. */
    @Nullable
    public static View view() {
        return view;
    }

    static void set(@Nullable View view) {
        HarnessCamera.view = view;
    }
}
