package dev.caecorthus.sparkdlc.client.role.killer.natsume;

import dev.caecorthus.sparkdlc.health.hitbox.PlayerHitVolumes;
import dev.caecorthus.sparkdlc.role.killer.natsume.NatsumeRules;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import org.jetbrains.annotations.Nullable;

/**
 * 夏目安安's ability-key aim: the living player under her crosshair. The look ray from her eyes is
 * {@link NatsumeRules#AIM_RANGE} long and stops at the first block (collider shapes, no fluids), so a player behind a
 * wall is never picked. The nearest candidate the clipped ray enters wins (its box grown by its targeting margin, or
 * with health mode on its body-part boxes, {@link PlayerHitVolumes}). Candidates: not herself, not a spectator (Rift
 * Gate occupants, swallowed players), playing and alive in Wathe, and not invisible to her; anyone else is transparent.
 * The UUID is only a hint: the server re-validates the caster and the target (no range or sight check there).
 * Client thread only.
 * 夏目安安技能键的瞄准：准星下的存活玩家。视线射线从眼睛出发、长 {@link NatsumeRules#AIM_RANGE} 格，并在第一个方块处截断
 * （碰撞形状、不含流体），因此墙后的玩家永远不会被选中。截断后的射线最先进入的候选者胜出（其碰撞箱加瞄准余量；健康模式开启时为
 * 其身体部位箱体，{@link PlayerHitVolumes}）。候选者：不是她自己、不是旁观者（裂隙门内或被吞下的玩家）、在 Wathe 中参与且存活、
 * 对她不隐身；其他人都是透明的。UUID 只是提示：施放者与目标都由服务端重新校验（服务端不检查距离与视线）。仅限客户端线程。
 */
public final class NatsumeTargeting {
    private NatsumeTargeting() {
    }

    /** The aimed player, or {@code null} for nobody. / 被瞄准的玩家；没有则为 {@code null}。 */
    public static @Nullable PlayerEntity aimedPlayer(ClientPlayerEntity viewer) {
        Vec3d start = viewer.getEyePos();
        Vec3d end = start.add(viewer.getRotationVec(1.0F).multiply(NatsumeRules.AIM_RANGE));
        BlockHitResult block = viewer.getWorld().raycast(new RaycastContext(start, end,
                RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, viewer));
        if (block.getType() != HitResult.Type.MISS) {
            end = block.getPos();
        }
        PlayerEntity nearest = null;
        double nearestSquared = Double.POSITIVE_INFINITY;
        for (PlayerEntity candidate : viewer.getWorld().getPlayers()) {
            if (candidate == viewer || candidate.isSpectator() || !GameFunctions.isPlayerPlayingAndAlive(candidate)
                    || candidate.isInvisibleTo(viewer)) {
                continue;
            }
            double squared = PlayerHitVolumes.entrySquared(candidate, start, end, candidate.getTargetingMargin());
            if (squared >= 0.0D && squared < nearestSquared) {
                nearestSquared = squared;
                nearest = candidate;
            }
        }
        return nearest;
    }
}
