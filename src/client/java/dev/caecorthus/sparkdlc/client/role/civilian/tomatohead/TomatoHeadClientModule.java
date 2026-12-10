package dev.caecorthus.sparkdlc.client.role.civilian.tomatohead;

import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.caecorthus.sparkdlc.role.civilian.tomatohead.TomatoForm;
import dev.caecorthus.sparkdlc.role.civilian.tomatohead.UseTomatoHeadTransformC2SPacket;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.entity.player.PlayerEntity;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Client side of the Tomato Head (2026-12-09), on the Barbarian's pattern: the owner-only corner line from one
 * confirmed-server-gated HUD callback, the key itself, dispatched here by {@code SparkDLCClient}, and the box of every
 * tomato this client knows. Server authority: the client only sends the empty {@code sparkdlc:use_tomato_head_transform}
 * request and never checks the cooldown, the coins or liveness. The tomato drawn in place of the player, the forced
 * view and the instinct gate are {@link TomatoFormView} behind their mixins and add no listener; the input lock of
 * the form is the stun's ({@code ControlExpertStunClient}, through {@code ControlExpertStun.isStunned}).
 * 特码头（2026-12-09）的客户端部分，沿用野人的写法：仅本人可见的角落行（使用一个仅在已确认服务器上生效的 HUD 回调）、由
 * {@code SparkDLCClient} 分发到这里的按键本身，以及本客户端已知的每颗西红柿的碰撞箱。服务端权威：客户端只发送空的
 * {@code sparkdlc:use_tomato_head_transform} 请求，从不检查冷却、金币或存活状态。以西红柿代替玩家绘制、强制视角与本能拦截由各自
 * mixin 背后的 {@link TomatoFormView} 完成，不新增监听器；形态的输入锁就是眩晕的输入锁（{@code ControlExpertStunClient}，经由
 * {@code ControlExpertStun.isStunned}）。
 */
public final class TomatoHeadClientModule {
    // Players whose cached box this client last computed inside the form. Weak: an untracked player leaves by itself.
    // 本客户端上次在形态中计算过缓存碰撞箱的玩家。弱引用：不再追踪的玩家会自行移除。
    private static final Set<PlayerEntity> SMALL_BOXES = Collections.newSetFromMap(new WeakHashMap<>());
    private static boolean initialized;

    private TomatoHeadClientModule() {
    }

    public static synchronized void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        HudRenderCallback.EVENT.register((context, tickCounter) -> {
            if (SparkDlcServerConnection.isConfirmedServer()) {
                TomatoHeadHud.render(context);
            }
        });
        ClientTickEvents.END_CLIENT_TICK.register(TomatoHeadClientModule::refreshBoxes);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> SMALL_BOXES.clear());
    }

    /**
     * Called by the shared ability-key dispatcher in {@code SparkDLCClient} when the local player's real role is the
     * Tomato Head. Skips the send only when the server has no receiver for the request (fail closed).
     * 当本地玩家的真实职业为特码头时，由 {@code SparkDLCClient} 的共享技能键分发调用。仅在服务端没有该请求的接收器时跳过发送（失败即
     * 关闭）。
     */
    public static void onAbilityKey(MinecraftClient client) {
        if (client != null && client.player != null
                && ClientPlayNetworking.canSend(UseTomatoHeadTransformC2SPacket.ID)) {
            ClientPlayNetworking.send(new UseTomatoHeadTransformC2SPacket());
        }
    }

    /**
     * End of every client tick: a player whose form flipped since this client last computed its box gets its
     * dimensions recomputed. The component does that when a sync flips the form, but the form is read against the
     * client's own world clock: when that clock passes the end tick before the server's "ended" sync arrives, the sync
     * changes nothing and the 0.25 box and the 0.18 eye height would stay until the next pose change.
     * 每个客户端刻的末尾：自本客户端上次计算其碰撞箱以来形态发生切换的玩家，重新计算尺寸。组件在同步使形态切换时会这样做，但形态是按
     * 客户端自己的世界时钟读取的：当该时钟先于服务端的“已结束”同步越过结束刻时，那次同步不再改变任何状态，0.25 的碰撞箱与 0.18 的眼高
     * 会一直保留到下一次姿势变化。
     */
    private static void refreshBoxes(MinecraftClient client) {
        if (client.world == null) {
            if (!SMALL_BOXES.isEmpty()) {
                SMALL_BOXES.clear();
            }
            return;
        }
        for (AbstractClientPlayerEntity player : client.world.getPlayers()) {
            boolean inForm = TomatoForm.isInForm(player);
            if (inForm == SMALL_BOXES.contains(player)) {
                continue;
            }
            player.calculateDimensions();
            if (inForm) {
                SMALL_BOXES.add(player);
            } else {
                SMALL_BOXES.remove(player);
            }
        }
    }
}
