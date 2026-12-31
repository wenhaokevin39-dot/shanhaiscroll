package shanhaiscroll.verify;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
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

/**
 * Verifies every mixin declared in shanhaiscroll.mixins.json against actual target jars
 * using ASM tree parsing.
 */
public final class MixinVerifyCheck {
    private static final String MIXIN_ANN = "Lorg/spongepowered/asm/mixin/Mixin;";
    private static final String INJECT_ANN = "Lorg/spongepowered/asm/mixin/injection/Inject;";
    private static final String REDIRECT_ANN = "Lorg/spongepowered/asm/mixin/injection/Redirect;";
    private static final String SHADOW_ANN = "Lorg/spongepowered/asm/mixin/Shadow;";
    private static final String ACCESSOR_ANN = "Lorg/spongepowered/asm/mixin/gen/Accessor;";
    private static final String CALLBACK_INFO = "Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;";
    private static final String CALLBACK_INFO_RET = "Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfoReturnable;";

    private final List<JarFile> jars = new ArrayList<>();
    private final List<String> errors = new ArrayList<>();
    private int mixinsChecked;
    private int targetsChecked;
    private int hooksChecked;

    private MixinVerifyCheck(List<Path> jarPaths) throws IOException {
        for (Path p : jarPaths) {
            if (Files.isRegularFile(p)) {
                jars.add(new JarFile(p.toFile()));
            } else {
                throw new IOException("Missing target jar for mixin verification: " + p);
            }
        }
    }

    private void close() throws IOException {
        for (JarFile jf : jars) jf.close();
    }

