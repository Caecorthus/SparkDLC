package dev.caecorthus.sparkdlc.item.noose;

import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.item.rope.RopeStrangleHold;
import dev.caecorthus.sparkdlc.item.rope.RopeTargeting;
import dev.caecorthus.sparkdlc.role.civilian.controlexpert.ControlExpertStun;
import dev.caecorthus.sparkdlc.role.civilian.knight.duel.KnightDuelWorldComponent;
import dev.caecorthus.sparkdlc.role.civilian.seeker.SeekerInventoryRules;
import dev.caecorthus.sparkdlc.role.civilian.seeker.remote.SeekerRemoteSessionService;
import dev.caecorthus.sparkdlc.role.civilian.undercover.UndercoverRoles;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import org.jetbrains.annotations.Nullable;

/**
 * Server-only gates of the Noose: who may hang one, who it catches and who may cut a victim down. Every predicate
 * reads public round and control state only; the shared "held / hidden / controlled" lists are the Rope's
 * ({@link RopeTargeting}), so a player another session holds is never caught and never rescues.
 * 套绳的服务端判定：谁可以挂套绳、它会套住谁、谁可以把受害者救下。所有判定只读取公开的对局与受控状态；共用的「被持有 / 被隐藏 /
 * 受控」名单沿用绳索的（{@link RopeTargeting}），因此被其他会话持有的玩家既不会被套住，也不能解救他人。
 */
final class NooseTargeting {
    private NooseTargeting() {
    }

    /** An ACTIVE round (not starting or ending). / 回合处于 ACTIVE（不是开始或结束阶段）。 */
    static boolean isActiveRound(GameWorldComponent game) {
        return game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE;
    }

    /**
     * The placement gate: an ACTIVE round and a connected, living role holder whom nothing holds or controls.
     * 放置门槛：回合处于 ACTIVE，放置者是在线、存活、有职业的玩家，且不受任何持有或控制。
     */
    static boolean mayPlace(ServerPlayerEntity placer) {
        return isActiveRound(GameWorldComponent.KEY.get(placer.getWorld()))
                && RopeTargeting.isParticipant(placer)
                && !RopeStrangleHold.isHeld(placer)
                && !RopeTargeting.isControlled(placer);
    }

    /**
     * Whether the effective killer faction or the Undercover ({@link NooseRules#isSpared}).
     * 是否为有效杀手阵营或卧底（{@link NooseRules#isSpared}）。
     */
    static boolean isSpared(ServerPlayerEntity player, GameWorldComponent game) {
        return NooseRules.isSpared(SparkFactionApi.resolveEffectiveFaction(player, game),
                UndercoverRoles.isUndercover(player));
    }

    /**
     * The catch gate, in this order: a connected, living, non-spectator role holder other than the placer, not
     * spared, standing free (no seat, vehicle or bed), not held, hidden or controlled by another session (Last Escape /
     * Stand, swallowed, Kidnapper control, any feign incl. 死亡回归's victims, Cat spectre, Rift, Raven Form, active
     * Vendetta, a Rope strangle on either side, a Seeker session or a foreign camera, a Knight duel), and allowed by the
     * faction core's affect veto with {@link NooseRules#CATCH_ACTION_ID}.
     * 套住门槛，按此顺序：在线、存活、非旁观、有职业且不是放置者；不在豁免之列；自由站立（不在座位、载具或床上）；未被其他会话持有、
     * 隐藏或控制（脱险 / 背水一战、被吞下、绑匪控制、任何假死含死亡回归的受害者、猫的幽魂阶段、裂隙、化鸦、激活的仇杀客、处于绳索勒杀
     * 的任一方、搜寻者会话或他人视角、骑士决斗）；并通过阵营核心以 {@link NooseRules#CATCH_ACTION_ID} 询问的影响否决。
     */
    static boolean mayCatch(ServerPlayerEntity placer, ServerPlayerEntity victim, GameWorldComponent game) {
        return victim != placer
                && !victim.getUuid().equals(placer.getUuid())
                && RopeTargeting.isParticipant(victim)
                && !isSpared(victim, game)
                && !victim.hasVehicle()
                && !victim.isSleeping()
                && RopeTargeting.staysVictim(victim)
                && !RopeStrangleHold.isHeld(victim)
                && !SeekerInventoryRules.isInSession(victim)
                && !SeekerRemoteSessionService.isLocked(victim)
                && victim.getCameraEntity() == victim
                && !isDuelist(victim)
                && SparkFactionApi.canAffectPlayer(placer, victim, NooseRules.CATCH_ACTION_ID, game);
    }

    /**
     * The rescuer gate: anyone (killers included) who is a connected, living, non-spectator role holder, is not the
     * victim, is free to act (no stun, hold or control of any kind) and is in the victim's world within
     * {@link NooseRules#RESCUE_REACH} of its body.
     * 解救者门槛：任何人（包括杀手），只要是在线、存活、非旁观、有职业的玩家，不是受害者本人，可以自由行动（未被任何眩晕、定身或控制），
     * 且与受害者在同一世界、眼睛距其身体不超过 {@link NooseRules#RESCUE_REACH}。
     */
    static boolean mayRescue(ServerPlayerEntity rescuer, @Nullable PlayerEntity victim) {
        return victim != null
                && rescuer != victim
                && !rescuer.getUuid().equals(victim.getUuid())
                && rescuer.getWorld() == victim.getWorld()
                && RopeTargeting.isParticipant(rescuer)
                && !ControlExpertStun.isStunned(rescuer)
                && !RopeTargeting.isControlled(rescuer)
                && inReach(rescuer, victim);
    }

    static boolean inReach(ServerPlayerEntity rescuer, PlayerEntity victim) {
        Box body = victim.getBoundingBox();
        double reach = NooseRules.RESCUE_REACH;
        return NooseRules.distanceSquaredToBox(rescuer.getX(), rescuer.getEyeY(), rescuer.getZ(),
                body.minX, body.minY, body.minZ, body.maxX, body.maxY, body.maxZ) <= reach * reach;
    }

    /**
     * Line of sight from the knot down to the player (collider blocks), so a noose never catches through a floor or a
     * closed trapdoor. The target point is the player's eye, kept just under the knot.
     * 从绳结向下到玩家的视线（碰撞方块），因此套绳永远不会隔着地板或关闭的活板门套人。目标点是玩家的眼睛，并保持在绳结下方。
     */
    static boolean knotSees(NooseEntity noose, PlayerEntity player) {
        Vec3d from = new Vec3d(noose.getX(), noose.getY(), noose.getZ());
        Vec3d to = new Vec3d(player.getX(), Math.min(player.getEyeY(), noose.getY() - 0.05D), player.getZ());
        return noose.getWorld().raycast(new RaycastContext(from, to, RaycastContext.ShapeType.COLLIDER,
                RaycastContext.FluidHandling.NONE, noose)).getType() == HitResult.Type.MISS;
    }

    // A running Knight duel seals its pair off from everyone else (the Rope's rule). / 进行中的骑士决斗使决斗双方与其他人隔绝（与绳索规则相同）。
    private static boolean isDuelist(ServerPlayerEntity player) {
        KnightDuelWorldComponent duel = KnightDuelWorldComponent.KEY.get(player.getWorld());
        return duel.active() && duel.isDuelist(player.getUuid());
    }
}
