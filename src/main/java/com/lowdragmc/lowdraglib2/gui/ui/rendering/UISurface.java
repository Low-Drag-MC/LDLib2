package com.lowdragmc.lowdraglib2.gui.ui.rendering;

import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.window.ModularUIWindow;
import com.lowdragmc.lowdraglib2.utils.Scope;
import com.mojang.blaze3d.pipeline.RenderTarget;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;

/**
 * The destination a UI frame is presented in: its render target, its gui scale and its OS window.
 *
 * <p>Until this existed, everything read {@link Minecraft#getWindow()} and
 * {@link Minecraft#getMainRenderTarget()} directly, which is correct exactly as long as there is one
 * place a UI can appear. {@link #main()} is still the default and still resolves to those, so
 * nothing changes for an on-screen UI; the point is that a UI can now be rendered into an off-screen
 * target of a different size and presented in a different window.
 *
 * <p>Three consumers depend on this and are easy to miss:
 * <ul>
 *   <li>file drops and cursor queries, which must be measured against <em>this</em> window: a
 *       position relative to the game's would be plain wrong;</li>
 *   <li>frame capture, which reads back this target rather than the game's own frame — a UI in its
 *       own window never appears in the latter;</li>
 *   <li>clipping. The gui renderer is deferred, so a clip rectangle rides along on each
 *       {@code GuiElementRenderState} — but {@code GuiRenderer#enableScissor} still resolves it
 *       against the game window's pixel height and gui scale, unconditionally. An off-screen frame
 *       of a different size therefore needs this surface's metrics pushed as an override, or every
 *       clipped element lands outside the target and silently is not drawn.</li>
 * </ul>
 */
public interface UISurface {

    /**
     * The render target being drawn into. Never null; the main surface reports Minecraft's.
     */
    RenderTarget target();

    /**
     * Physical target width in pixels, i.e. gui units multiplied by {@link #guiScale()}.
     */
    default int framebufferWidth() {
        return target().width;
    }

    default int framebufferHeight() {
        return target().height;
    }

    double guiScale();

    /**
     * Window size in window coordinates — the space SDL reports the pointer in, which is not the
     * framebuffer size on a HiDPI display.
     */
    int screenWidth();

    int screenHeight();

    /**
     * Framebuffer pixels per window coordinate: 1 on a regular display, more on a HiDPI one. Divide a
     * pixel length by it to get the length SDL positions and sizes windows in.
     */
    default double pixelDensity() {
        return framebufferWidth() / (double) Math.max(1, screenWidth());
    }

    /**
     * The SDL window this surface is presented in, for cursor queries.
     */
    long windowHandle();

    /**
     * Whether this is Minecraft's own window. Vanilla's own gui code assumes it is, so this is the
     * flag that says "the vanilla path already did the right thing, leave it alone".
     */
    default boolean isMainWindow() {
        return false;
    }

    /**
     * Width in gui units — what a {@code ModularUI} is laid out against.
     */
    default int guiScaledWidth() {
        return Mth.ceil(framebufferWidth() / guiScale());
    }

    default int guiScaledHeight() {
        return Mth.ceil(framebufferHeight() / guiScale());
    }

    /** Physical pixels to a gui unit, as a frame drawn into this surface is projected and clipped. */
    default double pixelsPerUnitX() {
        return guiScale();
    }

    default double pixelsPerUnitY() {
        return guiScale();
    }

    /**
     * Minecraft's own window and main render target.
     */
    static UISurface main() {
        return MainWindowSurface.INSTANCE;
    }

    /**
     * The surface currently being drawn into, or {@link #main()} outside of a render pass.
     */
    static UISurface current() {
        return SurfaceStack.current();
    }

    /**
     * The surface {@code ui} is presented on: its OS window's, or {@link #main()}. Unlike
     * {@link #current()} it does not depend on being called mid-render, for code that needs a UI's
     * scale from an event handler or a layout pass.
     */
    static UISurface of(@Nullable ModularUI ui) {
        if (ui != null) {
            var window = ModularUIWindow.windowOf(ui);
            var surface = window == null ? null : window.surface();
            if (surface != null) return surface;
        }
        return main();
    }

    /**
     * Install {@code surface} as {@link #current()} until the returned scope is closed. Renders
     * happen on the render thread one at a time, so a plain stack is enough.
     */
    static Scope push(UISurface surface) {
        return SurfaceStack.push(surface);
    }

}
