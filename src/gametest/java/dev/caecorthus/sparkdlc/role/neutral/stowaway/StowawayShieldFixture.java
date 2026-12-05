package dev.caecorthus.sparkdlc.role.neutral.stowaway;

import java.lang.reflect.Method;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * Arms, reads and clears the Stowaway bounty's earned shield for the mode-parity test. The shield is earned by killing
 * a camouflaged Stowaway ({@link StowawayKillRewardService#afterConfirmedDeath}); production keeps its add and clear
 * package-private and the rules forbid a test-only accessor, so this fixture calls them by reflection.
 * 为模式互通测试挂上、读取并清除偷渡客悬赏的奖励护盾。该护盾在杀死已变色的偷渡客时获得
 * （{@link StowawayKillRewardService#afterConfirmedDeath}）；生产代码的添加与清除方法为包级私有，而规则禁止只为测试添加访问器，
 * 因此本夹具通过反射调用它们。
 */
public final class StowawayShieldFixture {
    private StowawayShieldFixture() {}

    /** Gives the player one layer. / 给予该玩家一层护盾。 */
    public static void arm(ServerPlayerEntity player) {
        call(player, "addShield");
    }

    /** Whether the player still has a layer. / 该玩家是否仍有护盾。 */
    public static boolean up(ServerPlayerEntity player) {
        return StowawayPlayerComponent.KEY.get(player).shieldLayers() > 0;
    }

    /** Clears the player's Stowaway state, layers included. / 清除该玩家的偷渡客状态，包括护盾。 */
    public static void disarm(ServerPlayerEntity player) {
        call(player, "clear");
    }

    private static void call(ServerPlayerEntity player, String name) {
        try {
            Method method = StowawayPlayerComponent.class.getDeclaredMethod(name);
            method.setAccessible(true);
            method.invoke(StowawayPlayerComponent.KEY.get(player));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("StowawayPlayerComponent." + name + " is gone; update this fixture", e);
        }
    }
}
