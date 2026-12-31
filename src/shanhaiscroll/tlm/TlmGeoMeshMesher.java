package shanhaiscroll.tlm;

import com.github.tartaricacid.touhoulittlemaid.geckolib3.geo.render.built.GeoMesh;
import org.joml.Vector3f;
import tangyuan.api.TangyuanMesh;

/**
 * Lazily converts TouhouLittleMaid's built-in geckolib3 GeoMesh into a single
 * immutable TangyuanMesh handle cached directly on the GeoMesh.
 */
public final class TlmGeoMeshMesher {
    public static final TangyuanMesh INVALID_SENTINEL = TangyuanMesh.fromTriangles(new float[0]);
    public static final TangyuanMesh EMPTY_SENTINEL = TangyuanMesh.fromTriangles(new float[0]);

    private static volatile int epoch = 1;
    private static int builtEntries;
    private static long builtBytes;

    private TlmGeoMeshMesher() {
    }

    public static void clear() {
        int next = epoch + 1;
        epoch = (next == 0) ? 1 : next;
        builtEntries = 0;
        builtBytes = 0L;
    }

    public static int entryCount() {
        return builtEntries;
    }

    public static long estimatedBytes() {
        return builtBytes;
    }

    public static TangyuanMesh getOrBuild(GeoMesh geoMesh) {
        if (geoMesh == null) return INVALID_SENTINEL;
        CachedTlmGeoMesh cache = (CachedTlmGeoMesh) (Object) geoMesh;
        int cur = epoch;
        if (cache.shanhaiscroll$getEpoch() == cur) {
            TangyuanMesh cached = cache.shanhaiscroll$getMesh();
            if (cached != null) return cached;
        }
        TangyuanMesh built = build(geoMesh);
        cache.shanhaiscroll$setMesh(built, cur);
        if (built != INVALID_SENTINEL && built != EMPTY_SENTINEL) {
            builtEntries++;
            builtBytes += built.estimatedBytes();
        }
        return built;
    }

