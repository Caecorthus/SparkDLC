package dev.caecorthus.sparkdlc.item.staticrope;

import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

/**
 * Numbers and pure geometry of the static rope (包芯静力绳) and the power ascender (动力爬绳器), owner design 2026-12-04.
 * A rope is a steel core from its anchor to the rope top, and a rope that hangs straight down from that top until the
 * first block that stops it, at most {@link #MAX_ROPE_LENGTH} blocks. Shared by the server and the client, which both
 * need the same reach and climbing limits.
 * 包芯静力绳与动力爬绳器的数值和纯几何（所有者设计 2026-12-04）。一根绳索由从锚点到绳顶的钢芯，以及从绳顶垂直向下、直到
 * 第一个挡住它的方块为止的静力绳组成，最长 {@link #MAX_ROPE_LENGTH} 格。服务端与客户端共用，二者需要同样的够取与攀爬界限。
 */
public final class StaticRopeRules {
    /** Shop entry id of the deployer in the killer shop. / 放置器在杀手商店中的条目 id。 */
    public static final String SHOP_ENTRY_ID = "sparkdlc_static_rope_deployer";
    /** Base price before any discount (Charisma). / 未计折扣（魅力）的原价。 */
    public static final int SHOP_PRICE = 25;

    /** Longest rope below the core's end. / 钢芯末端以下绳索的最大长度。 */
    public static final double MAX_ROPE_LENGTH = 30.0;
    /** Length of the steel core, from the anchor to the rope top. / 钢芯长度，从锚点到绳顶。 */
    public static final double CORE_LENGTH = 1.0;
    /** A deployed rope lasts 30 s, then breaks. / 绳索放置后持续 30 秒，然后损坏消失。 */
    public static final int LIFETIME_TICKS = 30 * 20;
    /**
     * A thrown deployer that has hit nothing after 1 s (60 blocks) breaks in the air.
     * 投出 1 秒（60 格）仍未命中任何方块的放置器在空中损坏。
     */
    public static final int MAX_FLIGHT_TICKS = 20;
    /** Speed of a thrown deployer, blocks per tick: fast, owner 2026-12-04. / 投出的放置器速度（格/刻）：很快，所有者 2026-12-04。 */
    public static final double THROW_SPEED = 3.0;
    /**
     * Gravity on a thrown deployer: none, it flies in a straight line (owner 2026-12-04).
     * 投出的放置器所受重力：无，沿直线飞行（所有者 2026-12-04）。
     */
    public static final double THROW_GRAVITY = 0.0;
    /** Air drag on a thrown deployer, per tick: none. / 投出的放置器每刻的空气阻力系数：无。 */
    public static final double THROW_DRAG = 1.0;
    /** Lift off the face a core is planted in, so its rays start in the open. / 钢芯离开插入面的距离，使射线从空处出发。 */
    public static final double FACE_LIFT = 0.02;
    /** A planted (sneak) rope shorter than this is refused and the deployer kept. / 插下的绳索短于此值时拒绝放置并保留放置器。 */
    public static final double MIN_PLANTED_ROPE_LENGTH = 1.0;

