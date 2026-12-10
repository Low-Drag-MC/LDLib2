package com.lowdragmc.lowdraglib2.gui.ui.rendering.batch;

import com.lowdragmc.lowdraglib2.core.mixins.accessor.CompositeRenderTypeAccessor;
import com.lowdragmc.lowdraglib2.core.mixins.accessor.CompositeStateAccessor;
import com.lowdragmc.lowdraglib2.core.mixins.accessor.EmptyTextureStateShardAccessor;
import com.lowdragmc.lowdraglib2.core.mixins.accessor.RenderStateShardAccessor;
import net.minecraft.client.renderer.RenderType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.jetbrains.annotations.ApiStatus;

import java.util.Set;

/**
 * Decides which render types the UI batcher may defer and merge. A type qualifies only if replaying it later is
 * indistinguishable from drawing it immediately:
 * <ul>
 *     <li>its shader reads nothing but the uniforms {@code ShaderInstance#setDefaultUniforms} fills, plus values
 *     its own shards set during setup;</li>
 *     <li>its shards bind every sampler the shader declares;</li>
 *     <li>its shards leave the model-view and projection matrices and the bound framebuffer alone;</li>
 *     <li>its vertex shader does not move vertices away from where their positions put them;</li>
 *     <li>any other batchable type that binds the same texture sets the same filtering on it, since replay order
 *     decides which setup touched the texture last.</li>
 * </ul>
 * Vanilla GUI and text types are recognised by identity; library types opt in through {@link #mark}.
 */
@ApiStatus.Internal
@OnlyIn(Dist.CLIENT)
public final class BatchableRenderTypes {
    private static final byte UNKNOWN = 0, YES = 1, NO = 2;
    private static final Set<String> VANILLA_TEXT_NAMES = Set.of("text", "text_intensity", "text_polygon_offset",
            "text_intensity_polygon_offset", "text_see_through", "text_intensity_see_through");

    private BatchableRenderTypes() {
    }

    /**
     * Implemented on {@link RenderType} by mixin to cache the decision per instance.
     */
    public interface Holder {
        byte ldlib2$batchClass();

        void ldlib2$setBatchClass(byte value);
    }

    public static <T extends RenderType> T mark(T type) {
        ((Holder) type).ldlib2$setBatchClass(YES);
        return type;
    }

    static boolean isBatchable(RenderType type) {
        var holder = (Holder) type;
        byte value = holder.ldlib2$batchClass();
        if (value == UNKNOWN) {
            value = classify(type) ? YES : NO;
            holder.ldlib2$setBatchClass(value);
        }
        return value == YES;
    }

    private static boolean classify(RenderType type) {
        if (type == RenderType.gui() || type == RenderType.guiOverlay() || type == RenderType.guiTextHighlight()
                || type == RenderType.guiGhostRecipeOverlay()
                || type == RenderType.textBackground() || type == RenderType.textBackgroundSeeThrough()) {
            return true;
        }
        if (!(type instanceof CompositeRenderTypeAccessor composite)) return false;
        if (!VANILLA_TEXT_NAMES.contains(((RenderStateShardAccessor) type).ldlib2$getName())) return false;
        var textureState = ((CompositeStateAccessor) (Object) composite.ldlib2$getState()).ldlib2$getTextureState();
        var texture = ((EmptyTextureStateShardAccessor) textureState).ldlib2$cutoutTexture();
        if (texture.isEmpty()) return false;
        var location = texture.get();
        return type == RenderType.text(location) || type == RenderType.textIntensity(location)
                || type == RenderType.textPolygonOffset(location) || type == RenderType.textIntensityPolygonOffset(location)
                || type == RenderType.textSeeThrough(location) || type == RenderType.textIntensitySeeThrough(location);
    }
}
