package dev.caecorthus.sparkdlc.role.neutral.dualfaced;

import net.minecraft.server.network.ServerPlayerEntity;

/**
 * Arms, reads and clears one curtain shield for the body-health shield tests ({@code gametest.ShieldHitGameTest}),
 * through the round state of this package, as the other Dual-Faced game tests set it: the player becomes the gun
 * member of a sworn pair in its curtain moment, with its shield up. Clearing ends the oath.
 * 为部位血量护盾测试（{@code gametest.ShieldHitGameTest}）挂上、读取并清除一面谢幕护盾，经由本包的回合状态，与其他双面怜人
 * 游戏测试的设置方式相同：该玩家成为处于谢幕时刻的影誓搭档中的枪方成员，护盾就位。清除即结束影誓。
 */
public final class DualFacedCurtainShieldFixture {
    private DualFacedCurtainShieldFixture() {}

    /** The player is the gun member of a pair in its curtain moment, shield up. / 该玩家是处于谢幕时刻的搭档中的枪方，护盾就位。 */
    public static void arm(ServerPlayerEntity player) {
        DualFacedRound round = DualFacedRound.KEY.get(player.getServerWorld());
        round.endOath();
        round.phase = DualFacedRound.Phase.CURTAIN;
        round.gun = player.getUuid();
        round.gunShield = true;
    }

    /** Whether that shield is still up. / 该护盾是否仍在。 */
    public static boolean up(ServerPlayerEntity player) {
        DualFacedRound round = DualFacedRound.KEY.get(player.getServerWorld());
        return round.phase == DualFacedRound.Phase.CURTAIN && player.getUuid().equals(round.gun) && round.gunShield;
    }

    /** Ends the oath, shield and all. / 结束影誓，连同护盾。 */
    public static void disarm(ServerPlayerEntity player) {
        DualFacedRound.KEY.get(player.getServerWorld()).endOath();
    }
}
