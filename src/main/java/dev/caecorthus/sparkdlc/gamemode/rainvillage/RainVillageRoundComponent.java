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
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * The running Rain-Prayer Village round of one world (CCA {@code sparkdlc:rain_village_round}): who is on which side
 * and, on the server only, whether the result has been written and whether this round is the one that turned the
 * server-wide body-health switch on (so that the round's end turns it back off). The sides are synced to every client of the world,
 * since the same rules answer there: whom the body-health pool covers ({@code BodyPoolCoverage}), who may affect
 * whom, whom instinct outlines. Saved with the world, because Wathe saves its running game too: a server that
 * restarts in the middle of a round comes back with the same sides instead of a game nothing can end. Empty outside
 * a round, which is what {@link #active()} says.
 * <p>
 * The sides are read off the server and render threads as well (an instinct policy is asked by the entity-culling
 * thread), so they are one immutable map that is replaced, never changed in place.
 * <p>
 * 某个世界里正在进行的祈雨村对局（CCA {@code sparkdlc:rain_village_round}）：谁在哪个阵营，以及仅在服务端保存的“结果是否已写入”
 * 和“全服部位血量开关是否由本局打开”（这样对局结束时会把它关回去）。
 * 阵营会同步给该世界的所有客户端，因为同样的规则也在客户端作答：部位血量池覆盖谁（{@code BodyPoolCoverage}）、谁能影响谁、本能
 * 勾勒谁。随世界存盘，因为 Wathe 也会保存进行中的对局：对局中途重启的服务器会带着同样的阵营回来，而不是留下一局无人能结束的游戏。
 * 对局之外为空，{@link #active()} 说的就是这一点。
 * <p>
 * 阵营表也会在服务端线程与渲染线程之外被读取（实体剔除线程会询问本能策略），因此它是一张不可变的映射，只会整体替换，从不原地修改。
 */
public final class RainVillageRoundComponent implements AutoSyncedComponent {
    public static final ComponentKey<RainVillageRoundComponent> KEY = ComponentRegistry.getOrCreate(
            SparkDLC.id("rain_village_round"), RainVillageRoundComponent.class);

    private static final String DECIDED_KEY = "Decided";
    private static final String HEALTH_MODE_FORCED_KEY = "HealthModeForced";
    private static final String MEMBERS_KEY = "Members";
    private static final String MEMBER_ID_KEY = "Id";
    private static final String MEMBER_SIDE_KEY = "Side";

    private final World world;
    // Immutable; replaced as a whole (see the class note). / 不可变；只会整体替换（见类说明）。
    private volatile Map<UUID, RainVillageSide> sides = Map.of();
    // Server only. / 仅服务端。
    private boolean decided;
    // Server only: this round turned the server-wide body-health switch on and owes turning it back off.
    // 仅服务端：全服部位血量开关由本局打开，结束时要负责把它关回去。
    private boolean healthModeForced;

    public RainVillageRoundComponent(World world) {
        this.world = world;
    }

    /** Whether a Rain-Prayer Village round runs in this world. / 该世界是否正在进行祈雨村对局。 */
    public boolean active() {
        return !sides.isEmpty();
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

    /**
     * Server only: whether this round turned the server-wide body-health switch on. Kept until
     * {@code RainVillageService} has given the switch back, also across {@link #clear()}.
     * 仅服务端：全服部位血量开关是否由本局打开。在 {@code RainVillageService} 归还开关之前一直保留，{@link #clear()} 也不清除它。
     */
    public boolean healthModeForced() {
        return healthModeForced;
    }

    /** Server only. / 仅服务端。 */
    public void setHealthModeForced(boolean forced) {
        healthModeForced = forced;
    }

    /** Server only: begins a round with these sides. / 仅服务端：以这些阵营开始一局。 */
    public void begin(Map<UUID, RainVillageSide> assigned) {
        sides = Collections.unmodifiableMap(new LinkedHashMap<>(assigned));
        decided = false;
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
        decided = false;
        KEY.sync(world);
    }

    @Override
    public void writeSyncPacket(RegistryByteBuf buf, ServerPlayerEntity recipient) {
        Map<UUID, RainVillageSide> current = sides;
        buf.writeVarInt(current.size());
        current.forEach((player, side) -> {
            buf.writeUuid(player);
            buf.writeVarInt(side.ordinal());
        });
    }

    @Override
    public void applySyncPacket(RegistryByteBuf buf) {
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
        decided = !saved.isEmpty() && tag.getBoolean(DECIDED_KEY);
        healthModeForced = tag.getBoolean(HEALTH_MODE_FORCED_KEY);
    }

    @Override
    public void writeToNbt(NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        // Outside the sides: the debt outlives the round until the switch is given back.
        // 写在阵营之外：在开关归还之前，这笔账比对局活得更久。
        if (healthModeForced) {
            tag.putBoolean(HEALTH_MODE_FORCED_KEY, true);
        }
        Map<UUID, RainVillageSide> current = sides;
        if (current.isEmpty()) {
            // Nothing else outside a round. / 对局之外不再写其他内容。
            return;
        }
        tag.putBoolean(DECIDED_KEY, decided);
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
