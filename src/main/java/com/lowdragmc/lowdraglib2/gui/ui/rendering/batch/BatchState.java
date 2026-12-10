package com.lowdragmc.lowdraglib2.gui.ui.rendering.batch;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.shaders.FogShape;
import com.mojang.blaze3d.systems.RenderSystem;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.client.GlStateBackup;
import org.jetbrains.annotations.ApiStatus;
import org.joml.Matrix4f;

import java.util.HashMap;
import java.util.Map;

/**
 * The render state a recorded draw inherits from its surroundings: everything a render type's own shards leave
 * alone but the draw still depends on. Snapshots are interned, so two draws share a state exactly when they
 * share the instance.
 */
@ApiStatus.Internal
@OnlyIn(Dist.CLIENT)
final class BatchState {
    private static final int INTERN_LIMIT = 4096;
    private static final Map<BatchState, BatchState> INTERNED = new HashMap<>();
    private static final BatchState PROBE = new BatchState();
    private static final BatchState SCRATCH = new BatchState();
    private static BatchState last;
    private static int nextId;

    int id;
    final GlStateBackup gl = new GlStateBackup();
    int blendEquation;
    int polygonMode;
    int scissorX, scissorY, scissorW, scissorH;
    int viewportX, viewportY, viewportW, viewportH;
    float colorR, colorG, colorB, colorA;
    float fogStart, fogEnd, fogR, fogG, fogB, fogA;
    FogShape fogShape;
    final Matrix4f modelView = new Matrix4f();
    final Matrix4f projection = new Matrix4f();
    final Matrix4f textureMatrix = new Matrix4f();

    final Matrix4f toWindow = new Matrix4f();
    boolean affine;
    private BatchState unscissored;

    private BatchState() {
    }

    /**
     * The interned snapshot of the current state. Cheap when nothing changed since the previous call.
     */
    static BatchState capture() {
        var p = PROBE;
        GlStateManager._backupGlState(p.gl);
        p.blendEquation = GlTracker.blendEquation;
        p.polygonMode = GlTracker.polygonMode;
        if (p.gl.scissorEnabled) {
            GlTracker.ensureScissorBox();
            p.scissorX = GlTracker.scissorX;
            p.scissorY = GlTracker.scissorY;
            p.scissorW = GlTracker.scissorW;
            p.scissorH = GlTracker.scissorH;
        } else {
            p.scissorX = p.scissorY = p.scissorW = p.scissorH = 0;
        }
        p.viewportX = GlStateManager.Viewport.x();
        p.viewportY = GlStateManager.Viewport.y();
        p.viewportW = GlStateManager.Viewport.width();
        p.viewportH = GlStateManager.Viewport.height();
        float[] color = RenderSystem.getShaderColor();
        p.colorR = color[0];
        p.colorG = color[1];
        p.colorB = color[2];
        p.colorA = color[3];
        p.fogStart = RenderSystem.getShaderFogStart();
        p.fogEnd = RenderSystem.getShaderFogEnd();
        float[] fog = RenderSystem.getShaderFogColor();
        p.fogR = fog[0];
        p.fogG = fog[1];
        p.fogB = fog[2];
        p.fogA = fog[3];
        p.fogShape = RenderSystem.getShaderFogShape();
        p.modelView.set(RenderSystem.getModelViewMatrix());
        p.projection.set(RenderSystem.getProjectionMatrix());
        p.textureMatrix.set(RenderSystem.getTextureMatrix());

        if (last != null && last.sameAs(p)) return last;
        last = intern(p);
        return last;
    }

    private static BatchState intern(BatchState probe) {
        var found = INTERNED.get(probe);
        if (found == null) {
            if (INTERNED.size() >= INTERN_LIMIT) INTERNED.clear();
            found = new BatchState();
            found.set(probe);
            found.id = nextId++;
            INTERNED.put(found, found);
        }
        return found;
    }

    /**
     * This state with the scissor test off, for a draw that lies entirely inside the scissor box and so cannot be
     * clipped by it.
     */
    BatchState withoutScissor() {
        if (!gl.scissorEnabled) return this;
        if (unscissored == null) {
            var probe = SCRATCH;
            probe.set(this);
            probe.gl.scissorEnabled = false;
            probe.scissorX = probe.scissorY = probe.scissorW = probe.scissorH = 0;
            unscissored = intern(probe);
        }
        return unscissored;
    }

    static void forgetLast() {
        last = null;
    }

