package shanhaiscroll.mixin;

import com.github.tartaricacid.simplebedrockmodel.client.bedrock.model.BedrockCubePerFace;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = BedrockCubePerFace.class, remap = false)
public interface TlmBedrockCubePerFaceAccessor {
    @Accessor("x")
    float shanhaiscroll$x();

    @Accessor("y")
    float shanhaiscroll$y();

    @Accessor("z")
    float shanhaiscroll$z();

    @Accessor("width")
    float shanhaiscroll$width();

    @Accessor("height")
    float shanhaiscroll$height();

    @Accessor("depth")
    float shanhaiscroll$depth();

    @Accessor("uvs")
    float[][] shanhaiscroll$uvs();

    @Accessor("emptyFacesMask")
    int shanhaiscroll$emptyFacesMask();
}
