package dev.caecorthus.sparkdlc.health;

import dev.caecorthus.sparkdlc.SparkDLC;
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

import java.util.Arrays;
import java.util.Set;

/**
 * Stable CCA contract {@code sparkdlc:body_health} (NEVER_COPY): the health of each {@link BodyPart} of its owner,
 * {@code 0..maxHealth(part)}, every part full by default, and the owner's current maximum of each part,
 * {@code 1..}{@link BodyHealthRules#maxCeiling} (the base × {@link BodyHealthRules#MAX_SCALE}), every maximum at its
 * base by default (lowered by a treatment, raised by {@link #scaleMaxAndFill}); health is always kept within the
 * current maximum. Server-authoritative and synced to its owner, whose HUD draws it, and to the spectators of a
 * running round ({@link BodyHealthSpectators}), whose spectator HUD draws it; the client never predicts it and clamps
 * what it receives. NBT keeps the values across a mid-round relog: one PascalCase health key per part,
 * written whenever that health differs from the part's BASE maximum, and one {@code Max}-prefixed key per part,
 * written whenever that maximum differs from its base (below it, or above it after {@link #scaleMaxAndFill}). Both
 * missing keys mean the base, so a missing health key reads as the base maximum clamped to the current maximum, and
 * saves from before the maxima existed, which wrote the health only below the base, load unchanged. A server-only,
 * transient record of the last landing that left the pool lethal ({@link #lastLethalOverflow}) is neither saved nor
 * synced. Wathe's
 * {@code ResetPlayer} and a committed death restore every part and every maximum
 * ({@link #restoreAll}, {@link BodyHealthService}). Storage only: the arithmetic of a hit is {@link BodyDamageRules},
 * what deals damage and kills is {@link BodyDamageService}, and which part a hit lands on is answered by
 * {@code health.hitbox}. The values are kept whether or not {@link HealthModeComponent} is on.
 *
 * <p>Round base (2026-12-05, the team fight mode's {@code healthSet}): "the base" above is this player's base maximum
 * of the part, which is the part's own ({@link BodyPart#maxHealth()}) unless a game mode set another for the round
 * ({@link #setBaseMaxHealth}, {@code 1..}{@link BodyHealthRules#MAX_BASE}, above or below the part's own). A committed
 * death restores to it; {@code ResetPlayer} takes it back to the part's own first ({@link #clearBaseMaxHealth}). It is
 * saved under one {@code Base}-prefixed key per part, written only when it differs from the part's own, and it is not
 * sent: a client keeps whatever maximum it is told.</p>
 *
 * <p>Sync packet: one VarInt health per part, in {@link BodyPart} declaration order, then one VarInt current maximum
 * per part in the same order (the maxima were appended after the original seven healths; the two feet added later
 * made it nine of each, so a client and a server of different versions cannot read each other's packet). The client reads each maximum as it is sent (at least 1: the round base is not on the wire) and each health clamped to {@code 0..} that maximum.</p>
 *
 * 稳定 CCA 契约 {@code sparkdlc:body_health}（NEVER_COPY）：拥有者每个 {@link BodyPart} 的血量，范围
 * {@code 0..maxHealth(part)}，默认全部满血；以及拥有者每个部位的当前上限，范围 {@code 1..}{@link BodyHealthRules#maxCeiling}
 * （基础上限 × {@link BodyHealthRules#MAX_SCALE}），默认均为基础上限（治疗手段会降低它，{@link #scaleMaxAndFill} 会提高它）；
 * 血量始终保持在当前上限之内。服务端权威，同步给本人（由本人 HUD 绘制）以及进行中对局的旁观者（{@link BodyHealthSpectators}，由旁观者 HUD
 * 绘制）；客户端从不预测，并对收到的值限幅。
 * NBT 使数值在局中重新登录后保留：每个部位一个 PascalCase 血量键，只要该血量不等于部位的基础上限就写出；另有每个部位一个带
 * {@code Max} 前缀的键，只要该上限不等于基础上限就写出（低于它，或经 {@link #scaleMaxAndFill} 后高于它）。两种键缺失时都表示
 * 基础上限：缺失的血量键读作基础上限再限制到当前上限，引入上限之前的存档（同样只在低于基础上限时写出血量）照常读取。最近一次使
 * 血量池致死的落点记录（{@link #lastLethalOverflow}）仅存在于服务端且是临时的，既不保存也不同步。Wathe 的
 * {@code ResetPlayer}
 * 与已生效的死亡会恢复全部部位与全部上限（{@link #restoreAll}，{@link BodyHealthService}）。这里只负责存储：一次受击的算术在
 * {@link BodyDamageRules}，造成伤害与击杀的是 {@link BodyDamageService}，命中落在哪个部位由 {@code health.hitbox} 回答。无论
 * {@link HealthModeComponent} 是否开启都保留数值。
 *
 * <p>对局基础上限（2026-12-05，团队战模式的 {@code healthSet}）：上文的“基础上限”指该玩家该部位的基础上限，即部位自身的数值
 * （{@link BodyPart#maxHealth()}），除非某个游戏模式为本局另行设定（{@link #setBaseMaxHealth}，
 * {@code 1..}{@link BodyHealthRules#MAX_BASE}，可高于或低于部位自身的数值）。已生效的死亡恢复到它；{@code ResetPlayer} 会先把它
 * 还原为部位自身的数值（{@link #clearBaseMaxHealth}）。它以每个部位一个带 {@code Base} 前缀的键保存，仅在不同于部位自身数值时写出；
 * 它不上线路：客户端按收到的上限为准。</p>
 *
 * <p>同步包：按 {@link BodyPart} 的声明顺序，每个部位一个 VarInt 血量，随后按同一顺序每个部位一个 VarInt 当前上限（上限追加在
 * 原有的七个血量之后；后来加入的双脚使两者各为九个，因此不同版本的客户端与服务端无法读取对方的数据包）。客户端按收到的值读取每个上限（至少为 1：对局基础上限不上线路），把每个血量限制在 {@code 0..}该上限。</p>
 */
