package dev.caecorthus.sparkdlc.health.condition;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.health.BodyPart;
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
import org.ladysnake.cca.api.v3.component.sync.PlayerSyncPredicate;

import java.util.UUID;

/**
 * Stable CCA contract {@code sparkdlc:body_condition} (NEVER_COPY): the body conditions of its owner that are not
 * the body pool itself: the bleeding tier ({@code 0..4}), the parts that bleed, the fractured limbs, the ticks since
 * the last bleed tick, the ticks of continuous pain and the player credited with a death by bleeding.
 * Server-authoritative; changed only by {@link BodyConditionService} and {@link BodyConditions}. NBT keeps it across a
 * relog (each key written only when not at its default); Wathe's {@code ResetPlayer} and a committed death clear it,
 * together with {@code sparkdlc:body_health}. Destroyed parts are not stored here: a part at 0 in the body pool is
 * destroyed.
 *
 * <p>Sync, only when something a client sees changed: the owner gets the full state, every other client the
 * bleeding tier alone (for the drops of blood drawn around a bleeding player). Packet contract, first byte the
 * format: {@link #FORMAT_FULL} (owner) then a byte tier, a VarInt bit mask of bleeding parts and a VarInt bit mask of
 * fractured limbs (bit = {@link BodyPart#ordinal()}); {@link #FORMAT_TIER} (everyone else) then a byte tier. A format
 * is added with a new byte, never changed. The tick counters and the credit are server-only.</p>
 *
 * 稳定 CCA 契约 {@code sparkdlc:body_condition}（NEVER_COPY）：拥有者在部位血量池之外的伤病状态：出血等级（{@code 0..4}）、正在
 * 出血的部位、骨折的肢体、距上次出血跳伤的刻数、持续疼痛的刻数，以及失血死亡记在谁名下。服务端权威；只由
 * {@link BodyConditionService} 与 {@link BodyConditions} 修改。NBT 使其在重新登录后保留（每个键只在非默认值时写出）；Wathe 的
 * {@code ResetPlayer} 与真正落定的死亡会清空它，与 {@code sparkdlc:body_health} 一同进行。损毁的部位不存于此：部位血量池中为 0
 * 的部位即为损毁。
 *
 * <p>同步，仅在客户端可见的内容变化时：拥有者得到完整状态，其他每个客户端只得到出血等级（用于在出血玩家周围绘制血滴）。数据包
 * 契约，首字节为格式：{@link #FORMAT_FULL}（拥有者）之后是一个字节的等级、出血部位的 VarInt 位掩码、骨折肢体的 VarInt 位掩码
 * （位 = {@link BodyPart#ordinal()}）；{@link #FORMAT_TIER}（其他所有人）之后是一个字节的等级。新增格式使用新的字节值，已有格式
 * 永不改变。刻计数与归属只在服务端。</p>
 */
public final class BodyConditionComponent implements AutoSyncedComponent {
    public static final ComponentKey<BodyConditionComponent> KEY = ComponentRegistry.getOrCreate(
            SparkDLC.id("body_condition"), BodyConditionComponent.class);

    /** Sync format of every client but the owner: the tier only. / 拥有者以外的客户端的同步格式：只有等级。 */
    public static final byte FORMAT_TIER = 0;
    /** Sync format of the owner: everything a client sees. / 拥有者的同步格式：客户端可见的全部内容。 */
    public static final byte FORMAT_FULL = 1;

    static final String TIER_KEY = "BleedTier";
    static final String BLEEDING_KEY = "BleedingParts";
    static final String FRACTURES_KEY = "Fractures";
    static final String TIMER_KEY = "BleedTimer";
    static final String PAIN_KEY = "PainTicks";
    static final String CREDIT_KEY = "BleedCredit";
    static final String AGE_KEY = "BleedAge";

    private static final BodyPart[] PARTS = BodyPart.values();
    private static final int ALL_PARTS = (1 << PARTS.length) - 1;
    private static final int LIMBS = bit(BodyPart.LEFT_ARM) | bit(BodyPart.RIGHT_ARM) | bit(BodyPart.LEFT_LEG)
            | bit(BodyPart.RIGHT_LEG);

