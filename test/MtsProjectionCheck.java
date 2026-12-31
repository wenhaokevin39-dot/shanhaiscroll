package shanhaiscroll.mts;

import org.joml.Matrix4f;

public final class MtsProjectionCheck {
    public static void main(String[] args) {
        Matrix4f shadowProj = new Matrix4f().ortho(-64f, 64f, -64f, 64f, 0.1f, 256f);
        Matrix4f mainProj = new Matrix4f().perspective((float) Math.toRadians(70.0), 16f / 9f, 0.05f, 512f);
        Matrix4f worldFallbackProj = new Matrix4f().perspective((float) Math.toRadians(80.0), 16f / 9f, 0.05f, 512f);

        // Shadow pass with worldActive=true must select shadowProj even when mtsProj is non-null.
        assertSame(shadowProj, MtsRenderPipeline.selectProjection(true, true, shadowProj, mainProj),
                "shadow pass should prefer world shadow projection");

        // Shadow pass with null worldProj should still fall back to mtsProj.
        assertSame(mainProj, MtsRenderPipeline.selectProjection(true, true, null, mainProj),
                "shadow pass with null world projection should fall back to mts projection");

        // Main pass should select mtsProj when non-null.
        assertSame(mainProj, MtsRenderPipeline.selectProjection(true, false, worldFallbackProj, mainProj),
                "main pass should prefer mts projection");
        assertSame(mainProj, MtsRenderPipeline.selectProjection(false, false, worldFallbackProj, mainProj),
                "inactive world should still use mts projection");
        assertSame(mainProj, MtsRenderPipeline.selectProjection(false, true, shadowProj, mainProj),
                "inactive world should ignore shadowPass flag");

        // Fallback to worldProj when mtsProj is null and worldActive is true.
        assertSame(worldFallbackProj, MtsRenderPipeline.selectProjection(true, false, worldFallbackProj, null),
                "null mts projection should fall back to world projection when world is active");

        // Returns null when both are null or world is inactive and mtsProj is null.
        assertSame(null, MtsRenderPipeline.selectProjection(true, false, null, null),
                "both null should return null");
        assertSame(null, MtsRenderPipeline.selectProjection(false, false, worldFallbackProj, null),
                "inactive world with null mts projection should return null");

        Object offSentinel = new Object();
        Object otherOverride = new Object();
        assertBool(true, MtsRenderPipeline.isBlendLockedOff(offSentinel, offSentinel, false),
                "OFF with no per-buffer overrides should suppress bright flare blob");
        assertBool(false, MtsRenderPipeline.isBlendLockedOff(offSentinel, offSentinel, true),
                "OFF with per-buffer blend override should keep bright flare");
        assertBool(false, MtsRenderPipeline.isBlendLockedOff(otherOverride, offSentinel, false),
                "non-OFF blend override should keep bright flare");
        assertBool(false, MtsRenderPipeline.isBlendLockedOff(null, offSentinel, false),
                "null blend override should keep bright flare");
        assertBool(false, MtsRenderPipeline.isBlendLockedOff(offSentinel, null, false),
                "missing OFF sentinel should safely return false");

        System.out.println("MtsProjectionCheck PASSED (13 assertions)");
    }

    private static void assertSame(Matrix4f expected, Matrix4f actual, String message) {
        if (expected != actual) {
            throw new AssertionError(message + ": expected=" + expected + ", actual=" + actual);
        }
    }

    private static void assertBool(boolean expected, boolean actual, String message) {
        if (expected != actual) {
            throw new AssertionError(message + ": expected=" + expected + ", actual=" + actual);
        }
    }
}
