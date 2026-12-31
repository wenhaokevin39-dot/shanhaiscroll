package shanhaiscroll.mixin;

import java.nio.FloatBuffer;
import minecrafttransportsimulator.baseclasses.BoundingBox;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shanhaiscroll.mts.MtsAdapter;
import shanhaiscroll.mts.MtsColdCache;
import shanhaiscroll.mts.MtsRenderPipeline;
import shanhaiscroll.mts.MtsVerticesCache;
import tangyuan.api.TangyuanMesh;

@Mixin(targets = "minecrafttransportsimulator.rendering.RenderableVertices", remap = false)
public abstract class MtsRenderableVerticesMixin implements MtsVerticesCache {
    @Shadow
    @Final
    public String name;

    @Shadow
    @Final
    public FloatBuffer vertices;

    @Unique
    private TangyuanMesh shanhaiscroll$cachedMesh;
    @Unique
    private MtsColdCache.Slot<TangyuanMesh> shanhaiscroll$coldSlot;
    @Unique
    private long shanhaiscroll$meshGen;
    @Unique
    private boolean shanhaiscroll$trackingAttempted;
    @Unique
    private boolean shanhaiscroll$hasEverBuilt;
    @Unique
    private int shanhaiscroll$mutationCount;
    @Unique
    private boolean shanhaiscroll$dynamicTextChecked;
    @Unique
    private boolean shanhaiscroll$isDynamicText;

    @Unique
    private boolean shanhaiscroll$spriteValid;
    @Unique
    private int shanhaiscroll$spX, shanhaiscroll$spY, shanhaiscroll$spW, shanhaiscroll$spH;
    @Unique
    private float shanhaiscroll$u1, shanhaiscroll$v1, shanhaiscroll$u2, shanhaiscroll$v2;
    @Unique
    private float shanhaiscroll$u3, shanhaiscroll$v3, shanhaiscroll$u4, shanhaiscroll$v4;

    @Override
    public boolean shanhaiscroll$isDynamicText() {
        if (!shanhaiscroll$dynamicTextChecked) {
            shanhaiscroll$isDynamicText = "font_block".equals(this.name);
            shanhaiscroll$dynamicTextChecked = true;
        }
        return shanhaiscroll$isDynamicText;
    }

    @Override
    public TangyuanMesh shanhaiscroll$getMesh(long expectedGen) {
        if (shanhaiscroll$meshGen != expectedGen) return null;
        MtsColdCache.Slot<TangyuanMesh> slot = shanhaiscroll$coldSlot;
        if (slot != null) return slot.get(MtsRenderPipeline.accessTime());
        TangyuanMesh mesh = shanhaiscroll$cachedMesh;
        // Promote meshes built before the first frame-end registration exactly once.
        if (mesh != null && !shanhaiscroll$trackingAttempted && MtsColdCache.active()) {
            shanhaiscroll$setMesh(mesh, expectedGen);
        }
        return mesh;
    }

    @Override
    public void shanhaiscroll$setMesh(TangyuanMesh mesh, long gen) {
        // A miss with the same slot and generation means the worker detached it.
        // Protect its replacement from repeat upload until geometry actually changes.
        boolean rebuilt = shanhaiscroll$coldSlot != null && shanhaiscroll$meshGen == gen;
        shanhaiscroll$dropMesh();
        shanhaiscroll$trackingAttempted = MtsColdCache.active();
        if (mesh != null && shanhaiscroll$trackingAttempted) {
            shanhaiscroll$coldSlot = MtsColdCache.track(mesh, mesh.estimatedBytes(), MtsRenderPipeline.accessTime(), rebuilt);
        }
        if (shanhaiscroll$coldSlot == null) shanhaiscroll$cachedMesh = mesh;
        shanhaiscroll$meshGen = gen;
        if (mesh != null) {
            shanhaiscroll$hasEverBuilt = true;
        }
    }

