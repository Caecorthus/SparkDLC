package dev.caecorthus.sparkdlc.component;

import dev.caecorthus.sparkdlc.cooldown.api.RoleSkillCooldownStore;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.network.ServerPlayerEntity;
import org.jetbrains.annotations.NotNull;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.sync.AutoSyncedComponent;

/**
 * One absolute world tick, synced only to the owner under the skill's own CCA key. Both sides read the world clock;
 * unlike {@link OwnerCooldownComponent}, this component never ticks or writes on expiry.
 * 通过技能自己的 CCA 键只向本人同步一个绝对就绪刻。两端都读取世界时钟；与 {@link OwnerCooldownComponent} 不同，
 * 本组件不逐刻计时，到期时也不回写。
 */
public abstract class OwnerReadyTickComponent implements AutoSyncedComponent {
    private final PlayerEntity player;
    private final ComponentKey<? extends OwnerReadyTickComponent> key;
    private final String nbtKey;
    private long readyTick;

    protected OwnerReadyTickComponent(PlayerEntity player, ComponentKey<? extends OwnerReadyTickComponent> key,
            String nbtKey) {
        this.player = player;
        this.key = key;
        this.nbtKey = nbtKey;
    }

    protected final long deadline() {
        return readyTick;
    }

    protected final int remainingTicks(long now) {
        return RoleSkillCooldownStore.remainingUntil(readyTick, now);
    }

    protected final void setDeadline(long tick) {
        long next = Math.max(0L, tick);
        if (next == readyTick) {
            return;
        }
        readyTick = next;
        if (player instanceof ServerPlayerEntity) {
            key.sync(player);
        }
    }

    /** Server only: make the skill ready. / 仅服务端：使技能就绪。 */
    public final void clear() {
        setDeadline(0L);
    }

    @Override
    public final boolean shouldSyncWith(ServerPlayerEntity recipient) {
        return recipient == player;
    }

    @Override
    public final void writeSyncPacket(RegistryByteBuf buf, ServerPlayerEntity recipient) {
        buf.writeVarLong(readyTick);
    }

    @Override
    public final void applySyncPacket(RegistryByteBuf buf) {
        readyTick = Math.max(0L, buf.readVarLong());
    }

    @Override
    public final void readFromNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        readyTick = Math.max(0L, tag.getLong(nbtKey));
    }

    @Override
    public final void writeToNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        if (readyTick > 0L) {
            tag.putLong(nbtKey, readyTick);
        }
    }
}
