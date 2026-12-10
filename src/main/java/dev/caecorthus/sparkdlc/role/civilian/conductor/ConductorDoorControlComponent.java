package dev.caecorthus.sparkdlc.role.civilian.conductor;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.world.World;
import org.jetbrains.annotations.NotNull;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.sync.AutoSyncedComponent;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;

/**
 * Stable CCA contract {@code sparkdlc:conductor_door_control}: the world's running door control, its mode and the ticks
 * it has left. Synced to every client, because door clicks are decided on both sides: a client that did not know would
 * predict a crowbar's break or a key's turn the server then refuses. The server ticks it down and has
 * {@link ConductorDoorControlService} hold the doors every tick; it ends with the timer or with the round, and keeps
 * running if the Conductor dies. Never saved: a restart ends it.
 * 稳定 CCA 契约 {@code sparkdlc:conductor_door_control}：世界里正在进行的车门控制，它的模式与剩余刻数。同步给所有客户端，因为
 * 点门在两端都要判定：不知情的客户端会预测撬棍破门或钥匙开门，而服务端随后会拒绝。服务端逐刻倒数，并让
 * {@link ConductorDoorControlService} 每刻把门按住；计时结束或回合结束时结束，列车长死亡不会中断。从不存盘：重启即结束。
 */
public final class ConductorDoorControlComponent implements AutoSyncedComponent, ServerTickingComponent,
        ClientTickingComponent {
    public static final ComponentKey<ConductorDoorControlComponent> KEY = ComponentRegistry.getOrCreate(
            ConductorRules.DOOR_CONTROL_SKILL_ID, ConductorDoorControlComponent.class);
    private static final int SYNC_INTERVAL_TICKS = 20;

    private final World world;
    private ConductorRules.DoorMode mode = ConductorRules.DoorMode.NONE;
    private int remainingTicks;
    private int syncTicks;

    public ConductorDoorControlComponent(World world) {
        this.world = world;
    }

    /** {@code NONE} when no control runs. / 没有控制在进行时为 NONE。 */
    public ConductorRules.DoorMode mode() {
        return remainingTicks > 0 ? mode : ConductorRules.DoorMode.NONE;
    }

    public boolean isActive() {
        return mode() != ConductorRules.DoorMode.NONE;
    }

    public int remainingTicks() {
        return isActive() ? remainingTicks : 0;
    }

    /** Server only. / 仅服务端。 */
    void start(ConductorRules.DoorMode next, int ticks) {
        mode = next;
        remainingTicks = next == ConductorRules.DoorMode.NONE ? 0 : Math.max(0, ticks);
        syncTicks = 0;
        sync();
    }

    /** Server only: ends a running control and lets the doors go. / 仅服务端：结束进行中的控制并放开车门。 */
    public void clear() {
        if (!isActive()) {
            return;
        }
        end();
    }

    private void end() {
        ConductorRules.DoorMode ended = mode;
        mode = ConductorRules.DoorMode.NONE;
        remainingTicks = 0;
        syncTicks = 0;
        if (world instanceof ServerWorld serverWorld) {
            ConductorDoorControlService.release(serverWorld, ended);
        }
        sync();
    }

    @Override
    public void serverTick() {
        if (!isActive() || !(world instanceof ServerWorld serverWorld)) {
            return;
        }
        if (!GameWorldComponent.KEY.get(serverWorld).isRunning()) {
            end();
            return;
        }
        if (--remainingTicks <= 0) {
            end();
            return;
        }
        ConductorDoorControlService.hold(serverWorld, mode, remainingTicks);
        if (++syncTicks >= SYNC_INTERVAL_TICKS) {
            syncTicks = 0;
            sync();
        }
    }

    @Override
    public void clientTick() {
        if (remainingTicks > 0) {
            remainingTicks--;
        }
    }

    private void sync() {
        if (world instanceof ServerWorld) {
            KEY.sync(world);
        }
    }

    @Override
    public void writeSyncPacket(RegistryByteBuf buf, ServerPlayerEntity recipient) {
        buf.writeVarInt(mode().ordinal());
        buf.writeVarInt(remainingTicks());
    }

    @Override
    public void applySyncPacket(RegistryByteBuf buf) {
        mode = ConductorRules.DoorMode.byOrdinal(buf.readVarInt());
        remainingTicks = Math.max(0, buf.readVarInt());
    }

    @Override
    public void readFromNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        // Never saved. / 从不存盘。
    }

    @Override
    public void writeToNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        // Never saved. / 从不存盘。
    }
}
