package shanhaiscroll.hud;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import java.nio.ByteBuffer;
import journeymap.client.model.MapState;
import journeymap.client.properties.MiniMapProperties;
import journeymap.client.ui.minimap.DisplayVars;
import journeymap.client.ui.minimap.MiniMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL12C;
import org.lwjgl.opengl.GL13C;
import org.lwjgl.opengl.GL30C;

/**
 * Isolated offscreen RGBA8 + Depth24 FBO cache for JourneyMap's minimap with
 * exact premultiplied-alpha compositing and adaptive refresh cadence
 * (~50 Hz while moving/turning, 20 Hz while stationary).
 */
public final class JourneyMapFboCache {
    private static final int PAD_X = 128;
    private static final int PAD_Y = 160;

    private static boolean capturing;
    private static int sizeDisplayCount;
    private static boolean fboFailed;

    private static int fboId;
    private static int colorTexId;
    private static int depthRboId;
    private static int fboTexW;
    private static int fboTexH;
    private static long totalHits;
    private static long totalMisses;
    private static int fboX;
    private static int fboY;
    private static int fboW;
    private static int fboH;
    private static boolean hasValidFrame;

    // Cache invalidation snapshot
    private static long lastCaptureMs;
    private static int lastWinW;
    private static int lastWinH;
    private static int lastTexX;
    private static int lastTexY;
    private static int lastMapW;
    private static int lastMapH;
    private static int lastZoom;
    private static Object lastShape;
    private static Object lastOrientation;
    private static Object lastLevel;
    private static double lastPlayerX;
    private static double lastPlayerZ;
    private static float lastPlayerYaw;

    // Reusable scratch (render-thread only, zero per-frame allocation)
    private static final int[] PREV_VP = new int[4];
    private static final Matrix4f PREV_PROJ = new Matrix4f();

    private JourneyMapFboCache() {
    }

    public static boolean isCapturing() {
        return capturing;
    }

    public static boolean isSecondSizeDisplay() {
        return sizeDisplayCount >= 1;
    }

    public static long vramBytes() {
        return (fboId != 0 && fboTexW > 0 && fboTexH > 0) ? 8L * fboTexW * fboTexH : 0L;
    }

    public static int entryCount() {
        return fboId != 0 ? 1 : 0;
    }

    public static double hitRate() {
        long total = totalHits + totalMisses;
        return total > 0L ? (double) totalHits / (double) total : -1.0;
    }

    public static Matrix4f applyCaptureOrtho(
            Matrix4f mat,
            float left, float right, float bottom, float top, float zNear, float zFar
    ) {
        sizeDisplayCount++;
        return mat.setOrtho((float) fboX, (float) (fboX + fboW), (float) (fboY + fboH), (float) fboY, zNear, zFar);
    }

    public static void destroyIfOnRenderThread() {
        hasValidFrame = false;
        fboFailed = false;
        capturing = false;
        sizeDisplayCount = 0;
        lastShape = null;
        lastOrientation = null;
        lastLevel = null;
        if (RenderSystem.isOnRenderThread()) {
            destroyGl();
        }
    }

