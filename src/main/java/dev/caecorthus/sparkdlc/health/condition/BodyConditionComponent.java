package dev.caecorthus.sparkdlc.health.condition;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.health.BodyPart;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.network.ServerPlayerEntity;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.sync.AutoSyncedComponent;
import org.ladysnake.cca.api.v3.component.sync.PlayerSyncPredicate;

import java.util.Arrays;
import java.util.UUID;

/**
 * Stable CCA contract {@code sparkdlc:body_condition} (NEVER_COPY): the body conditions of its owner that are not
 * the body pool itself. Bleeding is per part (owner 2026-12-01): each {@link BodyPart} has its own tier
 * ({@code 0..4}), its own bleed timer (ticks since that part's last bleed tick), its own age (ticks since that part's
 * last bleeding wound) and its own credit (the player credited with a death by that part's bleeding). Besides those:
 * the fractured limbs and the ticks of continuous pain. Server-authoritative; changed only by
 * {@link BodyConditionService} and {@link BodyConditions}. NBT keeps it across a relog (each key written only when
 * not at its default; the bleeding parts under {@value #BLEEDING_PARTS_KEY}, a compound keyed by
 * {@link BodyPart#id()}; the former one-tier keys {@code BleedTier}, {@code BleedingParts}, {@code BleedTimer},
 * {@code BleedAge} and {@code BleedCredit} are still read, each marked part getting the old tier, timer, age and
 * credit, and never written). Wathe's {@code ResetPlayer} and a committed death clear it, together with
 * {@code sparkdlc:body_health}. Destroyed parts are not stored here: a part at 0 in the body pool is destroyed.
 *
 * <p>Sync, only when something a client sees changed: the owner gets the per-part tiers and the fractures, every
 * other client the per-part tiers alone (the drops of blood drawn at each bleeding part of another player). Packet
 * contract, first byte the format: {@link #FORMAT_PARTS_FULL} (owner) then a byte count {@code n} of parts, {@code n}
 * tier bytes in {@link BodyPart#ordinal()} order and a VarInt bit mask of fractured limbs (bit =
 * {@link BodyPart#ordinal()}); {@link #FORMAT_PARTS} (everyone else) then the same count and tier bytes. The retired
 * one-tier formats {@link #FORMAT_TIER} and {@link #FORMAT_FULL} are no longer written and still read as they were.
 * A format is added with a new byte, never changed. The timers, ages and credits are server-only.</p>
 *
 * 稳定 CCA 契约 {@code sparkdlc:body_condition}（NEVER_COPY）：拥有者在部位血量池之外的伤病状态。出血按部位计（所有者
 * 2026-12-01）：每个 {@link BodyPart} 有自己的等级（{@code 0..4}）、自己的出血计时（距该部位上次出血跳伤的刻数）、自己的时长
 * （距该部位最近一次出血伤口的刻数）与自己的归属（该部位出血致死时记在谁名下）。此外还有骨折的肢体与持续疼痛的刻数。服务端
 * 权威；只由 {@link BodyConditionService} 与 {@link BodyConditions} 修改。NBT 使其在重新登录后保留（每个键只在非默认值时写出；
 * 出血部位写在 {@value #BLEEDING_PARTS_KEY} 下，是以 {@link BodyPart#id()} 为键的复合标签；旧的单一等级键 {@code BleedTier}、
 * {@code BleedingParts}、{@code BleedTimer}、{@code BleedAge} 与 {@code BleedCredit} 仍可读取，每个被标记的部位得到旧的等级、
 * 计时、时长与归属，但不再写出）。Wathe 的 {@code ResetPlayer} 与真正落定的死亡会清空它，与 {@code sparkdlc:body_health} 一同
 * 进行。损毁的部位不存于此：部位血量池中为 0 的部位即为损毁。
 *
 * <p>同步，仅在客户端可见的内容变化时：拥有者得到各部位等级与骨折，其他每个客户端只得到各部位等级（用于在其他玩家的每个出血
 * 部位绘制血滴）。数据包契约，首字节为格式：{@link #FORMAT_PARTS_FULL}（拥有者）之后是一个字节的部位数 {@code n}、按
 * {@link BodyPart#ordinal()} 顺序的 {@code n} 个等级字节，以及骨折肢体的 VarInt 位掩码（位 = {@link BodyPart#ordinal()}）；
 * {@link #FORMAT_PARTS}（其他所有人）之后是同样的部位数与等级字节。已退役的单一等级格式 {@link #FORMAT_TIER} 与
 * {@link #FORMAT_FULL} 不再写出，仍按原样读取。新增格式使用新的字节值，已有格式永不改变。计时、时长与归属只在服务端。</p>
 */
