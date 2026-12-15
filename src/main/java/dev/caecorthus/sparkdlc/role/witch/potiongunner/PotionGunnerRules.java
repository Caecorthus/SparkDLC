package dev.caecorthus.sparkdlc.role.witch.potiongunner;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.doctor4t.wathe.api.Role;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * Potion Gunner constants and side-safe predicates. Every tunable gameplay value lives here so items, entities,
 * effects, the client scope, and tests share one source.
 * 药炮手常量与两端安全的判定。所有可调玩法数值集中于此，物品、实体、效果、客户端瞄准镜与测试共用同一来源。
 */
public final class PotionGunnerRules {
    public static final Identifier ROLE_ID = SparkDLC.id("potion_gunner");
    /** Potion violet, kept apart from the Accomplice's 0x6B338A. / 药水紫，与共犯的 0x6B338A 区分。 */
    public static final int COLOR = 0xC618FC;

    /**
     * Anti-Tank Launcher item id, renamed from {@code potion_launcher} with no registry alias: old saved stacks drop
     * on load and the loadout sweep re-grants the launcher. The fire packet and replay ids keep their old names.
     * 反坦克炮筒物品 id，由 {@code potion_launcher} 改名且未注册别名：旧存档中的物品在加载时丢弃，由装备巡检重新发放。
     * 发射数据包与回放 id 保留旧名。
     */
    public static final Identifier LAUNCHER_ID = SparkDLC.id("anti_tank_launcher");
    public static final Identifier SHELL_ENTITY_ID = SparkDLC.id("potion_shell");
    /** Ordinary, non-forced TR shell kill. / 普通、非强制的 TR 炮弹击杀。 */
    public static final Identifier DEATH_REASON_ID = SparkDLC.id("potion_shell");
    /** Item-use replay record for one launcher shot. / 一次炮筒发射的物品使用回放记录。 */
    public static final Identifier FIRE_REPLAY_ID = SparkDLC.id("potion_launcher_fire");

    /** {@code SparkFactionApi.canAffectPlayer} action ids. / canAffectPlayer 影响行为 id。 */
    public static final Identifier BLAST_ACTION = SparkDLC.id("potion_shell_blast");

    public static final int SHELL_MAX_STACK = 8;
    /** Minimum gap between two shots, against double clicks. / 两次发射的最小间隔，防止连点。 */
    public static final int FIRE_COOLDOWN_TICKS = 20;

    /**
     * After a shot the barrel is locked for this long: the {@link #FIRE_COOLDOWN_TICKS} anti-double-click cooldown is
     * replaced by a full reload lock, during which no shell can be loaded. Owner rule: one TR shell costs 30 s.
     * 发射后炮筒封锁这么久：把 {@link #FIRE_COOLDOWN_TICKS} 的防连点冷却延长为完整的装填封锁，期间无法装入炮弹。
     * 所有者规则：一发 TR 弹需要 30 秒。
     */
    public static final int RELOAD_LOCK_TICKS = 30 * 20;

    /**
     * Shell ballistics; the client scope ticks are computed from the same values. The shell flies dead straight at a
     * constant {@link #MUZZLE_SPEED} for its first {@link #FLAT_RANGE_BLOCKS} blocks of travel (owner rule: no drop
     * within 50 blocks); only after that do {@link #GRAVITY} and {@link #DRAG} apply.
     * 炮弹弹道；客户端刻度由同一组数值算出。炮弹在飞行的前 {@link #FLAT_RANGE_BLOCKS} 格内以恒定的
     * {@link #MUZZLE_SPEED} 笔直飞行（所有者规则：50 格内无下坠）；此后才受 {@link #GRAVITY} 与 {@link #DRAG} 影响。
     */
    public static final float MUZZLE_SPEED = 2.5F;
    public static final double FLAT_RANGE_BLOCKS = 50.0;
    public static final double GRAVITY = 0.03;
    public static final double DRAG = 0.99;
    /** A shell that hits nothing bursts in mid-air after this many ticks. / 未命中的炮弹在这么多刻后空爆。 */
    public static final int SHELL_LIFETIME_TICKS = 100;

    /**
     * Gold paid per non-allied player caught in one blast of a GW-DK, GW-AC or GW-MR shell. A TR shell pays nothing,
     * neither for those it blows up (owner 2026-12-12, "TR 弹现在改成炸死的人将不会给经济") nor for those it leaves
     * alive (owner 2026-12-14, "TR 炸到人但没炸死也不给经济了").
     * GW-DK、GW-AC、GW-MR 弹每波及一名非己方玩家所得金币。TR 弹一分不给：被它炸死的人不给钱（所有者 2026-12-12，
     * “TR 弹现在改成炸死的人将不会给经济”），炸到但没炸死的人也不给（所有者 2026-12-14，“TR 炸到人但没炸死也不给经济了”）。
     */
    public static final int HIT_REWARD = 15;

