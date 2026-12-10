package dev.caecorthus.sparkdlc.item.tomato;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import org.jetbrains.annotations.NotNull;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.sync.AutoSyncedComponent;

import dev.caecorthus.sparkdlc.SparkDLC;

/**
 * Stable CCA contract {@code sparkdlc:tomato_victim} (NEVER_COPY, never saved), synced to its owner only: what a
 * tomato did to this player, whatever their role. Two absolute world ticks: until when they lie tripped (the owner's
 * client forces its own crawl pose from it; everyone else sees the pose the server syncs) and until when tomato sauce
 * covers their screen (the client draws the overlay). Both last seconds, so nothing is written to NBT.
 * 稳定 CCA 契约 {@code sparkdlc:tomato_victim}（NEVER_COPY，从不存盘），只同步给本人：西红柿对这名玩家做了什么，与其职业无关。两个
 * 绝对世界刻：摔倒持续到何时（本人客户端据此强制自己的匍匐姿势；其他人看到的是服务端同步的姿势），以及番茄酱糊屏持续到何时（客户端
 * 绘制覆盖层）。二者都只有几秒，因此不写入 NBT。
 */
public final class TomatoVictimComponent implements AutoSyncedComponent {
    public static final ComponentKey<TomatoVictimComponent> KEY = ComponentRegistry.getOrCreate(
            SparkDLC.id("tomato_victim"), TomatoVictimComponent.class);

    private final PlayerEntity player;
    private long tripEndTick;
    private long sauceEndTick;

    public TomatoVictimComponent(PlayerEntity player) {
        this.player = player;
    }

    public long tripEndTick() {
        return tripEndTick;
    }

    public long sauceEndTick() {
        return sauceEndTick;
    }

    public boolean isTripped(long now) {
        return tripEndTick > now;
    }

    public int sauceTicksLeft(long now) {
        return (int) Math.clamp(sauceEndTick - now, 0L, Integer.MAX_VALUE);
    }

    /** Server only: never shortens a trip that runs. / 仅服务端：从不缩短进行中的摔倒。 */
    void tripUntil(long tick) {
        if (tick > tripEndTick) {
            tripEndTick = tick;
            sync();
        }
    }

    /** Server only: never shortens sauce that is on. / 仅服务端：从不缩短已有的番茄酱。 */
    void sauceUntil(long tick) {
        if (tick > sauceEndTick) {
            sauceEndTick = tick;
            sync();
        }
    }

    /** Server only: a fresh round, a death. / 仅服务端：新的一局、死亡。 */
    void clear() {
        if (tripEndTick != 0L || sauceEndTick != 0L) {
            tripEndTick = 0L;
            sauceEndTick = 0L;
            sync();
        }
    }

    private void sync() {
        if (player instanceof ServerPlayerEntity) {
            KEY.sync(player);
        }
    }

    @Override
    public boolean shouldSyncWith(ServerPlayerEntity recipient) {
        return recipient == player;
    }

    @Override
    public void writeSyncPacket(RegistryByteBuf buf, ServerPlayerEntity recipient) {
        buf.writeVarLong(tripEndTick);
        buf.writeVarLong(sauceEndTick);
    }

    @Override
    public void applySyncPacket(RegistryByteBuf buf) {
        tripEndTick = Math.max(0L, buf.readVarLong());
        sauceEndTick = Math.max(0L, buf.readVarLong());
    }

    @Override
    public void readFromNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
    }

    @Override
    public void writeToNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
    }
}
