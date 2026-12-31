package shanhaiscroll.verify;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.TypePath;
import org.objectweb.asm.signature.SignatureReader;
import org.objectweb.asm.signature.SignatureVisitor;

/**
 * Enforces the strict public API boundary between ShanhaiScroll and Tangyuan:
 * every compiled ShanhaiScroll class may reference only tangyuan/api/* types
 * and must have zero references to internal tangyuan/* packages or classes.
 */
public final class ApiBoundaryCheck {
    private static final String TANGYUAN_PREFIX = "tangyuan/";
    private static final String ALLOWED_PREFIX = "tangyuan/api/";

    private final List<String> violations = new ArrayList<>();
    private int classesScanned;
    private int apiRefsSeen;

    private void checkInternal(String source, String context, String internalName) {
        if (internalName == null) return;
        if (internalName.startsWith("[")) {
            checkDesc(source, context, internalName);
            return;
        }
        if (internalName.startsWith(TANGYUAN_PREFIX)) {
            if (internalName.startsWith(ALLOWED_PREFIX)) {
                apiRefsSeen++;
            } else {
                violations.add(source + " (" + context + "): forbidden reference to " + internalName);
            }
        }
    }

    private void checkType(String source, String context, Type type) {
        if (type == null) return;
        switch (type.getSort()) {
            case Type.OBJECT -> checkInternal(source, context, type.getInternalName());
            case Type.ARRAY -> checkType(source, context, type.getElementType());
            case Type.METHOD -> {
                checkType(source, context, type.getReturnType());
                for (Type arg : type.getArgumentTypes()) {
                    checkType(source, context, arg);
                }
            }
            default -> {
            }
        }
    }

    private void checkDesc(String source, String context, String desc) {
        if (desc == null || desc.indexOf(TANGYUAN_PREFIX) < 0) return;
        checkType(source, context, Type.getType(desc));
    }

    private void checkSignature(String source, String context, String signature) {
        if (signature == null || signature.indexOf(TANGYUAN_PREFIX) < 0) return;
        new SignatureReader(signature).accept(new SignatureVisitor(Opcodes.ASM9) {
            @Override
            public void visitClassType(String name) {
                checkInternal(source, context + " sig", name);
            }
        });
    }

    private void checkConstant(String source, String context, Object value) {
        if (value instanceof Type t) {
            checkType(source, context, t);
        } else if (value instanceof Handle h) {
            checkInternal(source, context + " handle", h.getOwner());
            checkDesc(source, context + " handle", h.getDesc());
        } else if (value instanceof String s && s.startsWith("tangyuan.") && !s.startsWith("tangyuan.api.")) {
            violations.add(source + " (" + context + "): forbidden string literal reference to " + s);
        }
    }

    private AnnotationVisitor annVisitor(String source, String context) {
        return new AnnotationVisitor(Opcodes.ASM9) {
            @Override
            public void visit(String name, Object value) {
                checkConstant(source, context + "@" + name, value);
            }

            @Override
            public void visitEnum(String name, String descriptor, String value) {
                checkDesc(source, context + "@" + name, descriptor);
            }

            @Override
            public AnnotationVisitor visitAnnotation(String name, String descriptor) {
                checkDesc(source, context + "@" + name, descriptor);
                return this;
            }

            @Override
            public AnnotationVisitor visitArray(String name) {
                return this;
            }
        };
    }