    private void set(BatchState from) {
        var g = gl;
        var s = from.gl;
        g.blendEnabled = s.blendEnabled;
        g.blendSrcRgb = s.blendSrcRgb;
        g.blendDestRgb = s.blendDestRgb;
        g.blendSrcAlpha = s.blendSrcAlpha;
        g.blendDestAlpha = s.blendDestAlpha;
        g.depthEnabled = s.depthEnabled;
        g.depthMask = s.depthMask;
        g.depthFunc = s.depthFunc;
        g.cullEnabled = s.cullEnabled;
        g.polyOffsetFillEnabled = s.polyOffsetFillEnabled;
        g.polyOffsetLineEnabled = s.polyOffsetLineEnabled;
        g.polyOffsetFactor = s.polyOffsetFactor;
        g.polyOffsetUnits = s.polyOffsetUnits;
        g.colorLogicEnabled = s.colorLogicEnabled;
        g.colorLogicOp = s.colorLogicOp;
        g.stencilFuncFunc = s.stencilFuncFunc;
        g.stencilFuncRef = s.stencilFuncRef;
        g.stencilFuncMask = s.stencilFuncMask;
        g.stencilMask = s.stencilMask;
        g.stencilFail = s.stencilFail;
        g.stencilZFail = s.stencilZFail;
        g.stencilZPass = s.stencilZPass;
        g.scissorEnabled = s.scissorEnabled;
        g.colorMaskRed = s.colorMaskRed;
        g.colorMaskGreen = s.colorMaskGreen;
        g.colorMaskBlue = s.colorMaskBlue;
        g.colorMaskAlpha = s.colorMaskAlpha;
        blendEquation = from.blendEquation;
        polygonMode = from.polygonMode;
        scissorX = from.scissorX;
        scissorY = from.scissorY;
        scissorW = from.scissorW;
        scissorH = from.scissorH;
        viewportX = from.viewportX;
        viewportY = from.viewportY;
        viewportW = from.viewportW;
        viewportH = from.viewportH;
        colorR = from.colorR;
        colorG = from.colorG;
        colorB = from.colorB;
        colorA = from.colorA;
        fogStart = from.fogStart;
        fogEnd = from.fogEnd;
        fogR = from.fogR;
        fogG = from.fogG;
        fogB = from.fogB;
        fogA = from.fogA;
        fogShape = from.fogShape;
        modelView.set(from.modelView);
        projection.set(from.projection);
        textureMatrix.set(from.textureMatrix);
        toWindow.translation(viewportX + viewportW * 0.5f, viewportY + viewportH * 0.5f, 0)
                .scale(viewportW * 0.5f, viewportH * 0.5f, 1)
                .mul(projection)
                .mul(modelView);
        affine = toWindow.m03() == 0 && toWindow.m13() == 0 && toWindow.m23() == 0 && toWindow.m33() == 1;
    }

    /**
     * Applies everything this snapshot holds. The GL part goes through {@link GlStateManager}'s caches, so
     * unchanged state costs no GL call.
     */
    void apply() {
        GlStateManager._restoreGlState(gl);
        if (GlTracker.blendEquation != blendEquation) GlStateManager._blendEquation(blendEquation);
        if (GlTracker.polygonMode != polygonMode) GlStateManager._polygonMode(1032, polygonMode);
        if (gl.scissorEnabled) GlTracker.scissorBox(scissorX, scissorY, scissorW, scissorH);
        RenderSystem.setShaderColor(colorR, colorG, colorB, colorA);
        RenderSystem.setShaderFogStart(fogStart);
        RenderSystem.setShaderFogEnd(fogEnd);
        RenderSystem.setShaderFogColor(fogR, fogG, fogB, fogA);
        RenderSystem.setShaderFogShape(fogShape);
        if (!RenderSystem.getTextureMatrix().equals(textureMatrix)) RenderSystem.setTextureMatrix(textureMatrix);
    }

