package shanhaiscroll.ysm;

import com.elfmcys.yesstevemodel.geckolib3.geo.render.built.GeoModel;
import com.elfmcys.yesstevemodel.mixin.client.RenderSystemAccessor;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.PoseStack;
import java.nio.ByteBuffer;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL43;
import org.lwjgl.system.MemoryUtil;
import rip.ysm.gpu.BoneSkinShader;
import rip.ysm.gpu.GpuMesh;
import rip.ysm.gpu.GpuRenderPath;

/**
 * Frame-batched OpenYSM GPU renderer flushed once at FlushStage.OPAQUE:
 * 1x bone SSBO orphan/upload and 1x shader/uniform/light/overlay setup & teardown
 * across all queued YSM entities in a frame.
 */
public final class YsmGpuBatcher {
    private static final int INITIAL_STAGING_BYTES = 256 * 1024;
    private static final float[] rootPoseScratch = new float[16];
    private static final float[] rootNormalScratch = new float[9];
    private static final float[] projScratch = new float[16];
    private static final Matrix4f projMVScratch = new Matrix4f();
    private static final Matrix4f pivotAbsScratchMat = new Matrix4f();
    private static int[] pivotAbsPathScratch = new int[64];
    private static final Vector3f DEFAULT_LIGHT0 = new Vector3f(0.2f, 1.0f, -0.7f).normalize();
    private static final Vector3f DEFAULT_LIGHT1 = new Vector3f(-0.2f, 1.0f, 0.7f).normalize();

    private static ByteBuffer stagingBuf;
    private static int stagingCapacity;
    private static int stagingUsedBytes;
    private static int frameSsbo;
    private static int ssboAlign;

    private static DrawEntry[] entries = new DrawEntry[64];
    private static int count;
    private static boolean anyTranslucent;

    private static ResourceLocation lastTexLoc;
    private static int lastTexId;

    private static final class DrawEntry {
        int vao;
        int indexOffsetBytes;
        int indexDrawCount;
        int texId;
        int ssboOffset;
        int ssboSize;
        int packedOverlay;
        float r;
        float g;
        float b;
        float a;
        boolean translucent;
    }

    private YsmGpuBatcher() {
    }

    public static boolean enqueue(
            GeoModel model,
            PoseStack.Pose pose,
            float[] matrixData,
            float[] absPivotData,
            int texIndex,
            int partMask,
            int packedLight,
            int packedOverlay,
            float r,
            float g,
            float b,
            float a,
            ResourceLocation tex
    ) {
        if (model == null) {
            return false;
        }
        Object breakerKey = model.getClass();
        if (YsmAdapter.INSTANCE.isBypassed(breakerKey)) {
            return false;
        }
        try {
            GpuMesh mesh = GpuRenderPath.getOrBuildMesh(model);
            if (mesh == null) {
                return false;
            }
            int indexDrawCount = mesh.indexDrawCount(partMask);
            if (indexDrawCount <= 0) {
                return true;
            }
            int boneBytes = mesh.boneCount * 144;
            if (boneBytes <= 0) {
                return true;
            }

            if (count == 0) {
                RenderSystem.getProjectionMatrix().mul(RenderSystem.getModelViewMatrix(), projMVScratch);
                projMVScratch.get(projScratch);
            }

            updatePivotAbsStateBuffer(model, matrixData, absPivotData);

            pose.m_252922_().get(rootPoseScratch);
            pose.m_252943_().get(rootNormalScratch);
            ByteBuffer boneBuf = mesh.perFrameBoneBuffer;
            boneBuf.clear();
            GeoModel.nComputeBoneMatrices(mesh.pointer, rootPoseScratch, rootNormalScratch, matrixData, packedLight, boneBuf);

            if (ssboAlign == 0) {
                ssboAlign = Math.max(16, GL11.glGetInteger(GL43.GL_SHADER_STORAGE_BUFFER_OFFSET_ALIGNMENT));
            }
            int alignedOffset = ((stagingUsedBytes + ssboAlign - 1) / ssboAlign) * ssboAlign;
            int needed = alignedOffset + boneBytes;
            ensureStagingCapacity(needed);
            MemoryUtil.memCopy(MemoryUtil.memAddress(boneBuf, 0), MemoryUtil.memAddress(stagingBuf, alignedOffset), boneBytes);
            stagingUsedBytes = needed;

            int texId;
            if (tex == lastTexLoc || tex.equals(lastTexLoc)) {
                texId = lastTexId;
            } else {
                texId = Minecraft.m_91087_().m_91097_().m_118506_(tex).m_117963_();
                lastTexLoc = tex;
                lastTexId = texId;
            }

            if (count >= entries.length) {
                DrawEntry[] grown = new DrawEntry[entries.length * 2];
                System.arraycopy(entries, 0, grown, 0, entries.length);
                entries = grown;
            }
            DrawEntry entry = entries[count];
            if (entry == null) {
                entry = new DrawEntry();
                entries[count] = entry;
            }
            entry.vao = mesh.vao;
            entry.indexOffsetBytes = mesh.indexOffsetBytes(partMask);
            entry.indexDrawCount = indexDrawCount;
            entry.texId = texId;
            entry.ssboOffset = alignedOffset;
            entry.ssboSize = boneBytes;
            entry.packedOverlay = packedOverlay;
            entry.r = r;
            entry.g = g;
            entry.b = b;
            entry.a = a;
            boolean translucent = model.isTranslucentTexture(texIndex);
            entry.translucent = translucent;
            if (translucent) {
                anyTranslucent = true;
                YsmAdapter.INSTANCE.recordTranslucent2Pass();
            }
            count++;
            return true;
        } catch (Throwable t) {
            YsmAdapter.INSTANCE.recordError(breakerKey, t);
            return false;
        }
    }

