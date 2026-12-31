package shanhaiscroll.mixin;

import com.github.mcmodderanchor.simplebedrockmodel.v2.common.model.baked.BakedBedrockModel;
import com.github.mcmodderanchor.simplebedrockmodel.v2.common.model.runtime.BakedModelInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import shanhaiscroll.sbm.CachedSbmInstance;

@Mixin(value = BakedModelInstance.class, remap = false)
public abstract class SbmBakedModelInstanceMixin implements CachedSbmInstance {
    @Unique
    private float[] shanhaiscroll$cachedPalette;

    @Unique
    private float[] shanhaiscroll$poseSnapshot;

    @Unique
    private BakedBedrockModel shanhaiscroll$paletteModel;

    @Unique
    private boolean shanhaiscroll$paletteValid;

    @Unique
    private Object shanhaiscroll$vehicleRef;

    @Unique
    private boolean shanhaiscroll$vehiclePoseValid;

    @Unique
    private int[] shanhaiscroll$vehicleSig;

    @Unique
    private long shanhaiscroll$staticPaletteFrameId;

    @Override
    public float[] shanhaiscroll$getCachedPalette() {
        return shanhaiscroll$cachedPalette;
    }

    @Override
    public void shanhaiscroll$setCachedPalette(float[] palette) {
        this.shanhaiscroll$cachedPalette = palette;
    }

    @Override
    public float[] shanhaiscroll$getPoseSnapshot() {
        return shanhaiscroll$poseSnapshot;
    }

    @Override
    public void shanhaiscroll$setPoseSnapshot(float[] snapshot) {
        this.shanhaiscroll$poseSnapshot = snapshot;
    }

    @Override
    public BakedBedrockModel shanhaiscroll$getPaletteModel() {
        return shanhaiscroll$paletteModel;
    }

    @Override
    public void shanhaiscroll$setPaletteModel(BakedBedrockModel model) {
        this.shanhaiscroll$paletteModel = model;
    }

    @Override
    public boolean shanhaiscroll$isPaletteValid() {
        return shanhaiscroll$paletteValid;
    }

    @Override
    public void shanhaiscroll$setPaletteValid(boolean valid) {
        this.shanhaiscroll$paletteValid = valid;
    }

    @Override
    public Object shanhaiscroll$getVehicleRef() {
        return shanhaiscroll$vehicleRef;
    }

    @Override
    public void shanhaiscroll$setVehicleRef(Object ref) {
        this.shanhaiscroll$vehicleRef = ref;
    }

    @Override
    public boolean shanhaiscroll$isVehiclePoseValid() {
        return shanhaiscroll$vehiclePoseValid;
    }

    @Override
    public void shanhaiscroll$setVehiclePoseValid(boolean valid) {
        this.shanhaiscroll$vehiclePoseValid = valid;
    }

    @Override
    public int[] shanhaiscroll$getVehicleSig() {
        return shanhaiscroll$vehicleSig;
    }

    @Override
    public void shanhaiscroll$setVehicleSig(int[] sig) {
        this.shanhaiscroll$vehicleSig = sig;
    }

    @Override
    public long shanhaiscroll$getStaticPaletteFrameId() {
        return shanhaiscroll$staticPaletteFrameId;
    }

    @Override
    public void shanhaiscroll$setStaticPaletteFrameId(long frameId) {
        this.shanhaiscroll$staticPaletteFrameId = frameId;
    }
}
