package shanhaiscroll.mixin;

import com.tacz.guns.client.model.bedrock.BedrockCubeBox;
import com.tacz.guns.client.model.bedrock.BedrockPolygon;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = BedrockCubeBox.class, remap = false)
public interface BedrockCubeBoxAccessor {
    @Accessor("polygons")
    BedrockPolygon[] shanhaiscroll$polygons();
}
