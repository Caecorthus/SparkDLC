package dev.caecorthus.sparkdlc.gamemode.rainvillage;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.sync.AutoSyncedComponent;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The objectives of the running Rain-Prayer Village round of one world (CCA {@code sparkdlc:rain_village_rite}): the
 * altar, the keepsakes ({@link RainVillageRelic}) the map has a place for, and where each of them is. What happens to
 * them is {@link RainVillageRiteService}'s; a round on a map without places has none ({@link #hasObjectives()}).
 * Lives exactly as long as the round ({@link RainVillageRoundComponent} clears it) and is saved with it, progress
 * included, so no progress is ever lost.
 * <p>
 * Synced on a change of state only, never for progress. A client whose player is no Operator is sent the states alone,
 * without the altar, the positions and the carriers, so a player who changes sides is synced anew
 * ({@link RainVillageRoundComponent#setSide}). What clients read ({@link #relics()}, {@link #altar()}) is immutable and
 * replaced as a whole, for the readers off the server and render threads the round component names.
 * <p>
 * 某个世界里进行中的祈雨村对局的目标（CCA {@code sparkdlc:rain_village_rite}）：祭坛、地图设有位置的信物（{@link RainVillageRelic}），
 * 以及每件信物如今在哪里。它们的变化由 {@link RainVillageRiteService} 负责；没有设置位置的地图上，对局没有目标
 * （{@link #hasObjectives()}）。它与对局同生同灭（由 {@link RainVillageRoundComponent} 清除），并连同进度随对局存盘，因此进度从不丢失。
 * <p>
 * 只在状态变化时同步，从不为进度同步。不是干员的玩家，其客户端只会收到状态，收不到祭坛、位置与携带者，因此换了阵营的玩家会被重新
 * 同步（{@link RainVillageRoundComponent#setSide}）。客户端读取的内容（{@link #relics()}、{@link #altar()}）不可变、只会整体替换，
 * 以照顾对局组件所说的服务端线程与渲染线程之外的读取者。
 */
public final class RainVillageRiteComponent implements AutoSyncedComponent {
    public static final ComponentKey<RainVillageRiteComponent> KEY = ComponentRegistry.getOrCreate(
            SparkDLC.id("rain_village_rite"), RainVillageRiteComponent.class);

    private static final String ALTAR_KEY = "Altar";
    private static final String FINALE_KEY = "Finale";
    private static final String RELICS_KEY = "Relics";
    private static final String RELIC_ID_KEY = "Id";
    private static final String RELIC_STATE_KEY = "State";
    private static final String RELIC_RELEASE_KEY = "Release";
    private static final String RELIC_POSITION_KEY = "Position";
    private static final String RELIC_CARRIER_KEY = "Carrier";

    /** Where a keepsake is; the ordinal is the wire value and the save value. / 信物处于何种状态；序号即网络与存盘所用的值。 */
    public enum State {
        /** At its place, held by a dead one who is not released yet. / 在原处，由尚未超度的亡魂持有。 */
        BOUND,
        /** With a living Operator. / 由一名存活的干员携带。 */
        CARRIED,
        /** On the ground, where its carrier last stood. / 落在携带者最后站立的地方。 */
        FALLEN,
        /** On the altar, for good. / 已供上祭坛，不再改变。 */
        OFFERED;

        private static final State[] VALUES = values();

        private static State byOrdinal(int ordinal) {
            return ordinal >= 0 && ordinal < VALUES.length ? VALUES[ordinal] : BOUND;
        }
    }

    /**
     * One keepsake. {@code position}: the place of a bound one, where a fallen one lies, else null. {@code carrier}:
     * who carries it, else null. On the client of a player who is no Operator both are always null.
     * 一件信物。{@code position}：未超度时为其所在地，掉落时为落点，否则为 null。{@code carrier}：携带者，否则为 null。在非干员玩家的
     * 客户端上二者始终为 null。
     */
    public record RelicView(RainVillageRelic relic, State state, @Nullable Vec3d position, @Nullable UUID carrier) {
    }

    private final World world;
    private volatile List<RelicView> relics = List.of();
    private volatile @Nullable Vec3d altar;
    // Server only. / 仅服务端。
    private final Map<RainVillageRelic, Integer> release = new EnumMap<>(RainVillageRelic.class);
    private final Map<RainVillageRelic, Vec3d> fallAt = new EnumMap<>(RainVillageRelic.class);
    private int finale;
    // Server only, not saved: an offering needs an unbroken stay. / 仅服务端，不存盘：供奉需要不间断地停留。
    private final Map<UUID, Integer> offering = new HashMap<>();

    public RainVillageRiteComponent(World world) {
        this.world = world;
    }

    /** Both sides: whether the running round has an altar and keepsakes. / 两端通用：进行中的对局是否有祭坛与信物。 */
    public boolean hasObjectives() {
        return !relics.isEmpty();
    }

    /** Both sides: the keepsakes of the round, in their fixed order; unmodifiable. / 两端通用：本局的信物，顺序固定；不可修改。 */
    public List<RelicView> relics() {
        return relics;
    }

    /** The altar; null without objectives and on the client of a player who is no Operator. / 祭坛；没有目标时、以及在非干员玩家的客户端上为 null。 */
    public @Nullable Vec3d altar() {
        return altar;
    }

    /** Both sides: whether every keepsake of the round lies on the altar. / 两端通用：本局的信物是否已全部供上祭坛。 */
    public boolean allOffered() {
        return hasObjectives() && count(State.OFFERED) == relics.size();
    }

    int count(State state) {
        int count = 0;
        for (RelicView view : relics) {
            if (view.state() == state) {
                count++;
            }
        }
        return count;
    }

    // ---- Server only / 仅服务端 ----

    void begin(Vec3d altar, Map<RainVillageRelic, Vec3d> places) {
        forget();
        this.altar = altar;
        List<RelicView> bound = new ArrayList<>();
        places.forEach((relic, place) -> bound.add(new RelicView(relic, State.BOUND, place, null)));
        relics = List.copyOf(bound);
        KEY.sync(world);
    }

    void clear() {
        if (hasObjectives()) {
            forget();
            KEY.sync(world);
        }
    }

    private void forget() {
        relics = List.of();
        altar = null;
        release.clear();
        fallAt.clear();
        finale = 0;
        offering.clear();
    }

    /** One more tick of releasing the dead one who holds {@code relic}; returns the ticks so far. / 为持有 {@code relic} 的亡魂再超度一 tick；返回累计 tick。 */
    int addRelease(RainVillageRelic relic) {
        return release.merge(relic, 1, Integer::sum);
    }

    int releaseTicks(RainVillageRelic relic) {
        return release.getOrDefault(relic, 0);
    }

    /** One more tick of the finale; returns the ticks so far. / 终幕再推进一 tick；返回累计 tick。 */
    int addFinale() {
        return ++finale;
    }

    /** For how many unbroken ticks each carrier has been offering; the service's to change. / 每名携带者已不间断供奉多少 tick；由服务修改。 */
    Map<UUID, Integer> offering() {
        return offering;
    }

    /** {@code carrier} takes a bound or fallen keepsake; until they stand elsewhere it would fall where it is now. / {@code carrier} 拿起未超度或掉落的信物；在站到别处之前，掉落点就是它现在的位置。 */
    void carry(RelicView taken, UUID carrier) {
        fallAt.put(taken.relic(), taken.position());
        replace(new RelicView(taken.relic(), State.CARRIED, null, carrier));
        KEY.sync(world);
    }

    /** Where a carried keepsake falls from now on. / 携带中的信物从现在起会掉落的位置。 */
    void setFallPosition(RainVillageRelic relic, Vec3d position) {
        fallAt.put(relic, position);
    }

    void fall(RainVillageRelic relic) {
        replace(new RelicView(relic, State.FALLEN, fallAt.remove(relic), null));
        KEY.sync(world);
    }

    /** Puts everything {@code carrier} carries on the altar. / 把 {@code carrier} 携带的全部信物供上祭坛。 */
    void offerAll(UUID carrier) {
        for (RelicView view : relics) {
            if (carrier.equals(view.carrier())) {
                fallAt.remove(view.relic());
                replace(new RelicView(view.relic(), State.OFFERED, null, null));
            }
        }
        KEY.sync(world);
    }

    private void replace(RelicView changed) {
        List<RelicView> replaced = new ArrayList<>(relics);
        replaced.replaceAll(view -> view.relic() == changed.relic() ? changed : view);
        relics = List.copyOf(replaced);
    }

    // ---- Sync and save / 同步与存盘 ----

    @Override
    public void writeSyncPacket(RegistryByteBuf buf, ServerPlayerEntity recipient) {
        boolean places = RainVillageRoundComponent.KEY.get(world).sideOf(recipient) == RainVillageSide.OPERATORS;
        List<RelicView> current = relics;
        buf.writeNullable(places ? altar : null, (out, position) -> out.writeVec3d(position));
        buf.writeVarInt(current.size());
        for (RelicView view : current) {
            buf.writeEnumConstant(view.relic());
            buf.writeEnumConstant(view.state());
            buf.writeNullable(places ? view.position() : null, (out, position) -> out.writeVec3d(position));
            buf.writeNullable(places ? view.carrier() : null, (out, carrier) -> out.writeUuid(carrier));
        }
    }

    @Override
    public void applySyncPacket(RegistryByteBuf buf) {
        altar = buf.readNullable(in -> in.readVec3d());
        int size = buf.readVarInt();
        List<RelicView> received = new ArrayList<>();
        for (int i = 0; i < size; i++) {
            received.add(new RelicView(buf.readEnumConstant(RainVillageRelic.class), buf.readEnumConstant(State.class),
                    buf.readNullable(in -> in.readVec3d()), buf.readNullable(in -> in.readUuid())));
        }
        relics = List.copyOf(received);
    }

    @Override
    public void readFromNbt(NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        forget();
        List<RelicView> saved = new ArrayList<>();
        NbtList list = tag.getList(RELICS_KEY, NbtElement.COMPOUND_TYPE);
        for (int i = 0; i < list.size(); i++) {
            NbtCompound entry = list.getCompound(i);
            RainVillageRelic relic = RainVillageRelic.byId(entry.getString(RELIC_ID_KEY));
            if (relic == null) {
                continue;
            }
            State state = State.byOrdinal(entry.getInt(RELIC_STATE_KEY));
            Vec3d position = RainVillageMapComponent.readPosition(entry.getCompound(RELIC_POSITION_KEY));
            UUID carrier = null;
            if (state == State.CARRIED) {
                fallAt.put(relic, position);
                carrier = entry.getUuid(RELIC_CARRIER_KEY);
            }
            release.put(relic, entry.getInt(RELIC_RELEASE_KEY));
            saved.add(new RelicView(relic, state, state == State.BOUND || state == State.FALLEN ? position : null,
                    carrier));
        }
        if (!saved.isEmpty()) {
            relics = List.copyOf(saved);
            altar = RainVillageMapComponent.readPosition(tag.getCompound(ALTAR_KEY));
            finale = tag.getInt(FINALE_KEY);
        }
    }

    @Override
    public void writeToNbt(NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        if (!hasObjectives()) {
            // Nothing outside a round with objectives. / 没有目标的对局与对局之外什么也不写。
            return;
        }
        tag.put(ALTAR_KEY, RainVillageMapComponent.writePosition(altar));
        tag.putInt(FINALE_KEY, finale);
        NbtList list = new NbtList();
        for (RelicView view : relics) {
            NbtCompound entry = new NbtCompound();
            entry.putString(RELIC_ID_KEY, view.relic().id());
            entry.putInt(RELIC_STATE_KEY, view.state().ordinal());
            entry.putInt(RELIC_RELEASE_KEY, releaseTicks(view.relic()));
            if (view.state() == State.CARRIED) {
                entry.putUuid(RELIC_CARRIER_KEY, view.carrier());
                entry.put(RELIC_POSITION_KEY, RainVillageMapComponent.writePosition(fallAt.get(view.relic())));
            } else if (view.position() != null) {
                entry.put(RELIC_POSITION_KEY, RainVillageMapComponent.writePosition(view.position()));
            }
            list.add(entry);
        }
        tag.put(RELICS_KEY, list);
    }
}
