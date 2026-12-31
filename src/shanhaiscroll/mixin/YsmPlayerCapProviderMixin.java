package shanhaiscroll.mixin;

import com.elfmcys.yesstevemodel.capability.PlayerCapability;
import com.elfmcys.yesstevemodel.forge.capability.PlayerCapabilityProvider;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.util.LazyOptional;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shanhaiscroll.ysm.YsmAdapter;

/**
 * Caches LazyOptional&lt;PlayerCapability&gt; to eliminate per-lookup allocations.
 */
@Mixin(value = PlayerCapabilityProvider.class, remap = false)
public abstract class YsmPlayerCapProviderMixin {
    @Shadow
    private PlayerCapability getOrCreateCapability() {
        throw new AssertionError();
    }

    @Unique
    private LazyOptional<PlayerCapability> shanhaiscroll$cachedCap;

    @Inject(
            method = "getCapability(Lnet/minecraftforge/common/capabilities/Capability;)Lnet/minecraftforge/common/util/LazyOptional;",
            at = @At("HEAD"),
            cancellable = true
    )
    private <T> void shanhaiscroll$cachedGetCapability(Capability<T> cap, CallbackInfoReturnable<LazyOptional<T>> cir) {
        if (!YsmAdapter.INSTANCE.isEnabled() || YsmAdapter.INSTANCE.isLatched()) {
            return;
        }
        if (cap != PlayerCapabilityProvider.PLAYER_CAP) {
            cir.setReturnValue(LazyOptional.empty());
            return;
        }
        if (shanhaiscroll$cachedCap == null) {
            shanhaiscroll$cachedCap = LazyOptional.of(this::getOrCreateCapability);
        }
        YsmAdapter.INSTANCE.recordCapCacheHit();
        cir.setReturnValue(shanhaiscroll$cachedCap.cast());
    }
}
