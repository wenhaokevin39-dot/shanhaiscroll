package shanhaiscroll.mixin;

import com.github.tartaricacid.touhoulittlemaid.client.event.SpecialMaidRenderEvent;
import org.apache.commons.codec.digest.DigestUtils;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shanhaiscroll.tlm.TlmAdapter;
import shanhaiscroll.tlm.TlmSha1Cache;

/**
 * Caches DigestUtils.sha1Hex(String) in SpecialMaidRenderEvent.onRenderEncryptNamedMaid.
 */
@Mixin(value = SpecialMaidRenderEvent.class, remap = false)
public abstract class TlmSpecialMaidEventMixin {
    @Redirect(
            method = "onRenderEncryptNamedMaid(Lcom/github/tartaricacid/touhoulittlemaid/api/event/client/RenderMaidEvent;)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lorg/apache/commons/codec/digest/DigestUtils;sha1Hex(Ljava/lang/String;)Ljava/lang/String;"
            )
    )
    private static String shanhaiscroll$cachedSha1Hex(String data) {
        if (!TlmAdapter.INSTANCE.isFrameEnabled() || !TlmAdapter.INSTANCE.isAnimOptEnabled()) {
            return DigestUtils.sha1Hex(data);
        }
        return TlmSha1Cache.sha1Hex(data);
    }
}