    public static void flush() {
        if (count == 0) {
            lastTexLoc = null;
            return;
        }
        long startNs = System.nanoTime();
        int drawn = count;
        boolean glTouched = false;
        boolean lightOn = false;
        Minecraft mc = null;
        try {
            if (frameSsbo == 0) {
                frameSsbo = GL15.glGenBuffers();
            }

            stagingBuf.position(0);
            stagingBuf.limit(stagingUsedBytes);
            glTouched = true;
            GL15.glBindBuffer(GL43.GL_SHADER_STORAGE_BUFFER, frameSsbo);
            GL15.glBufferData(GL43.GL_SHADER_STORAGE_BUFFER, stagingBuf, GL15.GL_STREAM_DRAW);
            YsmAdapter.INSTANCE.recordSsboOrphan();

            RenderSystem.disableCull();
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
            RenderSystem.disableBlend();

            mc = Minecraft.m_91087_();
            GlStateManager._activeTexture(33986);
            mc.f_91063_.m_109154_().m_109896_();
            lightOn = true;
            GlStateManager._activeTexture(33985);
        mc.f_91063_.m_109155_().m_118087_();
        GlStateManager._bindTexture(RenderSystem.getShaderTexture(1));
        GlStateManager._activeTexture(33984);

        GlStateManager._glUseProgram(BoneSkinShader.program());

        int locProj = BoneSkinShader.locProj();
        if (locProj >= 0) {
            GL20.glUniformMatrix4fv(locProj, false, projScratch);
        }
        int locFogStart = BoneSkinShader.locFogStart();
        if (locFogStart >= 0) {
            GL20.glUniform1f(locFogStart, RenderSystem.getShaderFogStart());
        }
        int locFogEnd = BoneSkinShader.locFogEnd();
        if (locFogEnd >= 0) {
            GL20.glUniform1f(locFogEnd, RenderSystem.getShaderFogEnd());
        }
        int locFogColor = BoneSkinShader.locFogColor();
        if (locFogColor >= 0) {
            float[] fc = RenderSystem.getShaderFogColor();
            GL20.glUniform4f(locFogColor, fc[0], fc[1], fc[2], fc[3]);
        }
        int locFogShape = BoneSkinShader.locFogShape();
        if (locFogShape >= 0) {
            GL20.glUniform1i(locFogShape, RenderSystem.getShaderFogShape().m_202324_());
        }

        Vector3f[] lights = RenderSystemAccessor.ysm$getShaderLightDirections();
        Vector3f l0 = (lights != null && lights.length > 0 && lights[0] != null) ? lights[0] : DEFAULT_LIGHT0;
        Vector3f l1 = (lights != null && lights.length > 1 && lights[1] != null) ? lights[1] : DEFAULT_LIGHT1;
        int locLight0 = BoneSkinShader.locLight0();
        if (locLight0 >= 0) {
            GL20.glUniform3f(locLight0, l0.x, l0.y, l0.z);
        }
        int locLight1 = BoneSkinShader.locLight1();
        if (locLight1 >= 0) {
            GL20.glUniform3f(locLight1, l1.x, l1.y, l1.z);
        }

        int locOverlay = BoneSkinShader.locOverlay();
        int locColor = BoneSkinShader.locColor();
        int locAlphaMode = BoneSkinShader.locAlphaMode();

        int lastVao = -1;
        int lastTex = -1;
        int lastOverlay = Integer.MIN_VALUE;
        float lastR = Float.NaN;
        float lastG = Float.NaN;
        float lastB = Float.NaN;
        float lastA = Float.NaN;

        // Pass 1: alphaMode = 1 (opaque / cutout)
        if (locAlphaMode >= 0) {
            GL20.glUniform1i(locAlphaMode, 1);
        }
        for (int i = 0; i < count; i++) {
            DrawEntry d = entries[i];
            GL30.glBindBufferRange(GL43.GL_SHADER_STORAGE_BUFFER, 0, frameSsbo, d.ssboOffset, d.ssboSize);
            if (d.texId != lastTex) {
                GlStateManager._bindTexture(d.texId);
                lastTex = d.texId;
            }
            if (d.vao != lastVao) {
                GlStateManager._glBindVertexArray(d.vao);
                lastVao = d.vao;
            }
            if (d.packedOverlay != lastOverlay) {
                if (locOverlay >= 0) {
                    GL20.glUniform1i(locOverlay, d.packedOverlay);
                }
                lastOverlay = d.packedOverlay;
            }
            if (d.r != lastR || d.g != lastG || d.b != lastB || d.a != lastA) {
                if (locColor >= 0) {
                    GL20.glUniform4f(locColor, d.r, d.g, d.b, d.a);
                }
                lastR = d.r;
                lastG = d.g;
                lastB = d.b;
                lastA = d.a;
            }
            GL11.glDrawElements(GL11.GL_TRIANGLES, d.indexDrawCount, GL11.GL_UNSIGNED_INT, d.indexOffsetBytes);
        }

        // Pass 2: alphaMode = 2 (translucent)
        if (anyTranslucent) {
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            if (locAlphaMode >= 0) {
                GL20.glUniform1i(locAlphaMode, 2);
            }
            for (int i = 0; i < count; i++) {
                DrawEntry d = entries[i];
                if (!d.translucent) {
                    continue;
                }
                GL30.glBindBufferRange(GL43.GL_SHADER_STORAGE_BUFFER, 0, frameSsbo, d.ssboOffset, d.ssboSize);
                if (d.texId != lastTex) {
                    GlStateManager._bindTexture(d.texId);
                    lastTex = d.texId;
                }
                if (d.vao != lastVao) {
                    GlStateManager._glBindVertexArray(d.vao);
                    lastVao = d.vao;
                }
                if (d.packedOverlay != lastOverlay) {
                    if (locOverlay >= 0) {
                        GL20.glUniform1i(locOverlay, d.packedOverlay);
                    }
                    lastOverlay = d.packedOverlay;
                }
                if (d.r != lastR || d.g != lastG || d.b != lastB || d.a != lastA) {
                    if (locColor >= 0) {
                        GL20.glUniform4f(locColor, d.r, d.g, d.b, d.a);
                    }
                    lastR = d.r;
                    lastG = d.g;
                    lastB = d.b;
                    lastA = d.a;
                }
                GL11.glDrawElements(GL11.GL_TRIANGLES, d.indexDrawCount, GL11.GL_UNSIGNED_INT, d.indexOffsetBytes);
            }
            RenderSystem.disableBlend();
        }

        YsmAdapter.INSTANCE.recordBatchFlush(drawn, System.nanoTime() - startNs);
        } catch (Throwable t) {
            YsmAdapter.INSTANCE.recordError(null, t);
        } finally {
            if (glTouched) {
                try {
                    GL43.glBindBufferBase(GL43.GL_SHADER_STORAGE_BUFFER, 0, 0);
                    GL15.glBindBuffer(GL43.GL_SHADER_STORAGE_BUFFER, 0);
                    GlStateManager._glUseProgram(0);
                    BufferUploader.m_231208_();
                    GlStateManager._glBindVertexArray(0);
                    RenderSystem.disableBlend();
                    if (lightOn && mc != null) {
                        mc.f_91063_.m_109154_().m_109891_();
                    }
                } catch (Throwable ignored) {
                }
            }
            count = 0;
            stagingUsedBytes = 0;
            anyTranslucent = false;
            lastTexLoc = null;
        }
    }