    private final PlayerEntity player;
    private int tier;
    /** Bit {@link BodyPart#ordinal()} set for a bleeding part. / 出血部位对应的 {@link BodyPart#ordinal()} 位被置位。 */
    private int bleedingParts;
    /** Bit {@link BodyPart#ordinal()} set for a fractured limb. / 骨折肢体对应的 {@link BodyPart#ordinal()} 位被置位。 */
    private int fractures;
    private int bleedTimer;
    /**
     * Ticks since the last wound that bled (a positive bleed roll), for a bleeding that stops by itself
     * ({@link BodyConditionRules#stopsBleeding}). / 自最近一次造成出血的伤口（出血骰为正）以来的刻数，用于会自行止住的出血。
     */
    private int bleedAge;
    private int painTicks;
    private @Nullable UUID credit;
    /**
     * Server only, neither saved nor synced: ticks sprinted while sedated with a fractured leg since the last leg
     * strain ({@link BodyConditionPenalties}); kept across sprint bursts, cleared with the rest.
     * 仅服务端，不保存也不同步：自上次腿部劳损以来，在镇静且有骨折腿时疾跑的刻数（{@link BodyConditionPenalties}）；跨越多次
     * 疾跑累计，随其余状态一起清空。
     */
    private int sedatedSprintTicks;
    /**
     * Server only, neither saved nor synced: the server tick of the last arm strain roll, so one click that fires
     * several callbacks rolls once ({@link BodyConditionArmStrain}); -1 for none.
     * 仅服务端，不保存也不同步：上一次手臂劳损掷骰所在的服务端刻，使一次点击触发多个回调时只掷一次
     * （{@link BodyConditionArmStrain}）；-1 表示没有。
     */
    private long lastArmStrainRollTick = -1L;

    public BodyConditionComponent(PlayerEntity player) {
        this.player = player;
    }

    static int bit(BodyPart part) {
        return 1 << part.ordinal();
    }

    /** The bleeding tier, 0 (none) to 4; synced to every client. / 出血等级，0（无）到 4；同步给所有客户端。 */
    public int bleedingTier() {
        return tier;
    }

    /** Whether {@code part} bleeds; owner and server only. / {@code part} 是否在出血；仅拥有者与服务端。 */
    public boolean isBleeding(BodyPart part) {
        return (bleedingParts & bit(part)) != 0;
    }

    /** Whether the limb {@code part} is fractured; owner and server only. / 肢体 {@code part} 是否骨折；仅拥有者与服务端。 */
    public boolean isFractured(BodyPart part) {
        return (fractures & bit(part)) != 0;
    }

    /** Server only: ticks since the last bleed tick. / 仅服务端：距上次出血跳伤的刻数。 */
    public int bleedTimer() {
        return bleedTimer;
    }

    /** Server only: ticks of continuous pain, at most the Tremor threshold. / 仅服务端：持续疼痛的刻数，至多为战栗阈值。 */
    public int painTicks() {
        return painTicks;
    }

    /** Server only: who is credited with a death by bleeding, or null. / 仅服务端：失血死亡记在谁名下；没有则为 null。 */
    public @Nullable UUID credit() {
        return credit;
    }

    /** Whether anything at all is set. / 是否有任何状态。 */
    public boolean isClear() {
        return tier == 0 && bleedingParts == 0 && fractures == 0 && bleedTimer == 0 && bleedAge == 0 && painTicks == 0
                && credit == null;
    }

    // ---- Server-side writers, for this package / 服务端写入，供本包使用 ----

    /**
     * Applies a bleed roll on {@code part}: {@link BodyConditionRules#tierAfter}, the part marked bleeding and the
     * credit moved to {@code by} when {@code roll} is positive. Returns whether anything changed.
     * 在 {@code part} 上应用一次出血骰：{@link BodyConditionRules#tierAfter}；{@code roll} 为正时把该部位标为出血并把归属改为
     * {@code by}。返回是否有变化。
     */
    boolean applyBleedRoll(BodyPart part, int roll, @Nullable UUID by) {
        if (roll <= 0) {
            return false;
        }
        int nextTier = BodyConditionRules.tierAfter(tier, isBleeding(part), roll);
        if (tier == 0 && nextTier > 0) {
            bleedTimer = 0;
        }
        boolean tierChanged = nextTier != tier;
        boolean freshPart = !isBleeding(part);
        tier = nextTier;
        bleedingParts |= bit(part);
        credit = by;
        bleedAge = 0;
        if (tierChanged) {
            syncAll();
        } else if (freshPart) {
            syncOwner();
        }
        return true;
    }

    /** Marks a limb fractured; false when it is no limb or already fractured. / 把肢体标为骨折；不是肢体或已骨折时返回 false。 */
    boolean setFractured(BodyPart part, boolean fractured) {
        if ((LIMBS & bit(part)) == 0 || isFractured(part) == fractured) {
            return false;
        }
        fractures = fractured ? fractures | bit(part) : fractures & ~bit(part);
        syncOwner();
        return true;
    }

    /** One more tick towards the next bleed tick; returns the new count. / 朝下一次出血跳伤再走一刻；返回新的计数。 */
    int advanceBleedTimer() {
        return ++bleedTimer;
    }

    void resetBleedTimer() {
        bleedTimer = 0;
    }

    /** One more tick of bleeding since the last bleeding wound; returns the new count. / 自最近一次出血伤口起再过一刻；返回新的计数。 */
    int advanceBleedAge() {
        return ++bleedAge;
    }

