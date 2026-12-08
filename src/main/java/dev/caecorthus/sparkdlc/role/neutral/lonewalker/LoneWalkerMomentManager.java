package dev.caecorthus.sparkdlc.role.neutral.lonewalker;

import dev.doctor4t.wathe.cca.GameTimeComponent;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.command.argument.EntityAnchorArgumentType;
import net.minecraft.network.packet.s2c.play.LookAtS2CPacket;
import net.minecraft.registry.RegistryKey;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * A trimmed port of StarRailExpress's {@code MomentManager}: one moment at a time, the Lone Walker's comeback.
 * <p>
 * Upstream keeps a whole stack of moments (Amon, Furandoru, Arsonist, ...) with progress, music arbitration and a
 * desperado that jumps the queue. SparkDLC only has this one, so the manager keeps the pieces the requirement actually
 * needs: the three-second camera lock, the 130-second clock that replaces the round timer, the percentage every other
 * player sees, and the timeout that kills the Lone Walker outright.
 * <p>
 * 裁剪版的 StarRailExpress {@code MomentManager}：同一时刻只有一个，也就是孤行者回归。
 * 上游维护整摞时刻带进度、音乐仲裁与插队；SparkDLC 只有这一个，所以管理器只保留需求真正需要的几块：
 * 三秒镜头锁定、顶替回合计时器的 130 秒时钟、其他人看到的百分比，以及到点直接判死的超时。
 */
public final class LoneWalkerMomentManager {

    /** Length of the moment, in seconds — it takes over the round timer. / 时刻长度（秒），接管回合计时器。 */
    public static final int MOMENT_SECONDS = 130;

    /** Same value in ticks, the denominator of the percentage. / 同样的长度换算成 tick，作为百分比分母。 */
    public static final int MOMENT_TICKS = MOMENT_SECONDS * 20;

    private static final Map<RegistryKey<World>, MomentState> STATES = new HashMap<>();

    private LoneWalkerMomentManager() {
    }

    public static void register() {
        ServerTickEvents.END_WORLD_TICK.register(world -> {
            MomentState state = STATES.get(world.getRegistryKey());
            if (state == null) {
                return;
            }
            // The round is over: the moment and its overlay must not survive into the lobby, or the bar and the
            // filter keep drawing after the game ends.
            // 本局已结束：时刻与它的覆盖层不能带进大厅，否则进度条与滤镜会在游戏结束后继续显示。
            if (!GameWorldComponent.KEY.get(world).isRunning()) {
                STATES.remove(world.getRegistryKey());
                RefugeeComponent.setMomentActive(world, false);
                return;
            }
            ServerPlayerEntity focus = world.getServer().getPlayerManager().getPlayer(state.focusId());
            if (focus == null || focus.isRemoved()) {
                STATES.remove(world.getRegistryKey());
                RefugeeComponent.setMomentActive(world, false);
                return;
            }
            // The moment owns its own clock: Wathe adds time on every kill, so the remaining ticks are written back
            // every tick and the stock survival bonus can never stretch the moment.
            // 时刻用自己的时钟：Wathe 每次击杀都会加时，所以每 tick 把剩余量写回去，原版的存活加时永远拉不长时刻。
            int remaining = (int) Math.max(0, state.endTick() - world.getTime());
            GameTimeComponent.KEY.get(world).setTime(remaining);
            if (remaining <= 0) {
                STATES.remove(world.getRegistryKey());
                RefugeeComponent.setMomentActive(world, false);
                // Timeout is an execution, not a hit: drop the shields and every effect first, then force the kill
                // through so the shield layer cannot swallow it.
                // 超时是处决而非一次伤害：先清护盾与所有效果，再用 force 绕过护盾拦截。
                LoneWalkerService.clearShield(focus);
                focus.clearStatusEffects();
                GameFunctions.killPlayer(focus, true, null, GameConstants.DeathReasons.ESCAPED, true);
                return;
            }
            if (world.getTime() >= state.focusEndTick()) {
                return;
            }
            // Every tick during the lock, point everyone else's head at the Lone Walker; LookAtS2CPacket is the exact
            // packet vanilla uses for /tp facing, so the client eases into it instead of snapping.
            // 锁定的每一 tick 都把其他玩家的头对准孤行者；LookAtS2CPacket 正是原版 /tp facing 用的包，
            // 客户端会自己插值过去，而不是硬切。
            Vec3d eye = focus.getEyePos();
            for (ServerPlayerEntity viewer : world.getPlayers()) {
                if (viewer.getUuid().equals(state.focusId())) {
                    continue;
                }
                viewer.networkHandler.sendPacket(new LookAtS2CPacket(
                        EntityAnchorArgumentType.EntityAnchor.EYES, eye.x, eye.y, eye.z));
            }
        });
    }

    /**
     * Opens the moment: the round timer is replaced by {@link #MOMENT_TICKS}, the eyes lock for three seconds, and every
     * client is told the moment is live so it can draw the percentage line.
     * 开启时刻：回合计时器被替换成 {@link #MOMENT_TICKS}，视线锁定三秒，并通知所有客户端时刻已开始以便画百分比。
     */
    public static void start(ServerWorld world, ServerPlayerEntity focus) {
        long now = world.getTime();
        STATES.put(world.getRegistryKey(),
                new MomentState(focus.getUuid(), now + LoneWalkerRules.FOCUS_TICKS, now + MOMENT_TICKS));
        GameTimeComponent.KEY.get(world).setTime(MOMENT_TICKS);
        RefugeeComponent.setMomentActive(world, true);
    }

    public static boolean isActive(World world) {
        return STATES.containsKey(world.getRegistryKey());
    }

    public static void end(World world) {
        STATES.remove(world.getRegistryKey());
        RefugeeComponent.setMomentActive(world, false);
    }

    /**
     * How far the moment has progressed, from 0 when it opens to 1 at the timeout.
     * 时刻进度：开启时为 0，超时时为 1。
     */
    public static float progress(World world) {
        int remaining = GameTimeComponent.KEY.get(world).getTime();
        float done = 1.0F - (float) remaining / MOMENT_TICKS;
        return Math.max(0.0F, Math.min(1.0F, done));
    }

    /** Which player the cameras are on, or {@code null}. / 镜头正在看谁，没有则 {@code null}。 */
    public static @Nullable UUID focusOf(World world) {
        MomentState state = STATES.get(world.getRegistryKey());
        return state == null ? null : state.focusId();
    }

    /** The one piece of state the moment needs. / 时刻唯一需要的状态。 */
    private record MomentState(UUID focusId, long focusEndTick, long endTick) {
    }
}