public final class BodyConditionComponent implements AutoSyncedComponent {
    public static final ComponentKey<BodyConditionComponent> KEY = ComponentRegistry.getOrCreate(
            SparkDLC.id("body_condition"), BodyConditionComponent.class);

    /**
     * Retired sync format of every client but the owner, one tier for the player; no longer written, read as the
     * tier of the chest (the torso the drips of that format came from). / 已退役的非拥有者同步格式（每名玩家一个等级）；不再写出，
     * 读取时作为胸部的等级（该格式的血滴来自躯干）。
     */
    public static final byte FORMAT_TIER = 0;
    /**
     * Retired sync format of the owner: one tier, a mask of bleeding parts, the fractures; no longer written, read
     * with each marked part at the tier. / 已退役的拥有者同步格式：一个等级、出血部位掩码、骨折；不再写出，读取时每个被标记的部位
     * 得到该等级。
     */
    public static final byte FORMAT_FULL = 1;
    /** Sync format of every client but the owner: the per-part tiers. / 拥有者以外的客户端的同步格式：各部位等级。 */
    public static final byte FORMAT_PARTS = 2;
    /** Sync format of the owner: the per-part tiers and the fractures. / 拥有者的同步格式：各部位等级与骨折。 */
    public static final byte FORMAT_PARTS_FULL = 3;

    static final String BLEEDING_PARTS_KEY = "Bleeding";
    static final String PART_TIER_KEY = "Tier";
    static final String PART_TIMER_KEY = "Timer";
    static final String PART_AGE_KEY = "Age";
    static final String PART_CREDIT_KEY = "Credit";
    static final String FRACTURES_KEY = "Fractures";
    static final String PAIN_KEY = "PainTicks";
    /** Former one-tier keys, read only. / 旧的单一等级键，只读。 */
    static final String LEGACY_TIER_KEY = "BleedTier";
    static final String LEGACY_BLEEDING_KEY = "BleedingParts";
    static final String LEGACY_TIMER_KEY = "BleedTimer";
    static final String LEGACY_CREDIT_KEY = "BleedCredit";
    static final String LEGACY_AGE_KEY = "BleedAge";

    private static final BodyPart[] PARTS = BodyPart.values();
    private static final int ALL_PARTS = (1 << PARTS.length) - 1;
    private static final int LIMBS = bit(BodyPart.LEFT_ARM) | bit(BodyPart.RIGHT_ARM) | bit(BodyPart.LEFT_LEG)
            | bit(BodyPart.RIGHT_LEG);

    private final PlayerEntity player;
    /** Bleeding tier per part, by {@link BodyPart#ordinal()}. / 各部位的出血等级，下标为 {@link BodyPart#ordinal()}。 */
    private final int[] tiers = new int[PARTS.length];
    /** Server only: ticks since each part's last bleed tick. / 仅服务端：各部位距上次出血跳伤的刻数。 */
    private final int[] bleedTimers = new int[PARTS.length];
    /**
     * Server only: ticks since each part's last wound that bled (a positive bleed roll), for a bleeding that stops by
     * itself ({@link BodyConditionRules#stopsBleeding}). / 仅服务端：各部位自最近一次造成出血的伤口（出血骰为正）以来的刻数，
     * 用于会自行止住的出血。
     */
    private final int[] bleedAges = new int[PARTS.length];
    /** Server only: who is credited with a death by each part's bleeding. / 仅服务端：各部位出血致死时记在谁名下。 */
    private final @Nullable UUID[] credits = new UUID[PARTS.length];
    /** Bit {@link BodyPart#ordinal()} set for a fractured limb. / 骨折肢体对应的 {@link BodyPart#ordinal()} 位被置位。 */
    private int fractures;
    private int painTicks;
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

