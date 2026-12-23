package dev.caecorthus.sparkdlc.gamemode.dualselect;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.gamemode.DrawPreview;
import dev.caecorthus.sparkdlc.gamemode.dualselect.DualSelectDraw.Seat;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.doctor4t.wathe.api.Role;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.sync.AutoSyncedComponent;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Ordinary boarding or a dual-select opening, server-wide (one scoreboard component). It lives while Wathe holds the
 * round in STARTING behind the black fade: nothing of the round runs yet, so nothing has to be frozen, and no role has
 * been announced or equipped. Each client receives only its own offer and choice, or just its faction without a pick.
 * Nothing is saved: a restart during the pick simply deals again.
 * <p>
 * 普通局登车或双选局的开局抉择，全服一份（记分板组件）。它只存在于 Wathe 把对局停在 STARTING 黑屏期间：此时对局的任何部分都还没运行，
 * 因此无需冻结任何东西，也还没有任何身份被公布或发放道具。每个客户端只收到自己的选项与选择，无抉择时只收到自己的阵营。
 * 不写入存档：抉择途中重启只会重新发牌。
 */
public final class DualRoleSelectionComponent implements AutoSyncedComponent {
    public static final ComponentKey<DualRoleSelectionComponent> KEY = ComponentRegistry.getOrCreate(
            SparkDLC.id("dual_role_selection"),
            DualRoleSelectionComponent.class
    );

    /** Ticks a player may change their pick. / 玩家可以改选的时长（刻）。 */
    public static final int CHOOSE_TICKS = 7 * 20;
    /** Ticks the locked-in role stays on the sheet before the round starts. / 锁定后身份在告示页上停留到开局的时长（刻）。 */
    public static final int REVEAL_TICKS = 3 * 20;
    /** The whole pick, from the deal to the start. / 整个抉择从发牌到开局的时长。 */
    public static final int TOTAL_TICKS = DrawPreview.FACTION_TICKS + CHOOSE_TICKS + REVEAL_TICKS;

    public enum Phase {
        /** No pick running. / 没有进行中的抉择。 */
        IDLE,
        /** Offers are out; Wathe's start is held. / 选项已发出；Wathe 的开局被按住。 */
        CHOOSING,
        /** The pick is over; the next start attempt deals the planned roles. / 抉择结束；下一次开局尝试发放计划好的身份。 */
        READY,
        /** A fixed deal: faction only, no sheet. / 身份已定：只展示阵营，不打开抉择页。 */
        BOARDING
    }

    private final Scoreboard scoreboard;

    // Server state. / 服务端状态。
    private final Map<UUID, Offer> offers = new LinkedHashMap<>();
    private final Map<UUID, Integer> choices = new LinkedHashMap<>();
    private final Map<UUID, Vec3d> anchors = new LinkedHashMap<>();
    private final Map<UUID, Seat> plan = new LinkedHashMap<>();
    private Map<UUID, Seat> seats = plan;
    private @Nullable DualSelectDraw.Boarding boarding;
    private @Nullable RegistryKey<World> worldKey;
    private int lastHoldTick = Integer.MIN_VALUE;

    // Synced state (the server keeps it too). / 同步状态（服务端同样持有）。
    private Phase phase = Phase.IDLE;
    private int ticksLeft;

    // Client view of the local player's offer. / 客户端视角下本地玩家的选项。
    private List<Identifier> localOptions = List.of();
    private int localChoice = -1;

    public DualRoleSelectionComponent(Scoreboard scoreboard, @Nullable MinecraftServer server) {
        this.scoreboard = scoreboard;
    }

    /**
     * What one player was dealt and, when they may pick, the alternative of the same faction. {@code alternative}
     * is null for a player who only sees the notice sheet.
     * 某名玩家被发到的身份，以及其可以选择时的同阵营备选身份。只看告示页的玩家 {@code alternative} 为 null。
     */
    public record Offer(Role dealt, @Nullable Role alternative) {
        List<Identifier> ids() {
            return alternative == null
                    ? List.of(dealt.identifier())
                    : List.of(dealt.identifier(), alternative.identifier());
        }

        Role finalRole(int choice) {
            return choice == 1 && alternative != null ? alternative : dealt;
        }
    }

    public Phase phase() {
        return phase;
    }

    /** Ticks until the round starts. / 距开局的刻数。 */
    public int ticksLeft() {
        return ticksLeft;
    }

    /** The offer supplies the faction before the sheet opens. / 抉择页打开前，先用已发的选项显示阵营。 */
    public boolean showingFaction() {
        return phase == Phase.CHOOSING && ticksLeft > CHOOSE_TICKS + REVEAL_TICKS;
    }

    /** Whether picks are still accepted. / 是否仍接受选择。 */
    public boolean isChoosing() {
        return phase == Phase.CHOOSING && !showingFaction() && ticksLeft > REVEAL_TICKS;
    }

    /** Client: only the recipient's faction for a fixed deal. / 客户端：无需选择的开局仅传收件人自己的阵营。 */
    public @Nullable Identifier localBoardingFaction() {
        return phase == Phase.BOARDING && !localOptions.isEmpty() ? localOptions.getFirst() : null;
    }

    /** Client: the local player's roles, dealt first; one entry means a notice only. / 客户端：本地玩家的身份，发到的在前；只有一项表示仅告示。 */
    public List<Identifier> localOptions() {
        return phase == Phase.CHOOSING ? localOptions : List.of();
    }

    /** Client: the local player's pick as the server holds it, -1 before the first click. / 客户端：服务端记录的本地玩家选择，首次点击前为 -1。 */
    public int localChoice() {
        return localChoice;
    }

