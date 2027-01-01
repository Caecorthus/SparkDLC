/*
 * Derived from StarRailExpress BarbarianRole and BarbarianRoleData (a killer's attack on a Barbarian holding 150 coins
 * starts the berserk form instead of killing) at commit 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.civilian.barbarian;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.attack.api.Attack;
import dev.caecorthus.sparkdlc.attack.api.ProtectionAnswer;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.role.killer.witchmaiden.wither.MiniWitherSkullEntity;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;

/**
 * The Barbarian's wild guard (owner 2026-12-09): an immunity that stops one attack and starts the berserk form
 * (魔了形态, {@link BarbarianBerserkService}). It answers {@code blocked} only when all of this holds, and passes
 * otherwise, so no other role, faction or weapon is touched: the victim's live role is the Barbarian; the round is
 * ACTIVE and the victim playing and alive; a player other than the victim answers for the attack and is of another
 * effective faction than the victim (owner 2026-12-16 "被非同阵营玩家击杀开启魔怔形态": neutrals and the third
 * factions count as killers do, a same-side shot does not); the attack is not forced, its reason is neither
 * trait-terminal nor a bleed-out; the victim is not in the form already; and the victim holds
 * {@link BarbarianRules#BERSERK_COINS} coins, which are not spent. In the form the rule passes, so the next attack
 * kills as usual. Registered right after the Devil's Sister's rule (its classic hook is the last line of
 * {@code BarbarianFeatureService}, a KillPlayer.BEFORE listener of the roles' step registered after hers), with a
 * two-mode parity fixture. The form's start is a side effect that runs only when the rule blocks; a failing start never
 * weakens the block (as the dormant Fiend's reaction).
 * 野人的野性抵挡（所有者 2026-12-09）：一项免疫，挡下一次攻击并开始魔了形态（{@link BarbarianBerserkService}）。只有下列条件全部
 * 成立时才答复 {@code blocked}，否则一律放行，因此不触及任何其他职业、阵营或武器：受害者的实时职业是野人；回合处于 ACTIVE 且受害者
 * 在局存活；这次攻击由受害者以外的玩家负责，且该玩家的有效阵营与受害者不同（所有者 2026-12-16「被非同阵营玩家击杀开启魔怔形态」：
 * 中立与第三阵营同杀手一样算数，同阵营的误伤不算）；攻击不是强制的，死因既不是词条终结死因也不是失血；
 * 受害者尚未处于形态中；并且受害者持有 {@link BarbarianRules#BERSERK_COINS} 金币（不消耗）。形态中规则放行，因此下一次攻击照常
 * 击杀。注册在恶魔之妹的规则之后（其原模式钩子是 {@code BarbarianFeatureService} 的最后一行，职业步骤中、在她之后注册的
 * KillPlayer.BEFORE 监听），并有双模式对照夹具。开始形态是只在挡下时执行的副作用；它出错绝不削弱这次抵挡（与休眠魔人的反应相同）。
 */
public final class BarbarianProtection {
    /** The protection id; not saved, not on the wire. / 保护 id；不保存，也不上线路。 */
    public static final Identifier PROTECTION = SparkDLC.id("barbarian_berserk");

    private BarbarianProtection() {
    }

    /** The rule (see the class comment). / 规则（见类注释）。 */
    public static ProtectionAnswer answer(Attack attack) {
        ServerPlayerEntity victim = attack.victim();
        GameWorldComponent game = GameWorldComponent.KEY.get(victim.getWorld());
        // The cheap, exact role check first: every other victim returns at once. / 先做开销小的精确职业判定：其他受害者立即返回。
        if (!BarbarianRules.isBarbarian(game.getRole(victim))) {
            return ProtectionAnswer.pass();
        }
        ServerPlayerEntity attacker = attack.killer();
        Identifier reason = attack.deathReason();
        if (attacker == null && SparkDlcDeathReasons.CRIMSON_WITHER_SKULL.equals(reason)) {
            attacker = MiniWitherSkullEntity.crimsonShooter(victim.getServerWorld());
        }
        if (!stops(game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE,
                GameFunctions.isPlayerPlayingAndAlive(victim),
                attacker != null && attacker != victim
                        && !SparkFactionApi.resolveEffectiveFaction(attacker, game)
                        .equals(SparkFactionApi.resolveEffectiveFaction(victim, game)),
                attack.forced(),
                SparkTraitsApi.isTerminalDeathReason(reason),
                SparkDlcDeathReasons.BLEED_OUT.equals(reason),
                BarbarianBerserkService.inForm(victim),
                PlayerShopComponent.KEY.get(victim).getBalance())) {
            return ProtectionAnswer.pass();
        }
        try {
            BarbarianBerserkService.start(victim);
        } catch (RuntimeException exception) {
            SparkDLC.LOGGER.error("The Barbarian's berserk form failed to start; the attack stays blocked.", exception);
        }
        return ProtectionAnswer.blocked();
    }

    /**
     * Pure decision for an attack on a Barbarian: whether it is stopped and starts the form.
     * 针对野人所受攻击的纯判定：是否挡下这次攻击并开始形态。
     */
    public static boolean stops(boolean roundActive, boolean victimAlive, boolean otherFactionAttacker, boolean forced,
                                boolean terminalReason, boolean bleedOut, boolean inForm, int coins) {
        return roundActive && victimAlive && otherFactionAttacker && !forced && !terminalReason && !bleedOut && !inForm
                && coins >= BarbarianRules.BERSERK_COINS;
    }
}
