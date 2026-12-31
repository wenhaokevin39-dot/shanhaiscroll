package shanhaiscroll.sbm;

import com.github.mcmodderanchor.simplebedrockmodel.v2.common.model.baked.BakedBedrockModel;
import com.github.mcmodderanchor.simplebedrockmodel.v2.common.model.baked.BakedBoneDefinition;
import com.github.mcmodderanchor.simplebedrockmodel.v2.common.model.baked.BakedGeometryChunk;
import com.github.mcmodderanchor.simplebedrockmodel.v2.common.model.baked.BakedQuadData;
import com.github.mcmodderanchor.simplebedrockmodel.v2.common.model.baked.BakedVertexData;
import tangyuan.api.TangyuanRiggedMesh;

/**
 * Merges an entire SimpleBedrockModel v2 BakedBedrockModel into a single
 * TangyuanRiggedMesh with bone palette slots: 0 = rootChunk, b + 1 = chunkByBone[b].
 */
public final class SbmRiggedMesher {
    public static final TangyuanRiggedMesh INVALID_SENTINEL = TangyuanRiggedMesh.builder(1, 1).build();
    public static final TangyuanRiggedMesh EMPTY_SENTINEL = TangyuanRiggedMesh.builder(1, 1).build();

    private static volatile int epoch = 1;
    private static int builtEntries;
    private static long builtBytes;

