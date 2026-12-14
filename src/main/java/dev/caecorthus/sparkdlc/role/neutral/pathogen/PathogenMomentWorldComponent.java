package dev.caecorthus.sparkdlc.role.neutral.pathogen;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.world.World;
import org.jetbrains.annotations.NotNull;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.sync.AutoSyncedComponent;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Round-scoped Pathogen Moment (病原时刻, {@code sparkdlc:pathogen_moment}, owner 2026-12-13): whether it has started
 * this round and the progress toward it (infected / needed, carriers / needed), synced only to Pathogens (original or
 * converted) for their corner HUD. Server authority: only {@link PathogenMomentService} changes it. The server also
 * keeps, never synced, the Pathogens that already got the moment's shield layer (once each) and the ones it gave Speed,
 * so the speed can be taken back at round end. Never persisted: a world reload drops the moment.
 * 本局病原时刻（{@code sparkdlc:pathogen_moment}，所有者 2026-12-13）：本局是否已开始，以及达成进度（感染数 / 所需、带毒者数 /
 * 所需），只同步给病原体（原生或转化）供其右下角 HUD 使用。服务端权威：只有 {@link PathogenMomentService} 修改它。服务端还保存
 * （从不同步）已领到时刻护盾的病原体（每人一次）以及被时刻给予速度的病原体，以便局末收回速度。从不持久化：世界重载后时刻丢失。
 */
public final class PathogenMomentWorldComponent implements AutoSyncedComponent {
    public static final ComponentKey<PathogenMomentWorldComponent> KEY = ComponentRegistry.getOrCreate(
            SparkDLC.id("pathogen_moment"), PathogenMomentWorldComponent.class);

    private final World world;
    private boolean active;
    private int infected;
    private int infectedNeeded;
    private int carriers;
    private int carriersNeeded;
    /** Server only, never synced or persisted. / 仅服务端，从不同步或持久化。 */
    private final Set<UUID> shielded = new HashSet<>();
    /** Server only, never synced or persisted. / 仅服务端，从不同步或持久化。 */
    private final Set<UUID> sped = new HashSet<>();

    public PathogenMomentWorldComponent(World world) {
        this.world = world;
    }

    public static boolean isActive(World world) {
        return KEY.get(world).isActive();
    }

    public boolean isActive() {
        return active;
    }

    public int infected() {
        return infected;
    }

    public int infectedNeeded() {
        return infectedNeeded;
    }

    public int carriers() {
        return carriers;
    }

    public int carriersNeeded() {
        return carriersNeeded;
    }

    /**
     * Server only: stores the latest progress; answers whether anything changed (the caller then syncs).
     * 仅服务端：保存最新进度；返回是否有变化（由调用方同步）。
     */
    boolean setProgress(int infected, int infectedNeeded, int carriers, int carriersNeeded) {
        if (this.infected == infected && this.infectedNeeded == infectedNeeded && this.carriers == carriers
                && this.carriersNeeded == carriersNeeded) {
            return false;
        }
        this.infected = infected;
        this.infectedNeeded = infectedNeeded;
        this.carriers = carriers;
        this.carriersNeeded = carriersNeeded;
        return true;
    }

    /** Server only: the moment starts and lasts the rest of the round. / 仅服务端：时刻开始并持续到本局结束。 */
    void start() {
        active = true;
        sync();
    }

    /** Server only: true the first time for this player this round. / 仅服务端：本局对该玩家首次调用时为 true。 */
    boolean markShielded(UUID player) {
        return shielded.add(player);
    }

    /** Server only. / 仅服务端。 */
    void markSped(UUID player) {
        sped.add(player);
    }

    /** Server only: the players the moment gave Speed this round. / 仅服务端：本局被时刻给予速度的玩家。 */
    Set<UUID> sped() {
        return sped;
    }

    /** Server only: round start and end. / 仅服务端：开局与局末。 */
    void clear() {
        active = false;
        infected = 0;
        infectedNeeded = 0;
        carriers = 0;
        carriersNeeded = 0;
        shielded.clear();
        sped.clear();
        sync();
    }

    void sync() {
        if (!world.isClient) {
            KEY.sync(world);
        }
    }

    @Override
    public boolean shouldSyncWith(ServerPlayerEntity recipient) {
        return PathogenVisibility.isPathogen(recipient);
    }

    @Override
    public void writeSyncPacket(RegistryByteBuf buf, ServerPlayerEntity recipient) {
        buf.writeBoolean(active);
        buf.writeVarInt(infected);
        buf.writeVarInt(infectedNeeded);
        buf.writeVarInt(carriers);
        buf.writeVarInt(carriersNeeded);
    }

    @Override
    public void applySyncPacket(RegistryByteBuf buf) {
        active = buf.readBoolean();
        infected = buf.readVarInt();
        infectedNeeded = buf.readVarInt();
        carriers = buf.readVarInt();
        carriersNeeded = buf.readVarInt();
    }

    @Override
    public void readFromNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        // Never persisted. / 从不持久化。
    }

    @Override
    public void writeToNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        // Never persisted. / 从不持久化。
    }
}
