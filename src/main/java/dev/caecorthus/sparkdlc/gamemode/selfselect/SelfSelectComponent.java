package dev.caecorthus.sparkdlc.gamemode.selfselect;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.gamemode.DrawPreview;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.sync.AutoSyncedComponent;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The board of a self-select round's opening, server-wide (one scoreboard component): the phase, the countdown and,
 * for each player, the one {@link View} that player may see. It holds no rule: {@link SelfSelectService} decides
 * everything and publishes the views; this class only keeps and syncs them. Each client receives its own view and
 * nobody else's, so a pick, a faction roster or the killers' offer never reaches a client that may not know it.
 * Nothing is saved: a restart during the opening simply deals again.
 * <p>
 * 自选局开局的告示板，全服一份（记分板组件）：阶段、倒计时，以及每名玩家可以看到的那一份 {@link View}。它不含任何规则：
 * 一切由 {@link SelfSelectService} 决定并发布视图，本类只负责保存与同步。每个客户端只收到自己的视图，因此选择、阵营名单与杀手的
 * 可选身份都不会到达不该知道的客户端。不写入存档：开局途中重启只会重新发牌。
 */
public final class SelfSelectComponent implements AutoSyncedComponent {
    public static final ComponentKey<SelfSelectComponent> KEY = ComponentRegistry.getOrCreate(
            SparkDLC.id("self_select"),
            SelfSelectComponent.class
    );

    /** Ticks in which a pick may be made or changed (owner 2026-12-14: 20 s). / 可以选择或改选的时长（所有者 2026-12-14：20 秒）。 */
    public static final int CHOOSE_TICKS = 20 * 20;
    /** Ticks left for reading the final role's guide (owner 2026-12-14: 10 s). / 留给阅读最终身份指南的时长（所有者 2026-12-14：10 秒）。 */
    public static final int READ_TICKS = 10 * 20;
    /** Time on the selection screen after the faction reveal. / 阵营展示结束后留给自选界面的时长。 */
    public static final int SHEET_TICKS = CHOOSE_TICKS + READ_TICKS;
    /** The whole opening, from the deal to the start. / 整个开局阶段从发牌到开局的时长。 */
    public static final int TOTAL_TICKS = DrawPreview.FACTION_TICKS + SHEET_TICKS;

    public enum Phase {
        /** No opening running. / 没有进行中的开局阶段。 */
        IDLE,
        /** The faction reveal, then picks; Wathe's start is held. / 先展示阵营，再开放选择；Wathe 的开局被按住。 */
        CHOOSING,
        /** The draw is done, everyone reads their final role; the start is still held. / 抽签已完成，所有人阅读最终身份；开局仍被按住。 */
        READING,
        /** The opening is over; the next start attempt deals the planned roles. / 开局阶段结束；下一次开局尝试发放计划好的身份。 */
        READY
    }

    /** The group a player sits in during the opening. / 玩家在开局阶段所属的分组。 */
    public enum Seat {
        /**
         * Keeps the dealt role and only reads its guide: civilians, police, neutrals, and the killer carrying
         * Conscience (owner 2026-12-14). A killer who keeps the dealt role for another reason is no viewer: see
         * {@link #KILLER}.
         * 保留发到的身份、只阅读指南：平民、警职、中立，以及带【善良】的杀手（所有者 2026-12-14）。因其他原因保留发到身份的杀手
         * 不是观看者：见 {@link #KILLER}。
         */
        VIEWER,
        /**
         * The killers: picks a killer role, unless an admin decided for this member or the dealt role is tied to
         * another player's (Dio, Serial Killer, Hunter), who then keeps the dealt role ({@link View#picks()} is
         * false) and is on the roster all the same, so that it shows the whole team. Sees the other killers of the
         * seat only as numbers (owner 2026-12-14: "杀手也是可以看到
         * 队友的（但只会显示 1、2、3、4 这种数字）"): what each number wants and, after the draw, what it got, never who it
         * is. No text chat and no voice; the only thing a killer can say is an emote ({@link SelfSelectEmote}).
         * 杀手：选择杀手身份，除非管理员已替该成员决定，或发到的身份与其他玩家的身份绑定（迪奥、连环杀手、猎人），此时其保留
         * 发到的身份（{@link View#picks()} 为 false），但仍在名单上，使名单显示整支队伍。只能以编号看到本分组的其他杀手（所有者 2026-12-14：“杀手也是可以看到队友的（但只会显示 1、2、3、4 这种
         * 数字）”）：每个编号想选什么、抽签后拿到什么，但绝不知道是谁。没有文字聊天，也没有语音；杀手唯一能说的是表情
         * （{@link SelfSelectEmote}）。
         */
        KILLER,
        /**
         * The Witch faction: sees the faction and may talk to it; picks a Witch-faction role, unless an admin decided
         * for this member, who then keeps the dealt role ({@link View#picks()} is false).
         * 魔女阵营：能看到本阵营并与之交流；选择魔女阵营身份，除非管理员已替该成员决定，此时其保留发到的身份
         * （{@link View#picks()} 为 false）。
         */
        WITCH,
        /**
         * Team Jiahao: sees the faction and may talk to it; picks a Team Jiahao role, unless an admin decided for this
         * member, who then keeps the dealt role ({@link View#picks()} is false).
         * 嘉豪阵营：能看到本阵营并与之交流；选择嘉豪阵营身份，除非管理员已替该成员决定，此时其保留发到的身份
         * （{@link View#picks()} 为 false）。
         */
        JIAHAO;

