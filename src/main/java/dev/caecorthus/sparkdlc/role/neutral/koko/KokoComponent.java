package dev.caecorthus.sparkdlc.role.neutral.koko;

import dev.caecorthus.sparkdlc.cooldown.api.RoleSkillCooldownStore;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtHelper;
import net.minecraft.nbt.NbtList;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.network.ServerPlayerEntity;
import org.jetbrains.annotations.NotNull;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.sync.AutoSyncedComponent;

/**
 * Stable CCA contract {@code sparkdlc:koko_player} (NEVER_COPY). Server state: her traffic; whether a live session
 * runs and its id ({@link KokoLiveService} owns the session itself); three absolute world ticks (when the stream
 * cooldown is over, when the corpse-stream cooldown is over, when the "see everyone" window of a successful stream
 * ends); the lightstick's cheered mark; the Speed III unlock and its on/off switch; whether her win threshold was
 * reached this round (latched, owner 2026-12-13: she then wins with the winning side); the split-screen holders the
 * server last counted for her; and the corpses she already streamed (the dead players' UUIDs, see
 * {@code KokoStreamService.corpseKey}).
 * <p>Sync: to the owner only, everything but the streamed corpses; her HUD, tablet LIVE page and instinct outline read
 * the getters and count the ticks down against the client world clock (the Noa precedent). Nobody else receives
 * anything: viewers get the stream through {@code koko_live_frame} packets, never through this component. NBT keeps
 * everything a mid-round relog needs; the live flag and session id are not saved because a disconnect aborts the
 * session, and the holders are recounted within half a second. Role assignment and Wathe's {@code ResetPlayer} clear
 * it. The forced-cooldown store {@code sparkdlc:koko_stream} only ever moves the stream ready tick.
 * 稳定 CCA 契约 {@code sparkdlc:koko_player}（NEVER_COPY）。服务端状态：流量；是否有直播会话及其 id（会话本身归
 * {@link KokoLiveService}）；三个绝对世界刻（直播冷却何时结束、尸体直播冷却何时结束、直播成功后“看到所有人”的窗口何时结束）；
 * 应援棒的应援标记；速度 III 的解锁与开关；本局是否达到过获胜阈值（锁存，所有者 2026-12-13：之后她跟随获胜方一同获胜）；
 * 服务端最近为她统计的小分屏持有者；以及她已直播过的尸体（死者的 UUID，见
 * {@code KokoStreamService.corpseKey}）。
 * <p>同步：只发给本人，除已直播尸体外的全部内容；她的 HUD、平板 LIVE 页与本能描边读取这些 getter，并依据客户端世界时钟倒数
 * （沿用诺亚的先例）。其他人收不到任何数据：观众通过 {@code koko_live_frame} 数据包观看直播，从不经过本组件。NBT 保存局中
 * 重新登录所需的一切；直播标记与会话 id 不保存，因为断线会中断会话，持有者会在半秒内重新统计。身份分配与 Wathe 的
 * {@code ResetPlayer} 会清空它。强制冷却存储 {@code sparkdlc:koko_stream} 只会移动直播就绪刻。
 */
public final class KokoComponent implements AutoSyncedComponent {
    public static final ComponentKey<KokoComponent> KEY = ComponentRegistry.getOrCreate(
            KokoRules.ROLE_ID.withSuffixedPath("_player"), KokoComponent.class);
    static final String TRAFFIC = "Traffic";
    static final String READY_TICK = "ReadyTick";
    static final String CORPSE_READY_TICK = "CorpseReadyTick";
    static final String INSTINCT_ALL_END_TICK = "InstinctAllEndTick";
    static final String CHEERED = "Cheered";
    static final String SPEED_UNLOCKED = "SpeedUnlocked";
    static final String SPEED_ON = "SpeedOn";
    static final String WIN_REACHED = "WinReached";
    static final String STREAMED_BODIES = "StreamedBodies";
    /** Upper bound of the synced holder list, far above any lobby. / 同步持有者列表的上限，远超任何房间人数。 */
    private static final int MAX_SYNCED_HOLDERS = 256;