    /**
     * The worst bleeding tier over every part, 0 (none) to 4; known on every client. / 所有部位中最严重的出血等级，
     * 0（无）到 4；所有客户端都知道。
     */
    public int bleedingTier() {
        int worst = 0;
        for (int tier : tiers) {
            worst = Math.max(worst, tier);
        }
        return worst;
    }

    /** The bleeding tier of {@code part}, 0 to 4; known on every client. / {@code part} 的出血等级，0 到 4；所有客户端都知道。 */
    public int bleedingTier(BodyPart part) {
        return tiers[part.ordinal()];
    }

    /** Whether {@code part} bleeds; known on every client. / {@code part} 是否在出血；所有客户端都知道。 */
    public boolean isBleeding(BodyPart part) {
        return tiers[part.ordinal()] > 0;
    }

    /** Whether the limb {@code part} is fractured; owner and server only. / 肢体 {@code part} 是否骨折；仅拥有者与服务端。 */
    public boolean isFractured(BodyPart part) {
        return (fractures & bit(part)) != 0;
    }

    /** Server only: ticks since {@code part}'s last bleed tick. / 仅服务端：{@code part} 距上次出血跳伤的刻数。 */
    public int bleedTimer(BodyPart part) {
        return bleedTimers[part.ordinal()];
    }

    /** Server only: ticks since {@code part}'s last bleeding wound. / 仅服务端：{@code part} 自最近一次出血伤口以来的刻数。 */
    public int bleedAge(BodyPart part) {
        return bleedAges[part.ordinal()];
    }

    /** Server only: ticks of continuous pain, at most the Tremor threshold. / 仅服务端：持续疼痛的刻数，至多为战栗阈值。 */
    public int painTicks() {
        return painTicks;
    }

    /**
     * Server only: who is credited with a death by {@code part}'s bleeding, or null. / 仅服务端：{@code part} 出血致死时记在
     * 谁名下；没有则为 null。
     */
    public @Nullable UUID credit(BodyPart part) {
        return credits[part.ordinal()];
    }

    /** Whether anything at all is set. / 是否有任何状态。 */
    public boolean isClear() {
        for (int i = 0; i < PARTS.length; i++) {
            if (tiers[i] != 0 || bleedTimers[i] != 0 || bleedAges[i] != 0 || credits[i] != null) {
                return false;
            }
        }
        return fractures == 0 && painTicks == 0;
    }

    // ---- Server-side writers, for this package / 服务端写入，供本包使用 ----

    /**
     * Applies a bleed roll on {@code part}: its tier becomes {@link BodyConditionRules#tierAfter}, its age restarts and
     * its credit moves to {@code by} when {@code roll} is positive; a part that starts bleeding starts its timer at 0.
     * Returns whether anything changed.
     * 在 {@code part} 上应用一次出血骰：{@code roll} 为正时其等级变为 {@link BodyConditionRules#tierAfter}，时长重新计算，归属改为
     * {@code by}；新开始出血的部位计时从 0 开始。返回是否有变化。
     */
    boolean applyBleedRoll(BodyPart part, int roll, @Nullable UUID by) {
        if (roll <= 0) {
            return false;
        }
        int index = part.ordinal();
        int nextTier = BodyConditionRules.tierAfter(tiers[index], roll);
        if (tiers[index] == 0) {
            bleedTimers[index] = 0;
        }
        boolean tierChanged = nextTier != tiers[index];
        tiers[index] = nextTier;
        credits[index] = by;
        bleedAges[index] = 0;
        if (tierChanged) {
            syncAll();
        }
        return true;
    }

