package com.lowdragmc.lowdraglib2.gui.ui.rendering.batch;

import com.lowdragmc.lowdraglib2.core.mixins.accessor.CompositeRenderTypeAccessor;
import com.lowdragmc.lowdraglib2.core.mixins.accessor.CompositeStateAccessor;
import com.lowdragmc.lowdraglib2.core.mixins.accessor.EmptyTextureStateShardAccessor;
import com.lowdragmc.lowdraglib2.core.mixins.accessor.RenderStateShardAccessor;
import net.minecraft.client.renderer.RenderType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.client.NeoForgeRenderTypes;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

import java.util.Set;

/**
 * Decides which render types the UI batcher may defer and merge: vanilla GUI and text types and NeoForge's text
 * types by identity, and types marked through {@link UIBatching#batchable}, whose Javadoc lists what a marked type
 * must meet.
 */
@ApiStatus.Internal
@OnlyIn(Dist.CLIENT)
public final class BatchableRenderTypes {
    private static final byte UNKNOWN = 0, YES = 1, NO = 2;
    // NeoForge's copies are what fonts draw with: the same states, the texture filter read at setup
    private static final Set<String> TEXT_NAMES = Set.of("text", "text_intensity", "text_polygon_offset",
            "text_intensity_polygon_offset", "text_see_through", "text_intensity_see_through",
            "neoforge_text", "neoforge_text_intensity", "neoforge_text_polygon_offset",
            "neoforge_text_intensity_polygon_offset", "neoforge_text_see_through");

    private BatchableRenderTypes() {
    }

    /**
     * Implemented on {@link RenderType} by mixin to cache the decision per instance.
     */
    public interface Holder {
        byte ldlib2$batchClass();

        void ldlib2$setBatchClass(byte value);

        @Nullable
        DrawBounds ldlib2$drawBounds();

        void ldlib2$setDrawBounds(@Nullable DrawBounds bounds);
    }

    static void mark(RenderType type, @Nullable DrawBounds bounds) {
        var holder = (Holder) type;
        holder.ldlib2$setDrawBounds(bounds);
        holder.ldlib2$setBatchClass(YES);
    }

    @Nullable
    static DrawBounds bounds(RenderType type) {
        return ((Holder) type).ldlib2$drawBounds();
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
        if (!TEXT_NAMES.contains(((RenderStateShardAccessor) type).ldlib2$getName())) return false;
        var textureState = ((CompositeStateAccessor) (Object) composite.ldlib2$getState()).ldlib2$getTextureState();
        var texture = ((EmptyTextureStateShardAccessor) textureState).ldlib2$cutoutTexture();
        if (texture.isEmpty()) return false;
        var location = texture.get();
        return type == RenderType.text(location) || type == RenderType.textIntensity(location)
                || type == RenderType.textPolygonOffset(location) || type == RenderType.textIntensityPolygonOffset(location)
                || type == RenderType.textSeeThrough(location) || type == RenderType.textIntensitySeeThrough(location)
                || type == NeoForgeRenderTypes.getText(location) || type == NeoForgeRenderTypes.getTextIntensity(location)
                || type == NeoForgeRenderTypes.getTextPolygonOffset(location)
                || type == NeoForgeRenderTypes.getTextIntensityPolygonOffset(location)
                || type == NeoForgeRenderTypes.getTextSeeThrough(location)
                || type == NeoForgeRenderTypes.getTextIntensitySeeThrough(location);
    }
}
