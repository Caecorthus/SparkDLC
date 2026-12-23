package dev.caecorthus.sparkdlc.client.skill;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/** Client-only role dispatcher; concrete roles own every secondary-key behavior. / 仅客户端角色分发器；第二技能键行为全部由具体角色拥有。 */
public final class SecondaryAbilityRegistry {
    private static final Map<Identifier, SecondaryAbilityHandler> HANDLERS = new LinkedHashMap<>();

    private SecondaryAbilityRegistry() {
    }

    public static synchronized void register(Identifier roleId, SecondaryAbilityHandler handler) {
        if (!tryRegister(roleId, handler)) {
            throw new IllegalStateException("Secondary ability handler already registered for " + roleId);
        }
    }

    /**
     * Reuses an immutable empty request on each press with no screen open. Stateful skills supply their own handler.
     * 仅在没有打开界面时按键才发送，复用同一个不可变空请求。有状态的技能提供自己的处理器。
     */
    public static void registerScreenClosedRequest(Identifier roleId, CustomPayload request) {
        register(roleId, client -> {
            if (client.player == null
                    || client.currentScreen != null
                    || !ClientPlayNetworking.canSend(request.getId())) {
                return;
            }
            ClientPlayNetworking.send(request);
        });
    }

    /**
     * Non-throwing form of {@link #register}: false keeps the first handler.
     * {@link #register} 的不抛异常形式：返回 false 时保留先注册的处理器。
     */
    public static synchronized boolean tryRegister(Identifier roleId, SecondaryAbilityHandler handler) {
        Objects.requireNonNull(roleId, "roleId");
        Objects.requireNonNull(handler, "handler");
        return HANDLERS.putIfAbsent(roleId, handler) == null;
    }

    public static synchronized @Nullable SecondaryAbilityHandler get(Identifier roleId) {
        return HANDLERS.get(roleId);
    }

    static synchronized void resetAll() {
        HANDLERS.values().forEach(SecondaryAbilityHandler::reset);
    }
}
