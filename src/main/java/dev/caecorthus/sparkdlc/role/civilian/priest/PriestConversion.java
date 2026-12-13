/*
 * Derived from StarRailExpress PriestHeavenManager (tryTransform, transform) at commit
 * 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.civilian.priest;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesRoleIds;
import dev.caecorthus.sparkdlc.replay.api.SparkReplayApi;
import dev.caecorthus.sparkdlc.role.SparkDlcRoleRegistry;
import dev.caecorthus.sparkdlc.role.special.wraith.runtime.WraithRoleAnnouncementService;
import dev.caecorthus.sparkdlc.round.settlement.SettlementExclusions;
import dev.caecorthus.sparkdlc.timestop.api.TimeStops;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.trait.api.TraitIds;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.event.RoleAssigned;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.game.gamemode.MurderGameMode;
import dev.doctor4t.wathe.util.ShopUtils;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * The Time Keeper → Priest conversion ("当对局只剩该钟表匠与一名平民时，钟表匠会化为神父"; owner 2026-12-09: the trait belongs to
 * the Time Keeper).
 *
 * <p><b>When.</b> In an ACTIVE murder round that has had no Priest sequence yet: exactly one living player whose REAL
 * role ({@code getRole}, never {@code isRole}: a Black Raven or a Coroner acting as a Time Keeper is not one) is the
 * NoellesRoles Time Keeper, who holds 神的使命 and is on the civilian side, and exactly one other living civilian. The
 * other civilians are counted the way the round's own census counts them ({@code EffectiveWinService#checkWin}):
 * playing and alive, with a role, not excluded from settlement, an effective civilian (Conscience counts, Impostor
 * does not). Checked once per second by {@link PriestHeavenService} and at the moment another result would end the
 * round.</p>
 *
 * <p><b>How.</b> The living-player role change of the house (the Rival Blades' killer choice, the Refugee's revival):
 * the trait is spent first; the role is written under the replay cause {@link PriestRules#CONVERSION_CAUSE} and
 * checked; {@code RoleAssigned} fires; the shop is rebuilt for the new role with the balance kept; traits the new role
 * could not hold are swapped; the new role is announced to the player. No item is taken (iron rule: the Time Keeper's
 * Dying Watch stays in the hands that hold it).</p>
 *
 * 计时员 → 神父的转变（“当对局只剩该钟表匠与一名平民时，钟表匠会化为神父”；所有者 2026-12-09：该词条属于计时员）。
 *
 * <p><b>时机。</b>在尚未出现过神父流程的进行中（ACTIVE）谋杀对局里：恰好一名存活玩家的真实职业（{@code getRole}，从不使用
 * {@code isRole}：扮演计时员的黑羽鸦或验尸官不算）是 NoellesRoles 的计时员、持有“神的使命”且属于平民一方，并且恰好还有一名其他
 * 存活平民。其他平民按对局自身的统计方式计数（{@code EffectiveWinService#checkWin}）：在局且存活、有身份、未被结算排除、是有效
 * 平民（善良算，内鬼不算）。由 {@link PriestHeavenService} 每秒检查一次，并在其他结果即将结束对局的那一刻检查。</p>
 *
 * <p><b>做法。</b>本模组统一的存活玩家换身份步骤（对立双刃的杀手选择、难民的复活）：先消耗词条；在回放原因
 * {@link PriestRules#CONVERSION_CAUSE} 下写入身份并复核；触发 {@code RoleAssigned}；按新身份重建商店并保留余额；替换新身份无法
 * 持有的词条；向该玩家公告新身份。不拿走任何物品（铁令：计时员的濒毁怀表留在持有者手里）。</p>
 */
public final class PriestConversion {
    private PriestConversion() {
    }

