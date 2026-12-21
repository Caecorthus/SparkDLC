package dev.caecorthus.sparkdlc.role.killer.remiliaservant;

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

import java.util.UUID;

/**
 * Stable CCA contract {@code sparkdlc:remilia_blood_servant_player} (NEVER_COPY), two absolute world ticks synced only
 * to their owner: {@code riseTick}, when a player Remilia killed stands up as her servant (0 = not waiting), and
 * {@code expireTick}, when a risen servant's 180 s run out (0 = not a timed servant). The owner's HUD counts both down
 * against the client world clock. NBT keeps them across a mid-round relog; Wathe's {@code ResetPlayer} clears them,
 * and a role assignment clears the one that no longer applies.
 * <p>A third synced field, {@code held} (owner 2026-12-12), is true from the mark until the dead player has answered
 * the servant question: meanwhile they are held at their corpse like a feigning player, without instinct
 * ({@code RemiliaConversionService#hold}), and (owner 2026-12-16) without chat or the voice of the dead
 * ({@code RemiliaConversionService#isCutOff}). The server also keeps, unsynced and unsaved, the held player's anchor
 * and the corpse it last watched from; a relog finds both again.</p>
 * <p>{@code conscience} (owner 2026-12-15), server only but saved: the Remilia who killed them held Conscience at that
 * kill, so they rise holding it too. She may be dead and stripped of her traits long before the rise.</p>
 * 稳定 CCA 契约 {@code sparkdlc:remilia_blood_servant_player}（NEVER_COPY），两个只同步给本人的绝对世界刻：{@code riseTick}，被
 * 蕾米莉亚杀死的玩家作为仆从站起来的时刻（0 = 没有在等）；{@code expireTick}，已站起的仆从 180 秒耗尽的时刻（0 = 不是计时中的
 * 仆从）。本人 HUD 依据客户端世界时钟对两者倒数。NBT 使其在局中重新登录后保留；Wathe 的 {@code ResetPlayer} 会清空它们，身份
 * 分配会清空不再适用的那个。
 * <p>第三个同步字段 {@code held}（所有者 2026-12-12）：从标记起到死者答复是否成为仆从为止为 true，期间他像假死一样被固定在自己的
 * 尸体处，也用不了本能（{@code RemiliaConversionService#hold}），并且（所有者 2026-12-16）看不到聊天、听不到死者说话
 * （{@code RemiliaConversionService#isCutOff}）。服务端另外保存（不同步、不存盘）被固定者的锚点与他最近一次观看所用
 * 的尸体；重新登录后两者都会重新找到。</p>
 * <p>{@code conscience}（所有者 2026-12-15）仅服务端但会存盘：杀死他的蕾米莉亚在那次击杀时持有善良，因此他站起时也持有善良。在他
 * 站起之前，她可能早已死亡并失去词条。</p>
 */
public final class RemiliaServantComponent implements AutoSyncedComponent {
    public static final ComponentKey<RemiliaServantComponent> KEY = ComponentRegistry.getOrCreate(
            RemiliaServantRules.ROLE_ID.withSuffixedPath("_player"), RemiliaServantComponent.class);
    static final String RISE_TICK = "RiseTick";
    static final String EXPIRE_TICK = "ExpireTick";
    static final String HELD = "Held";
    static final String CONSCIENCE = "Conscience";

    private final PlayerEntity player;
    private long riseTick;
    private long expireTick;
    /** Also read on the voice thread (the dead-channel rule), hence volatile. / 语音线程（死亡频道规则）也会读取，故为 volatile。 */
    private volatile boolean held;
    /** Server only, saved. / 仅服务端，存盘。 */
    private boolean conscience;
    /** Server only, unsaved. / 仅服务端，不存盘。 */
    private @Nullable Vec3d anchor;
    /** Server only, unsaved. / 仅服务端，不存盘。 */
    private @Nullable UUID heldBody;

    public RemiliaServantComponent(PlayerEntity player) {
        this.player = player;
    }

    public long riseTick() {
        return riseTick;
    }

