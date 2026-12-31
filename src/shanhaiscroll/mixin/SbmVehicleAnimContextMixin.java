package shanhaiscroll.mixin;

import com.atsuishio.superbwarfare.client.animation.entity.VehicleAnimationContext;
import com.maydaymemory.mae.basic.Animation;
import com.maydaymemory.mae.basic.Pose;
import com.maydaymemory.mae.control.runner.AnimationRunner;
import com.maydaymemory.mae.control.runner.IAnimationContext;
import com.maydaymemory.mae.control.runner.IAnimationState;
import com.maydaymemory.mae.control.runner.LoopingState;
import com.maydaymemory.mae.control.runner.PauseState;
import java.util.HashMap;
import java.util.LinkedHashMap;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shanhaiscroll.sbm.SbmAdapter;
import shanhaiscroll.sbm.SbmVehicleCache;
import shanhaiscroll.sbm.VehicleAnimContextAccess;

/**
 * Exposes static-idle state and generation counter of VehicleAnimationContext,
 * skips redundant tick() evaluations, caches the evaluated static Pose,
 * and records bounded zero-alloc rejection diagnostics.
 */
@Mixin(value = VehicleAnimationContext.class, remap = false)
public abstract class SbmVehicleAnimContextMixin implements VehicleAnimContextAccess {
    @Shadow
    @Final
    private Entity entity;

    @Shadow
    @Final
    private HashMap<String, ?> fadeMap;

    @Shadow
    @Final
    private LinkedHashMap<String, AnimationRunner> weaponRunners;

    @Unique
    private int shanhaiscroll$animGen;

    @Unique
    private boolean shanhaiscroll$staticChecked;

    @Unique
    private boolean shanhaiscroll$isStatic;

    @Unique
    private int shanhaiscroll$lastRunnerCount = -1;

    @Unique
    private Pose shanhaiscroll$cachedStaticPose;

    @Unique
    private String shanhaiscroll$lastRejectReason;

    @Inject(
            method = {
                    "fire(Ljava/lang/String;I)V",
                    "playAnimation(Ljava/lang/String;Lcom/atsuishio/superbwarfare/client/animation/AnimationPlayType;I)V",
                    "stopAnimation(Ljava/lang/String;I)V"
            },
            at = @At("HEAD")
    )
    private void shanhaiscroll$invalidateStatic(CallbackInfo ci) {
        shanhaiscroll$animGen++;
        shanhaiscroll$staticChecked = false;
        shanhaiscroll$isStatic = false;
        shanhaiscroll$lastRunnerCount = -1;
        shanhaiscroll$cachedStaticPose = null;
        shanhaiscroll$lastRejectReason = null;
    }

    @Unique
    private void shanhaiscroll$setReject(Object key, String reason) {
        shanhaiscroll$lastRejectReason = reason;
        if (SbmAdapter.INSTANCE.needsAnimRejectDiag(key)) {
            SbmAdapter.INSTANCE.recordAnimReject(key, reason);
        }
    }

    @Unique
    private boolean shanhaiscroll$computeStatic() {
        Object key = (this.entity != null) ? this.entity.m_6095_() : null;
        boolean needDiag = SbmAdapter.INSTANCE.needsAnimRejectDiag(key) || shanhaiscroll$lastRejectReason == null;
        if (this.fadeMap != null && !this.fadeMap.isEmpty()) {
            if (needDiag) {
                shanhaiscroll$setReject(key, SbmVehicleCache.shortEntityName(this.entity) + ":fade=" + this.fadeMap.size());
            }
            return false;
        }
        if (this.weaponRunners == null || this.weaponRunners.isEmpty()) {
            shanhaiscroll$lastRejectReason = null;
            return true;
        }
        for (AnimationRunner runner : this.weaponRunners.values()) {
            if (runner == null) continue;
            IAnimationContext ctx = runner.getAnimationContext();
            IAnimationState state = (ctx == null) ? null : ctx.getState();
            if (state instanceof PauseState) {
                continue;
            }
            if (!(state instanceof LoopingState)) {
                if (needDiag) {
                    shanhaiscroll$setReject(key, SbmVehicleCache.shortEntityName(this.entity) + ":state="
                            + (state == null ? "null" : state.getClass().getSimpleName()));
                }
                return false;
            }
            Animation anim = runner.getAnimation();
            if (anim == null) {
                if (needDiag) {
                    shanhaiscroll$setReject(key, SbmVehicleCache.shortEntityName(this.entity) + ":nullAnim");
                }
                return false;
            }
            if (anim.getEndTimeS() > 0.0F) {
                if (needDiag) {
                    shanhaiscroll$setReject(key, SbmVehicleCache.shortEntityName(this.entity)
                            + ":end=" + anim.getEndTimeS() + ":" + anim.getName());
                }
                return false;
            }
            Iterable<?> sounds = anim.clip("sound_effects", 0.0F, 0.0F);
            if (sounds != null && sounds.iterator().hasNext()) {
                if (needDiag) {
                    shanhaiscroll$setReject(key, SbmVehicleCache.shortEntityName(this.entity)
                            + ":sounds:" + anim.getName());
                }
                return false;
            }
        }
        shanhaiscroll$lastRejectReason = null;
        return true;
    }