    String describe() {
        return ("blend=%s(%d,%d,%d,%d) eq=%d depth=%s/%s/%d cull=%s offset=%s(%s,%s) logic=%s stencil=%d/%d/%d "
                + "mask=%d scissor=%s[%d,%d,%d,%d] viewport=[%d,%d,%d,%d] color=[%s,%s,%s,%s] mv=%s proj=%s")
                .formatted(gl.blendEnabled, gl.blendSrcRgb, gl.blendDestRgb, gl.blendSrcAlpha, gl.blendDestAlpha,
                        blendEquation, gl.depthEnabled, gl.depthMask, gl.depthFunc, gl.cullEnabled,
                        gl.polyOffsetFillEnabled, gl.polyOffsetFactor, gl.polyOffsetUnits, gl.colorLogicEnabled,
                        gl.stencilFuncFunc, gl.stencilFuncRef, gl.stencilMask, polygonMode, gl.scissorEnabled,
                        scissorX, scissorY, scissorW, scissorH, viewportX, viewportY, viewportW, viewportH,
                        colorR, colorG, colorB, colorA, modelView.hashCode(), projection.hashCode());
    }

    private boolean sameAs(BatchState o) {
        var a = gl;
        var b = o.gl;
        return a.blendEnabled == b.blendEnabled && a.blendSrcRgb == b.blendSrcRgb && a.blendDestRgb == b.blendDestRgb
                && a.blendSrcAlpha == b.blendSrcAlpha && a.blendDestAlpha == b.blendDestAlpha
                && a.depthEnabled == b.depthEnabled && a.depthMask == b.depthMask && a.depthFunc == b.depthFunc
                && a.cullEnabled == b.cullEnabled
                && a.polyOffsetFillEnabled == b.polyOffsetFillEnabled && a.polyOffsetLineEnabled == b.polyOffsetLineEnabled
                && Float.compare(a.polyOffsetFactor, b.polyOffsetFactor) == 0
                && Float.compare(a.polyOffsetUnits, b.polyOffsetUnits) == 0
                && a.colorLogicEnabled == b.colorLogicEnabled && a.colorLogicOp == b.colorLogicOp
                && a.stencilFuncFunc == b.stencilFuncFunc && a.stencilFuncRef == b.stencilFuncRef
                && a.stencilFuncMask == b.stencilFuncMask && a.stencilMask == b.stencilMask
                && a.stencilFail == b.stencilFail && a.stencilZFail == b.stencilZFail && a.stencilZPass == b.stencilZPass
                && a.scissorEnabled == b.scissorEnabled
                && a.colorMaskRed == b.colorMaskRed && a.colorMaskGreen == b.colorMaskGreen
                && a.colorMaskBlue == b.colorMaskBlue && a.colorMaskAlpha == b.colorMaskAlpha
                && blendEquation == o.blendEquation && polygonMode == o.polygonMode
                && scissorX == o.scissorX && scissorY == o.scissorY && scissorW == o.scissorW && scissorH == o.scissorH
                && viewportX == o.viewportX && viewportY == o.viewportY
                && viewportW == o.viewportW && viewportH == o.viewportH
                && Float.compare(colorR, o.colorR) == 0 && Float.compare(colorG, o.colorG) == 0
                && Float.compare(colorB, o.colorB) == 0 && Float.compare(colorA, o.colorA) == 0
                && Float.compare(fogStart, o.fogStart) == 0 && Float.compare(fogEnd, o.fogEnd) == 0
                && Float.compare(fogR, o.fogR) == 0 && Float.compare(fogG, o.fogG) == 0
                && Float.compare(fogB, o.fogB) == 0 && Float.compare(fogA, o.fogA) == 0
                && fogShape == o.fogShape
                && modelView.equals(o.modelView) && projection.equals(o.projection)
                && textureMatrix.equals(o.textureMatrix);
    }

    @Override
    public boolean equals(Object obj) {
        return obj instanceof BatchState o && sameAs(o);
    }

    @Override
    public int hashCode() {
        int h = Boolean.hashCode(gl.blendEnabled);
        h = h * 31 + gl.blendSrcRgb;
        h = h * 31 + gl.blendDestRgb;
        h = h * 31 + Boolean.hashCode(gl.depthEnabled);
        h = h * 31 + gl.depthFunc;
        h = h * 31 + Boolean.hashCode(gl.depthMask);
        h = h * 31 + Boolean.hashCode(gl.scissorEnabled);
        h = h * 31 + scissorX;
        h = h * 31 + scissorY;
        h = h * 31 + scissorW;
        h = h * 31 + scissorH;
        h = h * 31 + viewportW;
        h = h * 31 + Float.hashCode(colorR);
        h = h * 31 + Float.hashCode(colorG);
        h = h * 31 + Float.hashCode(colorB);
        h = h * 31 + Float.hashCode(colorA);
        h = h * 31 + modelView.hashCode();
        h = h * 31 + projection.hashCode();
        return h;
    }
}