    public static boolean renderOrReplay(
            MiniMap miniMap,
            GuiGraphics gui,
            boolean preview,
            Minecraft mc,
            DisplayVars dv,
            MiniMapProperties props,
            boolean minimapDragging,
            long initTime
    ) {
        if (capturing || fboFailed || preview || minimapDragging || !HudAdapter.INSTANCE.isActive()) {
            return false;
        }
        if (mc == null || mc.f_91074_ == null || !mc.f_91074_.m_6084_() || dv == null || props == null) {
            return false;
        }
        Window win = mc.m_91268_();
        if (win == null) {
            return false;
        }
        int winW = win.m_85443_();
        int winH = win.m_85444_();
        if (winW <= 0 || winH <= 0) {
            return false;
        }

        int newX = Math.max(0, dv.textureX - PAD_X);
        int newY = Math.max(0, dv.textureY - PAD_Y);
        int newRight = Math.min(winW, dv.textureX + dv.minimapWidth + PAD_X);
        int newBottom = Math.min(winH, dv.textureY + dv.minimapHeight + PAD_Y);
        int newW = newRight - newX;
        int newH = newBottom - newY;
        if (newW < 16 || newH < 16) {
            return false;
        }

        LocalPlayer player = mc.f_91074_;
        double px = player.m_20185_();
        double pz = player.m_20189_();
        float yaw = player.m_146908_();
        Object shape = dv.getShape();
        Object orientation = (props.orientation != null) ? props.orientation.get() : null;
        int zoom = (props.zoomLevel != null) ? props.zoomLevel.get() : 0;
        Object level = player.m_9236_();
        long nowMs = System.currentTimeMillis();

        if (!shouldCapture(mc, dv, props, winW, winH, shape, orientation, zoom, level, px, pz, yaw, nowMs, initTime)) {
            blitFboToScreen(gui, win);
            totalHits++;
            HudAdapter.INSTANCE.recordJmFboHit();
            return true;
        }

        // Flush pending GuiGraphics draws before switching FBO
        gui.m_280262_();

        int prevFbo = GL11C.glGetInteger(GL30C.GL_FRAMEBUFFER_BINDING);
        GL11C.glGetIntegerv(GL11C.GL_VIEWPORT, PREV_VP);
        PREV_PROJ.set(RenderSystem.getProjectionMatrix());
        VertexSorting prevSorting = RenderSystem.getVertexSorting();
        PoseStack mvStack = RenderSystem.getModelViewStack();
        mvStack.m_85836_();

        if (!ensureFbo(newW, newH, prevFbo)) {
            mvStack.m_85849_();
            HudAdapter.INSTANCE.recordJmFboFallback();
            return false;
        }

        fboX = newX;
        fboY = newY;
        fboW = newW;
        fboH = newH;

        GlStateManager._glBindFramebuffer(GL30C.GL_FRAMEBUFFER, fboId);
        GlStateManager._viewport(0, 0, fboW, fboH);
        GlStateManager._colorMask(true, true, true, true);
        GlStateManager._depthMask(true);
        RenderSystem.clearColor(0.0f, 0.0f, 0.0f, 0.0f);
        RenderSystem.clearDepth(1.0);
        RenderSystem.clear(GL11C.GL_COLOR_BUFFER_BIT | GL11C.GL_DEPTH_BUFFER_BIT, Minecraft.f_91002_);

        capturing = true;
        sizeDisplayCount = 0;
        boolean ok = true;
        try {
            miniMap.drawMap(gui, false);
        } catch (Throwable t) {
            ok = false;
            fboFailed = true;
            hasValidFrame = false;
        } finally {
            capturing = false;
            GlStateManager._glBindFramebuffer(GL30C.GL_FRAMEBUFFER, prevFbo);
            GlStateManager._viewport(PREV_VP[0], PREV_VP[1], PREV_VP[2], PREV_VP[3]);
            RenderSystem.setProjectionMatrix(PREV_PROJ, prevSorting);
            mvStack.m_85849_();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
            RenderSystem.depthFunc(GL11C.GL_LEQUAL);
            RenderSystem.defaultBlendFunc();
        }

        if (!ok) {
            destroyGl();
            HudAdapter.INSTANCE.recordJmFboFallback();
            return false;
        }

        hasValidFrame = true;
        lastCaptureMs = nowMs;
        lastWinW = winW;
        lastWinH = winH;
        lastTexX = dv.textureX;
        lastTexY = dv.textureY;
        lastMapW = dv.minimapWidth;
        lastMapH = dv.minimapHeight;
        lastShape = shape;
        lastOrientation = orientation;
        lastZoom = zoom;
        lastLevel = level;
        lastPlayerX = px;
        lastPlayerZ = pz;
        lastPlayerYaw = yaw;

        blitFboToScreen(gui, win);
        totalMisses++;
        HudAdapter.INSTANCE.recordJmFboMiss();
        return true;
    }

    private static boolean shouldCapture(
            Minecraft mc,
            DisplayVars dv,
            MiniMapProperties props,
            int winW, int winH,
            Object shape, Object orientation, int zoom, Object level,
            double px, double pz, float yaw,
            long nowMs, long initTime
    ) {
        if (!hasValidFrame) return true;
        if (winW != lastWinW || winH != lastWinH
                || dv.textureX != lastTexX || dv.textureY != lastTexY
                || dv.minimapWidth != lastMapW || dv.minimapHeight != lastMapH) {
            return true;
        }
        if (shape != lastShape || orientation != lastOrientation || zoom != lastZoom || level != lastLevel) {
            return true;
        }
        MapState state = MiniMap.state();
        if (state != null) {
            if (state.shouldRefresh(mc, props)) {
                return true;
            }
            if ((nowMs - state.getLastMapTypeChange()) <= 1100L) {
                return true;
            }
        }
        if ((nowMs - initTime) <= 1100L) {
            return true;
        }
        double dx = px - lastPlayerX;
        double dz = pz - lastPlayerZ;
        float dyaw = Math.abs(yaw - lastPlayerYaw);
        if (dyaw > 180.0f) {
            dyaw = 360.0f - dyaw;
        }
        boolean movingOrTurning = (dx * dx + dz * dz) > 0.0025 || dyaw > 0.25f;
        long intervalMs = movingOrTurning ? 20L : 50L;
        return (nowMs - lastCaptureMs) >= intervalMs;
    }

