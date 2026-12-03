package dev.caecorthus.sparkdlc.role.killer.dream;

import net.minecraft.server.network.ServerPlayerEntity;

/**
 * Gives a Dream the brewed strength for the body-health shield tests ({@code gametest.ShieldHitGameTest}), through
 * the same package-private grant the strength potion calls, so the test needs no potion roll.
 * 为部位血量护盾测试（{@code gametest.ShieldHitGameTest}）给予巨幕药水力量，经由力量药水所调用的同一个包内授予方法，因此测试
 * 不必依赖药水的随机结果。
 */
public final class DreamStrengthFixture {
    private DreamStrengthFixture() {}

    /** The player's brewed strength starts now and lasts its full time. / 该玩家的药水力量自此刻起持续完整时长。 */
    public static void grant(ServerPlayerEntity player) {
        DreamRole.grantStrength(player);
    }
}
