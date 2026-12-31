package shanhaiscroll.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shanhaiscroll.mts.MtsAdapter;
import shanhaiscroll.mts.MtsFastPaths;

@Mixin(targets = "minecrafttransportsimulator.baseclasses.ComputedVariable", remap = false)
public abstract class MtsComputedVariableMixin {
    @Inject(method = "isNumberedVariable(Ljava/lang/String;)Z", at = @At("HEAD"), cancellable = true)
    private static void shanhaiscroll$fastIsNumbered(String variable, CallbackInfoReturnable<Boolean> cir) {
        if (MtsAdapter.INSTANCE.isEnabled() && variable != null) {
            MtsAdapter.INSTANCE.recordRegexSkip();
            cir.setReturnValue(MtsFastPaths.isNumberedVariable(variable));
        }
    }
}
