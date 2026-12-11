package dev.caecorthus.sparkdlc.item.apprenticewand;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.util.Identifier;

/**
 * Pure rules of the Apprentice Wand's spells on the server: action ids, the hit margin, the gust cone and its push
 * speed, the field volume and the regeneration beat. No world access, so every rule is testable alone. Adapted from
 * StarRailExpress's {@code MagicApprenticeRoleData} (GPL-3.0-only, see THIRD_PARTY_NOTICES.md).
 * 见习法杖法术在服务端的纯规则：行为 id、命中余量、气流扇形与击退速度、领域体积与魔力回复节拍。不访问世界，因此每条规则都可
 * 单独测试。改编自 StarRailExpress 的 {@code MagicApprenticeRoleData}（GPL-3.0-only，见 THIRD_PARTY_NOTICES.md）。
 */
public final class ApprenticeWandSpellRules {
    /** Player-box margin of the three ray spells (a ball is a little fatter than a bullet). / 三种射线法术的玩家箱体余量。 */
    public static final double HIT_MARGIN = 0.25D;
    /** Wathe poison source of the Poison spell, also its replay key part. / 毒术的 Wathe 中毒来源，也是回放键的一部分。 */
    public static final Identifier POISON_SOURCE = SparkDLC.id("apprentice_poison");
    /** Upward speed of the gust push. / 气流击退的上抛速度。 */
    public static final double GUST_LIFT = 0.35D;
    /** Vanilla clamps a velocity packet axis to 3.9 blocks per tick. / 原版速度数据包每轴上限为 3.9 格每刻。 */
    public static final double MAX_AXIS_SPEED = 3.9D;
    /** Fire field: visible (harmless) fire refreshed for this long each tick inside. / 火焰域：在其中每刻刷新的可见（无伤）火焰时长。 */
    public static final int FIRE_FIELD_IGNITE_TICKS = 20;
    /** Field particles every this many ticks. / 领域粒子间隔刻数。 */
    public static final int FIELD_PARTICLE_INTERVAL = 2;
    /** Charged-wand sparkle every this many ticks. / 蓄满时法杖尖端闪光的间隔刻数。 */
    public static final int CHARGED_PARTICLE_INTERVAL = 3;

    // Vanilla player motion constants (LivingEntity#travel): gravity, vertical drag, air drag, ground drag of a
    // default block (0.6 slipperiness x 0.91). / 原版玩家运动常量：重力、竖直阻力、空中阻力、普通方块地面阻力。
    static final double GRAVITY = 0.08D;
    static final double VERTICAL_DRAG = 0.98D;
    static final double AIR_DRAG = 0.91D;
    static final double GROUND_DRAG = 0.6D * 0.91D;

    private ApprenticeWandSpellRules() {
    }

    /**
     * The action id a spell asks the faction core with ({@code SparkFactionApi.canAffectPlayer}); for the Fireball and
     * the Fire field it is also their death reason id.
     * 法术询问阵营核心时使用的行为 id；火球术与火焰域的行为 id 同时就是它们的死因 id。
     */
    public static Identifier actionId(WandSpell spell) {
        return ACTION_IDS[spell.ordinal()];
    }

    /** Built once: the fields ask for an id every tick. / 只构建一次：领域每 tick 都会取 id。 */
    private static final Identifier[] ACTION_IDS = buildActionIds();

    private static Identifier[] buildActionIds() {
        WandSpell[] spells = WandSpell.all();
        Identifier[] ids = new Identifier[spells.length];
        for (WandSpell spell : spells) {
            ids[spell.ordinal()] = SparkDLC.id("apprentice_" + spell.key());
        }
        return ids;
    }

    /** Spell name lang key, shared with the HUD and the shop. / 法术名称语言键，与 HUD 和商店共用。 */
    public static String spellNameKey(WandSpell spell) {
        return "spell.sparkdlc.apprentice_wand." + spell.key();
    }