public final class BodyHealthComponent implements AutoSyncedComponent {
    public static final ComponentKey<BodyHealthComponent> KEY = ComponentRegistry.getOrCreate(
            SparkDLC.id("body_health"), BodyHealthComponent.class);
    static final String HEAD_KEY = "Head";
    static final String CHEST_KEY = "Chest";
    static final String ABDOMEN_KEY = "Abdomen";
    static final String LEFT_ARM_KEY = "LeftArm";
    static final String RIGHT_ARM_KEY = "RightArm";
    static final String LEFT_LEG_KEY = "LeftLeg";
    static final String RIGHT_LEG_KEY = "RightLeg";
    static final String LEFT_FOOT_KEY = "LeftFoot";
    static final String RIGHT_FOOT_KEY = "RightFoot";
    /**
     * Prefix of the saved key of a part's current maximum ({@code MaxHead}, {@code MaxLeftArm}, …); saved data.
     * 部位当前上限存档键的前缀（{@code MaxHead}、{@code MaxLeftArm} 等）；属于存档数据。
     */
    static final String MAX_KEY_PREFIX = "Max";
    static final String BASE_KEY_PREFIX = "Base";

    private static final BodyPart[] PARTS = BodyPart.values();
    /** No armour anywhere; never written. / 全身无护甲；从不写入。 */
    private static final float[] UNARMORED = unarmored();

    private final PlayerEntity player;
    /** Indexed by {@link BodyPart#ordinal()}. / 以 {@link BodyPart#ordinal()} 为下标。 */
    private final int[] health = BodyHealthRules.baseMax();
    /**
     * This player's current maximum of each part, {@code 1..}{@link BodyHealthRules#maxCeiling}; indexed by
     * {@link BodyPart#ordinal()}.
     * 该玩家每个部位的当前上限，{@code 1..}{@link BodyHealthRules#maxCeiling}；以 {@link BodyPart#ordinal()} 为下标。
     */
    private final int[] max = BodyHealthRules.baseMax();
    /**
     * This player's base maximum of each part: the part's own unless a game mode set another for the round
     * ({@link #setBaseMaxHealth}); indexed by {@link BodyPart#ordinal()}. Server-side knowledge, not synced.
     * 该玩家每个部位的基础上限：除非某个游戏模式为本局另行设定（{@link #setBaseMaxHealth}），否则即部位自身的数值；以
     * {@link BodyPart#ordinal()} 为下标。仅服务端掌握，不同步。
     */
    private final int[] base = BodyHealthRules.baseMax();
    /**
     * Server only, transient: what the last write by a hit did past zero on a vital part when it left the pool
     * lethal, else null ({@link #lastLethalOverflow}). Never saved, never synced.
     * 仅服务端、临时：最近一次受击写入使血量池致死时在要害部位上越过零点的部分，否则为 null（{@link #lastLethalOverflow}）。
     * 从不保存，也从不同步。
     */
    private @Nullable LethalOverflow lethalOverflow;

