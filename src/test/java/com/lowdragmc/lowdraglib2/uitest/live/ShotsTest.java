package com.lowdragmc.lowdraglib2.uitest.live;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ShotsTest {

    private static Shots of(String json) {
        return LiveRequest.of("shots", JsonParser.parseString(json).getAsJsonObject()).shots();
    }

    @Test
    void anEmptyRequestIsWhatThePlayerSeesNow() {
        var shots = LiveRequest.of("shots", new JsonObject()).shots();
        assertEquals(new Shots(List.of(), List.of(0.0), List.of(new Shots.Shot("player", null)), null), shots);
    }

    @Test
    void camerasAreNamedAndAimed() {
        var shots = of("""
                {"commands": ["/say a", "say b"], "at": [0, 12.5], "player": [1, 2, 3], "cameras": [
                  {"name": "south", "from": [0, 0, 0], "to": [0, 0, 5], "fov": 40},
                  {"from": [0, 0, 0], "to": [0, -1, 0]},
                  {"from": [1, 1, 1], "yaw": 30, "pitch": -10}]}""");
        assertEquals(List.of("say a", "say b"), shots.commands());
        assertEquals(List.of(0.0, 12.5), shots.times());
        assertEquals(new Vec3(1, 2, 3), shots.player());
        var south = shots.cameras().get(0);
        assertEquals("south", south.name());
        assertEquals(0, south.view().yaw(), 1e-4);
        assertEquals(0, south.view().pitch(), 1e-4);
        assertEquals(40, south.view().fov());
        assertEquals("camera2", shots.cameras().get(1).name());
        assertEquals(90, shots.cameras().get(1).view().pitch(), 1e-4);
        assertEquals(30, shots.cameras().get(2).view().yaw());
        assertEquals(-10, shots.cameras().get(2).view().pitch());
    }

    @Test
    void oneValueStandsForAListOfOne() {
        var shots = of("{\"commands\": \"time set day\", \"at\": 40}");
        assertEquals(List.of("time set day"), shots.commands());
        assertEquals(List.of(40.0), shots.times());
        assertNull(shots.player());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"at\": [100, 50]}",
            "{\"at\": [-1]}",
            "{\"at\": [NaN]}",
            "{\"at\": [1e999]}",
            "{\"player\": [1, 2]}",
            "{\"player\": \"here\"}",
            "{\"cameras\": [{\"to\": [0, 0, 0]}]}",
            "{\"camera\": []}",
            "{\"world\": \"new\"}"})
    void nonsenseIsNamed(String json) {
        assertThrows(IllegalArgumentException.class, () -> of(json));
    }
}
