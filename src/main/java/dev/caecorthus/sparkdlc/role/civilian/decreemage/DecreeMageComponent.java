/*
 * Derived from StarRailExpress DecreeMageRoleData at commit 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.civilian.decreemage;

import dev.caecorthus.sparkdlc.cooldown.api.RoleSkillCooldownStore;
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
 * Stable CCA contract {@code sparkdlc:decree_mage_player} (NEVER_COPY), synced to the owner only: the absolute world
 * tick at which the mage may issue the next decree, and which decrees it already issued this round (one bit per
 * {@link Decree#ordinal()}). The word list screen reads both from the local copy; the server decides from its own.
 * NBT keeps them across a mid-round relog; every role assignment and Wathe's {@code ResetPlayer} clear them.
 * 稳定 CCA 契约 {@code sparkdlc:decree_mage_player}（NEVER_COPY），只同步给本人：法师可以颁布下一条律令的绝对世界刻，以及本局已经
 * 颁布过哪些律令（每个 {@link Decree#ordinal()} 一位）。词库界面读取本地副本，服务端按自己的副本裁决。NBT 使二者在局中重新登录后
 * 保留；每次身份分配与 Wathe 的 {@code ResetPlayer} 会清空它们。
 */
public final class DecreeMageComponent implements AutoSyncedComponent {
    public static final ComponentKey<DecreeMageComponent> KEY = ComponentRegistry.getOrCreate(
            DecreeMageRules.ROLE_ID.withSuffixedPath("_player"), DecreeMageComponent.class);
    static final String READY_TICK = "CastReadyTick";
    static final String USED_MASK = "UsedDecrees";

    private final PlayerEntity player;
    private long readyTick;
    private int usedMask;

    public DecreeMageComponent(PlayerEntity player) {
        this.player = player;
    }

    public long readyTick() {
        return readyTick;
    }

    /** Ticks until the next decree may be issued at world time {@code now}; 0 when ready. / 距可颁布下一条律令的刻数，就绪为 0。 */
    public int cooldownRemaining(long now) {
        return RoleSkillCooldownStore.remainingUntil(readyTick, now);
    }

    /** Server only: moves the ready tick and syncs a change. / 仅服务端：设置就绪刻，有变化时同步。 */
    public void setReadyTick(long tick) {
        long next = Math.max(0L, tick);
        if (next != readyTick) {
            readyTick = next;
            sync();
        }
    }

    /** One bit per {@link Decree#ordinal()}. / 每个 {@link Decree#ordinal()} 一位。 */
    public int usedMask() {
        return usedMask;
    }

    /** Whether this mage already issued that decree this round. / 该法师本局是否已颁布过这条律令。 */
    public boolean isUsed(Decree decree) {
        return (usedMask & bit(decree)) != 0;
    }

    /** Server only: marks the decree as issued this round and syncs a change. / 仅服务端：把该律令记为本局已颁布，有变化时同步。 */
    public void markUsed(Decree decree) {
        int next = usedMask | bit(decree);
        if (next != usedMask) {
            usedMask = next;
            sync();
        }
    }

    /** Server only: ready at once and nothing used. / 仅服务端：立即就绪且没有任何已用律令。 */
    public void clear() {
        reset(0L);
    }

    /** Server only: nothing used and ready at {@code tick}, in one sync. / 仅服务端：清空已用并把就绪刻设为 tick，只同步一次。 */
    public void reset(long tick) {
        long next = Math.max(0L, tick);
        if (next != readyTick || usedMask != 0) {
            readyTick = next;
            usedMask = 0;
            sync();
        }
    }

    private static int bit(Decree decree) {
        return 1 << decree.ordinal();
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
        buf.writeVarLong(readyTick);
        buf.writeVarInt(usedMask);
    }

    @Override
    public void applySyncPacket(RegistryByteBuf buf) {
        readyTick = Math.max(0L, buf.readVarLong());
        usedMask = buf.readVarInt();
    }

    @Override
    public void readFromNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        readyTick = Math.max(0L, tag.getLong(READY_TICK));
        usedMask = tag.getInt(USED_MASK);
    }

    @Override
    public void writeToNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        if (readyTick > 0L) {
            tag.putLong(READY_TICK, readyTick);
        }
        if (usedMask != 0) {
            tag.putInt(USED_MASK, usedMask);
        }
    }
}
