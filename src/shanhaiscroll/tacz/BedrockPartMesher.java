package shanhaiscroll.tacz;

import com.tacz.guns.client.model.FunctionalBedrockPart;
import com.tacz.guns.client.model.bedrock.BedrockCube;
import com.tacz.guns.client.model.bedrock.BedrockCubeBox;
import com.tacz.guns.client.model.bedrock.BedrockCubePerFace;
import com.tacz.guns.client.model.bedrock.BedrockPart;
import com.tacz.guns.client.model.bedrock.BedrockPolygon;
import com.tacz.guns.client.model.bedrock.BedrockVertex;
import it.unimi.dsi.fastutil.objects.ObjectList;
import shanhaiscroll.mixin.BedrockCubeBoxAccessor;
import shanhaiscroll.mixin.BedrockCubePerFaceAccessor;
import tangyuan.api.TangyuanMesh;

/**
 * Lazily meshes pure BedrockPart instances into immutable TangyuanMesh handles.
 * Uses @Unique field cache on BedrockPart with epoch invalidation (O(1), zero hashing).
 */
public final class BedrockPartMesher {
    public static final TangyuanMesh INVALID_SENTINEL = TangyuanMesh.fromTriangles(new float[0]);
    public static final TangyuanMesh EMPTY_SENTINEL = TangyuanMesh.fromTriangles(new float[0]);

    private static int cacheEpoch = 1;
    private static int builtEntries;
    private static long builtBytes;

    private BedrockPartMesher() {
    }

    public static void clear() {
        int next = cacheEpoch + 1;
        cacheEpoch = (next == 0) ? 1 : next;
        builtEntries = 0;
        builtBytes = 0L;
    }

    public static int entryCount() {
        return builtEntries;
    }

    public static long estimatedBytes() {
        return builtBytes;
    }

    public static TangyuanMesh getOrBuild(BedrockPart part) {
        if (part == null) {
            return INVALID_SENTINEL;
        }
        Class<?> cls = part.getClass();
        if (cls != BedrockPart.class && cls != FunctionalBedrockPart.class) {
            return INVALID_SENTINEL;
        }
        CachedBedrockPart cache = (CachedBedrockPart) (Object) part;
        int epoch = cacheEpoch;
        if (cache.shanhaiscroll$getCacheEpoch() == epoch) {
            TangyuanMesh cached = cache.shanhaiscroll$getCachedMesh();
            if (cached != null) {
                return cached;
            }
        }
        TangyuanMesh built = buildMesh(part);
        cache.shanhaiscroll$setCachedMesh(built, epoch);
        if (built != INVALID_SENTINEL && built != EMPTY_SENTINEL) {
            builtEntries++;
            builtBytes += built.estimatedBytes();
        }
        return built;
    }

    private static TangyuanMesh buildMesh(BedrockPart part) {
        ObjectList<BedrockCube> cubes = part.cubes;
        if (cubes == null || cubes.isEmpty()) {
            return EMPTY_SENTINEL;
        }
        int cubeCount = cubes.size();
        int quadCount = 0;
        for (int i = 0; i < cubeCount; i++) {
            BedrockCube cube = cubes.get(i);
            BedrockPolygon[] polys = polygonsOf(cube);
            if (polys == null) {
                return INVALID_SENTINEL;
            }
            for (int p = 0; p < polys.length; p++) {
                BedrockPolygon poly = polys[p];
                if (poly == null) continue;
                BedrockVertex[] verts = poly.vertices;
                if (verts == null || verts.length != 4 || poly.normal == null) {
                    return INVALID_SENTINEL;
                }
                for (int v = 0; v < 4; v++) {
                    BedrockVertex bv = verts[v];
                    if (bv == null || bv.pos == null) {
                        return INVALID_SENTINEL;
                    }
                }
                quadCount++;
            }
        }
        if (quadCount == 0) {
            return EMPTY_SENTINEL;
        }

        TangyuanMesh.Builder builder = TangyuanMesh.builder(quadCount);
        for (int i = 0; i < cubeCount; i++) {
            BedrockPolygon[] polys = polygonsOf(cubes.get(i));
            for (int p = 0; p < polys.length; p++) {
                BedrockPolygon poly = polys[p];
                if (poly == null) continue;
                BedrockVertex[] vs = poly.vertices;
                BedrockVertex v0 = vs[0];
                BedrockVertex v1 = vs[1];
                BedrockVertex v2 = vs[2];
                BedrockVertex v3 = vs[3];
                builder.quadPixels(
                        poly.normal.x, poly.normal.y, poly.normal.z,
                        v0.pos.x, v0.pos.y, v0.pos.z, v0.u, v0.v,
                        v1.pos.x, v1.pos.y, v1.pos.z, v1.u, v1.v,
                        v2.pos.x, v2.pos.y, v2.pos.z, v2.u, v2.v,
                        v3.pos.x, v3.pos.y, v3.pos.z, v3.u, v3.v
                );
            }
        }
        return builder.build();
    }

    private static BedrockPolygon[] polygonsOf(BedrockCube cube) {
        if (cube == null) return null;
        if (cube.getClass() == BedrockCubeBox.class) {
            return ((BedrockCubeBoxAccessor) cube).shanhaiscroll$polygons();
        }
        if (cube.getClass() == BedrockCubePerFace.class) {
            return ((BedrockCubePerFaceAccessor) cube).shanhaiscroll$polygons();
        }
        return null;
    }
}