    public BodyHealthComponent(PlayerEntity player) {
        this.player = player;
    }

    public int health(BodyPart part) {
        return health[part.ordinal()];
    }

    /**
     * This player's current maximum of {@code part}, {@code 1..}{@link BodyHealthRules#maxCeiling}: the base unless
     * lowered ({@link #setMaxHealth}) or scaled ({@link #scaleMaxAndFill}). What "full" means for this player's part.
     * 该玩家 {@code part} 的当前上限，{@code 1..}{@link BodyHealthRules#maxCeiling}：除非被降低（{@link #setMaxHealth}）或缩放
     * （{@link #scaleMaxAndFill}），否则即基础上限。即该玩家该部位“满血”的含义。
     */
    public int maxHealth(BodyPart part) {
        return max[part.ordinal()];
    }

    /**
     * This player's base maximum of {@code part}: what {@link #restoreAll} and {@link #restoreMaxHealth} restore to,
     * what {@link #scaleMaxAndFill} scales, and, times {@link BodyHealthRules#MAX_SCALE}, the ceiling of
     * {@link #setMaxHealth}. Server only (a client always answers the part's own).
     * 该玩家 {@code part} 的基础上限：{@link #restoreAll} 与 {@link #restoreMaxHealth} 恢复到的数值，{@link #scaleMaxAndFill}
     * 缩放的数值，乘以 {@link BodyHealthRules#MAX_SCALE} 后也是 {@link #setMaxHealth} 的上界。仅服务端有效（客户端始终回答部位
     * 自身的数值）。
     */
    public int baseMaxHealth(BodyPart part) {
        return base[part.ordinal()];
    }

    /**
     * Server only: sets this player's base maximum of every part for the round ({@code values} indexed by
     * {@link BodyPart#ordinal()}, each clamped by {@link BodyHealthRules#clampBase}) and makes every part whole at it.
     * For a game mode, called after {@code ResetPlayer} at round start; {@link #clearBaseMaxHealth} undoes it.
     * 仅服务端：设定该玩家本局每个部位的基础上限（{@code values} 以 {@link BodyPart#ordinal()} 为下标，各自经
     * {@link BodyHealthRules#clampBase} 限幅），并让每个部位按它回满。供游戏模式在开局的 {@code ResetPlayer} 之后调用；
     * {@link #clearBaseMaxHealth} 将其撤销。
     */
    public void setBaseMaxHealth(int[] values) {
        if (values.length != PARTS.length) {
            throw new IllegalArgumentException("one base maximum per body part: " + values.length);
        }
        for (BodyPart part : PARTS) {
            base[part.ordinal()] = BodyHealthRules.clampBase(values[part.ordinal()]);
        }
        restoreAll();
    }

    /**
     * Server only: every base maximum back to the part's own, then {@link #restoreAll}. What {@code ResetPlayer} does
     * ({@link BodyHealthService}).
     * 仅服务端：所有基础上限还原为部位自身的数值，然后 {@link #restoreAll}。即 {@code ResetPlayer} 所做的
     * （{@link BodyHealthService}）。
     */
    public void clearBaseMaxHealth() {
        for (BodyPart part : PARTS) {
            base[part.ordinal()] = part.maxHealth();
        }
        restoreAll();
    }

    /**
     * Every part's current maximum, indexed by {@link BodyPart#ordinal()}; a copy. What the pure rules take as
     * {@code max} ({@link BodyDamageRules}).
     * 每个部位的当前上限，以 {@link BodyPart#ordinal()} 为下标；返回副本。即纯规则接收的 {@code max}（{@link BodyDamageRules}）。
     */
    public int[] maxSnapshot() {
        return max.clone();
    }

    /** Sum of every part's current health, {@code 0..}{@link #totalMaxHealth()}. / 所有部位当前血量之和。 */
    public int totalHealth() {
        return BodyHealthRules.total(health);
    }

