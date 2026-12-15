package dev.caecorthus.sparkdlc.gamemode.selfselect;

import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectComponent.Mate;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectComponent.Seat;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectComponent.View;
import dev.caecorthus.sparkdlc.trait.api.PlannedRoundTraits;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.RoleSelectionContext;
import net.minecraft.registry.RegistryKey;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.agmas.noellesroles.Noellesroles;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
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

/**
 * Everything the server knows about one self-select opening, from the preview draw to the real start: who sits where,
 * what each group is offered, the picks, the drawn roles and the pinned trait plan. Server only, never saved and never
 * synced: the board ({@link SelfSelectComponent}) only receives the views built here, one per player, so a client
 * learns nothing but its own view.
 * 服务端对一次自选开局所知的一切，从预览抽取到真正开局：谁在哪个分组、每个分组能选什么、各人的选择、抽签得出的身份，以及固定下来的
 * 词条方案。仅存在于服务端，不写入存档，也不同步：告示板（{@link SelfSelectComponent}）只收到这里构建的视图（每名玩家一份），
 * 因此客户端除自己的视图之外一无所知。
 */
final class SelfSelectOpening {
    /**
     * The picking players of one seat and what they may take: {@code offered} is the shared list on their screens
     * (the blank role last), {@code specials} every special role of the group's pool, offered or not.
     * 某个分组中自选的玩家及其可选内容：{@code offered} 是他们界面上共用的名单（白板身份在最后），{@code specials} 是该分组
     * 身份池里的全部特殊身份（无论是否提供）。
     */
    record Group(List<UUID> pickers, List<Role> offered, List<Role> specials, Role blank) {
        Group {
            pickers = List.copyOf(pickers);
            offered = List.copyOf(offered);
            specials = List.copyOf(specials);
        }

        List<Identifier> offeredIds() {
            return offered.stream().map(Role::identifier).toList();
        }
    }

