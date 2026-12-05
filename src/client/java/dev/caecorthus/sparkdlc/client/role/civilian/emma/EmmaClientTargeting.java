package dev.caecorthus.sparkdlc.client.role.civilian.emma;

import dev.caecorthus.sparkdlc.health.hitbox.PlayerHitVolumes;
import dev.caecorthus.sparkdlc.role.civilian.emma.EmmaRules;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import org.jetbrains.annotations.Nullable;

/** Mirrors GrandWitchTargeting's public ray geometry, not its server role validation. / 仅同步服务端公共射线几何，不读取隐藏职业资格。 */
public final class EmmaClientTargeting {
    private EmmaClientTargeting() {
    }

    public static @Nullable PlayerEntity findTarget(ClientPlayerEntity viewer) {
        Vec3d start = viewer.getEyePos();
        Vec3d end = start.add(viewer.getRotationVec(1.0F).multiply(EmmaRules.TARGET_RANGE));
        var block = viewer.getWorld().raycast(new RaycastContext(start, end,
                RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, viewer));
        if (block.getType() != HitResult.Type.MISS) {
            end = block.getPos();
        }
        double closest = start.squaredDistanceTo(end);
        PlayerEntity selected = null;
        for (PlayerEntity candidate : viewer.getWorld().getPlayers()) {
            // Invisible and secretly forbidden roles remain candidates; rejection belongs to the server. Spectators
            // (a Rift Gate occupant) are skipped exactly as on the server; game modes are public.
            // 隐身及秘密禁用职业仍是候选者，是否拒绝由服务端裁决。旁观者（裂隙门内的玩家）与服务端一样被跳过；游戏模式本就公开。
            if (candidate == viewer || candidate.isSpectator() || !GameFunctions.isPlayerPlayingAndAlive(candidate)) {
                continue;
            }
            // The candidate's box, or with health mode on its body-part boxes, as the server pick tests it.
            // 候选者的碰撞箱；健康模式开启时为其身体部位箱体，与服务端选取的检测一致。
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
        return selected;
    }
}
