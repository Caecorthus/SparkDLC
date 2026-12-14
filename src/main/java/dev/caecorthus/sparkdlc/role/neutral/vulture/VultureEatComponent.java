package dev.caecorthus.sparkdlc.role.neutral.vulture;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.network.ServerPlayerEntity;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.sync.AutoSyncedComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;

import java.util.UUID;

/**
 * Stable CCA contract {@code sparkdlc:vulture_eat} (NEVER_COPY): the Vulture's eat channel (owner 2026-12-13) and the
 * every-third-body bonuses already paid this round. Only the channel's ticks left are synced, and only to the owner,
 * whose client computes its own pose ({@code mixin.role.neutral.vulture.PlayerEntityVultureEatMixin}); it is sent at
 * the start and the end of a channel, never counted down on the client. The body being eaten is server-only, the
 * paid bonuses are server-only and saved (a mid-round relog does not pay a threshold twice); the channel is not saved.
 * 稳定 CCA 契约 {@code sparkdlc:vulture_eat}（NEVER_COPY）：秃鹫的进食引导（所有者 2026-12-13）以及本局已发放的“每吃三具”
 * 奖励次数。只同步引导的剩余刻数，且只同步给本人——本人的客户端自行计算姿势
 * （{@code mixin.role.neutral.vulture.PlayerEntityVultureEatMixin}）；只在引导开始与结束时发送，客户端不倒数。正在吃的尸体只在
 * 服务端；已付奖励次数只在服务端并写入存档（局中重新登录不会重复支付同一门槛）；引导本身不存档。
 */
public final class VultureEatComponent implements AutoSyncedComponent, ServerTickingComponent {
    public static final ComponentKey<VultureEatComponent> KEY = ComponentRegistry.getOrCreate(
            SparkDLC.id("vulture_eat"), VultureEatComponent.class);

    private final PlayerEntity player;
    private int ticksLeft;
    private @Nullable UUID body;
    private int bonusesPaid;

    public VultureEatComponent(PlayerEntity player) {
        this.player = player;
    }

    /** A channel runs (both sides: the owner's client knows it). / 引导进行中（两端可用：本人的客户端知道）。 */
    public boolean isEating() {
        return ticksLeft > 0;
    }

    /** Server: the body being eaten, null outside a channel. / 服务端：正在吃的尸体，不在引导中时为 null。 */
    public @Nullable UUID body() {
        return body;
    }

    public int bonusesPaid() {
        return bonusesPaid;
    }

    void setBonusesPaid(int paid) {
        bonusesPaid = Math.max(0, paid);
    }

    void start(UUID bodyUuid) {
        ticksLeft = VultureEatRules.EAT_TICKS;
        body = bodyUuid;
        sync();
    }

    /** One tick of the channel; true when it just reached its end. / 引导推进一刻；刚好结束时返回 true。 */
    boolean tickDown() {
        if (ticksLeft <= 0) {
            return false;
        }
        ticksLeft--;
        return ticksLeft == 0;
    }

    /** Ends the channel, eaten or dropped. / 结束引导，无论吃完还是中断。 */
    void finish() {
        ticksLeft = 0;
        body = null;
        sync();
    }

    /** A fresh round, or a reset player: no channel, no bonus paid. / 新的一局或被重置的玩家：没有引导，没有已付奖励。 */
    void clearAll() {
        boolean changed = ticksLeft != 0;
        ticksLeft = 0;
        body = null;
        bonusesPaid = 0;
        if (changed) {
            sync();
        }
    }

    @Override
    public void serverTick() {
        if (ticksLeft > 0 && player instanceof ServerPlayerEntity serverPlayer) {
            VultureEatService.tick(serverPlayer, this);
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
        buf.writeVarInt(ticksLeft);
    }

    @Override
    public void applySyncPacket(RegistryByteBuf buf) {
        ticksLeft = Math.max(0, buf.readVarInt());
    }

    @Override
    public void readFromNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        bonusesPaid = Math.max(0, tag.getInt("BonusesPaid"));
        ticksLeft = 0;
        body = null;
    }

    @Override
    public void writeToNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        if (bonusesPaid > 0) {
            tag.putInt("BonusesPaid", bonusesPaid);
        }
    }
}
