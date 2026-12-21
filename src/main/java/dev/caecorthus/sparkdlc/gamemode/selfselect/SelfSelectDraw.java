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
import java.util.Collection;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiPredicate;

/**
 * The two draws of a self-select opening. {@link #preview} runs Wathe's own role draw (with every hook the mod adds to
 * it) and the round's trait plan once, ahead of the start, to learn who sits in which group and what each group may
 * pick from; like the dual-select preview it leaves nothing behind (RoleAssigned, role history and committing the
 * traits are skipped while {@link DrawPreview#isPreviewing()} is true; the role map, the game profiles and Wathe's
 * forced-role list are put back in the same call, so no client receives the preview; a pending trait lock is only
 * read and stays on its player). {@link #settle} is the lottery when picks close.
 * <p>
 * 自选开局的两次抽取。{@link #preview} 在开局之前运行一次 Wathe 自己的身份抽取（连同本模组加在其中的全部钩子）与本局的词条规划，
 * 以得知谁在哪个分组、各分组可以从哪些身份中选择；与双选预览一样不留痕迹（{@link DrawPreview#isPreviewing()} 为真期间跳过
 * RoleAssigned、身份历史与词条提交；身份表、对局档案与 Wathe 的强制身份名单在同一次调用内恢复，因此没有客户端会收到预览；待生效
 * 词条锁定只被读取，仍留在玩家身上）。{@link #settle} 是选择截止时的抽签。
 * <p>
 * {@link #reconcile} is the last step, at the real start: it weighs what the two draws settled against the roles an
 * admin forced during the opening.
 * {@link #reconcile} 是最后一步，在真正开局时执行：把两次抽取确定的结果与管理员在开局阶段强制的身份对照。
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
                // Seats and offers are settled while the preview roles are still in the role map: the appearance
                // rules read the roles that stay from it (offer() takes the pickers' provisional roles out first).
                // 分组与选项在预览身份仍位于身份表时确定：出现条件从中读取会留下的身份（offer() 会先取出自选者的临时身份）。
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
        SelfSelectOpening opening = new SelfSelectOpening(world.getRegistryKey(), traits, context);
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
        // After the offer, so the offers a given seed makes are the ones it made before the killers were numbered.
        // 放在生成选项之后：同一个随机种子生成的选项与杀手编号出现之前完全相同。
        opening.numberKillers(random);
        return opening;
    }

    /**
     * Who picks and who only reads. The killers, the Witch faction and Team Jiahao pick; everyone else reads, and so
     * does a member of those three who keeps the dealt role: a killer carrying Conscience (owner 2026-12-14), a player
     * an admin decided for, and the holder of a role that is dealt together with another player's. A member who only
     * reads keeps the faction seat and is simply not among {@link SelfSelectOpening#pickers}: in the Witch faction
     * and Team Jiahao they see the faction and talk to it (owner: "嘉豪 + 魔女阵营：开局知道己方阵营的玩家；期间可以交流"),
     * among the killers they have a number, see the numbered roster and send emotes (the roster must show the whole
     * team, so a locked or tied killer is on it). The one exception is the killer carrying Conscience, who sits as a
     * viewer: no number, no roster, no emotes (owner).
     * 谁自选、谁只阅读。杀手、魔女阵营与嘉豪阵营自选；其余玩家只阅读，这三组中保留发到身份的成员也一样：带【善良】的杀手（所有者
     * 2026-12-14）、管理员已替其决定的玩家，以及与其他玩家的身份一同发放的身份的持有者。只阅读的成员保留阵营分组，只是不在
     * {@link SelfSelectOpening#pickers} 之中：魔女阵营与嘉豪阵营的这类成员能看到本阵营并与之交流（所有者：“嘉豪 + 魔女阵营：
     * 开局知道己方阵营的玩家；期间可以交流”），杀手中的这类成员有编号、能看到编号名单并发送表情（名单必须显示整支队伍，因此被锁定
     * 或绑定身份的杀手也在其上）。唯一的例外是带【善良】的杀手，他坐在观看者分组：没有编号、没有名单、不能发表情（所有者）。
     */
    private static void seat(SelfSelectOpening opening, Set<UUID> locked) {
        opening.dealt.forEach((player, role) -> {
            Seat faction = factionSeat(role);
            if (faction.talks()) {
                opening.factions.computeIfAbsent(faction, ignored -> new ArrayList<>()).add(player);
            }
            boolean conscience = faction == Seat.KILLER && opening.traits.carriesConscience(player);
            boolean keeps = locked.contains(player) || conscience
                    || faction == Seat.KILLER && !isOpenKillerSeat(role) && !isStranded(role, opening.dealt.values());
            // A member stays with the faction even when they keep the dealt role; only the Conscience killer is
            // seated apart. / 成员即使保留发到的身份也留在本阵营；只有带【善良】的杀手另坐。
            opening.seats.put(player, conscience ? Seat.VIEWER : faction);
            if (!keeps && faction.picks()) {
                opening.pickers.add(player);
            }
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

    /**
     * A tied killer role the preview dealt without its partner. The Conscience compensation picks its killer role
     * after the pairing pass, so it can make a Hunter with no Orthopedist (it never takes the last Orthopedist away
     * from a Hunter, so no other Hunter loses its partner to it); at the real start every participant is
     * already seated when the pairing pass runs, so it would demote that Hunter to the plain Killer, a role the
     * player never read. Such a seat is an ordinary picker instead. A Dio without a Jotaro is treated the same way
     * (the compensation leaves Dio out today, so nothing deals one). The Serial Killer is not listed: no pass deals
     * or checks a partner for it at the start, so it starts as what was read.
     * 预览发出的、没有搭档的绑定杀手身份。善良补偿在配对之后才选取杀手身份，因此可能产生没有骨科大夫的猎人（它绝不会从猎人身边
     * 拿走最后一名骨科大夫，因此不会有别的猎人因它失去搭档）；真正开局时，配对步骤
     * 运行之前所有参与者都已入座，它会把这名猎人降为普通杀手，而玩家从未读过这个身份。这样的座位改为普通的自选座位。没有承太郎的
     * 迪奥同样处理（补偿目前不会选迪奥，因此现在没有任何步骤会发出这样的迪奥）。连环杀手不在此列：开局时没有任何步骤为它发放或
     * 检查搭档，因此它以读到的身份开局。
     */
    static boolean isStranded(Role role, Collection<Role> dealt) {
        return role == SparkDlcRoles.hunter() && !dealt.contains(SparkDlcRoles.orthopedist())
                || role == SparkDlcRoles.dio() && !dealt.contains(SparkDlcRoles.jotaro());
    }

    /**
     * Whether the player's dealt role is in play whatever is picked: everyone who does not pick, except a killer
     * carrying Conscience (owner: "善良可以变成任何支持善良的杀手而不受本局已出现杀手的限制": a real killer may hold the
     * same role, so that role blocks nothing).
     * 无论怎么选，该玩家发到的身份是否都会在场：所有不自选的玩家，带【善良】的杀手除外（所有者：“善良可以变成任何支持善良的杀手而
     * 不受本局已出现杀手的限制”：真正的杀手可以持有同一个身份，因此该身份不占用任何东西）。
     */
    static boolean stays(SelfSelectOpening opening, UUID player) {
        return !opening.picks(player) && !heldOnlyByConscience(opening, player);
    }

    /**
     * A killer who keeps the dealt role and carries Conscience: that role is reserved for nobody, in the offer, in
     * the lottery and at the release alike.
     * 保留发到的身份并带【善良】的杀手：无论在生成选项、抽签还是发牌时，这个身份都不为任何人占用。
     */
    static boolean heldOnlyByConscience(SelfSelectOpening opening, UUID player) {
        return !opening.picks(player) && factionSeat(opening.dealt.get(player)) == Seat.KILLER
                && opening.traits.carriesConscience(player);
    }

    private static void offer(SelfSelectOpening opening, GameWorldComponent game, RoleSelectionContext context,
                              Random random) {
        Set<Role> staying = new LinkedHashSet<>();
        opening.seats.keySet().forEach(player -> {
            if (stays(opening, player)) {
                staying.add(opening.dealt.get(player));
            }
        });
        // The pools are read with only the staying roles in the role map: a picker's provisional role is given up,
        // so it must not switch off a role whose appearance rule reads the roles in play (the Sack Ghost, the Specter
        // and the Bell Ringer suppress each other). The draw enforces those rules between the winners instead.
        // 读取身份池时身份表中只留会留下的身份：自选者的临时身份会被放弃，因此不能让它关掉出现条件读取在场身份的身份（布袋鬼、
        // 幽魂与敲钟人互相压制）。这些规则改由抽签在赢家之间执行。
        Map<Seat, List<Role>> pools = new EnumMap<>(Seat.class);
        Map<UUID, Role> rolesBefore = new HashMap<>(game.getRoles());
        try {
            opening.seats.keySet().forEach(player -> {
                if (!stays(opening, player)) {
                    game.getRoles().remove(player);
                }
            });
            for (Seat seat : List.of(Seat.KILLER, Seat.WITCH, Seat.JIAHAO)) {
                pools.put(seat, candidates(seat, context));
            }
        } finally {
            game.getRoles().clear();
            game.getRoles().putAll(rolesBefore);
        }
        for (Seat seat : List.of(Seat.KILLER, Seat.WITCH, Seat.JIAHAO)) {
            List<Role> specials = new ArrayList<>();
            for (Role candidate : pools.get(seat)) {
                if (game.isRoleEnabled(candidate) && !staying.contains(candidate) && compatible(candidate, staying)) {
                    specials.add(candidate);
                }
            }
            // Kept for a faction nobody picks in too: the release draws from it (reconcile).
            // 没有人自选的阵营也保留：发牌时的重新抽取会用到（reconcile）。
            opening.specials.put(seat, List.copyOf(specials));
            List<UUID> pickers = new ArrayList<>();
            opening.seats.forEach((player, playerSeat) -> {
                if (playerSeat == seat && opening.picks(player)) {
                    pickers.add(player);
                }
            });
            if (pickers.isEmpty()) {
                continue;
            }
            Role blank = blank(seat);
            // Always drawn, so a given seed makes the same offers for the other groups whoever is alone.
            // 始终抽取：这样无论谁是独自一人，同一个随机种子为其他分组生成的选项都不变。
            List<Role> offered = SelfSelectRules.offer(pickers.size(), specials, leader(seat), blank, random);
            Role only = loneRole(opening, seat, specials);
            opening.groups.put(seat, new Group(pickers, only == null ? offered : List.of(only), specials, blank));
            if (only != null) {
                // Nothing is left to choose, so the screen opens with it taken. / 已经没有可选的余地，界面一打开就是已选。
                opening.pick(pickers.getFirst(), 0);
            }
        }
    }

    /**
     * Owner, 2026-12-14: "自选模式下如果魔女、嘉豪阵营只有一个人则必选大魔女/黑警". A Witch faction or a Team Jiahao of
     * one member is offered its leading role and nothing else, not even the blank role: an Accomplice without a
     * Grand Witch, or an Insider without a Corrupt Cop, has nobody to play for. Null for every other group, and when
     * the leading role cannot be in this round (disabled, or shut out by a role that stays in play): then the usual
     * offer stands. A member an admin decided for keeps that role and is not asked here (no pickers, no group).
     * The size is the faction's at the preview; a faction that shrinks to one later keeps the offer it has.
     * 所有者 2026-12-14：“自选模式下如果魔女、嘉豪阵营只有一个人则必选大魔女/黑警”。只有一名成员的魔女阵营或嘉豪阵营只会看到本阵营
     * 的核心身份，连白板身份也没有：没有大魔女的共犯、没有黑警的内应都无人可辅佐。其他分组返回 null；核心身份本局无法出现时（被禁用，
     * 或被会留下的身份排除）也返回 null，此时沿用通常的选项。管理员已替其决定的成员保留该身份，不经过这里（没有自选者，也就没有分组）。
     * 人数按预览时的阵营计算；之后才减到一人的阵营保留已有的选项。
     */
    private static @Nullable Role loneRole(SelfSelectOpening opening, Seat seat, List<Role> specials) {
        Role leader = leader(seat);
        return leader != null && specials.contains(leader) && opening.factions.getOrDefault(seat, List.of()).size() == 1
                ? leader : null;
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
     * The lottery when picks close: each group draws by {@link SelfSelectRules#draw}. Only pickers still present
     * participate, even when the roster is waiting in a different world. Among the killers a special role
     * is free only while its appearance rule still holds beside the roles that stay and the ones already settled in
     * this draw (asked with the preview's selection context, as the offer was). Then the traits of every picker whose
     * starting role is no longer the previewed one are fitted to it.
     * Both checks read the role map, so the roles in question are written into it for the length of this call and
     * taken out again before it returns; nothing syncs the game component in between, so no client sees them.
     * Viewers' plans never change.
     * 选择截止时的抽签：各分组按 {@link SelfSelectRules#draw} 抽取。只要仍在等候名单中，即使不在比赛副本里也能参与抽取
     * 特殊身份。在杀手之间，只有当某个特殊身份的出现条件在“会留下的身份加上本次抽签已确定的身份”旁边仍然成立时，它才可得。随后，
     * 开局身份已不同于预览身份的自选玩家，其词条按新身份重新校验。两项检查都会读取身份表，因此在本次调用期间把相应的身份写入其中，
     * 并在返回之前取出；其间没有任何东西同步对局组件，所以没有客户端会看到它们。观看者的方案永不变化。
     */
    static void settle(SelfSelectOpening opening, ServerWorld world, GameWorldComponent game, Random random) {
        settle(opening, world, game, random, world.getPlayers());
    }

    static void settle(SelfSelectOpening opening, ServerWorld world, GameWorldComponent game, Random random,
                       List<ServerPlayerEntity> players) {
        Map<UUID, ServerPlayerEntity> present = new HashMap<>();
        for (ServerPlayerEntity player : players) {
            present.put(player.getUuid(), player);
        }
        Map<UUID, Role> rolesBefore = new HashMap<>(game.getRoles());
        Map<UUID, Role> staying = staying(opening);
        try {
            opening.groups.forEach((seat, group) -> {
                List<UUID> drawing = new ArrayList<>();
                Map<UUID, Role> picks = new HashMap<>();
                for (UUID picker : group.pickers()) {
                    if (!present.containsKey(picker)) {
                        continue;
                    }
                    drawing.add(picker);
                    Integer index = opening.picks.get(picker);
                    if (index != null && index >= 0 && index < group.offered().size()) {
                        picks.put(picker, group.offered().get(index));
                    }
                }
                BiPredicate<Role, Collection<Role>> appears = seat == Seat.KILLER
                        ? (role, settled) -> appearsBeside(game, opening.context, role, staying, settled)
                        : (role, settled) -> true;
                opening.drawn.putAll(SelfSelectRules.draw(drawing, picks, group.offered(), group.specials(),
                        group.blank(), SelfSelectDraw::excludes, appears, random));
            });
            opening.drawDone = true;

            game.getRoles().clear();
            game.getRoles().putAll(rolesBefore);
            for (UUID player : opening.seats.keySet()) {
                Role start = opening.startRole(player);
                if (start != null) {
                    game.getRoles().put(player, start);
                }
            }
            for (UUID picker : opening.drawn.keySet()) {
                if (opening.startRole(picker) != opening.dealt.get(picker)) {
                    opening.traits.fitToCurrentRole(world, game, present.get(picker));
                }
            }
        } finally {
            game.getRoles().clear();
            game.getRoles().putAll(rolesBefore);
        }
    }

    /** The roles that stay in play whatever is picked, by holder ({@link #stays}). / 无论怎么选都会留在场上的身份，按持有者列出（{@link #stays}）。 */
    private static Map<UUID, Role> staying(SelfSelectOpening opening) {
        Map<UUID, Role> staying = new LinkedHashMap<>();
        for (UUID player : opening.seats.keySet()) {
            if (stays(opening, player)) {
                staying.put(player, opening.dealt.get(player));
            }
        }
        return staying;
    }

    /**
     * Whether {@code role} may still appear when the roles of the round are exactly those of {@code holders} and
     * {@code others}: the one appearance question of the lottery and of the release, asked with the preview's
     * selection context. The role map is overwritten for the question; the caller restores it.
     * 当本局的身份恰好是 {@code holders} 与 {@code others} 中的那些时，{@code role} 是否仍可出现：抽签与发牌共用的唯一一个
     * 出现条件提问，使用预览时的选取上下文。提问期间身份表会被覆盖，由调用方恢复。
     */
    private static boolean appearsBeside(GameWorldComponent game, RoleSelectionContext context, Role role,
                                         Map<UUID, Role> holders, Collection<Role> others) {
        game.getRoles().clear();
        game.getRoles().putAll(holders);
        long seat = 0;
        for (Role other : others) {
            // Any key will do: the rules ask which roles are in play, not who holds them.
            // 用什么键都可以：规则只问哪些身份在场，不问由谁持有。
            game.getRoles().put(new UUID(0L, seat++), other);
        }
        return role.shouldAppear(context);
    }

    /**
     * The release, right before the opening deals its roles at the real start: what the opening settled is weighed
     * against the roles an admin forced meanwhile. Wathe's forced-role pass has just run, so the role map holds the
     * admin's roles and nothing else. A forced role that is the very role the opening had for that player changes
     * nothing (a player decided for before the preview, whose role the offer and the lottery already worked around;
     * the role of such a killer who carries Conscience still reserves nothing). Any other forced role is an override,
     * and only an override can unsettle somebody:
     * <ol>
     * <li>the overridden player's own role of the opening is void, so it is free again;</li>
     * <li>every other killer, witch or member of Team Jiahao, whether they kept the dealt role or drew one, loses
     * theirs when an override takes it (a role one player holds, {@link #isSingle}), excludes it, or, between
     * killers, switches its appearance rule off (the questions of the lottery: {@link #excludes},
     * {@link #appearsBeside});</li>
     * <li>whoever lost their role draws again by the lottery's rule for a player left without one
     * ({@link SelfSelectRules#drawForLeftOut}: a special role of the faction that is still free beside everything in
     * play, the blank role last) and from then on counts as a picker (a witch starts as the Bewitched of the drawn
     * role).</li>
     * </ol>
     * Without an override nothing is touched. The three factions are the ones whose roles the opening hands out by
     * its own rule; everybody else keeps the role Wathe's draw dealt and they read, also beside a copy of it forced
     * that late, and the Conscience compensation and the pairings are not planned again for an admin's edit (both
     * accepted as is).
     * 发牌：在真正开局时开局阶段发放身份之前，把开局阶段确定的结果与管理员在此期间强制的身份对照。Wathe 的强制身份步骤刚刚执行，
     * 因此身份表中只有管理员给出的身份。强制身份恰好就是开局阶段为该玩家确定的身份时，什么都不变（在预览之前就已被决定的玩家，
     * 选项与抽签本来就绕开了他的身份；其中带【善良】的杀手的身份依旧不占用任何东西）。其余强制身份都是“覆盖”，只有覆盖才会影响
     * 别人：(1) 被覆盖的玩家在开局阶段的身份作废，重新变为可得；(2) 其他杀手、魔女或嘉豪阵营成员，无论是保留发到的身份还是
     * 抽到身份，当覆盖拿走了它（只能由一人担任的身份，{@link #isSingle}）、与它互斥，或（在杀手之间）使它的出现条件不再成立时，
     * 都会失去自己的身份（沿用抽签的提问：{@link #excludes}、{@link #appearsBeside}）；(3) 失去身份的人按抽签对“没拿到身份的
     * 玩家”的规则重新抽取（{@link SelfSelectRules#drawForLeftOut}：本阵营在全部在场身份之外仍然可得的特殊身份，最后才是白板
     * 身份），此后视为自选者（魔女以所抽身份的魔化使开局）。没有覆盖时不改动任何东西。这三个阵营的身份是由开局阶段按自己的规则
     * 发放的；其余所有人保留 Wathe 的抽取发给他们、他们也已读过的身份，即使旁边出现了这么晚才被强制的同一身份；善良补偿与配对
     * 也不会因管理员的改动而重新规划（两者均按现状接受）。
     */
    static void reconcile(SelfSelectOpening opening, GameWorldComponent game, List<ServerPlayerEntity> players,
                          Random random) {
        // planned: what the opening had in play; standing: what is in play now that the admin's roles stand.
        // planned：开局阶段认定的在场身份；standing：管理员的身份生效之后的在场身份。
        Map<UUID, Role> planned = new LinkedHashMap<>();
        Map<UUID, Role> standing = new LinkedHashMap<>();
        List<Role> overrides = new ArrayList<>();
        List<UUID> undecided = new ArrayList<>();
        for (ServerPlayerEntity player : players) {
            UUID uuid = player.getUuid();
            Role role = opening.finalRole(uuid);
            boolean reserves = role != null && !heldOnlyByConscience(opening, uuid);
            if (reserves) {
                planned.put(uuid, role);
            }
            Role forced = game.getRole(player);
            if (forced == null || forced == WatheRoles.NO_ROLE) {
                if (reserves) {
                    standing.put(uuid, role);
                    undecided.add(uuid);
                }
            } else if (forced != role) {
                overrides.add(forced);
                standing.put(uuid, forced);
            } else if (reserves) {
                standing.put(uuid, forced);
            }
        }
        if (overrides.isEmpty()) {
            return;
        }
        Map<UUID, Role> rolesBefore = new HashMap<>(game.getRoles());
        try {
            List<UUID> displaced = new ArrayList<>();
            for (UUID player : undecided) {
                if (!standsBeside(opening, game, player, overrides, planned, standing)) {
                    displaced.add(player);
                }
            }
            displaced.forEach(standing::remove);
            for (UUID player : displaced) {
                Seat faction = factionSeat(opening.dealt.get(player));
                Role blank = blank(faction);
                Group group = opening.groups.get(faction);
                List<Role> offered = new ArrayList<>(group == null ? List.<Role>of() : group.offered());
                offered.remove(blank);
                List<Role> others = new ArrayList<>(opening.specials.get(faction));
                others.removeAll(offered);
                BiPredicate<Role, Collection<Role>> appears = faction == Seat.KILLER
                        ? (role, held) -> appearsBeside(game, opening.context, role, Map.of(), held)
                        : (role, held) -> true;
                Role role = SelfSelectRules.drawForLeftOut(offered, others, blank, standing.values(),
                        SelfSelectDraw::excludes, appears, random);
                opening.pickers.add(player);
                opening.drawn.put(player, role);
                standing.put(player, role);
            }
        } finally {
            game.getRoles().clear();
            game.getRoles().putAll(rolesBefore);
        }
    }

    /**
     * Whether an undecided participant's role still stands beside the overrides. A blank role always does, and so
     * does the role of anybody outside the three factions. The appearance rule is asked twice, with what the opening
     * had in play and with what is in play now: only a rule the overrides switched off counts, so a role is never
     * taken for something the draw itself had accepted.
     * 尚未被管理员决定的参与者的身份，在各项覆盖旁边是否仍然成立。白板身份永远成立，三个阵营之外任何人的身份也永远成立。出现条件
     * 会问两次：一次按开局阶段认定的在场身份，一次按此刻的在场身份；只有被覆盖关掉的条件才算数，因此不会因为抽取本身已经接受的
     * 情况而拿走身份。
     */
    private static boolean standsBeside(SelfSelectOpening opening, GameWorldComponent game, UUID player,
                                        List<Role> overrides, Map<UUID, Role> planned, Map<UUID, Role> standing) {
        Role role = planned.get(player);
        Seat faction = factionSeat(opening.dealt.get(player));
        if (faction == Seat.VIEWER || role == blank(faction)) {
            return true;
        }
        for (Role override : overrides) {
            if (override == role && isSingle(role) || excludes(role, override)) {
                return false;
            }
        }
        if (faction != Seat.KILLER) {
            return true;
        }
        Map<UUID, Role> before = new LinkedHashMap<>(planned);
        before.remove(player);
        Map<UUID, Role> now = new LinkedHashMap<>(standing);
        now.remove(player);
        return !appearsBeside(game, opening.context, role, before, List.of())
                || appearsBeside(game, opening.context, role, now, List.of());
    }

    /**
     * A role one player holds at a time, as in Wathe's draw (each non-vanilla role is dealt once): not a vanilla
     * role, not a role dealt to a group, and not one of the roles the Witch faction and Team Jiahao deal to several
     * members (the Bewitched, the Accomplice, the Insider).
     * 同一时间只由一名玩家担任的身份，与 Wathe 的抽取一致（每个非原版身份只发一次）：不是原版身份、不是成组发放的身份，也不是
     * 魔女阵营与嘉豪阵营会发给多名成员的身份（魔化使、共犯、内应）。
     */
    private static boolean isSingle(Role role) {
        return !WatheRoles.VANILLA_ROLES.contains(role)
                && Math.max(1, role.getSpawnGroupSize()) == 1
                && role != SparkDlcRoles.bewitched()
                && role != SparkDlcRoles.accomplice()
                && role != SparkDlcRoles.insider();
    }
}