    /**
     * Sum of every part's current maximum, {@code 9..}{@link BodyHealthRules#TOTAL_MAX}{@code  × MAX_SCALE}: this
     * player's whole pool. / 所有部位当前上限之和，{@code 9..}{@link BodyHealthRules#TOTAL_MAX}{@code  × MAX_SCALE}：该玩家的
     * 整个血量池。
     */
    public int totalMaxHealth() {
        return BodyHealthRules.total(max);
    }

    /**
     * Server only: sets one part (clamped to {@code 0..maxHealth(part)}) and syncs a change.
     * 仅服务端：设置一个部位的血量（限制在 {@code 0..maxHealth(part)} 内），有变化时同步。
     */
    public void setHealth(BodyPart part, int value) {
        int next = BodyHealthRules.clampTo(max[part.ordinal()], value);
        if (next != health[part.ordinal()]) {
            health[part.ordinal()] = next;
            sync();
        }
    }

    /**
     * Server only: adds up to {@code points} to {@code part}, never past its current maximum, and returns the points
     * actually added (0 for a non-positive heal or a full part), with a sync when that is more than 0. It does not
     * refuse a destroyed part (health 0): whether such a part may be healed is the caller's decision.
     * 仅服务端：给 {@code part} 最多增加 {@code points} 点血量，不超过其当前上限，返回实际增加的点数（治疗量非正或部位已满时
     * 为 0），大于 0 时同步。它不会拒绝已打废（血量为 0）的部位：这类部位能否治疗由调用方决定。
     */
    public int heal(BodyPart part, int points) {
        int index = part.ordinal();
        int added = BodyHealthRules.healed(health[index], max[index], points);
        if (added > 0) {
            health[index] += added;
            sync();
        }
        return added;
    }

    /**
     * Server only: {@link #heal} of {@code points[part.ordinal()]} on every part at once, with one sync if anything was
     * added (a heal of several parts, such as a pulse of Regeneration, is one packet, not one per part). Returns the
     * points added in all.
     * 仅服务端：一次性对每个部位执行 {@code points[part.ordinal()]} 点的 {@link #heal}，有任何增加时只同步一次（多个部位的治疗，例如
     * 生命恢复的一次脉冲，只发一个数据包，而非每个部位一个）。返回总共增加的点数。
     */
    public int healEach(int[] points) {
        if (points.length != PARTS.length) {
            throw new IllegalArgumentException("one amount per body part: " + points.length);
        }
        int addedInAll = 0;
        for (BodyPart part : PARTS) {
            int index = part.ordinal();
            int added = BodyHealthRules.healed(health[index], max[index], points[index]);
            health[index] += added;
            addedInAll += added;
        }
        if (addedInAll > 0) {
            sync();
        }
        return addedInAll;
    }

    /**
     * Server only: sets this player's maximum of {@code part} to {@code max} clamped to {@code 1..}its base maximum
     * ({@link #baseMaxHealth}) × {@link BodyHealthRules#MAX_SCALE} ({@link BodyHealthRules#maxCeiling(int)}); the
     * part's health is clamped down to it (never raised). One sync if anything changed.
     * 仅服务端：把该玩家 {@code part} 的上限设为限制在 {@code 1..}其基础上限（{@link #baseMaxHealth}）×
     * {@link BodyHealthRules#MAX_SCALE}（{@link BodyHealthRules#maxCeiling(int)}）内的 {@code max}；该部位血量随之向下限幅
     * （从不提高）。有变化时只同步一次。
     */
    public void setMaxHealth(BodyPart part, int max) {
        int index = part.ordinal();
        int next = Math.clamp(max, 1, BodyHealthRules.maxCeiling(base[index]));
        boolean changed = next != this.max[index];
        this.max[index] = next;
        if (health[index] > next) {
            health[index] = next;
            changed = true;
        }
        if (changed) {
            sync();
        }
    }

    /**
     * Server only: every maximum lowered below its base (a field surgery) back to its base; a maximum raised above
     * the base ({@link #scaleMaxAndFill}) is kept, since what this undoes is a lowering (the Regen Injector). Health is
     * not changed. One sync if anything changed. {@link #restoreAll} brings every maximum back to its base.
     * 仅服务端：所有被降到基础上限以下的上限（临时手术）恢复为基础上限；高于基础上限的上限（{@link #scaleMaxAndFill}）保留，因为
     * 这里撤销的是降低（再生注射器）。血量不变。有变化时只同步一次。{@link #restoreAll} 会把所有上限恢复为基础上限。
     */
    public void restoreMaxHealth() {
        boolean changed = false;
        for (BodyPart part : PARTS) {
            if (max[part.ordinal()] < base[part.ordinal()]) {
                max[part.ordinal()] = base[part.ordinal()];
                changed = true;
            }
        }
        if (changed) {
            sync();
        }
    }