    /**
     * Lowers {@code part}'s tier to {@code tier} (clamped to {@code 0..4}); never raises it. A part still bleeding
     * keeps its timer, age and credit; a part brought to 0 loses them. Synced to everyone. Returns whether it changed.
     * 把 {@code part} 的等级降到 {@code tier}（限制在 {@code 0..4}）；绝不提高。仍在出血的部位保留计时、时长与归属；降到 0 的部位
     * 将其清空。同步给所有人。返回是否有变化。
     */
    boolean lowerBleedingTier(BodyPart part, int tier) {
        int index = part.ordinal();
        int next = BodyConditionRules.clampTier(tier);
        if (next >= tiers[index]) {
            return false;
        }
        tiers[index] = next;
        if (next == 0) {
            forgetBleeding(index);
        }
        syncAll();
        return true;
    }

    /**
     * {@code part} stops bleeding (it stopped by itself or was destroyed): tier, timer, age and credit cleared; synced
     * to everyone. Returns whether it bled. / {@code part} 停止出血（自行止住或已损毁）：清空等级、计时、时长与归属；同步给所有人。
     * 返回它是否曾在出血。
     */
    boolean stopBleeding(BodyPart part) {
        return lowerBleedingTier(part, 0);
    }

    /**
     * Every part stops bleeding; fractures and pain are kept. One sync to everyone when any part bled. Returns whether
     * any part bled. / 所有部位停止出血；骨折与疼痛保留。有部位曾在出血时同步给所有人一次。返回是否有部位曾在出血。
     */
    boolean stopAllBleeding() {
        boolean any = false;
        for (int i = 0; i < PARTS.length; i++) {
            any |= tiers[i] != 0;
            tiers[i] = 0;
            forgetBleeding(i);
        }
        if (any) {
            syncAll();
        }
        return any;
    }

    private void forgetBleeding(int index) {
        bleedTimers[index] = 0;
        bleedAges[index] = 0;
        credits[index] = null;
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

    /**
     * One more tick towards {@code part}'s next bleed tick; returns the new count. / {@code part} 朝下一次出血跳伤再走一刻；
     * 返回新的计数。
     */
    int advanceBleedTimer(BodyPart part) {
        return ++bleedTimers[part.ordinal()];
    }

    void resetBleedTimer(BodyPart part) {
        bleedTimers[part.ordinal()] = 0;
    }

    /**
     * One more tick of {@code part}'s bleeding since its last bleeding wound; returns the new count.
     * {@code part} 自最近一次出血伤口起再过一刻；返回新的计数。
     */
    int advanceBleedAge(BodyPart part) {
        return ++bleedAges[part.ordinal()];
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
        boolean tierSeen = bleedingTier() != 0;
        boolean ownerSeen = fractures != 0;
        for (int i = 0; i < PARTS.length; i++) {
            tiers[i] = 0;
            forgetBleeding(i);
        }
        fractures = 0;
        painTicks = 0;
        sedatedSprintTicks = 0;
        lastArmStrainRollTick = -1L;
        if (tierSeen) {
            syncAll();
        } else if (ownerSeen) {
            syncOwner();
        }
    }

    /** To everyone: a part's tier changed. / 同步给所有人：某个部位的等级变化了。 */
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
        boolean owner = recipient == player;
        buf.writeByte(owner ? FORMAT_PARTS_FULL : FORMAT_PARTS);
        buf.writeByte(PARTS.length);
        for (int tier : tiers) {
            buf.writeByte(tier);
        }
        if (owner) {
            buf.writeVarInt(fractures);
        }
    }

    @Override
    public void applySyncPacket(RegistryByteBuf buf) {
        byte format = buf.readByte();
        switch (format) {
            case FORMAT_PARTS, FORMAT_PARTS_FULL -> {
                int count = buf.readUnsignedByte();
                for (int i = 0; i < count; i++) {
                    int tier = BodyConditionRules.clampTier(buf.readByte());
                    if (i < PARTS.length) {
                        tiers[i] = tier;
                    }
                }
                for (int i = count; i < PARTS.length; i++) {
                    tiers[i] = 0;
                }
                if (format == FORMAT_PARTS_FULL) {
                    fractures = buf.readVarInt() & LIMBS;
                }
            }
            case FORMAT_FULL -> {
                int tier = BodyConditionRules.clampTier(buf.readByte());
                int bleeding = buf.readVarInt() & ALL_PARTS;
                for (BodyPart part : PARTS) {
                    tiers[part.ordinal()] = (bleeding & bit(part)) != 0 ? tier : 0;
                }
                fractures = buf.readVarInt() & LIMBS;
            }
            case FORMAT_TIER -> {
                int tier = BodyConditionRules.clampTier(buf.readByte());
                Arrays.fill(tiers, 0);
                tiers[BodyPart.CHEST.ordinal()] = tier;
            }
            default -> throw new IllegalStateException("Unknown body condition sync format " + format);
        }
    }

