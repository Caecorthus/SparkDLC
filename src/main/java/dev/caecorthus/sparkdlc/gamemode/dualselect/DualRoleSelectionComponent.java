package dev.caecorthus.sparkdlc.gamemode.dualselect;

import dev.caecorthus.sparkdlc.SparkDLC;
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
 * The opening pick of a dual-select round, server-wide (one scoreboard component). It lives while Wathe holds the
 * round in STARTING behind the black fade: nothing of the round runs yet, so nothing has to be frozen, and no role has
 * been announced or equipped. Each client receives only its own offer and choice. Nothing is saved: a restart during
 * the pick simply deals again.
 * <p>
 * 双选局的开局抉择，全服一份（记分板组件）。它只存在于 Wathe 把对局停在 STARTING 黑屏期间：此时对局的任何部分都还没运行，
 * 因此无需冻结任何东西，也还没有任何身份被公布或发放道具。每个客户端只收到自己的选项与选择。不写入存档：抉择途中重启只会重新发牌。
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
    public static final int TOTAL_TICKS = CHOOSE_TICKS + REVEAL_TICKS;

    public enum Phase {
        /** No pick running. / 没有进行中的抉择。 */
        IDLE,
        /** Offers are out; Wathe's start is held. / 选项已发出；Wathe 的开局被按住。 */
        CHOOSING,
        /** The pick is over; the next start attempt deals the planned roles. / 抉择结束；下一次开局尝试发放计划好的身份。 */
        READY
    }

    private final Scoreboard scoreboard;

    // Server state. / 服务端状态。
    private final Map<UUID, Offer> offers = new LinkedHashMap<>();
    private final Map<UUID, Integer> choices = new LinkedHashMap<>();
    private final Map<UUID, Vec3d> anchors = new LinkedHashMap<>();
    private final Map<UUID, Role> plan = new LinkedHashMap<>();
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

    /** Whether picks are still accepted. / 是否仍接受选择。 */
    public boolean isChoosing() {
        return phase == Phase.CHOOSING && ticksLeft > REVEAL_TICKS;
    }

    /** Client: the local player's roles, dealt first; one entry means a notice only. / 客户端：本地玩家的身份，发到的在前；只有一项表示仅告示。 */
    public List<Identifier> localOptions() {
        return localOptions;
    }

    /** Client: the local player's pick as the server holds it, -1 before the first click. / 客户端：服务端记录的本地玩家选择，首次点击前为 -1。 */
    public int localChoice() {
        return localChoice;
    }

    void begin(ServerWorld world, Map<UUID, Offer> dealtOffers, Map<UUID, Vec3d> playerAnchors) {
        reset();
        offers.putAll(dealtOffers);
        anchors.putAll(playerAnchors);
        worldKey = world.getRegistryKey();
        phase = Phase.CHOOSING;
        ticksLeft = TOTAL_TICKS;
        lastHoldTick = world.getServer().getTicks();
        sync();
    }

    @Nullable RegistryKey<World> worldKey() {
        return worldKey;
    }

    Map<UUID, Vec3d> anchors() {
        return anchors;
    }

    /** One held start attempt; returns whether the pick is now over. / 一次被按住的开局尝试；返回抉择是否已结束。 */
    boolean countDown(MinecraftServer server) {
        lastHoldTick = server.getTicks();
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
        plan.clear();
        offers.forEach((player, offer) -> plan.put(player, offer.finalRole(choices.getOrDefault(player, 0))));
        offers.clear();
        choices.clear();
        anchors.clear();
        phase = Phase.READY;
        ticksLeft = 0;
        sync();
    }

    /** The planned role of a player for the real deal, or null. / 真正发牌时某名玩家的计划身份，或 null。 */
    @Nullable Role plannedRole(UUID player) {
        return phase == Phase.READY ? plan.get(player) : null;
    }

    void reset() {
        boolean wasActive = phase != Phase.IDLE;
        offers.clear();
        choices.clear();
        anchors.clear();
        plan.clear();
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

    @Override
    public void writeSyncPacket(RegistryByteBuf buf, ServerPlayerEntity recipient) {
        buf.writeEnumConstant(phase);
        buf.writeVarInt(ticksLeft);
        Offer offer = phase == Phase.CHOOSING ? offers.get(recipient.getUuid()) : null;
        List<Identifier> ids = offer == null ? List.of() : offer.ids();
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
