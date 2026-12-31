package com.lowdragmc.lowdraglib2.uitest.live;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.lowdragmc.lowdraglib2.uitest.HarnessCamera;
import com.lowdragmc.lowdraglib2.uitest.ScenarioBuilder;
import com.lowdragmc.lowdraglib2.uitest.ScenarioOptions;
import com.lowdragmc.lowdraglib2.uitest.ServerContext;
import com.lowdragmc.lowdraglib2.uitest.UIScenario;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.ParseBox;
import net.minecraft.commands.ParseContext;
import net.minecraft.network.chat.Component;
import net.minecraft.server.permissions.PermissionSet;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.ClientCommandHandler;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/**
 * A scenario made of a request: run some commands in an empty world, then take a screenshot from each camera at each of
 * the given moments. Time is held in between, so every camera sees the same instant and a repeated request sees the
 * same ones again.
 *
 * @param commands run in order at time 0, by the player, with all permissions; client commands too
 * @param times    milliseconds of game time after the commands, ascending
 * @param player   where the player stands, {@code null} for the world's spawn. Only chunks around them are loaded
 */
record Shots(List<String> commands, List<Double> times, List<Shot> cameras, @Nullable Vec3 player) implements UIScenario {

    /** @param view {@code null} for what the player sees */
    record Shot(String name, @Nullable HarnessCamera.View view) {
    }

    /** @throws IllegalArgumentException naming what is wrong with the request */
    static Shots of(JsonObject request) {
        var commands = new ArrayList<String>();
        for (var command : array(request, "commands")) commands.add(command.getAsString().replaceFirst("^/", ""));
        var times = new ArrayList<Double>();
        for (var time : array(request, "at")) times.add(time.getAsDouble());
        if (times.isEmpty()) times.add(0.0);
        for (int i = 0; i < times.size(); i++) {
            if (!(times.get(i) >= (i == 0 ? 0 : times.get(i - 1))) || times.get(i).isInfinite()) throw new IllegalArgumentException("\"at\" must be ascending milliseconds from 0");
        }
        var cameras = new ArrayList<Shot>();
        for (var element : array(request, "cameras")) {
            var camera = element.getAsJsonObject();
            var name = camera.has("name") ? camera.get("name").getAsString() : "camera" + (cameras.size() + 1);
            var from = point(camera, "from");
            if (from == null) throw new IllegalArgumentException("camera '" + name + "' needs \"from\": [x, y, z]");
            var to = point(camera, "to");
            double fov = number(camera, "fov");
            cameras.add(new Shot(name, to != null ? HarnessCamera.View.between(from, to, fov)
                    : new HarnessCamera.View(from, (float) number(camera, "yaw"), (float) number(camera, "pitch"), fov)));
        }
        if (cameras.isEmpty()) cameras.add(new Shot("player", null));
        return new Shots(commands, times, cameras, point(request, "player"));
    }

    private static JsonArray array(JsonObject object, String name) {
        var value = object.get(name);
        if (value == null) return new JsonArray();
        if (value.isJsonArray()) return value.getAsJsonArray();
        var single = new JsonArray();
        single.add(value);
        return single;
    }

    private static double number(JsonObject object, String name) {
        return object.has(name) ? object.get(name).getAsDouble() : 0;
    }

    @Nullable
    private static Vec3 point(JsonObject object, String name) {
        JsonElement value = object.get(name);
        if (value == null) return null;
        if (!value.isJsonArray() || value.getAsJsonArray().size() != 3) {
            throw new IllegalArgumentException("\"" + name + "\" must be [x, y, z]");
        }
        var numbers = value.getAsJsonArray();
        return new Vec3(numbers.get(0).getAsDouble(), numbers.get(1).getAsDouble(), numbers.get(2).getAsDouble());
    }

    @Override
    public void configure(ScenarioOptions options) {
        options.defaultTimeoutMs(20_000).scenarioTimeoutMs(600_000).defaultSettleMs(0);
    }

    @Override
    public void define(ScenarioBuilder s) {
        if (player != null) s.teleportPlayer(player.x, player.y, player.z, 0, 0);
        // the world has to arrive while time still runs
        s.ticks(10);
        cameras.forEach(shot -> look(s, shot));
        s.holdTime();
        for (var command : commands) {
            var done = new boolean[1];
            s.step("/" + command, ctx -> done[0] = runOnClient(command));
            s.server("/" + command + " on the server", sc -> {
                if (!done[0]) run(sc, command);
            });
        }
        // what the server sent has to reach the client, which happens in real time
        s.settleMs(100).log("time 0");
        double now = 0;
        for (double time : times) {
            if (time > now) s.stepTime(time - now);
            now = time;
            for (var shot : cameras) {
                look(s, shot);
                s.screenshot("%s_%sms".formatted(shot.name(), time == Math.rint(time) ? String.valueOf((long) time) : String.valueOf(time)));
            }
        }
    }

    private static void look(ScenarioBuilder s, Shot shot) {
        if (shot.view() == null) {
            s.cameraBack();
        } else {
            s.camera(shot.view());
        }
    }

    /** @return {@code false} if the client has no such command */
    private static boolean runOnClient(String command) {
        try {
            ClientCommandHandler.getDispatcher().execute(command, ClientCommandHandler.getSource());
            return true;
        } catch (CommandSyntaxException e) {
            var unknown = CommandSyntaxException.BUILT_IN_EXCEPTIONS;
            if (e.getType() == unknown.dispatcherUnknownCommand() || e.getType() == unknown.dispatcherUnknownArgument()) return false;
            throw new IllegalStateException("/" + command + " failed: " + e.getMessage(), e);
        }
    }

    /** Runs a command as the player and fails the step, with what the command said, if it did not succeed. */
    private static void run(ServerContext sc, String command) {
        var said = new ArrayList<String>();
        var outcomes = new HashSet<Boolean>();
        var player = sc.player();
        var source = new CommandSourceStack(new Listener(said::add), player.position(), player.getRotationVector(), player.level(), PermissionSet.ALL_PERMISSIONS,
                sc.server(), player)
                .withCallback((success, result) -> outcomes.add(success));
        var parsed = sc.server().getCommands().parseBox().parse(command, ParseContext.of(source));
        Commands.performCommand(source, parsed, command);
        // no outcome at all is none to complain about: a function without a return value has none
        if (!isComplete(parsed) || outcomes.equals(Set.of(false))) {
            throw new IllegalStateException("/" + command + " failed" + (said.isEmpty() ? ", and did not say why" : ": " + String.join(" / ", said)));
        }
    }

    private static boolean isComplete(ParseBox.Result parsed) {
        try {
            parsed.unpack();
            return true;
        } catch (CommandSyntaxException e) {
            return false;
        }
    }

    private record Listener(Consumer<String> messages) implements CommandSource {
        @Override
        public void sendSystemMessage(Component component) {
            messages.accept(component.getString());
        }

        @Override
        public boolean acceptsSuccess() {
            return true;
        }

        @Override
        public boolean acceptsFailure() {
            return true;
        }

        @Override
        public boolean shouldInformAdmins() {
            return false;
        }
    }
}
