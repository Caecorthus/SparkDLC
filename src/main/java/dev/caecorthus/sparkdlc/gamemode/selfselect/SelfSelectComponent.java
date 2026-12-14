package dev.caecorthus.sparkdlc.gamemode.selfselect;

import dev.caecorthus.sparkdlc.SparkDLC;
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
    /** The whole opening, from the deal to the start. / 整个开局阶段从发牌到开局的时长。 */
    public static final int TOTAL_TICKS = CHOOSE_TICKS + READ_TICKS;

    public enum Phase {
        /** No opening running. / 没有进行中的开局阶段。 */
        IDLE,
        /** Picks are open; Wathe's start is held. / 选择开放中；Wathe 的开局被按住。 */
        CHOOSING,
        /** The draw is done, everyone reads their final role; the start is still held. / 抽签已完成，所有人阅读最终身份；开局仍被按住。 */
        READING,
        /** The opening is over; the next start attempt deals the planned roles. / 开局阶段结束；下一次开局尝试发放计划好的身份。 */
        READY
    }

    /** The group a player sits in during the opening. / 玩家在开局阶段所属的分组。 */
    public enum Seat {
        /**
         * Keeps the dealt role and only reads its guide: civilians, police, neutrals, and the killers who do not pick
         * (carrying Conscience, owner 2026-12-14; locked by an admin; holding a role dealt with another player's).
         * 保留发到的身份、只阅读指南：平民、警职、中立，以及不自选的杀手（带【善良】，所有者 2026-12-14；被管理员锁定；持有与
         * 其他玩家的身份一同发放的身份）。
         */
        VIEWER,
        /** Picks a killer role; knows no teammate and may not communicate. / 选择杀手身份；不知道队友，也不能交流。 */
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

        /** Whether this seat sees its faction and may talk to it during the opening. / 该分组在开局阶段是否能看到本阵营并与之交流。 */
        public boolean talks() {
            return this == WITCH || this == JIAHAO;
        }
    }

    /**
     * One player of the recipient's faction, as the recipient sees them: their current pick ({@code choice}, an index
     * into the shared options, -1 for none) while picks are open and their final role once the draw is done.
     * 接收者所在阵营的一名玩家（接收者视角）：选择开放期间为其当前选择（{@code choice}，共享选项的下标，-1 表示未选），抽签完成后为
     * 其最终身份。
     */
    public record Mate(UUID id, String name, int choice, @Nullable Identifier role) {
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
     * {@link Seat#talks()}; empty otherwise.</li>
     * <li>{@code killerOptions}: for the Undercover only, the roles the killers may pick from; empty otherwise.</li>
     * </ul>
     * 一名玩家在开局阶段被告知的全部内容。{@code options}：其分组可选的身份（该组每名自选者同一份名单；不自选的玩家——观看者，
     * 或保留发到身份的阵营成员——为空）；{@code choice}：本人的
     * 选择（{@code options} 的下标，-1 表示未选）；{@code role}：其阅读指南的身份（不自选的玩家从第一刻起就有，自选者在抽签完成即
     * {@link Phase#READING} 时得到，之前为 null）；{@code startsAs}：开局身份与 {@code role} 不同时的开局身份（选了需晋升身份的魔女
     * 以魔化使开局），否则为 null；{@code traits}：本人的词条，与 {@code role} 同时给出；{@code mates}：可交流分组的本阵营玩家
     * （含本人），否则为空；{@code killerOptions}：仅卧底可见的杀手可选身份，否则为空。
     */
    public record View(
            Seat seat,
            List<Identifier> options,
            int choice,
            @Nullable Identifier role,
            @Nullable Identifier startsAs,
            List<Identifier> traits,
            List<Mate> mates,
            List<Identifier> killerOptions
    ) {
        /** A player the opening does not concern. / 与开局阶段无关的玩家。 */
        public static final View NONE = new View(Seat.VIEWER, List.of(), -1, null, null, List.of(), List.of(), List.of());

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

    /** Whether the opening is on screen: picks open or the final roles being read. / 开局阶段是否正在展示：选择开放中或正在阅读最终身份。 */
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
     * tick, for all the picks of that tick. A pick changes nothing for anybody outside its audience (the picker, and
     * the faction of a seat that talks), so nobody else is sent a packet: a packet off the countdown's cadence would
     * tell a modified client when somebody picked, and one pick would cost a packet per online player.
     * 服务端：替换各视图，但只把告示板同步给 {@code recipients}；服务每刻至多调用一次，一并带上该刻内的全部选择。一次选择不会改变
     * 其受众（选择者本人，以及可交流分组的整个阵营）之外任何人看到的内容，因此不向其他人发包：偏离倒计时节奏的数据包会让改过的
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
            buf.writeUuid(mate.id());
            buf.writeString(mate.name(), 64);
            buf.writeVarInt(mate.choice());
            buf.writeNullable(mate.role(), (out, id) -> out.writeIdentifier(id));
        }
        writeIds(buf, view.killerOptions());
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
            UUID id = buf.readUuid();
            String name = buf.readString(64);
            int mateChoice = buf.readVarInt();
            mates.add(new Mate(id, name, mateChoice, buf.readNullable(in -> in.readIdentifier())));
        }
        localView = new View(seat, options, choice, role, startsAs, traits, mates, readIds(buf));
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
