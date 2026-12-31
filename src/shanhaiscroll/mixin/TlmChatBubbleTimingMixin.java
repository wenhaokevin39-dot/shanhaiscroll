package shanhaiscroll.mixin;

import com.github.tartaricacid.touhoulittlemaid.client.renderer.entity.chatbubble.ChatBubbleRenderer;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.entity.chatbubble.EntityGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shanhaiscroll.tlm.TlmAdapter;
import tangyuan.api.TangyuanWorldContext;

/**
 * Zero-alloc micro-timing diagnostic for TLM ChatBubbleRenderer.render.
 */
@Mixin(value = ChatBubbleRenderer.class, remap = false)
public abstract class TlmChatBubbleTimingMixin {
    @Unique
    private long shanhaiscroll$chatStart;

    @Inject(
            method = "render(Lcom/github/tartaricacid/touhoulittlemaid/client/renderer/entity/chatbubble/EntityGraphics;)V",
            at = @At("HEAD")
    )
    private void shanhaiscroll$chatBegin(EntityGraphics graphics, CallbackInfo ci) {
        shanhaiscroll$chatStart = TangyuanWorldContext.isWorldActive() ? System.nanoTime() : 0L;
    }

    @Inject(
            method = "render(Lcom/github/tartaricacid/touhoulittlemaid/client/renderer/entity/chatbubble/EntityGraphics;)V",
            at = @At("RETURN")
    )
    private void shanhaiscroll$chatEnd(EntityGraphics graphics, CallbackInfo ci) {
        long start = shanhaiscroll$chatStart;
        if (start != 0L) {
            shanhaiscroll$chatStart = 0L;
            TlmAdapter.INSTANCE.recordChatBubble(System.nanoTime() - start);
        }
    }
}
