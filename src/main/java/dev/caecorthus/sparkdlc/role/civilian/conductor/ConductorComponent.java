package dev.caecorthus.sparkdlc.role.civilian.conductor;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.network.ServerPlayerEntity;
import org.jetbrains.annotations.NotNull;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.sync.AutoSyncedComponent;

/**
 * Stable CCA contract {@code sparkdlc:conductor_player} (NEVER_COPY): the absolute world tick at which the Conductor's
 * door control is ready again, synced only to its owner (whose HUD counts it down against the client world clock). NBT
 * keeps it across a mid-round relog; role assignment and Wathe's {@code ResetPlayer} clear it. The forced-cooldown
 * store {@code sparkdlc:conductor_door_control} only ever raises it. The running control itself is world state
 * ({@link ConductorDoorControlComponent}).
 * 稳定 CCA 契约 {@code sparkdlc:conductor_player}（NEVER_COPY）：列车长车门控制再次就绪的绝对世界刻，只同步给本人（本人 HUD
 * 依据客户端世界时钟倒数）。NBT 使其在局中重新登录后保留；身份分配与 Wathe 的 {@code ResetPlayer} 会清空它。强制冷却存储
 * {@code sparkdlc:conductor_door_control} 只会把它推后。进行中的控制本身是世界状态（{@link ConductorDoorControlComponent}）。
 */
public final class ConductorComponent implements AutoSyncedComponent {
    public static final ComponentKey<ConductorComponent> KEY = ComponentRegistry.getOrCreate(
            SparkDLC.id("conductor_player"), ConductorComponent.class);
    static final String READY_TICK = "DoorControlReadyTick";

    private final PlayerEntity player;
    private long readyTick;

    public ConductorComponent(PlayerEntity player) {
        this.player = player;
    }

    public long readyTick() {
        return readyTick;
    }

    /** Ticks until the skill is ready at world time {@code now}; 0 when ready. / 在世界时间 now 时距就绪的刻数，就绪为 0。 */
    public int cooldownRemaining(long now) {
        return (int) Math.clamp(readyTick - now, 0L, Integer.MAX_VALUE);
    }

    /** Server only: moves the ready tick and syncs a change. / 仅服务端：设置就绪刻，有变化时同步。 */
    public void setReadyTick(long tick) {
        long next = Math.max(0L, tick);
        if (next != readyTick) {
            readyTick = next;
            if (player instanceof ServerPlayerEntity) {
                KEY.sync(player);
            }
        }
    }

    /** Server only: ready. / 仅服务端：就绪。 */
    public void clear() {
        setReadyTick(0L);
    }

    @Override
    public boolean shouldSyncWith(ServerPlayerEntity recipient) {
        return recipient == player;
    }

    @Override
    public void writeSyncPacket(RegistryByteBuf buf, ServerPlayerEntity recipient) {
        buf.writeVarLong(readyTick);
    }

    @Override
    public void applySyncPacket(RegistryByteBuf buf) {
        readyTick = Math.max(0L, buf.readVarLong());
    }

    @Override
    public void readFromNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        readyTick = Math.max(0L, tag.getLong(READY_TICK));
    }

    @Override
    public void writeToNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        if (readyTick > 0L) {
            tag.putLong(READY_TICK, readyTick);
        }
    }
}