        /**
         * Whether this seat is one whose members pick their role. One member of a faction seat may still keep the
         * dealt role: whether a given player picks is {@link View#picks()}.
         * 该分组的成员是否自选身份。阵营分组中的个别成员仍可能保留发到的身份：某名玩家是否自选以 {@link View#picks()} 为准。
         */
        public boolean picks() {
            return this != VIEWER;
        }

        /**
         * Whether this seat sees its faction by name and may talk to it (text chat and voice) during the opening.
         * 该分组在开局阶段是否能看到本阵营成员的名字并与之交流（文字聊天与语音）。
         */
        public boolean talks() {
            return this == WITCH || this == JIAHAO;
        }

        /**
         * Whether this seat's members may send each other emotes ({@link SelfSelectEmote}) and see a roster of the
         * seat: the three faction seats. The killers' roster is numbered and nameless ({@link Mate#number()}).
         * 该分组的成员是否可以互发表情（{@link SelfSelectEmote}）并看到本分组的名单：即三个阵营分组。杀手的名单只有编号、没有名字
         * （{@link Mate#number()}）。
         */
        public boolean signals() {
            return this != VIEWER;
        }
    }

    /**
     * One player of the recipient's faction, as the recipient sees them: their current pick ({@code choice}, an index
     * into the shared options, -1 for none) while picks are open and their final role once the draw is done.
     * 接收者所在阵营的一名玩家（接收者视角）：选择开放期间为其当前选择（{@code choice}，共享选项的下标，-1 表示未选），抽签完成后为
     * 其最终身份。
     * <p>
     * {@code number} is 0 for a named mate (the Witch faction, Team Jiahao). A killer's mate is numbered instead
     * (1..n, owner 2026-12-14): its {@code id} is the synthetic {@link #numberedId} and its {@code name} is empty, so
     * the real UUID and name of a killer never reach another killer's client.
     * 有名字的队友（魔女阵营、嘉豪阵营）的 {@code number} 为 0。杀手的队友改用编号（1..n，所有者 2026-12-14）：其 {@code id} 为
     * 合成的 {@link #numberedId}，{@code name} 为空，因此杀手的真实 UUID 与名字绝不会到达另一名杀手的客户端。
     */
    public record Mate(UUID id, String name, int choice, @Nullable Identifier role, int number) {
        /** A named mate (number 0). / 有名字的队友（编号为 0）。 */
        public Mate(UUID id, String name, int choice, @Nullable Identifier role) {
            this(id, name, choice, role, 0);
        }

        /** A numbered, nameless mate: a killer as the other killers see them. / 只有编号、没有名字的队友：其他杀手眼中的一名杀手。 */
        public static Mate numbered(int number, int choice, @Nullable Identifier role) {
            return new Mate(numberedId(number), "", choice, role, number);
        }

        /**
         * The id that stands for number {@code number} on a numbered roster and in an emote line; it is no player's
         * UUID (version 0). / 在编号名单与表情行中代表编号 {@code number} 的 id；它不是任何玩家的 UUID（版本号为 0）。
         */
        public static UUID numberedId(int number) {
            return new UUID(0L, number);
        }

