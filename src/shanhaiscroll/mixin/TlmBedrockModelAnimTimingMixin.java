package shanhaiscroll.mixin;

import com.github.tartaricacid.touhoulittlemaid.client.model.bedrock.BedrockModel;
import java.util.List;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shanhaiscroll.tlm.TlmAdapter;
import shanhaiscroll.tlm.TlmJsAnimCache;
import tangyuan.api.TangyuanWorldContext;

@Mixin(value = BedrockModel.class, remap = false)
public abstract class TlmBedrockModelAnimTimingMixin {
    @Shadow
    private List<Object> animations;

    @Unique
    private long shanhaiscroll$jsAnimStart;

    @Unique
    private int shanhaiscroll$glSeqBefore;

    @Unique
    private boolean shanhaiscroll$shouldSnapshot;

    @Inject(
            method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void shanhaiscroll$jsAnimBegin(LivingEntity entity, float limbSwing, float limbSwingAmount,
                                           float ageInTicks, float netHeadYaw, float headPitch, CallbackInfo ci) {
        long start = TangyuanWorldContext.isWorldActive() ? System.nanoTime() : 0L;
        shanhaiscroll$jsAnimStart = start;
        shanhaiscroll$shouldSnapshot = false;
        BedrockModel<?> self = (BedrockModel<?>) (Object) this;
        if (TlmJsAnimCache.tryApplyCached(self, this.animations, entity, limbSwing, limbSwingAmount, netHeadYaw, headPitch)) {
            if (start != 0L) {
                shanhaiscroll$jsAnimStart = 0L;
                TlmAdapter.INSTANCE.recordJsAnim(System.nanoTime() - start);
            }
            ci.cancel();
            return;
        }
        shanhaiscroll$glSeqBefore = TlmJsAnimCache.glMutationSeq();
        shanhaiscroll$shouldSnapshot = true;
    }

    @Inject(
            method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V",
            at = @At("RETURN")
    )
    private void shanhaiscroll$jsAnimEnd(LivingEntity entity, float limbSwing, float limbSwingAmount,
                                         float ageInTicks, float netHeadYaw, float headPitch, CallbackInfo ci) {
        if (shanhaiscroll$shouldSnapshot) {
            shanhaiscroll$shouldSnapshot = false;
            BedrockModel<?> self = (BedrockModel<?>) (Object) this;
            TlmJsAnimCache.recordEvaluated(
                    self, this.animations, entity, limbSwing, limbSwingAmount, netHeadYaw, headPitch, shanhaiscroll$glSeqBefore);
        }
        long start = shanhaiscroll$jsAnimStart;
        if (start != 0L) {
            shanhaiscroll$jsAnimStart = 0L;
            TlmAdapter.INSTANCE.recordJsAnim(System.nanoTime() - start);
        }
    }
}
