package shanhaiscroll.mixin;

import com.github.tartaricacid.touhoulittlemaid.geckolib3.core.AnimatableEntity;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.core.builder.Animation;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.core.builder.AnimationBuilder;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.core.builder.RawAnimation;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.core.controller.AnimationController;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.geo.animated.AnimatedGeoModel;
import java.util.List;
import java.util.Objects;
import java.util.Queue;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shanhaiscroll.tlm.TlmAdapter;

/**
 * Adds a zero-alloc single-animation equality fast-path and a per-(model, resourceEpoch, name)
 * negative cache for missing animations on AnimationController.setAnimation.
 */
@Mixin(value = AnimationController.class, remap = false)
public abstract class TlmAnimationControllerMixin {
    @Shadow
    @Final
    protected AnimatableEntity animatable;

    @Shadow
    protected AnimationBuilder currentAnimationBuilder;

    @Shadow
    protected Animation currentAnimation;

    @Shadow
    protected Queue animationQueue;

    @Shadow
    protected boolean needsAnimationReload;

    @Unique
    private AnimatedGeoModel shanhaiscroll$missingModelRef;

    @Unique
    private int shanhaiscroll$missingEpoch = -1;

    @Unique
    private String shanhaiscroll$missingAnimName;

    @Inject(
            method = "setAnimation(Lcom/github/tartaricacid/touhoulittlemaid/geckolib3/core/builder/AnimationBuilder;)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void shanhaiscroll$setAnimationHead(AnimationBuilder builder, CallbackInfo ci) {
        if (!TlmAdapter.INSTANCE.isFrameEnabled() || !TlmAdapter.INSTANCE.isAnimOptEnabled()
                || builder == null || this.needsAnimationReload) {
            return;
        }
        List<RawAnimation> raw = builder.getRawAnimationList();
        if (raw == null || raw.size() != 1) {
            return;
        }
        RawAnimation r0 = raw.get(0);

        List<RawAnimation> cur = (this.currentAnimationBuilder != null)
                ? this.currentAnimationBuilder.getRawAnimationList()
                : null;
        if (cur != null && cur.size() == 1 && Objects.equals(cur.get(0), r0)) {
            ci.cancel();
            return;
        }

        if (this.currentAnimation == null
                && this.animationQueue.isEmpty()
                && r0 != null
                && this.shanhaiscroll$missingEpoch == TlmAdapter.resourceEpoch()
                && this.shanhaiscroll$missingModelRef == this.animatable.getCurrentModel()
                && Objects.equals(this.shanhaiscroll$missingAnimName, r0.animationName)) {
            TlmAdapter.INSTANCE.recordMissingAnimCacheHit();
            ci.cancel();
        }
    }

    @Inject(
            method = "setAnimation(Lcom/github/tartaricacid/touhoulittlemaid/geckolib3/core/builder/AnimationBuilder;)V",
            at = @At("RETURN")
    )
    private void shanhaiscroll$setAnimationReturn(AnimationBuilder builder, CallbackInfo ci) {
        if (!TlmAdapter.INSTANCE.isFrameEnabled() || !TlmAdapter.INSTANCE.isAnimOptEnabled()) {
            return;
        }
        if (builder != null && this.currentAnimationBuilder != builder
                && this.currentAnimation == null && this.animationQueue.isEmpty()) {
            List<RawAnimation> raw = builder.getRawAnimationList();
            if (raw != null && raw.size() == 1 && raw.get(0) != null) {
                this.shanhaiscroll$missingModelRef = this.animatable.getCurrentModel();
                this.shanhaiscroll$missingEpoch = TlmAdapter.resourceEpoch();
                this.shanhaiscroll$missingAnimName = raw.get(0).animationName;
                return;
            }
        }
        this.shanhaiscroll$missingModelRef = null;
        this.shanhaiscroll$missingAnimName = null;
    }
}