    final RegistryKey<World> worldKey;
    /** Where the preview found each participant; they are held there. / 预览时每名参与者所在的位置；他们被留在原地。 */
    final Map<UUID, Vec3d> anchors = new LinkedHashMap<>();
    /** Every participant's seat, in the order of the ready list. / 每名参与者的分组，按就绪名单的顺序。 */
    final Map<UUID, Seat> seats = new LinkedHashMap<>();
    /**
     * Who picks. A fact of its own, not read off the seat: a member of the Witch faction or of Team Jiahao who keeps
     * the dealt role (an admin decided for them) still sits with the faction, sees it and talks to it, but picks
     * nothing, and so does a killer who keeps theirs (locked, or tied to a partner's role): numbered, on the roster,
     * no pick. At the release a faction member whose kept role an admin gave to somebody else joins them, with the
     * role drawn for them ({@code SelfSelectDraw.reconcile}).
     * 谁自选。这是独立的事实，不从分组推出：保留发到身份的魔女阵营或嘉豪阵营成员（管理员已替其决定）仍与本阵营坐在一起，能看到
     * 本阵营并与之交流，但不自选；保留发到身份的杀手（被锁定，或与搭档的身份绑定）也一样：有编号、在名单上、不自选。发牌时，所保留的身份被管理员给了别人的阵营成员会带着为其抽到的身份加入其中
     * （{@code SelfSelectDraw.reconcile}）。
     */
    final Set<UUID> pickers = new LinkedHashSet<>();
    /** Game profile names, for the faction rosters. / 对局档案中的名字，用于阵营名单。 */
    final Map<UUID, String> names = new LinkedHashMap<>();
    /** The role the preview dealt. / 预览发到的身份。 */
    final Map<UUID, Role> dealt = new LinkedHashMap<>();
    /** The Witch faction and Team Jiahao this round, members who do not pick (locked) included. / 本局的魔女阵营与嘉豪阵营，含不自选的（被锁定的）成员。 */
    final Map<Seat, List<UUID>> factions = new EnumMap<>(Seat.class);
    /**
     * The killers' numbers (owner 2026-12-14: "杀手也是可以看到队友的（但只会显示 1、2、3、4 这种数字）"): every member of
     * the KILLER seat has one, 1..n, dealt once in a shuffled order ({@link #numberKillers}) and the same for every
     * killer. It is all a killer learns of who the others are, so the order must say nothing: neither the ready list
     * nor the order of joining. A killer who leaves takes their number with them; nobody is renumbered, so a number
     * keeps meaning the same player to the end.
     * 杀手的编号（所有者 2026-12-14：“杀手也是可以看到队友的（但只会显示 1、2、3、4 这种数字）”）：KILLER 分组的每名成员各有一个，
     * 1..n，按打乱的顺序一次发定（{@link #numberKillers}），对每名杀手都相同。这是杀手对“其他人是谁”所知的全部，因此顺序不能透露
     * 任何信息：既不是就绪名单的顺序，也不是进服顺序。离开的杀手带走自己的编号；其他人不重新编号，因此一个编号自始至终指同一名玩家。
     */
    final Map<UUID, Integer> killerNumbers = new LinkedHashMap<>();
    final Map<Seat, Group> groups = new EnumMap<>(Seat.class);
    /**
     * Every special role of each of the three factions' pools, whether or not anybody of the faction picks (a group
     * exists only for a seat with pickers): what a member draws from at the release when an admin gave their role to
     * somebody else during the opening.
     * 三个阵营各自身份池里的全部特殊身份，无论该阵营是否有人自选（只有存在自选者的分组才会建立 Group）：发牌时，身份在开局阶段
     * 被管理员给了别人的成员从中抽取。
     */
    final Map<Seat, List<Role>> specials = new EnumMap<>(Seat.class);
    /** Picks, as indices into the group's offered list. / 各人的选择，为分组所提供名单的下标。 */
    final Map<UUID, Integer> picks = new LinkedHashMap<>();
    /**
     * Sync bookkeeping, not a rule: the pickers whose pick changed since the board last went out, and every pick as
     * the board last carried it. A pick is recorded at once ({@link #pick}) but sent with the next held tick
     * ({@link #takePickAudience}), so a client that keeps changing its pick costs one sync a tick at most.
     * 同步用的记账，不是规则：自告示板上次发出以来选择发生变化的自选者，以及告示板上次携带的每一个选择。选择立即记录
     * （{@link #pick}），但随下一个被按住的刻发出（{@link #takePickAudience}），因此不断改选的客户端每刻至多引发一次同步。
     */
    private final Set<UUID> unsentPickers = new LinkedHashSet<>();
    private final Map<UUID, Integer> sentPicks = new HashMap<>();
    /** The picked or drawn role of each picker, once the draw is done. / 抽签完成后每名自选玩家选到或抽到的身份。 */
    final Map<UUID, Role> drawn = new LinkedHashMap<>();
    /** The trait plan of the preview, pinned for the real start. / 预览时的词条方案，固定到真正开局。 */
    final PlannedRoundTraits traits;
    /**
     * The selection context of the preview (player and target counts), kept so the draw asks the appearance rules
     * the same question the offer asked. It reads the live role map for the roles in play.
     * 预览时的选取上下文（玩家数与各目标人数），保留下来让抽签向出现条件提出与生成选项时相同的问题。在场身份则读取实时的身份表。
     */
    final RoleSelectionContext context;
    /** Whether the draw has settled the picks. / 抽签是否已经决定了各人的选择结果。 */
    boolean drawDone;
    /** The server tick of the last held start attempt. / 最近一次被按住的开局尝试所在的服务器刻。 */
    int lastHoldTick;

    SelfSelectOpening(RegistryKey<World> worldKey, PlannedRoundTraits traits, RoleSelectionContext context) {
        this.worldKey = worldKey;
        this.traits = traits;
        this.context = context;
    }


