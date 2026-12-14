package dev.caecorthus.sparkdlc.gamemode.selfselect;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcFactions;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.faction.api.FactionIds;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.gamemode.DrawPreview;
import dev.caecorthus.sparkdlc.gamemode.dualselect.DualSelectDraw;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectComponent.Seat;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectOpening.Group;
import dev.caecorthus.sparkdlc.mixin.wathe.MurderGameModeAccessor;
import dev.caecorthus.sparkdlc.role.witch.accomplice.variant.AccompliceVariants;
import dev.caecorthus.sparkdlc.trait.api.PlannedRoundTraits;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.RoleSelectionContext;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.ScoreboardRoleSelectorComponent;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import org.agmas.noellesroles.Noellesroles;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * The two draws of a self-select opening. {@link #preview} runs Wathe's own role draw (with every hook the mod adds to
 * it) and the round's trait plan once, ahead of the start, to learn who sits in which group and what each group may
 * pick from; like the dual-select preview it leaves nothing behind (RoleAssigned, role history and committing the
 * traits are skipped while {@link DrawPreview#isPreviewing()} is true; the role map, the game profiles and Wathe's
 * forced-role list are put back in the same call, so no client receives the preview) except the pending trait locks
 * the plan consumed, which live on in the pinned plan. {@link #settle} is the lottery when picks close.
 * <p>
 * 自选开局的两次抽取。{@link #preview} 在开局之前运行一次 Wathe 自己的身份抽取（连同本模组加在其中的全部钩子）与本局的词条规划，
 * 以得知谁在哪个分组、各分组可以从哪些身份中选择；与双选预览一样不留痕迹（{@link DrawPreview#isPreviewing()} 为真期间跳过
 * RoleAssigned、身份历史与词条提交；身份表、对局档案与 Wathe 的强制身份名单在同一次调用内恢复，因此没有客户端会收到预览），唯一的
 * 例外是规划消耗掉的待生效词条锁定，它们保存在固定下来的方案里。{@link #settle} 是选择截止时的抽签。
 */
final class SelfSelectDraw {
    private SelfSelectDraw() {
    }

    static SelfSelectOpening preview(ServerWorld world, GameWorldComponent game, List<ServerPlayerEntity> players) {
        ScoreboardRoleSelectorComponent selector = ScoreboardRoleSelectorComponent.KEY.get(world.getScoreboard());
        Map<Role, List<UUID>> forcedBefore = new LinkedHashMap<>();
        selector.forcedRoles.forEach((role, uuids) -> forcedBefore.put(role, new ArrayList<>(uuids)));
        Map<UUID, Role> rolesBefore = new HashMap<>(game.getRoles());
        Map<UUID, GameProfile> profilesBefore = new HashMap<>(game.getGameProfiles());
        Set<UUID> locked = DualSelectDraw.lockedPlayers(players, forcedBefore);
        try {
            return DrawPreview.run(true, () -> {
                MurderGameModeAccessor.sparkdlc$assignRolesAndGetKillerCount(world, players, game);
                // The trait step of the draw made the round's plan and handed it over (TraitAssignmentAndWinMixin).
                // 抽取中的词条步骤已制定本局方案并交出（TraitAssignmentAndWinMixin）。
                PlannedRoundTraits traits = Objects.requireNonNull(DrawPreview.plannedTraits(),
                        "the preview draw planned no traits");
                // Seats and offers are settled while the preview roles are still in place: appearance rules may read
                // them. / 分组与选项在预览身份仍在时确定：出现条件可能会读取它们。
                return seated(world, game, players, traits, locked,
                        selector.createSelectionContext(world, game, players),
                        new Random(world.getRandom().nextLong()));
            });
        } finally {
            game.getRoles().clear();
            game.getRoles().putAll(rolesBefore);
            game.getGameProfiles().clear();
            game.getGameProfiles().putAll(profilesBefore);
            selector.forcedRoles.clear();
            forcedBefore.forEach((role, uuids) -> selector.forcedRoles.put(role, new ArrayList<>(uuids)));
        }
    }

    /**
     * The opening for the roles the role map holds for {@code players} right now (the preview's): everyone's seat and
     * each group's offer.
     * 根据身份表此刻为 {@code players} 持有的身份（即预览的身份）建立开局阶段：每个人的分组与各分组的选项。
     */
    static SelfSelectOpening seated(ServerWorld world, GameWorldComponent game, List<ServerPlayerEntity> players,
                                    PlannedRoundTraits traits, Set<UUID> locked, RoleSelectionContext context,
                                    Random random) {
        SelfSelectOpening opening = new SelfSelectOpening(world.getRegistryKey(), traits);
        for (ServerPlayerEntity player : players) {
            Role role = game.getRole(player);
            if (role == null || role == WatheRoles.NO_ROLE) {
                continue;
            }
            UUID uuid = player.getUuid();
            opening.dealt.put(uuid, role);
            opening.names.put(uuid, player.getGameProfile().getName());
            opening.anchors.put(uuid, player.getPos());
        }
        seat(opening, locked);
        offer(opening, game, context, random);
        return opening;
    }

    /**
     * Who picks and who only reads. The killers, the Witch faction and Team Jiahao pick; everyone else reads, and so
     * does a member of those three who keeps the dealt role: a killer carrying Conscience (owner 2026-12-14), a player
     * an admin decided for, and the holder of a role that is dealt together with another player's.
     * 谁自选、谁只阅读。杀手、魔女阵营与嘉豪阵营自选；其余玩家只阅读，这三组中保留发到身份的成员也一样：带【善良】的杀手（所有者
     * 2026-12-14）、管理员已替其决定的玩家，以及与其他玩家的身份一同发放的身份的持有者。
     */
    private static void seat(SelfSelectOpening opening, Set<UUID> locked) {
        opening.dealt.forEach((player, role) -> {
            Seat faction = factionSeat(role);
            if (faction.talks()) {
                opening.factions.computeIfAbsent(faction, ignored -> new ArrayList<>()).add(player);
            }
            boolean keeps = locked.contains(player)
                    || faction == Seat.KILLER && (opening.traits.carriesConscience(player) || !isOpenKillerSeat(role));
            opening.seats.put(player, keeps ? Seat.VIEWER : faction);
        });
    }

    /** The group a role belongs to by its base faction; {@link Seat#VIEWER} for every other role. / 按基础阵营判断身份所属的分组；其余身份为 {@link Seat#VIEWER}。 */
    static Seat factionSeat(@Nullable Role role) {
        Identifier faction = role == null ? null : SparkFactionApi.resolveBaseFaction(role);
        if (FactionIds.KILLER.equals(faction)) {
            return Seat.KILLER;
        }
        if (SparkDlcFactions.WITCH.equals(faction)) {
            return Seat.WITCH;
        }
        return SparkDlcFactions.JIAHAO.equals(faction) ? Seat.JIAHAO : Seat.VIEWER;
    }

    /**
     * A killer seat a pick may leave or take: dealt alone, one slot, and not tied to another player's role. Dio always
     * brings a Jotaro, the Serial Killer brings the Bodyguard and the Hunter an Orthopedist: leaving such a role would
     * strand the partner, taking it would come without one.
     * 可以通过自选换出或换入的杀手座位：单人发放、只占一个名额，且不与其他玩家的身份绑定。迪奥总会带来承太郎，连环杀手带来保镖，
     * 猎人带来骨科大夫：换出会让搭档落单，换入则没有搭档。
     */
    static boolean isOpenKillerSeat(Role role) {
        return Math.max(1, role.getSpawnGroupSize()) == 1
                && Math.max(1, role.getSlotCost()) == 1
                && role != SparkDlcRoles.dio()
                && role != Noellesroles.SERIAL_KILLER
                && role != SparkDlcRoles.hunter();
    }

    private static void offer(SelfSelectOpening opening, GameWorldComponent game, RoleSelectionContext context,
                              Random random) {
        // What stays in play whatever is picked: the viewers' roles. A Conscience killer's role is left out on purpose
        // (owner: "善良可以变成任何支持善良的杀手而不受本局已出现杀手的限制"): a real killer may hold the same role.
        // 无论怎么选都会在场的身份：观看者的身份。带【善良】的杀手的身份被有意排除（所有者：“善良可以变成任何支持善良的杀手而不受
        // 本局已出现杀手的限制”）：真正的杀手可以持有同一个身份。
        Set<Role> staying = new LinkedHashSet<>();
        opening.seats.forEach((player, seat) -> {
            if (seat == Seat.VIEWER && !(factionSeat(opening.dealt.get(player)) == Seat.KILLER
                    && opening.traits.carriesConscience(player))) {
                staying.add(opening.dealt.get(player));
            }
        });
        for (Seat seat : List.of(Seat.KILLER, Seat.WITCH, Seat.JIAHAO)) {
            List<UUID> pickers = new ArrayList<>();
            opening.seats.forEach((player, playerSeat) -> {
                if (playerSeat == seat) {
                    pickers.add(player);
                }
            });
            if (pickers.isEmpty()) {
                continue;
            }
            List<Role> specials = new ArrayList<>();
            for (Role candidate : candidates(seat, context)) {
                if (game.isRoleEnabled(candidate) && !staying.contains(candidate) && compatible(candidate, staying)) {
                    specials.add(candidate);
                }
            }
            Role blank = blank(seat);
            opening.groups.put(seat, new Group(pickers,
                    SelfSelectRules.offer(pickers.size(), specials, leader(seat), blank, random), specials, blank));
        }
    }

    /**
     * The special roles a group could pick, before the round's own limits (enabled, not held by a viewer, compatible
     * with what stays in play). Killers: every killer-faction role the round start could deal to one ordinary seat.
     * Witch faction: the Grand Witch and the special accomplices; never the Curser (reached through the Wraith) nor
     * the Bewitched (the starting form). Team Jiahao: the Corrupt Cop, Sphinx Hao and the Sniper.
     * 某个分组可选的特殊身份（尚未套用本局自身的限制：已启用、未被观看者持有、与在场身份相容）。杀手：开局能发给一个普通座位的全部
     * 杀手阵营身份。魔女阵营：大魔女与各特殊共犯；不含咒术师（经由冤魂获得）与魔化使（开局形态）。嘉豪阵营：黑警、狮身豪与狙击手。
     */
    private static List<Role> candidates(Seat seat, RoleSelectionContext context) {
        List<Role> candidates = new ArrayList<>();
        switch (seat) {
            case KILLER -> {
                for (Role role : WatheRoles.ROLES) {
                    if (factionSeat(role) == Seat.KILLER
                            && role.canUseKiller()
                            && !WatheRoles.VANILLA_ROLES.contains(role)
                            && !WatheRoles.SPECIAL_ROLES.contains(role)
                            && isOpenKillerSeat(role)
                            && role.shouldAppear(context)) {
                        candidates.add(role);
                    }
                }
            }
            case WITCH -> {
                candidates.add(SparkDlcRoles.grandWitch());
                candidates.addAll(AccompliceVariants.variants());
            }
            case JIAHAO -> {
                candidates.add(Noellesroles.CORRUPT_COP);
                candidates.add(SparkDlcRoles.sphinxHao());
                candidates.add(SparkDlcRoles.sniper());
            }
            case VIEWER -> {
            }
        }
        return candidates;
    }

    /** The blank (白板) role of a group (owner 2026-12-14): never limited, the draw's last resort. / 分组的白板身份（所有者 2026-12-14）：不限人数，是抽签的最后选择。 */
    static Role blank(Seat seat) {
        return switch (seat) {
            case WITCH -> SparkDlcRoles.accomplice();
            case JIAHAO -> SparkDlcRoles.insider();
            default -> WatheRoles.KILLER;
        };
    }

    /** The role a faction is always offered when a special role fits at all. / 只要选项里容得下特殊身份，阵营就必定会看到的身份。 */
    private static @Nullable Role leader(Seat seat) {
        return switch (seat) {
            case WITCH -> SparkDlcRoles.grandWitch();
            case JIAHAO -> Noellesroles.CORRUPT_COP;
            default -> null;
        };
    }

    private static boolean compatible(Role candidate, Set<Role> others) {
        for (Role other : others) {
            if (excludes(candidate, other)) {
                return false;
            }
        }
        return true;
    }

    private static boolean excludes(Role a, Role b) {
        return a != b && (a.excludes(b) || b.excludes(a));
    }

    /**
     * The lottery when picks close: each group draws by {@link SelfSelectRules#draw}. Then the traits of every picker
     * whose starting role is no longer the previewed one are fitted to it. That check reads the role map, so the roles
     * the round will start with are written into it for the length of this call and taken out again before it
     * returns; nothing syncs the game component in between, so no client sees them. Viewers' plans never change.
     * 选择截止时的抽签：各分组按 {@link SelfSelectRules#draw} 抽取。随后，开局身份已不同于预览身份的自选玩家，其词条按新身份重新
     * 校验。校验会读取身份表，因此在本次调用期间把开局将使用的身份写入其中，并在返回之前取出；其间没有任何东西同步对局组件，所以没有
     * 客户端会看到它们。观看者的方案永不变化。
     */
    static void settle(SelfSelectOpening opening, ServerWorld world, GameWorldComponent game, Random random) {
        opening.groups.forEach((seat, group) -> {
            Map<UUID, Role> picks = new HashMap<>();
            for (UUID picker : group.pickers()) {
                Integer index = opening.picks.get(picker);
                if (index != null && index >= 0 && index < group.offered().size()) {
                    picks.put(picker, group.offered().get(index));
                }
            }
            opening.drawn.putAll(SelfSelectRules.draw(group.pickers(), picks, group.offered(), group.specials(),
                    group.blank(), SelfSelectDraw::excludes, random));
        });
        opening.drawDone = true;

        Map<UUID, Role> rolesBefore = new HashMap<>(game.getRoles());
        try {
            for (UUID player : opening.seats.keySet()) {
                Role start = opening.startRole(player);
                if (start != null) {
                    game.getRoles().put(player, start);
                }
            }
            for (UUID picker : opening.drawn.keySet()) {
                // A picker who is not there right now is fitted at the real start instead.
                // 此刻不在场的自选玩家改在真正开局时校验。
                if (opening.startRole(picker) != opening.dealt.get(picker)
                        && world.getPlayerByUuid(picker) instanceof ServerPlayerEntity player) {
                    opening.traits.fitToCurrentRole(world, game, player);
                }
            }
        } finally {
            game.getRoles().clear();
            game.getRoles().putAll(rolesBefore);
        }
    }
}
