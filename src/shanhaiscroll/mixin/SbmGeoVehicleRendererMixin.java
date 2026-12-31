package shanhaiscroll.mixin;

import com.atsuishio.superbwarfare.client.animation.entity.VehicleAnimationInstance;
import com.atsuishio.superbwarfare.client.model.entity.VehicleModelBoneGroups;
import com.atsuishio.superbwarfare.client.model.entity.VehicleModelInstance;
import com.atsuishio.superbwarfare.client.renderer.entity.GeoVehicleRenderer;
import com.atsuishio.superbwarfare.data.gun.GunData;
import com.atsuishio.superbwarfare.entity.vehicle.VehicleModelEntry;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.github.mcmodderanchor.simplebedrockmodel.v2.common.model.runtime.BakedModelInstance;
import com.github.mcmodderanchor.simplebedrockmodel.v2.common.model.runtime.BoneState;
import com.maydaymemory.mae.basic.Pose;
import com.maydaymemory.mae.blend.EulerAdditiveBlender;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.List;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shanhaiscroll.sbm.CachedSbmInstance;
import shanhaiscroll.sbm.SbmAdapter;
import shanhaiscroll.sbm.SbmVehicleCache;
import shanhaiscroll.sbm.VehicleAnimContextAccess;
import tangyuan.api.TangyuanWorldContext;

/**
 * SuperbWarfare GeoVehicleRenderer CPU optimizations:
 * - Caches getCurrentModelEntry across render + getEmissiveTextureLocation
 * - Skips resetPose/applyPose/transformCustomModelPart on static idle vehicles
 * - Early-skips unmanned seat getGunData lookups
 * - Caches empty DogTag icon checks
 * - Reuses dummy projectile preview entities
 */
@Mixin(value = GeoVehicleRenderer.class, remap = false)
public abstract class SbmGeoVehicleRendererMixin {
    @Unique
    private VehicleEntity shanhaiscroll$curEntity;

    @Unique
    private float shanhaiscroll$curPartialTick;

    @Unique
    private VehicleModelEntry shanhaiscroll$curEntry;

    @Unique
    private boolean shanhaiscroll$staticPoseHit;

    @Unique
    private int shanhaiscroll$renderDepth;

    @Inject(
            method = "render(Lcom/atsuishio/superbwarfare/entity/vehicle/base/VehicleEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("HEAD")
    )
    private void shanhaiscroll$renderEnter(
            VehicleEntity entity,
            float entityYaw,
            float partialTicks,
            PoseStack poseStack,
            MultiBufferSource bufferSource,
            int packedLight,
            CallbackInfo ci
    ) {
        if (shanhaiscroll$renderDepth == 0) {
            shanhaiscroll$curEntity = entity;
            shanhaiscroll$curPartialTick = partialTicks;
            shanhaiscroll$curEntry = null;
            shanhaiscroll$staticPoseHit = false;
        }
        shanhaiscroll$renderDepth++;
    }

    @Inject(
            method = "render(Lcom/atsuishio/superbwarfare/entity/vehicle/base/VehicleEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("RETURN")
    )
    private void shanhaiscroll$renderExit(CallbackInfo ci) {
        shanhaiscroll$renderDepth--;
        if (shanhaiscroll$renderDepth <= 0) {
            shanhaiscroll$renderDepth = 0;
            shanhaiscroll$curEntity = null;
            shanhaiscroll$curEntry = null;
            shanhaiscroll$staticPoseHit = false;
        }
    }

