package dev.caecorthus.sparkdlc.role.civilian.barbarian;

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
 * Stable CCA contract {@code sparkdlc:barbarian_player} (NEVER_COPY), synced only to its owner: the absolute world tick
 * at which the berserk form ends (0 = not in the form; the owner's client reads it for the brightness-only instinct)
 * and the absolute world tick at which Smoke Breath is ready again (the owner's HUD counts it down against the client
 * world clock). NBT keeps both across a mid-round relog; role assignment and Wathe's {@code ResetPlayer} clear them.
 * 稳定 CCA 契约 {@code sparkdlc:barbarian_player}（NEVER_COPY），只同步给本人：魔了形态结束的绝对世界刻（0 = 不在形态中；本人
 * 客户端据此提供只提亮的本能），以及烟雾吐息再次就绪的绝对世界刻（本人 HUD 依据客户端世界时钟倒数）。NBT 使二者在局中重新登录后
 * 保留；身份分配与 Wathe 的 {@code ResetPlayer} 会清空它们。
 */
public final class BarbarianComponent implements AutoSyncedComponent {
    public static final ComponentKey<BarbarianComponent> KEY = ComponentRegistry.getOrCreate(
            BarbarianRules.ROLE_ID.withSuffixedPath("_player"), BarbarianComponent.class);
    static final String BERSERK_END_TICK = "BerserkEndTick";
    static final String SMOKE_READY_TICK = "SmokeReadyTick";

    private final PlayerEntity player;
    private long berserkEndTick;
    private long smokeReadyTick;

    public BarbarianComponent(PlayerEntity player) {
        this.player = player;
    }

    public long berserkEndTick() {
        return berserkEndTick;
    }

    /** Whether the form runs at world time {@code now}. / 在世界时间 now 时是否处于魔了形态。 */
    public boolean isBerserk(long now) {
        return berserkEndTick > now;
    }

    /** Whether the form runs now, by the player's own world clock. / 按玩家所在世界的时钟，此刻是否处于魔了形态。 */
    public boolean isBerserk() {
        return isBerserk(player.getWorld().getTime());
    }

    /** Server only: sets the form's end tick (0 ends it) and syncs a change. / 仅服务端：设置形态结束刻（0 为结束），有变化时同步。 */
    public void setBerserkEndTick(long tick) {
        long next = Math.max(0L, tick);
        if (next != berserkEndTick) {
            berserkEndTick = next;
            sync();
        }
    }

    public long smokeReadyTick() {
        return smokeReadyTick;
    }

    /** Ticks until Smoke Breath is ready at world time {@code now}; 0 when ready. / 距烟雾吐息就绪的刻数，就绪为 0。 */
    public int smokeCooldownRemaining(long now) {
        return RoleSkillCooldownStore.remainingUntil(smokeReadyTick, now);
    }

    /** Server only: moves the ready tick and syncs a change. / 仅服务端：设置就绪刻，有变化时同步。 */
    public void setSmokeReadyTick(long tick) {
        long next = Math.max(0L, tick);
        if (next != smokeReadyTick) {
            smokeReadyTick = next;
            sync();
        }
    }

    /** Server only: a fresh round. / 仅服务端：新的一局。 */
    public void clear() {
        if (berserkEndTick != 0L || smokeReadyTick != 0L) {
            berserkEndTick = 0L;
            smokeReadyTick = 0L;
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
        buf.writeVarLong(berserkEndTick);
        buf.writeVarLong(smokeReadyTick);
    }

    @Override
    public void applySyncPacket(RegistryByteBuf buf) {
        berserkEndTick = Math.max(0L, buf.readVarLong());
        smokeReadyTick = Math.max(0L, buf.readVarLong());
    }

    @Override
    public void readFromNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        berserkEndTick = Math.max(0L, tag.getLong(BERSERK_END_TICK));
        smokeReadyTick = Math.max(0L, tag.getLong(SMOKE_READY_TICK));
    }

    @Override
    public void writeToNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        if (berserkEndTick > 0L) {
            tag.putLong(BERSERK_END_TICK, berserkEndTick);
        }
        if (smokeReadyTick > 0L) {
            tag.putLong(SMOKE_READY_TICK, smokeReadyTick);
        }
    }
}
