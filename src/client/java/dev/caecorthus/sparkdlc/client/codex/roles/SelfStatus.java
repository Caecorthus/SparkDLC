package dev.caecorthus.sparkdlc.client.codex.roles;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.text.Text;

import java.lang.reflect.Method;

/**
 * 「我自己」的当前身份（只读客户端已同步的 {@code GameWorldComponent}）。
 *
 * <p>注意：{@code /wathe:forceRole} 写入的锁定名单在 {@code ScoreboardRoleSelectorComponent}，
 * 它的 writeToNbt 是空的，服务端从不下发，客户端无法得知——所以这里不再展示锁定状态。</p>
 */
public final class SelfStatus {

    public record Info(String roleName, String roleId) {
    }

    private SelfStatus() {
    }

    public static Info read() {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        ClientWorld world = client.world;
        if (player == null || world == null) {
            return new Info("", "");
        }
        try {
            Object game = watheComponent(world);
            if (game != null) {
                Object role = invokeWith(game, "getRole", player);
                if (role != null) {
                    String id = roleIdOf(role);
                    return new Info(nameOf(id, role), id);
                }
            }
        } catch (Throwable ignored) {
            // 没装 Wathe / 结构不同
        }
        return new Info("", "");
    }

    private static Object watheComponent(Object holder) throws Exception {
        Class<?> clazz = Class.forName("dev.doctor4t.wathe.cca.GameWorldComponent");
        Object key = clazz.getField("KEY").get(null);
        if (key == null || holder == null) {
            return null;
        }
        for (Method m : key.getClass().getMethods()) {
            if (m.getName().equals("get") && m.getParameterCount() == 1
                    && m.getParameterTypes()[0].isAssignableFrom(holder.getClass())) {
                return m.invoke(key, holder);
            }
        }
        return null;
    }

    private static Object invokeWith(Object target, String name, Object arg) throws Exception {
        for (Method m : target.getClass().getMethods()) {
            if (m.getName().equals(name) && m.getParameterCount() == 1
                    && m.getParameterTypes()[0].isAssignableFrom(arg.getClass())) {
                return m.invoke(target, arg);
            }
        }
        return null;
    }

    private static String roleIdOf(Object role) {
        if (role == null) {
            return "";
        }
        try {
            Object id = role.getClass().getMethod("identifier").invoke(role);
            return (String) id.getClass().getMethod("getPath").invoke(id);
        } catch (Throwable t) {
            return "";
        }
    }

    private static String nameOf(String id, Object role) {
        if (id == null || id.isEmpty()) {
            return "";
        }
        if (role != null) {
            try {
                Object idObj = role.getClass().getMethod("identifier").invoke(role);
                String ns = (String) idObj.getClass().getMethod("getNamespace").invoke(idObj);
                String key = "announcement.role." + ns + "." + id;
                String translated = Text.translatable(key).getString();
                if (!translated.equals(key)) {
                    return translated;
                }
            } catch (Throwable ignored) {
                // 忽略
            }
        }
        String key = "announcement.role." + id;
        String translated = Text.translatable(key).getString();
        return translated.equals(key) ? id : translated;
    }
}
