package dev.caecorthus.sparkdlc.item.apprenticewand;

import dev.caecorthus.sparkdlc.item.InnocentKillPunishment;
import dev.caecorthus.sparkdlc.item.firepoker.FirePokerFallAttributionService;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.cca.PlayerPoisonComponent;
import dev.doctor4t.wathe.game.GameConstants;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * The Apprentice Wand's friendly-fire punishment ("小脑") for the two deaths no blow of the wand carries: the Poison
 * spell's Wathe poison running out, and a fall out of the train after the Knockback spell's push. In StarRailExpress
 * both are deaths its {@code XiaoNaoHandler} punishes ({@code poison}, {@code fell_out_of_train}), like the Fireball
 * and the Fire field, whose punishment rides on their own blows. Both are settled in {@code KillPlayer.AFTER} by
 * {@link InnocentKillPunishment#afterDeath}: a caster of the civilian side dies of {@code wathe:shot_innocent} for a
 * victim of the civilian side. It never reads the caster's role (the wand works for whoever holds it).
 * 见习法杖对两种没有出手可依附的死亡的误杀惩罚（“小脑”）：毒术的 Wathe 中毒毒发，以及击退术推人之后的坠车。在 StarRailExpress 中
 * 两者都是其 {@code XiaoNaoHandler} 惩罚的死亡（{@code poison}、{@code fell_out_of_train}），与火球术和火焰领域一样，后两者的惩罚
 * 随它们自己的出手结算。这两种死亡在 {@code KillPlayer.AFTER} 中由 {@link InnocentKillPunishment#afterDeath} 结算：平民一方的
 * 施法者害死平民一方的受害者时，死于 {@code wathe:shot_innocent}。它从不读取施法者的职业（法杖谁拿着谁就能用）。
 *
 * <p>Wathe's poison component keeps the poisoner but not the source, so the spell's accepted poisonings are kept
 * here, victim to caster, until the victim dies or the round ends. A poison death counts when its killer is that
 * caster: a later poisoning by somebody else replaces Wathe's poisoner and is then not the wand's.
 * Wathe 的中毒组件只保留下毒者、不保留毒源，因此毒术真正生效的下毒记录在这里（受害者 → 施法者），直到受害者死亡或对局结束。中毒死亡
 * 的凶手是该施法者时才算数：之后别人的下毒会替换 Wathe 的下毒者，那就不再是法杖的了。</p>
 */
final class ApprenticeWandFriendlyFire {
    /** Victim → the caster whose Poison spell poisoned them. / 受害者 → 以毒术使其中毒的施法者。 */
    private static final Map<UUID, UUID> POISONED = new HashMap<>();
    private static boolean registered;

    private ApprenticeWandFriendlyFire() {
    }

    static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        KillPlayer.AFTER.register(ApprenticeWandFriendlyFire::afterKill);
        GameEvents.ON_FINISH_FINALIZE.register((world, game) -> POISONED.clear());
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> POISONED.clear());
    }

    /**
     * Right after the Poison spell set Wathe's poison on {@code target}: kept only when the poisoning took (a
     * cancelled one leaves another poisoner, or none). / 毒术刚给 {@code target} 设置 Wathe 中毒之后调用：只有下毒确实生效才
     * 记录（被取消的下毒会留下别的下毒者，或没有下毒者）。
     */
    static void poisoned(ServerPlayerEntity caster, ServerPlayerEntity target) {
        PlayerPoisonComponent poison = PlayerPoisonComponent.KEY.get(target);
        if (poison.poisonTicks > 0 && caster.getUuid().equals(poison.poisoner)) {
            POISONED.put(target.getUuid(), caster.getUuid());
        }
    }

    private static void afterKill(@Nullable ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer,
                                  Identifier deathReason) {
        if (victim == null) {
            return;
        }
        UUID poisoner = POISONED.remove(victim.getUuid());
        if (killer == null) {
            return;
        }
        if (isWandDeath(deathReason, killer.getUuid().equals(poisoner),
                FirePokerFallAttributionService.creditedWeaponOfSettlingFall() instanceof ApprenticeWandItem)) {
            InnocentKillPunishment.afterDeath(killer, victim);
        }
    }

    /**
     * Whether a death is one of the wand's two deferred deaths: a poison death whose killer cast the Poison spell on
     * the victim, or a fall out of the train credited to a push by the wand.
     * 一次死亡是否属于法杖的两种延迟死亡之一：凶手曾对受害者施放毒术的中毒死亡，或记给法杖推击的坠车。
     */
    static boolean isWandDeath(Identifier deathReason, boolean killerCastPoisonOnVictim, boolean fallCreditedToWand) {
        if (GameConstants.DeathReasons.POISON.equals(deathReason)) {
            return killerCastPoisonOnVictim;
        }
        return GameConstants.DeathReasons.FELL_OUT_OF_TRAIN.equals(deathReason) && fallCreditedToWand;
    }
}
