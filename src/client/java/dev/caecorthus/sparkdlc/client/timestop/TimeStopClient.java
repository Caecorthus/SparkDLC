/*
 * Derived from StarRailExpress TimeStopEffect (client state) and CantControlMixin at commit
 * 398b503c46e278a11b310343c47264121cebacea (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.timestop;

import dev.caecorthus.sparkdlc.timestop.TimeStopRules;
import dev.caecorthus.sparkdlc.timestop.net.TimeStopSyncS2CPayload;
import dev.doctor4t.wathe.cca.GameTimeComponent;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.player.PlayerEntity;
import org.jetbrains.annotations.Nullable;

import java.util.Set;
import java.util.UUID;

/**
 * The client half of the time stop: what the last {@code time_stop_sync} said (who moves, how long is left), the
 * local countdown, and the questions the input, render and screen-filter hooks ask. The frozen decision is the
 * server's ({@link TimeStopRules}) made from the synced movers and this client's view of the round.
 * <ul>
 * <li>A frozen local player: every key reads as released ({@code ClientKeyGate}), mouse look and the hotbar scroll are
 * blocked ({@code TimeStopMouseMixin}), and each tick it lets go of what it uses, stops breaking and stands still
 * (velocity zeroed before and after its own tick, so neither gravity nor a knockback packet moves it).</li>
 * <li>Other players render frozen (their client tick is skipped, their pose drawn at the tick's end, see
 * {@code TimeStopFrozenPlayerMixin} and {@code TimeStopPlayerRenderMixin}) when they are frozen, and every other
 * player does for a frozen viewer: to someone caught in stopped time, the movers stand still too until time resumes
 * (StarRailExpress {@code EntityCantUpdatePositionMixin} / {@code PlayerAnimationStopMixin}).</li>
 * <li>Everyone sees the grey screen filter while a stop runs ({@link TimeStopScreenFilter}).</li>
 * <li>Wathe's round clock is held still on this client too, as the server holds its own (see
 * {@code TimeStopService}); the server syncs it again at the end.</li>
 * </ul>
 * Key bindings are polled from the start, so the static state here touches no other client class until a stop runs.
 * 时停的客户端部分：最后一条 {@code time_stop_sync} 的内容（谁可以行动、还剩多久）、本地倒数，以及输入、渲染与屏幕滤镜钩子
 * 要问的问题。是否被冻结沿用服务端的判定（{@link TimeStopRules}），依据同步来的可行动者名单与本客户端看到的对局状态。
 * <ul>
 * <li>被冻结的本地玩家：所有按键读作未按下（{@code ClientKeyGate}），鼠标视角与快捷栏滚轮被阻止（{@code TimeStopMouseMixin}），
 * 每刻松开正在使用的物品、停止挖掘并保持静止（在其自身 tick 前后把速度清零，重力和击退包都不会让它移动）。</li>
 * <li>其他玩家被冻结时按冻结状态渲染（跳过其客户端 tick，按该刻结束时的姿态绘制，见 {@code TimeStopFrozenPlayerMixin} 与
 * {@code TimeStopPlayerRenderMixin}）；对被冻结的观看者，所有其他玩家都如此：被困在停止时间里的人看来，可行动者也静止不动，
 * 直到时间恢复（StarRailExpress {@code EntityCantUpdatePositionMixin} / {@code PlayerAnimationStopMixin}）。</li>
 * <li>时停期间所有人都看到灰色屏幕滤镜（{@link TimeStopScreenFilter}）。</li>
 * <li>与服务端一样，本客户端也让 Wathe 的对局时钟停住（见 {@code TimeStopService}）；结束时服务端会再同步一次。</li>
 * </ul>
 * 按键从启动起就会被查询，因此在时停开始之前，这里的静态状态不触及任何其他客户端类。
 */
public final class TimeStopClient {
    private static volatile boolean active;
    private static volatile Set<UUID> movers = Set.of();
    private static int remainingTicks;
    private static int totalTicks;
    /** Client ticks since the stop started, for the filter's opening ripple. / 时停开始后的客户端刻数，用于滤镜开场波纹。 */
    private static int elapsedTicks;
    private static boolean registered;

