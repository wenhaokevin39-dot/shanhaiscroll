package shanhaiscroll.mts;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import mcinterface1201.InterfaceRender;
import minecrafttransportsimulator.baseclasses.ColorRGB;
import minecrafttransportsimulator.baseclasses.RotationMatrix;
import minecrafttransportsimulator.baseclasses.TransformationMatrix;
import minecrafttransportsimulator.rendering.RenderableData;
import net.minecraft.client.renderer.RenderType;
import org.joml.Matrix4f;
import tangyuan.api.TangyuanMesh;

/**
 * Render-thread-only bounded LRU cache (256 entries) for static MTS 3D world text meshes.
 * Uses a reusable mutable PROBE_KEY so cache hits allocate zero objects.
 */
public final class MtsTextCache {
    private static final int MAX_ENTRIES = 256;

    private static long totalBytes;

    private static final LinkedHashMap<TextKey, CachedTextEntry> LRU =
            new LinkedHashMap<>(MAX_ENTRIES, 0.75F, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<TextKey, CachedTextEntry> eldest) {
                    if (size() > MAX_ENTRIES) {
                        totalBytes -= eldest.getValue().estimatedBytes;
                        return true;
                    }
                    return false;
                }
            };

    private static final TextKey PROBE_KEY = new TextKey();
    private static final TransformationMatrix TEXT_TR_SCRATCH = new TransformationMatrix();
    private static final Matrix4f TEXT_M4_SCRATCH = new Matrix4f();

    private static boolean capturing;
    private static boolean captureAborted;
    private static Object captureFont;
    private static TextKey captureKey;
    private static float captureEffScale;
    private static final ArrayList<CachedTextChunk> captureChunks = new ArrayList<>(4);

    private MtsTextCache() {
    }

    public static void clear() {
        LRU.clear();
        totalBytes = 0L;
        abortCapture();
    }

    public static int entryCount() {
        return LRU.size();
    }

    public static long estimatedBytes() {
        return Math.max(0L, totalBytes);
    }

    public static boolean isCacheableText(String text) {
        if (text == null || text.isEmpty()) return false;
        if (text.indexOf(274) >= 0) return false;
        return text.indexOf("\u00a7k") < 0;
    }

    public static boolean isCapturing() {
        return capturing && !captureAborted;
    }

    public static boolean isCapturingFor(Object font) {
        return capturing && captureFont == font;
    }

    public static void abortCapture() {
        capturing = false;
        captureAborted = false;
        captureFont = null;
        captureKey = null;
        captureEffScale = 0.0F;
        captureChunks.clear();
    }

    public static CachedTextEntry lookup(
            Object fontData, String text, Object alignment,
            float scale, boolean autoScale, int wrapWidth, boolean renderScaled,
            ColorRGB color
    ) {
        PROBE_KEY.set(fontData, text, alignment,
                Float.floatToRawIntBits(scale), autoScale, wrapWidth, renderScaled,
                Float.floatToRawIntBits(color.red),
                Float.floatToRawIntBits(color.green),
                Float.floatToRawIntBits(color.blue));
        return LRU.get(PROBE_KEY);
    }

    public static void beginCapture(
            Object fontData, String text, Object alignment,
            float scale, boolean autoScale, int wrapWidth, boolean renderScaled,
            ColorRGB color, float effScale
    ) {
        capturing = true;
        captureAborted = false;
        captureFont = fontData;
        captureEffScale = effScale;
        captureKey = new TextKey().set(fontData, text, alignment,
                Float.floatToRawIntBits(scale), autoScale, wrapWidth, renderScaled,
                Float.floatToRawIntBits(color.red),
                Float.floatToRawIntBits(color.green),
                Float.floatToRawIntBits(color.blue));
        captureChunks.clear();
    }

    public static void addCapturedChunk(
            String texture, float r, float g, float b, float a,
            boolean isTranslucent, boolean enableBrightBlending,
            RenderType rt, boolean isLit, long rtGen, TangyuanMesh mesh
    ) {
        if (!capturing || captureAborted) return;
        CachedTextChunk chunk = new CachedTextChunk(texture, r, g, b, a, isTranslucent, enableBrightBlending, mesh);
        chunk.rtGen = rtGen;
        if (isLit) chunk.rtLit = rt;
        else chunk.rtNormal = rt;
        captureChunks.add(chunk);
    }

    public static void finishCapture(double adjX, double adjY, double adjZ) {
        if (!capturing) return;
        try {
            if (!captureAborted && !captureChunks.isEmpty() && captureKey != null) {
                CachedTextChunk[] arr = captureChunks.toArray(new CachedTextChunk[0]);
                CachedTextEntry newEntry = new CachedTextEntry(captureEffScale, adjX, adjY, adjZ, arr);
                CachedTextEntry prev = LRU.put(captureKey, newEntry);
                if (prev != null) {
                    totalBytes -= prev.estimatedBytes;
                }
                totalBytes += newEntry.estimatedBytes;
                MtsAdapter.INSTANCE.recordTextCacheMiss();
            }
        } finally {
            abortCapture();
        }
    }

    public static boolean submitCached(
            CachedTextEntry entry,
            TransformationMatrix transform,
            RotationMatrix rotation,
            boolean renderLit,
            int worldLightValue,
            Map<?, ?> renderTypes
    ) {
        if (entry == null || renderTypes == null || InterfaceRender.matrixStack == null) {
            return false;
        }
        long gen = MtsRenderPipeline.meshGeneration();
        CachedTextChunk[] chunks = entry.chunks;
        // Phase 1: Atomically verify ALL chunks have valid RenderTypes before submitting any chunk.
        for (int i = 0; i < chunks.length; i++) {
            CachedTextChunk c = chunks[i];
            if (c.rtGen != gen) {
                c.rtNormal = null;
                c.rtLit = null;
                c.rtGen = gen;
            }
            RenderType rt = renderLit ? c.rtLit : c.rtNormal;
            if (rt == null) {
                RenderableData.LightingMode mode = renderLit
                        ? RenderableData.LightingMode.IGNORE_ALL_LIGHTING
                        : RenderableData.LightingMode.NORMAL;
                String typeID = String.valueOf(c.texture) + c.isTranslucent + mode + c.enableBrightBlending;
                Object obj = renderTypes.get(typeID);
                if (!(obj instanceof RenderType rtype) || rtype.m_110508_() != DefaultVertexFormat.f_85812_) {
                    return false;
                }
                rt = rtype;
                if (renderLit) c.rtLit = rt;
                else c.rtNormal = rt;
            }
        }

        // Phase 2: Compute text local transform matching RenderText$FontData.renderText verbatim.
        TEXT_TR_SCRATCH.set(transform);
        if (rotation != null) {
            TEXT_TR_SCRATCH.applyRotation(rotation);
        }
        TEXT_TR_SCRATCH.applyScaling(entry.effScale, entry.effScale, entry.effScale);
        TEXT_TR_SCRATCH.applyTranslation(entry.adjX, entry.adjY, entry.adjZ);

        Matrix4f mat = TEXT_M4_SCRATCH;
        mat.m00((float) TEXT_TR_SCRATCH.m00);
        mat.m01((float) TEXT_TR_SCRATCH.m10);
        mat.m02((float) TEXT_TR_SCRATCH.m20);
        mat.m03((float) TEXT_TR_SCRATCH.m30);
        mat.m10((float) TEXT_TR_SCRATCH.m01);
        mat.m11((float) TEXT_TR_SCRATCH.m11);
        mat.m12((float) TEXT_TR_SCRATCH.m21);
        mat.m13((float) TEXT_TR_SCRATCH.m31);
        mat.m20((float) TEXT_TR_SCRATCH.m02);
        mat.m21((float) TEXT_TR_SCRATCH.m12);
        mat.m22((float) TEXT_TR_SCRATCH.m22);
        mat.m23((float) TEXT_TR_SCRATCH.m32);
        mat.m30((float) TEXT_TR_SCRATCH.m03);
        mat.m31((float) TEXT_TR_SCRATCH.m13);
        mat.m32((float) TEXT_TR_SCRATCH.m23);
        mat.m33((float) TEXT_TR_SCRATCH.m33);
        InterfaceRender.matrixStack.m_85850_().m_252922_().mul(mat, mat);

        for (int i = 0; i < chunks.length; i++) {
            CachedTextChunk c = chunks[i];
            RenderType rt = renderLit ? c.rtLit : c.rtNormal;
            boolean translucent = c.isTranslucent || c.enableBrightBlending;
            if (!MtsRenderPipeline.submitPrebuiltTextChunk(
                    rt, c.mesh, mat, c.r, c.g, c.b, c.a, worldLightValue, translucent, c.enableBrightBlending, renderLit)) {
                return false;
            }
        }
        MtsAdapter.INSTANCE.recordTextCacheHit();
        return true;
    }

    static final class CachedTextChunk {
        final String texture;
        final float r, g, b, a;
        final boolean isTranslucent, enableBrightBlending;
        final TangyuanMesh mesh;
        long rtGen;
        RenderType rtNormal;
        RenderType rtLit;

        CachedTextChunk(String texture, float r, float g, float b, float a,
                        boolean isTranslucent, boolean enableBrightBlending, TangyuanMesh mesh) {
            this.texture = texture;
            this.r = r;
            this.g = g;
            this.b = b;
            this.a = a;
            this.isTranslucent = isTranslucent;
            this.enableBrightBlending = enableBrightBlending;
            this.mesh = mesh;
        }
    }

    public static final class CachedTextEntry {
        final float effScale;
        final double adjX, adjY, adjZ;
        final CachedTextChunk[] chunks;
        final long estimatedBytes;

        CachedTextEntry(float effScale, double adjX, double adjY, double adjZ, CachedTextChunk[] chunks) {
            this.effScale = effScale;
            this.adjX = adjX;
            this.adjY = adjY;
            this.adjZ = adjZ;
            this.chunks = chunks;
            long bytes = 128L;
            for (int i = 0; i < chunks.length; i++) {
                bytes += chunks[i].mesh.estimatedBytes() + 64L;
            }
            this.estimatedBytes = bytes;
        }
    }

    static final class TextKey {
        Object fontData;
        String text;
        Object alignment;
        int scaleBits;
        boolean autoScale;
        int wrapWidth;
        boolean renderScaled;
        int rBits, gBits, bBits;
        int hash;

        TextKey set(Object fontData, String text, Object alignment,
                    int scaleBits, boolean autoScale, int wrapWidth, boolean renderScaled,
                    int rBits, int gBits, int bBits) {
            this.fontData = fontData;
            this.text = text;
            this.alignment = alignment;
            this.scaleBits = scaleBits;
            this.autoScale = autoScale;
            this.wrapWidth = wrapWidth;
            this.renderScaled = renderScaled;
            this.rBits = rBits;
            this.gBits = gBits;
            this.bBits = bBits;
            int h = System.identityHashCode(fontData);
            h = 31 * h + text.hashCode();
            h = 31 * h + System.identityHashCode(alignment);
            h = 31 * h + scaleBits;
            h = 31 * h + (autoScale ? 1231 : 1237);
            h = 31 * h + wrapWidth;
            h = 31 * h + (renderScaled ? 1231 : 1237);
            h = 31 * h + rBits;
            h = 31 * h + gBits;
            h = 31 * h + bBits;
            this.hash = h;
            return this;
        }

        @Override
        public int hashCode() {
            return hash;
        }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) return true;
            if (!(obj instanceof TextKey o)) return false;
            return hash == o.hash
                    && fontData == o.fontData
                    && alignment == o.alignment
                    && scaleBits == o.scaleBits
                    && autoScale == o.autoScale
                    && wrapWidth == o.wrapWidth
                    && renderScaled == o.renderScaled
                    && rBits == o.rBits
                    && gBits == o.gBits
                    && bBits == o.bBits
                    && Objects.equals(text, o.text);
        }
    }
}
