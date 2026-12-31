package shanhaiscroll.mixin;

import minecrafttransportsimulator.baseclasses.ComputedVariable;
import minecrafttransportsimulator.entities.components.AEntityD_Definable;
import minecrafttransportsimulator.rendering.DurationDelayClock;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shanhaiscroll.mts.ClockVarCache;
import shanhaiscroll.mts.MtsAdapter;
import shanhaiscroll.mts.MtsRenderPipeline;
import shanhaiscroll.mts.VarGenAccess;

@Mixin(targets = "minecrafttransportsimulator.entities.components.AEntityD_Definable", remap = false)
public abstract class AEntityDDefinableMixin implements VarGenAccess {
    @Shadow
    @Final
    private ComputedVariable textureIndexVar;

    @Unique
    private int shanhaiscroll$varGen;

    @Unique
    private long shanhaiscroll$lastLightTick = Long.MIN_VALUE;
    @Unique
    private float shanhaiscroll$lastLightPartial = Float.NaN;

    @Unique
    private long shanhaiscroll$lastSoundTick = Long.MIN_VALUE;
    @Unique
    private float shanhaiscroll$lastSoundPartial = Float.NaN;

    @Unique
    private boolean shanhaiscroll$lastTexValid;
    @Unique
    private Object shanhaiscroll$lastTexDef;
    @Unique
    private Object shanhaiscroll$lastTexSub;
    @Unique
    private int shanhaiscroll$lastTexIdx;
    @Unique
    private String shanhaiscroll$lastTexVal;

    @Override
    public int shanhaiscroll$getVarGen() {
        return shanhaiscroll$varGen;
    }

    @Inject(method = "resetAllVariables", at = @At("RETURN"))
    private void shanhaiscroll$onResetVariables(CallbackInfo ci) {
        shanhaiscroll$varGen++;
        shanhaiscroll$lastLightTick = Long.MIN_VALUE;
        shanhaiscroll$lastSoundTick = Long.MIN_VALUE;
        shanhaiscroll$lastTexValid = false;
    }

    @Inject(method = "resetModelsAndAnimations", at = @At("RETURN"))
    private void shanhaiscroll$onResetModels(CallbackInfo ci) {
        shanhaiscroll$lastLightTick = Long.MIN_VALUE;
        shanhaiscroll$lastSoundTick = Long.MIN_VALUE;
        shanhaiscroll$lastTexValid = false;
    }

    @Inject(method = "getTexture()Ljava/lang/String;", at = @At("HEAD"), cancellable = true)
    private void shanhaiscroll$getCachedTexture(CallbackInfoReturnable<String> cir) {
        if (!MtsAdapter.INSTANCE.isEnabled() || !shanhaiscroll$lastTexValid) {
            return;
        }
        AEntityD_Definable<?> self = (AEntityD_Definable<?>) (Object) this;
        int idx = (this.textureIndexVar != null) ? (int) this.textureIndexVar.currentValue : 0;
        if (self.definition == shanhaiscroll$lastTexDef
                && self.subDefinition == shanhaiscroll$lastTexSub
                && idx == shanhaiscroll$lastTexIdx) {
            cir.setReturnValue(shanhaiscroll$lastTexVal);
        }
    }

    @Inject(method = "getTexture()Ljava/lang/String;", at = @At("RETURN"))
    private void shanhaiscroll$storeCachedTexture(CallbackInfoReturnable<String> cir) {
        if (!MtsAdapter.INSTANCE.isEnabled()) {
            return;
        }
        AEntityD_Definable<?> self = (AEntityD_Definable<?>) (Object) this;
        shanhaiscroll$lastTexDef = self.definition;
        shanhaiscroll$lastTexSub = self.subDefinition;
        shanhaiscroll$lastTexIdx = (this.textureIndexVar != null) ? (int) this.textureIndexVar.currentValue : 0;
        shanhaiscroll$lastTexVal = cir.getReturnValue();
        shanhaiscroll$lastTexValid = true;
    }

    @Inject(method = "addVariable", at = @At("RETURN"))
    private void shanhaiscroll$onAddVariable(ComputedVariable variable, CallbackInfo ci) {
        shanhaiscroll$varGen++;
    }

    @Inject(method = "updateLightBrightness(F)V", at = @At("HEAD"), cancellable = true)
    private void shanhaiscroll$dedupLightBrightness(float partialTicks, CallbackInfo ci) {
        if (!MtsAdapter.INSTANCE.isEnabled() || !MtsRenderPipeline.isInRenderCall()) {
            return;
        }
        AEntityD_Definable<?> self = (AEntityD_Definable<?>) (Object) this;
        int partialBits = Float.floatToRawIntBits(partialTicks);
        if (self.ticksExisted == shanhaiscroll$lastLightTick
                && partialBits == Float.floatToRawIntBits(shanhaiscroll$lastLightPartial)
                && !self.lightBrightnessValues.isEmpty()) {
            MtsAdapter.INSTANCE.recordLightDedup();
            ci.cancel();
            return;
        }
        shanhaiscroll$lastLightTick = self.ticksExisted;
        shanhaiscroll$lastLightPartial = partialTicks;
    }

    @Inject(method = "updateSounds(F)V", at = @At("HEAD"), cancellable = true)
    private void shanhaiscroll$dedupSounds(float partialTicks, CallbackInfo ci) {
        if (!MtsAdapter.INSTANCE.isEnabled() || !MtsRenderPipeline.isInRenderCall()) {
            return;
        }
        AEntityD_Definable<?> self = (AEntityD_Definable<?>) (Object) this;
        int partialBits = Float.floatToRawIntBits(partialTicks);
        if (self.ticksExisted == shanhaiscroll$lastSoundTick
                && partialBits == Float.floatToRawIntBits(shanhaiscroll$lastSoundPartial)) {
            MtsAdapter.INSTANCE.recordSoundDedup();
            ci.cancel();
            return;
        }
        shanhaiscroll$lastSoundTick = self.ticksExisted;
        shanhaiscroll$lastSoundPartial = partialTicks;
    }

    /**
     * Replaces the per-call HashMap<String, ComputedVariable> lookup in
     * getAnimatedVariableValue(DurationDelayClock, double, double, float) with a cached reference
     * stored on the DurationDelayClock. The cache is invalidated whenever the entity's variable map
     * is reset or a variable is (re)added.
     */
    @Inject(method = "getAnimatedVariableValue(Lminecrafttransportsimulator/rendering/DurationDelayClock;DDF)D",
            at = @At("HEAD"), cancellable = true)
    private void shanhaiscroll$fastAnimatedVariable(DurationDelayClock clock, double scaleFactor, double offset, float partialTicks,
                                                      CallbackInfoReturnable<Double> cir) {
        AEntityD_Definable<?> self = (AEntityD_Definable<?>) (Object) this;
        ClockVarCache cc = (ClockVarCache) clock;
        int gen = shanhaiscroll$varGen;
        ComputedVariable var = cc.shanhaiscroll$getVar();
        if (var == null || cc.shanhaiscroll$getVarEntity() != self || cc.shanhaiscroll$getVarGen() != gen) {
            var = self.getOrCreateVariable(clock.animation.variable);
            cc.shanhaiscroll$setVar(self, var, gen);
        }
        double value = var.computeValue(partialTicks);
        double result = clock.clampAndScale(self, value, scaleFactor, offset, partialTicks);
        cir.setReturnValue(result);
    }
}
