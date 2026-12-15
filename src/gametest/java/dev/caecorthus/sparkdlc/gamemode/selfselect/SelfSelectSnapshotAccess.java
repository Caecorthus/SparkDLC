package dev.caecorthus.sparkdlc.gamemode.selfselect;

import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectComponent.Phase;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectComponent.Seat;
import dev.caecorthus.sparkdlc.trait.api.PlannedRoundTraits;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.ScoreboardRoleSelectorComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * Dev-only door of {@code ./gradlew runHudSnapshot -PhudSnapshotMode=selfselect} into the package-private server
 * state of the self-select opening. It lives in the gametest source set under the feature's own package, which the
 * same class loader serves at run time; production code never sees it. Server thread only.
 * <p>
 * It runs a real opening without Wathe's start attempts, as {@code SelfSelectGameTest} does: the table is dealt by
 * hand ({@link SelfSelectDraw#seated}, the roles in the role map only while the seats and offers are settled), then
 * {@link SelfSelectService#open}, {@link SelfSelectService#choose}, {@link SelfSelectComms#onChat}, {@link SelfSelectService#emote} and
 * {@link SelfSelectDraw#settle} do what they do in a round. What a start attempt would do each tick is done by
 * {@link #hold}: it marks the attempt (an opening not attempted for two ticks is dropped as abandoned) and sends the
 * picks made since the last tick to their audience. The clock does not run: {@link #setClock} and {@link #draw} put
 * it where the picture wants it.
 * <p>
 * {@code ./gradlew runHudSnapshot -PhudSnapshotMode=selfselect} 通往自选开局阶段包私有服务端状态的仅开发用入口。它位于 gametest
 * 源码集中、与该功能同名的包里，运行时由同一个类加载器提供；正式代码从不接触它。仅限服务器线程。
 * 它与 {@code SelfSelectGameTest} 一样，不依赖 Wathe 的开局尝试而运行一次真实的开局阶段：手工发牌（{@link SelfSelectDraw#seated}，
 * 身份只在确定分组与选项期间位于身份表中），随后 {@link SelfSelectService#open}、{@link SelfSelectService#choose}、
 * {@link SelfSelectComms#onChat}、{@link SelfSelectService#emote} 与 {@link SelfSelectDraw#settle} 的行为与对局中完全相同。开局尝试每刻所做的事由 {@link #hold}
 * 代劳：记下这次尝试（两刻没有尝试的开局阶段会被当作已放弃而丢弃），并把上一刻以来的选择发给其受众。计时不走：由
 * {@link #setClock} 与 {@link #draw} 把它放到图片需要的位置。
 */
public final class SelfSelectSnapshotAccess {
    private SelfSelectSnapshotAccess() {
    }

    /**
     * Deals {@code dealt} by hand (in the map's order, which is the order of the ready list) and opens the opening
     * over it: every player gets a trait plan ({@code traits}, or none), {@code locked} are the players an admin
     * decided for, {@code seed} draws the offers.
     * 手工发出 {@code dealt}（按映射的顺序，即就绪名单的顺序）并据此打开开局阶段：每名玩家都有词条方案（{@code traits}，或没有），
     * {@code locked} 为管理员已替其决定的玩家，{@code seed} 用于抽取可选名单。
     *
     * @throws IllegalStateException when another opening is running / 已有开局阶段在进行时
     */
    public static void open(ServerWorld world, Map<ServerPlayerEntity, Role> dealt, Map<UUID, List<Identifier>> traits,
                            Set<UUID> locked, long seed) {
        if (SelfSelectService.current(world.getServer()) != null) {
            throw new IllegalStateException("another self-select opening is running");
        }
        SelfSelectService.open(world, deal(world, dealt, traits, locked, seed));
    }

    private static SelfSelectOpening deal(ServerWorld world, Map<ServerPlayerEntity, Role> dealt,
                                          Map<UUID, List<Identifier>> traits, Set<UUID> locked, long seed) {
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        ScoreboardRoleSelectorComponent selector = ScoreboardRoleSelectorComponent.KEY.get(world.getScoreboard());
        List<ServerPlayerEntity> table = new ArrayList<>(dealt.keySet());
        Map<UUID, Role> before = new HashMap<>(game.getRoles());
        try {
            Map<UUID, PlannedRoundTraits.Entry> entries = new LinkedHashMap<>();
            dealt.forEach((player, role) -> {
                game.getRoles().put(player.getUuid(), role);
                entries.put(player.getUuid(), new PlannedRoundTraits.Entry(List.of(),
                        traits.getOrDefault(player.getUuid(), List.of()), List.of(), role.identifier()));
            });
            return SelfSelectDraw.seated(world, game, table, new PlannedRoundTraits(entries), locked,
                    selector.createSelectionContext(world, game, table), new Random(seed));
        } finally {
            game.getRoles().clear();
            game.getRoles().putAll(before);
        }
    }

    /** The roles offered to the pickers of {@code seat}; empty when nobody of it picks. / {@code seat} 的自选者可选的身份；该分组无人自选时为空。 */
    public static List<Identifier> offered(MinecraftServer server, Seat seat) {
        SelfSelectOpening opening = SelfSelectService.current(server);
        SelfSelectOpening.Group group = opening == null ? null : opening.groups.get(seat);
        return group == null ? List.of() : group.offeredIds();
    }

    /**
     * A pick as the server takes it from a client ({@link SelfSelectService#choose}); returns whether the opening now
     * holds it. / 服务端从客户端收到的一次选择（{@link SelfSelectService#choose}）；返回开局阶段此刻是否记录了它。
     */
    public static boolean pick(ServerPlayerEntity player, int index) {
        SelfSelectService.choose(player, index);
        return pickOf(player.getServer(), player.getUuid()) == index;
    }

    /** The pick the opening holds for {@code player}, -1 for none. / 开局阶段为 {@code player} 记录的选择；没有则为 -1。 */
    public static int pickOf(@Nullable MinecraftServer server, UUID player) {
        SelfSelectOpening opening = server == null ? null : SelfSelectService.current(server);
        return opening == null ? -1 : opening.picks.getOrDefault(player, -1);
    }

    /**
     * One faction chat line as the server takes it from a client ({@link SelfSelectComms#onChat}): relayed to the
     * sender's faction as {@link SelfSelectChatS2CPayload}, or dropped by the same rules.
     * 服务端从客户端收到的一行阵营聊天（{@link SelfSelectComms#onChat}）：以 {@link SelfSelectChatS2CPayload} 转发给发送者的本阵营，
     * 或按同样的规则丢弃。
     */
    public static void say(ServerPlayerEntity sender, String text) {
        SelfSelectComms.onChat(sender, text);
    }

    /** The stand-in's packet takes the same handler as a picker's, including offer lookup and numbering.
     * 替身的表情包走真实玩家的处理入口，包括查询可选身份与匿名编号。 */
    public static void emote(ServerPlayerEntity sender, SelfSelectEmoteC2SPayload packet) {
        SelfSelectService.emote(sender, packet.emote(), packet.option());
    }

    /** Sets the clock and syncs the whole board to everyone. / 设置计时并把整块告示板同步给所有人。 */
    public static void setClock(MinecraftServer server, int ticksLeft) {
        SelfSelectService.board(server).countDownTo(ticksLeft, true);
    }

    /**
     * End of every server tick while an opening is staged: what a held start attempt does besides moving the clock.
     * The attempt is marked, and the picks made since the last tick go to their audience, once.
     * 布置了开局阶段期间每个服务器刻结束时：被按住的开局尝试除了走计时之外所做的事。记下这次尝试，并把上一刻以来的选择一次性
     * 发给其受众。
     */
    public static void hold(MinecraftServer server) {
        SelfSelectOpening opening = SelfSelectService.current(server);
        if (opening == null) {
            return;
        }
        opening.lastHoldTick = server.getTicks();
        SelfSelectComponent board = SelfSelectService.board(server);
        if (board.phase() != Phase.CHOOSING) {
            return;
        }
        Set<UUID> audience = opening.takePickAudience();
        if (!audience.isEmpty()) {
            board.publishTo(opening.views(), audience);
        }
    }

    /**
     * Closes the picks as the last choosing tick does: the lottery ({@link SelfSelectDraw#settle}) with {@code seed},
     * then the board in {@link Phase#READING} with {@code ticksLeft} on the clock.
     * 像选择阶段的最后一刻那样截止选择：以 {@code seed} 抽签（{@link SelfSelectDraw#settle}），随后告示板进入
     * {@link Phase#READING}，计时为 {@code ticksLeft}。
     */
    public static void draw(ServerWorld world, long seed, int ticksLeft) {
        SelfSelectOpening opening = SelfSelectService.current(world.getServer());
        if (opening == null) {
            throw new IllegalStateException("no self-select opening is running");
        }
        SelfSelectDraw.settle(opening, world, GameWorldComponent.KEY.get(world), new Random(seed));
        SelfSelectService.board(world.getServer()).publish(Phase.READING, ticksLeft, opening.views());
        opening.picksSent();
    }

    /**
     * Whether {@code player} would get the role they picked if the same table were dealt with {@code seed},
     * {@code picks} (indices into each picker's offer) were made and the lottery ran with {@code seed}: a dry run on
     * an opening that is never opened, so a scene can look for a seed with the outcome it wants to show. The pickers
     * must be in the world, as for the real lottery.
     * 若以 {@code seed} 发出同一桌、做出 {@code picks}（各自可选名单的下标）并以 {@code seed} 抽签，{@code player} 是否会拿到
     * 自己选的身份：在一个从不打开的开局阶段上试跑，场景可以借此寻找能得到所要展示结果的种子。与真正的抽签一样，自选者必须在
     * 世界中。
     */
    public static boolean wouldWin(ServerWorld world, Map<ServerPlayerEntity, Role> dealt,
                                   Map<UUID, List<Identifier>> traits, Set<UUID> locked, long seed,
                                   Map<UUID, Integer> picks, UUID player) {
        SelfSelectOpening opening = deal(world, dealt, traits, locked, seed);
        picks.forEach(opening::pick);
        SelfSelectDraw.settle(opening, world, GameWorldComponent.KEY.get(world), new Random(seed));
        Seat seat = opening.seats.get(player);
        SelfSelectOpening.Group group = seat == null ? null : opening.groups.get(seat);
        int index = picks.getOrDefault(player, -1);
        return group != null && index >= 0 && index < group.offered().size()
                && opening.drawn.get(player) == group.offered().get(index);
    }

    /**
     * Drops the running opening the way an abandoned one goes: the board closes on every client and the silence
     * ends. Nothing when none runs.
     * 像被放弃的开局阶段那样丢弃进行中的开局阶段：所有客户端的告示板关闭，沉默结束。没有进行中的开局阶段时什么都不做。
     */
    public static void close(MinecraftServer server) {
        SelfSelectOpening opening = SelfSelectService.current(server);
        if (opening == null) {
            return;
        }
        opening.lastHoldTick = server.getTicks() - 10;
        SelfSelectService.dropAbandonedOpening(server);
    }
}
