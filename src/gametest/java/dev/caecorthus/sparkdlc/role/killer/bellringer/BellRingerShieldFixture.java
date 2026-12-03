package dev.caecorthus.sparkdlc.role.killer.bellringer;

import net.minecraft.server.network.ServerPlayerEntity;

import java.lang.reflect.Field;
import java.util.Set;
import java.util.UUID;

/**
 * Arms, reads and clears the Bell Ringer's earned layer for the body-health shield tests
 * ({@code gametest.ShieldHitGameTest}). The layer lives in a private set that production never exposes (it is earned
 * by a second low-sanity kill, {@link BellRingerBuffs#reward}, once per round), and the rules forbid a test-only
 * accessor, so this fixture reaches that set by reflection; the caller makes the player a Bell Ringer.
 * 为部位血量护盾测试（{@code gametest.ShieldHitGameTest}）挂上、读取并清除敲钟人获得的护盾层。该层存于一个生产代码从不对外暴露的
 * 私有集合中（每回合第二次低理智击杀时获得，{@link BellRingerBuffs#reward}），而规则禁止只为测试添加访问器，因此本夹具通过反射
 * 访问该集合；由调用方把玩家设为敲钟人。
 */
public final class BellRingerShieldFixture {
    private BellRingerShieldFixture() {}

    /** Gives the player the earned layer. / 给予该玩家获得的护盾层。 */
    public static void arm(ServerPlayerEntity player) {
        shields().add(player.getUuid());
    }

    /** Whether the player still has it. / 该玩家是否仍有该层。 */
    public static boolean up(ServerPlayerEntity player) {
        return shields().contains(player.getUuid());
    }

    /** Takes it away. / 将其移除。 */
    public static void disarm(ServerPlayerEntity player) {
        shields().remove(player.getUuid());
    }

    @SuppressWarnings("unchecked")
    private static Set<UUID> shields() {
        try {
            Field field = BellRingerBuffs.class.getDeclaredField("SHIELDS");
            field.setAccessible(true);
            return (Set<UUID>) field.get(null);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("BellRingerBuffs.SHIELDS is gone; update this fixture", e);
        }
    }
}