    /**
     * Server only: every maximum back to its base and every part back to that maximum, with one sync if anything
     * changed. What {@code ResetPlayer} and a committed death do ({@link BodyHealthService}).
     * 仅服务端：所有上限恢复为基础上限、所有部位恢复到该上限，有变化时只同步一次。即 {@code ResetPlayer} 与已生效的死亡所做的
     * （{@link BodyHealthService}）。
     */
    public void restoreAll() {
        boolean changed = false;
        for (BodyPart part : PARTS) {
            int index = part.ordinal();
            if (max[index] != base[index] || health[index] != base[index]) {
                max[index] = base[index];
                health[index] = base[index];
                changed = true;
            }
        }
        if (changed) {
            sync();
        }
    }

    /**
     * Server only: every part's maximum set to its base ({@link #baseMaxHealth}) scaled by {@code factor}, rounded
     * half up ({@link BodyHealthRules#scaledMax}: {@code 35 × 1.5 → 53}, within {@code 1..}{@link BodyHealthRules#maxCeiling}),
     * and every part filled to that maximum, with one sync. {@code factor} 1 is {@link #restoreAll}. For a feature that
     * gives a player a larger (or smaller) pool for a while; {@link #restoreAll} ends it. {@code factor} must be a
     * finite positive number.
     * 仅服务端：每个部位的上限设为其基础上限（{@link #baseMaxHealth}）乘以 {@code factor} 并四舍五入（{@link BodyHealthRules#scaledMax}：
     * {@code 35 × 1.5 → 53}，限制在 {@code 1..}{@link BodyHealthRules#maxCeiling} 之内），并把每个部位回满到该上限，只同步一次。
     * {@code factor} 为 1 即 {@link #restoreAll}。供在一段时间内给予玩家更大（或更小）血量池的功能使用；以 {@link #restoreAll}
     * 结束。{@code factor} 必须是有限正数。
     */
    public void scaleMaxAndFill(double factor) {
        int[] scaled = new int[PARTS.length];
        for (BodyPart part : PARTS) {
            scaled[part.ordinal()] = BodyHealthRules.scaledMax(base[part.ordinal()], factor);
        }
        boolean changed = false;
        for (BodyPart part : PARTS) {
            int index = part.ordinal();
            if (max[index] != scaled[index] || health[index] != scaled[index]) {
                max[index] = scaled[index];
                health[index] = scaled[index];
                changed = true;
            }
        }
        if (changed) {
            sync();
        }
    }

    /**
     * Server only: what the last hit written to this pool did past zero on a vital part, when it left the pool lethal
     * ({@link LethalOverflow}: the part and the points of that hit beyond its health); null when the last hit left the
     * pool alive, or once that hit's kill is over. Set by every damaging write ({@link #damage}, {@link #damageEach},
     * {@link #damageContained}) and cleared by the next one; the landing ({@code BodyDamageService.land}) clears it again
     * when the kill that follows a lethal hit has run (for a kill made later, when {@code runWithDeferredKills} settles
     * it), so it is read inside that kill: a death-saver's {@code KillPlayer.BEFORE} listener. Transient: never saved,
     * never synced.
     * 仅服务端：最近一次写入该血量池的受击使其致死时，在要害部位上越过零点的部分（{@link LethalOverflow}：部位，以及这一击超出
     * 其血量的点数）；最近一次受击未致死，或那一击之后的击杀已经结束时为 null。每次造成伤害的写入（{@link #damage}、
     * {@link #damageEach}、{@link #damageContained}）都会设置它，下一次写入会清除它；落点（{@code BodyDamageService.land}）在致死
     * 受击之后的击杀执行完毕时（稍后发起的击杀则在 {@code runWithDeferredKills} 结算时）再清除一次，因此应在该击杀之内读取：即
     * 救死机制的 {@code KillPlayer.BEFORE} 监听器。临时：从不保存，也从不同步。
     */
    public @Nullable LethalOverflow lastLethalOverflow() {
        return lethalOverflow;
    }