    /** Server only: ticks since the last bleeding wound. / 仅服务端：自最近一次出血伤口以来的刻数。 */
    public int bleedAge() {
        return bleedAge;
    }

    /**
     * The bleeding stops by itself: no tier, no bleeding part, no credit; fractures and pain are kept. Synced to
     * everyone, since the tier changes. / 出血自行止住：等级、出血部位与归属清空；骨折与疼痛保留。等级变化，因此同步给所有人。
     */
    void stopBleeding() {
        if (tier == 0 && bleedingParts == 0) {
            return;
        }
        tier = 0;
        bleedingParts = 0;
        bleedTimer = 0;
        bleedAge = 0;
        credit = null;
        syncAll();
    }

    void setPainTicks(int ticks) {
        painTicks = ticks;
    }

    /** One more sedated sprint tick; returns the new count. / 再记一刻镇静疾跑；返回新的计数。 */
    int advanceSedatedSprintTicks() {
        return ++sedatedSprintTicks;
    }

    void resetSedatedSprintTicks() {
        sedatedSprintTicks = 0;
    }

    int sedatedSprintTicks() {
        return sedatedSprintTicks;
    }

    /**
     * Claims the arm strain roll of server tick {@code tick}: true the first time in that tick, false after.
     * 占用服务端刻 {@code tick} 的手臂劳损掷骰：该刻第一次为 true，之后为 false。
     */
    boolean claimArmStrainRoll(long tick) {
        if (lastArmStrainRollTick == tick) {
            return false;
        }
        lastArmStrainRollTick = tick;
        return true;
    }

    /** Server only: everything back to nothing, with one sync if a client saw something. / 仅服务端：一切归零，客户端曾看到内容时同步一次。 */
    void clear() {
        boolean tierSeen = tier != 0;
        boolean ownerSeen = bleedingParts != 0 || fractures != 0;
        tier = 0;
        bleedingParts = 0;
        fractures = 0;
        bleedTimer = 0;
        bleedAge = 0;
        painTicks = 0;
        credit = null;
        sedatedSprintTicks = 0;
        lastArmStrainRollTick = -1L;
        if (tierSeen) {
            syncAll();
        } else if (ownerSeen) {
            syncOwner();
        }
    }

    /** To everyone: the tier changed. / 同步给所有人：等级变化了。 */
    private void syncAll() {
        if (player instanceof ServerPlayerEntity) {
            KEY.sync(player);
        }
    }

    /** To the owner alone: only what the owner sees changed. / 只同步给拥有者：变化的只是拥有者可见的内容。 */
    private void syncOwner() {
        if (player instanceof ServerPlayerEntity) {
            KEY.sync(player, this, PlayerSyncPredicate.only(player));
        }
    }

    @Override
    public void writeSyncPacket(RegistryByteBuf buf, ServerPlayerEntity recipient) {
        if (recipient == player) {
            buf.writeByte(FORMAT_FULL);
            buf.writeByte(tier);
            buf.writeVarInt(bleedingParts);
            buf.writeVarInt(fractures);
        } else {
            buf.writeByte(FORMAT_TIER);
            buf.writeByte(tier);
        }
    }

    @Override
    public void applySyncPacket(RegistryByteBuf buf) {
        byte format = buf.readByte();
        tier = BodyConditionRules.clampTier(buf.readByte());
        if (format == FORMAT_FULL) {
            bleedingParts = buf.readVarInt() & ALL_PARTS;
            fractures = buf.readVarInt() & LIMBS;
        }
    }

    @Override
    public void readFromNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        tier = BodyConditionRules.clampTier(tag.getInt(TIER_KEY));
        bleedingParts = tag.getInt(BLEEDING_KEY) & ALL_PARTS;
        fractures = tag.getInt(FRACTURES_KEY) & LIMBS;
        bleedTimer = Math.max(0, tag.getInt(TIMER_KEY));
        bleedAge = Math.max(0, tag.getInt(AGE_KEY));
        painTicks = Math.clamp(tag.getInt(PAIN_KEY), 0, BodyConditionRules.PAIN_TICKS_FOR_TREMOR);
        credit = tag.containsUuid(CREDIT_KEY) ? tag.getUuid(CREDIT_KEY) : null;
    }

    @Override
    public void writeToNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        putIfSet(tag, TIER_KEY, tier);
        putIfSet(tag, BLEEDING_KEY, bleedingParts);
        putIfSet(tag, FRACTURES_KEY, fractures);
        putIfSet(tag, TIMER_KEY, bleedTimer);
        putIfSet(tag, AGE_KEY, bleedAge);
        putIfSet(tag, PAIN_KEY, painTicks);
        if (credit != null) {
            tag.putUuid(CREDIT_KEY, credit);
        }
    }

    private static void putIfSet(NbtCompound tag, String key, int value) {
        if (value != 0) {
            tag.putInt(key, value);
        }
    }
}
