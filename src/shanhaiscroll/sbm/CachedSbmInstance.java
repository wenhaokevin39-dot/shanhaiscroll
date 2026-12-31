package shanhaiscroll.sbm;

import com.github.mcmodderanchor.simplebedrockmodel.v2.common.model.baked.BakedBedrockModel;

public interface CachedSbmInstance {
    float[] shanhaiscroll$getCachedPalette();

    void shanhaiscroll$setCachedPalette(float[] palette);

    float[] shanhaiscroll$getPoseSnapshot();

    void shanhaiscroll$setPoseSnapshot(float[] snapshot);

    BakedBedrockModel shanhaiscroll$getPaletteModel();

    void shanhaiscroll$setPaletteModel(BakedBedrockModel model);

    boolean shanhaiscroll$isPaletteValid();

    void shanhaiscroll$setPaletteValid(boolean valid);

    Object shanhaiscroll$getVehicleRef();

    void shanhaiscroll$setVehicleRef(Object ref);

    boolean shanhaiscroll$isVehiclePoseValid();

    void shanhaiscroll$setVehiclePoseValid(boolean valid);

    int[] shanhaiscroll$getVehicleSig();

    void shanhaiscroll$setVehicleSig(int[] sig);

    long shanhaiscroll$getStaticPaletteFrameId();

    void shanhaiscroll$setStaticPaletteFrameId(long frameId);
}
