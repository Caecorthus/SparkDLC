package dev.caecorthus.sparkdlc.role.neutral.stowaway;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.attack.api.Attack;
import dev.caecorthus.sparkdlc.attack.api.ProtectionAnswer;
import dev.caecorthus.sparkdlc.attack.api.Protections;
import dev.caecorthus.sparkdlc.compat.wathe.WathePsychoArmourCompat;
import dev.caecorthus.sparkdlc.SparkDlcFactions;
import dev.caecorthus.sparkdlc.component.WitchPlayerComponent;
import dev.caecorthus.sparkdlc.faction.api.FactionIds;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.role.civilian.judge.JudgeKillAttribution;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.index.WatheSounds;
import dev.doctor4t.wathe.record.GameRecordManager;
import dev.doctor4t.wathe.record.GameRecordTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/** Rewards the effective faction of the responsible killer after a camouflaged Stowaway's real death.
 * 变色偷渡客真正死亡后，按责任凶手的有效阵营发放奖励。 */
public final class StowawayKillRewardService {
    private static final int BONUS = 50;
    /** The earned shield's protection id, also the replay's shield source. / 奖励护盾的保护 id，也是回放中的护盾来源。 */
    public static final Identifier EARNED_SHIELD_PROTECTION = SparkDLC.id("stowaway_earned_shield");

    private StowawayKillRewardService() {}

    public static void afterConfirmedDeath(ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer,
            boolean wasCamouflaged) {
        GameWorldComponent game = GameWorldComponent.KEY.get(victim.getWorld());
        if (!game.isPlayerDead(victim.getUuid()) || SparkTraitsApi.isLastStandDeathIntercepted(victim)) return;
        StowawayPlayerComponent.KEY.get(victim).clear();
        if (!wasCamouflaged) return;
        var responsibleId = JudgeKillAttribution.committedResponsible(victim);
        ServerPlayerEntity responsible = responsibleId == null || killer != null && responsibleId.equals(killer.getUuid())
                ? killer : victim.getServerWorld().getServer().getPlayerManager().getPlayer(responsibleId);
        if (responsible == null || responsible == victim || responsible.getWorld() != victim.getWorld()) return;

        Identifier faction = SparkFactionApi.resolveEffectiveFaction(responsible, game);
        if (FactionIds.CIVILIAN.equals(faction)) {
            StowawayPlayerComponent.KEY.get(responsible).addShield();
            responsible.sendMessage(Text.translatable("message.sparkdlc.stowaway.bounty_shield"), true);
        } else if (SparkDlcFactions.WITCH.equals(faction)) {
            PlayerShopComponent.KEY.get(responsible).addToBalance(BONUS);
            WitchPlayerComponent.KEY.get(responsible).addMana(BONUS);
            responsible.sendMessage(Text.translatable("message.sparkdlc.stowaway.bounty_witch", BONUS, BONUS), true);
        } else if (FactionIds.KILLER.equals(faction) || SparkDlcFactions.JIAHAO.equals(faction)) {
            PlayerShopComponent.KEY.get(responsible).addToBalance(BONUS);
            responsible.sendMessage(Text.translatable("message.sparkdlc.stowaway.bounty_gold", BONUS), true);
        }
    }

    /**
     * Registers the earned shield as a protection ({@link #answerHit}). Called once, from
     * {@code SparkDLC#registerProtections}, which decides its place in the order.
     * 把奖励护盾注册为一项保护（{@link #answerHit}）。只由 {@code SparkDLC#registerProtections} 调用一次，由它决定其在顺序中的位置。
     */
    public static void registerHitShield() {
        Protections.registerShield(EARNED_SHIELD_PROTECTION, StowawayKillRewardService::answerHit);
    }

    /**
     * The earned shield's answer to an attack, the same in both damage modes: layers asked at Wathe's psycho-armour
     * step ({@code WathePsychoArmourCompat.answerAtStep}) without starting a psycho or changing the player's look. An
     * attack that passes the step (forced, the Ceremonial Sword, a reason that pierces the psycho armour) passes them
     * unspent; otherwise one layer is spent ({@code absorbed}), and a piercing attack goes on through it on its pierce
     * budget. In classic mode its hook ({@code GameFunctionsStowawayShieldMixin}, at the step) asks it through
     * {@code ClassicProtection}.
     * 奖励护盾对一次攻击的答复，两种伤害模式相同：在 Wathe 疯魔护甲结算点被询问的护盾层（{@code WathePsychoArmourCompat.answerAtStep}），
     * 不进入疯魔也不改变外观。通过该结算点的攻击（强制、仪礼剑、穿透疯魔护甲的死因）不消耗地通过；否则消耗一层（{@code absorbed}），
     * 带穿透的攻击凭其穿透额度穿过它继续。原模式下其钩子（{@code GameFunctionsStowawayShieldMixin}，位于该结算点）经
     * {@code ClassicProtection} 询问它。
     */
    static ProtectionAnswer answerHit(Attack attack) {
        return WathePsychoArmourCompat.answerAtStep(attack, () -> spendShield(attack), false);
    }

    private static boolean spendShield(Attack attack) {
        ServerPlayerEntity victim = attack.victim();
        if (GameWorldComponent.KEY.get(victim.getWorld()).getGameStatus() != GameWorldComponent.GameStatus.ACTIVE) return false;
        var state = StowawayPlayerComponent.KEY.get(victim);
        if (!state.consumeShield()) return false;
        victim.sendMessage(Text.translatable("message.sparkdlc.stowaway.shield_blocked", state.shieldLayers()), true);
        victim.playSoundToPlayer(WatheSounds.ITEM_PSYCHO_ARMOUR, SoundCategory.MASTER, 5.0F, 1.0F);
        var event = GameRecordManager.event(GameRecordTypes.SHIELD_BLOCKED)
                .actor(victim).put("source", EARNED_SHIELD_PROTECTION.toString())
                .put("death_reason", attack.deathReason().toString())
                .putInt("armour_remaining", state.shieldLayers());
        if (attack.killer() != null) event.target(attack.killer());
        event.record();
        return true;
    }
}