    /**
     * Server only, for the landing: forgets {@link #lastLethalOverflow} once the kill that follows its hit is over.
     * 仅服务端，供落点使用：受击之后的击杀结束时忘掉 {@link #lastLethalOverflow}。
     */
    void forgetLethalOverflow() {
        lethalOverflow = null;
    }

    /**
     * Every part's health right now, indexed by {@link BodyPart#ordinal()}; a copy. What a hit is rolled back to
     * when its kill is taken back ({@link BodyDamageService#land}).
     * 此刻每个部位的血量，以 {@link BodyPart#ordinal()} 为下标；返回副本。击杀被取消时，受击即回滚到这个状态
     * （{@link BodyDamageService#land}）。
     */
    public int[] snapshot() {
        return health.clone();
    }

    /**
     * Server only: every part set to {@code values} (indexed by {@link BodyPart#ordinal()}, each clamped to
     * {@code 0..maxHealth(part)}), with one sync if anything changed. The maxima are not touched.
     * 仅服务端：把每个部位设为 {@code values} 中的值（以 {@link BodyPart#ordinal()} 为下标，各自限制在
     * {@code 0..maxHealth(part)} 内），有变化时只同步一次。不改动上限。
     */
    public void restore(int[] values) {
        boolean changed = false;
        for (BodyPart part : PARTS) {
            int next = BodyHealthRules.clampTo(max[part.ordinal()], values[part.ordinal()]);
            if (next != health[part.ordinal()]) {
                health[part.ordinal()] = next;
                changed = true;
            }
        }
        if (changed) {
            sync();
        }
    }

    /** Whether a vital part is at zero ({@link BodyDamageRules#isLethal}). / 是否有要害部位归零（{@link BodyDamageRules#isLethal}）。 */
    public boolean isLethal() {
        return BodyDamageRules.isLethal(health);
    }

    /**
     * Deals {@code damage} to {@code targets} by {@link BodyDamageRules#apply(int[], int[], Set, int, float[])} with
     * no armour, shared by this player's current maxima, with one sync, and returns whether the pool is lethal
     * afterwards ({@link BodyDamageRules#isLethal}), which it also is when it already was. Storage only: killing is
     * {@link BodyDamageService}'s part.
     * 按 {@link BodyDamageRules#apply(int[], int[], Set, int, float[])}（无护甲，按该玩家的当前上限分摊）对 {@code targets} 造成 {@code damage} 点伤害，只同步一次，并返回之后血量池是否处于
     * 致死状态（{@link BodyDamageRules#isLethal}）；此前已是致死状态时同样返回 true。仅负责存储：击杀由
     * {@link BodyDamageService} 负责。
     */
    public boolean damage(Set<BodyPart> targets, int damage) {
        return damage(targets, damage, UNARMORED);
    }

    /**
     * {@link #damage(Set, int)} through armour: each target's share is multiplied by its {@code passThrough} factor
     * (indexed by {@link BodyPart#ordinal()}, 1 = no armour) before the part absorbs it
     * ({@link BodyDamageRules#apply(int[], int[], Set, int, float[])}, shared and overflowing by this player's current
     * maxima). Storage only: which piece gives which factor, and its wear, are {@link BodyDamageService}'s part.
     * 带护甲的 {@link #damage(Set, int)}：每个目标部位的份额先乘以其 {@code passThrough} 穿透系数（以
     * {@link BodyPart#ordinal()} 为下标，1 表示无护甲）再由该部位吸收（{@link BodyDamageRules#apply(int[], int[], Set, int, float[])}，
     * 按该玩家的当前上限分摊与溢出）。
     * 仅负责存储：哪件穿戴物给出哪个系数、以及它的损耗，由 {@link BodyDamageService} 负责。
     */
    public boolean damage(Set<BodyPart> targets, int damage, float[] passThrough) {
        int[] before = health.clone();
        int[] landed = new int[PARTS.length];
        if (BodyDamageRules.apply(health, max, targets, damage, passThrough, landed) > 0) {
            sync();
        }
        return recordLethal(before, landed);
    }

