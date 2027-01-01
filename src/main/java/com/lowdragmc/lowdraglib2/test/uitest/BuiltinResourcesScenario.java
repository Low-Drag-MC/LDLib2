package com.lowdragmc.lowdraglib2.test.uitest;

import com.lowdragmc.lowdraglib2.editor.resource.BuiltinResourceProvider;
import com.lowdragmc.lowdraglib2.editor.resource.IResourcePath;
import com.lowdragmc.lowdraglib2.registry.RegistrationEnvironment;
import com.lowdragmc.lowdraglib2.registry.annotation.LDLRegisterClient;
import com.lowdragmc.lowdraglib2.test.noddegraphtoolkit.TestGraphResource;
import com.lowdragmc.lowdraglib2.uitest.ScenarioBuilder;
import com.lowdragmc.lowdraglib2.uitest.UIScenario;
import net.minecraft.nbt.CompoundTag;

/** Resources that are made once somebody asks for them, next to those that are there from the start. */
@LDLRegisterClient(name = "builtin_resources", group = "ldlib2", registry = UIScenario.REGISTRY,
        environment = RegistrationEnvironment.DEV_ONLY)
public class BuiltinResourcesScenario implements UIScenario {
    @Override
    public void define(ScenarioBuilder s) {
        s.step("ask for them", ctx -> {
            var made = new int[1];
            var provider = new BuiltinResourceProvider<CompoundTag>("uitest_lazy", TestGraphResource.INSTANCE.getResourceInstance());
            for (var name : new String[]{"asked", "replaced", "removed"}) {
                provider.addLazyResource(name, () -> {
                    made[0]++;
                    return new CompoundTag();
                });
            }
            ctx.check("none is made yet", made[0] == 0, 0, made[0]);

            var asked = provider.createSubPath("asked");
            ctx.check("the same one each time", provider.getResource(asked) == provider.getResource(asked));
            ctx.check("made once", made[0] == 1, 1, made[0]);

            var own = new CompoundTag();
            provider.addResource("replaced", own);
            ctx.check("one that is put in its place stays", provider.getResource(provider.createSubPath("replaced")) == own);

            var removed = provider.createSubPath("removed");
            provider.removeResource(removed);
            ctx.check("a removed one does not come back", provider.getResource(removed) == null && !provider.hasResource(removed));
            ctx.check("the others were never made", made[0] == 1, 1, made[0]);

            ctx.check("no path, no resource", provider.getResource((IResourcePath) null) == null && provider.removeResource((IResourcePath) null) == null);
        });
    }
}
