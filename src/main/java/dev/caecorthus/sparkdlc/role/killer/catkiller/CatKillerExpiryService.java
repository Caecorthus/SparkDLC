/*
 * Derived from StarRailExpress BounsRoles (CAT_KILLER.onPsychoOver) at commit eaabe9d (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.killer.catkiller;

import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.util.SparkPlayers;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.api.event.PsychoModeEvents;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerPsychoComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * A Cat Killer dies when its psycho mode ends (owner 2026-12-09, StarRailExpress {@code onPsychoOver}): death reason
 * {@link SparkDlcDeathReasons#CAT_KILLER_EXPIRED}, no killer, a death of the role's own rule and no attack (listed in
 * {@code gradle/verify/damage-parity.gradle}). As Natsume's mania expiry, the closest precedent, it is a forced kill
 * (Wathe's kill-cancelling listeners and the psycho armour cannot stop it) with a SparkTraits terminal death reason (no
 * trait death-saver takes it over); StarRailExpress also force-killed a Cat Killer its plain kill had left alive.
 *
 * <p>Wathe ends a psycho mode inside {@code killPlayer} too (a kill that pierces or finds no armour left stops it
 * before the victim is marked dead), and on every reset. So {@code ON_PSYCHO_END} only notes the Cat Killer, and the
 * death is settled at the end of the server tick, only for one who is then still a living Cat Killer in an ACTIVE round
 * with no psycho running: a psycho end caused by its own death or by a round reset never kills twice, and the real
 * death keeps its reason.</p>
 *
 * 猫娘杀手的狂暴结束即死亡（所有者 2026-12-09，StarRailExpress {@code onPsychoOver}）：死因 {@link SparkDlcDeathReasons#CAT_KILLER_EXPIRED}，
 * 没有击杀者，是职业自身规则造成的死亡而非攻击（列于 {@code gradle/verify/damage-parity.gradle}）。与最接近的先例夏目安安的狂乱到期
 * 一样，它是强制击杀（Wathe 取消击杀的监听与狂暴护甲都挡不住），死因登记为 SparkTraits 终结死因（不会被任何词条的免死接管）；
 * StarRailExpress 也会对普通击杀后仍存活的猫娘杀手再强制击杀。
 *
 * <p>Wathe 也会在 {@code killPlayer} 内部结束狂暴（穿透护甲或护甲已耗尽的击杀会在受害者被标记死亡之前停止狂暴），每次重置时也会。
 * 因此 {@code ON_PSYCHO_END} 只记下这名猫娘杀手，死亡在服务器刻末结算，且只针对届时仍是 ACTIVE 回合中存活、没有狂暴在进行的猫娘
 * 杀手：由其自身死亡或回合重置引起的狂暴结束绝不会杀两次，真正的死亡保留其死因。</p>
 */
public final class CatKillerExpiryService {
    /** Cat Killers whose psycho mode ended this tick; server thread only. / 本刻狂暴结束的猫娘杀手；仅服务端线程。 */
    private static final Set<ServerPlayerEntity> ENDED = new LinkedHashSet<>();
    private static boolean registered;

    private CatKillerExpiryService() {
    }

    static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        PsychoModeEvents.ON_PSYCHO_END.register((player, type) -> {
            if (CatKillerRules.isCatKiller(GameWorldComponent.KEY.get(player.getWorld()).getRole(player))) {
                ENDED.add(player);
            }
        });
        ServerTickEvents.END_SERVER_TICK.register(CatKillerExpiryService::settle);
        GameEvents.ON_FINISH_INITIALIZE.register((world, game) -> ENDED.clear());
        GameEvents.ON_FINISH_FINALIZE.register((world, game) -> ENDED.clear());
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> ENDED.clear());
        ServerLifecycleEvents.SERVER_STARTING.register(server ->
                SparkTraitsApi.registerTerminalDeathReason(SparkDlcDeathReasons.CAT_KILLER_EXPIRED));
    }

    /**
     * End of the server tick: every noted Cat Killer that is still a living Cat Killer of an ACTIVE round with no psycho
     * running dies of the expiry. / 服务器刻末：每名被记下、届时仍是 ACTIVE 回合中存活且没有狂暴在进行的猫娘杀手因到期而死。
     */
    static void settle(MinecraftServer server) {
        if (ENDED.isEmpty()) {
            return;
        }
        List<ServerPlayerEntity> ended = new ArrayList<>(ENDED);
        ENDED.clear();
        for (ServerPlayerEntity player : ended) {
            if (player.getServer() != server || server.getPlayerManager().getPlayer(player.getUuid()) != player) {
                continue;
            }
            GameWorldComponent game = GameWorldComponent.KEY.get(player.getWorld());
            if (CatKillerRules.expires(CatKillerRules.isCatKiller(game.getRole(player)),
                    game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE,
                    SparkPlayers.isLivingParticipant(player),
                    PlayerPsychoComponent.KEY.get(player).getPsychoTicks())) {
                GameFunctions.killPlayer(player, true, null, SparkDlcDeathReasons.CAT_KILLER_EXPIRED, true);
            }
        }
    }
}