    /**
     * The role whose guide the player reads and that they end up as: the dealt role for a player who does not pick,
     * the picked or drawn role for a picker (null before the draw).
     * 玩家阅读其指南、并最终成为的身份：不自选的玩家为发到的身份，自选者为选到或抽到的身份（抽签前为 null）。
     */
    @Nullable Role finalRole(UUID player) {
        if (!seats.containsKey(player)) {
            return null;
        }
        return picks(player) ? drawn.get(player) : dealt.get(player);
    }

    /**
     * A participant left the server: from now on the opening does not know them. They get no view and are on no
     * roster, their pick is void, and a picker who leaves before the draw takes no part in it. Nothing is dealt
     * again for it: the offers stay as they are and nobody else's role changes, so a killer who leaves is one killer
     * fewer, as when a killer leaves a second after a classic start.
     * 一名参与者离开了服务器：从此开局阶段不再认识他。他没有视图、不在任何名单上，他的选择作废；在抽签之前离开的自选者不参与
     * 抽签。不会为此重新发牌：各分组的选项保持原样，其他人的身份也不变，因此离开的杀手就是少了一名杀手，与经典局开局一秒后
     * 有杀手离开相同。
     */
    void forget(UUID player) {
        Seat seat = seats.remove(player);
        if (seat == null) {
            return;
        }
        pickers.remove(player);
        picks.remove(player);
        unsentPickers.remove(player);
        sentPicks.remove(player);
        drawn.remove(player);
        dealt.remove(player);
        names.remove(player);
        anchors.remove(player);
        // The number goes with the player and is not handed out again. / 编号随玩家一起消失，不再发给别人。
        killerNumbers.remove(player);
        List<UUID> faction = factions.get(seat);
        if (faction != null) {
            faction.remove(player);
        }
        Group group = groups.get(seat);
        if (group != null && group.pickers().contains(player)) {
            List<UUID> remaining = new ArrayList<>(group.pickers());
            remaining.remove(player);
            groups.put(seat, new Group(remaining, group.offered(), group.specials(), group.blank()));
        }
    }

    /**
     * Records a pick, effective at once: the draw reads {@link #picks}, so the last pick before it counts whether or
     * not it was sent yet. False for the pick already held, which changes nothing and is sent to nobody.
     * 记录一次选择，立即生效：抽签读取 {@link #picks}，因此抽签前的最后一次选择无论是否已经发出都算数。与已持有的选择相同时返回
     * false：它不改变任何东西，也不发给任何人。
     */
    boolean pick(UUID player, int index) {
        Integer held = picks.put(player, index);
        if (held != null && held == index) {
            return false;
        }
        unsentPickers.add(player);
        return true;
    }

    /**
     * Who must be sent the board for the picks changed since it last went out, and marks them sent: the union of
     * {@link #pickAudience} over the pickers whose pick is not the one the board last carried (a pick changed and
     * changed back within the tick is news for nobody). Empty when nothing changed.
     * 自告示板上次发出以来发生变化的选择需要发给谁，并将其标记为已发出：对选择与告示板上次携带的不同的自选者取
     * {@link #pickAudience} 的并集（同一刻内改了又改回去的选择对任何人都不是新消息）。没有变化时为空。
     */
    Set<UUID> takePickAudience() {
        Set<UUID> audience = new LinkedHashSet<>();
        for (UUID picker : unsentPickers) {
            if (!Objects.equals(picks.get(picker), sentPicks.get(picker))) {
                audience.addAll(pickAudience(picker));
            }
        }
        picksSent();
        return audience;
    }

    /** The board just went out with every current pick. / 告示板刚刚带着当前的全部选择发出。 */
    void picksSent() {
        unsentPickers.clear();
        sentPicks.clear();
        sentPicks.putAll(picks);
    }