        /** Whether this mate is shown as a number, not by name. / 该队友是否以编号而非名字显示。 */
        public boolean numbered() {
            return number > 0;
        }
    }

    /**
     * Everything one player is told about the opening.
     * <ul>
     * <li>{@code options}: the roles offered to the player's group, the same list for every picker of the group;
     * empty for a player who does not pick (a viewer, or a faction member who keeps the dealt role).</li>
     * <li>{@code choice}: the player's own pick, an index into {@code options}, -1 for none.</li>
     * <li>{@code role}: the role whose guide the player reads. A player who does not pick has it from the first tick;
     * a picker gets it when the draw is done ({@link Phase#READING}), null before.</li>
     * <li>{@code startsAs}: the role the player starts the round as when that is not {@code role} (a witch who picked
     * a role reached by promotion starts as the Bewitched), null otherwise.</li>
     * <li>{@code traits}: the player's traits, with {@code role}: from the first tick for a player who does not pick,
     * in READING for a picker.</li>
     * <li>{@code mates}: the players of the recipient's faction, the recipient included, for a seat that
     * {@link Seat#signals()}: by name for a seat that {@link Seat#talks()}, by number for the killers (in the order
     * of the numbers); empty for a viewer.</li>
     * <li>{@code killerOptions}: for the Undercover only, the roles the killers may pick from; empty otherwise.</li>
     * <li>{@code selfNumber}: the recipient's own number on a numbered roster (a killer), 0 otherwise.</li>
     * </ul>
     * 一名玩家在开局阶段被告知的全部内容。{@code options}：其分组可选的身份（该组每名自选者同一份名单；不自选的玩家——观看者，
     * 或保留发到身份的阵营成员——为空）；{@code choice}：本人的
     * 选择（{@code options} 的下标，-1 表示未选）；{@code role}：其阅读指南的身份（不自选的玩家从第一刻起就有，自选者在抽签完成即
     * {@link Phase#READING} 时得到，之前为 null）；{@code startsAs}：开局身份与 {@code role} 不同时的开局身份（选了需晋升身份的魔女
     * 以魔化使开局），否则为 null；{@code traits}：本人的词条，与 {@code role} 同时给出；{@code mates}：可交流分组的本阵营玩家
     * （含本人），否则为空；{@code killerOptions}：仅卧底可见的杀手可选身份，否则为空。{@code mates} 对三个阵营分组都有：可交流分组
     * 按名字，杀手按编号（按编号顺序排列）；{@code selfNumber}：接收者本人在编号名单上的编号（杀手），否则为 0。
     */
    public record View(
            Seat seat,
            List<Identifier> options,
            int choice,
            @Nullable Identifier role,
            @Nullable Identifier startsAs,
            List<Identifier> traits,
            List<Mate> mates,
            List<Identifier> killerOptions,
            int selfNumber
    ) {
        /** A player the opening does not concern. / 与开局阶段无关的玩家。 */
        public static final View NONE = new View(Seat.VIEWER, List.of(), -1, null, null, List.of(), List.of(), List.of());

        /** A view without a numbered roster ({@code selfNumber} 0). / 没有编号名单的视图（{@code selfNumber} 为 0）。 */
        public View(Seat seat, List<Identifier> options, int choice, @Nullable Identifier role,
                    @Nullable Identifier startsAs, List<Identifier> traits, List<Mate> mates,
                    List<Identifier> killerOptions) {
            this(seat, options, choice, role, startsAs, traits, mates, killerOptions, 0);
        }

        public View {
            options = List.copyOf(options);
            traits = List.copyOf(traits);
            mates = List.copyOf(mates);
            killerOptions = List.copyOf(killerOptions);
        }

        /** Whether the opening has anything to show this player. / 开局阶段是否有内容要展示给该玩家。 */
        public boolean concerns() {
            return this != NONE;
        }

        /**
         * Whether this player picks their role: they sit in a seat that picks and were offered something. A member of
         * the Witch faction or of Team Jiahao who keeps the dealt role (an admin forced their role or skill) has the
         * faction seat, with its roster and chat, but no options; they read their role and traits from the first tick
         * like a viewer. Ask this, not {@link Seat#picks()}, whenever one player's screen or pick is concerned.
         * 该玩家是否自选身份：坐在可自选的分组，且收到了选项。保留发到身份的魔女阵营或嘉豪阵营成员（管理员强制了其身份或技能）拥有
         * 阵营分组及其名单与聊天，但没有选项；与观看者一样，从第一刻起就阅读自己的身份与词条。凡涉及某一名玩家的界面或选择，都应
         * 询问本方法，而不是 {@link Seat#picks()}。
         */
        public boolean picks() {
            return seat.picks() && !options.isEmpty();
        }
    }

