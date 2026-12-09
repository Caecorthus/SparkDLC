/*
 * Derived from StarRailExpress MaChenXuRoleData (Motion, tickMotions) at commit 0b90bbf (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.killer.sackghost.art;

import dev.caecorthus.sparkdlc.item.ceremonialsword.CeremonialSwordDashService;
import dev.caecorthus.sparkdlc.role.killer.sackghost.GhostArt;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostClock;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostRules;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostTargets;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostVictims;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.minecraft.registry.RegistryKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * The forced movements of the Push and Seize arts: the moved player is carried along a straight line over a few
 * ticks by server teleports. Each tick it is dismounted, its velocity zeroed, a running Ceremonial Sword dash
 * cancelled, and it is put at the next point of the line; the movement is dropped when the next step would collide,
 * leaves the play area, or the moved player stops being a target of the art for whoever cast it. One movement per
 * moved player; a new one replaces the old. Server thread only.
 * 推走与夺魄诡物的强制位移：被移动的玩家在几刻内由服务端传送沿直线带过去。每刻让其下坐骑、速度清零、取消进行中的仪式剑冲刺，并放到
 * 直线上的下一个点；下一步会碰撞、离开游戏区域，或被移动者不再是施放者该诡物的目标时，位移中止。每名被移动者同时只有一个位移，新的
 * 替换旧的。仅服务端线程。
 */
public final class GhostArtMotions {
    private record Motion(UUID caster, RegistryKey<World> world, Vec3d from, Vec3d to, int duration, int elapsed,
                          GhostArt art) {
    }

    private static final Map<UUID, Motion> MOTIONS = new LinkedHashMap<>();

    private GhostArtMotions() {
    }

    /**
     * Puts {@code body} at {@code feet} at once, the way every art moves a player: dismounted, no dash, no
     * velocity, no fall. / 立即把 {@code body} 放到 {@code feet}，诡物移动玩家都用这种方式：下坐骑、无冲刺、无速度、无坠落。
     */
    public static void place(ServerPlayerEntity body, Vec3d feet) {
        body.stopRiding();
        // As the Witches' Sabbath pull: a dash must not go on from the new spot. / 与魔女集会的召集相同：冲刺不得从新位置继续。
        CeremonialSwordDashService.cancel(body);
        body.setVelocity(Vec3d.ZERO);
        body.networkHandler.requestTeleport(feet.x, feet.y, feet.z, body.getYaw(), body.getPitch());
        body.velocityModified = true;
        body.fallDistance = 0.0F;
    }

    /** Starts carrying {@code target} to {@code to} over {@code duration} ticks. / 开始在 {@code duration} 刻内把目标带到 {@code to}。 */
    static void start(ServerPlayerEntity caster, ServerPlayerEntity target, Vec3d to, int duration, GhostArt art) {
        MOTIONS.put(target.getUuid(), new Motion(caster.getUuid(), target.getWorld().getRegistryKey(),
                target.getPos(), to, Math.max(1, duration), 0, art));
    }

    /** Whether {@code player} is being carried right now. / {@code player} 此刻是否正被带动。 */
    public static boolean moving(ServerPlayerEntity player) {
        return MOTIONS.containsKey(player.getUuid());
    }

    static void tick(MinecraftServer server) {
        if (MOTIONS.isEmpty()) {
            return;
        }
        for (UUID id : new ArrayList<>(MOTIONS.keySet())) {
            Motion motion = MOTIONS.get(id);
            if (motion == null) {
                continue;
            }
            ServerPlayerEntity target = server.getPlayerManager().getPlayer(id);
            ServerPlayerEntity caster = server.getPlayerManager().getPlayer(motion.caster);
            if (target == null || caster == null || target.getWorld().getRegistryKey() != motion.world
                    || !SackGhostTargets.artTarget(caster, target, GameWorldComponent.KEY.get(target.getWorld()),
                    motion.art)) {
                MOTIONS.remove(id);
                continue;
            }
            if (SackGhostClock.paused(caster)) {
                continue;
            }
            ServerWorld world = target.getServerWorld();
            int elapsed = motion.elapsed + 1;
            Vec3d next = motion.from.lerp(motion.to, Math.min(1.0D, elapsed / (double) motion.duration));
            if (!GhostArtGeometry.clearPath(world, target, next) || !GhostArtGeometry.collisionFree(world, target, next)) {
                MOTIONS.remove(id);
                continue;
            }
            place(target, next);
            if (elapsed < motion.duration) {
                MOTIONS.put(id, new Motion(motion.caster, motion.world, motion.from, motion.to, motion.duration,
                        elapsed, motion.art));
                continue;
            }
            MOTIONS.remove(id);
            if (motion.art == GhostArt.SEIZE) {
                GhostArtCasting.drain(caster, target, GhostArt.SEIZE.baseSan());
                SackGhostVictims.root(target, SackGhostRules.ROOT_TICKS);
                GhostArtCasting.sound(world, target.getPos(), SoundEvents.ENTITY_WARDEN_ATTACK_IMPACT,
                        SoundCategory.HOSTILE, 0.6F, 0.95F);
            }
        }
    }

    /** Drops every movement {@code player} causes or undergoes. / 中止 {@code player} 造成或承受的每个位移。 */
    static void clear(ServerPlayerEntity player) {
        UUID uuid = player.getUuid();
        MOTIONS.remove(uuid);
        MOTIONS.values().removeIf(motion -> motion.caster.equals(uuid));
    }

    static void clearAll() {
        MOTIONS.clear();
    }
}
