package dev.caecorthus.sparkdlc.role.neutral.taotie;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.role.neutral.taotie.TaotieHeadRules;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.network.ServerPlayerEntity;
import org.jetbrains.annotations.NotNull;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.sync.AutoSyncedComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;

/**
 * The Taotie's own SparkDLC state: the head-launch cooldown (separate from NoellesRoles' swallow cooldown) and, since
 * 2026-12-13, the end tick of the 本能透视 window bought in its shop (world time, like Koko's {@code isInstinctAll}).
 * Server-authoritative; synced to the owner only for the HUD, the client-side send gate and the instinct outline. Both
 * fields are cleared by {@link #reset} (role assignment, player reset, round start and end) and once the holder is no
 * longer a Taotie.
 * 饕餮自己的 SparkDLC 状态：发射头颅的冷却（与 NoellesRoles 的吞噬冷却相互独立），以及自 2026-12-13 起在商店购买的
 * 「本能透视」时段的结束刻（世界时间，同可可的 {@code isInstinctAll}）。服务端权威；只同步给本人，供 HUD、客户端发包前置判断
 * 与本能描边使用。两个字段都由 {@link #reset} 清空（分配身份、重置玩家、对局开始与结束），持有者不再是饕餮时也会清空。
 */
public final class TaotieHeadPlayerComponent implements AutoSyncedComponent, ServerTickingComponent {
    public static final ComponentKey<TaotieHeadPlayerComponent> KEY = ComponentRegistry.getOrCreate(
            SparkDLC.id("taotie_head"),
            TaotieHeadPlayerComponent.class
    );

    private final PlayerEntity player;
    private int cooldownTicks;
    /** World tick the 本能透视 window ends at; 0 = none. / 「本能透视」时段结束的世界刻；0 表示没有。 */
    private long instinctEndTick;

    public TaotieHeadPlayerComponent(PlayerEntity player) {
        this.player = player;
    }

    public int getCooldownTicks() {
        return cooldownTicks;
    }

    /** Exact write (fire, forced cooldowns). / 精确写入（发射、强制冷却）。 */
    public void setCooldownTicks(int ticks) {
        int next = Math.max(0, ticks);
        if (next == cooldownTicks) {
            return;
        }
        cooldownTicks = next;
        sync();
    }

    /** Whether the 本能透视 window is open at world tick {@code now}. / 世界刻 {@code now} 时「本能透视」时段是否开启。 */
    public boolean isInstinctOpen(long now) {
        return instinctEndTick > now;
    }

    /** Whole seconds left in the window at {@code now}. / {@code now} 时透视时段剩余的整秒数。 */
    public int instinctRemainingSeconds(long now) {
        return TaotieRules.instinctRemainingSeconds(now, instinctEndTick);
    }

    /**
     * Server: one 本能透视 purchase, {@code end = max(now, end) + 10 s}; syncs to the owner and returns the seconds left.
     * 服务端：购买一次「本能透视」，{@code 结束 = max(now, 结束) + 10 秒}；同步给本人并返回剩余秒数。
     */
    public int extendInstinct(long now) {
        instinctEndTick = TaotieRules.extendedInstinctEnd(now, instinctEndTick);
        sync();
        return instinctRemainingSeconds(now);
    }

    /** Clears the head cooldown and the instinct window, syncing once if anything changed. / 清空头颅冷却与透视时段，有变化时同步一次。 */
    public void reset() {
        if (cooldownTicks == 0 && instinctEndTick == 0L) {
            return;
        }
        cooldownTicks = 0;
        instinctEndTick = 0L;
        sync();
    }

    public void sync() {
        KEY.sync(player);
    }

    @Override
    public boolean shouldSyncWith(ServerPlayerEntity recipient) {
        return recipient == player;
    }

    @Override
    public void serverTick() {
        if (cooldownTicks <= 0 && instinctEndTick <= 0L) {
            return;
        }
        if (!TaotieHeadRules.isTaotie(GameWorldComponent.KEY.get(player.getWorld()).getRole(player))) {
            reset();
            return;
        }
        if (instinctEndTick > 0L && instinctEndTick <= player.getWorld().getTime()) {
            instinctEndTick = 0L;
            sync();
        }
        if (cooldownTicks <= 0) {
            return;
        }
        cooldownTicks--;
        if (cooldownTicks == 0 || cooldownTicks % 20 == 0) {
            sync();
        }
    }

    @Override
    public void writeSyncPacket(RegistryByteBuf buf, ServerPlayerEntity recipient) {
        buf.writeVarInt(cooldownTicks);
        buf.writeVarLong(instinctEndTick);
    }

    @Override
    public void applySyncPacket(RegistryByteBuf buf) {
        cooldownTicks = Math.max(0, buf.readVarInt());
        instinctEndTick = Math.max(0L, buf.readVarLong());
    }

    @Override
    public void writeToNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        if (cooldownTicks > 0) {
            tag.putInt("CooldownTicks", cooldownTicks);
        }
        if (instinctEndTick > 0L) {
            tag.putLong("InstinctEndTick", instinctEndTick);
        }
    }

    @Override
    public void readFromNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        cooldownTicks = tag.contains("CooldownTicks", NbtElement.NUMBER_TYPE) ? Math.max(0, tag.getInt("CooldownTicks")) : 0;
        instinctEndTick = tag.contains("InstinctEndTick", NbtElement.NUMBER_TYPE)
                ? Math.max(0L, tag.getLong("InstinctEndTick")) : 0L;
    }
}