    private static TangyuanMesh build(GeoMesh geoMesh) {
        int count = geoMesh.getCubeCount();
        if (count <= 0) return EMPTY_SENTINEL;

        int quadCount = 0;
        for (int i = 0; i < count; i++) {
            Vector3f p = geoMesh.position(i);
            Vector3f dx = geoMesh.dx(i);
            Vector3f dy = geoMesh.dy(i);
            Vector3f dz = geoMesh.dz(i);
            if (p == null || dx == null || dy == null || dz == null) {
                return INVALID_SENTINEL;
            }
            int faces = geoMesh.faces(i);
            if ((faces & 1) != 0) quadCount++;
            if ((faces & 2) != 0) quadCount++;
            if ((faces & 4) != 0) quadCount++;
            if ((faces & 8) != 0) quadCount++;
            if ((faces & 16) != 0) quadCount++;
            if ((faces & 32) != 0) quadCount++;
        }
        if (quadCount == 0) return EMPTY_SENTINEL;

        TangyuanMesh.Builder b = TangyuanMesh.builder(quadCount);
        for (int i = 0; i < count; i++) {
            int faces = geoMesh.faces(i);
            if ((faces & 63) == 0) continue;

            Vector3f p = geoMesh.position(i);
            Vector3f dx = geoMesh.dx(i);
            Vector3f dy = geoMesh.dy(i);
            Vector3f dz = geoMesh.dz(i);

            float c000x = p.x, c000y = p.y, c000z = p.z;
            float c100x = c000x + dx.x, c100y = c000y + dx.y, c100z = c000z + dx.z;
            float c110x = c100x + dy.x, c110y = c100y + dy.y, c110z = c100z + dy.z;
            float c010x = c000x + dy.x, c010y = c000y + dy.y, c010z = c000z + dy.z;
            float c001x = c000x + dz.x, c001y = c000y + dz.y, c001z = c000z + dz.z;
            float c101x = c100x + dz.x, c101y = c100y + dz.y, c101z = c100z + dz.z;
            float c111x = c110x + dz.x, c111y = c110y + dz.y, c111z = c110z + dz.z;
            float c011x = c010x + dz.x, c011y = c010y + dz.y, c011z = c010z + dz.z;

            // nz = dx x dy
            float nzx = dx.y * dy.z - dx.z * dy.y;
            float nzy = dx.z * dy.x - dx.x * dy.z;
            float nzz = dx.x * dy.y - dx.y * dy.x;
            float nzLenSq = nzx * nzx + nzy * nzy + nzz * nzz;
            if (nzLenSq > 1.0e-12F) {
                float inv = 1.0F / (float) Math.sqrt(nzLenSq);
                nzx *= inv;
                nzy *= inv;
                nzz *= inv;
            } else {
                nzx = 0.0F;
                nzy = 0.0F;
                nzz = 0.0F;
            }

            // nx = dy x dz
            float nxx = dy.y * dz.z - dy.z * dz.y;
            float nxy = dy.z * dz.x - dy.x * dz.z;
            float nxz = dy.x * dz.y - dy.y * dz.x;
            float nxLenSq = nxx * nxx + nxy * nxy + nxz * nxz;
            if (nxLenSq > 1.0e-12F) {
                float inv = 1.0F / (float) Math.sqrt(nxLenSq);
                nxx *= inv;
                nxy *= inv;
                nxz *= inv;
            } else {
                nxx = 0.0F;
                nxy = 0.0F;
                nxz = 0.0F;
            }

            // ny = dz x dx
            float nyx = dz.y * dx.z - dz.z * dx.y;
            float nyy = dz.z * dx.x - dz.x * dx.z;
            float nyz = dz.x * dx.y - dz.y * dx.x;
            float nyLenSq = nyx * nyx + nyy * nyy + nyz * nyz;
            if (nyLenSq > 1.0e-12F) {
                float inv = 1.0F / (float) Math.sqrt(nyLenSq);
                nyx *= inv;
                nyy *= inv;
                nyz *= inv;
            } else {
                nyx = 0.0F;
                nyy = 0.0F;
                nyz = 0.0F;
            }

            if ((faces & 64) != 0) {
                nxx = -nxx; nxy = -nxy; nxz = -nxz;
                nyx = -nyx; nyy = -nyy; nyz = -nyz;
                nzx = -nzx; nzy = -nzy; nzz = -nzz;
            }

            if ((faces & 1) != 0) { // DOWN, -ny
                float u0 = geoMesh.downU0(i), v0 = geoMesh.downV0(i);
                float u1 = geoMesh.downU1(i), v1 = geoMesh.downV1(i);
                b.quadUnit(-nyx, -nyy, -nyz,
                        c101x, c101y, c101z, u0, v1,
                        c001x, c001y, c001z, u1, v1,
                        c000x, c000y, c000z, u1, v0,
                        c100x, c100y, c100z, u0, v0);
            }
            if ((faces & 2) != 0) { // UP, +ny
                float u0 = geoMesh.upU0(i), v0 = geoMesh.upV0(i);
                float u1 = geoMesh.upU1(i), v1 = geoMesh.upV1(i);
                b.quadUnit(nyx, nyy, nyz,
                        c110x, c110y, c110z, u0, v1,
                        c010x, c010y, c010z, u1, v1,
                        c011x, c011y, c011z, u1, v0,
                        c111x, c111y, c111z, u0, v0);
            }
            if ((faces & 4) != 0) { // NORTH, -nz
                float u0 = geoMesh.northU0(i), v0 = geoMesh.northV0(i);
                float u1 = geoMesh.northU1(i), v1 = geoMesh.northV1(i);
                b.quadUnit(-nzx, -nzy, -nzz,
                        c100x, c100y, c100z, u0, v1,
                        c000x, c000y, c000z, u1, v1,
                        c010x, c010y, c010z, u1, v0,
                        c110x, c110y, c110z, u0, v0);
            }
            if ((faces & 8) != 0) { // SOUTH, +nz
                float u0 = geoMesh.southU0(i), v0 = geoMesh.southV0(i);
                float u1 = geoMesh.southU1(i), v1 = geoMesh.southV1(i);
                b.quadUnit(nzx, nzy, nzz,
                        c001x, c001y, c001z, u0, v1,
                        c101x, c101y, c101z, u1, v1,
                        c111x, c111y, c111z, u1, v0,
                        c011x, c011y, c011z, u0, v0);
            }
            if ((faces & 16) != 0) { // WEST, -nx
                float u0 = geoMesh.westU0(i), v0 = geoMesh.westV0(i);
                float u1 = geoMesh.westU1(i), v1 = geoMesh.westV1(i);
                b.quadUnit(-nxx, -nxy, -nxz,
                        c000x, c000y, c000z, u0, v1,
                        c001x, c001y, c001z, u1, v1,
                        c011x, c011y, c011z, u1, v0,
                        c010x, c010y, c010z, u0, v0);
            }
            if ((faces & 32) != 0) { // EAST, +nx
                float u0 = geoMesh.eastU0(i), v0 = geoMesh.eastV0(i);
                float u1 = geoMesh.eastU1(i), v1 = geoMesh.eastV1(i);
                b.quadUnit(nxx, nxy, nxz,
                        c101x, c101y, c101z, u0, v1,
                        c100x, c100y, c100z, u1, v1,
                        c110x, c110y, c110z, u1, v0,
                        c111x, c111y, c111z, u0, v0);
            }
        }
        return b.build();
    }
}