    /**
     * A death whose weapon is the TR shell (the blast itself, or the bleed-out of a wound it left) pays whoever fired
     * it no direct kill reward: not Wathe's kill money, not the witch faction's same amount (owner 2026-12-14, "也去掉").
     * Registered as a {@code KillRewardExemption}; {@code weapon} is {@code DeathCause.weapon()}.
     * 死因武器为 TR 弹的死亡（爆炸本身，或它留下的伤口造成的流血致死）不给开炮者任何直接击杀奖励：既无 Wathe 的击杀奖金，也无魔女
     * 阵营的同额奖励（所有者 2026-12-14，“也去掉”）。注册为 {@code KillRewardExemption}；{@code weapon} 即
     * {@code DeathCause.weapon()}。
     */
    public static boolean killPaysNoReward(@Nullable Identifier weapon) {
        return DEATH_REASON_ID.equals(weapon);
    }

    public static final int SLOWNESS_II_AMPLIFIER = 1;
    /** GW-DK Blindness + Slowness II at the blast centre. / GW-DK 爆心处的失明与缓慢 II 时长。 */
    public static final int DK_MAX_TICKS = 140;
    /** GW-AC penalty as a fraction of each cooldown's nominal length at the centre. / GW-AC 爆心处按名义冷却计的惩罚比例。 */
    public static final double AC_FRACTION = 0.20;
    /**
     * GW-MR gold taken at the centre, never below a zero balance; what is taken goes to the gunner. 300 since owner
     * 2026-12-12 ("偷经济的能力大幅加强"), 150 (and destroyed, never paid) until then.
     * GW-MR 爆心处拿走的金币，余额不低于 0；拿走的钱归药炮手。自所有者 2026-12-12（“偷经济的能力大幅加强”）起为 300，
     * 此前为 150（且直接销毁，不归药炮手）。
     */
    public static final int MR_MAX_DEDUCTION = 300;
    /** TR fallback (Blindness, Slowness II, harmless burning) for a survivor. / TR 幸存者的失明、缓慢 II 与无伤燃烧时长。 */
    public static final int TR_FALLBACK_TICKS = 60;
    /**
     * Vanilla damage points one ray of a TR blast deals to the body part it strikes, where the body-health pool
     * covers the target ({@code GrenadeBlastRules.BODY_RAY_COUNT} rays inside the TR cube, ×10 body points).
     * 部位血量池覆盖目标时，TR 爆炸的一条射线对其击中部位造成的原版伤害点数（TR 立方体内共
     * {@code GrenadeBlastRules.BODY_RAY_COUNT} 条射线，部位伤害为其 10 倍）。
     */
    public static final float TR_RAY_DAMAGE = 5.0F;

    /**
     * Backblast: on every shot, the nearest player within this many blocks straight behind the launcher (line of sight,
     * any faction, never the gunner) takes one ordinary kill attempt — killed, or stopped by a shield.
     * 尾焰：每次发射时，炮筒正后方这么多格内、视线可达的最近一名玩家（不分阵营，不含药炮手本人）受到一次普通击杀判定——
     * 直接死亡，或被护盾挡下。
     */
    public static final double BACKBLAST_LENGTH = 4.0;
    /** Half-width of the backblast lane around its axis. / 尾焰判定通道相对轴线的半宽。 */
    public static final double BACKBLAST_HALF_WIDTH = 0.5;
    /**
     * Vanilla damage points the backblast deals to the body part its lane's axis strikes, through the armour over
     * it, where the body-health pool covers the victim (owner's damage sheet, 2026-11-30: {@code backblast} hit 20,
     * ×10 body points).
     * 部位血量池覆盖受害者时，尾焰经其上护甲对通道轴线所击中部位造成的原版伤害点数（所有者伤害表，2026-11-30：
     * {@code backblast} 命中 20，部位伤害为其 10 倍）。
     */
    public static final float BACKBLAST_DAMAGE = 20.0F;

    private PotionGunnerRules() {
    }

    /**
     * The single flat-flight rule shared by the shell entity and the client scope ticks: a tick moves straight, with no
     * gravity and no drag, when the distance from the launch point at the START of that tick is below
     * {@link #FLAT_RANGE_BLOCKS}. At 2.5 blocks/tick that is 20 straight moves (to exactly 50 blocks); the 21st tick
     * still moves with the launch velocity, then drag and gravity apply (vanilla move-then-update).
     * 炮弹实体与客户端刻度共用的唯一直飞规则：某一刻开始时与发射点的距离小于 {@link #FLAT_RANGE_BLOCKS}，则该刻直线飞行，
     * 不受重力与阻力影响。以每刻 2.5 格计即直飞 20 刻（恰至 50 格）；第 21 刻仍按发射速度
     * 移动，之后才施加阻力与重力（原版先移动后更新）。
     */
    public static boolean isFlatTick(double travelledBeforeTick) {
        return travelledBeforeTick < FLAT_RANGE_BLOCKS;
    }

    public static boolean isPotionGunner(@Nullable Role role) {
        return role != null && ROLE_ID.equals(role.identifier());
    }
}