    private static boolean ensureFbo(int w, int h, int prevFbo) {
        if (fboId != 0 && colorTexId != 0 && depthRboId != 0 && fboTexW == w && fboTexH == h) {
            return true;
        }
        destroyGl();
        try {
            fboId = GL30C.glGenFramebuffers();
            colorTexId = GL11C.glGenTextures();
            depthRboId = GL30C.glGenRenderbuffers();

            GlStateManager._activeTexture(GL13C.GL_TEXTURE0);
            GlStateManager._bindTexture(colorTexId);
            GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_MIN_FILTER, GL11C.GL_NEAREST);
            GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_MAG_FILTER, GL11C.GL_NEAREST);
            GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_WRAP_S, GL12C.GL_CLAMP_TO_EDGE);
            GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_WRAP_T, GL12C.GL_CLAMP_TO_EDGE);
            GL11C.glTexImage2D(GL11C.GL_TEXTURE_2D, 0, GL11C.GL_RGBA8, w, h, 0, GL11C.GL_RGBA, GL11C.GL_UNSIGNED_BYTE, (ByteBuffer) null);
            GlStateManager._bindTexture(0);

            GL30C.glBindRenderbuffer(GL30C.GL_RENDERBUFFER, depthRboId);
            GL30C.glRenderbufferStorage(GL30C.GL_RENDERBUFFER, GL30C.GL_DEPTH_COMPONENT24, w, h);

            GlStateManager._glBindFramebuffer(GL30C.GL_FRAMEBUFFER, fboId);
            GL30C.glFramebufferTexture2D(GL30C.GL_FRAMEBUFFER, GL30C.GL_COLOR_ATTACHMENT0, GL11C.GL_TEXTURE_2D, colorTexId, 0);
            GL30C.glFramebufferRenderbuffer(GL30C.GL_FRAMEBUFFER, GL30C.GL_DEPTH_ATTACHMENT, GL30C.GL_RENDERBUFFER, depthRboId);

            int status = GL30C.glCheckFramebufferStatus(GL30C.GL_FRAMEBUFFER);
            GL30C.glBindRenderbuffer(GL30C.GL_RENDERBUFFER, 0);
            GlStateManager._glBindFramebuffer(GL30C.GL_FRAMEBUFFER, prevFbo);
            if (status != GL30C.GL_FRAMEBUFFER_COMPLETE) {
                destroyGl();
                fboFailed = true;
                return false;
            }
            fboTexW = w;
            fboTexH = h;
            return true;
        } catch (Throwable t) {
            GlStateManager._glBindFramebuffer(GL30C.GL_FRAMEBUFFER, prevFbo);
            destroyGl();
            fboFailed = true;
            return false;
        }
    }

    private static void destroyGl() {
        fboTexW = 0;
        fboTexH = 0;
        if (fboId != 0) {
            GL30C.glDeleteFramebuffers(fboId);
            fboId = 0;
        }
        if (colorTexId != 0) {
            GL11C.glDeleteTextures(colorTexId);
            colorTexId = 0;
        }
        if (depthRboId != 0) {
            GL30C.glDeleteRenderbuffers(depthRboId);
            depthRboId = 0;
        }
    }

    private static void blitFboToScreen(GuiGraphics gui, Window win) {
        // Flush any pending GuiGraphics/HudBatchPipeline draws BEFORE mutating GL blend state
        gui.m_280262_();

        double scale = win.m_85449_();
        if (scale <= 0.0) {
            scale = 1.0;
        }
        float x0 = (float) (fboX / scale);
        float y0 = (float) (fboY / scale);
        float x1 = (float) ((fboX + fboW) / scale);
        float y1 = (float) ((fboY + fboH) / scale);
        Matrix4f mat = gui.m_280168_().m_85850_().m_252922_();

        RenderSystem.setShader(GameRenderer::m_172817_);
        RenderSystem.setShaderTexture(0, colorTexId);
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);

        BufferBuilder builder = Tesselator.m_85913_().m_85915_();
        builder.m_166779_(VertexFormat.Mode.QUADS, DefaultVertexFormat.f_85817_);
        builder.m_252986_(mat, x0, y1, 0.0f).m_7421_(0.0f, 0.0f).m_5752_();
        builder.m_252986_(mat, x1, y1, 0.0f).m_7421_(1.0f, 0.0f).m_5752_();
        builder.m_252986_(mat, x1, y0, 0.0f).m_7421_(1.0f, 1.0f).m_5752_();
        builder.m_252986_(mat, x0, y0, 0.0f).m_7421_(0.0f, 1.0f).m_5752_();
        BufferUploader.m_231202_(builder.m_231175_());

        RenderSystem.disableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
    }
}
