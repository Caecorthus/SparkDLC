package dev.caecorthus.sparkdlc.role.killer.remilia;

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
 * Stable CCA contract {@code sparkdlc:remilia_player} (NEVER_COPY): the absolute world tick at which Remilia's next
 * kill makes a servant again, synced only to its owner (whose HUD counts it down against the client world clock). NBT
 * keeps it across a mid-round relog; role assignment and Wathe's {@code ResetPlayer} clear it.
 * 稳定 CCA 契约 {@code sparkdlc:remilia_player}（NEVER_COPY）：蕾米莉亚的下一次击杀可以再次产生仆从的绝对世界刻，只同步给本人
 * （本人 HUD 依据客户端世界时钟倒数）。NBT 使其在局中重新登录后保留；身份分配与 Wathe 的 {@code ResetPlayer} 会清空它。
 */
public final class RemiliaComponent implements AutoSyncedComponent {
    public static final ComponentKey<RemiliaComponent> KEY = ComponentRegistry.getOrCreate(
            RemiliaRules.ROLE_ID.withSuffixedPath("_player"), RemiliaComponent.class);
    static final String CONVERT_READY_TICK = "ConvertReadyTick";

    private final PlayerEntity player;
    private long convertReadyTick;
    /**
     * Server only, never saved or synced: the world tick from which her next death-cause change counts again
     * ({@link RemiliaRules#DEATH_CAUSE_CLICK_GAP_TICKS}).
     * 仅服务端，不保存也不同步：她下一次更改死因重新生效的世界刻（{@link RemiliaRules#DEATH_CAUSE_CLICK_GAP_TICKS}）。
     */
    private long deathCauseReadyTick;

    public RemiliaComponent(PlayerEntity player) {
        this.player = player;
    }

    public long convertReadyTick() {
        return convertReadyTick;
    }

    /** Ticks until a kill makes a servant again at world time {@code now}; 0 when ready. / 在世界时间 now 时距下次可转换的刻数，就绪为 0。 */
    public int convertCooldownRemaining(long now) {
        return RoleSkillCooldownStore.remainingUntil(convertReadyTick, now);
    }

    /** Server only: moves the ready tick and syncs a change. / 仅服务端：设置就绪刻，有变化时同步。 */
    public void setConvertReadyTick(long tick) {
        long next = Math.max(0L, tick);
        if (next != convertReadyTick) {
            convertReadyTick = next;
            sync();
        }
    }

    public long deathCauseReadyTick() {
        return deathCauseReadyTick;
    }

    /** Server only. / 仅服务端。 */
    public void setDeathCauseReadyTick(long tick) {
        deathCauseReadyTick = Math.max(0L, tick);
    }

    /** Server only: a fresh round, ready. / 仅服务端：新的一局，就绪。 */
    public void clear() {
        setConvertReadyTick(0L);
        deathCauseReadyTick = 0L;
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
        buf.writeVarLong(convertReadyTick);
    }

    @Override
    public void applySyncPacket(RegistryByteBuf buf) {
        convertReadyTick = Math.max(0L, buf.readVarLong());
    }

    @Override
    public void readFromNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        convertReadyTick = Math.max(0L, tag.getLong(CONVERT_READY_TICK));
    }

    @Override
    public void writeToNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        if (convertReadyTick > 0L) {
            tag.putLong(CONVERT_READY_TICK, convertReadyTick);
        }
    }
}