    private void scanClass(Path classFile) throws IOException {
        try (InputStream is = Files.newInputStream(classFile)) {
            ClassReader cr = new ClassReader(is);
            classesScanned++;
            cr.accept(new ClassVisitor(Opcodes.ASM9) {
                private String self = classFile.toString();

                @Override
                public void visit(int version, int access, String name, String signature, String superName, String[] interfaces) {
                    self = name;
                    checkInternal(self, "super", superName);
                    checkSignature(self, "class", signature);
                    if (interfaces != null) {
                        for (String itf : interfaces) checkInternal(self, "interface", itf);
                    }
                }

                @Override
                public AnnotationVisitor visitAnnotation(String descriptor, boolean visible) {
                    checkDesc(self, "classAnn", descriptor);
                    return annVisitor(self, "classAnn");
                }

                @Override
                public AnnotationVisitor visitTypeAnnotation(int typeRef, TypePath typePath, String descriptor, boolean visible) {
                    checkDesc(self, "classTypeAnn", descriptor);
                    return annVisitor(self, "classTypeAnn");
                }

                @Override
                public FieldVisitor visitField(int access, String name, String descriptor, String signature, Object value) {
                    checkDesc(self, "field " + name, descriptor);
                    checkSignature(self, "field " + name, signature);
                    checkConstant(self, "field " + name, value);
                    return new FieldVisitor(Opcodes.ASM9) {
                        @Override
                        public AnnotationVisitor visitAnnotation(String desc, boolean visible) {
                            checkDesc(self, "fieldAnn " + name, desc);
                            return annVisitor(self, "fieldAnn " + name);
                        }
                    };
                }

                @Override
                public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                    checkDesc(self, "method " + name, descriptor);
                    checkSignature(self, "method " + name, signature);
                    if (exceptions != null) {
                        for (String ex : exceptions) checkInternal(self, "throws " + name, ex);
                    }
                    return new MethodVisitor(Opcodes.ASM9) {
                        private final String ctx = "method " + name;

                        @Override
                        public AnnotationVisitor visitAnnotation(String desc, boolean visible) {
                            checkDesc(self, ctx, desc);
                            return annVisitor(self, ctx);
                        }

                        @Override
                        public void visitTypeInsn(int opcode, String type) {
                            checkInternal(self, ctx + " typeInsn", type);
                        }

                        @Override
                        public void visitFieldInsn(int opcode, String owner, String fname, String desc) {
                            checkInternal(self, ctx + " fieldInsn", owner);
                            checkDesc(self, ctx + " fieldInsn", desc);
                        }

                        @Override
                        public void visitMethodInsn(int opcode, String owner, String mname, String desc, boolean isInterface) {
                            checkInternal(self, ctx + " methodInsn", owner);
                            checkDesc(self, ctx + " methodInsn", desc);
                        }

                        @Override
                        public void visitInvokeDynamicInsn(String dname, String desc, Handle bsm, Object... bsmArgs) {
                            checkDesc(self, ctx + " indy", desc);
                            checkConstant(self, ctx + " indyBsm", bsm);
                            if (bsmArgs != null) {
                                for (Object a : bsmArgs) checkConstant(self, ctx + " indyArg", a);
                            }
                        }

                        @Override
                        public void visitLdcInsn(Object value) {
                            checkConstant(self, ctx + " ldc", value);
                        }

                        @Override
                        public void visitMultiANewArrayInsn(String desc, int numDimensions) {
                            checkDesc(self, ctx + " multiArray", desc);
                        }

                        @Override
                        public void visitTryCatchBlock(Label start, Label end, Label handler, String type) {
                            checkInternal(self, ctx + " catch", type);
                        }

                        @Override
                        public void visitLocalVariable(String vname, String desc, String sig, Label start, Label end, int index) {
                            checkDesc(self, ctx + " local", desc);
                            checkSignature(self, ctx + " local", sig);
                        }
                    };
                }
            }, 0);
        }
    }

    public static void main(String[] args) throws Exception {
        if (args.length != 1) {
            throw new IllegalArgumentException("Usage: ApiBoundaryCheck <classesDir>");
        }
        Path classesDir = Path.of(args[0]);
        ApiBoundaryCheck checker = new ApiBoundaryCheck();
        try (Stream<Path> walk = Files.walk(classesDir)) {
            List<Path> classFiles = walk.filter(p -> p.toString().endsWith(".class")).toList();
            for (Path cf : classFiles) {
                checker.scanClass(cf);
            }
        }
        if (checker.classesScanned == 0) {
            throw new AssertionError("ApiBoundaryCheck scanned 0 classes in " + classesDir);
        }
        if (!checker.violations.isEmpty()) {
            for (String v : checker.violations) System.err.println("API BOUNDARY VIOLATION: " + v);
            throw new AssertionError("ApiBoundaryCheck failed with " + checker.violations.size() + " violation(s)");
        }
        if (checker.apiRefsSeen == 0) {
            throw new AssertionError("ApiBoundaryCheck saw 0 tangyuan/api/* references — check classesDir");
        }
        System.out.println("ApiBoundaryCheck: " + checker.classesScanned + " classes scanned, "
                + checker.apiRefsSeen + " tangyuan/api/* refs, 0 internal violations");
    }
}
