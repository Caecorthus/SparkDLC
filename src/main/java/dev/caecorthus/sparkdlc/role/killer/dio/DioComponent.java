package dev.caecorthus.sparkdlc.role.killer.dio;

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
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;

/**
 * Stable CCA contract {@code sparkdlc:dio_player} (NEVER_COPY): everything Dio keeps on a player. Feeds, time-stop
 * charges and uses, the absolute world tick the time stop is ready again, the Final Carnival (unlocked, used this
 * round, the absolute world tick its temporary life ends, 0 = not running), the feed channel's ticks left and the sun
 * exposure in seconds. Synced to its owner only (whose HUD and pose read it; the client never predicts) and saved, so
 * it survives a mid-round relog; observers see the feeding pose through vanilla's synced pose. The two absolute ticks
 * are world time, which stands
 * still in a time stop: the cooldown is therefore counted from the end of the stop, and the temporary life does not
 * run down during one. The feed channel ticks here (the Ragpicker's model) and is not saved.
 * 稳定 CCA 契约 {@code sparkdlc:dio_player}（NEVER_COPY）：迪奥保存在玩家身上的一切。吸食次数、时停充能与发动次数、时停再次就绪
 * 的绝对世界刻、最后的狂欢（是否解锁、本局是否用过、临时生命结束的绝对世界刻，0 = 未进行）、吸食引导的剩余刻数与日晒秒数。
 * 只同步给本人（本人的 HUD 与姿势读取；客户端从不预测）并写入存档，因此局中重新登录后保留；旁观者经原版同步的姿势看到吸食姿势。
 * 两个绝对刻都是世界时间，而世界时间在时停中静止：因此冷却从时停结束算起，临时生命在时停
 * 期间不流逝。吸食引导在这里逐刻推进（拾荒者的模式），不写入存档。
 */
public final class DioComponent implements AutoSyncedComponent, ServerTickingComponent {
    public static final ComponentKey<DioComponent> KEY = ComponentRegistry.getOrCreate(
            DioRules.ROLE_ID.withSuffixedPath("_player"), DioComponent.class);
    private static final int FEED_SYNC_INTERVAL_TICKS = 4;

    private final PlayerEntity player;
    private int feeds;
    private int charges;
    private int uses;
    private long timeStopReadyTick;
    private boolean carnivalUnlocked;
    private boolean carnivalSpent;
    private long carnivalEndTick;
    private int feedTicksLeft;
    private int sunExposure;

    public DioComponent(PlayerEntity player) {
        this.player = player;
    }

    public int feeds() {
        return feeds;
    }

    public int charges() {
        return charges;
    }

    public int uses() {
        return uses;
    }

    public long timeStopReadyTick() {
        return timeStopReadyTick;
    }

    /** Ticks until the time stop is ready at world time {@code now}; 0 when ready. / 在世界时间 now 时距时停就绪的刻数，就绪为 0。 */
    public int timeStopCooldownRemaining(long now) {
        return RoleSkillCooldownStore.remainingUntil(timeStopReadyTick, now);
    }

    public boolean carnivalUnlocked() {
        return carnivalUnlocked;
    }

    /** One Final Carnival per round: true from the moment it starts until Wathe resets the player. / 每局只有一次最后的狂欢：自开始起为 true，直到 Wathe 重置玩家。 */
    public boolean carnivalSpent() {
        return carnivalSpent;
    }

    public boolean carnivalActive() {
        return carnivalEndTick > 0L;
    }

    /** Unlocked and not used yet: the next death that counts starts it. / 已解锁且尚未使用：下一次算数的死亡会开启它。 */
    public boolean carnivalReady() {
        return carnivalUnlocked && !carnivalSpent && !carnivalActive();
    }

    public long carnivalEndTick() {
        return carnivalEndTick;
    }

    public int carnivalRemaining(long now) {
        return carnivalActive() ? (int) Math.clamp(carnivalEndTick - now, 0L, Integer.MAX_VALUE) : 0;
    }

    public boolean isFeeding() {
        return feedTicksLeft > 0;
    }

    public int feedTicksLeft() {
        return feedTicksLeft;
    }

    public int sunExposure() {
        return sunExposure;
    }

    // ---- server only ----

    /** A completed feed: the count, the charges and the unlock. / 一次完成的吸食：次数、充能与解锁。 */
    public void recordFeed() {
        feeds++;
        charges = DioRules.chargesAfterFeed(charges, feeds);
        if (DioRules.feedUnlocksCarnival(feeds) && !carnivalSpent) {
            carnivalUnlocked = true;
        }
        sync();
    }

    /** A time stop that started: a charge spent, a use counted, the cooldown set. / 一次成功开始的时停：消耗一次充能、计一次发动、设置冷却。 */
    public void recordTimeStop(long readyTick) {
        charges = Math.max(0, charges - 1);
        uses++;
        timeStopReadyTick = Math.max(timeStopReadyTick, readyTick);
        sync();
    }

    /** The forced-cooldown store and nothing else writes this. / 只有强制冷却存储写入它。 */
    public void setTimeStopReadyTick(long tick) {
        long next = Math.max(0L, tick);
        if (next != timeStopReadyTick) {
            timeStopReadyTick = next;
            sync();
        }
    }

    public void startCarnival(long endTick) {
        carnivalSpent = true;
        carnivalEndTick = Math.max(1L, endTick);
        sunExposure = 0;
        sync();
    }

    public void extendCarnival(int ticks) {
        if (carnivalActive()) {
            carnivalEndTick += ticks;
            sync();
        }
    }

