package dev.caecorthus.sparkdlc.gamemode.rainvillage;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.sync.AutoSyncedComponent;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The running Rain-Prayer Village round of one world (CCA {@code sparkdlc:rain_village_round}): who is on which side,
 * which of the two worlds it is in and, on the server only, how many players and how much of an Operator's life it
 * started with, who voted to leave the surface, who waits to come back to life, who has left, what the Sack Ghost's
 * death must not give back, and whether the result has been written. The sides are synced to every client of the
 * world, since the same rules answer there: whom the body-health pool covers ({@code BodyPoolCoverage}), who may affect
 * whom, whom instinct outlines. Saved with the world, because Wathe saves its running game too: a server that
 * restarts in the middle of a round comes back with the same sides instead of a game nothing can end. Empty outside
 * a round, which is what {@link #active()} says. Nothing that outlives the world is kept here: the server-wide
 * body-health switch a round may have turned on is accounted for beside the switch ({@code HealthModeComponent}).
 * <p>
 * The sides are read off the server and render threads as well (an instinct policy is asked by the entity-culling
 * thread), so they are one immutable map that is replaced, never changed in place.
 * <p>
 * 某个世界里正在进行的祈雨村对局（CCA {@code sparkdlc:rain_village_round}）：谁在哪个阵营、处于两个世界中的哪一个，以及仅在服务端保存的开局人数与干员血量、离开表世界的投票、等待归来的玩家、
 * 已离开的玩家、布袋鬼的死亡不得归还的内容与“结果是否已写入”。
 * 阵营会同步给该世界的所有客户端，因为同样的规则也在客户端作答：部位血量池覆盖谁（{@code BodyPoolCoverage}）、谁能影响谁、本能
 * 勾勒谁。随世界存盘，因为 Wathe 也会保存进行中的对局：对局中途重启的服务器会带着同样的阵营回来，而不是留下一局无人能结束的游戏。
 * 对局之外为空，{@link #active()} 说的就是这一点。这里不保存任何比世界活得更久的东西：对局可能打开的全服部位血量开关记在开关
 * 旁边（{@code HealthModeComponent}）。
 * <p>
 * 阵营表也会在服务端线程与渲染线程之外被读取（实体剔除线程会询问本能策略），因此它是一张不可变的映射，只会整体替换，从不原地修改。
 */
public final class RainVillageRoundComponent implements AutoSyncedComponent {
    public static final ComponentKey<RainVillageRoundComponent> KEY = ComponentRegistry.getOrCreate(
            SparkDLC.id("rain_village_round"), RainVillageRoundComponent.class);

    private static final String DECIDED_KEY = "Decided";
    private static final String PHASE_KEY = "Phase";
    private static final String START_PLAYERS_KEY = "StartPlayers";
    private static final String OPERATOR_TOTAL_KEY = "OperatorTotal";
    private static final String MEMBERS_KEY = "Members";
    private static final String MEMBER_ID_KEY = "Id";
    private static final String MEMBER_SIDE_KEY = "Side";

    private final World world;
    // Immutable; replaced as a whole (see the class note). / 不可变；只会整体替换（见类说明）。
    private volatile Map<UUID, RainVillageSide> sides = Map.of();
    // Read off the server and render threads like the sides. / 与阵营表一样会在服务端线程与渲染线程之外被读取。
    private volatile RainVillagePhase phase = RainVillagePhase.SURFACE;
    // Server only. / 仅服务端。
    private boolean decided;
    private int startPlayers;
    private int operatorTotal;
    // Server only, not saved: a restart sends everybody through the join hook again, and a vote is quickly cast.
    // 仅服务端，不存盘：重启会让所有人重新经过加入钩子，投票也可以马上重投。
    private final Set<UUID> skipVotes = new HashSet<>();
    private final Map<UUID, Integer> waiting = new LinkedHashMap<>();
    private final Map<UUID, Integer> away = new HashMap<>();
    private final Map<UUID, GhostMemory> ghostMemories = new HashMap<>();

    /**
     * What a Sack Ghost's death must not give back: the world time at which its realm is ready again, and whether it
     * has drawn the Shroud of this round. / 布袋鬼的死亡不得归还的内容：里世界再次就绪的世界时间，以及是否已抽到本局的隐身。
     */
    record GhostMemory(long realmReadyAt, boolean shroudDrawn) {
    }

    public RainVillageRoundComponent(World world) {
        this.world = world;
    }

    /** Whether a Rain-Prayer Village round runs in this world. / 该世界是否正在进行祈雨村对局。 */
    public boolean active() {
        return !sides.isEmpty();
    }

    /** Both sides: whether a round is in the surface world, where nobody can hurt anybody. / 两端通用：是否有对局处于表世界（谁也伤不了谁）。 */
    public boolean onSurface() {
        return active() && phase == RainVillagePhase.SURFACE;
    }

    /** Both sides: whether a round is in the underworld. / 两端通用：是否有对局处于里世界。 */
    public boolean inUnderworld() {
        return active() && phase == RainVillagePhase.UNDERWORLD;
    }

    /** Server only: the round leaves the surface world. / 仅服务端：对局离开表世界。 */
    void enterUnderworld() {
        phase = RainVillagePhase.UNDERWORLD;
        skipVotes.clear();
        KEY.sync(world);
    }

    /** Server only: the number of players the round started with, which later joiners do not change. / 仅服务端：开局人数，之后加入的玩家不会改变它。 */
    public int startPlayers() {
        return startPlayers;
    }

    /**
     * Server only: the sum of an Operator's part maxima when the round started, the unit of every soul's life; a
     * change of the setting during the round does not reach it.
     * 仅服务端：开局时干员各部位上限之和，即每条怨魂生命的单位；对局期间更改设置不会影响它。
     */
    int operatorTotal() {
        return operatorTotal;
    }

    /** Server only: who voted to leave the surface; the phase service's to change. / 仅服务端：投票离开表世界的玩家；由阶段服务修改。 */
    Set<UUID> skipVotes() {
        return skipVotes;
    }

    /** Server only: who waits to come back to life, with the ticks left; the revival service's to change. / 仅服务端：等待归来的玩家及剩余 tick；由复活服务修改。 */
    Map<UUID, Integer> waiting() {
        return waiting;
    }

    /**
     * Server only: for how many ticks each soul has been neither alive nor waiting online; the revival service's to
     * change. / 仅服务端：每名怨魂既不存活、也不在线等待已有多少 tick；由复活服务修改。
     */
    Map<UUID, Integer> away() {
        return away;
    }

    /** Server only: what the Sack Ghost's next life takes over from the last; the revival service's to change. / 仅服务端：布袋鬼的下一条生命从上一条继承的内容；由复活服务修改。 */
    Map<UUID, GhostMemory> ghostMemories() {
        return ghostMemories;
    }

    /** Server only: puts a player on a side in the middle of the round. / 仅服务端：在对局中途把玩家放进某个阵营。 */
    void setSide(UUID player, RainVillageSide side) {
        if (sides.get(player) == side) {
            return;
        }
        Map<UUID, RainVillageSide> changed = new LinkedHashMap<>(sides);
        changed.put(player, side);
        sides = Collections.unmodifiableMap(changed);
        KEY.sync(world);
        // Its packet depends on the side: a killed Operator's client must forget the places.
        // 它的数据包取决于阵营：被杀的干员，其客户端必须忘掉那些位置。
        RainVillageRiteComponent.KEY.sync(world);
    }

    /** The side of a player, null for a player who is in no side. / 玩家所在的阵营；不属于任何阵营时为 null。 */
    public @Nullable RainVillageSide sideOf(UUID player) {
        return sides.get(player);
    }

    public @Nullable RainVillageSide sideOf(PlayerEntity player) {
        return sideOf(player.getUuid());
    }

    /** Whether the player is in one of the two sides of the running round. / 玩家是否属于进行中对局的某一阵营。 */
    public boolean isMember(PlayerEntity player) {
        return sides.containsKey(player.getUuid());
    }

    public boolean sameSide(PlayerEntity first, PlayerEntity second) {
        Map<UUID, RainVillageSide> current = sides;
        RainVillageSide side = current.get(first.getUuid());
        return side != null && side == current.get(second.getUuid());
    }

    /** Every member with its side, in the order the round dealt them; unmodifiable. / 每名成员及其阵营，按对局分配的顺序；不可修改。 */
    public Map<UUID, RainVillageSide> sides() {
        return sides;
    }

    /** Server only: whether this round's result has been written. / 仅服务端：本局结果是否已写入。 */
    public boolean decided() {
        return decided;
    }

    /** Server only: begins a round with these sides and this {@link #operatorTotal}. / 仅服务端：以这些阵营与 {@link #operatorTotal} 开始一局。 */
    public void begin(Map<UUID, RainVillageSide> assigned, int operatorPartTotal) {
        sides = Collections.unmodifiableMap(new LinkedHashMap<>(assigned));
        phase = RainVillagePhase.SURFACE;
        decided = false;
        startPlayers = assigned.size();
        operatorTotal = operatorPartTotal;
        forgetTransient();
        KEY.sync(world);
    }

    /** Server only. / 仅服务端。 */
    public void markDecided() {
        decided = true;
    }

    /** Server only: ends the round; a no-op when none runs. / 仅服务端：结束对局；没有对局时什么也不做。 */
    public void clear() {
        if (!active() && !decided) {
            return;
        }
        sides = Map.of();
        phase = RainVillagePhase.SURFACE;
        decided = false;
        startPlayers = 0;
        operatorTotal = 0;
        forgetTransient();
        KEY.sync(world);
        // The objectives live exactly as long as the round. / 目标与对局同生同灭。
        RainVillageRiteComponent.KEY.get(world).clear();
    }

    private void forgetTransient() {
        skipVotes.clear();
        waiting.clear();
        away.clear();
        ghostMemories.clear();
    }

    @Override
    public void writeSyncPacket(RegistryByteBuf buf, ServerPlayerEntity recipient) {
        Map<UUID, RainVillageSide> current = sides;
        buf.writeVarInt(phase.ordinal());
        buf.writeVarInt(current.size());
        current.forEach((player, side) -> {
            buf.writeUuid(player);
            buf.writeVarInt(side.ordinal());
        });
    }

    @Override
    public void applySyncPacket(RegistryByteBuf buf) {
        phase = RainVillagePhase.byOrdinal(buf.readVarInt());
        Map<UUID, RainVillageSide> received = new LinkedHashMap<>();
        int size = buf.readVarInt();
        for (int i = 0; i < size; i++) {
            UUID player = buf.readUuid();
            RainVillageSide side = RainVillageSide.byOrdinal(buf.readVarInt());
            if (side != null) {
                received.put(player, side);
            }
        }
        sides = Collections.unmodifiableMap(received);
    }

    @Override
    public void readFromNbt(NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        Map<UUID, RainVillageSide> saved = new LinkedHashMap<>();
        NbtList members = tag.getList(MEMBERS_KEY, NbtElement.COMPOUND_TYPE);
        for (int i = 0; i < members.size(); i++) {
            NbtCompound member = members.getCompound(i);
            RainVillageSide side = RainVillageSide.byId(member.getString(MEMBER_SIDE_KEY));
            if (member.containsUuid(MEMBER_ID_KEY) && side != null) {
                saved.put(member.getUuid(MEMBER_ID_KEY), side);
            }
        }
        sides = Collections.unmodifiableMap(saved);
        phase = RainVillagePhase.byOrdinal(tag.getInt(PHASE_KEY));
        decided = !saved.isEmpty() && tag.getBoolean(DECIDED_KEY);
        startPlayers = tag.getInt(START_PLAYERS_KEY);
        operatorTotal = tag.getInt(OPERATOR_TOTAL_KEY);
    }

    @Override
    public void writeToNbt(NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        Map<UUID, RainVillageSide> current = sides;
        if (current.isEmpty()) {
            // Nothing outside a round. / 对局之外什么也不写。
            return;
        }
        tag.putBoolean(DECIDED_KEY, decided);
        tag.putInt(PHASE_KEY, phase.ordinal());
        tag.putInt(START_PLAYERS_KEY, startPlayers);
        tag.putInt(OPERATOR_TOTAL_KEY, operatorTotal);
        NbtList members = new NbtList();
        current.forEach((id, side) -> {
            NbtCompound member = new NbtCompound();
            member.putUuid(MEMBER_ID_KEY, id);
            member.putString(MEMBER_SIDE_KEY, side.id());
            members.add(member);
        });
        tag.put(MEMBERS_KEY, members);
    }
}
