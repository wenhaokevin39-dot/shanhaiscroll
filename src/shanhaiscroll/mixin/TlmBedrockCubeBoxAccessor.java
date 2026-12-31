package shanhaiscroll.mixin;

import com.github.tartaricacid.simplebedrockmodel.client.bedrock.model.BedrockCubeBox;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = BedrockCubeBox.class, remap = false)
public interface TlmBedrockCubeBoxAccessor {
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
    float[] shanhaiscroll$uvs();

    @Accessor("uvOrder")
    int[][] shanhaiscroll$uvOrder();
}