    /** How far from the rope's axis a player may clip on, horizontally. / 玩家可扣上绳索时与绳轴的最大水平距离。 */
    public static final double ATTACH_RADIUS = 1.5;
    /** Vertical slack above the top and below the bottom for clipping on. / 扣绳时绳顶以上、绳底以下允许的垂直余量。 */
    public static final double ATTACH_VERTICAL_SLACK = 0.5;
    /** The server lets go of a player farther than this from the axis (a teleport, a knock-back). / 玩家离绳轴超过此距离时服务端将其松开（传送、击退）。 */
    public static final double RELEASE_RADIUS = 3.0;
    /** Climbing speed while jump is held, blocks per tick. / 按住跳跃时的上升速度（格/刻）。 */
    public static final double ASCEND_SPEED = 0.45;
    /** Descending speed while sneak is held, blocks per tick. / 按住潜行时的下降速度（格/刻）。 */
    public static final double DESCEND_SPEED = 0.55;
    /**
     * A clipped player hangs this far beside the axis, so the rope runs past the body instead of through the camera.
     * 扣绳玩家悬挂在离绳轴这么远的位置，使绳索从身旁经过，而不是穿过视角。
     */
    public static final double HANG_OFFSET = 0.45;
    /** How strongly a clipped player is pulled back to the hanging spot each tick. / 每刻把扣绳玩家拉回悬挂位置的比例。 */
    public static final double AXIS_PULL = 0.5;
    /** Largest horizontal correction per tick. / 每刻最大水平修正速度。 */
    public static final double MAX_AXIS_SPEED = 0.3;
    /**
     * The feet stop this far below the rope top, so the head looks over a ledge the rope hangs from.
     * 脚部停在绳顶以下的距离，使头部可以越过绳索悬挂的平台边缘。
     */
    public static final double TOP_FEET_CLEARANCE = 1.0;
    /** Ticks between two toggles of the ascender, so a held use key does not clip on and off. / 两次切换之间的间隔，按住使用键不会反复扣上松开。 */
    public static final int TOGGLE_COOLDOWN_TICKS = 10;
    /** Vertical boost when the player lets go while holding jump, to climb onto a ledge. / 按住跳跃松开时的竖直助推，便于翻上平台。 */
    public static final double RELEASE_JUMP_VELOCITY = 0.42;
    /**
     * Horizontal boost toward the core's anchor, onto the ledge the rope hangs from, when letting go with a push up
     * (owner 2026-12-04: toward where the core is planted, not where the player looks).
     * 带向上推力松开时朝钢芯锚点方向、即朝绳索所挂平台的水平助推（所有者 2026-12-04：朝钢芯插入的方向，而不是视线方向）。
     */
    public static final double RELEASE_FORWARD_VELOCITY = 0.3;
    /**
     * Upward push when jump is still held at the top of the climb, which also lets go (owner 2026-12-04): about 1.7
     * blocks, enough to clear the ledge on maps that forbid jumping.
     * 爬到顶端仍按住跳跃时的向上推力，同时松开绳索（所有者 2026-12-04）：约 1.7 格，足以在禁跳地图上越过平台边缘。
     */
    public static final double TOP_RELEASE_UP_VELOCITY = 0.55;
    /** How close to the climb ceiling or the rope's end counts as there. / 离攀爬上限或绳索末端多近算作到达。 */
    public static final double END_TOLERANCE = 0.05;

    private StaticRopeRules() {
    }

    /**
     * The direction a thrown deployer's core grows from the face it hit: out of a wall or a ceiling along the face's
     * normal; out of a floor, back toward where it came from (so a deployer thrown up onto a roof hangs its rope over
     * the edge it flew over), or straight up when it fell vertically.
     * 投出的放置器钢芯从命中面伸出的方向：墙面或天花板沿该面的法线伸出；地面则朝它飞来的方向折回（向上抛到屋顶的放置器会把绳索
     * 挂回它飞越的边缘），竖直落下时则直接向上。
     */
    public static Vec3d thrownCoreDirection(Direction side, Vec3d velocity) {
        if (side != Direction.UP) {
            return Vec3d.of(side.getVector());
        }
        Vec3d horizontal = new Vec3d(-velocity.x, 0.0, -velocity.z);
        double length = horizontal.length();
        return length < 1.0E-4 ? new Vec3d(0.0, 1.0, 0.0) : horizontal.multiply(1.0 / length);
    }

    /**
     * The direction a planted (sneak) core grows: one block forward along the user's horizontal facing.
     * 插下（潜行）时钢芯伸出的方向：沿使用者水平朝向向前一格。
     */
    public static Vec3d plantedCoreDirection(Direction horizontalFacing) {
        return Vec3d.of(horizontalFacing.getVector());
    }

    /** Horizontal distance from a point to the rope's vertical axis through {@code top}. / 点到经过绳顶的竖直绳轴的水平距离。 */
    public static double horizontalDistanceToAxis(Vec3d point, Vec3d top) {
        double dx = point.x - top.x;
        double dz = point.z - top.z;
        return Math.sqrt(dx * dx + dz * dz);
    }

    /**
     * Whether a player whose feet are at {@code feet} and who is {@code height} tall can clip onto the rope.
     * 双脚位于 {@code feet}、身高为 {@code height} 的玩家能否扣上这根绳索。
     */
    public static boolean canClipOn(Vec3d feet, double height, Vec3d top, double ropeLength) {
        double bottom = top.y - ropeLength;
        return horizontalDistanceToAxis(feet, top) <= ATTACH_RADIUS
                && feet.y <= top.y + ATTACH_VERTICAL_SLACK
                && feet.y + height >= bottom - ATTACH_VERTICAL_SLACK;
    }

