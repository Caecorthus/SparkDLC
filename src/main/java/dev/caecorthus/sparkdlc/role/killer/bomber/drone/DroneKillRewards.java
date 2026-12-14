package dev.caecorthus.sparkdlc.role.killer.bomber.drone;

import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.role.killer.bomber.BomberRules;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * The Bomber's bonus for a bomb-drone kill (owner 2026-12-14, 「无人机爆炸击杀会额外奖励炸弹客25金币」):
 * {@link BomberRules#DRONE_KILL_BONUS} on top of the kill money, paid once the death is confirmed (a feign or an
 * intercepted death pays nothing). Until 2026-12-14 the drone passed the timed bomb's reason and NoellesRoles paid
 * its +50 timed-bomb bonus instead. Server thread only.
 * 炸弹客炸弹无人机击杀的奖励（所有者 2026-12-14，「无人机爆炸击杀会额外奖励炸弹客25金币」）：在击杀奖金之外另付
 * {@link BomberRules#DRONE_KILL_BONUS}，于死亡落定后支付（假死或被拦下的死亡不付）。2026-12-14 之前无人机沿用定时炸弹的死因，
 * 由 NoellesRoles 改付其 +50 的定时炸弹奖励。仅限服务端线程。
 */
public final class DroneKillRewards {
    private DroneKillRewards() {
    }

    /**
     * A death is confirmed whose responsible player is {@code actor} (never the victim) and whose weapon is
     * {@code weapon} ({@code DeathCause.weapon()}: a victim who bleeds out of a drone blast's wound is the drone's kill
     * too). Pays the bonus when the weapon is the drone blast and the actor is the real Bomber: a bounty stays with the
     * role, as NoellesRoles' bonus it replaces did; the drone itself answers to any holder.
     * 一次死亡已落定，其责任人为 {@code actor}（绝不是受害者本人），武器为 {@code weapon}（{@code DeathCause.weapon()}：因无人机
     * 爆炸的伤口流血而死同样算无人机的击杀）。武器是无人机爆炸且责任人是真正的炸弹客时付奖励：赏金留给职业，与它所取代的
     * NoellesRoles 奖励一样；无人机本身谁持有都能用。
     */
    public static void confirmedKill(@Nullable ServerPlayerEntity actor, @Nullable Identifier weapon) {
        if (actor != null && SparkDlcDeathReasons.DRONE_EXPLOSION.equals(weapon) && DroneService.isRealBomber(actor)) {
            PlayerShopComponent.KEY.get(actor).addToBalance(BomberRules.DRONE_KILL_BONUS);
        }
    }
}
