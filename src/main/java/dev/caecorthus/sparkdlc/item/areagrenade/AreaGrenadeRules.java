/*
 * Derived from StarRailExpress SlimeGrenadeItem, IncendiaryGrenadeItem, SlimeGrenadeEntity, IncendiaryGrenadeEntity
 * and ServerGrenadeAreaManager at commit 018097da624ab5f1e1f5511d259eb7cdb501aacd (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.item.areagrenade;

import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.util.RoundParticipants;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;

/**
 * The numbers of the Slime Grenade and the Incendiary Grenade, and their pure rules, both sides. Every number is
 * StarRailExpress's except the health-mode burn, which StarRailExpress does not have ({@link #burnPoints}). The rules
 * read the stack, the round and the positions, never the thrower's role (items are never bound to a role, owner
 * 2026-12-01).
 * 粘液弹与燃烧弹的数值及纯规则，两端通用。除血量模式下的灼烧（StarRailExpress 没有，见 {@link #burnPoints}）外，所有数值都取自
 * StarRailExpress。规则只读取物品、对局与位置，从不读取投掷者的职业（物品永远不绑定角色，所有者 2026-12-01）。
 */
public final class AreaGrenadeRules {
    /** StarRailExpress {@code stacksTo(8)}. / StarRailExpress 的每组上限 8。 */
    public static final int MAX_COUNT = 8;
    /** How long the grenade may be held raised; only {@link #FULL_CHARGE_TICKS} of it count. / 最多举多久；只有前 20 刻有意义。 */
    public static final int MAX_USE_TICKS = 72000;
    /** A release after this many held ticks throws at full speed (Wathe's grenade charge). / 按住这么多刻后松手即全速投出。 */
    public static final int FULL_CHARGE_TICKS = 20;
    /** Speed of a release with no charge, and what a full charge adds. / 未蓄力松手的速度，以及蓄满后增加的速度。 */
    public static final float MIN_SPEED = 0.4F;
    public static final float CHARGE_SPEED = 0.75F;
    public static final float DIVERGENCE = 1.0F;
    /** The throw leaves 0.1 below the eyes, as Wathe's grenade. / 从眼睛下方 0.1 处出手，与 Wathe 手雷相同。 */
    public static final double THROW_EYE_OFFSET = 0.1D;

    /** The area is a cylinder: its radius around the landing point, from 1 below it to 3 above it. / 区域为圆柱：落点周围的半径，从落点下方 1 格到上方 3 格。 */
    public static final double AREA_BELOW = 1.0D;
    public static final double AREA_ABOVE = 3.0D;
    /** Particles are sent every other tick. / 粒子每隔一刻发送一次。 */
    public static final int PARTICLE_INTERVAL_TICKS = 2;

    /** 粘液弹: radius 4 for 8 s. / 粘液弹：半径 4，持续 8 秒。 */
    public static final double SLIME_RADIUS = 4.0D;
    public static final int SLIME_AREA_TICKS = 160;
    /** Every 5 ticks inside: Slowness III and no jumping, each for 20 ticks. / 区域内每 5 刻：缓慢 III 与无法跳跃，各 20 刻。 */
    public static final int SLIME_INTERVAL_TICKS = 5;
    public static final int SLIME_EFFECT_TICKS = 20;
    public static final int SLIME_SLOWNESS_AMPLIFIER = 2;

    /** 燃烧弹: radius 4 for 7 s. / 燃烧弹：半径 4，持续 7 秒。 */
    public static final double FIRE_RADIUS = 4.0D;
    public static final int FIRE_AREA_TICKS = 140;
    /** Standing this long inside without leaving is lethal (2 s). / 不离开地连续站立这么久即致死（2 秒）。 */
    public static final int FIRE_LETHAL_TICKS = 40;
    /** Health mode: one burn every 5 ticks inside, so {@link #FIRE_BURNS_TO_LETHAL} burns in 2 s. / 血量模式：区域内每 5 刻灼烧一次。 */
    public static final int FIRE_BURN_INTERVAL_TICKS = 5;
    public static final int FIRE_BURNS_TO_LETHAL = FIRE_LETHAL_TICKS / FIRE_BURN_INTERVAL_TICKS;
    /** Visible fire kept up while inside (harmless, {@code PotionShellBurn}). / 在区域内保持的可见火焰（无伤，{@code PotionShellBurn}）。 */
    public static final int FIRE_IGNITE_TICKS = 20;

    /**
     * Who may throw: alive, connected, playing, survival or adventure, in an ACTIVE round, not an active Wraith. No role
     * gate. / 谁能投掷：存活、在线、在局、生存或冒险模式、ACTIVE 对局、非激活冤魂。不检查职业。
     */
    public static final RoundParticipants.Profile THROWER = RoundParticipants.LIVING_SURVIVOR.then(
            RoundParticipants.Gate.STATUS_ACTIVE, RoundParticipants.Gate.NOT_ACTIVE_WRAITH);

