package dev.caecorthus.sparkdlc.economy;

import dev.caecorthus.sparkdlc.role.killer.blackraven.disguise.BlackRavenDisguiseEconomy;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

/**
 * Pays the killer side for sabotage work and tablet links (owner, 2026-12-04; sabotage amounts 2026-12-10): +25 for
 * prying a junction box open, +25 for hacking one, +25 for triggering a sabotage, and for each completed
 * killer-channel link both sides get 150 / opening killer-faction size, rounded up ({@link KillerActionRewardRules}).
 * Server thread only.
 * 杀手阵营的破坏与互认收入（所有者，2026-12-04；破坏金额 2026-12-10）：撬开接线箱 +25，入侵接线箱 +25，触发一次破坏 +25；
 * 每完成一次杀手频道互认，双方各得 150 / 开局杀手阵营人数（向上取整）。仅限服务端线程。
 *
 * <p>Only living genuine killer-team members are paid ({@link KillerTeamEconomyService#isLivingMember}); an Undercover
 * on the killer network earns nothing here (its own hack reward is {@code UndercoverService.onHackCompleted}). Each
 * reward goes to the personal wallet only and never feeds the team purse: a purse that grew when a teammate pried,
 * hacked or linked, but not when an Undercover did, would expose the Undercover. For the same reason a killer is paid
 * for a link whoever the partner is.
 * 只向存活的真实杀手阵营成员发放；杀手网络里的卧底在此一无所得（它自己的入侵奖励见 UndercoverService.onHackCompleted）。每笔
 * 奖励只进入个人钱包，从不计入团队资金：若队友撬箱、入侵或互认时团队资金增长，而卧底这样做时不增长，卧底就会暴露。出于同一
 * 原因，杀手完成互认时无论对方是谁都会得到奖励。</p>
 *
 * <p>A disguised Black Raven's reward goes to its stashed Raven wallet, like every other killer receipt while
 * disguised ({@link BlackRavenDisguiseEconomy#creditKillerIncome}).
 * 伪装中的黑羽鸦的奖励与伪装期间的其他杀手收入一样记入存档中的黑羽鸦钱包。</p>
 */
public final class KillerActionRewardService {
    private KillerActionRewardService() {
    }

    /** {@code player} just pried a junction box open. / player 刚撬开一个接线箱。 */
    public static void onBoxPried(ServerPlayerEntity player) {
        pay(player, KillerActionRewardRules.BOX_PRIED, "message.sparkdlc.killer_reward.box_pried");
    }

    /** {@code player} just hacked a junction box. / player 刚入侵一个接线箱。 */
    public static void onBoxHacked(ServerPlayerEntity player) {
        pay(player, KillerActionRewardRules.BOX_HACKED, "message.sparkdlc.killer_reward.box_hacked");
    }

    /** {@code player} just triggered a sabotage. / player 刚触发一次破坏。 */
    public static void onSabotageTriggered(ServerPlayerEntity player) {
        pay(player, KillerActionRewardRules.SABOTAGE_TRIGGERED, "message.sparkdlc.killer_reward.sabotage_triggered");
    }

    /**
     * {@code a} and {@code b} just completed a killer-channel link; each pair links once per round.
     * a 与 b 刚完成杀手频道互认；每对玩家每局只会互认一次。
     */
    public static void onLinked(ServerPlayerEntity a, ServerPlayerEntity b) {
        int amount = KillerActionRewardRules.linkReward(
                KillerTeamEconomyWorldComponent.KEY.get(a.getServerWorld()).openingKillerFaction());
        pay(a, amount, "message.sparkdlc.killer_reward.linked");
        pay(b, amount, "message.sparkdlc.killer_reward.linked");
    }

    private static void pay(ServerPlayerEntity player, int amount, String messageKey) {
        if (amount <= 0 || !KillerTeamEconomyService.isLivingMember(player)) {
            return;
        }
        PlayerShopComponent shop = PlayerShopComponent.KEY.get(player);
        KillerTeamIncomeScope.withoutContribution(() -> {
            if (!BlackRavenDisguiseEconomy.creditKillerIncome(shop, amount, false)) {
                shop.addToBalance(amount);
            }
        });
        player.sendMessage(Text.translatable(messageKey, amount).formatted(Formatting.GOLD), false);
    }
}
