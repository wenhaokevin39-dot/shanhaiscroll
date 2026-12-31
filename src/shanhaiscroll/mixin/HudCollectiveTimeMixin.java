package shanhaiscroll.mixin;

import com.natamus.collective_common_forge.functions.StringFunctions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shanhaiscroll.hud.HudAdapter;

/**
 * Caches Collective's StringFunctions.getPCLocalTime using pre-compiled
 * DateTimeFormatters and 200ms buckets.
 */
@Mixin(value = StringFunctions.class, remap = false)
public abstract class HudCollectiveTimeMixin {
    @Inject(
            method = "getPCLocalTime(ZZ)Ljava/lang/String;",
            at = @At("HEAD"),
            cancellable = true
    )
    private static void shanhaiscroll$cachedLocalTime(boolean is24Hour, boolean showSeconds, CallbackInfoReturnable<String> cir) {
        if (!HudAdapter.INSTANCE.isActive()) {
            return;
        }
        cir.setReturnValue(HudAdapter.INSTANCE.getCachedPCLocalTime(is24Hour, showSeconds));
    }
}
