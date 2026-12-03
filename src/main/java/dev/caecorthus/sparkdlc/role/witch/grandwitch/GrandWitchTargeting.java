package dev.caecorthus.sparkdlc.role.witch.grandwitch;

import dev.caecorthus.sparkdlc.health.hitbox.PlayerHitVolumes;
import dev.caecorthus.sparkdlc.skill.api.DirectSkillTargeting;
import dev.doctor4t.wathe.game.GameFunctions;
import java.util.UUID;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import org.jetbrains.annotations.Nullable;

/** Server-owned targeting shared by both Grand Witch skills. / 两个大魔女技能共用的服务端选人判定。 */
public final class GrandWitchTargeting {
    public static final double RANGE = 8.0D;

    private GrandWitchTargeting() {
    }

    /** Aim with a caller-chosen reach (Apprentice Purify uses 6 blocks). / 射程由调用方决定的瞄准（净化为 6 格）。 */
    public static @Nullable ServerPlayerEntity findTarget(
            ServerPlayerEntity caster,
            @Nullable UUID requested,
            double range
    ) {
        Vec3d start = caster.getEyePos();
        Vec3d end = start.add(caster.getRotationVec(1.0F).multiply(range));
        BlockHitResult block = caster.getServerWorld().raycast(new RaycastContext(
                start, end, RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, caster));
        if (block.getType() != HitResult.Type.MISS) {
            end = block.getPos();
        }
        double closest = start.squaredDistanceTo(end);
        ServerPlayerEntity selected = null;
        for (ServerPlayerEntity candidate : caster.getServerWorld().getPlayers()) {
            // Spectators are neither targets nor shields: a Rift Gate occupant is an ALIVE spectator (Riftwalker D3)
            // that Witch Factor and Emma must never pick, nor let it block the player behind its gate.
            // 旁观者既不是目标也不会挡住射线：裂隙门内的玩家是存活旁观者（隙行者 D3），魔女因子与艾玛都不能选中它，
            // 也不能让它挡住门后的玩家。
            if (candidate == caster || candidate.isSpectator() || !GameFunctions.isPlayerPlayingAndAlive(candidate)
                    || !DirectSkillTargeting.allows(caster, candidate)) {
                continue;
            }
            // The candidate's box, or with health mode on its body-part boxes (PlayerHitVolumes); the Emma crosshair
            // (EmmaClientTargeting) tests the same. / 候选者的碰撞箱，健康模式开启时为其身体部位箱体（PlayerHitVolumes）；
            // 艾玛准星（EmmaClientTargeting）检测的与此相同。
            Vec3d hit = PlayerHitVolumes.contains(candidate, start, 0.0D)
                    ? start
                    : PlayerHitVolumes.raycast(candidate, start, end, 0.0D).orElse(null);
            if (hit == null) {
                continue;
            }
            double distance = start.squaredDistanceTo(hit);
            if (distance < closest || (selected == null && distance <= closest)) {
                closest = distance;
                selected = candidate;
            }
        }
        return selected != null && (requested == null || requested.equals(selected.getUuid())) ? selected : null;
    }

    public static @Nullable ServerPlayerEntity findTarget(ServerPlayerEntity caster, @Nullable UUID requested) {
        return findTarget(caster, requested, RANGE);
    }
}
