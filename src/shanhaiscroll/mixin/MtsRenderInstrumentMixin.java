package shanhaiscroll.mixin;

import minecrafttransportsimulator.baseclasses.ComputedVariable;
import minecrafttransportsimulator.entities.components.AEntityD_Definable;
import minecrafttransportsimulator.rendering.DurationDelayClock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shanhaiscroll.mts.ClockVarCache;
import shanhaiscroll.mts.MtsAdapter;
import shanhaiscroll.mts.MtsFastPaths;
import shanhaiscroll.mts.VarGenAccess;

@Mixin(targets = "minecrafttransportsimulator.rendering.RenderInstrument", remap = false)
public abstract class MtsRenderInstrumentMixin {
    @Shadow
    private static int partNumber;

    @Inject(
            method = "getInstrumentVariableValue(Lminecrafttransportsimulator/entities/components/AEntityD_Definable;Lminecrafttransportsimulator/rendering/DurationDelayClock;Ljava/lang/String;DF)D",
            at = @At("HEAD"),
            cancellable = true
    )
    private static void shanhaiscroll$fastInstrumentVar(
            AEntityD_Definable<?> entity,
            DurationDelayClock clock,
            String variable,
            double scaleFactor,
            float partialTicks,
            CallbackInfoReturnable<Double> cir
    ) {
        if (!MtsAdapter.INSTANCE.isEnabled() || entity == null || variable == null) {
            return;
        }
        int pn = partNumber;
        if (clock != null) {
            int gen = ((VarGenAccess) entity).shanhaiscroll$getVarGen();
            ClockVarCache cc = (ClockVarCache) clock;
            ComputedVariable primary;
            boolean isNum;
            String cachedName = cc.shanhaiscroll$getInstVarName();
            if (cc.shanhaiscroll$getInstEntity() == entity
                    && cc.shanhaiscroll$getInstVarGen() == gen
                    && cc.shanhaiscroll$getInstPartNum() == pn
                    && (cachedName == variable || (cachedName != null && cachedName.equals(variable)))
                    && (primary = cc.shanhaiscroll$getInstPrimaryVar()) != null) {
                isNum = cc.shanhaiscroll$isInstNumbered();
                MtsAdapter.INSTANCE.recordInstVarHit();
            } else {
                isNum = MtsFastPaths.isNumberedVariable(variable);
                String lookupName = isNum ? variable : MtsFastPaths.numberedVariableName(variable, pn);
                primary = entity.getOrCreateVariable(lookupName);
                cc.shanhaiscroll$setInstVar(entity, gen, pn, variable, isNum, primary, null);
            }
            double value = primary.computeValue(partialTicks);
            if (!isNum && value == 0.0D) {
                ComputedVariable fb = cc.shanhaiscroll$getInstFallbackVar();
                if (fb == null) {
                    fb = entity.getOrCreateVariable(variable);
                    cc.shanhaiscroll$setInstFallbackVar(fb);
                }
                value = fb.computeValue(partialTicks);
            }
            cir.setReturnValue(clock.clampAndScale(entity, value, scaleFactor, 0.0D, partialTicks));
            return;
        }

        boolean isNum = MtsFastPaths.isNumberedVariable(variable);
        double value = entity.getOrCreateVariable(isNum ? variable : MtsFastPaths.numberedVariableName(variable, pn))
                .computeValue(partialTicks);
        if (!isNum && value == 0.0D) {
            value = entity.getOrCreateVariable(variable).computeValue(partialTicks);
        }
        cir.setReturnValue(value * scaleFactor);
    }
}