    /**
     * Converts the Time Keeper and starts the sequence if the census says so; false (and nothing changed) otherwise.
     * 人数符合时转变计时员并开始流程；否则返回 false，不做任何改变。
     */
    public static boolean tryConvert(ServerWorld world) {
        if (world == null || !PriestHeavenService.canStartSequence(world)) {
            return false;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        if (game.getGameStatus() != GameWorldComponent.GameStatus.ACTIVE
                || !(game.getGameMode() instanceof MurderGameMode)) {
            return false;
        }
        ServerPlayerEntity keeper = findConvertibleTimeKeeper(world, game);
        return keeper != null && convert(world, game, keeper);
    }

    /**
     * The Time Keeper the census would convert right now, or null. Pure read.
     * 按当前人数会被转变的计时员；没有则为 null。纯读取。
     */
    static @Nullable ServerPlayerEntity findConvertibleTimeKeeper(ServerWorld world, GameWorldComponent game) {
        ServerPlayerEntity keeper = null;
        int keepers = 0;
        int otherCivilians = 0;
        for (ServerPlayerEntity player : world.getPlayers()) {
            if (!GameFunctions.isPlayerPlayingAndAlive(player) || !game.hasAnyRole(player)) {
                continue;
            }
            Role role = game.getRole(player);
            boolean civilian = !SettlementExclusions.isExcluded(game, player.getUuid())
                    && SparkTraitsApi.isEffectiveCivilian(role, player);
            if (civilian && !player.isSpectator() && NoellesRoleIds.isTimekeeper(role)
                    && SparkTraitsApi.hasActiveTrait(player, TraitIds.GODS_MISSION)) {
                keepers++;
                keeper = player;
            } else if (civilian) {
                otherCivilians++;
            }
        }
        return PriestRules.canConvert(keepers, otherCivilians) ? keeper : null;
    }

    private static boolean convert(ServerWorld world, GameWorldComponent game, ServerPlayerEntity keeper) {
        // The trait is spent first: whatever happens next, it never fires twice.
        // 先消耗词条：无论之后发生什么，它都不会触发第二次。
        List<Identifier> active = new ArrayList<>(SparkTraitsApi.getActiveTraitIds(keeper));
        if (active.remove(TraitIds.GODS_MISSION)) {
            List<Identifier> revealed = new ArrayList<>(SparkTraitsApi.getRevealedTraitIds(keeper));
            revealed.remove(TraitIds.GODS_MISSION);
            SparkTraitsApi.restoreActiveTraitsForRuntime(keeper, active, revealed);
        }
        Role priest = SparkDlcRoleRegistry.priest();
        SparkReplayApi.withRoleChangeCause(PriestRules.CONVERSION_CAUSE, (UUID) null,
                () -> game.addRole(keeper, priest));
        if (game.getRole(keeper) != priest) {
            SparkDLC.LOGGER.warn("Time Keeper {} could not become the Priest", keeper.getUuid());
            return false;
        }
        try {
            RoleAssigned.EVENT.invoker().assignRole(keeper, priest);
        } catch (RuntimeException exception) {
            // The role is committed: log the listener failure, never undo. / 身份已提交：记录监听器故障，绝不撤销。
            SparkDLC.LOGGER.error("Priest conversion committed but a role-assignment listener failed for {}",
                    keeper.getUuid(), exception);
        }
        // A Time Keeper moves in Dio's time stops, the Priest does not (owner 2026-12-12). The mover rules are asked only
        // when a stop starts, so a Time Keeper who converts inside one (Dio's kill brought the census down) freezes now.
        // 计时员能在迪奥的时停中行动，神父不能（所有者 2026-12-12）。可行动规则只在时停开始时询问，因此在时停中转变的计时员
        // （迪奥的击杀使人数降到门槛）此刻冻结。
        TimeStops.revokeMovement(keeper);
        PlayerShopComponent shop = PlayerShopComponent.KEY.get(keeper);
        shop.initializeShop(ShopUtils.getShopEntriesForPlayer(keeper));
        game.sync();
        shop.sync();
        SparkTraitsApi.replaceTraitsIneligibleForCurrentRole(keeper, (lost, gained) -> {
        });
        WraithRoleAnnouncementService.announceCurrentRole(keeper);
        PriestReplay.recordMissionFired(keeper);
        PriestHeavenService.begin(world, keeper);
        return true;
    }
}
