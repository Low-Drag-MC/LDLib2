package com.lowdragmc.lowdraglib2.math.noise;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PerlinNoiseTest {

    @Test
    void smoothNoiseAppliesSeedEquallyToAllThreeAxes() {
        double seed = 17.35;
        var seeded = new PerlinNoise(seed);
        var zero = new PerlinNoise(0.0);

        double x = 1.25, y = -2.4, z = 3.7;
        assertEquals(
                zero.smoothNoise(x + seed, y + seed, z + seed),
                seeded.smoothNoise(x, y, z),
                1e-12
        );
    }
}
