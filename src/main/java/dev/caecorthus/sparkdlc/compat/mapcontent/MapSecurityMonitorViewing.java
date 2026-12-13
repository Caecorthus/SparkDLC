/*
 * Original work of SparkDLC: server-side security-monitor viewing sessions. The view moves
 * through the vanilla SetCameraEntityS2CPacket pointed at a stationary invisible marker entity —
 * ServerPlayerEntity#setCameraEntity itself is deliberately never called, because its vanilla
 * implementation teleports the player's body onto the camera entity (verified against the
 * 1.21.1 bytecode), which would move the body off the console. Here the server-side camera
 * entity simply stays the player; only the client's rendering eye moves, the marker's tracking
 * is what the vanilla entity pipeline already does, and every release path re-anchors the
 * client back onto the player's own body. Nothing about position, rotation, movement or game
 * mode is ever written, so round outcomes are unaffected and nothing needs restoring.
 */

package dev.caecorthus.sparkdlc.compat.mapcontent;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.block.BlockState;
import net.minecraft.entity.Entity;
import net.minecraft.network.packet.s2c.play.SetCameraEntityS2CPacket;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ChunkTicketType;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.state.property.Properties;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Who is looking through which camera right now, and the lifecycle of those sessions.
 * <ul>
 *   <li>Enter: plain use of a monitor — the player keeps standing at the console and the client's
 *   eye moves to the bound camera's marker. Using anything while watching cycles to the next
 *   bound camera; holding sneak steps away and releases the view.</li>
 *   <li>Release: sneak, walking away from the console, death, disconnect, dimension change, or
 *   the camera or the monitor breaking. Every path — including server shutdown — discards the
 *   marker in the session's own world and drops the session's own chunk ticket. The session
 *   remembers the world it was born in, so a dimension hop can never leak the marker or the
 *   ticket into the old world.</li>
 *   <li>Chunks: the camera's chunk is held by this module's own {@link ChunkTicketType} keyed by
 *   the session id — never by {@code setChunkForced}, so a chunk someone else force-loads keeps
 *   exactly its own forced state, untouched by us.</li>
 *   <li>Sequencing: the camera packet is sent two ticks after the marker spawns, so the client
 *   has already received the entity spawn through the vanilla tracker before it is asked to
 *   look through it. The client renders what its own pipeline already has; cameras beyond the
 *   client's view distance show an honest partial view, a known gap of the module report.</li>
 * </ul>
 * 谁正在通过哪个摄像头观看，以及这些会话的生命周期。
 * <ul>
 *   <li>进入：直接右键监控台——玩家身体留在控制台前，客户端视角移到被绑定摄像头的标记处。观看中
 *   右键任何东西循环切换下一台摄像头；按住潜行即离开并释放视角。</li>
 *   <li>释放：潜行、离开控制台、死亡、断线、换维度、摄像头或监控台被破坏。每条路径——包括服务器
 *   关闭——都在会话自己的世界里销毁标记并撤销会话自己的区块票据。会话记得自己出生于哪个世界，
 *   因此换维度绝不会把标记或票据泄漏进旧世界。</li>
 *   <li>区块：摄像头所在区块由本模块自己的 ChunkTicketType 按会话 ID 持有——绝不使用
 *   setChunkForced，因此被他人强加载的区块保持其原有状态分毫不动。</li>
 *   <li>时序：视角包在标记生成两 tick 后才发出，因此客户端先经原版追踪器收到实体 spawn 包，
 *   再被要求透过它观看。客户端渲染其自身管线已有的内容；超出客户端视距的摄像头只能呈现部分
 *   画面，这是模块报告如实记录的已知差距。</li>
 * </ul>
 */
public final class MapSecurityMonitorViewing {
    /** How far the body may stray from the console before the view releases. / 身体离开控制台多远后视角释放。 */
    private static final double WALK_AWAY_DISTANCE = 2.0;
    /**
     * This module's own loading ticket: per session, radius two like vanilla's forced chunks.
     * 本模块自己的加载票据：按会话计，半径二与原版强加载一致。
     */
    private static final ChunkTicketType<UUID> VIEW_TICKET =
            ChunkTicketType.create("sparkdlc_monitor_view", UUID::compareTo);
    /** Ticks between spawning the marker and sending the camera packet. / 生成标记与发送视角包之间的 tick 数。 */
    private static final int CAMERA_PACKET_DELAY = 2;