    /** Whether the server should let go of a clipped player at {@code feet}. / 服务端是否应松开位于 {@code feet} 的扣绳玩家。 */
    public static boolean hasDriftedOff(Vec3d feet, double height, Vec3d top, double ropeLength) {
        double bottom = top.y - ropeLength;
        return horizontalDistanceToAxis(feet, top) > RELEASE_RADIUS
                || feet.y > top.y + 2.0
                || feet.y + height < bottom - 2.0;
    }

    /** Highest the feet of a clipped player go. / 扣绳玩家双脚可达的最高点。 */
    public static double maxFeetY(double topY) {
        return topY - TOP_FEET_CLEARANCE;
    }

    /**
     * Horizontal unit direction of the push when letting go: from the rope top toward the core's anchor. Zero when the
     * core is (nearly) vertical, a ceiling or a straight-down landing, so the push is straight up. Returns {x, z}.
     * 松开时推力的水平单位方向：从绳顶指向钢芯锚点。钢芯（几乎）竖直时（天花板或竖直落下）为零，推力只向上。返回 {x, z}。
     */
    public static double[] ledgeDirection(Vec3d top, Vec3d anchor) {
        double dx = anchor.x - top.x;
        double dz = anchor.z - top.z;
        double length = Math.sqrt(dx * dx + dz * dz);
        return length < 0.1 ? new double[]{0.0, 0.0} : new double[]{dx / length, dz / length};
    }

    /**
     * Whether a clipped player still holding jump lets go at the top: the feet are at the climb ceiling.
     * 仍按住跳跃的扣绳玩家是否在顶端松开：双脚已到攀爬上限。
     */
    public static boolean releasesAtTop(boolean jump, double feetY, double topY) {
        return jump && feetY >= maxFeetY(topY) - END_TOLERANCE;
    }

    /**
     * Whether a clipped player still holding sneak (and not jump) lets go at the bottom: standing on the ground, or the
     * feet at the rope's end.
     * 仍按住潜行（且未按跳跃）的扣绳玩家是否在底部松开：站在地面上，或双脚已到绳索末端。
     */
    public static boolean releasesAtBottom(boolean jump, boolean sneak, boolean onGround, double feetY,
                                           double bottomY) {
        return sneak && !jump && (onGround || feetY <= bottomY + END_TOLERANCE);
    }

    /**
     * Vertical speed of a clipped player for this tick: up while jump is held, down while sneak is held (jump wins),
     * otherwise zero so the player hangs; never above {@link #maxFeetY}. Pure, used by the owner's client.
     * 扣绳玩家本刻的竖直速度：按住跳跃上升，按住潜行下降（跳跃优先），否则为零，玩家悬停；永不超过 {@link #maxFeetY}。
     * 纯函数，由本人客户端使用。
     */
    public static double verticalSpeed(boolean jump, boolean sneak, double feetY, double topY) {
        double ceiling = maxFeetY(topY);
        if (jump) {
            return Math.max(0.0, Math.min(ASCEND_SPEED, ceiling - feetY));
        }
        if (sneak) {
            return -DESCEND_SPEED;
        }
        // Above the ceiling (clipped on from the top): settle down to it. / 高于上限（从顶部扣上）时回落到上限。
        return feetY > ceiling ? Math.max(-DESCEND_SPEED, ceiling - feetY) : 0.0;
    }

    /**
     * Horizontal velocity that pulls a clipped player to their hanging spot, {@link #HANG_OFFSET} from the axis on the
     * side they are already on: {@link #AXIS_PULL} of the offset, at most {@link #MAX_AXIS_SPEED}. Returns {x, z}.
     * 把扣绳玩家拉到悬挂位置（在其所在一侧、距绳轴 {@link #HANG_OFFSET}）的水平速度：偏移量的 {@link #AXIS_PULL}，
     * 最多 {@link #MAX_AXIS_SPEED}。返回 {x, z}。
     */
    public static double[] axisPull(double x, double z, double axisX, double axisZ) {
        double dx = x - axisX;
        double dz = z - axisZ;
        double distance = Math.sqrt(dx * dx + dz * dz);
        if (distance < 1.0E-4) {
            return new double[]{0.0, 0.0};
        }
        double vx = (axisX + dx / distance * HANG_OFFSET - x) * AXIS_PULL;
        double vz = (axisZ + dz / distance * HANG_OFFSET - z) * AXIS_PULL;
        double speed = Math.sqrt(vx * vx + vz * vz);
        if (speed > MAX_AXIS_SPEED) {
            vx *= MAX_AXIS_SPEED / speed;
            vz *= MAX_AXIS_SPEED / speed;
        }
        return new double[]{vx, vz};
    }
}