    void begin(ServerWorld world, Map<UUID, Offer> dealtOffers, Map<UUID, Vec3d> playerAnchors) {
        reset();
        offers.putAll(dealtOffers);
        phase = Phase.CHOOSING;
        ticksLeft = TOTAL_TICKS;
        hold(world, playerAnchors);
    }

    void board(ServerWorld world, Map<UUID, Role> seats, DualSelectDraw.Boarding fixed, Map<UUID, Vec3d> playerAnchors) {
        reset();
        replaceBoarding(seats, fixed);
        phase = Phase.BOARDING;
        ticksLeft = DrawPreview.FACTION_TICKS;
        hold(world, playerAnchors);
    }

    boolean matchesRoster(List<ServerPlayerEntity> players) {
        return plan.size() == players.size() && players.stream().allMatch(player -> plan.containsKey(player.getUuid()));
    }

    void replaceBoarding(Map<UUID, Role> dealt, DualSelectDraw.Boarding fixed) {
        plan.clear();
        dealt.forEach((uuid, role) -> plan.put(uuid, new Seat(role, fixed.compensation().get(uuid))));
        seats = plan;
        boarding = fixed;
    }

    void reconcileLocks(List<ServerPlayerEntity> players, Map<UUID, Role> forced) {
        seats = DualSelectDraw.reconcile(plan, players, forced, boarding);
    }

    private void hold(ServerWorld world, Map<UUID, Vec3d> playerAnchors) {
        anchors.putAll(playerAnchors);
        worldKey = world.getRegistryKey();
        lastHoldTick = world.getServer().getTicks();
        sync();
    }

    @Nullable DualSelectDraw.Boarding boarding() {
        return boarding;
    }

    @Nullable RegistryKey<World> worldKey() {
        return worldKey;
    }

    Map<UUID, Vec3d> anchors() {
        return anchors;
    }

    /** One held start attempt; returns whether the pick is now over. / 一次被按住的开局尝试；返回抉择是否已结束。 */
    boolean countDown(int serverTick) {
        // The lobby dispatch and the match copy may both attempt the start in one tick.
        // 大厅分发和比赛副本可能在同一刻各尝试一次开局。
        if (lastHoldTick == serverTick) {
            return false;
        }
        lastHoldTick = serverTick;
        ticksLeft--;
        if (ticksLeft <= 0) {
            resolve();
            return true;
        }
        if (ticksLeft % 20 == 0 || ticksLeft == REVEAL_TICKS) {
            sync();
        }
        return false;
    }

    /** Whether Wathe stopped asking to start (the round was stopped or reset). / Wathe 是否已不再尝试开局（对局被停止或重置）。 */
    boolean isAbandoned(MinecraftServer server) {
        return phase != Phase.IDLE && server.getTicks() - lastHoldTick > 1;
    }

    void choose(UUID player, int index) {
        Offer offer = offers.get(player);
        if (!isChoosing() || offer == null || offer.alternative() == null || (index != 0 && index != 1)) {
            return;
        }
        choices.put(player, index);
        sync();
    }

    private void resolve() {
        offers.forEach((player, offer) -> plan.put(player, new Seat(offer.finalRole(choices.getOrDefault(player, 0)), null)));
        offers.clear();
        choices.clear();
        anchors.clear();
        phase = Phase.READY;
        ticksLeft = 0;
        sync();
    }

    /** The planned role of a player for the real deal, or null. / 真正发牌时某名玩家的计划身份，或 null。 */
    @Nullable Role plannedRole(UUID player) {
        Seat seat = seats.get(player);
        return phase == Phase.READY && seat != null ? seat.dealt() : null;
    }

    @Nullable Role compensationRole(UUID player) {
        Seat seat = seats.get(player);
        return seat == null ? null : seat.compensation();
    }

    void reset() {
        boolean wasActive = phase != Phase.IDLE;
        offers.clear();
        choices.clear();
        anchors.clear();
        plan.clear();
        seats = plan;
        boarding = null;
        worldKey = null;
        phase = Phase.IDLE;
        ticksLeft = 0;
        if (wasActive) {
            sync();
        }
    }

    private void sync() {
        KEY.sync(scoreboard);
    }

    private List<Identifier> idsFor(UUID player) {
        if (phase == Phase.BOARDING && boarding != null) {
            Seat seat = seats.get(player);
            return seat == null ? List.of() : List.of(SparkTraitsApi.previewFaction(
                    SparkFactionApi.resolveBaseFaction(seat.shown()), boarding.traits().shownTraitsOf(player)));
        }
        Offer offer = phase == Phase.CHOOSING ? offers.get(player) : null;
        return offer == null ? List.of() : offer.ids();
    }

    @Override
    public void writeSyncPacket(RegistryByteBuf buf, ServerPlayerEntity recipient) {
        // READY normally has zero ticks. A positive countdown keeps older clients off the sheet without a new ordinal.
        // READY 通常为零刻；用正数倒计时表示登车，旧客户端无需新枚举值也不会弹出抉择页。
        buf.writeEnumConstant(phase == Phase.BOARDING ? Phase.READY : phase);
        buf.writeVarInt(ticksLeft);
        List<Identifier> ids = idsFor(recipient.getUuid());
        buf.writeVarInt(ids.size());
        for (Identifier id : ids) {
            buf.writeIdentifier(id);
        }
        buf.writeVarInt(choices.getOrDefault(recipient.getUuid(), -1));
    }

    @Override
    public void applySyncPacket(RegistryByteBuf buf) {
        phase = buf.readEnumConstant(Phase.class);
        ticksLeft = buf.readVarInt();
        if (phase == Phase.READY && ticksLeft > 0) {
            phase = Phase.BOARDING;
        }
        int size = buf.readVarInt();
        List<Identifier> ids = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            ids.add(buf.readIdentifier());
        }
        localOptions = List.copyOf(ids);
        localChoice = buf.readVarInt();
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