    @Unique
    private void shanhaiscroll$dropMesh() {
        if (shanhaiscroll$coldSlot != null) shanhaiscroll$coldSlot.invalidate();
        shanhaiscroll$coldSlot = null;
        shanhaiscroll$cachedMesh = null;
    }

    @Override
    public int shanhaiscroll$getMutationCount() {
        return shanhaiscroll$mutationCount;
    }

    @Inject(method = "setSpritePropertiesAdvancedTexture(IIIIIFFFFFFFF)V", at = @At("HEAD"), cancellable = true)
    private void shanhaiscroll$skipOrInvalidateSprite(
            int index, int x, int y, int width, int height,
            float u1, float v1, float u2, float v2, float u3, float v3, float u4, float v4,
            CallbackInfo ci
    ) {
        boolean sameParams = index == 0
                && shanhaiscroll$spriteValid
                && this.vertices != null
                && this.vertices.limit() == 48
                && x == shanhaiscroll$spX
                && y == shanhaiscroll$spY
                && width == shanhaiscroll$spW
                && height == shanhaiscroll$spH
                && Float.floatToRawIntBits(u1) == Float.floatToRawIntBits(shanhaiscroll$u1)
                && Float.floatToRawIntBits(v1) == Float.floatToRawIntBits(shanhaiscroll$v1)
                && Float.floatToRawIntBits(u2) == Float.floatToRawIntBits(shanhaiscroll$u2)
                && Float.floatToRawIntBits(v2) == Float.floatToRawIntBits(shanhaiscroll$v2)
                && Float.floatToRawIntBits(u3) == Float.floatToRawIntBits(shanhaiscroll$u3)
                && Float.floatToRawIntBits(v3) == Float.floatToRawIntBits(shanhaiscroll$v3)
                && Float.floatToRawIntBits(u4) == Float.floatToRawIntBits(shanhaiscroll$u4)
                && Float.floatToRawIntBits(v4) == Float.floatToRawIntBits(shanhaiscroll$v4);
        if (sameParams) {
            if (MtsAdapter.INSTANCE.isEnabled()) {
                MtsAdapter.INSTANCE.recordSpriteSkip();
                ci.cancel();
            }
            return;
        }
        if (index == 0) {
            shanhaiscroll$spX = x;
            shanhaiscroll$spY = y;
            shanhaiscroll$spW = width;
            shanhaiscroll$spH = height;
            shanhaiscroll$u1 = u1;
            shanhaiscroll$v1 = v1;
            shanhaiscroll$u2 = u2;
            shanhaiscroll$v2 = v2;
            shanhaiscroll$u3 = u3;
            shanhaiscroll$v3 = v3;
            shanhaiscroll$u4 = u4;
            shanhaiscroll$v4 = v4;
            shanhaiscroll$spriteValid = true;
        } else {
            shanhaiscroll$spriteValid = false;
        }
        shanhaiscroll$dropMesh();
        if (shanhaiscroll$hasEverBuilt) {
            shanhaiscroll$mutationCount++;
        }
    }

    @Inject(method = "setBoundingBox(Lminecrafttransportsimulator/baseclasses/BoundingBox;Z)V", at = @At("RETURN"))
    private void shanhaiscroll$invalidateBoundingBox(BoundingBox box, boolean recalculateTexture, CallbackInfo ci) {
        shanhaiscroll$spriteValid = false;
        shanhaiscroll$dropMesh();
        if (shanhaiscroll$hasEverBuilt) {
            shanhaiscroll$mutationCount++;
        }
    }

    @Inject(method = "setTextureBounds(FFFF)V", at = @At("RETURN"))
    private void shanhaiscroll$invalidateTextureBounds(float uMin, float uMax, float vMin, float vMax, CallbackInfo ci) {
        shanhaiscroll$spriteValid = false;
        shanhaiscroll$dropMesh();
        if (shanhaiscroll$hasEverBuilt) {
            shanhaiscroll$mutationCount++;
        }
    }
}
