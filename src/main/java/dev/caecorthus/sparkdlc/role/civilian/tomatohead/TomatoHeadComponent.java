package dev.caecorthus.sparkdlc.role.civilian.tomatohead;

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
 * Stable CCA contract {@code sparkdlc:tomato_head_player} (NEVER_COPY): the absolute world tick at which the tomato
 * form ends (0 = not in the form), synced to EVERY client, because everyone draws the tomato and every side reads the
 * small box, and the absolute world tick at which the transform is ready again, sent to the owner only (other
 * recipients read 0). A client whose copy flips in or out of the form recomputes the player's dimensions on the spot.
 * NBT keeps both across a mid-round relog; role assignment and Wathe's {@code ResetPlayer} clear them.
 * 稳定 CCA 契约 {@code sparkdlc:tomato_head_player}（NEVER_COPY）：西红柿形态结束的绝对世界刻（0 = 不在形态中），同步给所有客户端
 * （所有人都要画出西红柿，两端都要读取小碰撞箱）；以及变身再次就绪的绝对世界刻，只发给本人（其他接收者读到 0）。客户端的副本进入或
 * 离开形态时会当场重算该玩家的尺寸。NBT 使二者在局中重新登录后保留；身份分配与 Wathe 的 {@code ResetPlayer} 会清空它们。
 */
public final class TomatoHeadComponent implements AutoSyncedComponent {
    public static final ComponentKey<TomatoHeadComponent> KEY = ComponentRegistry.getOrCreate(
            TomatoHeadRules.ROLE_ID.withSuffixedPath("_player"), TomatoHeadComponent.class);
    static final String FORM_END_TICK = "FormEndTick";
    static final String READY_TICK = "TransformReadyTick";

    private final PlayerEntity player;
    private long formEndTick;
    private long readyTick;

    public TomatoHeadComponent(PlayerEntity player) {
        this.player = player;
    }

    public long formEndTick() {
        return formEndTick;
    }

    /** Whether the form runs at world time {@code now}. / 在世界时间 now 时是否处于西红柿形态。 */
    public boolean isInForm(long now) {
        return formEndTick > now;
    }

    /** Ticks of form left at world time {@code now}; 0 outside it. / 在世界时间 now 时形态剩余刻数；不在形态中为 0。 */
    public int formTicksLeft(long now) {
        return (int) Math.clamp(formEndTick - now, 0L, Integer.MAX_VALUE);
    }

    /** Server only: sets the form's end tick (0 ends it) and syncs a change. / 仅服务端：设置形态结束刻（0 为结束），有变化时同步。 */
    public void setFormEndTick(long tick) {
        long next = Math.max(0L, tick);
        if (next != formEndTick) {
            formEndTick = next;
            sync();
        }
    }

    public long readyTick() {
        return readyTick;
    }

    /** Ticks until the transform is ready at world time {@code now}; 0 when ready. / 距变身就绪的刻数，就绪为 0。 */
    public int cooldownRemaining(long now) {
        return (int) Math.clamp(readyTick - now, 0L, Integer.MAX_VALUE);
    }

    /** Server only: moves the ready tick and syncs a change. / 仅服务端：设置就绪刻，有变化时同步。 */
    public void setReadyTick(long tick) {
        long next = Math.max(0L, tick);
        if (next != readyTick) {
            readyTick = next;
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
        return true;
    }

    @Override
    public void writeSyncPacket(RegistryByteBuf buf, ServerPlayerEntity recipient) {
        buf.writeVarLong(formEndTick);
        buf.writeVarLong(recipient == player ? readyTick : 0L);
    }

    @Override
    public void applySyncPacket(RegistryByteBuf buf) {
        boolean wasInForm = TomatoForm.isInForm(player);
        formEndTick = Math.max(0L, buf.readVarLong());
        readyTick = Math.max(0L, buf.readVarLong());
        if (wasInForm != TomatoForm.isInForm(player)) {
            // The box and the eye height follow the form (PlayerEntityTomatoFormMixin).
            // 碰撞箱与眼高随形态变化（PlayerEntityTomatoFormMixin）。
            player.calculateDimensions();
        }
    }

    @Override
    public void readFromNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        formEndTick = Math.max(0L, tag.getLong(FORM_END_TICK));
        readyTick = Math.max(0L, tag.getLong(READY_TICK));
    }

    @Override
    public void writeToNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        if (formEndTick > 0L) {
            tag.putLong(FORM_END_TICK, formEndTick);
        }
        if (readyTick > 0L) {
            tag.putLong(READY_TICK, readyTick);
        }
    }
}