    private ClassNode loadClassFromJars(String internalName) throws IOException {
        String entryName = internalName + ".class";
        for (JarFile jf : jars) {
            JarEntry entry = jf.getJarEntry(entryName);
            if (entry != null) {
                try (InputStream is = jf.getInputStream(entry)) {
                    ClassNode cn = new ClassNode();
                    new ClassReader(is).accept(cn, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
                    return cn;
                }
            }
        }
        return null;
    }

    private static ClassNode loadClassFromDir(Path dir, String internalName) throws IOException {
        Path p = dir.resolve(internalName + ".class");
        if (!Files.isRegularFile(p)) return null;
        try (InputStream is = Files.newInputStream(p)) {
            ClassNode cn = new ClassNode();
            new ClassReader(is).accept(cn, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            return cn;
        }
    }

    private static AnnotationNode findAnn(List<AnnotationNode> anns, String desc) {
        if (anns == null) return null;
        for (AnnotationNode an : anns) {
            if (desc.equals(an.desc)) return an;
        }
        return null;
    }

    private static AnnotationNode findAnn(MethodNode mn, String desc) {
        AnnotationNode an = findAnn(mn.invisibleAnnotations, desc);
        return an != null ? an : findAnn(mn.visibleAnnotations, desc);
    }

    private static AnnotationNode findAnn(FieldNode fn, String desc) {
        AnnotationNode an = findAnn(fn.invisibleAnnotations, desc);
        return an != null ? an : findAnn(fn.visibleAnnotations, desc);
    }

    private static AnnotationNode findAnn(ClassNode cn, String desc) {
        AnnotationNode an = findAnn(cn.invisibleAnnotations, desc);
        return an != null ? an : findAnn(cn.visibleAnnotations, desc);
    }

    @SuppressWarnings("unchecked")
    private static <T> T annValue(AnnotationNode an, String key) {
        if (an == null || an.values == null) return null;
        for (int i = 0; i < an.values.size(); i += 2) {
            if (key.equals(an.values.get(i))) return (T) an.values.get(i + 1);
        }
        return null;
    }

    private static List<String> extractStrings(AnnotationNode an, String key) {
        Object val = annValue(an, key);
        if (val == null) return List.of();
        if (val instanceof String s) return List.of(s);
        if (val instanceof List<?> list) {
            List<String> out = new ArrayList<>();
            for (Object o : list) if (o instanceof String s) out.add(s);
            return out;
        }
        return List.of();
    }

    private static List<String> extractTargetClasses(AnnotationNode mixinAnn) {
        List<String> targets = new ArrayList<>();
        Object values = annValue(mixinAnn, "value");
        if (values instanceof List<?> list) {
            for (Object o : list) if (o instanceof Type t) targets.add(t.getInternalName());
        }
        for (String t : extractStrings(mixinAnn, "targets")) targets.add(t.replace('.', '/'));
        return targets;
    }

    private static List<MethodNode> findMethods(ClassNode cn, String spec) {
        List<MethodNode> matched = new ArrayList<>();
        int paren = spec.indexOf('(');
        String name = paren >= 0 ? spec.substring(0, paren) : spec;
        String desc = paren >= 0 ? spec.substring(paren) : null;
        if (cn.methods == null) return matched;
        for (MethodNode mn : cn.methods) {
            if (mn.name.equals(name) && (desc == null || mn.desc.equals(desc))) matched.add(mn);
        }
        return matched;
    }

    private static FieldNode findField(ClassNode cn, String name) {
        if (cn.fields == null) return null;
        for (FieldNode fn : cn.fields) {
            if (fn.name.equals(name)) return fn;
        }
        return null;
    }

    private void verifyMixin(Path classesDir, String fullClassName) throws IOException {
        String internal = fullClassName.replace('.', '/');
        ClassNode mixinNode = loadClassFromDir(classesDir, internal);
        if (mixinNode == null) {
            errors.add("Missing compiled mixin class: " + fullClassName);
            return;
        }
        AnnotationNode mixinAnn = findAnn(mixinNode, MIXIN_ANN);
        if (mixinAnn == null) {
            errors.add("Missing @Mixin annotation on: " + fullClassName);
            return;
        }
        List<String> targetNames = extractTargetClasses(mixinAnn);
        if (targetNames.isEmpty()) {
            errors.add("No @Mixin targets on: " + fullClassName);
            return;
        }
        mixinsChecked++;
        if (fullClassName.endsWith(".BedrockModelMixin")
                || fullClassName.endsWith(".BedrockPartMixin")
                || fullClassName.endsWith(".GeoRendererMixin")
                || fullClassName.endsWith(".SbmBakedGeometryChunkRendererMixin")
                || fullClassName.endsWith(".SbmBakedBedrockModelMixin")
                || fullClassName.endsWith(".TlmSodiumCompatMixin")
                || fullClassName.endsWith(".TlmIGeoRendererMixin")
                || fullClassName.endsWith(".TlmBedrockPartMixin")
                || fullClassName.endsWith(".TlmAbstractBedrockModelMixin")) {
            Integer priority = annValue(mixinAnn, "priority");
            if (priority == null || priority != 500) {
                errors.add(fullClassName + ": expected @Mixin priority = 500, got " + priority);
            }
        }
        List<ClassNode> targetNodes = new ArrayList<>();
        for (String tName : targetNames) {
            ClassNode tn = loadClassFromJars(tName);
            if (tn == null) {
                errors.add(fullClassName + ": target class not found in jars: " + tName);
            } else {
                targetsChecked++;
                targetNodes.add(tn);
            }
        }
        if (targetNodes.isEmpty()) return;

        if (mixinNode.fields != null) {
            for (FieldNode fn : mixinNode.fields) {
                if (findAnn(fn, SHADOW_ANN) != null) {
                    hooksChecked++;
                    for (ClassNode tn : targetNodes) {
                        FieldNode tf = findField(tn, fn.name);
                        if (tf == null) {
                            errors.add(fullClassName + "." + fn.name + ": @Shadow field not found in " + tn.name);
                        } else if (!tf.desc.equals(fn.desc)) {
                            errors.add(fullClassName + "." + fn.name + ": @Shadow field descriptor mismatch (mixin "
                                    + fn.desc + ", target " + tf.desc + ")");
                        }
                    }
                }
            }
        }

        if (mixinNode.methods == null) return;
        for (MethodNode mn : mixinNode.methods) {
            AnnotationNode accessor = findAnn(mn, ACCESSOR_ANN);
            if (accessor != null) {
                String fieldName = annValue(accessor, "value");
                if (fieldName == null || fieldName.isEmpty()) {
                    errors.add(fullClassName + "." + mn.name + ": @Accessor missing explicit field name");
                } else {
                    hooksChecked++;
                    for (ClassNode tn : targetNodes) {
                        FieldNode fn = findField(tn, fieldName);
                        if (fn == null) {
                            errors.add(fullClassName + "." + mn.name + ": @Accessor field '" + fieldName + "' not found in " + tn.name);
                        } else {
                            Type expectedFieldType = Type.getReturnType(mn.desc);
                            if (expectedFieldType.getSort() == Type.VOID) {
                                Type[] args = Type.getArgumentTypes(mn.desc);
                                if (args.length == 1) expectedFieldType = args[0];
                            }
                            if (!expectedFieldType.getDescriptor().equals(fn.desc)) {
                                errors.add(fullClassName + "." + mn.name + ": @Accessor field '" + fieldName
                                        + "' descriptor mismatch (handler " + expectedFieldType.getDescriptor()
                                        + ", target " + fn.desc + ")");
                            }
                        }
                    }
                }
            }
            AnnotationNode redir = findAnn(mn, REDIRECT_ANN);
            if (redir != null) {
                for (String spec : extractStrings(redir, "method")) {
                    hooksChecked++;
                    for (ClassNode tn : targetNodes) {
                        List<MethodNode> matches = findMethods(tn, spec);
                        if (matches.isEmpty()) {
                            errors.add(fullClassName + "." + mn.name + ": @Redirect target method '" + spec + "' not found in " + tn.name);
                        }
                    }
                }
                AnnotationNode atAnn = annValue(redir, "at");
                if (atAnn != null) {
                    String atVal = annValue(atAnn, "value");
                    String invokeTarget = annValue(atAnn, "target");
                    if ("INVOKE".equals(atVal) && invokeTarget != null && invokeTarget.startsWith("L")) {
                        verifyRedirectInvoke(fullClassName, mn, invokeTarget);
                    }
                }
            }
            AnnotationNode an = findAnn(mn, INJECT_ANN);
            if (an == null) continue;
            for (String spec : extractStrings(an, "method")) {
                hooksChecked++;
                for (ClassNode tn : targetNodes) {
                    List<MethodNode> matches = findMethods(tn, spec);
                    if (matches.isEmpty()) {
                        errors.add(fullClassName + "." + mn.name + ": target method '" + spec + "' not found in " + tn.name);
                    } else {
                        for (MethodNode target : matches) {
                            verifyInjectDescriptor(fullClassName, tn.name, mn, target);
                        }
                    }
                }
            }
        }
    }

    private void verifyRedirectInvoke(String mixinName, MethodNode handler, String invokeTarget) throws IOException {
        int semi = invokeTarget.indexOf(';');
        int paren = invokeTarget.indexOf('(');
        if (semi <= 1 || paren <= semi + 1) {
            errors.add(mixinName + "." + handler.name + ": malformed @Redirect target '" + invokeTarget + "'");
            return;
        }
        String owner = invokeTarget.substring(1, semi);
        String name = invokeTarget.substring(semi + 1, paren);
        String desc = invokeTarget.substring(paren);
        ClassNode ownerCn = loadClassFromJars(owner);
        boolean invokedStatic;
        if (ownerCn != null) {
            List<MethodNode> found = findMethods(ownerCn, name + desc);
            ClassNode cur = ownerCn;
            java.util.ArrayDeque<String> queue = new java.util.ArrayDeque<>();
            java.util.HashSet<String> seen = new java.util.HashSet<>();
            seen.add(ownerCn.name);
            while (found.isEmpty()) {
                if (cur.superName != null && seen.add(cur.superName)) {
                    queue.add(cur.superName);
                }
                if (cur.interfaces != null) {
                    for (String itf : cur.interfaces) {
                        if (seen.add(itf)) {
                            queue.add(itf);
                        }
                    }
                }
                if (queue.isEmpty()) break;
                cur = loadClassFromJars(queue.poll());
                if (cur == null) {
                    cur = new ClassNode();
                    continue;
                }
                found = findMethods(cur, name + desc);
            }
            if (found.isEmpty()) {
                errors.add(mixinName + "." + handler.name + ": @Redirect invoke method '" + name + desc + "' not found in " + owner);
                return;
            }
            invokedStatic = (found.get(0).access & Opcodes.ACC_STATIC) != 0;
        } else if (owner.startsWith("java/")) {
            try {
                Class<?> cls = Class.forName(owner.replace('/', '.'), false, MixinVerifyCheck.class.getClassLoader());
                Type[] argTypes = Type.getArgumentTypes(desc);
                Class<?>[] paramClasses = new Class<?>[argTypes.length];
                for (int i = 0; i < argTypes.length; i++) {
                    paramClasses[i] = switch (argTypes[i].getSort()) {
                        case Type.BOOLEAN -> boolean.class;
                        case Type.BYTE -> byte.class;
                        case Type.CHAR -> char.class;
                        case Type.SHORT -> short.class;
                        case Type.INT -> int.class;
                        case Type.LONG -> long.class;
                        case Type.FLOAT -> float.class;
                        case Type.DOUBLE -> double.class;
                        default -> Class.forName(argTypes[i].getClassName(), false, MixinVerifyCheck.class.getClassLoader());
                    };
                }
                java.lang.reflect.Method m = cls.getMethod(name, paramClasses);
                invokedStatic = java.lang.reflect.Modifier.isStatic(m.getModifiers());
                if (!Type.getReturnType(m).equals(Type.getReturnType(desc))) {
                    errors.add(mixinName + "." + handler.name + ": @Redirect JDK return type mismatch on " + owner + "." + name + desc);
                    return;
                }
            } catch (Throwable t) {
                errors.add(mixinName + "." + handler.name + ": @Redirect JDK method lookup failed for " + owner + "." + name + desc + " (" + t + ")");
                return;
            }
        } else {
            errors.add(mixinName + "." + handler.name + ": @Redirect invoke owner not found in jars: " + owner);
            return;
        }
        Type expectedRet = Type.getReturnType(desc);
        Type actualRet = Type.getReturnType(handler.desc);
        if (!expectedRet.equals(actualRet)) {
            errors.add(mixinName + "." + handler.name + ": @Redirect return mismatch (handler "
                    + actualRet.getDescriptor() + ", target " + expectedRet.getDescriptor() + ")");
        }
        Type[] invokedArgs = Type.getArgumentTypes(desc);
        Type[] handlerArgs = Type.getArgumentTypes(handler.desc);
        int expectedLen = invokedArgs.length + (invokedStatic ? 0 : 1);
        if (handlerArgs.length != expectedLen) {
            errors.add(mixinName + "." + handler.name + ": @Redirect arg count mismatch (handler "
                    + handlerArgs.length + ", expected " + expectedLen + ")");
            return;
        }
        int offset = 0;
        if (!invokedStatic) {
            String recvDesc = "L" + owner + ";";
            if (!recvDesc.equals(handlerArgs[0].getDescriptor())) {
                errors.add(mixinName + "." + handler.name + ": @Redirect receiver mismatch (handler "
                        + handlerArgs[0].getDescriptor() + ", expected " + recvDesc + ")");
            }
            offset = 1;
        }
        for (int i = 0; i < invokedArgs.length; i++) {
            if (!invokedArgs[i].getDescriptor().equals(handlerArgs[i + offset].getDescriptor())) {
                errors.add(mixinName + "." + handler.name + ": @Redirect arg[" + i + "] mismatch (handler "
                        + handlerArgs[i + offset].getDescriptor() + ", expected " + invokedArgs[i].getDescriptor() + ")");
            }
        }
    }

    private void verifyInjectDescriptor(String mixinName, String targetClassName, MethodNode handler, MethodNode target) {
        String loc = mixinName + "." + handler.name + handler.desc + " -> " + targetClassName + "." + target.name + target.desc;
        Type handlerRet = Type.getReturnType(handler.desc);
        if (handlerRet.getSort() != Type.VOID) {
            errors.add(loc + ": @Inject handler must return void, got " + handlerRet.getDescriptor());
        }
        boolean targetStatic = (target.access & Opcodes.ACC_STATIC) != 0;
        boolean handlerStatic = (handler.access & Opcodes.ACC_STATIC) != 0;
        if (targetStatic != handlerStatic) {
            errors.add(loc + ": static mismatch (target static=" + targetStatic + ", handler static=" + handlerStatic + ")");
        }
        Type[] handlerArgs = Type.getArgumentTypes(handler.desc);
        Type[] targetArgs = Type.getArgumentTypes(target.desc);
        Type targetRet = Type.getReturnType(target.desc);
        String expectedCb = (targetRet.getSort() == Type.VOID) ? CALLBACK_INFO : CALLBACK_INFO_RET;
        if (handlerArgs.length == 0 || !expectedCb.equals(handlerArgs[handlerArgs.length - 1].getDescriptor())) {
            errors.add(loc + ": invalid or missing trailing callback (expected " + expectedCb + ")");
            return;
        }
        int prefixCount = handlerArgs.length - 1;
        if (prefixCount > 0) {
            if (prefixCount != targetArgs.length) {
                errors.add(loc + ": parameter count mismatch before callback");
            } else {
                for (int i = 0; i < prefixCount; i++) {
                    String hDesc = handlerArgs[i].getDescriptor();
                    String tDesc = targetArgs[i].getDescriptor();
                    if (!hDesc.equals(tDesc)) {
                        errors.add(loc + ": param[" + i + "] mismatch (handler " + hDesc + ", target " + tDesc + ")");
                    }
                }
            }
        }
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

    public static void main(String[] args) throws Exception {
        if (args.length < 3) {
            throw new IllegalArgumentException("Usage: MixinVerifyCheck <mixins.json> <classesDir> <jar...>");
        }
        Path jsonPath = Path.of(args[0]);
        Path classesDir = Path.of(args[1]);
        List<Path> jarPaths = new ArrayList<>();
        for (int i = 2; i < args.length; i++) jarPaths.add(Path.of(args[i]));

        List<String> mixins = parseMixinNames(jsonPath);
        MixinVerifyCheck verifier = new MixinVerifyCheck(jarPaths);
        try {
            for (String m : mixins) verifier.verifyMixin(classesDir, m);
        } finally {
            verifier.close();
        }
        if (!verifier.errors.isEmpty()) {
            for (String e : verifier.errors) System.err.println("MIXIN VERIFY ERROR: " + e);
            throw new AssertionError("Mixin verification failed with " + verifier.errors.size() + " error(s)");
        }
        if (verifier.hooksChecked == 0) {
            throw new AssertionError("Mixin verification found 0 hooks to check!");
        }
        System.out.println("MixinVerifyCheck: " + verifier.mixinsChecked + " mixins, "
                + verifier.targetsChecked + " target classes, "
                + verifier.hooksChecked + " hooks/shadows/accessors/redirects verified");
    }
}
