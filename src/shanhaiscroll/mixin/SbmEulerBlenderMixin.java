package shanhaiscroll.mixin;

import com.maydaymemory.mae.basic.DummyPose;
import com.maydaymemory.mae.basic.Pose;
import com.maydaymemory.mae.blend.SimpleEulerAdditiveBlender;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shanhaiscroll.sbm.SbmAdapter;

/**
 * Zero-alloc fast-path skipping additive blending when either input is DummyPose.INSTANCE.
 */
@Mixin(value = SimpleEulerAdditiveBlender.class, remap = false)
public abstract class SbmEulerBlenderMixin {
    @Inject(
            method = "blend(Lcom/maydaymemory/mae/basic/Pose;Lcom/maydaymemory/mae/basic/Pose;)Lcom/maydaymemory/mae/basic/Pose;",
            at = @At("HEAD"),
            cancellable = true
    )
    private void shanhaiscroll$skipDummyBlend(Pose base, Pose additive, CallbackInfoReturnable<Pose> cir) {
        if (!SbmAdapter.INSTANCE.isFrameEnabled() || !SbmAdapter.INSTANCE.isAnimOptEnabled()) {
            return;
        }
        if (additive == DummyPose.INSTANCE) {
            SbmAdapter.INSTANCE.recordDummyBlendSkipped();
            cir.setReturnValue(base);
        } else if (base == DummyPose.INSTANCE) {
            SbmAdapter.INSTANCE.recordDummyBlendSkipped();
            cir.setReturnValue(additive);
        }
    }
}
