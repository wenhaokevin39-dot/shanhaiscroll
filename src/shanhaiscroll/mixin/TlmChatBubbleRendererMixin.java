package shanhaiscroll.mixin;

import com.github.tartaricacid.touhoulittlemaid.client.renderer.entity.chatbubble.ChatBubbleRenderer;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.entity.chatbubble.EntityGraphics;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.entity.chatbubble.IChatBubbleRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shanhaiscroll.tlm.TlmChatBubbleBatcher;

@Mixin(value = ChatBubbleRenderer.class, remap = false)
public abstract class TlmChatBubbleRendererMixin {
    @Inject(
            method = "renderChatBubble(Lcom/github/tartaricacid/touhoulittlemaid/client/renderer/entity/chatbubble/EntityGraphics;Lcom/github/tartaricacid/touhoulittlemaid/client/renderer/entity/chatbubble/IChatBubbleRenderer;Lcom/github/tartaricacid/touhoulittlemaid/client/renderer/entity/chatbubble/IChatBubbleRenderer$Position;I)V",
            at = @At("HEAD")
    )
    private void shanhaiscroll$enterBubbleBg(
            EntityGraphics graphics, IChatBubbleRenderer renderer, IChatBubbleRenderer.Position position, int color,
            CallbackInfo ci
    ) {
        TlmChatBubbleBatcher.enterBackground();
    }

    @Inject(
            method = "renderChatBubble(Lcom/github/tartaricacid/touhoulittlemaid/client/renderer/entity/chatbubble/EntityGraphics;Lcom/github/tartaricacid/touhoulittlemaid/client/renderer/entity/chatbubble/IChatBubbleRenderer;Lcom/github/tartaricacid/touhoulittlemaid/client/renderer/entity/chatbubble/IChatBubbleRenderer$Position;I)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/github/tartaricacid/touhoulittlemaid/client/renderer/entity/chatbubble/IChatBubbleRenderer;render(Lcom/github/tartaricacid/touhoulittlemaid/client/renderer/entity/EntityMaidRenderer;Lcom/github/tartaricacid/touhoulittlemaid/client/renderer/entity/chatbubble/EntityGraphics;)V"
            )
    )
    private void shanhaiscroll$exitBubbleBg(
            EntityGraphics graphics, IChatBubbleRenderer renderer, IChatBubbleRenderer.Position position, int color,
            CallbackInfo ci
    ) {
        TlmChatBubbleBatcher.exitBackground(renderer);
    }

    @Inject(
            method = "renderChatBubble(Lcom/github/tartaricacid/touhoulittlemaid/client/renderer/entity/chatbubble/EntityGraphics;Lcom/github/tartaricacid/touhoulittlemaid/client/renderer/entity/chatbubble/IChatBubbleRenderer;Lcom/github/tartaricacid/touhoulittlemaid/client/renderer/entity/chatbubble/IChatBubbleRenderer$Position;I)V",
            at = @At("RETURN")
    )
    private void shanhaiscroll$ensureBubbleBgExited(
            EntityGraphics graphics, IChatBubbleRenderer renderer, IChatBubbleRenderer.Position position, int color,
            CallbackInfo ci
    ) {
        TlmChatBubbleBatcher.ensureExited();
    }
}