    /**
     * A hit that lands its own amount on each part ({@link BodyDamageRules#applyEach(int[], int[], int[], float[])},
     * overflowing by this player's current maxima;
     * {@code damage} and {@code passThrough} indexed by {@link BodyPart#ordinal()}), with one sync; returns whether
     * the pool is lethal afterwards. Storage only, like {@link #damage(Set, int, float[])}.
     * 每个部位各自承受一个数值的一击（{@link BodyDamageRules#applyEach(int[], int[], int[], float[])}，按该玩家的当前上限溢出；
     * {@code damage} 与
     * {@code passThrough} 以 {@link BodyPart#ordinal()} 为下标），只同步一次；返回之后血量池是否处于致死状态。与
     * {@link #damage(Set, int, float[])} 一样仅负责存储。
     */
    public boolean damageEach(int[] damage, float[] passThrough) {
        int[] before = health.clone();
        int[] landed = new int[PARTS.length];
        if (BodyDamageRules.applyEach(health, max, damage, passThrough, landed) > 0) {
            sync();
        }
        return recordLethal(before, landed);
    }

    /**
     * Contained damage ({@link BodyDamageRules#applyContained}: each part its own points, down to zero, nothing
     * overflows, no armour; {@code damage} indexed by {@link BodyPart#ordinal()}), with one sync; returns whether the
     * pool is lethal afterwards. Storage only, like {@link #damage(Set, int)}.
     * 受限伤害（{@link BodyDamageRules#applyContained}：每个部位各扣自己的点数、扣到零为止、不溢出、不计护甲；{@code damage}
     * 以 {@link BodyPart#ordinal()} 为下标），只同步一次；返回之后血量池是否处于致死状态。与 {@link #damage(Set, int)} 一样仅负责存储。
     */
    public boolean damageContained(int[] damage) {
        int[] before = health.clone();
        if (BodyDamageRules.applyContained(health, damage) > 0) {
            sync();
        }
        // Contained: what struck a part that still had health is its own amount; a part at zero takes nothing.
        // 受限写入：打在仍有血量的部位上的就是它自己的数值；已归零的部位不承受任何伤害。
        int[] landed = new int[PARTS.length];
        for (BodyPart part : PARTS) {
            int index = part.ordinal();
            landed[index] = before[index] > 0 ? Math.max(0, damage[index]) : 0;
        }
        return recordLethal(before, landed);
    }

    /**
     * Records {@link #lastLethalOverflow} for the write that took the pool from {@code before} to now, and returns
     * whether the pool is lethal ({@link BodyDamageRules#isLethal}), which it also is when it already was.
     * 为把血量池从 {@code before} 变为当前状态的这次写入记录 {@link #lastLethalOverflow}，并返回血量池是否处于致死状态
     * （{@link BodyDamageRules#isLethal}）；此前已是致死状态时同样为 true。
     */
    private boolean recordLethal(int[] before, int[] landed) {
        lethalOverflow = BodyDamageRules.lethalOverflow(before, health, landed);
        return lethalOverflow != null;
    }

    /**
     * The share of {@code damage} each target that still has health would take right now, before armour, weighted by
     * this player's current maxima ({@link BodyDamageRules#targetShares(int[], int[], Set, int)}); changes nothing.
     * 此刻每个仍有血量的目标部位将分到的 {@code damage} 份额，尚未计护甲，按该玩家的当前上限加权
     * （{@link BodyDamageRules#targetShares(int[], int[], Set, int)}）；不做任何修改。
     */
    public int[] targetShares(Set<BodyPart> targets, int damage) {
        return BodyDamageRules.targetShares(health, max, targets, damage);
    }

    private static float[] unarmored() {
        float[] factors = new float[PARTS.length];
        Arrays.fill(factors, 1.0F);
        return factors;
    }

    private void sync() {
        if (player instanceof ServerPlayerEntity) {
            KEY.sync(player);
        }
    }

    @Override
    public boolean shouldSyncWith(ServerPlayerEntity recipient) {
        // The owner, and a settled spectator of a running round (BodyHealthSpectators, owner 2026-12-03).
        // 拥有者，以及已确认的进行中对局旁观者（BodyHealthSpectators，所有者 2026-12-03）。
        return recipient == player || BodyHealthSpectators.receives(recipient);
    }

    @Override
    public void writeSyncPacket(RegistryByteBuf buf, ServerPlayerEntity recipient) {
        for (BodyPart part : PARTS) {
            buf.writeVarInt(health[part.ordinal()]);
        }
        for (BodyPart part : PARTS) {
            buf.writeVarInt(max[part.ordinal()]);
        }
    }

