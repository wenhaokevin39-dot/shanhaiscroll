package shanhaiscroll.verify;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.MethodNode;
import shanhaiscroll.AdapterCircuitBreaker;
import shanhaiscroll.mixin.MixinGuardConfig;
import shanhaiscroll.mixin.MixinPreflight;
import shanhaiscroll.mixin.ShanhaiMixinPlugin;

/**
 * Comprehensive unit & real-mixin test suite for ShanhaiScroll 0.18.0 safeguards:
 *  1. MixinGuardConfig pre-launch config tree precedence & parsing
 *  2. MixinPreflight zero-classload ASM signature verification (all 78 real mixins + synthetic cases)
 *  3. AdapterCircuitBreaker per-type isolation, dedup, threshold escalation, null-key & clear
 */
public final class MixinPreflightCheck {
    private static final String MIXIN_ANN = "Lorg/spongepowered/asm/mixin/Mixin;";
    private static final String INJECT_ANN = "Lorg/spongepowered/asm/mixin/injection/Inject;";
    private static final String ACCESSOR_ANN = "Lorg/spongepowered/asm/mixin/gen/Accessor;";
    private static final String SHADOW_ANN = "Lorg/spongepowered/asm/mixin/Shadow;";

    private static void check(boolean cond, String msg) {
        if (!cond) {
            throw new AssertionError("FAIL: " + msg);
        }
    }

    private static void testGuardConfig() {
        MixinGuardConfig def = MixinGuardConfig.parse("");
        check(def.isGlobalEnabled(), "default global enabled");
        check(def.isPreflightEnabled(), "default preflight enabled");
        check(def.isEnabled("hud", "HudJourneyMapMiniMapMixin"), "default leaf enabled");

        String raw = """
                # Comment line
                ! Another comment

                mixin.enabled=false
                mixin.preflight=false
                mixin.tlm=true
                mixin.tlm.TlmGeoMeshMixin=false
                """;
        MixinGuardConfig cfg = MixinGuardConfig.parse(raw);
        check(!cfg.isGlobalEnabled(), "global kill switch");
        check(!cfg.isPreflightEnabled(), "preflight disabled");
        check(!cfg.isEnabled("mts", "InterfaceRenderMixin"), "inherits global=false");
        check(cfg.isEnabled("tlm", "TlmBedrockPartMixin"), "group=true overrides global=false");
        check(!cfg.isEnabled("tlm", "TlmGeoMeshMixin"), "leaf=false overrides group=true");

        MixinGuardConfig leafReenable = MixinGuardConfig.parse("""
                mixin.hud=false
                mixin.hud.HudJourneyMapMiniMapMixin=true
                """);
        check(!leafReenable.isEnabled("hud", "HudGuiClockEventMixin"), "hud group disabled");
        check(leafReenable.isEnabled("hud", "HudJourneyMapMiniMapMixin"), "leaf=true re-enables inside disabled group");
        check(leafReenable.isEnabled("mts", "InterfaceRenderMixin"), "other group stays default true");
        check(leafReenable.isPreflightEnabled(), "preflight stays default true");

        System.out.println("MixinGuardConfig tests PASSED");
    }

