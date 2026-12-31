package shanhaiscroll.mixin;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.tacz.guns.client.resource.pojo.model.CubesItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shanhaiscroll.tacz.CubeJson;

/** Keep TaCZ's own cube, mirror and UV decoding. Only reuse the immutable readers. */
@Mixin(value = CubesItem.Deserializer.class, remap = false)
abstract class TaczCubeJsonMixin {
    @org.spongepowered.asm.mixin.Unique private static final String METHOD = "deserialize(Lcom/google/gson/JsonElement;Ljava/lang/reflect/Type;"
            + "Lcom/google/gson/JsonDeserializationContext;)Lcom/tacz/guns/client/resource/pojo/model/CubesItem;";

    @Redirect(method = METHOD, at = @At(value = "INVOKE",
            target = "Lcom/google/gson/GsonBuilder;create()Lcom/google/gson/Gson;"), require = 0)
    private Gson shanhai$cubeReader(GsonBuilder builder) {
        return CubeJson.EXPOSED;
    }

    @Redirect(method = METHOD, at = @At(value = "NEW", target = "()Lcom/google/gson/Gson;"), require = 0)
    private Gson shanhai$faceReader() {
        return CubeJson.FACES;
    }
}
