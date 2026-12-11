package dev.caecorthus.sparkdlc.item;

import dev.caecorthus.sparkdlc.faction.api.FactionIds;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * The friendly-fire punishment ("小脑") of the items adapted from StarRailExpress that work for whoever holds them: the
 * Apprentice Wand, the Throwing Knife and the Ora Fist. StarRailExpress punishes every death a good player causes to a
 * good player ({@code XiaoNaoHandler}: the killer dies of {@code shot_innocent}), whatever the weapon; here each weapon
 * declares it, and this class is the one rule they share (owner 2026-12-11: the crossover good roles follow
 * StarRailExpress). A holder of the civilian side who really kills a player of the civilian side dies of Wathe's own
 * {@code wathe:shot_innocent}, a non-forced kill as Wathe's revolver punishment is. Sides are the effective factions
 * (an Impostor is a killer, a Conscience killer a civilian), so a killer holding the same item, as Dio with the
 * Throwing Knife, is never punished. It follows a real death only, never a wound, an absorbed or a voided hit, an
 * intercepted Last Stand death or a fake death (owner 2026-11-30).
 * 改编自 StarRailExpress、谁拿着谁就能用的物品的误杀惩罚（“小脑”）：见习法杖、飞刀与欧拉一拳。StarRailExpress 对好人造成好人
 * 死亡的每一种情况都予以惩罚（{@code XiaoNaoHandler}：凶手死于 {@code shot_innocent}），不论凶器；在这里由每件武器自行声明，本类
 * 是它们共用的唯一规则（所有者 2026-12-11：联动好人角色与 StarRailExpress 保持一致）。平民一方的持有者真正杀死平民一方的玩家时，
 * 死于 Wathe 自带的 {@code wathe:shot_innocent}，与 Wathe 左轮的惩罚一样是非强制击杀。阵营取有效阵营（内鬼算杀手，善良的杀手算
 * 平民），因此拿着同一件物品的杀手（如持飞刀的迪奥）永远不受罚。它只跟随真实的死亡，绝不跟随伤势、被吸收或被判无效的受击、
 * 被背水一战拦截的死亡或假死（所有者 2026-11-30）。
 */
public final class InnocentKillPunishment {
    private InnocentKillPunishment() {
    }

    /**
     * For a blow: reads the two sides now, before the blow (the kill clears the victim's traits), and returns what
     * the weapon hands to {@code whenVictimDies}. A null attacker (a kill nobody answers for) owes nothing.
     * 用于一次出手：在出手之前读取双方阵营（击杀会清空受害者的词条），并返回武器交给 {@code whenVictimDies} 的后果。没有攻击者
     * （无人负责的击杀）时不欠任何惩罚。
     */
    public static Runnable before(@Nullable ServerPlayerEntity attacker, ServerPlayerEntity victim) {
        if (attacker == null || attacker == victim) {
            return () -> {
            };
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(victim.getWorld());
        Identifier attackerFaction = SparkFactionApi.resolveEffectiveFaction(attacker, game);
        Identifier victimFaction = SparkFactionApi.resolveEffectiveFaction(victim, game);
        boolean deadBefore = game.isPlayerDead(victim.getUuid());
        return () -> {
            if (applies(attackerFaction, victimFaction, deadBefore, game.isPlayerDead(victim.getUuid()),
                    SparkTraitsApi.isLastStandDeathIntercepted(victim),
                    SparkTraitsApi.isNonFinalKillPending(victim, attacker))) {
                punish(attacker);
            }
        };
    }

    /**
     * For a death no blow carries (a poison that ran out, a fall after a push), from {@code KillPlayer.AFTER}: the
     * victim is dead by then and the sides are read as they are, as the Knight's and the Recruit's listeners read them.
     * 用于没有出手可依附的死亡（毒发、被推后的坠落），在 {@code KillPlayer.AFTER} 中调用：此时受害者已死，阵营按当下读取，与骑士、
     * 新兵的监听器一致。
     */
    public static void afterDeath(@Nullable ServerPlayerEntity killer, ServerPlayerEntity victim) {
        if (killer == null || killer == victim) {
            return;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(victim.getWorld());
        if (applies(SparkFactionApi.resolveEffectiveFaction(killer, game),
                SparkFactionApi.resolveEffectiveFaction(victim, game), false, game.isPlayerDead(victim.getUuid()),
                SparkTraitsApi.isLastStandDeathIntercepted(victim),
                SparkTraitsApi.isNonFinalKillPending(victim, killer))) {
            punish(killer);
        }
    }

    /**
     * The pure rule: civilian side on civilian side, and a death that really happened.
     * 纯规则：平民一方对平民一方，且死亡确实发生。
     */
    public static boolean applies(@Nullable Identifier attackerFaction, @Nullable Identifier victimFaction,
                                  boolean deadBefore, boolean deadAfter, boolean intercepted, boolean nonFinal) {
        return FactionIds.CIVILIAN.equals(attackerFaction) && FactionIds.CIVILIAN.equals(victimFaction)
                && !deadBefore && deadAfter && !intercepted && !nonFinal;
    }

    /** Never twice: an attacker already dead, or out of the round, has nothing left to pay. / 绝不重复：已死或已出局的攻击者无可再付。 */
    private static void punish(ServerPlayerEntity attacker) {
        if (GameFunctions.isPlayerPlayingAndAlive(attacker) && GameFunctions.isPlayerAliveAndSurvival(attacker)) {
            GameFunctions.killPlayer(attacker, true, null, GameConstants.DeathReasons.SHOT_INNOCENT);
        }
    }
}