    private static void testCircuitBreaker() {
        AdapterCircuitBreaker cb = new AdapterCircuitBreaker("test", 8);
        RuntimeException err = new RuntimeException("boom");

        // 1. Healthy fast-path
        check(!cb.isBypassed(String.class), "healthy key not bypassed");
        check(!cb.isBypassed(null), "null key not bypassed");
        check(cb.bypassedCount() == 0, "initial bypassedCount == 0");

        // 2. Single offending key bypasses ONLY that key and does NOT trip global latch
        boolean trip = cb.recordFailure("modelA", err);
        check(!trip, "single failure must not trip latch");
        check(cb.isBypassed("modelA"), "modelA bypassed");
        check(!cb.isBypassed("modelB"), "modelB unaffected");
        check(cb.bypassedCount() == 1, "bypassedCount == 1");

        // 3. Repeated errors on same key do NOT increase bypassedCount
        boolean tripRepeat = cb.recordFailure("modelA", err);
        check(!tripRepeat, "repeated failure on same key must not trip latch");
        check(cb.bypassedCount() == 1, "bypassedCount still 1 after repeat");

        // 4. Reaching maxDistinctFailures (8) trips global latch
        for (int i = 2; i <= 7; i++) {
            check(!cb.recordFailure("model" + i, err), "failure " + i + "/8 must not trip");
        }
        check(cb.bypassedCount() == 7, "bypassedCount == 7");
        check(cb.recordFailure("model8", err), "8th distinct failure must trip latch");
        check(cb.bypassedCount() == 8, "bypassedCount == 8");

        // 5. null key immediately trips latch
        AdapterCircuitBreaker cbNull = new AdapterCircuitBreaker("testNull", 8);
        check(cbNull.recordFailure(null, err), "null key must immediately trip latch");
        check(cbNull.bypassedCount() == 0, "null key does not pollute bypassed set");

        // 6. clear() resets back to healthy
        cb.clear();
        check(cb.bypassedCount() == 0, "clear resets count");
        check(!cb.isBypassed("modelA"), "clear resets bypassed keys");
        check(!cb.recordFailure("modelA", err), "post-clear single failure does not trip");

        System.out.println("AdapterCircuitBreaker tests PASSED");
    }

    private static ClassNode newClass(String name, String superName) {
        ClassNode cn = new ClassNode();
        cn.version = Opcodes.V17;
        cn.access = Opcodes.ACC_PUBLIC;
        cn.name = name;
        cn.superName = superName;
        cn.interfaces = new ArrayList<>();
        cn.methods = new ArrayList<>();
        cn.fields = new ArrayList<>();
        return cn;
    }

    private static AnnotationNode ann(String desc, Object... kv) {
        AnnotationNode an = new AnnotationNode(desc);
        an.values = new ArrayList<>();
        for (Object o : kv) {
            an.values.add(o);
        }
        return an;
    }

    private static void testSyntheticPreflight() {
        Map<String, ClassNode> map = new HashMap<>();
        MixinPreflight.NodeProvider provider = name -> map.get(name.replace('.', '/'));

        // Base + derived hierarchy
        ClassNode base = newClass("test/Base", "java/lang/Object");
        base.fields.add(new FieldNode(Opcodes.ACC_PROTECTED, "inheritedField", "I", null, null));
        base.methods.add(new MethodNode(Opcodes.ACC_PUBLIC, "inheritedMethod", "(I)V", null, null));
        map.put(base.name, base);

        ClassNode target = newClass("test/Target", "test/Base");
        target.methods.add(new MethodNode(Opcodes.ACC_PUBLIC, "renamedHook", "()V", null, null));
        target.fields.add(new FieldNode(Opcodes.ACC_PRIVATE, "existingField", "F", null, null));
        map.put(target.name, target);

        // Case 2: Renamed @Inject method -> non-null skip reason
        ClassNode renamedInjectMixin = newClass("test/RenamedInjectMixin", "java/lang/Object");
        MethodNode mInject = new MethodNode(Opcodes.ACC_PRIVATE, "onOldHook", "()V", null, null);
        mInject.invisibleAnnotations = List.of(ann(INJECT_ANN, "method", List.of("oldHook()V")));
        renamedInjectMixin.methods.add(mInject);
        map.put(renamedInjectMixin.name, renamedInjectMixin);
        String reasonRenamed = MixinPreflight.check("test.Target", "test.RenamedInjectMixin", provider);
        check(reasonRenamed != null && reasonRenamed.contains("oldHook"), "renamed @Inject must skip, got: " + reasonRenamed);

        // Case 3: Missing require=0 hook -> null (allowed)
        ClassNode optInjectMixin = newClass("test/OptInjectMixin", "java/lang/Object");
        MethodNode mOpt = new MethodNode(Opcodes.ACC_PRIVATE, "onOptional", "()V", null, null);
        mOpt.invisibleAnnotations = List.of(ann(INJECT_ANN, "method", List.of("missingOptional()V"), "require", Integer.valueOf(0)));
        optInjectMixin.methods.add(mOpt);
        map.put(optInjectMixin.name, optInjectMixin);
        String reasonOpt = MixinPreflight.check("test.Target", "test.OptInjectMixin", provider);
        check(reasonOpt == null, "require=0 missing hook must be allowed, got: " + reasonOpt);

        // Case 4: Missing @Accessor field -> non-null skip reason
        ClassNode badAccessorMixin = newClass("test/BadAccessorMixin", "java/lang/Object");
        MethodNode mAcc = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT, "shanhaiscroll$getMissing", "()I", null, null);
        mAcc.invisibleAnnotations = List.of(ann(ACCESSOR_ANN, "value", "noSuchField"));
        badAccessorMixin.methods.add(mAcc);
        map.put(badAccessorMixin.name, badAccessorMixin);
        String reasonAcc = MixinPreflight.check("test.Target", "test.BadAccessorMixin", provider);
        check(reasonAcc != null && reasonAcc.contains("noSuchField"), "missing @Accessor field must skip, got: " + reasonAcc);