    public static void onResourceReset() {
        count = 0;
        stagingUsedBytes = 0;
        anyTranslucent = false;
        lastTexLoc = null;
        ssboAlign = 0;
        if (frameSsbo != 0 && RenderSystem.isOnRenderThread()) {
            GL15.glDeleteBuffers(frameSsbo);
            frameSsbo = 0;
        }
    }

    private static void ensureStagingCapacity(int needed) {
        if (stagingBuf == null) {
            int cap = Math.max(INITIAL_STAGING_BYTES, needed);
            stagingBuf = MemoryUtil.memAlloc(cap);
            stagingCapacity = cap;
            return;
        }
        if (needed <= stagingCapacity) {
            return;
        }
        int newCap = Math.max(stagingCapacity * 2, needed);
        ByteBuffer grown = MemoryUtil.memAlloc(newCap);
        if (stagingUsedBytes > 0) {
            MemoryUtil.memCopy(MemoryUtil.memAddress(stagingBuf, 0), MemoryUtil.memAddress(grown, 0), stagingUsedBytes);
        }
        MemoryUtil.memFree(stagingBuf);
        stagingBuf = grown;
        stagingCapacity = newCap;
    }

    /**
     * Bit-for-bit match to GpuRenderPath.updatePivotAbsStateBuffer.
     */
    private static void updatePivotAbsStateBuffer(GeoModel model, float[] matrixData, float[] absPivotData) {
        if (absPivotData == null || matrixData == null) {
            return;
        }
        List<GeoModel.BakedBone> bones = model.bakedBones;
        if (bones == null || bones.isEmpty()) {
            return;
        }
        int boneCount = bones.size();
        for (int i = 0; i < boneCount; i++) {
            int base = i * 12;
            if (base + 11 >= matrixData.length) {
                break;
            }
            if (matrixData[base + 11] != 1.0f) {
                continue;
            }
            int outBase = i * 4;
            if (outBase + 2 >= absPivotData.length) {
                continue;
            }
            computeOnePivotAbs(i, bones, matrixData, absPivotData, outBase);
        }
    }

