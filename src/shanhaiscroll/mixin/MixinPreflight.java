package shanhaiscroll.mixin;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Zero-classload ASM signature preflight verifier.
 * Inspects mixin target declarations and target class hierarchy bytecode without
 * loading any target mod class into the JVM.
 */
public final class MixinPreflight {
    private static final int MAX_HIERARCHY_CLASSES = 32;

    private static final String[] HOOK_ANNS = {
            "Lorg/spongepowered/asm/mixin/injection/Inject;",
            "Lorg/spongepowered/asm/mixin/injection/Redirect;",
            "Lorg/spongepowered/asm/mixin/injection/ModifyArg;",
            "Lorg/spongepowered/asm/mixin/injection/ModifyArgs;",
            "Lorg/spongepowered/asm/mixin/injection/ModifyVariable;"
    };
    private static final String ACCESSOR_ANN = "Lorg/spongepowered/asm/mixin/gen/Accessor;";
    private static final String INVOKER_ANN = "Lorg/spongepowered/asm/mixin/gen/Invoker;";
    private static final String SHADOW_ANN = "Lorg/spongepowered/asm/mixin/Shadow;";

    @FunctionalInterface
    public interface NodeProvider {
        ClassNode get(String className) throws IOException;
    }

    private MixinPreflight() {
    }

