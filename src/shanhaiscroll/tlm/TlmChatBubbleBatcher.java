package shanhaiscroll.tlm;

import com.github.tartaricacid.touhoulittlemaid.client.renderer.entity.chatbubble.IChatBubbleRenderer;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.entity.chatbubble.implement.ProgressChatBubbleRenderer;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.entity.chatbubble.implement.TextChatBubbleRenderer;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;
import tangyuan.api.TangyuanWorldContext;

/**
 * Bounded per-texture BufferBuilder batcher for TLM ChatBubble background quads.
 * Never touches Tesselator.getInstance().getBuilder(), so third-party renderers stay isolated.
 */
public final class TlmChatBubbleBatcher {
    private static final int MAX_TEXTURES = 8;
    private static final int INITIAL_BUFFER_BYTES = 4096;

    private static final ResourceLocation[] TEXTURES = new ResourceLocation[MAX_TEXTURES];
    private static final BufferBuilder[] BUFFERS = new BufferBuilder[MAX_TEXTURES];
    private static int activeCount;
    private static boolean inBackground;
    private static boolean hasPending;

    private TlmChatBubbleBatcher() {
    }

    private static boolean isDeferredOnlyRenderer(IChatBubbleRenderer r) {
        return r instanceof TextChatBubbleRenderer
                || r instanceof ProgressChatBubbleRenderer
                || (r != null && "studio.fantasyit.maid_storage_manager.render.CraftingChatBubbleRenderer".equals(r.getClass().getName()));
    }

    public static void enterBackground() {
        inBackground = TlmAdapter.INSTANCE.isFrameEnabled()
                && TlmAdapter.INSTANCE.isAnimOptEnabled()
                && TangyuanWorldContext.isWorldActive();
    }

    public static void exitBackground(IChatBubbleRenderer renderer) {
        inBackground = false;
        if (hasPending && !isDeferredOnlyRenderer(renderer)) {
            flushAll();
        }
    }

    public static void ensureExited() {
        inBackground = false;
    }

    private static BufferBuilder getOrAllocBuffer(ResourceLocation texture) {
        for (int i = 0; i < activeCount; i++) {
            if (texture.equals(TEXTURES[i])) {
                return BUFFERS[i];
            }
        }
        if (activeCount >= MAX_TEXTURES) {
            flushAll();
        }
        int idx = activeCount++;
        TEXTURES[idx] = texture;
        BufferBuilder buf = BUFFERS[idx];
        if (buf == null) {
            buf = new BufferBuilder(INITIAL_BUFFER_BYTES);
            BUFFERS[idx] = buf;
        }
        return buf;
    }

    public static boolean tryBatchQuad(
            ResourceLocation texture,
            PoseStack pose,
            int packedLight,
            int x1, int x2,
            int y1, int y2,
            int z,
            float u0, float u1,
            float v0, float v1
    ) {
        if (!inBackground || texture == null || pose == null) {
            return false;
        }
        BufferBuilder buf = getOrAllocBuffer(texture);
        if (!buf.m_85732_()) {
            buf.m_166779_(VertexFormat.Mode.QUADS, DefaultVertexFormat.f_85820_);
        }
        Matrix4f mat = pose.m_85850_().m_252922_();
        buf.m_252986_(mat, (float) x1, (float) y1, (float) z).m_193479_(-1).m_7421_(u0, v0).m_85969_(packedLight).m_5752_();
        buf.m_252986_(mat, (float) x1, (float) y2, (float) z).m_193479_(-1).m_7421_(u0, v1).m_85969_(packedLight).m_5752_();
        buf.m_252986_(mat, (float) x2, (float) y2, (float) z).m_193479_(-1).m_7421_(u1, v1).m_85969_(packedLight).m_5752_();
        buf.m_252986_(mat, (float) x2, (float) y1, (float) z).m_193479_(-1).m_7421_(u1, v0).m_85969_(packedLight).m_5752_();
        hasPending = true;
        TlmAdapter.INSTANCE.recordChatBubbleQuad();
        return true;
    }

    public static void flushAll() {
        if (!hasPending) {
            return;
        }
        hasPending = false;
        int count = activeCount;
        activeCount = 0;

        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
        RenderSystem.setShader(GameRenderer::m_172835_);

        for (int i = 0; i < count; i++) {
            ResourceLocation tex = TEXTURES[i];
            TEXTURES[i] = null;
            BufferBuilder buf = BUFFERS[i];
            if (buf != null && buf.m_85732_()) {
                if (tex != null) {
                    RenderSystem.setShaderTexture(0, tex);
                    BufferBuilder.RenderedBuffer rendered = buf.m_231175_();
                    BufferUploader.m_231202_(rendered);
                    TlmAdapter.INSTANCE.recordChatBubbleDraw();
                } else {
                    buf.m_85729_();
                }
            }
        }
    }

    public static void reset() {
        inBackground = false;
        hasPending = false;
        int count = activeCount;
        activeCount = 0;
        for (int i = 0; i < count; i++) {
            TEXTURES[i] = null;
        }
        for (int i = 0; i < BUFFERS.length; i++) {
            BufferBuilder buf = BUFFERS[i];
            if (buf != null && buf.m_85732_()) {
                buf.m_85729_();
            }
        }
    }
}