        // Case 5: Inherited @Shadow field & method on superclass -> null (allowed)
        ClassNode shadowMixin = newClass("test/ShadowMixin", "java/lang/Object");
        FieldNode fShadow = new FieldNode(Opcodes.ACC_PROTECTED, "inheritedField", "I", null, null);
        fShadow.invisibleAnnotations = List.of(ann(SHADOW_ANN));
        shadowMixin.fields.add(fShadow);
        MethodNode mShadow = new MethodNode(Opcodes.ACC_PUBLIC, "inheritedMethod", "(I)V", null, null);
        mShadow.invisibleAnnotations = List.of(ann(SHADOW_ANN));
        shadowMixin.methods.add(mShadow);
        map.put(shadowMixin.name, shadowMixin);
        String reasonShadow = MixinPreflight.check("test.Target", "test.ShadowMixin", provider);
        check(reasonShadow == null, "inherited @Shadow field/method must pass, got: " + reasonShadow);

        // Case 6: Missing target class -> non-null skip reason
        String reasonMissing = MixinPreflight.check("test.DoesNotExist", "test.ShadowMixin", provider);
        check(reasonMissing != null && reasonMissing.contains("missing"), "missing target class must skip, got: " + reasonMissing);

        System.out.println("MixinPreflight synthetic tests PASSED");
    }

    private static List<String> parseMixinNames(Path jsonPath) throws IOException {
        String raw = Files.readString(jsonPath, StandardCharsets.UTF_8);
        Matcher pkgM = Pattern.compile("\"package\"\\s*:\\s*\"([^\"]+)\"").matcher(raw);
        if (!pkgM.find()) throw new IOException("No package in " + jsonPath);
        String pkg = pkgM.group(1);
        List<String> out = new ArrayList<>();
        for (String key : new String[]{"mixins", "client"}) {
            Matcher arrM = Pattern.compile("\"" + key + "\"\\s*:\\s*\\[([^]]*)]").matcher(raw);
            if (!arrM.find()) continue;
            Matcher itemM = Pattern.compile("\"([^\"]+)\"").matcher(arrM.group(1));
            while (itemM.find()) out.add(pkg + "." + itemM.group(1));
        }
        return out;
    }

    private static AnnotationNode findAnn(ClassNode cn, String desc) {
        if (cn.invisibleAnnotations != null) {
            for (AnnotationNode an : cn.invisibleAnnotations) {
                if (desc.equals(an.desc)) return an;
            }
        }
        if (cn.visibleAnnotations != null) {
            for (AnnotationNode an : cn.visibleAnnotations) {
                if (desc.equals(an.desc)) return an;
            }
        }
        return null;
    }

    private static List<String> extractTargets(AnnotationNode mixinAnn) {
        List<String> out = new ArrayList<>();
        if (mixinAnn == null || mixinAnn.values == null) return out;
        for (int i = 0; i < mixinAnn.values.size(); i += 2) {
            String k = (String) mixinAnn.values.get(i);
            Object v = mixinAnn.values.get(i + 1);
            if ("value".equals(k) && v instanceof List<?> list) {
                for (Object o : list) {
                    if (o instanceof Type t) out.add(t.getInternalName());
                }
            } else if ("targets".equals(k) && v instanceof List<?> list) {
                for (Object o : list) {
                    if (o instanceof String s) out.add(s.replace('.', '/'));
                }
            }
        }
        return out;
    }

    private static void testRealMixins(Path jsonPath, Path classesDir, List<Path> jarPaths) throws IOException {
        List<JarFile> jars = new ArrayList<>();
        Map<String, ClassNode> cache = new HashMap<>();
        ClassNode missing = new ClassNode();
        try {
            for (Path p : jarPaths) {
                if (!Files.isRegularFile(p)) {
                    throw new IOException("Missing target jar: " + p);
                }
                jars.add(new JarFile(p.toFile()));
            }
            MixinPreflight.NodeProvider provider = className -> {
                String internal = className.replace('.', '/');
                ClassNode cached = cache.get(internal);
                if (cached != null) return cached == missing ? null : cached;

                ClassNode loaded = null;
                Path cf = classesDir.resolve(internal + ".class");
                if (Files.isRegularFile(cf)) {
                    try (InputStream is = Files.newInputStream(cf)) {
                        ClassNode cn = new ClassNode();
                        new ClassReader(is).accept(cn, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
                        loaded = cn;
                    }
                } else {
                    String entryName = internal + ".class";
                    for (JarFile jf : jars) {
                        JarEntry je = jf.getJarEntry(entryName);
                        if (je != null) {
                            try (InputStream is = jf.getInputStream(je)) {
                                ClassNode cn = new ClassNode();
                                new ClassReader(is).accept(cn, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
                                loaded = cn;
                                break;
                            }
                        }
                    }
                }
                cache.put(internal, loaded != null ? loaded : missing);
                return loaded;
            };

            List<String> mixins = parseMixinNames(jsonPath);
            int checkedMixins = 0;
            int checkedPairs = 0;
            List<String> failures = new ArrayList<>();
            for (String m : mixins) {
                ClassNode mn = provider.get(m);
                check(mn != null, "compiled mixin missing: " + m);
                List<String> targets = extractTargets(findAnn(mn, MIXIN_ANN));
                check(!targets.isEmpty(), "no @Mixin targets on " + m);
                checkedMixins++;
                String simpleName = m.substring(m.lastIndexOf('.') + 1);
                String group = ShanhaiMixinPlugin.groupFor(simpleName);
                check(!"unknown".equals(group), "ungrouped mixin in ShanhaiMixinPlugin: " + simpleName);
                for (String t : targets) {
                    checkedPairs++;
                    String err = MixinPreflight.check(t, m, provider);
                    if (err != null) {
                        failures.add(m + " -> " + t + ": " + err);
                    }
                }
            }
            if (!failures.isEmpty()) {
                for (String f : failures) {
                    System.err.println("PREFLIGHT FALSE POSITIVE: " + f);
                }
                throw new AssertionError("Real mixin preflight failed: " + failures.size() + " failure(s)");
            }
            check(checkedMixins > 0, "expected >0 real mixins");
            System.out.println("MixinPreflight real mixins PASSED: " + checkedMixins + "/" + mixins.size()
                    + " mixins (" + checkedPairs + " target pairs, 0 false positives)");
        } finally {
            for (JarFile jf : jars) jf.close();
        }
    }

    public static void main(String[] args) throws Exception {
        if (args.length < 3) {
            throw new IllegalArgumentException("Usage: MixinPreflightCheck <mixins.json> <classesDir> <jar...>");
        }
        testGuardConfig();
        testCircuitBreaker();
        testSyntheticPreflight();
        List<Path> jars = new ArrayList<>();
        for (int i = 2; i < args.length; i++) {
            jars.add(Path.of(args[i]));
        }
        testRealMixins(Path.of(args[0]), Path.of(args[1]), jars);
    }
}