    @Redirect(
            method = "render(Lcom/atsuishio/superbwarfare/entity/vehicle/base/VehicleEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/atsuishio/superbwarfare/client/renderer/entity/GeoVehicleRenderer;getCurrentModelEntry(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/atsuishio/superbwarfare/entity/vehicle/base/VehicleEntity;)Lcom/atsuishio/superbwarfare/entity/vehicle/VehicleModelEntry;"
            )
    )
    @SuppressWarnings({"unchecked", "rawtypes"})
    private VehicleModelEntry shanhaiscroll$cacheModelEntry(
            GeoVehicleRenderer self,
            PoseStack poseStack,
            VehicleEntity entity
    ) {
        VehicleModelEntry entry = self.getCurrentModelEntry(poseStack, entity);
        if (shanhaiscroll$renderDepth == 1) {
            shanhaiscroll$curEntry = entry;
        }
        return entry;
    }

    @Inject(
            method = "getEmissiveTextureLocation(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/atsuishio/superbwarfare/entity/vehicle/base/VehicleEntity;)Lnet/minecraft/resources/ResourceLocation;",
            at = @At("HEAD"),
            cancellable = true
    )
    private void shanhaiscroll$cachedEmissiveTex(
            PoseStack poseStack,
            VehicleEntity entity,
            CallbackInfoReturnable<ResourceLocation> cir
    ) {
        if (shanhaiscroll$renderDepth == 1
                && shanhaiscroll$curEntity == entity
                && shanhaiscroll$curEntry != null
                && SbmAdapter.INSTANCE.isFrameEnabled()) {
            cir.setReturnValue(shanhaiscroll$curEntry.getEmissiveTexture());
        }
    }

    @Unique
    private static int shanhaiscroll$normFloatBits(float v) {
        return Float.floatToRawIntBits(v == 0.0F ? 0.0F : v);
    }

    @Redirect(
            method = "render(Lcom/atsuishio/superbwarfare/entity/vehicle/base/VehicleEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/atsuishio/superbwarfare/client/model/entity/VehicleModelInstance;resetPose()V"
            )
    )
    private void shanhaiscroll$maybeSkipResetPose(VehicleModelInstance instance) {
        VehicleEntity entity = shanhaiscroll$curEntity;
        VehicleModelEntry entry = shanhaiscroll$curEntry;
        boolean diagEnabled = shanhaiscroll$renderDepth == 1
                && entity != null
                && SbmAdapter.INSTANCE.isFrameEnabled()
                && SbmAdapter.INSTANCE.isAnimOptEnabled();
        Object diagKey = (diagEnabled && SbmAdapter.INSTANCE.needsPoseRejectDiag(entity.m_6095_()))
                ? entity.m_6095_()
                : null;

        boolean eligible = diagEnabled && entry != null;
        String rejectReason = null;
        if (diagKey != null && entry == null) {
            rejectReason = "noEntry";
        }
        if (eligible && !SbmVehicleCache.allowsStaticPose(this.getClass())) {
            eligible = false;
            if (diagKey != null) rejectReason = "cls:" + this.getClass().getSimpleName();
        }
        if (eligible && !(instance instanceof CachedSbmInstance)) {
            eligible = false;
            if (diagKey != null) rejectReason = "notCached";
        }
        if (eligible && !entity.m_20197_().isEmpty()) {
            eligible = false;
            if (diagKey != null) rejectReason = "pass";
        }
        if (eligible && entity.m_20202_() != null) {
            eligible = false;
            if (diagKey != null) rejectReason = "ride";
        }

        VehicleAnimationInstance<?> ai = (eligible ? entity.getAnimationInstance() : null);
        int animGen = 0;
        if (eligible) {
            boolean animIdle = true;
            if (ai != null) {
                if ((Object) ai.getContext() instanceof VehicleAnimContextAccess vac) {
                    animIdle = vac.shanhaiscroll$isAnimIdle();
                    animGen = vac.shanhaiscroll$getAnimGen();
                } else {
                    animIdle = false;
                }
            }
            if (!animIdle) {
                eligible = false;
                if (diagKey != null) rejectReason = "anim";
            } else {
                VehicleModelBoneGroups bg = instance.getBoneGroups();
                if (!bg.getLaserBones().isEmpty()) {
                    eligible = false;
                    if (diagKey != null) rejectReason = "laser";
                } else if (SbmVehicleCache.hasCustomScript(entity)) {
                    eligible = false;
                    if (diagKey != null) rejectReason = "script";
                }
            }
        }

        if (!eligible) {
            if (diagKey != null && rejectReason != null) {
                SbmAdapter.INSTANCE.recordPoseReject(diagKey, SbmVehicleCache.shortEntityName(entity) + ":" + rejectReason);
            }
            shanhaiscroll$staticPoseHit = false;
            if (instance instanceof CachedSbmInstance c) {
                c.shanhaiscroll$setVehiclePoseValid(false);
                c.shanhaiscroll$setStaticPaletteFrameId(0L);
            }
            instance.resetPose();
            return;
        }

        CachedSbmInstance cache = (CachedSbmInstance) instance;
        float pt = shanhaiscroll$curPartialTick;
        int s0 = shanhaiscroll$normFloatBits(Mth.m_14179_(pt, entity.getLeftWheelRotO(), entity.getLeftWheelRot()));
        int s1 = shanhaiscroll$normFloatBits(Mth.m_14179_(pt, entity.getRightWheelRotO(), entity.getRightWheelRot()));
        int s2 = shanhaiscroll$normFloatBits(Mth.m_14179_(pt, entity.getLeftTrackO(), entity.getLeftTrack()));
        int s3 = shanhaiscroll$normFloatBits(Mth.m_14179_(pt, entity.getRightTrackO(), entity.getRightTrack()));
        int s4 = shanhaiscroll$normFloatBits(Mth.m_14179_(pt, entity.getTurretYRotO(), entity.getTurretYRot()));
        int s5 = shanhaiscroll$normFloatBits(Mth.m_14179_(pt, entity.getTurretXRotO(), entity.getTurretXRot()));
        int s6 = shanhaiscroll$normFloatBits(Mth.m_14179_(pt, (float) entity.getRecoilShakeO(), (float) entity.getRecoilShake()));
        int s7 = shanhaiscroll$normFloatBits(entity.getYawWhileShoot());
        int s8 = shanhaiscroll$normFloatBits(Mth.m_14179_(pt, entity.getRudderRotO(), entity.getRudderRot()));
        int s9 = shanhaiscroll$normFloatBits(Mth.m_14179_(pt, entity.getGunYRotO(), entity.getGunYRot()));
        int s10 = shanhaiscroll$normFloatBits(Mth.m_14179_(pt, entity.getGunXRotO(), entity.getGunXRot()));
        int s11 = (entity.isWreck() ? 1 : 0)
                | (entity.getSympatheticDetonated() ? 2 : 0)
                | (entry.isLOD() ? 4 : 0)
                | (entity.hasTurret() ? 8 : 0);
        int s12 = animGen;

        int[] sig = cache.shanhaiscroll$getVehicleSig();
        boolean wasValid = cache.shanhaiscroll$isVehiclePoseValid();
        if (wasValid
                && cache.shanhaiscroll$getVehicleRef() == entity
                && sig != null && sig.length == 13
                && sig[0] == s0 && sig[1] == s1 && sig[2] == s2 && sig[3] == s3
                && sig[4] == s4 && sig[5] == s5 && sig[6] == s6 && sig[7] == s7
                && sig[8] == s8 && sig[9] == s9 && sig[10] == s10 && sig[11] == s11
                && sig[12] == s12) {
            shanhaiscroll$staticPoseHit = true;
            List<BoneState> flares = instance.getBoneGroups().getFlareBones();
            for (int i = 0, n = flares.size(); i < n; i++) {
                flares.get(i).rotation.identity();
            }
            if (cache.shanhaiscroll$isPaletteValid()) {
                cache.shanhaiscroll$setStaticPaletteFrameId(TangyuanWorldContext.frameId());
            }
            SbmAdapter.INSTANCE.recordStaticPoseHit();
            return;
        }

        if (diagKey != null && wasValid) {
            String sigReason;
            if (cache.shanhaiscroll$getVehicleRef() != entity) {
                sigReason = "refDiff";
            } else if (sig == null || sig.length != 13) {
                sigReason = "sigNull";
            } else {
                int k = -1;
                if (sig[0] != s0) k = 0;
                else if (sig[1] != s1) k = 1;
                else if (sig[2] != s2) k = 2;
                else if (sig[3] != s3) k = 3;
                else if (sig[4] != s4) k = 4;
                else if (sig[5] != s5) k = 5;
                else if (sig[6] != s6) k = 6;
                else if (sig[7] != s7) k = 7;
                else if (sig[8] != s8) k = 8;
                else if (sig[9] != s9) k = 9;
                else if (sig[10] != s10) k = 10;
                else if (sig[11] != s11) k = 11;
                else if (sig[12] != s12) k = 12;
                sigReason = "sig:" + k;
            }
            SbmAdapter.INSTANCE.recordPoseReject(diagKey, SbmVehicleCache.shortEntityName(entity) + ":" + sigReason);
        }

        shanhaiscroll$staticPoseHit = false;
        if (sig == null || sig.length != 13) {
            sig = new int[13];
            cache.shanhaiscroll$setVehicleSig(sig);
        }
        sig[0] = s0; sig[1] = s1; sig[2] = s2; sig[3] = s3;
        sig[4] = s4; sig[5] = s5; sig[6] = s6; sig[7] = s7;
        sig[8] = s8; sig[9] = s9; sig[10] = s10; sig[11] = s11;
        sig[12] = s12;
        cache.shanhaiscroll$setVehicleRef(entity);
        cache.shanhaiscroll$setVehiclePoseValid(true);
        cache.shanhaiscroll$setStaticPaletteFrameId(0L);
        instance.resetPose();
    }

    @Redirect(
            method = "render(Lcom/atsuishio/superbwarfare/entity/vehicle/base/VehicleEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/atsuishio/superbwarfare/client/animation/entity/VehicleAnimationInstance;getPose()Lcom/maydaymemory/mae/basic/Pose;"
            )
    )
    private Pose shanhaiscroll$maybeSkipAnimGetPose(VehicleAnimationInstance<?> ai) {
        if (shanhaiscroll$staticPoseHit) {
            return null;
        }
        return ai.getPose();
    }

    @Redirect(
            method = "render(Lcom/atsuishio/superbwarfare/entity/vehicle/base/VehicleEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/maydaymemory/mae/blend/EulerAdditiveBlender;blend(Lcom/maydaymemory/mae/basic/Pose;Lcom/maydaymemory/mae/basic/Pose;)Lcom/maydaymemory/mae/basic/Pose;"
            )
    )
    private Pose shanhaiscroll$maybeSkipBlend(EulerAdditiveBlender blender, Pose basePose, Pose additivePose) {
        if (shanhaiscroll$staticPoseHit) {
            SbmAdapter.INSTANCE.recordStaticBlendSkip();
            return null;
        }
        return blender.blend(basePose, additivePose);
    }

    @Redirect(
            method = "render(Lcom/atsuishio/superbwarfare/entity/vehicle/base/VehicleEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/atsuishio/superbwarfare/client/model/entity/VehicleModelInstance;applyPose(Lcom/maydaymemory/mae/basic/Pose;)V"
            )
    )
    private void shanhaiscroll$maybeSkipApplyPose(VehicleModelInstance instance, Pose pose) {
        if (shanhaiscroll$staticPoseHit) {
            return;
        }
        instance.applyPose(pose);
    }

    @Redirect(
            method = "render(Lcom/atsuishio/superbwarfare/entity/vehicle/base/VehicleEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/atsuishio/superbwarfare/client/renderer/entity/GeoVehicleRenderer;transformCustomModelPart(Lcom/atsuishio/superbwarfare/entity/vehicle/base/VehicleEntity;Lcom/atsuishio/superbwarfare/client/model/entity/VehicleModelInstance;Lcom/mojang/blaze3d/vertex/PoseStack;FF)V"
            )
    )
    @SuppressWarnings({"unchecked", "rawtypes"})
    private void shanhaiscroll$maybeSkipTransformCustom(
            GeoVehicleRenderer self,
            VehicleEntity entity,
            VehicleModelInstance instance,
            PoseStack poseStack,
            float entityYaw,
            float partialTicks
    ) {
        if (shanhaiscroll$staticPoseHit) {
            return;
        }
        self.transformCustomModelPart(entity, instance, poseStack, entityYaw, partialTicks);
    }

    @Redirect(
            method = "transformCustomModelPart(Lcom/atsuishio/superbwarfare/entity/vehicle/base/VehicleEntity;Lcom/atsuishio/superbwarfare/client/model/entity/VehicleModelInstance;Lcom/mojang/blaze3d/vertex/PoseStack;FF)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/atsuishio/superbwarfare/entity/vehicle/base/VehicleEntity;getGunData(II)Lcom/atsuishio/superbwarfare/data/gun/GunData;"
            )
    )
    private GunData shanhaiscroll$skipUnmannedSeatGun(VehicleEntity entity, int seatIndex, int weaponIndex) {
        if (SbmAdapter.INSTANCE.isFrameEnabled()
                && SbmAdapter.INSTANCE.isAnimOptEnabled()
                && entity.getNthEntity(seatIndex) == null) {
            SbmAdapter.INSTANCE.recordUnmannedSeatSkip();
            return null;
        }
        return entity.getGunData(seatIndex, weaponIndex);
    }

    @Redirect(
            method = "render(Lcom/atsuishio/superbwarfare/entity/vehicle/base/VehicleEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/atsuishio/superbwarfare/entity/vehicle/base/VehicleEntity;getDogTagIcon()Ljava/util/List;"
            )
    )
    @SuppressWarnings({"unchecked", "rawtypes"})
    private List shanhaiscroll$filterEmptyDogTag(VehicleEntity entity) {
        List raw = entity.getDogTagIcon();
        if (SbmAdapter.INSTANCE.isFrameEnabled() && SbmAdapter.INSTANCE.isAnimOptEnabled()) {
            return SbmVehicleCache.filterDogTagIcon(entity, raw);
        }
        return raw;
    }

    @Redirect(
            method = "render(Lcom/atsuishio/superbwarfare/entity/vehicle/base/VehicleEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/atsuishio/superbwarfare/client/renderer/entity/GeoVehicleRenderer$Companion;getFlareModelInstance()Lcom/github/mcmodderanchor/simplebedrockmodel/v2/common/model/runtime/BakedModelInstance;"
            )
    )
    private BakedModelInstance shanhaiscroll$skipZeroScaleFlares(GeoVehicleRenderer.Companion companion) {
        if (shanhaiscroll$renderDepth == 1
                && shanhaiscroll$curEntry != null
                && SbmAdapter.INSTANCE.isFrameEnabled()
                && SbmAdapter.INSTANCE.isAnimOptEnabled()) {
            List<BoneState> flares = shanhaiscroll$curEntry.getInstance().getBoneGroups().getFlareBones();
            boolean anyVisibleScale = false;
            for (int i = 0, n = flares.size(); i < n; i++) {
                BoneState fb = flares.get(i);
                if (Math.abs(fb.xScale) >= 1e-4F && Math.abs(fb.yScale) >= 1e-4F && Math.abs(fb.zScale) >= 1e-4F) {
                    anyVisibleScale = true;
                    break;
                }
            }
            if (!anyVisibleScale) {
                SbmAdapter.INSTANCE.recordZeroScaleFlareSkip();
                return null;
            }
        }
        return companion.getFlareModelInstance();
    }

    @Redirect(
            method = "renderCustomPart$lambda$4(Lcom/atsuishio/superbwarfare/entity/vehicle/base/VehicleEntity;Lcom/atsuishio/superbwarfare/data/gun/GunData;IIILcom/atsuishio/superbwarfare/client/model/entity/VehicleModelInstance;Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/atsuishio/superbwarfare/data/gun/ProjectileDummyInfo;Lcom/atsuishio/superbwarfare/client/renderer/entity/GeoVehicleRenderer;FFLnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/EntityType;)Lkotlin/Unit;",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/EntityType;m_20615_(Lnet/minecraft/world/level/Level;)Lnet/minecraft/world/entity/Entity;"
            )
    )
    private static Entity shanhaiscroll$reuseDummyEntity(EntityType<?> entityType, Level level) {
        if (SbmAdapter.INSTANCE.isFrameEnabled() && SbmAdapter.INSTANCE.isAnimOptEnabled()) {
            return SbmVehicleCache.getOrCreateDummy(entityType, level);
        }
        return entityType.m_20615_(level);
    }
}