    private final Scoreboard scoreboard;

    // Server state: what each player may see. / 服务端状态：每名玩家可以看到的内容。
    private final Map<UUID, View> views = new LinkedHashMap<>();

    // Synced state (the server keeps it too). / 同步状态（服务端同样持有）。
    private Phase phase = Phase.IDLE;
    private int ticksLeft;

    // Client: the local player's view. / 客户端：本地玩家的视图。
    private View localView = View.NONE;

    public SelfSelectComponent(Scoreboard scoreboard, @Nullable MinecraftServer server) {
        this.scoreboard = scoreboard;
    }

    public Phase phase() {
        return phase;
    }

    /** Ticks until the round starts. / 距开局的刻数。 */
    public int ticksLeft() {
        return ticksLeft;
    }

    /** Ticks until picks close, 0 once they are closed. / 距选择截止的刻数，截止后为 0。 */
    public int chooseTicksLeft() {
        return phase == Phase.CHOOSING ? Math.max(0, ticksLeft - READ_TICKS) : 0;
    }

    /** The faction reveal needs each player's view before the sheet opens. / 自选界面打开前，展示阵营就需要各自的视图。 */
    public boolean showingFaction() {
        return phase == Phase.CHOOSING && ticksLeft > SHEET_TICKS;
    }

    /** The selection screen accepts input during picks and reading. / 自选界面在选择与阅读期间接受输入。 */
    public boolean showingSheet() {
        return isOpen() && !showingFaction();
    }

    /** Views sync throughout the opening, including the reveal. / 整个开局阶段都同步视图，包括阵营展示期间。 */
    public boolean isOpen() {
        return phase == Phase.CHOOSING || phase == Phase.READING;
    }

    /** Client: what the local player may see; {@link View#NONE} outside an opening. / 客户端：本地玩家可见的内容；不在开局阶段时为 {@link View#NONE}。 */
    public View localView() {
        return localView;
    }

    /** Server: the view of one player, {@link View#NONE} for a player the opening does not concern. / 服务端：某名玩家的视图；与开局阶段无关的玩家为 {@link View#NONE}。 */
    public View viewOf(UUID player) {
        return views.getOrDefault(player, View.NONE);
    }

    /**
     * Server: replaces the whole board and syncs it to everyone. The service calls this when the phase changes (the
     * deal, the draw, the end) or the set of participants does; a pick goes through {@link #publishTo}.
     * 服务端：替换整块告示板并同步给所有人。阶段变化（发牌、抽签、结束）或参与者变化时由服务调用；选择走 {@link #publishTo}。
     */
    void publish(Phase newPhase, int newTicksLeft, Map<UUID, View> newViews) {
        phase = newPhase;
        ticksLeft = newTicksLeft;
        views.clear();
        views.putAll(newViews);
        KEY.sync(scoreboard);
    }

    /**
     * Server: replaces the views and syncs the board to {@code recipients} only; the service calls it at most once a
     * tick, for all the picks of that tick. A pick changes nothing for anybody outside its audience (the picker and
     * the picker's faction seat: the Witch faction, Team Jiahao, or the killers' numbered roster), so nobody else is
     * sent a packet: a packet off the countdown's cadence would
     * tell a modified client when somebody picked, and one pick would cost a packet per online player.
     * 服务端：替换各视图，但只把告示板同步给 {@code recipients}；服务每刻至多调用一次，一并带上该刻内的全部选择。一次选择不会改变
     * 其受众（选择者本人及其阵营分组：魔女阵营、嘉豪阵营，或杀手的编号名单）之外任何人看到的内容，因此不向其他人发包：偏离倒计时节奏的数据包会让改过的
     * 客户端得知有人在何时做了选择，而且每次选择都要给每名在线玩家发一个包。
     */
    void publishTo(Map<UUID, View> newViews, Set<UUID> recipients) {
        views.clear();
        views.putAll(newViews);
        KEY.sync(scoreboard, this, recipient -> recipients.contains(recipient.getUuid()));
    }