    public long expireTick() {
        return expireTick;
    }

    /** True while a killed player waits to stand up as a servant. / 被杀的玩家等待作为仆从站起期间为 true。 */
    public boolean awaitingRise() {
        return riseTick > 0L;
    }

    /**
     * True from Remilia's mark until the dead player has answered the servant question (owner 2026-12-12): held at the
     * corpse, no instinct. / 从蕾米莉亚的标记起到死者答复是否成为仆从为止为 true（所有者 2026-12-12）：固定在尸体处，没有本能。
     */
    public boolean held() {
        return held;
    }

    /** Server only: whether they rise holding Conscience (see the class comment). / 仅服务端：站起时是否持有善良（见类注释）。 */
    public boolean conscience() {
        return conscience;
    }

    /** Server only. / 仅服务端。 */
    public void setConscience(boolean conscience) {
        this.conscience = conscience;
    }

    /** Server only: where a held player without a corpse to watch from is kept. / 仅服务端：没有尸体可供观看时被固定者所在的锚点。 */
    public @Nullable Vec3d anchor() {
        return anchor;
    }

    /** Server only: the corpse the held player watches from, if known. / 仅服务端：被固定者观看所用的尸体（已知时）。 */
    public @Nullable UUID heldBody() {
        return heldBody;
    }

    /** Server only. / 仅服务端。 */
    public void setAnchor(@Nullable Vec3d anchor) {
        this.anchor = anchor;
    }

    /** Server only. / 仅服务端。 */
    public void setHeldBody(@Nullable UUID body) {
        this.heldBody = body;
    }

    /**
     * Server only. Letting go also forgets the anchor and the corpse. / 仅服务端。解除固定时同时忘记锚点与尸体。
     */
    public void setHeld(boolean next) {
        if (!next) {
            anchor = null;
            heldBody = null;
        }
        if (next != held) {
            held = next;
            sync();
        }
    }

    /** Ticks of the servant's life left at world time {@code now}; 0 when none or over. / 在世界时间 now 时仆从剩余的存活刻数。 */
    public int lifetimeRemaining(long now) {
        return expireTick <= 0L ? 0 : (int) Math.clamp(expireTick - now, 0L, Integer.MAX_VALUE);
    }

    /** Server only. / 仅服务端。 */
    public void setRiseTick(long tick) {
        long next = Math.max(0L, tick);
        if (next != riseTick) {
            riseTick = next;
            sync();
        }
    }

    /** Server only. / 仅服务端。 */
    public void setExpireTick(long tick) {
        long next = Math.max(0L, tick);
        if (next != expireTick) {
            expireTick = next;
            sync();
        }
    }

    /** Server only: nothing pending, no timer, not held. / 仅服务端：没有待处理，也没有计时，不被固定。 */
    public void clear() {
        anchor = null;
        heldBody = null;
        conscience = false;
        if (riseTick != 0L || expireTick != 0L || held) {
            riseTick = 0L;
            expireTick = 0L;
            held = false;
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
        buf.writeVarLong(riseTick);
        buf.writeVarLong(expireTick);
        buf.writeBoolean(held);
    }

    @Override
    public void applySyncPacket(RegistryByteBuf buf) {
        riseTick = Math.max(0L, buf.readVarLong());
        expireTick = Math.max(0L, buf.readVarLong());
        held = buf.readBoolean();
    }

    @Override
    public void readFromNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        riseTick = Math.max(0L, tag.getLong(RISE_TICK));
        expireTick = Math.max(0L, tag.getLong(EXPIRE_TICK));
        held = tag.getBoolean(HELD);
        conscience = tag.getBoolean(CONSCIENCE);
    }

    @Override
    public void writeToNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        if (riseTick > 0L) {
            tag.putLong(RISE_TICK, riseTick);
        }
        if (expireTick > 0L) {
            tag.putLong(EXPIRE_TICK, expireTick);
        }
        if (held) {
            tag.putBoolean(HELD, true);
        }
        if (conscience) {
            tag.putBoolean(CONSCIENCE, true);
        }
    }
}
