package dev.caecorthus.sparkdlc.role.neutral.rivalblades;

import dev.caecorthus.sparkdlc.SparkDlcFactions;
import dev.caecorthus.sparkdlc.faction.api.FactionGunPunishmentPolicy;
import dev.caecorthus.sparkdlc.faction.api.FactionIds;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.role.civilian.veteran.InnocentKnifeKillRules;
import dev.caecorthus.sparkdlc.role.jiahao.insider.JiahaoTeamWinRules;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalDuelWorldComponent.Choice;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalDuelWorldComponent.Duellist;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalDuelWorldComponent.Phase;
import dev.caecorthus.sparkdlc.round.settlement.SettlementExclusions;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.trait.api.TraitIds;
import dev.doctor4t.wathe.cca.GameRoundEndComponent;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.tag.WatheItemTags;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

/**
 * Which side a Rival Blades is on, for wins, settlement and friendly fire (owner 2026-12-08, "你的存在不会影响其它独立胜利职业
 * 的胜负"; "选择平民或中立阵营……选择中立阵营时还会与最终独立胜利者一同获胜"; decision 8: after the civilian choice 小脑 applies like
 * to any good player).
 * <ul>
 *   <li>Settlement: only Witch and Team Jiahao picks count as living members of their side (owner 2026-12-24).
 *   Other holders stay out of settlement; the killer choice changes the role to Wathe's Killer.</li>
 *   <li>The civilian choice: the effective faction becomes {@link FactionIds#CIVILIAN} (one resolver, no role change:
 *   the role keeps its duel state, its 「角争」 and its row), so every "good player" rule of the mod sees a good player.
 *   The gun is the exception (owner 2026-12-12, "对立双刃应该不会掉枪"): a gun-punishment policy clears every Rival
 *   Blades shooter, so Wathe's revolver never drops nor kills him for shooting an innocent, whatever the phase or pick;
 *   {@code GameFunctionsRivalBladesGunDropMixin} keeps his guns out of the death drop. Melee weapons that judge 小脑
 *   themselves call {@link #punishesFriendlyFire} / {@link #innocentKillPunishment} (the blank longblade).</li>
 *   <li>Witch and Team Jiahao picks share only their chosen team's win without occupying a team role.</li>
 *   <li>Round end: a civilian-choice row wins with PASSENGERS / TIME; a neutral-choice row wins with an independent win
 *   (Wathe's NEUTRAL or LOOSE_END with another winner, or a custom faction's win as a co-winner); an undecided or
 *   DUELING row wins nothing (StarRailExpress: no timeout, no default).</li>
 * </ul>
 *
 * 对立双刃在胜负、结算与误伤上属于哪一方（所有者 2026-12-08：“你的存在不会影响其它独立胜利职业的胜负”；“选择平民或中立阵营……
 * 选择中立阵营时还会与最终独立胜利者一同获胜”；决定 8：选择平民后与任何好人一样适用小脑）。
 * <ul>
 *   <li>结算：仅选择魔女或嘉豪时计为该方存活成员（所有者 2026-12-24）。其他双刃仍不计入结算；选择杀手则改为 Wathe 杀手。</li>
 *   <li>选择平民：有效阵营变为 {@link FactionIds#CIVILIAN}（一个解析器，不改职业：职业保留其决斗状态、「角争」与表中的行），因此
 *   模组里每条“好人”规则都把他看作好人。枪是例外（所有者 2026-12-12，“对立双刃应该不会掉枪”）：一条枪罚策略豁免所有对立双刃开枪者，
 *   因此无论处于哪个阶段、选了哪一边，他用 Wathe 左轮射杀无辜者既不掉枪也不赔命；{@code GameFunctionsRivalBladesGunDropMixin}
 *   让他的枪不在死亡时掉落。自行判定小脑的近战武器调用 {@link #punishesFriendlyFire} / {@link #innocentKillPunishment}（白板长刀）。</li>
 *   <li>选魔女或嘉豪只随所选阵营获胜，不占用该阵营的职业名额。</li>
 *   <li>对局结束：选平民的行随 PASSENGERS / TIME 获胜；选中立的行随独立胜利获胜（Wathe 的 NEUTRAL 或 LOOSE_END 且另有胜者，
 *   或自定义阵营胜利时作为共同赢家）；未选择或仍在决斗的行什么也赢不到（StarRailExpress：没有超时、没有默认）。</li>
 * </ul>
 */
public final class RivalBladesFactions {
    private static boolean registered;

    private RivalBladesFactions() {
    }

