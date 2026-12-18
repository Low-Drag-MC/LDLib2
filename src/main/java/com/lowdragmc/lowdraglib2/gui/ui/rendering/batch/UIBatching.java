package com.lowdragmc.lowdraglib2.gui.ui.rendering.batch;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.renderer.RenderType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.jetbrains.annotations.Nullable;

/**
 * Lets code that draws inside a ModularUI take part in UI draw batching, or stay out of it.
 *
 * <p>While a ModularUI frame renders, a draw of a <em>batchable</em> {@link RenderType} does not reach GL right
 * away. Its vertices and the GL state it would have drawn under are recorded, and the recorded draws are replayed
 * later, with draws that share a render type and state merged into one GL draw call. Only draws whose window bounds
 * do not overlap are reordered, so the frame looks exactly as it would unbatched.
 *
 * <p>Other drawing needs nothing from this class. Everything recorded so far is drawn before a draw through
 * {@code BufferUploader} or {@code VertexBuffer}, a {@code ShaderInstance#apply}, a {@code TextureManager} register
 * or release, and before {@link com.mojang.blaze3d.platform.GlStateManager GlStateManager} binds a framebuffer,
 * clears, reads pixels, changes the viewport or stencil, or uploads, configures or deletes a texture. So a
 * non-batchable render type, a {@code Tesselator} draw with a shader of your own, a framebuffer or a texture upload
 * all happen in their original order. Other GL state is captured with each recorded draw instead. Wrap code that
 * drives GL by hand in {@link #drawImmediately(Runnable)}: anything through LWJGL directly, and drawing with a
 * program and vertex array of its own even through {@code GlStateManager}.
 *
 * <p>Vanilla's GUI and text render types and LDLib's own UI render types are batchable already. Mark a render type
 * of your own with {@link #batchable(RenderType)}.
 *
 * <p>{@link #batchable} may be called on any thread before the type is first drawn; call the other methods on the
 * render thread. Users can turn batching off with the client config {@code rendering.uiBatching} or the system
 * property {@value UIDrawBatcher#PROPERTY}; everything here keeps working then, it just never records.
 */
@OnlyIn(Dist.CLIENT)
public final class UIBatching {
    private UIBatching() {
    }

    /**
     * Marks {@code type} batchable: inside a ModularUI frame its draws may be deferred, reordered with draws they
     * do not overlap, and merged with draws of the same type and state. Call it once where the type is created; it
     * returns {@code type} so it can wrap the creation expression. Marking a type again replaces its bounds.
     *
     * <p>A replayed draw runs the type's {@link RenderType#setupRenderState() setup} again under the GL state that
     * was current when it was recorded: blend, depth, cull, polygon offset and mode, stencil, colour mask, scissor,
     * viewport, shader colour, fog, and the model-view, projection and texture matrices. Anything else the draw
     * depends on has to come from the type itself, so only mark a type that meets all of the following. A type that
     * breaks one draws wrong pixels, without an error:
     * <ul>
     *     <li>its shader reads no uniform but the matrices, {@code ColorModulator}, the fog uniforms,
     *     {@code ScreenSize}, {@code GameTime} and those its own shards set during setup. Light directions in
     *     particular are read at replay. Per-draw values, such as a rectangle's size, belong in vertex
     *     attributes;</li>
     *     <li>its shards bind every sampler the shader declares, instead of relying on
     *     {@link RenderSystem#setShaderTexture} calls made around the draw;</li>
     *     <li>its shards leave the model-view and projection matrices and the bound framebuffer alone;</li>
     *     <li>its vertex shader leaves every vertex where its position puts it, unless
     *     {@link #batchable(RenderType, DrawBounds)} is given bounds that cover what it draws. Bounds that are too
     *     small can misorder the draw, let it paint outside the scissor box, or drop it;</li>
     *     <li>every other batchable type that binds one of its textures sets the same filtering on it, because the
     *     replay order decides which setup touched the texture last.</li>
     * </ul>
     *
     * <p>A draw of a batchable type is still drawn at once outside a ModularUI frame, when its mesh has another
     * format or mode than the type, when the format has no position, when the mode is not quads, triangles, a
     * triangle strip or a fan, when the vertex count does not make whole quads or triangles, under a perspective
     * projection, inside LDLib's 3D scene elements, and inside {@link #drawImmediately(Runnable)}.
     *
     * @param type the render type to mark
     * @return {@code type}
     */
    public static <T extends RenderType> T batchable(T type) {
        BatchableRenderTypes.mark(type, null);
        return type;
    }

    /**
     * Marks {@code type} batchable like {@link #batchable(RenderType)}, telling the batcher which pixels each of
     * its draws can change. Use it when the type's vertex shader moves vertices, or when much of its geometry is
     * left untouched by the fragment shader and tighter bounds let more draws be reordered.
     *
     * @param type   the render type to mark
     * @param bounds computes the bounds of each draw; {@code null} uses the vertex positions
     * @return {@code type}
     */
    public static <T extends RenderType> T batchable(T type, @Nullable DrawBounds bounds) {
        BatchableRenderTypes.mark(type, bounds);
        return type;
    }

    /**
     * @param type a render type
     * @return {@code true} if draws of {@code type} may be recorded, either because it was marked or because it is
     * one of vanilla's GUI and text render types or NeoForge's text types
     */
    public static boolean isBatchable(RenderType type) {
        return BatchableRenderTypes.isBatchable(type);
    }

    /**
     * @return {@code true} inside a ModularUI frame with batching on, outside LDLib's 3D scene elements and
     * {@link #drawImmediately(Runnable)}. A draw of a batchable type may still go through at once for the other
     * reasons {@link #batchable(RenderType)} lists.
     */
    public static boolean isRecording() {
        return UIDrawBatcher.isRecording();
    }

    /**
     * Draws everything recorded so far, right now; recording carries on afterwards. Enough before a one-off read of
     * the framebuffer through raw GL. Code that also changes GL state directly needs
     * {@link #drawImmediately(Runnable)}, since draws recorded after this call would be replayed under that state.
     */
    public static void flush() {
        RenderSystem.assertOnRenderThread();
        UIDrawBatcher.barrier();
    }

    /**
     * Runs {@code drawing} with batching off: everything recorded so far is drawn first, and nothing
     * {@code drawing} does is recorded. Wrap code that drives GL directly through LWJGL, such as reading the
     * framebuffer, changing state {@link com.mojang.blaze3d.platform.GlStateManager GlStateManager} does not track
     * (a raw scissor, stencil, colour mask or polygon mode), or drawing with a program and vertex arrays of its own.
     * The batcher cannot see such calls, and without this it would replay recorded draws after them, or under the
     * state they left behind. Calls nest, and outside a ModularUI frame this just runs {@code drawing}.
     *
     * @param drawing the code to run unbatched
     */
    public static void drawImmediately(Runnable drawing) {
        RenderSystem.assertOnRenderThread();
        UIDrawBatcher.suspend();
        try {
            drawing.run();
        } finally {
            UIDrawBatcher.resume();
        }
    }
}