    private final PlayerEntity player;
    private int traffic;
    private boolean live;
    private int liveSessionId;
    private long readyTick;
    private long corpseReadyTick;
    private long instinctAllEndTick;
    private boolean cheered;
    private boolean speedUnlocked;
    private boolean speedOn;
    private boolean winReached;
    private Set<UUID> splitScreenHolders = Set.of();
    /** Server only. / 仅服务端。 */
    private final Set<UUID> streamedBodies = new HashSet<>();

    public KokoComponent(PlayerEntity player) {
        this.player = player;
    }

    public int traffic() {
        return traffic;
    }

    /** True while her live session runs, on the server and on her own client. / 直播会话是否进行中（服务端与她自己的客户端）。 */
    public boolean isLive() {
        return live;
    }

    /** Id of the running session, 0 when not live. / 进行中会话的 id，未直播为 0。 */
    public int liveSessionId() {
        return live ? liveSessionId : 0;
    }

    public long readyTick() {
        return readyTick;
    }

    public long corpseReadyTick() {
        return corpseReadyTick;
    }

    /** Ticks until the stream cooldown is over at world time {@code now}; 0 when ready. / 距直播冷却结束的刻数，就绪为 0。 */
    public int cooldownRemaining(long now) {
        return RoleSkillCooldownStore.remainingUntil(readyTick, now);
    }

    /** Ticks until the corpse-stream cooldown is over; 0 when ready. / 距尸体直播冷却结束的刻数，就绪为 0。 */
    public int corpseCooldownRemaining(long now) {
        return RoleSkillCooldownStore.remainingUntil(corpseReadyTick, now);
    }

    /**
     * Whether the "see everyone" window of a successful stream runs at {@code now}.
     * 直播成功后的“看到所有人”窗口在 {@code now} 是否生效。
     */
    public boolean isInstinctAll(long now) {
        return instinctAllEndTick > now;
    }

    /** Ticks of the "see everyone" window left; 0 when none. / “看到所有人”窗口的剩余刻数，没有为 0。 */
    public int instinctAllRemaining(long now) {
        return (int) Math.clamp(instinctAllEndTick - now, 0L, KokoRules.INSTINCT_ALL_TICKS);
    }

    /** A used lightstick makes her next stream hard. / 用过应援棒后，下一场直播为困难。 */
    public boolean cheered() {
        return cheered;
    }

    public boolean speedUnlocked() {
        return speedUnlocked;
    }

    public boolean speedOn() {
        return speedOn;
    }

    /**
     * Whether her traffic reached the round's win threshold at least once this round (latched: spending traffic
     * afterwards does not undo it). She then wins with the civilians, the killers, the witch faction or Team Jiahao,
     * whichever wins, if she is alive at the round's end.
     * 本局她的流量是否至少一次达到获胜阈值（锁存：之后花掉流量也不会撤销）。达到后，只要对局结束时她仍存活，就跟随好人、杀手、
     * 魔女阵营或嘉豪阵营中获胜的一方一同获胜。
     */
    public boolean winReached() {
        return winReached;
    }

    /**
     * The living non-Koko players holding a Split Screen, as the server last counted them (about twice a second while
     * she is a living Koko). Unmodifiable.
     * 服务端最近一次统计的、持有小分屏的存活非可可玩家（她作为存活的可可时约每秒两次）。不可修改。
     */
    public Set<UUID> splitScreenHolders() {
        return splitScreenHolders;
    }

    /** Server only. / 仅服务端。 */
    public boolean hasStreamed(UUID body) {
        return streamedBodies.contains(body);
    }

    /** Server only: adds traffic (never below 0) and tells the owner. / 仅服务端：增加流量（不低于 0）并通知本人。 */
    public void addTraffic(int amount) {
        int next = (int) Math.clamp((long) traffic + amount, 0L, Integer.MAX_VALUE);
        if (next != traffic) {
            traffic = next;
            sync();
        }
    }

    /**
     * Server only: takes {@code amount} traffic if she holds that much; false and unchanged otherwise.
     * 仅服务端：流量足够时扣除 {@code amount}；否则返回 false 且不改变任何东西。
     */
    public boolean spendTraffic(int amount) {
        if (amount < 0 || traffic < amount) {
            return false;
        }
        addTraffic(-amount);
        return true;
    }

    /** Server only (also the forced-cooldown store's setter): moves the stream ready tick. / 仅服务端（亦为强制冷却存储的写入口）。 */
    public void setReadyTick(long tick) {
        long next = Math.max(0L, tick);
        if (next != readyTick) {
            readyTick = next;
            sync();
        }
    }