    private AreaGrenadeRules() {
    }

    /** The kind of an area grenade stack, or null. / 区域手雷物品的种类；不是则为 null。 */
    public static AreaGrenadeKind kindOf(ItemStack stack) {
        return stack != null && stack.getItem() instanceof AreaGrenadeItem item ? item.kind() : null;
    }

    /**
     * Both sides: {@code player} may throw {@code stack} now (an area grenade, the thrower profile, no trait weapon lock).
     * 两端：{@code player} 此刻能否投出 {@code stack}（是区域手雷、满足投掷者档案、无词条武器锁）。
     */
    public static boolean mayThrow(PlayerEntity player, ItemStack stack) {
        return kindOf(stack) != null && THROWER.test(player) && !SparkTraitsApi.blocksWeaponAction(player, stack);
    }

    /**
     * Launch speed after {@code heldTicks}: 0.4 at once, rising evenly to 1.15 at {@link #FULL_CHARGE_TICKS}
     * (StarRailExpress). / 按住 {@code heldTicks} 后的出手速度：立即松手 0.4，在 20 刻时均匀升到 1.15（StarRailExpress）。
     */
    public static float speed(int heldTicks) {
        int charge = Math.max(0, Math.min(heldTicks, FULL_CHARGE_TICKS));
        return MIN_SPEED + CHARGE_SPEED * charge / FULL_CHARGE_TICKS;
    }

    /**
     * Whether a player standing at {@code (x, y, z)} is inside an area of {@code radius} landed at {@code (cx, cy, cz)}:
     * horizontally within the radius, feet from 1 below to 3 above the landing point.
     * 站在 {@code (x, y, z)} 的玩家是否位于落在 {@code (cx, cy, cz)}、半径 {@code radius} 的区域内：水平距离不超过半径，脚底在落点
     * 下方 1 格到上方 3 格之间。
     */
    public static boolean inArea(double cx, double cy, double cz, double radius, double x, double y, double z) {
        double dx = x - cx;
        double dz = z - cz;
        return dx * dx + dz * dz <= radius * radius && y >= cy - AREA_BELOW && y <= cy + AREA_ABOVE;
    }

    /** Whether the slime's effects are given on this tick of the area's life. / 区域存活的这一刻是否施加粘液效果。 */
    public static boolean slimeTick(int age) {
        return age % SLIME_INTERVAL_TICKS == 0;
    }

    /**
     * Whether a player who has stood {@code standTicks} ticks without leaving is burned on this tick (health mode):
     * on ticks 5, 10, 15, ... / 不离开地站了 {@code standTicks} 刻的玩家在这一刻是否被灼烧（血量模式）：第 5、10、15……刻。
     */
    public static boolean burnTick(int standTicks) {
        return standTicks > 0 && standTicks % FIRE_BURN_INTERVAL_TICKS == 0;
    }

    /** Whether {@code standTicks} without leaving is the classic kill (2 s). / 不离开地站立 {@code standTicks} 刻是否为原模式的击杀。 */
    public static boolean lethalStand(int standTicks) {
        return standTicks >= FIRE_LETHAL_TICKS;
    }

    /**
     * Health mode: what the burn on {@code standTicks} (a {@link #burnTick}) lands on each part, unarmoured, indexed by
     * {@link BodyPart#ordinal()}. Every part loses its BASE maximum over {@link #FIRE_BURNS_TO_LETHAL} burns, spread as
     * evenly as whole points allow ({@code floor(max * n / 8) - floor(max * (n - 1) / 8)} on the n-th), so a full base
     * pool reaches zero on its head and chest exactly on the 8th burn, at 2 s, the tick classic mode kills on; a hurt or
     * smaller pool dies sooner, a raised one later. A longer stay starts the same schedule again.
     * 血量模式：第 {@code standTicks} 刻（一个 {@link #burnTick}）的灼烧对每个部位造成的不经护甲的伤害，以
     * {@link BodyPart#ordinal()} 为下标。每个部位在 {@link #FIRE_BURNS_TO_LETHAL} 次灼烧中失去其基础上限，按整数点尽量平均分配
     * （第 n 次为 {@code floor(上限 * n / 8) - floor(上限 * (n - 1) / 8)}），因此满额的基础血量池恰好在第 8 次灼烧、即 2 秒时
     * 头部与胸部归零，与原模式击杀的那一刻相同；受过伤或上限更低的血量池更早死亡，上限更高的更晚。待得更久则从头再按同一节奏灼烧。
     */
    public static int[] burnPoints(int standTicks) {
        int burns = FIRE_BURNS_TO_LETHAL;
        int n = Math.floorMod(standTicks / FIRE_BURN_INTERVAL_TICKS - 1, burns) + 1;
        BodyPart[] parts = BodyPart.values();
        int[] points = new int[parts.length];
        for (BodyPart part : parts) {
            int max = part.maxHealth();
            points[part.ordinal()] = max * n / burns - max * (n - 1) / burns;
        }
        return points;
    }
}
