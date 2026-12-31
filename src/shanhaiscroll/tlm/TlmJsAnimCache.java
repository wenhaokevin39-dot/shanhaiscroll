package shanhaiscroll.tlm;

import com.github.tartaricacid.simplebedrockmodel.client.bedrock.model.BedrockPart;
import com.github.tartaricacid.touhoulittlemaid.client.model.bedrock.BedrockModel;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.WeakHashMap;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.item.Item;

/**
 * Per-entity JS animation pose cache for TLM BedrockModel instances.
 * Replays cached bone transforms (9 floats + visible) when motion/state invariants
 * match within 25 ms (40 Hz idle refresh), and permanently blacklists any model
 * whose JS script mutates GlWrapper.
 */
public final class TlmJsAnimCache {
    private static final long IDLE_REFRESH_NS = 25_000_000L; // 40 Hz
    private static final BedrockPart[] EMPTY_PARTS = new BedrockPart[0];

    private static int glMutationSeq;
    private static final WeakHashMap<LivingEntity, Entry> CACHE = new WeakHashMap<>();
    private static final IdentityHashMap<BedrockModel<?>, BedrockPart[]> MODEL_PARTS = new IdentityHashMap<>();
    private static final IdentityHashMap<BedrockModel<?>, Boolean> MODEL_USES_GL = new IdentityHashMap<>();

    private static final class Entry {
        BedrockModel<?> model;
        List<?> animationsRef;
        long lastEvalNs;
        float limbSwing;
        float limbSwingAmount;
        float headYaw;
        float headPitch;
        int hurtTime;
        boolean swinging;
        boolean passenger;
        boolean sitting;
        boolean begging;
        Pose pose;
        Item mainHand;
        Item offHand;
        float[] floats;
        boolean[] visible;
        boolean valid;
    }

    private TlmJsAnimCache() {
    }

    public static void markGlWrapperMutated() {
        glMutationSeq++;
    }

    public static int glMutationSeq() {
        return glMutationSeq;
    }

    public static void clear() {
        CACHE.clear();
        MODEL_PARTS.clear();
        MODEL_USES_GL.clear();
    }

    public static int entryCount() {
        return CACHE.size() + MODEL_PARTS.size();
    }

    public static long estimatedBytes() {
        return CACHE.size() * 512L + MODEL_PARTS.size() * 256L;
    }

    private static BedrockPart[] getOrBuildParts(BedrockModel<?> model) {
        BedrockPart[] parts = MODEL_PARTS.get(model);
        if (parts != null) return parts;
        Collection<BedrockPart> vals = model.getModelMap().values();
        parts = vals.isEmpty() ? EMPTY_PARTS : vals.toArray(new BedrockPart[0]);
        MODEL_PARTS.put(model, parts);
        return parts;
    }

    public static boolean tryApplyCached(
            BedrockModel<?> model,
            List<?> animations,
            LivingEntity entity,
            float limbSwing,
            float limbSwingAmount,
            float headYaw,
            float headPitch
    ) {
        if (!TlmAdapter.INSTANCE.isFrameEnabled()
                || !TlmAdapter.INSTANCE.isAnimOptEnabled()
                || !(entity instanceof Mob)
                || animations == null
                || animations.isEmpty()
                || Boolean.TRUE.equals(MODEL_USES_GL.get(model))) {
            return false;
        }
        Entry e = CACHE.get(entity);
        if (e == null || !e.valid || e.model != model || e.animationsRef != animations) {
            return false;
        }
        long now = System.nanoTime();
        if (now - e.lastEvalNs >= IDLE_REFRESH_NS) {
            return false;
        }
        if (Math.abs(limbSwing - e.limbSwing) >= 0.015f
                || Math.abs(limbSwingAmount - e.limbSwingAmount) >= 0.015f
                || Math.abs(headYaw - e.headYaw) >= 0.5f
                || Math.abs(headPitch - e.headPitch) >= 0.5f
                || entity.f_20916_ != e.hurtTime
                || entity.f_20911_ != e.swinging
                || entity.m_20089_() != e.pose
                || entity.m_20159_() != e.passenger
                || entity.m_21205_().m_41720_() != e.mainHand
                || entity.m_21206_().m_41720_() != e.offHand) {
            return false;
        }
        if (entity instanceof EntityMaid maid) {
            if (maid.isMaidInSittingPose() != e.sitting || maid.isBegging() != e.begging) {
                return false;
            }
        }

        BedrockPart[] parts = getOrBuildParts(model);
        if (parts.length != e.visible.length) {
            e.valid = false;
            return false;
        }
        float[] f = e.floats;
        boolean[] vis = e.visible;
        for (int i = 0, o = 0; i < parts.length; i++, o += 9) {
            BedrockPart p = parts[i];
            p.xRot = f[o];
            p.yRot = f[o + 1];
            p.zRot = f[o + 2];
            p.offsetX = f[o + 3];
            p.offsetY = f[o + 4];
            p.offsetZ = f[o + 5];
            p.xScale = f[o + 6];
            p.yScale = f[o + 7];
            p.zScale = f[o + 8];
            p.visible = vis[i];
        }
        TlmAdapter.INSTANCE.recordJsAnimSkipped();
        return true;
    }

    public static void recordEvaluated(
            BedrockModel<?> model,
            List<?> animations,
            LivingEntity entity,
            float limbSwing,
            float limbSwingAmount,
            float headYaw,
            float headPitch,
            int glSeqBefore
    ) {
        TlmAdapter.INSTANCE.recordJsAnimEvaluated();
        if (glMutationSeq != glSeqBefore) {
            MODEL_USES_GL.put(model, Boolean.TRUE);
            return;
        }
        if (animations == null || animations.isEmpty() || !(entity instanceof Mob)
                || Boolean.TRUE.equals(MODEL_USES_GL.get(model))) {
            return;
        }
        BedrockPart[] parts = getOrBuildParts(model);
        int n = parts.length;
        Entry e = CACHE.get(entity);
        if (e == null) {
            e = new Entry();
            CACHE.put(entity, e);
        }
        if (e.visible == null || e.visible.length != n) {
            e.floats = new float[n * 9];
            e.visible = new boolean[n];
        }
        float[] f = e.floats;
        boolean[] vis = e.visible;
        for (int i = 0, o = 0; i < n; i++, o += 9) {
            BedrockPart p = parts[i];
            f[o] = p.xRot;
            f[o + 1] = p.yRot;
            f[o + 2] = p.zRot;
            f[o + 3] = p.offsetX;
            f[o + 4] = p.offsetY;
            f[o + 5] = p.offsetZ;
            f[o + 6] = p.xScale;
            f[o + 7] = p.yScale;
            f[o + 8] = p.zScale;
            vis[i] = p.visible;
        }
        e.model = model;
        e.animationsRef = animations;
        e.lastEvalNs = System.nanoTime();
        e.limbSwing = limbSwing;
        e.limbSwingAmount = limbSwingAmount;
        e.headYaw = headYaw;
        e.headPitch = headPitch;
        e.hurtTime = entity.f_20916_;
        e.swinging = entity.f_20911_;
        e.pose = entity.m_20089_();
        e.passenger = entity.m_20159_();
        e.mainHand = entity.m_21205_().m_41720_();
        e.offHand = entity.m_21206_().m_41720_();
        if (entity instanceof EntityMaid maid) {
            e.sitting = maid.isMaidInSittingPose();
            e.begging = maid.isBegging();
        } else {
            e.sitting = false;
            e.begging = false;
        }
        e.valid = true;
    }
}