    /** Mana regenerates on this world-time beat. / 魔力在此世界时间节拍上回复。 */
    public static boolean isRegenBeat(long worldTime) {
        return worldTime % ApprenticeWandRules.REGEN_INTERVAL_TICKS == 0L;
    }

    /**
     * Whether a point at offset ({@code dx, dy, dz}) from the caster's eyes is inside the gust: within the spell's
     * range and within the cone around the unit look vector ({@code lx, ly, lz}).
     * 相对施法者眼睛偏移为 ({@code dx, dy, dz}) 的点是否在气流内：在射程内，且在以单位视线向量为轴的扇形内。
     */
    public static boolean inGustCone(double dx, double dy, double dz, double lx, double ly, double lz) {
        double distanceSquared = dx * dx + dy * dy + dz * dz;
        double range = WandSpell.KNOCKBACK.range();
        if (distanceSquared > range * range) {
            return false;
        }
        if (distanceSquared < 1.0E-6D) {
            return true;
        }
        double cos = (dx * lx + dy * ly + dz * lz) / Math.sqrt(distanceSquared);
        return cos >= ApprenticeWandRules.GUST_CONE_COS;
    }

    /**
     * Horizontal launch speed that carries a standing player about {@code blocks} far with an upward {@code lift},
     * under vanilla drag; capped at {@link #MAX_AXIS_SPEED}.
     * 在原版阻力下，带 {@code lift} 上抛时把站立玩家推出约 {@code blocks} 格所需的水平初速度；上限 {@link #MAX_AXIS_SPEED}。
     */
    public static double gustHorizontalSpeed(double blocks, double lift) {
        double perUnit = travelPerUnitSpeed(lift);
        return perUnit <= 0.0D ? 0.0D : Math.min(MAX_AXIS_SPEED, Math.max(0.0D, blocks) / perUnit);
    }

    /**
     * Horizontal distance a standing player covers per unit of horizontal launch speed: the first tick still uses
     * ground drag (vanilla reads the ground state from before the move), then air drag until the arc lands, then a
     * ground slide. Linear in the speed, so one simulation answers every speed.
     * 站立玩家每单位水平初速度移动的水平距离：第一刻仍按地面阻力（原版读取移动前的着地状态），随后按空中阻力直到落地，最后在地面
     * 滑行。距离与速度成正比，因此一次模拟即可回答任意速度。
     */
    static double travelPerUnitSpeed(double lift) {
        double horizontal = 1.0D;
        double distance = 0.0D;
        double y = 0.0D;
        double vertical = lift;
        boolean onGround = true;
        for (int tick = 0; tick < 200; tick++) {
            distance += horizontal;
            y += vertical;
            horizontal *= onGround ? GROUND_DRAG : AIR_DRAG;
            vertical = (vertical - GRAVITY) * VERTICAL_DRAG;
            onGround = false;
            if (y <= 0.0D) {
                break;
            }
        }
        return distance + horizontal / (1.0D - GROUND_DRAG);
    }

    /**
     * Whether feet at ({@code px, py, pz}) are inside a field based at ({@code cx, cy, cz}): within the radius
     * horizontally and from one block below the base up to its height (a player standing a step lower still counts).
     * 脚部位于 ({@code px, py, pz}) 的玩家是否在底面中心为 ({@code cx, cy, cz}) 的领域内：水平距离在半径内，且高度在底面下一格到
     * 领域顶部之间（站在低一级台阶上的玩家也算在内）。
     */
    public static boolean inField(double cx, double cy, double cz, double px, double py, double pz) {
        double dx = px - cx;
        double dz = pz - cz;
        double radius = ApprenticeWandRules.FIELD_RADIUS;
        return dx * dx + dz * dz <= radius * radius
                && py >= cy - 1.0D
                && py < cy + ApprenticeWandRules.FIELD_HEIGHT;
    }

    /** The fire field kills once a player's burning time in it reaches the limit. / 在火焰域中燃烧达到上限即死亡。 */
    public static boolean fireFieldKills(int ticksInside) {
        return ticksInside >= ApprenticeWandRules.FIRE_FIELD_KILL_TICKS;
    }
}
