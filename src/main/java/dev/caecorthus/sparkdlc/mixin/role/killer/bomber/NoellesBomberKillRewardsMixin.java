package dev.caecorthus.sparkdlc.mixin.role.killer.bomber;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.attack.api.DeathCause;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.bomber.BomberPlayerComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * External seam (pinned NoellesRoles {@code 1.7.6-h1.5.6-spark}), owner 2026-12-14 (炸弹客平调): the Bomber's kill
 * rewards in NoellesRoles' {@code KillPlayer.AFTER} listener {@code lambda$registerEvents$16}. Bookkeeping only; server
 * only.
 * 外部接缝（固定 NoellesRoles {@code 1.7.6-h1.5.6-spark}），所有者 2026-12-14（炸弹客平调）：NoellesRoles
 * {@code KillPlayer.AFTER} 监听 {@code lambda$registerEvents$16} 中炸弹客的击杀奖励。只做记账；仅服务端。
 *
 * <p>That listener reads {@code if (killer is a Bomber && reason == noellesroles:bomb) +50 to the killer; else if
 * (the victim carries a bomb) +100 (or +150 for a fall or an escape) to the bomb's living owner}.
 * 该监听的逻辑是：{@code 若凶手是炸弹客且死因为 noellesroles:bomb，凶手 +50；否则若受害者身上带着炸弹，炸弹的在世主人 +100
 * （坠车或逃离 +150）}。</p>
 */
@Mixin(value = Noellesroles.class, remap = false)
public abstract class NoellesBomberKillRewardsMixin {
    /**
     * 「定时炸弹击杀玩家奖励改为100金币」: a timed-bomb kill pays the Bomber 100 in all, Wathe's own kill money, so the
     * +50 (the second {@code addToBalance}; the first is the Serial Killer's target bonus) is no longer paid (150
     * before). Skipped only for the bomb reason that branch is guarded by, so a renumbered call pays as before instead
     * of dropping another bounty.
     * 「定时炸弹击杀玩家奖励改为100金币」：定时炸弹击杀一共付给炸弹客 100，即 Wathe 自己的击杀奖金，因此不再支付这笔 +50（第二处
     * {@code addToBalance}；第一处是连环杀手的目标奖励；此前共 150）。只在该分支所判断的炸弹死因下跳过，因此调用被重新编号时照旧
     * 付款，而不会吞掉别的赏金。
     */
    @WrapOperation(
            method = "lambda$registerEvents$16",
            at = @At(
                    value = "INVOKE",
                    target = "Ldev/doctor4t/wathe/cca/PlayerShopComponent;addToBalance(I)V",
                    ordinal = 1
            ),
            require = 1,
            allow = 1
    )
    private static void sparkdlc$noExtraBombKillBonus(PlayerShopComponent shop, int amount, Operation<Void> original,
                                                      @Local(argsOnly = true) Identifier deathReason) {
        if (deathReason != Noellesroles.DEATH_REASON_BOMB) {
            original.call(shop, amount);
        }
    }

    /**
     * 「自爆无人机不再被认定为定时炸弹击杀」 keeps what a drone kill paid: until 2026-12-14 the drone killed with the bomb
     * reason, so a Bomber's drone kill took the first branch and never the carrier bounty of the {@code else}. With the
     * drone's own reason it would fall through to that bounty when the victim carries a bomb, so for a Bomber's
     * {@code sparkdlc:drone_explosion} kill the carrier check answers no, exactly where the first branch used to be
     * taken. The kill is judged by its weapon ({@link DeathCause#weapon}), so a carrier who bleeds out of a Bomber's
     * drone wound in health mode pays no bounty either (the drone bonus is judged the same way). Any other killer's
     * drone kill pays the bounty as it did before.
     * 「自爆无人机不再被认定为定时炸弹击杀」保持无人机击杀原来的收益：2026-12-14 之前无人机使用炸弹死因，所以炸弹客的无人机击杀
     * 走第一个分支，从不进入 {@code else} 的携弹者赏金。换成无人机自有死因后，受害者带着炸弹时会落到那笔赏金上；因此对炸弹客的
     * {@code sparkdlc:drone_explosion} 击杀，携弹判断回答否，恰好对应原来走第一个分支的情形。按击杀的武器（{@link DeathCause#weapon}）
     * 判断，因此血量模式下因炸弹客无人机的伤口流血而死的携弹者同样不付赏金（无人机奖励也这样判断）。其他凶手的无人机击杀照旧付这笔
     * 赏金。
     */
    @WrapOperation(
            method = "lambda$registerEvents$16",
            at = @At(
                    value = "INVOKE",
                    target = "Lorg/agmas/noellesroles/bomber/BomberPlayerComponent;hasBomb()Z"
            ),
            require = 1,
            allow = 1
    )
    private static boolean sparkdlc$noCarrierBountyForBomberDroneKill(
            BomberPlayerComponent component, Operation<Boolean> original,
            @Local(argsOnly = true, ordinal = 0) ServerPlayerEntity victim,
            @Local(argsOnly = true, ordinal = 1) ServerPlayerEntity killer,
            @Local(argsOnly = true) Identifier deathReason) {
        DeathCause cause = DeathCause.of(victim, deathReason);
        ServerPlayerEntity attacker = cause.attacker() != null ? cause.attacker() : killer;
        if (attacker != null && SparkDlcDeathReasons.DRONE_EXPLOSION.equals(cause.weapon())
                && GameWorldComponent.KEY.get(victim.getWorld()).isRole(attacker, Noellesroles.BOMBER)) {
            return false;
        }
        return original.call(component);
    }
}