    private TimeStopClient() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        ClientPlayNetworking.registerGlobalReceiver(TimeStopSyncS2CPayload.ID,
                (payload, context) -> context.client().execute(() -> apply(payload)));
        // START runs before handleInputEvents and the player's tick in the same client tick.
        // START 在同一客户端刻中先于 handleInputEvents 与玩家自身的 tick 运行。
        ClientTickEvents.START_CLIENT_TICK.register(TimeStopClient::startTick);
        ClientTickEvents.END_CLIENT_TICK.register(TimeStopClient::endTick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(TimeStopClient::reset));
        TimeStopScreenFilter.registerLifecycle();
    }

    /** Applies a sync from the server. / 应用来自服务端的同步。 */
    public static void apply(TimeStopSyncS2CPayload payload) {
        if (!payload.active()) {
            reset();
            return;
        }
        boolean starting = !active;
        movers = Set.copyOf(payload.movers());
        remainingTicks = payload.remainingTicks();
        totalTicks = payload.totalTicks();
        if (starting) {
            elapsedTicks = Math.max(0, totalTicks - remainingTicks);
        }
        active = true;
        settleLocalPlayer(MinecraftClient.getInstance());
    }

    /** Forgets the stop (end, disconnect). / 忘掉时停（结束、断线）。 */
    public static void reset() {
        active = false;
        movers = Set.of();
        remainingTicks = 0;
        totalTicks = 0;
        elapsedTicks = 0;
    }

    /** Whether a time stop runs, as far as this client knows. / 本客户端所知是否正在时停。 */
    public static boolean isActive() {
        return active;
    }

    /** Ticks left, counted down locally. / 剩余刻数，本地倒数。 */
    public static int remainingTicks() {
        return active ? remainingTicks : 0;
    }

    /** Client ticks since the stop began. / 时停开始以来的客户端刻数。 */
    public static int elapsedTicks() {
        return active ? elapsedTicks : 0;
    }

    /** Whether {@code player} is frozen by the running stop. / 该玩家是否被当前时停冻结。 */
    public static boolean isFrozen(@Nullable PlayerEntity player) {
        return active && TimeStopRules.isFrozen(player, true, movers);
    }

    /** Whether the local player is frozen; cheap when no stop runs. / 本地玩家是否被冻结；没有时停时开销极小。 */
    public static boolean isLocalPlayerFrozen() {
        if (!active) {
            return false;
        }
        return isFrozen(MinecraftClient.getInstance().player);
    }

    /**
     * Whether {@code other} (never the local player) is drawn frozen: it is frozen, or the viewer is.
     * {@code other}（从不是本地玩家）是否按冻结状态绘制：它被冻结，或观看者被冻结。
     */
    public static boolean rendersFrozen(@Nullable PlayerEntity other) {
        if (!active || other == null) {
            return false;
        }
        ClientPlayerEntity viewer = MinecraftClient.getInstance().player;
        if (viewer == null || other == viewer) {
            return false;
        }
        return isFrozen(viewer) || isFrozen(other);
    }

    private static void startTick(MinecraftClient client) {
        if (!active) {
            return;
        }
        settleLocalPlayer(client);
        holdRoundClock(client);
    }

    private static void endTick(MinecraftClient client) {
        if (!active) {
            return;
        }
        settleLocalPlayer(client);
        elapsedTicks++;
        // The server ends the stop; the local count only feeds the filter's fade and stops at zero.
        // 时停由服务端结束；本地计数只驱动滤镜淡出，到零为止。
        if (remainingTicks > 0) {
            remainingTicks--;
        }
    }

    /**
     * A frozen local player lets go of its item, stops breaking and stands still. / 被冻结的本地玩家松开物品、停止挖掘并静止。
     */
    private static void settleLocalPlayer(MinecraftClient client) {
        ClientPlayerEntity player = client.player;
        if (player == null || !isFrozen(player)) {
            return;
        }
        if (player.isUsingItem()) {
            player.clearActiveItem();
        }
        if (client.interactionManager != null) {
            client.interactionManager.cancelBlockBreaking();
        }
        player.setSprinting(false);
        player.setVelocity(0.0, 0.0, 0.0);
    }

    /** Wathe's client clock ticks down in the world tick that follows; give that tick back. / 随后的世界刻会扣一刻，先补回。 */
    private static void holdRoundClock(MinecraftClient client) {
        if (client.world == null || !GameWorldComponent.KEY.get(client.world).isRunning()) {
            return;
        }
        GameTimeComponent clock = GameTimeComponent.KEY.get(client.world);
        if (clock.time > 0) {
            clock.time++;
        }
    }
}