    private static final Map<UUID, Session> SESSIONS = new HashMap<>();

    /** One watching session. The original pose is a record for the assertions, never enforced. / 一次观看会话。原始姿态只供断言，从不强写。 */
    private static final class Session {
        final ServerWorld world;
        final BlockPos monitorPos;
        final Vec3d originalPos;
        final float originalYaw;
        final float originalPitch;
        BlockPos cameraPos;
        UUID viewEntityId;
        int sneakTicks;
        int cameraPacketCountdown;
        long lastCycleTick = -1;

        Session(ServerWorld world, BlockPos monitorPos, Vec3d originalPos, float originalYaw, float originalPitch) {
            this.world = world;
            this.monitorPos = monitorPos.toImmutable();
            this.originalPos = originalPos;
            this.originalYaw = originalYaw;
            this.originalPitch = originalPitch;
        }

        ChunkPos cameraChunk() {
            return cameraPos == null ? null : new ChunkPos(cameraPos);
        }
    }

    private MapSecurityMonitorViewing() {
    }

    /** Hooks the tick sweeper, the disconnect/shutdown cleanup and the cycle-on-use input. / 挂接 tick 清扫、断线/停服清理与右键循环输入。 */
    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
                tickSession(player);
            }
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> release(handler.player, true));
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> clearAll());
        UseItemCallback.EVENT.register((player, world, hand) -> {
            if (!world.isClient && player instanceof ServerPlayerEntity serverPlayer
                    && SESSIONS.containsKey(serverPlayer.getUuid()) && !serverPlayer.isSneaking()) {
                cycle(serverPlayer);
                return TypedActionResult.fail(player.getStackInHand(hand));
            }
            return TypedActionResult.pass(player.getStackInHand(hand));
        });
        UseBlockCallback.EVENT.register((player, world, hand, hitResult) -> {
            if (!world.isClient && player instanceof ServerPlayerEntity serverPlayer
                    && SESSIONS.containsKey(serverPlayer.getUuid()) && !serverPlayer.isSneaking()) {
                cycle(serverPlayer);
                return ActionResult.FAIL;
            }
            return ActionResult.PASS;
        });
    }

    /** Whether this player is watching through a camera right now. / 该玩家此刻是否正在通过摄像头观看。 */
    public static boolean isViewing(ServerPlayerEntity player) {
        return SESSIONS.containsKey(player.getUuid());
    }

    /** The camera the session currently rests on, for regression assertions. / 会话当前所在的摄像头，供回归断言。 */
    public static @Nullable BlockPos currentCamera(ServerPlayerEntity player) {
        Session session = SESSIONS.get(player.getUuid());
        return session == null ? null : session.cameraPos;
    }

    /** Original body pose at entry, for regression assertions: x y z yaw pitch. / 进入时的原始身体姿态 x y z yaw pitch，供回归断言。 */
    public static double[] originalPose(ServerPlayerEntity player) {
        Session session = SESSIONS.get(player.getUuid());
        if (session == null) {
            return new double[0];
        }
        return new double[]{session.originalPos.x, session.originalPos.y, session.originalPos.z,
                session.originalYaw, session.originalPitch};
    }

    /**
     * Enters the view at the monitor's next bound camera; false when the monitor has nothing
     * usable bound. 进入监控台下一台绑定摄像头的视角；监控台没有可用绑定时返回 false。
     */
    public static boolean enter(ServerPlayerEntity player, BlockPos monitorPos, MapSecurityMonitorBlockEntity monitor) {
        if (!(player.getEntityWorld() instanceof ServerWorld world)) {
            return false;
        }
        List<BlockPos> cameras = monitor.getCameraPositions();
        if (cameras.isEmpty()) {
            return false;
        }
        Session session = SESSIONS.get(player.getUuid());
        if (session == null) {
            session = new Session(world, monitorPos, player.getPos(), player.getYaw(), player.getPitch());
            SESSIONS.put(player.getUuid(), session);
        }
        int index = monitor.nextCycleIndex(cameras.size());
        return aim(session, player, cameras.get(index), index, cameras.size());
    }

    /** Steps to the next bound camera of the session's own monitor. / 切换到本会话监控台的下一台绑定摄像头。 */
    public static void cycle(ServerPlayerEntity player) {
        Session session = SESSIONS.get(player.getUuid());
        if (session == null) {
            return;
        }
        // One physical click can surface both a use-block and a use-item callback the same tick —
        // only the first one steps. 一次实体点击可能在同一 tick 同时触发 use-block 与 use-item
        // 回调——只有第一次步进。
        long tick = session.world.getTime();
        if (session.lastCycleTick == tick) {
            return;
        }
        session.lastCycleTick = tick;
        if (!(session.world.getBlockEntity(session.monitorPos) instanceof MapSecurityMonitorBlockEntity monitor)) {
            return;
        }
        List<BlockPos> cameras = monitor.getCameraPositions();
        if (cameras.isEmpty()) {
            return;
        }
        int index = monitor.nextCycleIndex(cameras.size());
        aim(session, player, cameras.get(index), index, cameras.size());
    }

    /**
     * Releases the view in the session's own world, re-pointing the client's eye at the server's
     * camera entity: the body, unless another feature holds the view elsewhere (a feigning Fiend's
     * or a Remilia-marked player's corpse), which then keeps it. Idempotent.
     * 在会话自己的世界里释放视角，并把客户端视角指回服务端的视角实体：即身体，除非其他功能把视角固定在
     * 别处（假死魔人或被蕾米莉亚标记者的尸体），此时保留那个视角。幂等。
     */
    public static void release(ServerPlayerEntity player, boolean silent) {
        Session session = SESSIONS.remove(player.getUuid());
        if (session == null) {
            return;
        }
        player.networkHandler.sendPacket(new SetCameraEntityS2CPacket(player.getCameraEntity()));
        cleanupSession(session);
        if (!silent) {
            player.sendMessage(Text.translatable("block.trainmurdermystery.security_monitor.exit")
                    .formatted(Formatting.RED), true);
        }
    }

    /** Discards the marker and drops the ticket, all inside the session's own world. / 在会话自己的世界里销毁标记并撤销票据。 */
    private static void cleanupSession(Session session) {
        // The ticket key is captured before the marker id is cleared: removal must name exactly
        // the argument the addition used. 票据键在清除标记 id 前捕获：移除必须使用与添加完全相同的参数。
        UUID ticketKey = sessionTicketKey(session);
        if (session.viewEntityId != null) {
            Entity view = session.world.getEntity(session.viewEntityId);
            if (view != null) {
                view.discard();
            }
            session.viewEntityId = null;
        }
        ChunkPos chunk = session.cameraChunk();
        if (chunk != null) {
            session.world.getChunkManager().removeTicket(VIEW_TICKET, chunk, 2, ticketKey);
        }
        session.cameraPos = null;
    }

    private static UUID sessionTicketKey(Session session) {
        // The ticket argument is the marker's uuid when present, else the monitor hash — one
        // session holds at most one chunk, so reuse across cycles is the point. 票据参数优先用
        // 标记的 uuid，否则用监控台哈希——一个会话至多持有一个区块，跨循环复用正是目的。
        return session.viewEntityId != null ? session.viewEntityId
                : new UUID(session.monitorPos.getX() * 31L + session.monitorPos.getY(),
                        session.monitorPos.getZ() * 31L + session.monitorPos.hashCode());
    }

    private static boolean aim(Session session, ServerPlayerEntity player,
                               BlockPos cameraPos, int index, int count) {
        ServerWorld world = session.world;
        if (!world.isChunkLoaded(cameraPos)) {
            player.sendMessage(Text.translatable("block.trainmurdermystery.security_monitor.unloaded")
                    .formatted(Formatting.RED), true);
            return false;
        }
        BlockState cameraState = world.getBlockState(cameraPos);
        if (!(cameraState.getBlock() instanceof MapCameraBlock)) {
            player.sendMessage(Text.translatable("block.trainmurdermystery.security_monitor.broken")
                    .formatted(Formatting.RED), true);
            return false;
        }
        Direction facing = cameraState.contains(Properties.HORIZONTAL_FACING)
                ? cameraState.get(Properties.HORIZONTAL_FACING) : Direction.NORTH;
        // Retire the previous marker and its ticket before placing the new eye.
        // 放置新“眼睛”之前先退役旧标记及其票据。
        if (session.viewEntityId != null) {
            Entity old = world.getEntity(session.viewEntityId);
            if (old != null) {
                old.discard();
            }
        }
        ChunkPos previousChunk = session.cameraChunk();
        if (previousChunk != null) {
            world.getChunkManager().removeTicket(VIEW_TICKET, previousChunk, 2, sessionTicketKey(session));
        }
        MapCameraViewEntity view = new MapCameraViewEntity(MapCameraViewEntity.TYPE, world);
        double forward = 0.3;
        view.refreshPositionAndAngles(
                cameraPos.getX() + 0.5 + facing.getOffsetX() * forward,
                cameraPos.getY() + 0.55,
                cameraPos.getZ() + 0.5 + facing.getOffsetZ() * forward,
                facing.asRotation(), 0.0F);
        world.spawnEntity(view);
        session.viewEntityId = view.getUuid();
        session.cameraPos = cameraPos.toImmutable();
        world.getChunkManager().addTicket(VIEW_TICKET, new ChunkPos(cameraPos), 2, view.getUuid());
        // The spawn packet leaves with the next tracker flush; the camera packet follows it.
        // spawn 包随下一次追踪器冲刷发出；视角包紧随其后。
        session.cameraPacketCountdown = CAMERA_PACKET_DELAY;
        player.sendMessage(Text.translatable("block.trainmurdermystery.security_monitor.camera",
                index + 1, count, cameraPos.getX() + " " + cameraPos.getY() + " " + cameraPos.getZ(),
                facing.asString()).formatted(Formatting.AQUA), true);
        return true;
    }

    /** Releases whatever no longer qualifies, sends deferred camera packets, handles the sneak exit. / 释放一切不再成立的会话、发送延迟视角包、处理潜行退出。 */
    private static void tickSession(ServerPlayerEntity player) {
        Session session = SESSIONS.get(player.getUuid());
        if (session == null) {
            return;
        }
        // A dimension hop or a death ends the watch at once, in the session's own world. Wathe's
        // death (and a Fiend's feign) leaves the vanilla entity alive in spectator mode, and a
        // spectator never starts a watch, so spectator mode ends it too.
        // 换维度或死亡立即结束观看，全部在会话自己的世界内清理。Wathe 的死亡（以及魔人的假死）让原版
        // 实体以旁观模式继续存活，而旁观者从不开始观看，因此旁观模式同样结束观看。
        if (!player.isAlive() || player.isSpectator() || player.getEntityWorld() != session.world) {
            release(player, true);
            return;
        }
        boolean broken = false;
        if (session.cameraPos != null) {
            broken = !session.world.isChunkLoaded(session.cameraPos)
                    || !(session.world.getBlockState(session.cameraPos).getBlock() instanceof MapCameraBlock);
        }
        if (!(session.world.getBlockEntity(session.monitorPos) instanceof MapSecurityMonitorBlockEntity)) {
            broken = true;
        }
        if (session.viewEntityId != null) {
            Entity view = session.world.getEntity(session.viewEntityId);
            if (view == null || view.isRemoved()) {
                broken = true;
            }
        }
        boolean walkedAway = player.getPos().distanceTo(Vec3d.ofCenter(session.monitorPos)) > WALK_AWAY_DISTANCE + 2.0
                || player.getPos().distanceTo(session.originalPos) > WALK_AWAY_DISTANCE;
        if (broken || walkedAway) {
            release(player, false);
            return;
        }
        if (session.cameraPacketCountdown > 0) {
            session.cameraPacketCountdown--;
            if (session.cameraPacketCountdown == 0 && session.viewEntityId != null) {
                Entity view = session.world.getEntity(session.viewEntityId);
                if (view != null) {
                    player.networkHandler.sendPacket(new SetCameraEntityS2CPacket(view));
                }
            }
        }
        if (player.isSneaking()) {
            session.sneakTicks++;
            if (session.sneakTicks >= 5) {
                release(player, false);
            }
        } else {
            session.sneakTicks = 0;
        }
    }

    /** Test visibility: how many sessions are live, for leak assertions. / 测试可见：存活会话数，供泄漏断言。 */
    public static int sessionCount() {
        return SESSIONS.size();
    }

    /**
     * Drops everything: server shutdown or test teardown. Sessions release their markers and
     * tickets in their own worlds without touching players. 清空全部：服务器关闭或测试拆除。
     * 会话在各自世界里释放标记与票据，不触碰玩家。
     */
    public static void clearAll() {
        for (Session session : SESSIONS.values()) {
            cleanupSession(session);
        }
        SESSIONS.clear();
    }
}
