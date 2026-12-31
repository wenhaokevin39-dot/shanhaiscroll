package shanhaiscroll.mixin;

import com.github.tartaricacid.touhoulittlemaid.client.renderer.entity.chatbubble.EntityGraphics;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shanhaiscroll.tlm.TlmChatBubbleBatcher;

@Mixin(value = EntityGraphics.class, remap = false)
public abstract class TlmEntityGraphicsMixin {
    @Shadow
    @Final
    private PoseStack pose;

    @Shadow
    @Final
    private int packedLight;

    @Inject(
            method = "innerBlit(Lnet/minecraft/resources/ResourceLocation;IIIIIFFFF)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void shanhaiscroll$batchInnerBlit(
            ResourceLocation tex,
            int x1, int x2, int y1, int y2, int z,
            float u0, float u1, float v0, float v1,
            CallbackInfo ci
    ) {
        if (TlmChatBubbleBatcher.tryBatchQuad(tex, this.pose, this.packedLight, x1, x2, y1, y2, z, u0, u1, v0, v1)) {
            ci.cancel();
        }
    }
}