    /**
     * Server only: a session started; the cheered mark is consumed by it (the caller read it first to make it hard).
     * 仅服务端：会话开始；应援标记随之消耗（调用方已先读取它以决定是否困难）。
     */
    public void startLive(int sessionId) {
        live = true;
        liveSessionId = sessionId;
        cheered = false;
        sync();
    }

    /**
     * Server only: the session ended at {@code now}, whatever the outcome; the 30 s cooldown starts from that tick (a
     * forced cooldown that already reaches further is kept). Returns whether she was live.
     * 仅服务端：会话在 {@code now} 结束，无论结果如何；30 秒冷却从该刻起算（已经更晚的强制冷却保留）。返回此前是否在直播。
     */
    public boolean endLive(long now) {
        if (!live) {
            return false;
        }
        live = false;
        liveSessionId = 0;
        readyTick = Math.max(readyTick, now + KokoRules.COOLDOWN_TICKS);
        sync();
        return true;
    }

    /** Server only: opens the 15 s "see everyone" window. / 仅服务端：打开 15 秒“看到所有人”窗口。 */
    public void startInstinctAll(long now) {
        instinctAllEndTick = now + KokoRules.INSTINCT_ALL_TICKS;
        sync();
    }

    /** Server only: a used lightstick marks her next stream hard. / 仅服务端：用过的应援棒把下一场直播标记为困难。 */
    public void cheer() {
        if (!cheered) {
            cheered = true;
            sync();
        }
    }

    /** Server only: Speed III unlocks for the rest of the round. / 仅服务端：速度 III 在本局余下时间内解锁。 */
    public void unlockSpeed() {
        if (!speedUnlocked) {
            speedUnlocked = true;
            sync();
        }
    }

    /** Server only: her win threshold is reached for the rest of the round. / 仅服务端：本局余下时间内获胜阈值视为已达到。 */
    public void reachWin() {
        if (!winReached) {
            winReached = true;
            sync();
        }
    }

    /** Server only: her Role Skill 2 switch. / 仅服务端：她的职业技能 2 开关。 */
    public void setSpeedOn(boolean on) {
        if (speedOn != on) {
            speedOn = on;
            sync();
        }
    }

    /** Server only: stores a recount and syncs it only when it changed. / 仅服务端：保存重新统计的结果，只在变化时同步。 */
    public void setSplitScreenHolders(Set<UUID> holders) {
        if (!splitScreenHolders.equals(holders)) {
            splitScreenHolders = Collections.unmodifiableSet(new LinkedHashSet<>(holders));
            sync();
        }
    }

    /**
     * Server only: a streamed corpse is remembered, pays its traffic and starts the corpse-stream cooldown (the
     * stream cooldown is untouched).
     * 仅服务端：直播过的尸体被记住、给予流量，并开始尸体直播冷却（直播冷却不受影响）。
     */
    public void recordCorpseStream(UUID body, long now) {
        streamedBodies.add(body);
        corpseReadyTick = now + KokoRules.CORPSE_COOLDOWN_TICKS;
        traffic = (int) Math.clamp((long) traffic + KokoRules.CORPSE_TRAFFIC, 0L, Integer.MAX_VALUE);
        sync();
    }

    /** Server only: nothing of hers is set. / 仅服务端：没有任何状态。 */
    public boolean idle() {
        return traffic == 0 && !live && readyTick <= 0L && corpseReadyTick <= 0L && instinctAllEndTick <= 0L
                && !cheered && !speedUnlocked && !speedOn && !winReached && splitScreenHolders.isEmpty()
                && streamedBodies.isEmpty();
    }

