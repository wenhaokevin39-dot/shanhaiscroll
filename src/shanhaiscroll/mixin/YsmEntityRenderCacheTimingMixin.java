package shanhaiscroll.mixin;

import com.elfmcys.yesstevemodel.client.entity.EntityRenderCache;
import com.elfmcys.yesstevemodel.client.entity.GeoEntity;
import it.unimi.dsi.fastutil.objects.ReferenceArrayList;
import java.lang.ref.WeakReference;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shanhaiscroll.ysm.YsmAdapter;
import tangyuan.api.TangyuanWorldContext;

/**
 * Splits EntityRenderCache.tick vs clear timing, tracks weakRefs scan volume,
 * and gates speculative submitAsyncUpdate calls for off-screen or rate-limited idle entities.
 */
@Mixin(value = EntityRenderCache.class, remap = false)
public abstract class YsmEntityRenderCacheTimingMixin {
    @Shadow
    @Final
    private static ReferenceArrayList<WeakReference<GeoEntity<?>>> weakRefs;

    @Unique
    private static long shanhaiscroll$tickStart;

    @Unique
    private static long shanhaiscroll$clearStart;

    @Inject(method = "tick(F)V", at = @At("HEAD"))
    private static void shanhaiscroll$tickEnter(CallbackInfo ci) {
        if (TangyuanWorldContext.isWorldActive()) {
            shanhaiscroll$tickStart = System.nanoTime();
            if (weakRefs != null) {
                YsmAdapter.INSTANCE.recordCacheWeakScanned(weakRefs.size());
            }
        }
    }

    @Inject(method = "tick(F)V", at = @At("RETURN"))
    private static void shanhaiscroll$tickExit(CallbackInfo ci) {
        long start = shanhaiscroll$tickStart;
        if (start != 0L) {
            shanhaiscroll$tickStart = 0L;
            YsmAdapter.INSTANCE.recordCacheTickOnly(System.nanoTime() - start);
        }
    }

    @Inject(method = "clear()V", at = @At("HEAD"))
    private static void shanhaiscroll$clearEnter(CallbackInfo ci) {
        if (TangyuanWorldContext.isWorldActive()) {
            shanhaiscroll$clearStart = System.nanoTime();
        }
    }

    @Inject(method = "clear()V", at = @At("RETURN"))
    private static void shanhaiscroll$clearExit(CallbackInfo ci) {
        long start = shanhaiscroll$clearStart;
        if (start != 0L) {
            shanhaiscroll$clearStart = 0L;
            YsmAdapter.INSTANCE.recordCacheClearOnly(System.nanoTime() - start);
        }
    }

    @Redirect(
            method = "tick(F)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/elfmcys/yesstevemodel/client/entity/GeoEntity;submitAsyncUpdate(F)V"
            )
    )
    private static void shanhaiscroll$gateAsyncUpdate(GeoEntity<?> entity, float partialTick) {
        if (YsmAdapter.INSTANCE.shouldSkipSpeculativeAsync(entity, partialTick)) {
            return;
        }
        entity.submitAsyncUpdate(partialTick);
    }
}
