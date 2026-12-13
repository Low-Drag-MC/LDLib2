package com.lowdragmc.lowdraglib2.test.uitest;

import com.lowdragmc.lowdraglib2.gui.ui.elements.Scene;
import com.lowdragmc.lowdraglib2.registry.RegistrationEnvironment;
import com.lowdragmc.lowdraglib2.registry.annotation.LDLRegisterClient;
import com.lowdragmc.lowdraglib2.uitest.UIScenario;
import net.minecraft.world.level.Level;

/** {@link SceneBlockHookScenario} with the hook's offsets and tints baked into the compiled cache. */
@LDLRegisterClient(name = "scene_block_hook_cached", group = "ldlib2", registry = UIScenario.REGISTRY,
        environment = RegistrationEnvironment.DEV_ONLY)
public class SceneBlockHookCachedScenario extends SceneBlockHookScenario {

    @Override
    protected Scene createScene(Scene scene, Level world) {
        return scene.useCacheBuffer().createScene(world);
    }
}
