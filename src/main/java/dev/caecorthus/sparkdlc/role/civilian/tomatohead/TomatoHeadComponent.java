package dev.caecorthus.sparkdlc.role.civilian.tomatohead;

import dev.caecorthus.sparkdlc.cooldown.api.RoleSkillCooldownStore;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.sync.AutoSyncedComponent;

/**
 * Stable CCA contract {@code sparkdlc:tomato_head_player} (NEVER_COPY): the absolute world tick at which the tomato
 * form ends (0 = not in the form), synced to EVERY client, because everyone draws the tomato and every side reads the
 * small box, and the absolute world tick at which the transform is ready again, sent to the owner only (other
 * recipients read 0). A client whose copy flips in or out of the form, or whose end tick changes, recomputes the
 * player's dimensions on the spot. Server only, never synced: where the player stood when the form began, the way back
 * when the form ends in a place a player does not fit ({@code TomatoHeadTransformService#end}). NBT keeps all three
 * across a mid-round relog; role assignment and Wathe's {@code ResetPlayer} clear them.
 * 稳定 CCA 契约 {@code sparkdlc:tomato_head_player}（NEVER_COPY）：西红柿形态结束的绝对世界刻（0 = 不在形态中），同步给所有客户端
 * （所有人都要画出西红柿，两端都要读取小碰撞箱）；以及变身再次就绪的绝对世界刻，只发给本人（其他接收者读到 0）。客户端的副本进入或
 * 离开形态、或结束刻发生变化时，会当场重算该玩家的尺寸。仅服务端、从不同步：形态开始时玩家所站的位置，供形态在容不下玩家的地方结束时
 * 退回（{@code TomatoHeadTransformService#end}）。NBT 使三者在局中重新登录后保留；身份分配与 Wathe 的 {@code ResetPlayer} 会清空它们。
 */
public final class TomatoHeadComponent implements AutoSyncedComponent {
    public static final ComponentKey<TomatoHeadComponent> KEY = ComponentRegistry.getOrCreate(
            TomatoHeadRules.ROLE_ID.withSuffixedPath("_player"), TomatoHeadComponent.class);
    static final String FORM_END_TICK = "FormEndTick";
    static final String READY_TICK = "TransformReadyTick";
    static final String FORM_START_X = "FormStartX";
    static final String FORM_START_Y = "FormStartY";
    static final String FORM_START_Z = "FormStartZ";

    private final PlayerEntity player;
    private long formEndTick;
    private long readyTick;
    /** Server only: the position at the form's start; null outside a form. / 仅服务端：形态开始时的位置；不在形态中为 null。 */
    private @Nullable Vec3d formStart;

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

    /**
     * Server only: where the player stood when the running form began, or null (no form, or a form saved before this
     * was kept). / 仅服务端：进行中的形态开始时玩家所站的位置；没有形态（或形态保存于记录该位置之前）时为 null。
     */
    public @Nullable Vec3d formStart() {
        return formStart;
    }

    /**
     * Server only: begins a form that ends at {@code endTick}, remembering {@code start}, and syncs a change.
     * 仅服务端：开始一个在 {@code endTick} 结束的形态并记住 {@code start}，有变化时同步。
     */
    public void startForm(long endTick, Vec3d start) {
        formStart = start;
        setFormEndTick(endTick);
    }

    /**
     * Server only: sets the form's end tick (0 ends it and forgets the start position) and syncs a change.
     * 仅服务端：设置形态结束刻（0 为结束，并忘记起始位置），有变化时同步。
     */
    public void setFormEndTick(long tick) {
        long next = Math.max(0L, tick);
        if (next == 0L) {
            formStart = null;
        }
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
        long previousEnd = formEndTick;
        formEndTick = Math.max(0L, buf.readVarLong());
        readyTick = Math.max(0L, buf.readVarLong());
        if (wasInForm != TomatoForm.isInForm(player) || previousEnd != formEndTick) {
            // The box and the eye height follow the form (PlayerEntityTomatoFormMixin). The end tick is compared as
            // well as the predicate: the predicate reads this client's world clock, which may already have passed an
            // old end tick (or not yet reached a new one) when the sync arrives, so it alone can miss a flip.
            // 碰撞箱与眼高随形态变化（PlayerEntityTomatoFormMixin）。除判定外还比较结束刻：判定读取的是本客户端的世界时钟，同步到达时
            // 它可能已越过旧的结束刻（或尚未到达新的），只看判定会漏掉一次切换。
            player.calculateDimensions();
        }
    }

    @Override
    public void readFromNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        formEndTick = Math.max(0L, tag.getLong(FORM_END_TICK));
        readyTick = Math.max(0L, tag.getLong(READY_TICK));
        formStart = formEndTick > 0L && tag.contains(FORM_START_X) && tag.contains(FORM_START_Y)
                && tag.contains(FORM_START_Z)
                ? new Vec3d(tag.getDouble(FORM_START_X), tag.getDouble(FORM_START_Y), tag.getDouble(FORM_START_Z))
                : null;
    }

    @Override
    public void writeToNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        if (formEndTick > 0L) {
            tag.putLong(FORM_END_TICK, formEndTick);
            if (formStart != null) {
                tag.putDouble(FORM_START_X, formStart.x);
                tag.putDouble(FORM_START_Y, formStart.y);
                tag.putDouble(FORM_START_Z, formStart.z);
            }
        }
        if (readyTick > 0L) {
            tag.putLong(READY_TICK, readyTick);
        }
    }
}
