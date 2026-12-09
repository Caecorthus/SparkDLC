package dev.caecorthus.sparkdlc.compat;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import org.jetbrains.annotations.Nullable;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * Asks, before an adapter for a real optional mod switches itself on, whether that mod still has every method and
 * call the adapter's mixins hook. The mixins themselves are written with {@code require = 0}, so a renamed member
 * no longer crashes the game at class load; but an adapter of which only half applied is worse than none (a
 * redirected write whose matching read is not redirected loses data). This probe reads the mod's class files as
 * plain bytes, loading nothing, and names the first thing that is missing, so the adapter can stay off as a whole
 * and say so once.
 * 在针对真实可选模组的适配启用之前，先确认该模组仍具备适配的 mixin 所挂钩的每个方法与调用。这些 mixin 都写成
 * {@code require = 0}，成员改名不再让游戏在类加载时崩溃；但只应用了一半的适配比没有更糟（写入被重定向而对应的读取没有，
 * 会丢数据）。本探测把模组的类文件当普通字节读取，不加载任何类，并指出第一处缺失，让适配整体保持关闭并只提示一次。
 */
public final class OptionalModProbe {
    private OptionalModProbe() { }

    /**
     * One thing a mixin needs from a class: the method {@code method + descriptor}, and inside it (when
     * {@code callOwner} is set) a call of {@code callOwner.callName callDescriptor}. Names are the ones the
     * production game runs with (intermediary for Minecraft's own classes), exactly as in the mixin selectors.
     * mixin 对某个类的一项需求：方法 {@code method + descriptor}，以及（设置了 {@code callOwner} 时）其内部对
     * {@code callOwner.callName callDescriptor} 的一次调用。名字取正式环境运行时所用的（Minecraft 自身的类为
     * intermediary），与 mixin 选择器完全一致。
     */
    public record Need(String className, String method, String descriptor,
                       @Nullable String callOwner, @Nullable String callName, @Nullable String callDescriptor) {
        public static Need method(String className, String method, String descriptor) {
            return new Need(className, method, descriptor, null, null, null);
        }

        public static Need call(String className, String method, String descriptor,
                                String callOwner, String callName, String callDescriptor) {
            return new Need(className, method, descriptor, callOwner, callName, callDescriptor);
        }

        private String describe() {
            String where = className + "." + method + descriptor;
            return callOwner == null ? where : "the call of " + callOwner.replace('/', '.') + "." + callName
                    + callDescriptor + " in " + where;
        }
    }

    /**
     * The first need the mod's classes do not meet, described for a log line; {@code null} when all are met. A
     * class that cannot be read counts as not meeting its needs.
     * 模组的类未满足的第一项需求（供日志使用的描述）；全部满足时为 {@code null}。读不到的类视为不满足。
     */
    public static @Nullable String firstMissing(ClassLoader loader, List<Need> needs) {
        List<Need> open = new ArrayList<>(needs);
        List<String> classes = new ArrayList<>();
        for (Need need : needs) {
            if (!classes.contains(need.className())) classes.add(need.className());
        }
        for (String className : classes) {
            try (InputStream in = loader.getResourceAsStream(className.replace('.', '/') + ".class")) {
                if (in == null) return "the class " + className;
                new ClassReader(in).accept(new ClassVisitor(Opcodes.ASM9) {
                    @Override
                    public MethodVisitor visitMethod(int access, String name, String descriptor, String signature,
                                                     String[] exceptions) {
                        open.removeIf(need -> need.callOwner() == null && need.className().equals(className)
                                && need.method().equals(name) && need.descriptor().equals(descriptor));
                        return new MethodVisitor(Opcodes.ASM9) {
                            @Override
                            public void visitMethodInsn(int opcode, String owner, String callName,
                                                        String callDescriptor, boolean isInterface) {
                                open.removeIf(need -> need.className().equals(className)
                                        && need.method().equals(name) && need.descriptor().equals(descriptor)
                                        && owner.equals(need.callOwner()) && callName.equals(need.callName())
                                        && callDescriptor.equals(need.callDescriptor()));
                            }
                        };
                    }
                }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            } catch (IOException | RuntimeException error) {
                return "the class " + className + " (unreadable: " + error + ")";
            }
        }
        return open.isEmpty() ? null : open.get(0).describe();
    }
}
