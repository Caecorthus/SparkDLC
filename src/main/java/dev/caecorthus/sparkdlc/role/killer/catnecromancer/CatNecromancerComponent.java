package dev.caecorthus.sparkdlc.role.killer.catnecromancer;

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
 * Stable CCA contract {@code sparkdlc:cat_necromancer_player} (NEVER_COPY): the absolute world tick at which the Cat
 * Necromancer may raise a corpse again, synced only to its owner (whose HUD counts it down against the client world
 * clock). NBT keeps it across a mid-round relog; role assignment and Wathe's {@code ResetPlayer} clear it.
 * 稳定 CCA 契约 {@code sparkdlc:cat_necromancer_player}（NEVER_COPY）：猫娘召唤师可以再次复活尸体的绝对世界刻，只同步给本人
 * （本人 HUD 依据客户端世界时钟倒数）。NBT 使其在局中重新登录后保留；身份分配与 Wathe 的 {@code ResetPlayer} 会清空它。
 */
public final class CatNecromancerComponent implements AutoSyncedComponent {
    public static final ComponentKey<CatNecromancerComponent> KEY = ComponentRegistry.getOrCreate(
            CatNecromancerRules.ROLE_ID.withSuffixedPath("_player"), CatNecromancerComponent.class);
    static final String REVIVE_READY_TICK = "ReviveReadyTick";

    private final PlayerEntity player;
    private long reviveReadyTick;

    public CatNecromancerComponent(PlayerEntity player) {
        this.player = player;
    }

    public long reviveReadyTick() {
        return reviveReadyTick;
    }

    /** Ticks until the next revival is allowed at world time {@code now}; 0 when ready. / 在世界时间 now 时距下次可复活的刻数，就绪为 0。 */
    public int reviveCooldownRemaining(long now) {
        return (int) Math.clamp(reviveReadyTick - now, 0L, Integer.MAX_VALUE);
    }

    /** Server only: moves the ready tick and syncs a change. / 仅服务端：设置就绪刻，有变化时同步。 */
    public void setReviveReadyTick(long tick) {
        long next = Math.max(0L, tick);
        if (next != reviveReadyTick) {
            reviveReadyTick = next;
            sync();
        }
    }

    /** Server only: a fresh round, ready. / 仅服务端：新的一局，就绪。 */
    public void clear() {
        setReviveReadyTick(0L);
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
        buf.writeVarLong(reviveReadyTick);
    }

    @Override
    public void applySyncPacket(RegistryByteBuf buf) {
        reviveReadyTick = Math.max(0L, buf.readVarLong());
    }

    @Override
    public void readFromNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        reviveReadyTick = Math.max(0L, tag.getLong(REVIVE_READY_TICK));
    }

    @Override
    public void writeToNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        if (reviveReadyTick > 0L) {
            tag.putLong(REVIVE_READY_TICK, reviveReadyTick);
        }
    }
}
