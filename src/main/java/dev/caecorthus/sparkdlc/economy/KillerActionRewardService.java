package dev.caecorthus.sparkdlc.economy;

import dev.caecorthus.sparkdlc.role.killer.blackraven.disguise.BlackRavenDisguiseEconomy;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

/**
 * Pays the killer side for sabotage work (owner, 2026-12-04; amounts 2026-12-10): +25 for prying a junction box
 * open, +25 for hacking one, +25 for triggering a sabotage ({@link KillerActionRewardRules}). A completed
 * killer-channel link pays nothing (owner, 2026-12-10). Server thread only.
 * 杀手阵营的破坏收入（所有者，2026-12-04；金额 2026-12-10）：撬开接线箱 +25，入侵接线箱 +25，触发一次破坏 +25。完成杀手
 * 频道互认不发放金币（所有者，2026-12-10）。仅限服务端线程。
 *
 * <p>Only living genuine killer-team members are paid ({@link KillerTeamEconomyService#isLivingMember}); an Undercover
 * on the killer network earns nothing here (its own hack reward is {@code UndercoverService.onHackCompleted}). Each
 * reward goes to the personal wallet only and never feeds the team purse: a purse that grew when a teammate pried or
 * hacked, but not when an Undercover did, would expose the Undercover.
 * 只向存活的真实杀手阵营成员发放；杀手网络里的卧底在此一无所得（它自己的入侵奖励见 UndercoverService.onHackCompleted）。每笔
 * 奖励只进入个人钱包，从不计入团队资金：若队友撬箱或入侵时团队资金增长，而卧底这样做时不增长，卧底就会暴露。</p>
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