    static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        SettlementExclusions.registerConditionalRole(RivalBladesRules.ROLE_ID, player -> {
            Identifier pick = chosenFaction(player, GameWorldComponent.KEY.get(player.getWorld()));
            return !SparkDlcFactions.WITCH.equals(pick) && !SparkDlcFactions.JIAHAO.equals(pick);
        });
        SparkFactionApi.registerEffectiveFactionResolver((player, game, current) -> chosenFaction(player, game));
        // A Rival Blades never drops the gun (owner 2026-12-12, "对立双刃应该不会掉枪"): whatever his phase or pick, shooting
        // an innocent with Wathe's revolver is never punished. The killer pick is a real Killer and no longer this role.
        // 对立双刃永不掉枪（所有者 2026-12-12，“对立双刃应该不会掉枪”）：无论处于哪个阶段、选了哪一边，用 Wathe 左轮射杀无辜者都
        // 不受惩罚。选择杀手者已是真正的杀手，不再是该职业。
        SparkFactionApi.registerGunPunishmentPolicy((player, subject, game) ->
                subject == FactionGunPunishmentPolicy.Subject.SHOOTER
                        && RivalBladesRules.isRivalBlades(game.getRole(player)) ? Boolean.FALSE : null);
        // Offline winners have no effective-faction lookup. Their round rows still carry the pick.
        // 离线胜者无法查询有效阵营，仍按本局决斗表里的选择结算。
        SparkFactionApi.registerFactionCoWinnerRule((world, game, faction, winners) -> {
            for (Duellist row : RivalDuelWorldComponent.KEY.get(world).duellists()) {
                if (row.phase() == Phase.WON_DECIDED && (row.chosen() == Choice.NEUTRAL
                        || row.chosen() == Choice.WITCH && SparkDlcFactions.WITCH.equals(faction)
                        && RivalBladesRules.isRivalBlades(game.getRole(row.id())))) {
                    winners.add(row.id());
                }
            }
        });
    }

    /**
     * Server: whether Wathe's death drop keeps {@code stack} on {@code victim}: any gun of a Rival Blades (owner
     * 2026-12-12, "对立双刃应该不会掉枪"), so the duel's revolver never lands on the floor for a bystander.
     * 服务端：Wathe 的死亡掉落是否把 {@code stack} 留在 {@code victim} 身上：对立双刃的任何枪（所有者 2026-12-12，
     * “对立双刃应该不会掉枪”），决斗的左轮因此不会掉在地上被旁人捡走。
     */
    public static boolean keepsGunOnDeath(ItemStack stack, PlayerEntity victim) {
        return stack.isIn(WatheItemTags.GUNS)
                && RivalBladesRules.isRivalBlades(GameWorldComponent.KEY.get(victim.getWorld()).getRole(victim));
    }

    /**
     * A pick changes alignment, not the role's kit. The duel row outlives a later role change.
     * 选边只改变阵营，不授予该方职业装备。后续换身份不会清除决斗记录。
     */
    public static @Nullable Identifier chosenFaction(PlayerEntity player, GameWorldComponent game) {
        if (!RivalBladesRules.isRivalBlades(game.getRole(player))) {
            return null;
        }
        Duellist row = RivalDuelWorldComponent.entry(player);
        if (row == null || row.phase() != Phase.WON_DECIDED) {
            return null;
        }
        return switch (row.chosen()) {
            case CIVILIAN -> FactionIds.CIVILIAN;
            case WITCH -> SparkDlcFactions.WITCH;
            case JIAHAO -> SparkDlcFactions.JIAHAO;
            default -> null;
        };
    }

    /** Both sides: a winner who chose the civilian side. / 两端通用：选择了平民阵营的胜者。 */
    public static boolean choseCivilian(@Nullable PlayerEntity player) {
        return player != null
                && FactionIds.CIVILIAN.equals(chosenFaction(player, GameWorldComponent.KEY.get(player.getWorld())));
    }

    /**
     * Server: whether a kill of an innocent by {@code attacker} is punished with 小脑, as for any good player: its
     * effective faction is the civilians' (a civilian role, or a Rival Blades winner who chose the civilian side). For a
     * melee weapon that judges 小脑 itself (the blank longblade); Wathe's revolver never punishes the role (gun policy).
     * 服务端：{@code attacker} 杀死无辜者是否与任何好人一样受小脑惩罚：其有效阵营为平民（平民职业，或选择了平民阵营的对立双刃
     * 胜者）。供自行判定小脑的近战武器使用（白板长刀）；Wathe 左轮从不惩罚该职业（枪罚策略）。
     */
    public static boolean punishesFriendlyFire(@Nullable PlayerEntity attacker) {
        return attacker != null && !attacker.isCreative()
                && FactionIds.CIVILIAN.equals(SparkFactionApi.resolveEffectiveFaction(attacker,
                GameWorldComponent.KEY.get(attacker.getWorld())));
    }

    /**
     * Server: the 小脑 consequence of a melee blow, read BEFORE the blow (the trait feature clears the victim's traits
     * when it dies), to hand to {@code BodyHit.Builder.whenVictimDies}: after a real death of an effectively innocent
     * victim ({@link InnocentKnifeKillRules}), a living good attacker ({@link #punishesFriendlyFire}) dies of
     * {@code wathe:shot_innocent}; never for a wound, a blow a shield took, or an attacker already dead.
     * 服务端：一次近战攻击的小脑后果，在出手之前读取（死者死亡时词条功能会清空其词条），交给
     * {@code BodyHit.Builder.whenVictimDies}：有效无辜的受害者确实死亡后（{@link InnocentKnifeKillRules}），存活的好人攻击者
     * （{@link #punishesFriendlyFire}）死于 {@code wathe:shot_innocent}；伤势、被护盾接下的攻击或已死亡的攻击者都不会。
     */
    public static Runnable innocentKillPunishment(ServerPlayerEntity attacker, ServerPlayerEntity victim) {
        if (!punishesFriendlyFire(attacker)) {
            return () -> {
            };
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(attacker.getServerWorld());
        InnocentKnifeKillRules.PreKill preKill = InnocentKnifeKillRules.beforeKill(
                game.isInnocent(victim),
                SparkTraitsApi.hasActiveTrait(victim, TraitIds.IMPOSTOR),
                SparkTraitsApi.hasActiveTrait(victim, TraitIds.CONSCIENCE),
                SparkTraitsApi.hasActiveTrait(attacker, TraitIds.IMPOSTOR));
        return () -> {
            if (InnocentKnifeKillRules.shouldPunish(preKill, game.isPlayerDead(victim.getUuid()),
                    GameFunctions.isPlayerPlayingAndAlive(attacker))) {
                GameFunctions.killPlayer(attacker, true, null, GameConstants.DeathReasons.SHOT_INNOCENT, true);
            }
        };
    }

    /**
     * Server, at the round end: completes the rows of Rival Blades in {@code rows} from the duel table of every world of
     * the round, then moves Rival Blades co-winners behind the others (Wathe titles a neutral win with the first
     * winning row). Called by {@code GameRoundEndComponentRivalBladesWinnerMixin} at the HEAD of {@code sync()}, after
     * whichever writer built the rows. Idempotent.
     * 服务端，对局结束时：按本局各世界的决斗表补全 {@code rows} 中对立双刃的行，再把共同获胜的双刃行移到其他行之后（Wathe 用第一条
     * 获胜行作为中立胜利的标题）。由 {@code GameRoundEndComponentRivalBladesWinnerMixin} 在 {@code sync()} 的 HEAD、任一写入方生成
     * 结算行之后调用。可重复执行。
     */
    public static void completeRoundEndRows(Iterable<ServerWorld> worlds, List<GameRoundEndComponent.RoundEndData> rows,
                                            GameFunctions.WinStatus status, @Nullable Identifier customWinner) {
        Map<UUID, Duellist> table = new java.util.HashMap<>();
        for (ServerWorld world : worlds) {
            for (Duellist row : RivalDuelWorldComponent.KEY.get(world).duellists()) {
                table.put(row.id(), row);
            }
        }
        completeRoundEndRows(table, rows, status, customWinner);
    }

    /** Pure settlement from the duel table and Wathe rows. / 按决斗表与 Wathe 结算行判胜。 */
    public static void completeRoundEndRows(Map<UUID, Duellist> table, List<GameRoundEndComponent.RoundEndData> rows,
                                            GameFunctions.WinStatus status, @Nullable Identifier customWinner) {
        if (status == GameFunctions.WinStatus.NONE || rows.isEmpty() || table.isEmpty()) {
            return;
        }
        Identifier independentWinner = customWinner != null ? customWinner : independentWinner(rows, status);
        // Without a native Jiahao seat, Wathe names the surviving Rival Blades directly, ahead of co-winners.
        // 没有原生嘉豪席位时，Wathe 直接指定存活的双刃为胜者，须排在共同胜者之前。
        UUID representative = status == GameFunctions.WinStatus.NEUTRAL && customWinner == null
                && !SparkDlcFactions.JIAHAO.equals(independentWinner) ? winningJiahaoPick(rows, table::get) : null;
        if (representative != null) {
            independentWinner = SparkDlcFactions.JIAHAO;
        }
        List<GameRoundEndComponent.RoundEndData> winners = new ArrayList<>();
        Iterator<GameRoundEndComponent.RoundEndData> iterator = rows.iterator();
        List<GameRoundEndComponent.RoundEndData> rewritten = new ArrayList<>();
        while (iterator.hasNext()) {
            GameRoundEndComponent.RoundEndData row = iterator.next();
            Duellist duel = RivalBladesRules.ROLE_ID.equals(row.role()) ? table.get(row.player().getId()) : null;
            if (duel == null) {
                rewritten.add(row);
                continue;
            }
            boolean wins = winsWith(duel, status, independentWinner);
            GameRoundEndComponent.RoundEndData next = row.isWinner() == wins ? row
                    : new GameRoundEndComponent.RoundEndData(row.player(), row.role(), row.endStatus(), wins);
            if (wins && !duel.id().equals(representative)) {
                winners.add(next);
            } else {
                rewritten.add(next);
            }
        }
        rows.clear();
        rows.addAll(rewritten);
        rows.addAll(winners);
    }

    /** A Jiahao win can be led by a Rival Blades without a team role. / 未发放嘉豪职业时，双刃也能领衔嘉豪胜利。 */
    public static @Nullable UUID winningJiahaoPick(List<GameRoundEndComponent.RoundEndData> rows,
                                                   Function<UUID, Duellist> lookup) {
        for (GameRoundEndComponent.RoundEndData row : rows) {
            if (row.isWinner() && RivalBladesRules.ROLE_ID.equals(row.role())
                    && row.endStatus() == GameRoundEndComponent.PlayerEndStatus.ALIVE) {
                Duellist duel = lookup.apply(row.player().getId());
                if (duel != null && duel.phase() == Phase.WON_DECIDED && duel.chosen() == Choice.JIAHAO) {
                    return duel.id();
                }
            }
        }
        return null;
    }

    /** Native team rows take priority over co-winners. / 原生阵营行的优先级高于共同胜者。 */
    private static @Nullable Identifier independentWinner(List<GameRoundEndComponent.RoundEndData> rows,
                                                           GameFunctions.WinStatus status) {
        if (status != GameFunctions.WinStatus.NEUTRAL && status != GameFunctions.WinStatus.LOOSE_END) {
            return null;
        }
        Identifier winner = null;
        for (GameRoundEndComponent.RoundEndData row : rows) {
            if (!row.isWinner() || RivalBladesRules.ROLE_ID.equals(row.role())) {
                continue;
            }
            if (JiahaoTeamWinRules.Kind.of(row.role()) != null) {
                return SparkDlcFactions.JIAHAO;
            }
            winner = FactionIds.NEUTRAL;
        }
        return winner;
    }

    /**
     * Pure: whether a Rival Blades row wins with the round's result. / 纯规则：对立双刃的行是否随本局结果获胜。
     */
    public static boolean winsWith(Duellist row, GameFunctions.WinStatus status, @Nullable Identifier winner) {
        if (row.phase() != Phase.WON_DECIDED) {
            return false;
        }
        return switch (row.chosen()) {
            case CIVILIAN -> status == GameFunctions.WinStatus.PASSENGERS || status == GameFunctions.WinStatus.TIME;
            case WITCH -> status == GameFunctions.WinStatus.NEUTRAL && SparkDlcFactions.WITCH.equals(winner);
            case JIAHAO -> status == GameFunctions.WinStatus.NEUTRAL && SparkDlcFactions.JIAHAO.equals(winner);
            case NEUTRAL -> winner != null && (status == GameFunctions.WinStatus.NEUTRAL
                    || status == GameFunctions.WinStatus.LOOSE_END);
            // The killer choice is the real Killer role: its row carries that role, not this one.
            // 杀手选择是真正的杀手职业：其行记录的是该职业，而不是本职业。
            case KILLER -> status == GameFunctions.WinStatus.KILLERS;
            case NONE -> false;
        };
    }

    /**
     * Server: the living players other than {@code winner} by side, for the faction screen (spec §8.4): the effective
     * faction decides (killers, civilians, everyone else neutral); another Rival Blades counts by its chosen side,
     * undecided ones as neutral. / 服务端：阵营界面用的、除 {@code winner} 外按阵营分的存活人数（规格 §8.4）：按有效阵营（杀手、
     * 平民，其余都算中立）；其他对立双刃按其所选阵营计算，未选择的算中立。
     */
    static int[] livingCounts(ServerWorld world, ServerPlayerEntity winner) {
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        int civilians = 0;
        int killers = 0;
        int neutrals = 0;
        for (ServerPlayerEntity player : world.getPlayers()) {
            if (player == winner || !GameFunctions.isPlayerPlayingAndAlive(player)) {
                continue;
            }
            Duellist row = RivalDuelWorldComponent.entry(player);
            if (row != null && game.getRole(player) != null && RivalBladesRules.isRivalBlades(game.getRole(player))) {
                switch (row.chosen()) {
                    case CIVILIAN -> civilians++;
                    case KILLER -> killers++;
                    default -> neutrals++;
                }
                continue;
            }
            var faction = SparkFactionApi.resolveEffectiveFaction(player, game);
            if (FactionIds.KILLER.equals(faction)) {
                killers++;
            } else if (FactionIds.CIVILIAN.equals(faction)) {
                civilians++;
            } else {
                neutrals++;
            }
        }
        return new int[]{civilians, killers, neutrals};
    }
}