    private SbmRiggedMesher() {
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

    public static TangyuanRiggedMesh getOrBuildRiggedQuads(
            BakedBedrockModel model,
            BakedBoneDefinition[] bones,
            BakedGeometryChunk[] chunkByBone,
            BakedGeometryChunk rootChunk
    ) {
        CachedSbmModel cache = (CachedSbmModel) (Object) model;
        int cur = epoch;
        if (cache.shanhaiscroll$getRiggedQuadEpoch() == cur) {
            TangyuanRiggedMesh cached = cache.shanhaiscroll$getRiggedQuadMesh();
            if (cached != null) return cached;
        }
        TangyuanRiggedMesh built = buildQuads(bones, chunkByBone, rootChunk);
        cache.shanhaiscroll$setRiggedQuadMesh(built, cur);
        if (built != INVALID_SENTINEL && built != EMPTY_SENTINEL) {
            builtEntries++;
            builtBytes += built.estimatedBytes();
        }
        return built;
    }

    public static TangyuanRiggedMesh getOrBuildRiggedVertices(
            BakedBedrockModel model,
            BakedBoneDefinition[] bones,
            BakedGeometryChunk[] chunkByBone,
            BakedGeometryChunk rootChunk
    ) {
        CachedSbmModel cache = (CachedSbmModel) (Object) model;
        int cur = epoch;
        if (cache.shanhaiscroll$getRiggedVertexEpoch() == cur) {
            TangyuanRiggedMesh cached = cache.shanhaiscroll$getRiggedVertexMesh();
            if (cached != null) return cached;
        }
        TangyuanRiggedMesh built = buildVertices(bones, chunkByBone, rootChunk);
        cache.shanhaiscroll$setRiggedVertexMesh(built, cur);
        if (built != INVALID_SENTINEL && built != EMPTY_SENTINEL) {
            builtEntries++;
            builtBytes += built.estimatedBytes();
        }
        return built;
    }

    private static int validateQuadChunk(BakedGeometryChunk chunk) {
        if (chunk == null) return 0;
        BakedQuadData qd = chunk.quads();
        if (qd == null || qd.quadCount() <= 0) return 0;
        int count = qd.quadCount();
        float[] pos = qd.positions();
        float[] norm = qd.normals();
        float[] uvs = qd.uvs();
        if (pos == null || norm == null || uvs == null
                || pos.length < count * 12
                || norm.length < count * 3
                || uvs.length < count * 8) {
            return -1;
        }
        return count;
    }

    private static void emitQuadChunk(TangyuanRiggedMesh.Builder b, int boneId, BakedGeometryChunk chunk) {
        if (chunk == null) return;
        BakedQuadData qd = chunk.quads();
        if (qd == null || qd.quadCount() <= 0) return;
        int count = qd.quadCount();
        float[] pos = qd.positions();
        float[] norm = qd.normals();
        float[] uvs = qd.uvs();
        for (int q = 0; q < count; q++) {
            int pi = q * 12;
            int ni = q * 3;
            int ui = q * 8;
            b.quadUnit(
                    boneId,
                    norm[ni], norm[ni + 1], norm[ni + 2],
                    pos[pi], pos[pi + 1], pos[pi + 2], uvs[ui], uvs[ui + 1],
                    pos[pi + 3], pos[pi + 4], pos[pi + 5], uvs[ui + 2], uvs[ui + 3],
                    pos[pi + 6], pos[pi + 7], pos[pi + 8], uvs[ui + 4], uvs[ui + 5],
                    pos[pi + 9], pos[pi + 10], pos[pi + 11], uvs[ui + 6], uvs[ui + 7]
            );
        }
    }

    private static TangyuanRiggedMesh buildQuads(
            BakedBoneDefinition[] bones,
            BakedGeometryChunk[] chunkByBone,
            BakedGeometryChunk rootChunk
    ) {
        int boneCount = (bones == null) ? 0 : bones.length;
        int totalQuads = 0;
        int rootCount = validateQuadChunk(rootChunk);
        if (rootCount < 0) return INVALID_SENTINEL;
        totalQuads += rootCount;

        if (chunkByBone != null) {
            int n = Math.min(chunkByBone.length, boneCount);
            for (int i = 0; i < n; i++) {
                int c = validateQuadChunk(chunkByBone[i]);
                if (c < 0) return INVALID_SENTINEL;
                totalQuads += c;
            }
        }
        if (totalQuads == 0) return EMPTY_SENTINEL;

        TangyuanRiggedMesh.Builder b = TangyuanRiggedMesh.builder(totalQuads, boneCount + 1);
        emitQuadChunk(b, 0, rootChunk);
        if (chunkByBone != null) {
            int n = Math.min(chunkByBone.length, boneCount);
            for (int i = 0; i < n; i++) {
                emitQuadChunk(b, i + 1, chunkByBone[i]);
            }
        }
        return b.build();
    }

    private static int validateVertexChunk(BakedGeometryChunk chunk) {
        if (chunk == null) return 0;
        BakedVertexData vd = chunk.vertices();
        if (vd == null || vd.vertexCount() <= 0) return 0;
        int vc = vd.vertexCount();
        if ((vc % 3) != 0) return -1;
        float[] pos = vd.positions();
        float[] norm = vd.normals();
        float[] uvs = vd.uvs();
        if (pos == null || norm == null || uvs == null
                || pos.length < vc * 3
                || norm.length < vc * 3
                || uvs.length < vc * 2) {
            return -1;
        }
        return vc;
    }

    private static void emitVertexChunk(TangyuanRiggedMesh.Builder b, int boneId, BakedGeometryChunk chunk) {
        if (chunk == null) return;
        BakedVertexData vd = chunk.vertices();
        if (vd == null || vd.vertexCount() <= 0) return;
        int vc = vd.vertexCount();
        float[] pos = vd.positions();
        float[] norm = vd.normals();
        float[] uvs = vd.uvs();
        for (int i = 0; i < vc; i += 3) {
            int p0 = i * 3, p1 = p0 + 3, p2 = p0 + 6;
            int u0 = i * 2, u1 = u0 + 2, u2 = u0 + 4;

            float nx0 = norm[p0], ny0 = norm[p0 + 1], nz0 = norm[p0 + 2];
            float l0 = nx0 * nx0 + ny0 * ny0 + nz0 * nz0;
            if (l0 > 1.0e-12F && Math.abs(l0 - 1.0F) > 1.0e-3F) {
                float inv = 1.0F / (float) Math.sqrt(l0);
                nx0 *= inv; ny0 *= inv; nz0 *= inv;
            }
            float nx1 = norm[p1], ny1 = norm[p1 + 1], nz1 = norm[p1 + 2];
            float l1 = nx1 * nx1 + ny1 * ny1 + nz1 * nz1;
            if (l1 > 1.0e-12F && Math.abs(l1 - 1.0F) > 1.0e-3F) {
                float inv = 1.0F / (float) Math.sqrt(l1);
                nx1 *= inv; ny1 *= inv; nz1 *= inv;
            }
            float nx2 = norm[p2], ny2 = norm[p2 + 1], nz2 = norm[p2 + 2];
            float l2 = nx2 * nx2 + ny2 * ny2 + nz2 * nz2;
            if (l2 > 1.0e-12F && Math.abs(l2 - 1.0F) > 1.0e-3F) {
                float inv = 1.0F / (float) Math.sqrt(l2);
                nx2 *= inv; ny2 *= inv; nz2 *= inv;
            }
            b.triangleUnit(
                    boneId,
                    nx0, ny0, nz0, uvs[u0], uvs[u0 + 1], pos[p0], pos[p0 + 1], pos[p0 + 2],
                    nx1, ny1, nz1, uvs[u1], uvs[u1 + 1], pos[p1], pos[p1 + 1], pos[p1 + 2],
                    nx2, ny2, nz2, uvs[u2], uvs[u2 + 1], pos[p2], pos[p2 + 1], pos[p2 + 2]
            );
        }
    }

    private static TangyuanRiggedMesh buildVertices(
            BakedBoneDefinition[] bones,
            BakedGeometryChunk[] chunkByBone,
            BakedGeometryChunk rootChunk
    ) {
        int boneCount = (bones == null) ? 0 : bones.length;
        int totalVerts = 0;
        int rootVerts = validateVertexChunk(rootChunk);
        if (rootVerts < 0) return INVALID_SENTINEL;
        totalVerts += rootVerts;

        if (chunkByBone != null) {
            int n = Math.min(chunkByBone.length, boneCount);
            for (int i = 0; i < n; i++) {
                int c = validateVertexChunk(chunkByBone[i]);
                if (c < 0) return INVALID_SENTINEL;
                totalVerts += c;
            }
        }
        if (totalVerts == 0) return EMPTY_SENTINEL;

        TangyuanRiggedMesh.Builder b = TangyuanRiggedMesh.builder(Math.max(1, totalVerts / 6), boneCount + 1);
        emitVertexChunk(b, 0, rootChunk);
        if (chunkByBone != null) {
            int n = Math.min(chunkByBone.length, boneCount);
            for (int i = 0; i < n; i++) {
                emitVertexChunk(b, i + 1, chunkByBone[i]);
            }
        }
        return b.build();
    }
}
