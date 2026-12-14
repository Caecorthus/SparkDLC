package dev.caecorthus.sparkdlc.role.killer.hiro;

import dev.caecorthus.sparkdlc.attack.api.DeathCause;
import dev.caecorthus.sparkdlc.component.WitchPlayerComponent;
import dev.caecorthus.sparkdlc.role.civilian.judge.JudgeKillAttribution;
import dev.caecorthus.sparkdlc.role.killer.hiro.witchification.HiroWitchificationRules;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import java.util.UUID;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * 二阶堂希罗's kill mana (owner 2026-12-14: "击杀会加魔力值"): every kill she answers for gives her
 * {@link HiroRules#KILL_MANA}. Paid at {@code KillPlayer.AFTER}, so only for a death Wathe commits: a victim of
 * 死亡回归 who only feigns death pays once, when the feigned death becomes a real one (the settlement replays the kill
 * with her as the killer), and nothing if the victim is revived. Who answers for the death is
 * {@link DeathCause#attacker()} (a bleed-out is the kill of whoever wounded), else Wathe's killer, else the Judge's
 * committed cause. The kills that count are those 魔女化 counts ({@link HiroWitchificationRules#countsKill}): an ACTIVE
 * round, a raw-role Hiro not dead in Wathe, no self-kill, no death the Last Stand trait intercepted. Like every mana
 * reward it may go past the 250 natural cap, which only stops regeneration.
 * 二阶堂希罗的击杀魔力（所有者 2026-12-14：「击杀会加魔力值」）：她负责的每次击杀给她 {@link HiroRules#KILL_MANA} 魔力。
 * 在 {@code KillPlayer.AFTER} 结算，因此只计 Wathe 真正提交的死亡：死亡回归中只是假死的受害者只在假死变为真死时（结算以她为
 * 凶手重放击杀）计一次，被复活则不计。死亡由谁负责取 {@link DeathCause#attacker()}（流血致死算造成伤口者的击杀），否则取
 * Wathe 的凶手，再否则取法官已提交的归因。计入的击杀与魔女化相同（{@link HiroWitchificationRules#countsKill}）：ACTIVE 对局、
 * 在 Wathe 中未死亡的真实身份希罗、不是自杀、不是被背水一战词条拦截的死亡。与所有魔力奖励一样可以超过 250 的自然上限，
 * 该上限只阻止自然恢复。
 */
public final class HiroKillMana {
    private static boolean registered;

    private HiroKillMana() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        KillPlayer.AFTER.register(HiroKillMana::afterKill);
    }

    static void afterKill(ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer, Identifier reason) {
        ServerPlayerEntity hiro = responsible(victim, killer, reason);
        if (hiro == null) {
            return;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(hiro.getServerWorld());
        if (!HiroWitchificationRules.countsKill(
                game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE,
                HiroRules.isHiro(game, hiro) && GameFunctions.isPlayerPlayingAndAlive(hiro),
                hiro == victim,
                SparkTraitsApi.isLastStandDeathIntercepted(victim))) {
            return;
        }
        WitchPlayerComponent mana = WitchPlayerComponent.KEY.get(hiro);
        if (!mana.hasManaSystem()) {
            // A Hiro always has one from her role assignment; kept like the shared mana rewards. / 希罗在分配职业时
            // 就已拥有魔力系统；与共用的魔力奖励一样保留此分支。
            mana.initializeMana();
        }
        mana.addMana(HiroRules.KILL_MANA);
    }

    private static @Nullable ServerPlayerEntity responsible(
            ServerPlayerEntity victim,
            @Nullable ServerPlayerEntity killer,
            Identifier reason
    ) {
        ServerPlayerEntity attacker = reason == null ? null : DeathCause.of(victim, reason).attacker();
        if (attacker != null) {
            return attacker;
        }
        if (killer != null) {
            return killer;
        }
        UUID cause = JudgeKillAttribution.committedResponsible(victim);
        return cause == null || victim.getServer() == null
                ? null
                : victim.getServer().getPlayerManager().getPlayer(cause);
    }
}
