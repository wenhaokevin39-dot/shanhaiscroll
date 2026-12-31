package shanhaiscroll.geckolib;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.IdentityHashMap;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.item.ItemDisplayContext;
import org.joml.Matrix4f;
import shanhaiscroll.mixin.GeoItemRendererAccessor;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.renderer.GeoItemRenderer;
import tangyuan.api.TangyuanMesh;
import tangyuan.api.TangyuanQueue;
import tangyuan.api.TangyuanWorldContext;

/**
 * GeckoLib GeoBone GPU-resident rendering pipeline.
 * Routes opaque geometry to OPAQUE stage and emissive/glow/eye layers to POST_OPAQUE_EFFECT stage.
 * Uses exclusively tangyuan.api.*.
 */
public final class GeckoLibRenderPipeline {
    private enum Route {
        REJECT,
        OPAQUE,
        OPAQUE_ONLY_FULL_ALPHA,
        EFFECT
    }

    private static final IdentityHashMap<RenderType, Route> RT_ROUTES = new IdentityHashMap<>(32);
    private static final Matrix4f SCRATCH_POSE = new Matrix4f();

    private GeckoLibRenderPipeline() {
    }

    public static void onReset() {
        RT_ROUTES.clear();
    }

    private static boolean isWorldItemContext(ItemDisplayContext ctx) {
        if (ctx == null) return false;
        return switch (ctx) {
            case GUI, FIRST_PERSON_LEFT_HAND, FIRST_PERSON_RIGHT_HAND -> false;
            default -> true;
        };
    }

    private static Route routeFor(RenderType rt) {
        RenderType inner = TangyuanWorldContext.unwrapRenderType(rt);
        if (inner == null) return Route.REJECT;
        Route cached = RT_ROUTES.get(inner);
        if (cached != null) return cached;
        Route computed = computeRoute(inner);
        if (RT_ROUTES.size() >= 2048) RT_ROUTES.clear();
        RT_ROUTES.put(inner, computed);
        return computed;
    }

    private static Route computeRoute(RenderType inner) {
        if (inner.m_110508_() != DefaultVertexFormat.f_85812_) return Route.REJECT;
        if (inner.m_173186_() != VertexFormat.Mode.QUADS) return Route.REJECT;
        String s = inner.toString();
        if (s == null || !s.startsWith("RenderType[")) return Route.REJECT;
        int end = s.indexOf(':', 11);
        if (end <= 11) {
            end = s.indexOf(']', 11);
        }
        if (end <= 11) return Route.REJECT;
        String name = s.substring(11, end);
        return switch (name) {
            case "entity_solid",
                 "entity_cutout",
                 "entity_cutout_no_cull",
                 "entity_cutout_no_cull_z_offset",
                 "entity_smooth_cutout",
                 "armor_cutout_no_cull" -> Route.OPAQUE;
            case "entity_translucent",
                 "entity_translucent_cull" -> Route.OPAQUE_ONLY_FULL_ALPHA;
            case "geo_glowing_layer",
                 "eyes",
                 "entity_decal",
                 "entity_translucent_emissive" -> Route.EFFECT;
            default -> Route.REJECT;
        };
    }

    public static boolean tryRenderBone(
            Object renderer,
            PoseStack poseStack,
            GeoBone bone,
            VertexConsumer consumer,
            int light,
            int overlay,
            float r, float g, float b, float a
    ) {
        GeckoLibAdapter adapter = GeckoLibAdapter.INSTANCE;
        if (!adapter.isFrameEnabled()) return false;
        if (!TangyuanWorldContext.isWorldActive()) return false;
        if (poseStack == null || bone == null || consumer == null) return false;
        Object breakerKey = renderer != null ? renderer.getClass() : null;
        if (adapter.isBypassed(breakerKey)) return false;
        try {
            if (renderer instanceof GeoItemRenderer<?> gir) {
                ItemDisplayContext ctx = ((GeoItemRendererAccessor) gir).shanhaiscroll$renderPerspective();
                if (!isWorldItemContext(ctx)) {
                    return false;
                }
            }

            RenderType rt = TangyuanWorldContext.resolveRenderType(consumer);
            if (rt == null) {
                adapter.recordRejNoConsumer();
                return false;
            }

            Route route = routeFor(rt);
            if (route == Route.REJECT || (route == Route.OPAQUE_ONLY_FULL_ALPHA && a < 0.999F)) {
                adapter.recordRejRt();
                return false;
            }

            TangyuanMesh mesh = GeoBoneMesher.getOrBuild(bone);
            if (mesh == GeoBoneMesher.EMPTY_SENTINEL) {
                return true;
            }
            if (mesh == GeoBoneMesher.INVALID_SENTINEL) {
                adapter.recordRejMesh();
                return false;
            }

            TangyuanQueue queue = (route == Route.EFFECT) ? adapter.effectQueue() : adapter.opaqueQueue();
            Matrix4f proj = TangyuanWorldContext.projectionMatrix();
            long frameId = TangyuanWorldContext.frameId();
            TangyuanWorldContext.computeModelViewPose(poseStack.m_85850_(), SCRATCH_POSE);

            if (!queue.submitMeshFast(rt, mesh, proj, SCRATCH_POSE, r, g, b, a, light, overlay, frameId)) {
                adapter.recordRejPipe();
                return false;
            }
            if (route == Route.EFFECT) {
                adapter.recordEffectSubmitted();
            } else {
                adapter.recordOpaqueSubmitted();
            }
            return true;
        } catch (Throwable t) {
            adapter.recordError(breakerKey, t);
            return false;
        }
    }
}