    @Override
    public boolean shanhaiscroll$isAnimIdle() {
        Object key = (this.entity != null) ? this.entity.m_6095_() : null;
        if (this.fadeMap != null && !this.fadeMap.isEmpty()) {
            if (SbmAdapter.INSTANCE.needsAnimRejectDiag(key)) {
                shanhaiscroll$setReject(key, SbmVehicleCache.shortEntityName(this.entity) + ":fade=" + this.fadeMap.size());
            }
            return false;
        }
        int curCount = (this.weaponRunners == null) ? 0 : this.weaponRunners.size();
        if (!shanhaiscroll$staticChecked || curCount != shanhaiscroll$lastRunnerCount) {
            shanhaiscroll$isStatic = shanhaiscroll$computeStatic();
            shanhaiscroll$staticChecked = true;
            shanhaiscroll$lastRunnerCount = curCount;
            if (!shanhaiscroll$isStatic) {
                shanhaiscroll$cachedStaticPose = null;
            }
        } else if (!shanhaiscroll$isStatic && SbmAdapter.INSTANCE.needsAnimRejectDiag(key)) {
            if (shanhaiscroll$lastRejectReason != null) {
                SbmAdapter.INSTANCE.recordAnimReject(key, shanhaiscroll$lastRejectReason);
            } else {
                shanhaiscroll$computeStatic();
            }
        }
        return shanhaiscroll$isStatic;
    }

    @Override
    public int shanhaiscroll$getAnimGen() {
        return shanhaiscroll$animGen;
    }

    @Inject(method = "tick()V", at = @At("HEAD"), cancellable = true)
    private void shanhaiscroll$skipIdleTick(CallbackInfo ci) {
        if (SbmAdapter.INSTANCE.isFrameEnabled()
                && SbmAdapter.INSTANCE.isAnimOptEnabled()
                && shanhaiscroll$isAnimIdle()) {
            SbmAdapter.INSTANCE.recordEmptyAnimTickSkip();
            ci.cancel();
        }
    }

    @Inject(method = "getPose()Lcom/maydaymemory/mae/basic/Pose;", at = @At("HEAD"), cancellable = true)
    private void shanhaiscroll$cachedPoseHead(CallbackInfoReturnable<Pose> cir) {
        if (SbmAdapter.INSTANCE.isFrameEnabled()
                && SbmAdapter.INSTANCE.isAnimOptEnabled()
                && shanhaiscroll$isAnimIdle()
                && shanhaiscroll$cachedStaticPose != null) {
            cir.setReturnValue(shanhaiscroll$cachedStaticPose);
        }
    }

    @Inject(method = "getPose()Lcom/maydaymemory/mae/basic/Pose;", at = @At("RETURN"))
    private void shanhaiscroll$cachedPoseReturn(CallbackInfoReturnable<Pose> cir) {
        if (shanhaiscroll$isStatic && (this.fadeMap == null || this.fadeMap.isEmpty())) {
            shanhaiscroll$cachedStaticPose = cir.getReturnValue();
        }
    }
}
