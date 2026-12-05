package dev.caecorthus.sparkdlc.health.condition;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.health.BodyHealthSpectators;
import dev.caecorthus.sparkdlc.health.BodyPart;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.sync.AutoSyncedComponent;

import java.util.Arrays;
import java.util.UUID;

/**
 * Stable CCA contract {@code sparkdlc:body_condition} (NEVER_COPY): the body conditions of its owner that are not
 * the body pool itself. Bleeding is per part (owner 2026-12-01): each {@link BodyPart} has its own tier
 * ({@code 0..4}), its own bleed timer (ticks since that part's last bleed tick), its own age (ticks since that part's
 * last bleeding wound), its own credit (the player credited with a death by that part's bleeding), its own cause (the
 * death reason of the hit the credit comes from, so a death by that bleeding can still be told a knife's from a
 * gun's) and what that hit still owes if the victim dies of it ({@link BleedOutDebt}, owner 2026-12-02). Besides
 * those: the fractured limbs, the ticks of continuous pain and the ticks of timed pain still owed
 * ({@value #TIMED_PAIN_KEY}, 2026-12-04). Server-authoritative; changed only by
 * {@link BodyConditionService} and {@link BodyConditions}. NBT keeps it across a relog (each key written only when
 * not at its default; the bleeding parts under {@value #BLEEDING_PARTS_KEY}, a compound keyed by
 * {@link BodyPart#id()}, the cause under {@value #PART_CAUSE_KEY}, absent in a save older than it and then read as
 * none; the former one-tier keys {@code BleedTier}, {@code BleedingParts}, {@code BleedTimer},
 * {@code BleedAge} and {@code BleedCredit} are still read, each marked part getting the old tier, timer, age and
 * credit, and never written). The debt is never saved: it is a decision live code took about live players (Wathe's
 * own held punishment, a listener's custom one), so a loaded part has its credit and its cause and owes nothing.
 * Wathe's {@code ResetPlayer} and a committed death clear it, together with
 * {@code sparkdlc:body_health}. Destroyed parts are not stored here: a part at 0 in the body pool is destroyed.
 *
 * <p>Sync, only when something a client sees changed, and at most once per batch of changes: the writers only note
 * what is owed, and {@link #flushSync()} sends it (the wound rolls once per victim, the per-player tick once per tick,
 * {@link BodyConditions}' writers after each call). The owner, and a spectator of a running round
 * ({@link BodyHealthSpectators}), get the per-part tiers and the fractures, every other client the per-part tiers
 * alone (the drops of blood drawn at each bleeding part of another player). Packet
 * contract, first byte the format: {@link #FORMAT_PARTS_FULL} (owner and spectators) then a byte count {@code n} of parts, {@code n}
 * tier bytes in {@link BodyPart#ordinal()} order and a VarInt bit mask of fractured limbs (bit =
 * {@link BodyPart#ordinal()}); {@link #FORMAT_PARTS} (everyone else) then the same count and tier bytes. The retired
 * one-tier formats {@link #FORMAT_TIER} and {@link #FORMAT_FULL} are no longer written and still read as they were.
 * A format is added with a new byte, never changed. The timers, ages, credits, causes and debts are server-only.</p>
 *
 * 稳定 CCA 契约 {@code sparkdlc:body_condition}（NEVER_COPY）：拥有者在部位血量池之外的伤病状态。出血按部位计（所有者
 * 2026-12-01）：每个 {@link BodyPart} 有自己的等级（{@code 0..4}）、自己的出血计时（距该部位上次出血跳伤的刻数）、自己的时长
 * （距该部位最近一次出血伤口的刻数）、自己的归属（该部位出血致死时记在谁名下）、自己的起因（归属所来自的那一击的死因，因此
 * 因该出血而死时仍能分辨是刀伤还是枪伤），以及那一击在受害者因它而死时仍欠下的后果（{@link BleedOutDebt}，所有者
 * 2026-12-02）。此外还有骨折的肢体、持续疼痛的刻数与尚欠的定时疼痛刻数（{@value #TIMED_PAIN_KEY}，2026-12-04）。服务端
 * 权威；只由 {@link BodyConditionService} 与 {@link BodyConditions} 修改。NBT 使其在重新登录后保留（每个键只在非默认值时写出；
 * 出血部位写在 {@value #BLEEDING_PARTS_KEY} 下，是以 {@link BodyPart#id()} 为键的复合标签，起因写在 {@value #PART_CAUSE_KEY}
 * 下，早于它的存档里没有该键，读作“无”；旧的单一等级键 {@code BleedTier}、
 * {@code BleedingParts}、{@code BleedTimer}、{@code BleedAge} 与 {@code BleedCredit} 仍可读取，每个被标记的部位得到旧的等级、
 * 计时、时长与归属，但不再写出）。欠下的后果从不保存：它是运行中的代码针对在线玩家作出的判定（Wathe 自己扣下的惩罚、监听器的
 * 自定义惩罚），因此读档得到的部位有归属与起因，但不欠任何后果。Wathe 的 {@code ResetPlayer} 与真正落定的死亡会清空它，与
 * {@code sparkdlc:body_health} 一同进行。损毁的部位不存于此：部位血量池中为 0 的部位即为损毁。
 *
 * <p>同步，仅在客户端可见的内容变化时，且每批变化至多一次：写入方法只记下欠下的同步，由 {@link #flushSync()} 发出（伤口掷骰
 * 每名受害者一次，每名玩家的刻处理每刻一次，{@link BodyConditions} 的写入方法每次调用后一次）。拥有者与进行中对局的旁观者（{@link BodyHealthSpectators}）得到各部位等级与骨折，其他每个客户端只得到各部位等级（用于在其他玩家的每个出血
 * 部位绘制血滴）。数据包契约，首字节为格式：{@link #FORMAT_PARTS_FULL}（拥有者与旁观者）之后是一个字节的部位数 {@code n}、按
 * {@link BodyPart#ordinal()} 顺序的 {@code n} 个等级字节，以及骨折肢体的 VarInt 位掩码（位 = {@link BodyPart#ordinal()}）；
 * {@link #FORMAT_PARTS}（其他所有人）之后是同样的部位数与等级字节。已退役的单一等级格式 {@link #FORMAT_TIER} 与
 * {@link #FORMAT_FULL} 不再写出，仍按原样读取。新增格式使用新的字节值，已有格式永不改变。计时、时长、归属、起因与欠下的后果只在
 * 服务端。</p>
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
    /** The death reason of the hit the credit comes from, as a string. / 归属所来自的那一击的死因，以字符串保存。 */
    static final String PART_CAUSE_KEY = "Cause";
    static final String FRACTURES_KEY = "Fractures";
    static final String PAIN_KEY = "PainTicks";
    /**
     * Ticks of timed pain still owed ({@link BodyConditions#causePain}), absent in a save older than it and then read as
     * none. / 尚欠的定时疼痛刻数（{@link BodyConditions#causePain}）；早于它的存档里没有该键，读作“无”。
     */
    static final String TIMED_PAIN_KEY = "TimedPainTicks";
    /** Former one-tier keys, read only. / 旧的单一等级键，只读。 */
    static final String LEGACY_TIER_KEY = "BleedTier";
    static final String LEGACY_BLEEDING_KEY = "BleedingParts";
    static final String LEGACY_TIMER_KEY = "BleedTimer";
    static final String LEGACY_CREDIT_KEY = "BleedCredit";
    static final String LEGACY_AGE_KEY = "BleedAge";

    private static final BodyPart[] PARTS = BodyPart.values();
    private static final int ALL_PARTS = (1 << PARTS.length) - 1;
    /**
     * The parts that can fracture, arms, legs and feet ({@link BodyConditionRules#isLimb}); the feet's bits (7 and 8)
     * came with the feet, 2026-12-01, and ride in the same VarInt mask and NBT int.
     * 能骨折的部位：手臂、腿与脚（{@link BodyConditionRules#isLimb}）；脚的位（7 与 8）随双脚于 2026-12-01 加入，沿用同一个
     * VarInt 掩码与 NBT 整数。
     */
    private static final int LIMBS = limbMask();

    private final PlayerEntity player;
    /** Bleeding tier per part, by {@link BodyPart#ordinal()}. / 各部位的出血等级，下标为 {@link BodyPart#ordinal()}。 */
    private final int[] tiers = new int[PARTS.length];
    /** Server only: ticks since each part's last bleed tick. / 仅服务端：各部位距上次出血跳伤的刻数。 */
    private final int[] bleedTimers = new int[PARTS.length];
    /**
     * Server only: ticks since each part's last wound that bled (a positive bleed roll) or the last lowering of its
     * tier, for a bleeding that stops by itself ({@link BodyConditionRules#stopsBleeding}). / 仅服务端：各部位自最近一次
     * 造成出血的伤口（出血骰为正）或最近一次降级以来的刻数，用于会自行止住的出血。
     */
    private final int[] bleedAges = new int[PARTS.length];
    /** Server only: who is credited with a death by each part's bleeding. / 仅服务端：各部位出血致死时记在谁名下。 */
    private final @Nullable UUID[] credits = new UUID[PARTS.length];
    /**
     * Server only: the death reason of the hit each part's credit comes from, null when unknown (no bleeding, a save
     * older than the key). / 仅服务端：各部位的归属所来自的那一击的死因；未知时为 null（没有出血、早于该键的存档）。
     */
    private final @Nullable Identifier[] causes = new Identifier[PARTS.length];
    /**
     * Server only, never saved: what the hit each part's credit comes from still owes if the victim dies of that
     * part's bleeding, or null. / 仅服务端，从不保存：各部位的归属所来自的那一击在受害者因该部位出血而死时仍欠下的后果；没有则为
     * null。
     */
    private final @Nullable BleedOutDebt[] debts = new BleedOutDebt[PARTS.length];
    /** Bit {@link BodyPart#ordinal()} set for a fractured limb. / 骨折肢体对应的 {@link BodyPart#ordinal()} 位被置位。 */
    private int fractures;
    private int painTicks;
    /**
     * Server only, saved like {@link #painTicks} and never synced (the client sees pain through its mirror effect):
     * ticks of timed pain still owed by a hit that hurts without impairing a limb ({@link BodyConditions#causePain},
     * 夏目安安's Mischief pencil). Counted down by the per-player tick while the pool covers the player.
     * 仅服务端，与 {@link #painTicks} 一样保存、从不同步（客户端通过镜像效果看到疼痛）：由未使肢体受损的受击所欠下的定时疼痛
     * 刻数（{@link BodyConditions#causePain}，夏目安安的捣蛋鬼）。血量池覆盖该玩家时由逐玩家刻倒数。
     */
    private int timedPainTicks;
    /**
     * Server only, neither saved nor synced: ticks sprinted while sedated with a fractured leg since the last leg
     * strain ({@link BodyConditionPenalties}); kept across sprint bursts, cleared with the rest.
     * 仅服务端，不保存也不同步：自上次腿部劳损以来，在镇静且有骨折腿时疾跑的刻数（{@link BodyConditionPenalties}）；跨越多次
     * 疾跑累计，随其余状态一起清空。
     */
    private int sedatedSprintTicks;
    /**
     * Server only, neither saved nor synced: the same count for the feet, with a fractured foot, since the last foot
     * strain; counted apart from the legs' so each keeps its own interval.
     * 仅服务端，不保存也不同步：脚的同类计数，在有骨折的脚时计，自上次脚部劳损以来；与腿的计数分开，使两者各守自己的间隔。
     */
    private int sedatedFootSprintTicks;
    /**
     * Server only, neither saved nor synced: the server tick of the last arm strain roll, so one click that fires
     * several callbacks rolls once ({@link BodyConditionArmStrain}); -1 for none.
     * 仅服务端，不保存也不同步：上一次手臂劳损掷骰所在的服务端刻，使一次点击触发多个回调时只掷一次
     * （{@link BodyConditionArmStrain}）；-1 表示没有。
     */
    private long lastArmStrainRollTick = -1L;
    /**
     * Server only, neither saved nor synced: whether the {@code sedation} this player has is the infinite one its side
     * is given ({@link BodyConditions#isSedatedBySide}), so it is taken off when the side stops granting it or the pool
     * stops covering the player, and a sedation from anything else (an item, {@code /effect}) never is. Not cleared by
     * {@link #clear()}: {@link BodyConditionService} takes the effect off with the mirror effects.
     * 仅服务端，不保存也不同步：该玩家身上的 {@code sedation} 是否为其所属一方给予的无限镇静（{@link BodyConditions#isSedatedBySide}），
     * 以便在该方不再给予或血量池不再覆盖该玩家时移除它，而来自其他来源（物品、{@code /effect}）的镇静永远不会被移除。
     * {@link #clear()} 不清除它：{@link BodyConditionService} 会连同镜像效果一起移除该效果。
     */
    private boolean sideSedation;
    /**
     * Server only, neither saved nor synced: the sync owed since the last {@link #flushSync()}, {@link #SYNC_NONE},
     * {@link #SYNC_OWNER} or {@link #SYNC_ALL}. / 仅服务端，不保存也不同步：自上次 {@link #flushSync()} 以来欠下的同步。
     */
    private int owedSync = SYNC_NONE;
    private static final int SYNC_NONE = 0;
    private static final int SYNC_OWNER = 1;
    private static final int SYNC_ALL = 2;

    public BodyConditionComponent(PlayerEntity player) {
        this.player = player;
    }

    static int bit(BodyPart part) {
        return 1 << part.ordinal();
    }

    private static int limbMask() {
        int mask = 0;
        for (BodyPart part : PARTS) {
            if (BodyConditionRules.isLimb(part)) {
                mask |= bit(part);
            }
        }
        return mask;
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

    /** Server only: ticks of timed pain still owed. / 仅服务端：尚欠的定时疼痛刻数。 */
    public int timedPainTicks() {
        return timedPainTicks;
    }

    /**
     * Server only: who is credited with a death by {@code part}'s bleeding, or null. / 仅服务端：{@code part} 出血致死时记在
     * 谁名下；没有则为 null。
     */
    public @Nullable UUID credit(BodyPart part) {
        return credits[part.ordinal()];
    }

    /**
     * Server only: the death reason of the hit {@code part}'s credit comes from, or null when it is not known.
     * 仅服务端：{@code part} 的归属所来自的那一击的死因；未知时为 null。
     */
    public @Nullable Identifier cause(BodyPart part) {
        return causes[part.ordinal()];
    }

    /**
     * Server only: whether the hit {@code part}'s credit comes from still owes something if the victim dies of that
     * part's bleeding. / 仅服务端：{@code part} 的归属所来自的那一击，在受害者因该部位出血而死时是否仍欠下后果。
     */
    public boolean owesOnBleedOut(BodyPart part) {
        return debts[part.ordinal()] != null;
    }

    /** Server only, for this package: that debt, or null. / 仅服务端，供本包使用：该笔欠下的后果；没有则为 null。 */
    @Nullable BleedOutDebt debt(BodyPart part) {
        return debts[part.ordinal()];
    }

    /** Whether anything at all is set. / 是否有任何状态。 */
    public boolean isClear() {
        for (int i = 0; i < PARTS.length; i++) {
            if (tiers[i] != 0 || bleedTimers[i] != 0 || bleedAges[i] != 0 || credits[i] != null
                    || causes[i] != null || debts[i] != null) {
                return false;
            }
        }
        return fractures == 0 && painTicks == 0 && timedPainTicks == 0;
    }

    // ---- Server-side writers, for this package / 服务端写入，供本包使用 ----

    /**
     * Applies a bleed roll on {@code part}: its tier becomes {@link BodyConditionRules#tierAfter}, its age restarts and
     * its credit moves to {@code by} when {@code roll} is positive, and with the credit its cause ({@code cause}, the
     * death reason of that hit) and what that hit owes on a bleed-out ({@code debt}, null for nothing): the three
     * always belong to the same hit, so a later hit that worsens the part takes all three over, also when it owes
     * nothing. A part that starts bleeding starts its timer at 0.
     * Returns whether anything changed. A tier change owes a sync to everyone ({@link #flushSync()}).
     * 在 {@code part} 上应用一次出血骰：{@code roll} 为正时其等级变为 {@link BodyConditionRules#tierAfter}，时长重新计算，归属改为
     * {@code by}，起因（{@code cause}，那一击的死因）与那一击在流血致死时欠下的后果（{@code debt}，没有则为 null）随归属一同
     * 更换：三者始终属于同一击，因此之后让该部位加重的一击会把三者一并接手，即使它不欠任何后果。新开始出血的部位计时从 0 开始。
     * 返回是否有变化。等级变化时欠下一次给所有人的同步（{@link #flushSync()}）。
     */
    boolean applyBleedRoll(BodyPart part, int roll, @Nullable UUID by, @Nullable Identifier cause,
                           @Nullable BleedOutDebt debt) {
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
        causes[index] = cause;
        debts[index] = debt;
        bleedAges[index] = 0;
        if (tierChanged) {
            owe(SYNC_ALL);
        }
        return true;
    }

    /**
     * Lowers {@code part}'s tier to {@code tier} (clamped to {@code 0..4}); never raises it. A part still bleeding
     * keeps its timer, credit, cause and debt, and its age restarts at 0: the self-stop time of the new, lower tier
     * counts from the lowering, so one step of a medkit (tier t to t-1) on an old heavy bleeding does not stop it
     * outright at the next tick. A part brought to 0 loses timer, age, credit, cause and debt (a bleeding that was
     * stopped owes nothing). Owes a sync to everyone ({@link #flushSync()}). Returns whether it changed.
     * 把 {@code part} 的等级降到 {@code tier}（限制在 {@code 0..4}）；绝不提高。仍在出血的部位保留计时、归属、起因与欠下的后果，
     * 时长从 0 重新计：新的较低等级的自行止住时间从降级时起算，因此医疗包的一步（等级 t 到 t-1）作用于一处较久的大出血时，不会在
     * 下一刻直接止血。降到 0 的部位清空计时、时长、归属、起因与欠下的后果（已止住的出血不再欠任何后果）。欠下一次给所有人的同步
     * （{@link #flushSync()}）。返回是否有变化。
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
        } else {
            bleedAges[index] = 0;
        }
        owe(SYNC_ALL);
        return true;
    }

    /**
     * {@code part} stops bleeding (it stopped by itself or was destroyed): tier, timer, age, credit, cause and debt
     * cleared; owes a sync to everyone. Returns whether it bled. / {@code part} 停止出血（自行止住或已损毁）：清空等级、计时、
     * 时长、归属、起因与欠下的后果；欠下一次给所有人的同步。返回它是否曾在出血。
     */
    boolean stopBleeding(BodyPart part) {
        return lowerBleedingTier(part, 0);
    }

    /**
     * Every part stops bleeding; fractures and pain are kept. Owes one sync to everyone when any part bled. Returns
     * whether any part bled. / 所有部位停止出血；骨折与疼痛保留。有部位曾在出血时欠下一次给所有人的同步。返回是否有部位曾在出血。
     */
    boolean stopAllBleeding() {
        boolean any = false;
        for (int i = 0; i < PARTS.length; i++) {
            any |= tiers[i] != 0;
            tiers[i] = 0;
            forgetBleeding(i);
        }
        if (any) {
            owe(SYNC_ALL);
        }
        return any;
    }

    private void forgetBleeding(int index) {
        bleedTimers[index] = 0;
        bleedAges[index] = 0;
        credits[index] = null;
        causes[index] = null;
        debts[index] = null;
    }

    /**
     * Marks a limb fractured or healed; false when it is no limb or already so. Owes a sync to the owner.
     * 把肢体标为骨折或治愈；不是肢体或已是该状态时返回 false。欠下一次给拥有者的同步。
     */
    boolean setFractured(BodyPart part, boolean fractured) {
        if ((LIMBS & bit(part)) == 0 || isFractured(part) == fractured) {
            return false;
        }
        fractures = fractured ? fractures | bit(part) : fractures & ~bit(part);
        owe(SYNC_OWNER);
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

    /**
     * Owes at least {@code ticks} of timed pain from now: start or extend, never shorten. / 从此刻起至少欠下
     * {@code ticks} 刻定时疼痛：开始或延长，绝不缩短。
     */
    void extendTimedPain(int ticks) {
        timedPainTicks = Math.max(timedPainTicks, Math.max(0, ticks));
    }

    /**
     * Spends one tick of timed pain; returns whether there was one, i.e. whether timed pain counts this tick.
     * 消耗一刻定时疼痛；返回是否有可消耗的一刻，即本刻定时疼痛是否成立。
     */
    boolean spendTimedPainTick() {
        if (timedPainTicks <= 0) {
            return false;
        }
        timedPainTicks--;
        return true;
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

    /** One more sedated sprint tick with a fractured foot; returns the new count. / 再记一刻有骨折脚的镇静疾跑；返回新的计数。 */
    int advanceSedatedFootSprintTicks() {
        return ++sedatedFootSprintTicks;
    }

    void resetSedatedFootSprintTicks() {
        sedatedFootSprintTicks = 0;
    }

    boolean sideSedation() {
        return sideSedation;
    }

    void setSideSedation(boolean given) {
        sideSedation = given;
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
        timedPainTicks = 0;
        sedatedSprintTicks = 0;
        sedatedFootSprintTicks = 0;
        lastArmStrainRollTick = -1L;
        if (tierSeen) {
            owe(SYNC_ALL);
        } else if (ownerSeen) {
            owe(SYNC_OWNER);
        }
        flushSync();
    }

    private void owe(int sync) {
        owedSync = Math.max(owedSync, sync);
    }

    /**
     * Server only: sends the sync owed since the last call, once (to everyone when a tier changed, else to the owner
     * when only a fracture changed), and nothing when nothing is owed.
     * 仅服务端：把上次调用以来欠下的同步发出一次（有等级变化时给所有人，只有骨折变化时只给拥有者），没有欠下时什么都不发。
     */
    void flushSync() {
        int sync = owedSync;
        owedSync = SYNC_NONE;
        if (sync == SYNC_ALL) {
            syncAll();
        } else if (sync == SYNC_OWNER) {
            syncOwner();
        }
    }

    /** To everyone: a part's tier changed. / 同步给所有人：某个部位的等级变化了。 */
    private void syncAll() {
        if (player instanceof ServerPlayerEntity) {
            KEY.sync(player);
        }
    }

    /**
     * To the owner and the spectators alone: only what they see changed (the fractures).
     * 只同步给拥有者与旁观者：变化的只是他们可见的内容（骨折）。
     */
    private void syncOwner() {
        if (player instanceof ServerPlayerEntity) {
            KEY.sync(player, this, this::seesFractures);
        }
    }

    /**
     * Whether {@code recipient} is sent the fractures ({@link #FORMAT_PARTS_FULL}): the owner, and a spectator of a
     * running round ({@link BodyHealthSpectators}, owner 2026-12-03: spectators see living players' health).
     * {@code recipient} 是否收到骨折（{@link #FORMAT_PARTS_FULL}）：拥有者，以及进行中对局的旁观者（{@link BodyHealthSpectators}，
     * 所有者 2026-12-03：旁观者可查看存活玩家的血量）。
     */
    private boolean seesFractures(ServerPlayerEntity recipient) {
        return recipient == player || BodyHealthSpectators.receives(recipient);
    }

    @Override
    public void writeSyncPacket(RegistryByteBuf buf, ServerPlayerEntity recipient) {
        boolean owner = seesFractures(recipient);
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
                // Absent in a save older than the key, and then unknown. / 早于该键的存档里没有它，此时为未知。
                causes[index] = entry.contains(PART_CAUSE_KEY, NbtElement.STRING_TYPE)
                        ? Identifier.tryParse(entry.getString(PART_CAUSE_KEY)) : null;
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
        timedPainTicks = Math.max(0, tag.getInt(TIMED_PAIN_KEY));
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
            if (causes[index] != null) {
                entry.putString(PART_CAUSE_KEY, causes[index].toString());
            }
            bleeding.put(part.id(), entry);
        }
        if (!bleeding.isEmpty()) {
            tag.put(BLEEDING_PARTS_KEY, bleeding);
        }
        putIfSet(tag, FRACTURES_KEY, fractures);
        putIfSet(tag, PAIN_KEY, painTicks);
        putIfSet(tag, TIMED_PAIN_KEY, timedPainTicks);
    }

    private static void putIfSet(NbtCompound tag, String key, int value) {
        if (value != 0) {
            tag.putInt(key, value);
        }
    }
}