    /**
     * Deals the killers' numbers, once per opening: the members of the KILLER seat in a shuffled order.
     * 发放杀手的编号，每次开局阶段一次：KILLER 分组的成员按打乱后的顺序编号。
     */
    void numberKillers(Random random) {
        List<UUID> killers = new ArrayList<>();
        seats.forEach((player, seat) -> {
            if (seat == Seat.KILLER) {
                killers.add(player);
            }
        });
        Collections.shuffle(killers, random);
        killerNumbers.clear();
        for (int index = 0; index < killers.size(); index++) {
            killerNumbers.put(killers.get(index), index + 1);
        }
    }

    /** The player's number on the killers' roster, 0 for everybody else. / 该玩家在杀手名单上的编号；其他人为 0。 */
    int killerNumber(UUID player) {
        return killerNumbers.getOrDefault(player, 0);
    }

    /**
     * The members of the player's faction seat, the player included: the Witch faction, Team Jiahao, or the numbered
     * killers. Empty for a viewer. It is who sees the player's pick and who the player's emotes reach.
     * 该玩家所在阵营分组的成员（含本人）：魔女阵营、嘉豪阵营，或有编号的杀手。观看者为空。它决定谁能看到该玩家的选择、该玩家的表情
     * 能到达谁。
     */
    List<UUID> seatGroup(UUID player) {
        Seat seat = seats.get(player);
        if (seat == Seat.KILLER) {
            return List.copyOf(killerNumbers.keySet());
        }
        return seat == null ? List.of() : List.copyOf(factions.getOrDefault(seat, List.of()));
    }

    /**
     * Who is sent a player's pick: the player and the player's faction seat (the whole faction of a seat that talks;
     * every numbered killer for a killer, whose roster shows what each number wants).
     * 某名玩家的选择会发给谁：本人及其阵营分组（可交流分组为整个阵营；杀手则为每一名有编号的杀手，其名单显示每个编号想选什么）。
     */
    Set<UUID> pickAudience(UUID player) {
        Set<UUID> audience = new LinkedHashSet<>();
        audience.add(player);
        audience.addAll(seatGroup(player));
        return audience;
    }

    /**
     * The role an emote of this player may name ("请让我选<身份>！"): the option at {@code index} of the offer the
     * player picks from; null when the player has no offer (a member who keeps the dealt role, a viewer) or the index
     * is outside it.
     * 该玩家的表情可以点名的身份（“请让我选<身份>！”）：其可选名单中下标为 {@code index} 的选项；玩家没有可选名单（保留发到身份的
     * 成员、观看者）或下标越界时为 null。
     */
    @Nullable Role offered(UUID player, int index) {
        Group group = picks(player) ? groups.get(seats.get(player)) : null;
        return group == null || index < 0 || index >= group.offered().size() ? null : group.offered().get(index);
    }

    /** Whether this participant picks their role. / 该参与者是否自选身份。 */
    boolean picks(UUID player) {
        return pickers.contains(player);
    }

    /**
     * The role the player starts the round as. A witch whose final role is reached by promotion starts as the
     * Bewitched (owner: "如果选的不是大魔女而是需要晋升的职业，则开局为魔化使"). Only a pick does that: a witch who keeps
     * the dealt role starts as dealt, and a dealt Bewitched who was locked promotes by the usual roll.
     * 玩家开局时的身份。最终身份需要晋升才能得到的魔女以魔化使开局（所有者：“如果选的不是大魔女而是需要晋升的职业，则开局为魔化使”）。
     * 只有自选才会如此：保留发到身份的魔女按发到的身份开局，被锁定的魔化使按通常的抽取晋升。
     */
    @Nullable Role startRole(UUID player) {
        Role role = finalRole(player);
        return startsAsBewitched(player, role) ? SparkDlcRoles.bewitched() : role;
    }

    boolean startsAsBewitched(UUID player, @Nullable Role finalRole) {
        return seats.get(player) == Seat.WITCH && picks(player)
                && finalRole != null && finalRole != SparkDlcRoles.grandWitch();
    }

