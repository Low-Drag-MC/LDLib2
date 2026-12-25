package com.lowdragmc.lowdraglib2.test.uitest;

import com.lowdragmc.lowdraglib2.LDLib2;
import com.lowdragmc.lowdraglib2.client.shader.LDProgramDefineManager;
import com.lowdragmc.lowdraglib2.client.shader.LDShaderHolder;
import com.lowdragmc.lowdraglib2.registry.RegistrationEnvironment;
import com.lowdragmc.lowdraglib2.registry.annotation.LDLRegisterClient;
import com.lowdragmc.lowdraglib2.uitest.ScenarioBuilder;
import com.lowdragmc.lowdraglib2.uitest.ScenarioOptions;
import com.lowdragmc.lowdraglib2.uitest.TestContext;
import com.lowdragmc.lowdraglib2.uitest.UIScenario;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceProvider;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** A shader holder closes each of its programs once, also when a variant did not compile and is the base shader. */
@LDLRegisterClient(name = "shader_holder_close", group = "ldlib2", registry = UIScenario.REGISTRY,
        environment = RegistrationEnvironment.DEV_ONLY)
public class ShaderHolderCloseScenario implements UIScenario {
    // no uniforms: closed twice, a shader with some frees their memory twice and may take the game down
    private static final String SHADER = """
            {
                "vertex": "ldlib2:fast_blit",
                "fragment": "ldlib2:holder_close",
                "attributes": [ "Position" ],
                "samplers": []
            }
            """;
    private static final String FRAGMENT = """
            #version 150
            #ifdef BROKEN
            this does not compile
            #endif
            out vec4 fragColor;
            void main() {
                fragColor = vec4(1.0);
            }
            """;

    @Override
    public void configure(ScenarioOptions options) {
        options.tags("shader");
    }

    @Override
    public void define(ScenarioBuilder s) {
        s.step("close a holder with a working and a broken variant", ShaderHolderCloseScenario::closeHolder);
    }

    private static void closeHolder(TestContext ctx) {
        var provider = provider();
        LDShaderHolder holder;
        try {
            holder = LDShaderHolder.create(provider, LDLib2.id("holder_close"), DefaultVertexFormat.POSITION);
        } catch (Throwable e) {
            throw new AssertionError("the base shader does not compile", e);
        }
        var base = holder.baseInstance;
        var working = holder.getShaderInstance(Set.of("WORKING"), provider);
        ctx.check("the working variant is a shader of its own", working != base);
        ctx.check("the broken variant is the base shader", holder.getShaderInstance(Set.of("BROKEN"), provider) == base);
        ctx.check("its defines are not left for the next shader", !LDProgramDefineManager.hasProgramDefines());
        ctx.check("another broken variant is the base shader too",
                holder.getShaderInstance(Set.of("BROKEN", "WORKING"), provider) == base);
        ctx.check("a variant whose shader is gone is the base shader",
                holder.getShaderInstance(Set.of("GONE"), location -> Optional.empty()) == base);
        ctx.check("nor are the defines of one that is gone", !LDProgramDefineManager.hasProgramDefines());
        ctx.check("a variant compiles after the broken ones",
                holder.getShaderInstance(Set.of("ANOTHER"), provider) != base);

        while (GL11.glGetError() != GL11.GL_NO_ERROR) {}
        holder.close();
        var error = GL11.glGetError();
        ctx.check("closing deletes each program once", error == GL11.GL_NO_ERROR, GL11.GL_NO_ERROR, error);
        ctx.check("the programs are gone", !GL20.glIsProgram(base.getId()) && !GL20.glIsProgram(working.getId()));
        holder.close();
        ctx.check("closing again deletes nothing", GL11.glGetError() == GL11.GL_NO_ERROR);
    }

    private static ResourceProvider provider() {
        var game = Minecraft.getInstance().getResourceManager();
        var served = Map.of(
                LDLib2.id("shaders/core/holder_close.json"), SHADER,
                LDLib2.id("shaders/core/holder_close.fsh"), FRAGMENT);
        var pack = game.getResource(LDLib2.id("shaders/core/fast_blit.json")).orElseThrow().source();
        return location -> {
            var text = served.get(location);
            if (text == null) return game.getResource(location);
            return Optional.of(new Resource(pack, () -> new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8))));
        };
    }
}