    @Override
    public void applySyncPacket(RegistryByteBuf buf) {
        int[] received = new int[PARTS.length];
        for (BodyPart part : PARTS) {
            received[part.ordinal()] = buf.readVarInt();
        }
        for (BodyPart part : PARTS) {
            int index = part.ordinal();
            // Not clamped to the part's own maximum: a game mode's round base may be above it, and only the server
            // knows it. / 不按部位自身的上限限幅：游戏模式的对局基础上限可以更高，且只有服务端知道。
            max[index] = Math.max(1, buf.readVarInt());
            health[index] = BodyHealthRules.clampTo(max[index], received[index]);
        }
    }

    @Override
    public void readFromNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        for (BodyPart part : PARTS) {
            int index = part.ordinal();
            // A missing base key is the part's own maximum, as in every save from before the round base existed.
            // 缺失的基础上限键表示部位自身的上限，与引入对局基础上限之前的所有存档一致。
            String baseKey = nbtBaseKey(part);
            base[index] = tag.contains(baseKey, NbtElement.NUMBER_TYPE)
                    ? BodyHealthRules.clampBase(tag.getInt(baseKey))
                    : part.maxHealth();
            String maxKey = nbtMaxKey(part);
            // A saved maximum may be above its base (scaleMaxAndFill), never above the base's ceiling.
            // 存档的上限可以高于其基础上限（scaleMaxAndFill），但不会超过该基础上限对应的最高值。
            max[index] = Math.clamp(tag.contains(maxKey, NbtElement.NUMBER_TYPE) ? tag.getInt(maxKey)
                    : part.maxHealth(), 1, BodyHealthRules.maxCeiling(base[index]));
            // A missing health key is the BASE maximum (see writeToNbt), clamped like any saved health.
            // 缺失的血量键表示基础上限（见 writeToNbt），与其他存档血量一样限幅。
            String key = nbtKey(part);
            int saved = tag.contains(key, NbtElement.NUMBER_TYPE) ? tag.getInt(key) : part.maxHealth();
            health[index] = BodyHealthRules.clampTo(max[index], saved);
        }
    }

    @Override
    public void writeToNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        for (BodyPart part : PARTS) {
            int index = part.ordinal();
            // Both keys are written whenever their value differs from the part's BASE maximum (a raised maximum and a
            // health above the base included), so a missing key always means the base, as in saves from before the
            // maxima existed. 两种键只要其值不等于部位基础上限就写出（包括提高后的上限与高于基础上限的血量），因此缺失的键
            // 始终表示基础上限，与引入上限之前的存档一致。
            if (health[index] != part.maxHealth()) {
                tag.putInt(nbtKey(part), health[index]);
            }
            if (max[index] != part.maxHealth()) {
                tag.putInt(nbtMaxKey(part), max[index]);
            }
            if (base[index] != part.maxHealth()) {
                tag.putInt(nbtBaseKey(part), base[index]);
            }
        }
    }

    /** The saved key of a part; these are saved data and must not change. / 部位的存档键；属于存档数据，不可更改。 */
    static String nbtKey(BodyPart part) {
        return switch (part) {
            case HEAD -> HEAD_KEY;
            case CHEST -> CHEST_KEY;
            case ABDOMEN -> ABDOMEN_KEY;
            case LEFT_ARM -> LEFT_ARM_KEY;
            case RIGHT_ARM -> RIGHT_ARM_KEY;
            case LEFT_LEG -> LEFT_LEG_KEY;
            case RIGHT_LEG -> RIGHT_LEG_KEY;
            case LEFT_FOOT -> LEFT_FOOT_KEY;
            case RIGHT_FOOT -> RIGHT_FOOT_KEY;
        };
    }

    /**
     * The saved key of a part's current maximum, {@link #MAX_KEY_PREFIX} + {@link #nbtKey}; saved data, must not change.
     * 部位当前上限的存档键，{@link #MAX_KEY_PREFIX} + {@link #nbtKey}；属于存档数据，不可更改。
     */
    static String nbtMaxKey(BodyPart part) {
        return MAX_KEY_PREFIX + nbtKey(part);
    }

    /** The saved key of a part's round base maximum. / 部位对局基础上限的存档键。 */
    static String nbtBaseKey(BodyPart part) {
        return BASE_KEY_PREFIX + nbtKey(part);
    }
}
