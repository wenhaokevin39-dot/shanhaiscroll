package shanhaiscroll.mixin;

import com.github.tartaricacid.touhoulittlemaid.api.entity.IMaid;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.entity.EntityMaidRenderer;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.entity.chatbubble.ChatBubbleRenderer;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.entity.chatbubble.EntityGraphics;
import com.github.tartaricacid.touhoulittlemaid.compat.gun.swarfare.SWarfareCompat;
import com.github.tartaricacid.touhoulittlemaid.compat.patpat.PatPatCompat;
import com.github.tartaricacid.touhoulittlemaid.config.subconfig.MaidConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidConfigManager;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.geo.IGeoEntity;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.geo.IGeoEntityRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shanhaiscroll.tlm.TlmAdapter;
import tangyuan.api.TangyuanWorldContext;

/**
 * Fast-paths YSM maids past unused MaidModels lookups + RenderMaidEvent in
 * EntityMaidRenderer.render, skips empty chat bubbles for both YSM and non-YSM maids,
 * and records YSM maid geoRender timing.
 */
@Mixin(value = EntityMaidRenderer.class, remap = false)
public abstract class TlmEntityMaidTimingMixin {
    @Shadow
    private IGeoEntityRenderer<Mob> ysmMaidRenderer;

    @Shadow
    private ChatBubbleRenderer chatBubbleRenderer2;

    @Unique
    private long shanhaiscroll$ysmStart;

    @Unique
    private Mob shanhaiscroll$curRenderMob;

    @Inject(
            method = "m_7392_(Lnet/minecraft/world/entity/Mob;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void shanhaiscroll$ysmFastPath(Mob entity, float entityYaw, float partialTicks, PoseStack poseStack,
                                           MultiBufferSource buffer, int packedLight, CallbackInfo ci) {
        Mob prev = shanhaiscroll$curRenderMob;
        shanhaiscroll$curRenderMob = entity;
        if (!TlmAdapter.INSTANCE.isFrameEnabled()
                || !TlmAdapter.INSTANCE.isAnimOptEnabled()
                || this.ysmMaidRenderer == null) {
            return;
        }
        IMaid maid = IMaid.convert(entity);
        if (maid == null || !maid.isYsmModel()) {
            return;
        }
        try {
            if (SWarfareCompat.shouldHideLivingRender(entity)) {
                ci.cancel();
                return;
            }
            EntityMaid strictMaid = maid.asStrictMaid();
            if (strictMaid != null
                    && Boolean.TRUE.equals(MaidConfig.GLOBAL_MAID_SHOW_CHAT_BUBBLE.get())
                    && strictMaid.getConfigManager().isChatBubbleShow()) {
                var col = strictMaid.getChatBubbleManager().getChatBubbleDataCollection();
                if (col == null || col.isEmpty()) {
                    TlmAdapter.INSTANCE.recordChatBubbleEmptySkip();
                } else {
                    poseStack.m_85836_();
                    float y = strictMaid.m_278726_();
                    if (strictMaid.isMaidInSittingPose()) {
                        y -= 0.25F;
                    }
                    poseStack.m_252880_(0.0F, y, 0.0F);
                    poseStack.m_252781_(((EntityMaidRenderer) (Object) this).getDispatcher().m_253208_());
                    poseStack.m_85841_(-0.025F, -0.025F, 0.025F);
                    this.chatBubbleRenderer2.render(new EntityGraphics(buffer, poseStack, strictMaid, packedLight, partialTicks));
                    poseStack.m_85849_();
                }
            }
            IGeoEntity geoEntity = this.ysmMaidRenderer.getGeoEntity(entity);
            geoEntity.setYsmModel(maid.getYsmModelId(), maid.getYsmModelTexture());
            if (strictMaid != null) {
                geoEntity.updateRoamingVars(strictMaid.roamingVars);
            }
            PatPatCompat.renderPat(entity, poseStack, partialTicks);
            long start = TangyuanWorldContext.isWorldActive() ? System.nanoTime() : 0L;
            try {
                this.ysmMaidRenderer.geoRender(entity, entityYaw, partialTicks, poseStack, buffer, packedLight);
            } finally {
                if (start != 0L) {
                    TlmAdapter.INSTANCE.recordYsmRender(System.nanoTime() - start);
                }
            }
            TlmAdapter.INSTANCE.recordYsmFastPathHit();
            ci.cancel();
        } finally {
            shanhaiscroll$curRenderMob = prev;
        }
    }

    @Inject(
            method = "m_7392_(Lnet/minecraft/world/entity/Mob;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("RETURN")
    )
    private void shanhaiscroll$clearCurMob(CallbackInfo ci) {
        shanhaiscroll$curRenderMob = null;
    }

    @Redirect(
            method = "m_7392_(Lnet/minecraft/world/entity/Mob;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/github/tartaricacid/touhoulittlemaid/entity/passive/MaidConfigManager;isChatBubbleShow()Z"
            )
    )
    private boolean shanhaiscroll$skipEmptyChatBubble(MaidConfigManager cfg) {
        if (!cfg.isChatBubbleShow()) {
            return false;
        }
        if (TlmAdapter.INSTANCE.isFrameEnabled()
                && TlmAdapter.INSTANCE.isAnimOptEnabled()
                && shanhaiscroll$curRenderMob instanceof EntityMaid m) {
            var col = m.getChatBubbleManager().getChatBubbleDataCollection();
            if (col == null || col.isEmpty()) {
                TlmAdapter.INSTANCE.recordChatBubbleEmptySkip();
                return false;
            }
        }
        return true;
    }

    @Inject(
            method = "m_7392_(Lnet/minecraft/world/entity/Mob;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/github/tartaricacid/touhoulittlemaid/geckolib3/geo/IGeoEntityRenderer;geoRender(Lnet/minecraft/world/entity/Entity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
                    shift = At.Shift.BEFORE
            )
    )
    private void shanhaiscroll$ysmBegin(Mob entity, float entityYaw, float partialTicks, PoseStack poseStack,
                                        MultiBufferSource buffer, int packedLight, CallbackInfo ci) {
        shanhaiscroll$ysmStart = TangyuanWorldContext.isWorldActive() ? System.nanoTime() : 0L;
    }

    @Inject(
            method = "m_7392_(Lnet/minecraft/world/entity/Mob;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/github/tartaricacid/touhoulittlemaid/geckolib3/geo/IGeoEntityRenderer;geoRender(Lnet/minecraft/world/entity/Entity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
                    shift = At.Shift.AFTER
            )
    )
    private void shanhaiscroll$ysmEnd(Mob entity, float entityYaw, float partialTicks, PoseStack poseStack,
                                      MultiBufferSource buffer, int packedLight, CallbackInfo ci) {
        long start = shanhaiscroll$ysmStart;
        if (start != 0L) {
            shanhaiscroll$ysmStart = 0L;
            TlmAdapter.INSTANCE.recordYsmRender(System.nanoTime() - start);
        }
    }
}