    /**
     * Bit-for-bit match to GpuRenderPath.computeOnePivotAbs.
     */
    private static void computeOnePivotAbs(
            int targetIdx,
            List<GeoModel.BakedBone> bones,
            float[] matrixData,
            float[] absPivotData,
            int outBase
    ) {
        int depth = 0;
        int cur = targetIdx;
        while (cur != -1) {
            if (depth >= pivotAbsPathScratch.length) {
                int[] grown = new int[pivotAbsPathScratch.length * 2];
                System.arraycopy(pivotAbsPathScratch, 0, grown, 0, pivotAbsPathScratch.length);
                pivotAbsPathScratch = grown;
            }
            pivotAbsPathScratch[depth++] = cur;
            cur = bones.get(cur).parentIdx;
        }

        Matrix4f mat = pivotAbsScratchMat.identity();
        boolean visible = true;
        for (int k = depth - 1; k >= 0; k--) {
            int boneIdx = pivotAbsPathScratch[k];
            GeoModel.BakedBone bone = bones.get(boneIdx);
            int base = boneIdx * 12;
            if (base + 11 >= matrixData.length) {
                return;
            }
            float rx = matrixData[base];
            float ry = matrixData[base + 1];
            float rz = matrixData[base + 2];
            float tx = matrixData[base + 3];
            float ty = matrixData[base + 4];
            float tz = matrixData[base + 5];
            float sx = matrixData[base + 6];
            float sy = matrixData[base + 7];
            float sz = matrixData[base + 8];
            if (sx == 0.0f && sy == 0.0f && sz == 0.0f) {
                visible = false;
            }
            if (!visible) {
                return;
            }
            mat.translate(
                    (bone.pivotX - tx) * 0.0625f,
                    (bone.pivotY + ty) * 0.0625f,
                    (bone.pivotZ + tz) * 0.0625f
            );
            mat.rotateZ(rz);
            mat.rotateY(ry);
            mat.rotateX(rx);
            if (sx != 1.0f || sy != 1.0f || sz != 1.0f) {
                mat.scale(sx, sy, sz);
            }
            if (boneIdx == targetIdx) {
                absPivotData[outBase] = -mat.m30() * 16.0f;
                absPivotData[outBase + 1] = mat.m31() * 16.0f;
                absPivotData[outBase + 2] = mat.m32() * 16.0f;
                return;
            }
            mat.translate(
                    -bone.pivotX / 16.0f,
                    -bone.pivotY / 16.0f,
                    -bone.pivotZ / 16.0f
            );
        }
    }
}