    @Override
    public void readFromNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        for (int i = 0; i < PARTS.length; i++) {
            tiers[i] = 0;
            forgetBleeding(i);
        }
        if (tag.contains(BLEEDING_PARTS_KEY, NbtElement.COMPOUND_TYPE)) {
            NbtCompound bleeding = tag.getCompound(BLEEDING_PARTS_KEY);
            for (BodyPart part : PARTS) {
                if (!bleeding.contains(part.id(), NbtElement.COMPOUND_TYPE)) {
                    continue;
                }
                NbtCompound entry = bleeding.getCompound(part.id());
                int tier = BodyConditionRules.clampTier(entry.getInt(PART_TIER_KEY));
                if (tier == 0) {
                    continue;
                }
                int index = part.ordinal();
                tiers[index] = tier;
                bleedTimers[index] = Math.max(0, entry.getInt(PART_TIMER_KEY));
                bleedAges[index] = Math.max(0, entry.getInt(PART_AGE_KEY));
                credits[index] = entry.containsUuid(PART_CREDIT_KEY) ? entry.getUuid(PART_CREDIT_KEY) : null;
            }
        } else {
            // Saved before bleeding was per part: each marked part gets the one tier, timer, age and credit.
            // 出血按部位计之前保存的数据：每个被标记的部位得到原先唯一的等级、计时、时长与归属。
            int tier = BodyConditionRules.clampTier(tag.getInt(LEGACY_TIER_KEY));
            int bleeding = tag.getInt(LEGACY_BLEEDING_KEY) & ALL_PARTS;
            if (tier > 0) {
                int timer = Math.max(0, tag.getInt(LEGACY_TIMER_KEY));
                int age = Math.max(0, tag.getInt(LEGACY_AGE_KEY));
                UUID credit = tag.containsUuid(LEGACY_CREDIT_KEY) ? tag.getUuid(LEGACY_CREDIT_KEY) : null;
                for (BodyPart part : PARTS) {
                    if ((bleeding & bit(part)) != 0) {
                        int index = part.ordinal();
                        tiers[index] = tier;
                        bleedTimers[index] = timer;
                        bleedAges[index] = age;
                        credits[index] = credit;
                    }
                }
            }
        }
        fractures = tag.getInt(FRACTURES_KEY) & LIMBS;
        painTicks = Math.clamp(tag.getInt(PAIN_KEY), 0, BodyConditionRules.PAIN_TICKS_FOR_TREMOR);
    }

    @Override
    public void writeToNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        NbtCompound bleeding = new NbtCompound();
        for (BodyPart part : PARTS) {
            int index = part.ordinal();
            if (tiers[index] == 0) {
                continue;
            }
            NbtCompound entry = new NbtCompound();
            entry.putInt(PART_TIER_KEY, tiers[index]);
            putIfSet(entry, PART_TIMER_KEY, bleedTimers[index]);
            putIfSet(entry, PART_AGE_KEY, bleedAges[index]);
            if (credits[index] != null) {
                entry.putUuid(PART_CREDIT_KEY, credits[index]);
            }
            bleeding.put(part.id(), entry);
        }
        if (!bleeding.isEmpty()) {
            tag.put(BLEEDING_PARTS_KEY, bleeding);
        }
        putIfSet(tag, FRACTURES_KEY, fractures);
        putIfSet(tag, PAIN_KEY, painTicks);
    }

    private static void putIfSet(NbtCompound tag, String key, int value) {
        if (value != 0) {
            tag.putInt(key, value);
        }
    }
}