    /** Server: the countdown alone, synced only when asked (once a second is enough). / 服务端：只更新倒计时，仅在要求时同步（每秒一次即可）。 */
    void countDownTo(int newTicksLeft, boolean sync) {
        ticksLeft = newTicksLeft;
        if (sync) {
            KEY.sync(scoreboard);
        }
    }

    /** Server: back to idle; syncs only when something was showing. / 服务端：回到空闲；仅在有内容展示过时同步。 */
    void clear() {
        boolean wasActive = phase != Phase.IDLE;
        phase = Phase.IDLE;
        ticksLeft = 0;
        views.clear();
        if (wasActive) {
            KEY.sync(scoreboard);
        }
    }

    @Override
    public void writeSyncPacket(RegistryByteBuf buf, ServerPlayerEntity recipient) {
        buf.writeEnumConstant(phase);
        buf.writeVarInt(ticksLeft);
        View view = isOpen() ? viewOf(recipient.getUuid()) : View.NONE;
        buf.writeBoolean(view.concerns());
        if (!view.concerns()) {
            return;
        }
        buf.writeEnumConstant(view.seat());
        writeIds(buf, view.options());
        buf.writeVarInt(view.choice());
        buf.writeNullable(view.role(), (out, id) -> out.writeIdentifier(id));
        buf.writeNullable(view.startsAs(), (out, id) -> out.writeIdentifier(id));
        writeIds(buf, view.traits());
        buf.writeVarInt(view.mates().size());
        for (Mate mate : view.mates()) {
            // A numbered mate travels as its number alone: no UUID and no name is written for it, so nothing of a
            // killer's identity can be on another killer's wire whatever the view held.
            // 编号队友只以编号传输：不为其写入 UUID 与名字，因此无论视图里放了什么，杀手的身份信息都不可能出现在另一名杀手的线路上。
            buf.writeVarInt(mate.number());
            if (!mate.numbered()) {
                buf.writeUuid(mate.id());
                buf.writeString(mate.name(), 64);
            }
            buf.writeVarInt(mate.choice());
            buf.writeNullable(mate.role(), (out, id) -> out.writeIdentifier(id));
        }
        writeIds(buf, view.killerOptions());
        buf.writeVarInt(view.selfNumber());
    }

    @Override
    public void applySyncPacket(RegistryByteBuf buf) {
        phase = buf.readEnumConstant(Phase.class);
        ticksLeft = buf.readVarInt();
        if (!buf.readBoolean()) {
            localView = View.NONE;
            return;
        }
        Seat seat = buf.readEnumConstant(Seat.class);
        List<Identifier> options = readIds(buf);
        int choice = buf.readVarInt();
        Identifier role = buf.readNullable(in -> in.readIdentifier());
        Identifier startsAs = buf.readNullable(in -> in.readIdentifier());
        List<Identifier> traits = readIds(buf);
        int mateCount = buf.readVarInt();
        List<Mate> mates = new ArrayList<>(mateCount);
        for (int i = 0; i < mateCount; i++) {
            int number = buf.readVarInt();
            UUID id = number > 0 ? Mate.numberedId(number) : buf.readUuid();
            String name = number > 0 ? "" : buf.readString(64);
            int mateChoice = buf.readVarInt();
            mates.add(new Mate(id, name, mateChoice, buf.readNullable(in -> in.readIdentifier()), Math.max(0, number)));
        }
        List<Identifier> killerOptions = readIds(buf);
        localView = new View(seat, options, choice, role, startsAs, traits, mates, killerOptions, buf.readVarInt());
    }

    private static void writeIds(RegistryByteBuf buf, List<Identifier> ids) {
        buf.writeVarInt(ids.size());
        for (Identifier id : ids) {
            buf.writeIdentifier(id);
        }
    }

    private static List<Identifier> readIds(RegistryByteBuf buf) {
        int size = buf.readVarInt();
        List<Identifier> ids = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            ids.add(buf.readIdentifier());
        }
        return ids;
    }

    @Override
    public void readFromNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup lookup) {
        // Nothing is saved. / 不写入存档。
    }

    @Override
    public void writeToNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup lookup) {
        // Nothing is saved. / 不写入存档。
    }
}
