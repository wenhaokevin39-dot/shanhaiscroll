package shanhaiscroll.mixin;

import com.tacz.guns.client.model.bedrock.BedrockCubePerFace;
import com.tacz.guns.client.model.bedrock.BedrockPolygon;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = BedrockCubePerFace.class, remap = false)
public interface BedrockCubePerFaceAccessor {
    @Accessor("polygons")
    BedrockPolygon[] shanhaiscroll$polygons();
}
