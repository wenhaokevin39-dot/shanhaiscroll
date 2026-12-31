package shanhaiscroll.mixin;

import com.elfmcys.yesstevemodel.client.compat.touhoulittlemaid.MaidEntityRenderer;
import com.elfmcys.yesstevemodel.client.compat.touhoulittlemaid.capability.MaidCapability;
import com.elfmcys.yesstevemodel.client.compat.touhoulittlemaid.capability.MaidCapabilityProvider;
import com.elfmcys.yesstevemodel.geckolib3.core.event.predicate.AnimationEvent;
import com.elfmcys.yesstevemodel.geckolib3.model.provider.data.EntityModelData;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraftforge.common.util.LazyOptional;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shanhaiscroll.ysm.YsmAdapter;

/**
 * Provides an O(1) active-maid capability cache during MaidEntityRenderer.render
 * so maidLayerRenderer lookups skip capability map queries.
 */
@Mixin(value = MaidEntityRenderer.class, remap = false)
public abstract class YsmMaidEntityRendererMixin {
    @Unique
    private EntityMaid shanhaiscroll$activeMaid;

    @Unique
    private MaidCapability shanhaiscroll$activeCap;

    @Inject(
            method = "geoRender(Lcom/github/tartaricacid/touhoulittlemaid/entity/passive/EntityMaid;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void shanhaiscroll$geoRenderNoLambda(
            EntityMaid maid,
            float entityYaw,
            float partialTicks,
            PoseStack poseStack,
            MultiBufferSource bufferSource,
            int packedLight,
            CallbackInfo ci
    ) {
        if (!YsmAdapter.INSTANCE.isEnabled() || YsmAdapter.INSTANCE.isLatched()) {
            return;
        }
        LazyOptional<MaidCapability> opt = maid.getCapability(MaidCapabilityProvider.MAID_CAP, null);
        if (opt.isPresent()) {
            MaidCapability cap = opt.orElse(null);
            if (cap != null) {
                ((MaidEntityRenderer) (Object) this).renderEntity(cap, entityYaw, partialTicks, poseStack, bufferSource, packedLight);
            }
        }
        ci.cancel();
    }

    @Inject(
            method = "render(Lcom/elfmcys/yesstevemodel/client/compat/touhoulittlemaid/capability/MaidCapability;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILcom/elfmcys/yesstevemodel/geckolib3/core/event/predicate/AnimationEvent;Lcom/elfmcys/yesstevemodel/geckolib3/model/provider/data/EntityModelData;)V",
            at = @At("HEAD")
    )
    private void shanhaiscroll$renderEnter(
            MaidCapability cap,
            float entityYaw,
            PoseStack poseStack,
            MultiBufferSource bufferSource,
            int packedLight,
            AnimationEvent<?> event,
            EntityModelData modelData,
            CallbackInfo ci
    ) {
        if (cap != null) {
            EntityMaid m = cap.getEntity();
            if (m != null) {
                shanhaiscroll$activeMaid = m;
                shanhaiscroll$activeCap = cap;
            }
        }
    }

    @Inject(
            method = "render(Lcom/elfmcys/yesstevemodel/client/compat/touhoulittlemaid/capability/MaidCapability;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILcom/elfmcys/yesstevemodel/geckolib3/core/event/predicate/AnimationEvent;Lcom/elfmcys/yesstevemodel/geckolib3/model/provider/data/EntityModelData;)V",
            at = @At("RETURN")
    )
    private void shanhaiscroll$renderExit(CallbackInfo ci) {
        shanhaiscroll$activeMaid = null;
        shanhaiscroll$activeCap = null;
    }

    @Inject(
            method = "getMaidCapability(Lcom/github/tartaricacid/touhoulittlemaid/entity/passive/EntityMaid;)Lcom/elfmcys/yesstevemodel/client/compat/touhoulittlemaid/capability/MaidCapability;",
            at = @At("HEAD"),
            cancellable = true
    )
    private void shanhaiscroll$fastGetMaidCapability(EntityMaid maid, CallbackInfoReturnable<MaidCapability> cir) {
        if (YsmAdapter.INSTANCE.isEnabled()
                && !YsmAdapter.INSTANCE.isLatched()
                && maid != null
                && maid == shanhaiscroll$activeMaid
                && shanhaiscroll$activeCap != null) {
            YsmAdapter.INSTANCE.recordCapCacheHit();
            cir.setReturnValue(shanhaiscroll$activeCap);
        }
    }
}
