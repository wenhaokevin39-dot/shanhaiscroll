package shanhaiscroll.sbm;

import com.atsuishio.superbwarfare.client.model.entity.VehicleModelInstance;
import com.atsuishio.superbwarfare.client.renderer.entity.GeoVehicleRenderer;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.atsuishio.superbwarfare.resource.vehicle.VehicleResource;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.WeakHashMap;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/**
 * Isolated caches for SuperbWarfare vehicle rendering optimizations so SbmAdapter
 * stays clean of eager vehicle-renderer linkage.
 */
public final class SbmVehicleCache {
    private static final class DogTagEntry {
        List<?> lastListRef;
        int lastTick;
        boolean allEmpty;
    }

    private static final IdentityHashMap<Class<?>, Boolean> CLASS_ALLOWS_STATIC_POSE = new IdentityHashMap<>(16);
    private static final IdentityHashMap<EntityType<?>, Boolean> HAS_SCRIPT_CACHE = new IdentityHashMap<>(16);
    private static final WeakHashMap<VehicleEntity, DogTagEntry> DOG_TAGS = new WeakHashMap<>();
    private static final IdentityHashMap<EntityType<?>, Entity> DUMMY_ENTITIES = new IdentityHashMap<>(16);
    private static Level cachedLevel;

    private SbmVehicleCache() {
    }

    public static void clear() {
        HAS_SCRIPT_CACHE.clear();
        DOG_TAGS.clear();
        DUMMY_ENTITIES.clear();
        cachedLevel = null;
    }

    public static int entryCount() {
        return DOG_TAGS.size() + DUMMY_ENTITIES.size() + HAS_SCRIPT_CACHE.size();
    }

    public static long estimatedBytes() {
        return entryCount() * 256L;
    }

    public static String shortEntityName(Entity entity) {
        if (entity == null) return "unknown";
        EntityType<?> type = entity.m_6095_();
        if (type == null) return "unknown";
        String id = type.m_20675_();
        if (id == null || id.isEmpty()) return "unknown";
        int dot = id.lastIndexOf('.');
        return (dot >= 0 && dot + 1 < id.length()) ? id.substring(dot + 1) : id;
    }

    public static boolean hasCustomScript(VehicleEntity entity) {
        if (entity == null) return false;
        EntityType<?> type = entity.m_6095_();
        Boolean cached = HAS_SCRIPT_CACHE.get(type);
        if (cached != null) return cached;
        boolean has = VehicleResource.Companion.getDefault(entity).getScript() != null;
        HAS_SCRIPT_CACHE.put(type, has ? Boolean.TRUE : Boolean.FALSE);
        return has;
    }

    public static boolean allowsStaticPose(Class<?> rendererClass) {
        if (rendererClass == null) return false;
        Boolean cached = CLASS_ALLOWS_STATIC_POSE.get(rendererClass);
        if (cached != null) return cached;
        if ("com.atsuishio.superbwarfare.client.renderer.entity.Bmp2Renderer".equals(rendererClass.getName())) {
            CLASS_ALLOWS_STATIC_POSE.put(rendererClass, Boolean.TRUE);
            return true;
        }
        boolean ok;
        try {
            ok = rendererClass.getMethod(
                    "transformCustomModelPart",
                    VehicleEntity.class,
                    VehicleModelInstance.class,
                    PoseStack.class,
                    float.class,
                    float.class
            ).getDeclaringClass() == GeoVehicleRenderer.class;
        } catch (Throwable t) {
            ok = false;
        }
        CLASS_ALLOWS_STATIC_POSE.put(rendererClass, ok ? Boolean.TRUE : Boolean.FALSE);
        return ok;
    }

    public static List<?> filterDogTagIcon(VehicleEntity entity, List<?> raw) {
        if (raw == null || raw.isEmpty()) {
            return raw;
        }
        int tick = entity.f_19797_;
        DogTagEntry entry = DOG_TAGS.get(entity);
        if (entry != null && entry.lastListRef == raw) {
            int dt = tick - entry.lastTick;
            if (dt >= 0 && dt < 20) {
                if (entry.allEmpty) {
                    SbmAdapter.INSTANCE.recordDogTagSkip();
                    return Collections.emptyList();
                }
                return raw;
            }
        }
        boolean allEmpty = true;
        for (int i = 0, n = raw.size(); i < n && allEmpty; i++) {
            Object rowObj = raw.get(i);
            if (rowObj instanceof List<?> row) {
                for (int j = 0, m = row.size(); j < m; j++) {
                    Object cell = row.get(j);
                    if (cell instanceof Number num) {
                        if (num.shortValue() != -1) {
                            allEmpty = false;
                            break;
                        }
                    } else if (cell != null) {
                        allEmpty = false;
                        break;
                    }
                }
            } else if (rowObj != null) {
                allEmpty = false;
            }
        }
        if (entry == null) {
            entry = new DogTagEntry();
            DOG_TAGS.put(entity, entry);
        }
        entry.lastListRef = raw;
        entry.lastTick = tick;
        entry.allEmpty = allEmpty;
        if (allEmpty) {
            SbmAdapter.INSTANCE.recordDogTagSkip();
            return Collections.emptyList();
        }
        return raw;
    }

    public static Entity getOrCreateDummy(EntityType<?> type, Level level) {
        if (type == null || level == null) {
            return null;
        }
        if (cachedLevel != level) {
            DUMMY_ENTITIES.clear();
            cachedLevel = level;
        }
        Entity e = DUMMY_ENTITIES.get(type);
        if (e != null) {
            SbmAdapter.INSTANCE.recordDummyEntityCacheHit();
            return e;
        }
        e = type.m_20615_(level);
        if (e != null) {
            DUMMY_ENTITIES.put(type, e);
        }
        return e;
    }
}
