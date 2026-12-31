package shanhaiscroll.geckolib;

import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.cache.object.GeoCube;
import software.bernie.geckolib.cache.object.GeoQuad;
import software.bernie.geckolib.cache.object.GeoVertex;
import tangyuan.api.TangyuanMesh;

/**
 * Lazily meshes pure GeoBone instances into single immutable TangyuanMesh handles.
 * Pre-bakes each GeoCube's static pivot rotation (T(+p/16) * Rzyx * T(-p/16)) in block unit space.
 */
public final class GeoBoneMesher {
    public static final TangyuanMesh INVALID_SENTINEL = TangyuanMesh.fromTriangles(new float[0]);
    public static final TangyuanMesh EMPTY_SENTINEL = TangyuanMesh.fromTriangles(new float[0]);

    private static int cacheEpoch = 1;
    private static int builtEntries;
    private static long builtBytes;

    private GeoBoneMesher() {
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

    public static TangyuanMesh getOrBuild(GeoBone bone) {
        if (bone == null || bone.getClass() != GeoBone.class) {
            return INVALID_SENTINEL;
        }
        CachedGeoBone cache = (CachedGeoBone) (Object) bone;
        int epoch = cacheEpoch;
        if (cache.shanhaiscroll$getCacheEpoch() == epoch) {
            TangyuanMesh cached = cache.shanhaiscroll$getCachedMesh();
            if (cached != null) {
                return cached;
            }
        }
        TangyuanMesh built = buildMesh(bone);
        cache.shanhaiscroll$setCachedMesh(built, epoch);
        if (built != INVALID_SENTINEL && built != EMPTY_SENTINEL) {
            builtEntries++;
            builtBytes += built.estimatedBytes();
        }
        return built;
    }

    private static TangyuanMesh buildMesh(GeoBone bone) {
        List<GeoCube> cubes = bone.getCubes();
        if (cubes == null || cubes.isEmpty()) {
            return EMPTY_SENTINEL;
        }
        int cubeCount = cubes.size();
        int quadCount = 0;
        for (int i = 0; i < cubeCount; i++) {
            GeoCube cube = cubes.get(i);
            if (cube == null) return INVALID_SENTINEL;
            GeoQuad[] quads = cube.quads();
            if (quads == null) continue;
            for (int q = 0; q < quads.length; q++) {
                GeoQuad quad = quads[q];
                if (quad == null) continue;
                GeoVertex[] verts = quad.vertices();
                Vector3f norm = quad.normal();
                if (verts == null || verts.length != 4 || norm == null) {
                    return INVALID_SENTINEL;
                }
                for (int v = 0; v < 4; v++) {
                    GeoVertex gv = verts[v];
                    if (gv == null || gv.position() == null) {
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
        Matrix4f cubeMat = null;
        Vector3f tmpNorm = null;
        Vector3f tmp0 = null, tmp1 = null, tmp2 = null, tmp3 = null;

        for (int i = 0; i < cubeCount; i++) {
            GeoCube cube = cubes.get(i);
            GeoQuad[] quads = cube.quads();
            if (quads == null) continue;

            Vec3 rot = cube.rotation();
            Vec3 pivot = cube.pivot();
            double rx = rot != null ? rot.m_7096_() : 0.0D;
            double ry = rot != null ? rot.m_7098_() : 0.0D;
            double rz = rot != null ? rot.m_7094_() : 0.0D;
            boolean hasRot = (rx != 0.0D || ry != 0.0D || rz != 0.0D);

            if (hasRot) {
                if (cubeMat == null) {
                    cubeMat = new Matrix4f();
                    tmpNorm = new Vector3f();
                    tmp0 = new Vector3f();
                    tmp1 = new Vector3f();
                    tmp2 = new Vector3f();
                    tmp3 = new Vector3f();
                }
                float px = pivot != null ? (float) (pivot.m_7096_() / 16.0D) : 0.0F;
                float py = pivot != null ? (float) (pivot.m_7098_() / 16.0D) : 0.0F;
                float pz = pivot != null ? (float) (pivot.m_7094_() / 16.0D) : 0.0F;
                cubeMat.translation(px, py, pz)
                        .rotateZYX((float) rz, (float) ry, (float) rx)
                        .translate(-px, -py, -pz);
            }

            for (int q = 0; q < quads.length; q++) {
                GeoQuad quad = quads[q];
                if (quad == null) continue;
                GeoVertex[] vs = quad.vertices();
                GeoVertex v0 = vs[0];
                GeoVertex v1 = vs[1];
                GeoVertex v2 = vs[2];
                GeoVertex v3 = vs[3];
                Vector3f p0 = v0.position();
                Vector3f p1 = v1.position();
                Vector3f p2 = v2.position();
                Vector3f p3 = v3.position();
                Vector3f n = quad.normal();

                if (hasRot) {
                    cubeMat.transformDirection(n.x, n.y, n.z, tmpNorm);
                    cubeMat.transformPosition(p0.x, p0.y, p0.z, tmp0);
                    cubeMat.transformPosition(p1.x, p1.y, p1.z, tmp1);
                    cubeMat.transformPosition(p2.x, p2.y, p2.z, tmp2);
                    cubeMat.transformPosition(p3.x, p3.y, p3.z, tmp3);
                    builder.quadUnit(
                            tmpNorm.x, tmpNorm.y, tmpNorm.z,
                            tmp0.x, tmp0.y, tmp0.z, v0.texU(), v0.texV(),
                            tmp1.x, tmp1.y, tmp1.z, v1.texU(), v1.texV(),
                            tmp2.x, tmp2.y, tmp2.z, v2.texU(), v2.texV(),
                            tmp3.x, tmp3.y, tmp3.z, v3.texU(), v3.texV()
                    );
                } else {
                    builder.quadUnit(
                            n.x, n.y, n.z,
                            p0.x, p0.y, p0.z, v0.texU(), v0.texV(),
                            p1.x, p1.y, p1.z, v1.texU(), v1.texV(),
                            p2.x, p2.y, p2.z, v2.texU(), v2.texV(),
                            p3.x, p3.y, p3.z, v3.texU(), v3.texV()
                    );
                }
            }
        }
        return builder.build();
    }
}
