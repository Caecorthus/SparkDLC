package dev.caecorthus.sparkdlc.item.gun;

import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.role.killer.dominator.DominatorForcedShotScope;
import dev.doctor4t.wathe.index.WatheItems;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;

/**
 * A shot of Wathe's own gun receiver ({@code GunShootPayload.Receiver}: the revolver, the derringer and the
 * Dominator's forced shot, which re-enters that receiver) as an attack, the same in both modes. The receiver's target
 * kill is where it is struck ({@code mixin.trait.GunShootPayloadMixin}, through Heavy Artillery's seam in
 * {@code VigilanteVeteranTraitService}); on the pool the punishment the receiver decides before that kill waits for
 * its outcome ({@link WatheGunPunishments}).
 * Wathe 自身枪械接收器（{@code GunShootPayload.Receiver}：左轮、德林加，以及重新进入该接收器的支配者强制开枪）的一枪，作为一次
 * 攻击，两种模式相同。它在接收器的目标击杀处出手（{@code mixin.trait.GunShootPayloadMixin}，经由
 * {@code VigilanteVeteranTraitService} 中重炮手的接缝）；血量池上接收器在该击杀之前决定的惩罚会等待它的结局（{@link WatheGunPunishments}）。
 */
public final class WatheGunShot {
    private WatheGunShot() {
    }

    /**
     * The hit of one receiver shot of {@code shooter} at {@code victim}: the gun's damage by the gun in the main hand
     * (the derringer, else the revolver; {@link WatheGunRules}) on the part the shooter's look strikes. The packet
     * carries only the target id, so the look is the ray: lag-compensated for a shot the shooter's client aimed, on
     * the current poses for the Dominator's forced shot, which the server aimed. The caller declares on it what the shot
     * owes and builds it.
     * {@code shooter} 射向 {@code victim} 的一次接收器射击所构成的一击：伤害取主手的枪（德林加，否则为左轮；{@link WatheGunRules}），
     * 落在射手视线击中的部位上。数据包只携带目标 id，因此视线就是射线：射手客户端瞄准的一枪做延迟补偿；由服务端瞄准的支配者强制
     * 开枪按当前姿态求解。调用方在其上声明这一枪欠下的东西后自行构造。
     */
    public static BodyHit.Builder hitOf(ServerPlayerEntity shooter, ServerPlayerEntity victim, Identifier deathReason) {
        float amount = WatheGunRules.shotDamage(shooter.getMainHandStack().isOf(WatheItems.DERRINGER));
        return GunBodyShot.onLook(shooter, victim, deathReason, amount, !DominatorForcedShotScope.isFiring(shooter));
    }
}
