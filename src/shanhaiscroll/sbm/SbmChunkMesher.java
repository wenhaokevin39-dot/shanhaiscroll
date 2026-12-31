package shanhaiscroll.sbm;

import com.github.mcmodderanchor.simplebedrockmodel.v2.common.model.baked.BakedGeometryChunk;
import com.github.mcmodderanchor.simplebedrockmodel.v2.common.model.baked.BakedQuadData;
import com.github.mcmodderanchor.simplebedrockmodel.v2.common.model.baked.BakedVertexData;
import tangyuan.api.TangyuanMesh;

/**
 * Lazily converts SimpleBedrockModel v2 BakedGeometryChunk quad/vertex arrays
 * into immutable TangyuanMesh handles cached directly on the chunk.
 */
public final class SbmChunkMesher {
    public static final TangyuanMesh INVALID_SENTINEL = TangyuanMesh.fromTriangles(new float[0]);
    public static final TangyuanMesh EMPTY_SENTINEL = TangyuanMesh.fromTriangles(new float[0]);

    private static volatile int epoch = 1;
    private static int builtEntries;
    private static long builtBytes;

    private SbmChunkMesher() {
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

    public static TangyuanMesh getOrBuildQuads(BakedGeometryChunk chunk) {
        if (chunk == null) return INVALID_SENTINEL;
        CachedSbmChunk cache = (CachedSbmChunk) (Object) chunk;
        int cur = epoch;
        if (cache.shanhaiscroll$getQuadEpoch() == cur) {
            TangyuanMesh cached = cache.shanhaiscroll$getQuadMesh();
            if (cached != null) return cached;
        }
        TangyuanMesh built = buildQuads(chunk);
        cache.shanhaiscroll$setQuadMesh(built, cur);
        if (built != INVALID_SENTINEL && built != EMPTY_SENTINEL) {
            builtEntries++;
            builtBytes += built.estimatedBytes();
        }
        return built;
    }

    public static TangyuanMesh getOrBuildVertices(BakedGeometryChunk chunk) {
        if (chunk == null) return INVALID_SENTINEL;
        CachedSbmChunk cache = (CachedSbmChunk) (Object) chunk;
        int cur = epoch;
        if (cache.shanhaiscroll$getVertexEpoch() == cur) {
            TangyuanMesh cached = cache.shanhaiscroll$getVertexMesh();
            if (cached != null) return cached;
        }
        TangyuanMesh built = buildVertices(chunk);
        cache.shanhaiscroll$setVertexMesh(built, cur);
        if (built != INVALID_SENTINEL && built != EMPTY_SENTINEL) {
            builtEntries++;
            builtBytes += built.estimatedBytes();
        }
        return built;
    }

    private static TangyuanMesh buildQuads(BakedGeometryChunk chunk) {
        BakedQuadData qd = chunk.quads();
        if (qd == null || qd.quadCount() <= 0) {
            return EMPTY_SENTINEL;
        }
        int count = qd.quadCount();
        float[] pos = qd.positions();
        float[] norm = qd.normals();
        float[] uvs = qd.uvs();
        if (pos == null || norm == null || uvs == null
                || pos.length < count * 12
                || norm.length < count * 3
                || uvs.length < count * 8) {
            return INVALID_SENTINEL;
        }
        TangyuanMesh.Builder b = TangyuanMesh.builder(count);
        for (int q = 0; q < count; q++) {
            int pi = q * 12;
            int ni = q * 3;
            int ui = q * 8;
            b.quadUnit(
                    norm[ni], norm[ni + 1], norm[ni + 2],
                    pos[pi], pos[pi + 1], pos[pi + 2], uvs[ui], uvs[ui + 1],
                    pos[pi + 3], pos[pi + 4], pos[pi + 5], uvs[ui + 2], uvs[ui + 3],
                    pos[pi + 6], pos[pi + 7], pos[pi + 8], uvs[ui + 4], uvs[ui + 5],
                    pos[pi + 9], pos[pi + 10], pos[pi + 11], uvs[ui + 6], uvs[ui + 7]
            );
        }
        return b.build();
    }

    private static TangyuanMesh buildVertices(BakedGeometryChunk chunk) {
        BakedVertexData vd = chunk.vertices();
        if (vd == null || vd.vertexCount() <= 0) {
            return EMPTY_SENTINEL;
        }
        int vc = vd.vertexCount();
        if ((vc % 3) != 0) {
            return INVALID_SENTINEL;
        }
        float[] pos = vd.positions();
        float[] norm = vd.normals();
        float[] uvs = vd.uvs();
        if (pos == null || norm == null || uvs == null
                || pos.length < vc * 3
                || norm.length < vc * 3
                || uvs.length < vc * 2) {
            return INVALID_SENTINEL;
        }
        float[] data = new float[vc * 8];
        for (int i = 0; i < vc; i++) {
            int pi = i * 3;
            int ui = i * 2;
            int dst = i * 8;
            float nx = norm[pi];
            float ny = norm[pi + 1];
            float nz = norm[pi + 2];
            float lenSq = nx * nx + ny * ny + nz * nz;
            if (lenSq > 1.0e-12F && Math.abs(lenSq - 1.0F) > 1.0e-3F) {
                float inv = 1.0F / (float) Math.sqrt(lenSq);
                nx *= inv;
                ny *= inv;
                nz *= inv;
            }
            data[dst] = nx;
            data[dst + 1] = ny;
            data[dst + 2] = nz;
            data[dst + 3] = uvs[ui];
            data[dst + 4] = uvs[ui + 1];
            data[dst + 5] = pos[pi];
            data[dst + 6] = pos[pi + 1];
            data[dst + 7] = pos[pi + 2];
        }
        return TangyuanMesh.fromTriangles(data);
    }
}
