package dev.caecorthus.sparkdlc.role.killer.bellringer;

import net.minecraft.server.network.ServerPlayerEntity;

import java.lang.reflect.Field;

/**
 * Arms, reads and clears the Bell Ringer's earned layer for the body-health shield tests
 * ({@code gametest.ShieldHitGameTest}). Since PR #26 the layer is the {@code earnedShield} flag of the player's
 * {@link BellEchoPlayerComponent} (earned by a second low-sanity kill, {@link BellRingerBuffs#reward}, once per round);
 * production has no setter for it and the rules forbid a test-only accessor, so this fixture writes that field by
 * reflection; the caller makes the player a Bell Ringer.
 * 为部位血量护盾测试（{@code gametest.ShieldHitGameTest}）挂上、读取并清除敲钟人获得的护盾层。自 PR #26 起该层是玩家
 * {@link BellEchoPlayerComponent} 的 {@code earnedShield} 标记（每回合第二次低理智击杀时获得，{@link BellRingerBuffs#reward}）；
 * 生产代码没有它的设置方法，而规则禁止只为测试添加访问器，因此本夹具通过反射写入该字段；由调用方把玩家设为敲钟人。
 */
public final class BellRingerShieldFixture {
    private BellRingerShieldFixture() {}

    /** Gives the player the earned layer. / 给予该玩家获得的护盾层。 */
    public static void arm(ServerPlayerEntity player) {
        setEarned(player, true);
    }

    /** Whether the player still has it. / 该玩家是否仍有该层。 */
    public static boolean up(ServerPlayerEntity player) {
        return BellEchoPlayerComponent.KEY.get(player).hasEarnedShield();
    }

    /** Takes it away. / 将其移除。 */
    public static void disarm(ServerPlayerEntity player) {
        setEarned(player, false);
    }

    private static void setEarned(ServerPlayerEntity player, boolean earned) {
        try {
            Field field = BellEchoPlayerComponent.class.getDeclaredField("earnedShield");
            field.setAccessible(true);
            field.setBoolean(BellEchoPlayerComponent.KEY.get(player), earned);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("BellEchoPlayerComponent.earnedShield is gone; update this fixture", e);
        }
    }
}