    /** The view of every participant, as the board publishes it. / 每名参与者的视图，即告示板发布的内容。 */
    Map<UUID, View> views() {
        boolean done = drawDone;
        Map<UUID, View> views = new LinkedHashMap<>();
        for (Map.Entry<UUID, Seat> entry : seats.entrySet()) {
            UUID player = entry.getKey();
            Seat seat = entry.getValue();
            Group group = groups.get(seat);
            boolean picks = picks(player);
            Role role = picks && !done ? null : finalRole(player);
            views.put(player, new View(
                    seat,
                    picks && group != null ? group.offeredIds() : List.of(),
                    picks ? pickOf(player) : -1,
                    role == null ? null : role.identifier(),
                    startsAsBewitched(player, role) ? SparkDlcRoles.bewitched().identifier() : null,
                    role == null ? List.of() : traits.shownTraitsOf(player),
                    seat.talks() ? mates(seat, done) : seat == Seat.KILLER ? numberedMates(done) : List.of(),
                    killerOptionsFor(player),
                    seat == Seat.KILLER ? killerNumber(player) : 0));
        }
        return views;
    }

    /**
     * The killers as a killer sees them: one nameless entry per number, in the order of the numbers, with that
     * killer's live pick while picks are open and their role once the draw is done (a member who keeps the dealt
     * role shows it from the start, as in {@link #mates}). No UUID and no name of a player
     * is put into it, the recipient's own included: a killer finds themselves by {@link View#selfNumber()}.
     * 杀手眼中的杀手们：每个编号一条没有名字的记录，按编号顺序排列，选择开放期间为该杀手的实时选择，抽签完成后为其身份。其中不放入
     * 任何玩家的 UUID 与名字，接收者本人也不例外：杀手通过 {@link View#selfNumber()} 找到自己。
     */
    private List<Mate> numberedMates(boolean done) {
        List<Map.Entry<UUID, Integer>> numbered = new ArrayList<>(killerNumbers.entrySet());
        numbered.sort(Map.Entry.comparingByValue());
        List<Mate> mates = new ArrayList<>(numbered.size());
        for (Map.Entry<UUID, Integer> entry : numbered) {
            UUID member = entry.getKey();
            boolean picks = picks(member);
            Role role = picks && !done ? null : finalRole(member);
            mates.add(Mate.numbered(entry.getValue(), picks ? pickOf(member) : -1,
                    role == null ? null : role.identifier()));
        }
        return mates;
    }

    /**
     * The faction as its members see it (owner: "嘉豪 + 魔女阵营：开局知道己方阵营的玩家"): every member's live pick
     * while picks are open, their role once the draw is done. A member who does not pick (locked by an admin) has no
     * pick, and their role, which is settled from the start, shows from the start.
     * 成员眼中的本阵营（所有者：“嘉豪 + 魔女阵营：开局知道己方阵营的玩家”）：选择开放期间为每名成员的实时选择，抽签完成后为其
     * 身份。不自选的成员（被管理员锁定）没有选择，其身份从一开始就已确定，也从一开始就显示。
     */
    private List<Mate> mates(Seat faction, boolean done) {
        List<Mate> mates = new ArrayList<>();
        for (UUID member : factions.getOrDefault(faction, List.of())) {
            boolean picks = picks(member);
            Role role = picks && !done ? null : finalRole(member);
            mates.add(new Mate(member, names.getOrDefault(member, ""), picks ? pickOf(member) : -1,
                    role == null ? null : role.identifier()));
        }
        return mates;
    }

    private int pickOf(UUID player) {
        return picks.getOrDefault(player, -1);
    }

    /**
     * Owner: "卧底开局知道杀手阵营能选的所有身份": the Undercover, and nobody else, is told what the killers are offered.
     * 所有者：“卧底开局知道杀手阵营能选的所有身份”：只有卧底会被告知杀手可选的身份。
     */
    List<Identifier> killerOptionsFor(UUID player) {
        Group killers = groups.get(Seat.KILLER);
        return killers != null && dealt.get(player) == Noellesroles.UNDERCOVER ? killers.offeredIds() : List.of();
    }
}