    /**
     * Returns {@code null} when the mixin passes preflight (apply mixin),
     * or a concise failure reason string when a required target class, method,
     * or field is verified missing (Fail-Open: skip mixin).
     */
    public static String check(String targetClassName, String mixinClassName, NodeProvider provider) {
        if (targetClassName == null || mixinClassName == null || provider == null) {
            return null;
        }
        try {
            ClassNode targetNode;
            try {
                targetNode = provider.get(targetClassName);
            } catch (IOException e) {
                return "target class missing: " + targetClassName;
            }
            if (targetNode == null) {
                return "target class missing: " + targetClassName;
            }

            ClassNode mixinNode;
            try {
                mixinNode = provider.get(mixinClassName);
            } catch (IOException e) {
                return null;
            }
            if (mixinNode == null) {
                return null;
            }

            Set<String> methodNames = new HashSet<>();
            Set<String> methodFull = new HashSet<>();
            Set<String> fieldNames = new HashSet<>();
            collectHierarchy(targetNode, provider, methodNames, methodFull, fieldNames);

            if (mixinNode.methods != null) {
                for (MethodNode mn : mixinNode.methods) {
                    String hookErr = checkHookAnnotations(mn, targetClassName, methodNames, methodFull);
                    if (hookErr != null) {
                        return hookErr;
                    }

                    AnnotationNode accessor = findAnn(mn, ACCESSOR_ANN);
                    if (accessor != null) {
                        String fieldName = resolveAccessorField(accessor, mn.name);
                        if (fieldName != null && !fieldNames.contains(fieldName)) {
                            return "missing @Accessor field " + fieldName + " on " + targetClassName;
                        }
                    }

                    AnnotationNode invoker = findAnn(mn, INVOKER_ANN);
                    if (invoker != null) {
                        String methodName = resolveInvokerMethod(invoker, mn.name);
                        if (methodName != null && !methodNames.contains(methodName)) {
                            return "missing @Invoker method " + methodName + " on " + targetClassName;
                        }
                    }

                    if (findAnn(mn, SHADOW_ANN) != null
                            && !mn.name.contains("$")
                            && !"<init>".equals(mn.name)
                            && !"<clinit>".equals(mn.name)) {
                        String key = mn.name + mn.desc;
                        if (!methodFull.contains(key)) {
                            return "missing @Shadow method " + key + " on " + targetClassName;
                        }
                    }
                }
            }

            if (mixinNode.fields != null) {
                for (FieldNode fn : mixinNode.fields) {
                    if (findAnn(fn, SHADOW_ANN) != null && !fn.name.contains("$")) {
                        if (!fieldNames.contains(fn.name)) {
                            return "missing @Shadow field " + fn.name + " on " + targetClassName;
                        }
                    }
                }
            }

            return null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static void collectHierarchy(
            ClassNode root,
            NodeProvider provider,
            Set<String> methodNames,
            Set<String> methodFull,
            Set<String> fieldNames
    ) {
        Set<String> visited = new HashSet<>();
        Deque<ClassNode> queue = new ArrayDeque<>();
        visited.add(normalizeInternal(root.name));
        queue.add(root);

        int count = 0;
        while (!queue.isEmpty() && count < MAX_HIERARCHY_CLASSES) {
            ClassNode cn = queue.poll();
            count++;

            if (cn.methods != null) {
                for (MethodNode mn : cn.methods) {
                    methodNames.add(mn.name);
                    methodFull.add(mn.name + mn.desc);
                }
            }
            if (cn.fields != null) {
                for (FieldNode fn : cn.fields) {
                    fieldNames.add(fn.name);
                }
            }

            if (cn.superName != null) {
                enqueueIfUnvisited(cn.superName, visited, queue, provider);
            }
            if (cn.interfaces != null) {
                for (String itf : cn.interfaces) {
                    if (itf != null) {
                        enqueueIfUnvisited(itf, visited, queue, provider);
                    }
                }
            }
        }
    }

    private static void enqueueIfUnvisited(
            String internalName,
            Set<String> visited,
            Deque<ClassNode> queue,
            NodeProvider provider
    ) {
        String key = normalizeInternal(internalName);
        if (!visited.add(key)) {
            return;
        }
        try {
            ClassNode next = provider.get(key);
            if (next != null) {
                queue.add(next);
            }
        } catch (IOException ignored) {
        }
    }

    private static String checkHookAnnotations(
            MethodNode mn,
            String targetClassName,
            Set<String> methodNames,
            Set<String> methodFull
    ) {
        for (String annDesc : HOOK_ANNS) {
            AnnotationNode an = findAnn(mn, annDesc);
            if (an == null) {
                continue;
            }
            Object req = annValue(an, "require");
            if (req instanceof Integer i && i == 0) {
                continue;
            }
            for (String rawMethod : extractStrings(an, "method")) {
                String spec = stripOwnerPrefix(rawMethod.trim());
                if (spec.isEmpty()) {
                    continue;
                }
                int paren = spec.indexOf('(');
                if (paren >= 0) {
                    if (!matchesMethodDescriptor(spec, paren, methodFull)) {
                        return "missing target method " + rawMethod + " on " + targetClassName;
                    }
                } else {
                    if (!methodNames.contains(spec)) {
                        return "missing target method " + rawMethod + " on " + targetClassName;
                    }
                }
            }
        }
        return null;
    }

    private static boolean matchesMethodDescriptor(String spec, int paren, Set<String> methodFull) {
        if (methodFull.contains(spec)) {
            return true;
        }
        // Fallback: allow exact method name + descriptor prefix when return type is omitted.
        String name = spec.substring(0, paren);
        String desc = spec.substring(paren);
        if (!desc.endsWith(")")) {
            return false;
        }
        String prefix = name + desc;
        for (String candidate : methodFull) {
            if (candidate.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }

    private static String stripOwnerPrefix(String spec) {
        if (spec.startsWith("L")) {
            int semi = spec.indexOf(';');
            if (semi > 1) {
                return spec.substring(semi + 1);
            }
        }
        return spec;
    }

    private static String resolveAccessorField(AnnotationNode an, String methodName) {
        Object explicit = annValue(an, "value");
        if (explicit instanceof String s && !s.isEmpty()) {
            return s;
        }
        String stripped = stripModPrefix(methodName);
        if (stripped.startsWith("get") && stripped.length() > 3) {
            return lowerFirst(stripped.substring(3));
        }
        if (stripped.startsWith("set") && stripped.length() > 3) {
            return lowerFirst(stripped.substring(3));
        }
        if (stripped.startsWith("is") && stripped.length() > 2) {
            return lowerFirst(stripped.substring(2));
        }
        return stripped.isEmpty() ? null : stripped;
    }

    private static String resolveInvokerMethod(AnnotationNode an, String methodName) {
        Object explicit = annValue(an, "value");
        if (explicit instanceof String s && !s.isEmpty()) {
            int paren = s.indexOf('(');
            return paren >= 0 ? s.substring(0, paren) : s;
        }
        String stripped = stripModPrefix(methodName);
        if (stripped.startsWith("invoke") && stripped.length() > 6) {
            return lowerFirst(stripped.substring(6));
        }
        if (stripped.startsWith("call") && stripped.length() > 4) {
            return lowerFirst(stripped.substring(4));
        }
        return stripped.isEmpty() ? null : stripped;
    }

    private static String stripModPrefix(String name) {
        if (name.startsWith("shanhaiscroll$")) {
            return name.substring("shanhaiscroll$".length());
        }
        if (name.startsWith("tangyuan$")) {
            return name.substring("tangyuan$".length());
        }
        return name;
    }

    private static String lowerFirst(String s) {
        if (s.isEmpty()) {
            return s;
        }
        char first = s.charAt(0);
        char lower = Character.toLowerCase(first);
        return lower == first ? s : lower + s.substring(1);
    }

    private static String normalizeInternal(String name) {
        return name == null ? "" : name.replace('.', '/');
    }

    private static AnnotationNode findAnn(List<AnnotationNode> anns, String desc) {
        if (anns == null) {
            return null;
        }
        for (AnnotationNode an : anns) {
            if (desc.equals(an.desc)) {
                return an;
            }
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

    private static Object annValue(AnnotationNode an, String key) {
        if (an == null || an.values == null) {
            return null;
        }
        for (int i = 0; i < an.values.size(); i += 2) {
            if (key.equals(an.values.get(i))) {
                return an.values.get(i + 1);
            }
        }
        return null;
    }

    private static List<String> extractStrings(AnnotationNode an, String key) {
        Object val = annValue(an, key);
        if (val == null) {
            return List.of();
        }
        if (val instanceof String s) {
            return List.of(s);
        }
        if (val instanceof List<?> list) {
            List<String> out = new ArrayList<>(list.size());
            for (Object o : list) {
                if (o instanceof String s) {
                    out.add(s);
                }
            }
            return out;
        }
        return List.of();
    }
}