    /** The Carnival is over (a real death, the role lost); "used this round" stays. / 狂欢结束（真正死亡、失去职业）；“本局已用过”保留。 */
    public void endCarnival() {
        if (carnivalEndTick != 0L) {
            carnivalEndTick = 0L;
            sync();
        }
    }

    public void startFeed() {
        feedTicksLeft = DioRules.FEED_TICKS;
        sync();
    }

    public void stopFeed() {
        if (feedTicksLeft != 0) {
            feedTicksLeft = 0;
            sync();
        }
    }

    public void setSunExposure(int seconds) {
        // Server-side bookkeeping only: the owner's HUD does not show it, so no sync.
        // 仅服务端记账：本人 HUD 不显示它，因此不同步。
        sunExposure = Math.max(0, seconds);
    }

    /**
     * Everything of the role is gone; "used this round" stays, so one round never holds two Carnivals.
     * 职业的一切清空；“本局已用过”保留，因此一局之内不会有两次狂欢。
     */
    public void clearRole() {
        boolean spent = carnivalSpent;
        clearAll();
        if (spent) {
            carnivalSpent = true;
            sync();
        }
    }

    /** A fresh round. / 新的一局。 */
    public void clearAll() {
        boolean changed = feeds != 0 || charges != 0 || uses != 0 || timeStopReadyTick != 0L || carnivalUnlocked
                || carnivalSpent || carnivalEndTick != 0L || feedTicksLeft != 0;
        feeds = 0;
        charges = 0;
        uses = 0;
        timeStopReadyTick = 0L;
        carnivalUnlocked = false;
        carnivalSpent = false;
        carnivalEndTick = 0L;
        feedTicksLeft = 0;
        sunExposure = 0;
        if (changed) {
            sync();
        }
    }

    /**
     * The feed channel, the Ragpicker's model: one tick a tick while {@link DioFeedService#keepsFeeding} holds, the
     * feed itself at zero. A Dio frozen by somebody else's time stop waits.
     * 吸食引导，沿用拾荒者的模式：只要 {@link DioFeedService#keepsFeeding} 成立就每刻推进一刻，归零时完成吸食。被他人时停冻结的
     * 迪奥原地等待。
     */
    @Override
    public void serverTick() {
        if (feedTicksLeft <= 0 || !(player instanceof ServerPlayerEntity serverPlayer)) {
            return;
        }
        if (!DioFeedService.keepsFeeding(serverPlayer)) {
            DioFeedService.cancel(serverPlayer, this);
            return;
        }
        if (DioFeedService.waits(serverPlayer)) {
            return;
        }
        feedTicksLeft--;
        if (feedTicksLeft <= 0) {
            feedTicksLeft = 0;
            DioFeedService.complete(serverPlayer, this);
            return;
        }
        if (feedTicksLeft % FEED_SYNC_INTERVAL_TICKS == 0) {
            sync();
        }
    }

    void sync() {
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
        buf.writeVarInt(feeds);
        buf.writeVarInt(charges);
        buf.writeVarInt(uses);
        buf.writeVarLong(timeStopReadyTick);
        buf.writeBoolean(carnivalUnlocked);
        buf.writeBoolean(carnivalSpent);
        buf.writeVarLong(carnivalEndTick);
        buf.writeVarInt(feedTicksLeft);
    }

    @Override
    public void applySyncPacket(RegistryByteBuf buf) {
        feeds = Math.max(0, buf.readVarInt());
        charges = Math.clamp(buf.readVarInt(), 0, DioRules.MAX_TIME_STOP_CHARGES);
        uses = Math.max(0, buf.readVarInt());
        timeStopReadyTick = Math.max(0L, buf.readVarLong());
        carnivalUnlocked = buf.readBoolean();
        carnivalSpent = buf.readBoolean();
        carnivalEndTick = Math.max(0L, buf.readVarLong());
        feedTicksLeft = Math.max(0, buf.readVarInt());
    }

    @Override
    public void readFromNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        feeds = Math.max(0, tag.getInt("Feeds"));
        charges = Math.clamp(tag.getInt("Charges"), 0, DioRules.MAX_TIME_STOP_CHARGES);
        uses = Math.max(0, tag.getInt("Uses"));
        timeStopReadyTick = Math.max(0L, tag.getLong("TimeStopReadyTick"));
        carnivalUnlocked = tag.getBoolean("CarnivalUnlocked");
        carnivalSpent = tag.getBoolean("CarnivalSpent");
        carnivalEndTick = Math.max(0L, tag.getLong("CarnivalEndTick"));
        sunExposure = Math.max(0, tag.getInt("SunExposure"));
        feedTicksLeft = 0;
    }

    @Override
    public void writeToNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        if (feeds > 0) {
            tag.putInt("Feeds", feeds);
        }
        if (charges > 0) {
            tag.putInt("Charges", charges);
        }
        if (uses > 0) {
            tag.putInt("Uses", uses);
        }
        if (timeStopReadyTick > 0L) {
            tag.putLong("TimeStopReadyTick", timeStopReadyTick);
        }
        if (carnivalUnlocked) {
            tag.putBoolean("CarnivalUnlocked", true);
        }
        if (carnivalSpent) {
            tag.putBoolean("CarnivalSpent", true);
        }
        if (carnivalEndTick > 0L) {
            tag.putLong("CarnivalEndTick", carnivalEndTick);
        }
        if (sunExposure > 0) {
            tag.putInt("SunExposure", sunExposure);
        }
    }
}