    /**
     * Server only: clears everything (role assignment, round reset). The live session itself is aborted by
     * {@code KokoStreamService.clear} first.
     * 仅服务端：清空全部状态（身份分配、换局）。直播会话本身先由 {@code KokoStreamService.clear} 中断。
     */
    public void clear() {
        boolean hadState = !idle();
        traffic = 0;
        live = false;
        liveSessionId = 0;
        readyTick = 0L;
        corpseReadyTick = 0L;
        instinctAllEndTick = 0L;
        cheered = false;
        speedUnlocked = false;
        speedOn = false;
        winReached = false;
        splitScreenHolders = Set.of();
        streamedBodies.clear();
        if (hadState) {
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
        // Owner only: her traffic, timers and holders are nobody else's to read. / 只发给本人：流量、计时与持有者不给其他人读取。
        return recipient == player;
    }

    @Override
    public void writeSyncPacket(RegistryByteBuf buf, ServerPlayerEntity recipient) {
        buf.writeVarInt(traffic);
        buf.writeBoolean(live);
        buf.writeVarInt(liveSessionId());
        buf.writeVarLong(readyTick);
        buf.writeVarLong(corpseReadyTick);
        buf.writeVarLong(instinctAllEndTick);
        buf.writeBoolean(cheered);
        buf.writeBoolean(speedUnlocked);
        buf.writeBoolean(speedOn);
        buf.writeBoolean(winReached);
        int count = Math.min(splitScreenHolders.size(), MAX_SYNCED_HOLDERS);
        buf.writeVarInt(count);
        int written = 0;
        for (UUID holder : splitScreenHolders) {
            if (written++ >= count) {
                break;
            }
            buf.writeUuid(holder);
        }
    }

    @Override
    public void applySyncPacket(RegistryByteBuf buf) {
        traffic = Math.max(0, buf.readVarInt());
        live = buf.readBoolean();
        liveSessionId = buf.readVarInt();
        readyTick = Math.max(0L, buf.readVarLong());
        corpseReadyTick = Math.max(0L, buf.readVarLong());
        instinctAllEndTick = Math.max(0L, buf.readVarLong());
        cheered = buf.readBoolean();
        speedUnlocked = buf.readBoolean();
        speedOn = buf.readBoolean();
        winReached = buf.readBoolean();
        int count = buf.readVarInt();
        if (count < 0 || count > MAX_SYNCED_HOLDERS) {
            throw new IllegalArgumentException("Bad Koko split-screen holder count: " + count);
        }
        Set<UUID> holders = new LinkedHashSet<>();
        for (int i = 0; i < count; i++) {
            holders.add(buf.readUuid());
        }
        splitScreenHolders = Collections.unmodifiableSet(holders);
    }

    @Override
    public void readFromNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        traffic = Math.max(0, tag.getInt(TRAFFIC));
        live = false;
        liveSessionId = 0;
        readyTick = Math.max(0L, tag.getLong(READY_TICK));
        corpseReadyTick = Math.max(0L, tag.getLong(CORPSE_READY_TICK));
        instinctAllEndTick = Math.max(0L, tag.getLong(INSTINCT_ALL_END_TICK));
        cheered = tag.getBoolean(CHEERED);
        speedUnlocked = tag.getBoolean(SPEED_UNLOCKED);
        speedOn = tag.getBoolean(SPEED_ON);
        winReached = tag.getBoolean(WIN_REACHED);
        splitScreenHolders = Set.of();
        streamedBodies.clear();
        for (NbtElement element : tag.getList(STREAMED_BODIES, NbtElement.INT_ARRAY_TYPE)) {
            streamedBodies.add(NbtHelper.toUuid(element));
        }
    }

    @Override
    public void writeToNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        if (traffic > 0) {
            tag.putInt(TRAFFIC, traffic);
        }
        if (readyTick > 0L) {
            tag.putLong(READY_TICK, readyTick);
        }
        if (corpseReadyTick > 0L) {
            tag.putLong(CORPSE_READY_TICK, corpseReadyTick);
        }
        if (instinctAllEndTick > 0L) {
            tag.putLong(INSTINCT_ALL_END_TICK, instinctAllEndTick);
        }
        if (cheered) {
            tag.putBoolean(CHEERED, true);
        }
        if (speedUnlocked) {
            tag.putBoolean(SPEED_UNLOCKED, true);
        }
        if (speedOn) {
            tag.putBoolean(SPEED_ON, true);
        }
        if (winReached) {
            tag.putBoolean(WIN_REACHED, true);
        }
        if (!streamedBodies.isEmpty()) {
            NbtList bodies = new NbtList();
            for (UUID body : streamedBodies) {
                bodies.add(NbtHelper.fromUuid(body));
            }
            tag.put(STREAMED_BODIES, bodies);
        }
    }
}
