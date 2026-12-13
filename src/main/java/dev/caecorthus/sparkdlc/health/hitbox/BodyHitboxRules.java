package dev.caecorthus.sparkdlc.health.hitbox;

import dev.caecorthus.sparkdlc.health.BodyPart;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Pure geometry of the body-part hitboxes: no entity and no world, usable from both sides and from plain tests.
 *
 * <p>The nine boxes follow what a viewer sees, not the vanilla collision box: they have the proportions of the
 * vanilla player model (head 8x8x8, torso 8x12x4 split 6:4 into the chest above and the abdomen below, arms and legs
 * 4x12x4, in model pixels, each foot the far tenth of its leg, owner 2026-12-01) at the size it is drawn, and they
 * turn with the body. The arms therefore reach past the
 * 0.6-wide collision box, as they do on screen. They are boxes in the body's own {@link Frame}: x towards the
 * player's LEFT, y along the body from the soles to the crown, z towards the FRONT. A ray is moved into that frame
 * and tested there, so a turned or lying body costs nothing more than an upright one.</p>
 *
 * <p>Two kinds of query. {@link #strike}, {@link #raycast} and {@link #contains} decide WHETHER a body is struck and
 * can miss: with health mode on the part boxes are what a player is hit through (owner 2026-12-03: the vanilla box
 * let shots at a limb or a lying body miss), see {@link PlayerHitVolumes}; a blast's rays use them too. {@link #resolve}
 * answers WHICH part a hit that is already established landed on, so it always names a part: the one the ray enters
 * first, or, when the ray passes beside every box (a weapon's aim margin, a lag-compensated volume a little larger
 * than the part), the one it passes closest to.</p>
 *
 * 部位命中箱的纯几何：不涉及实体与世界，两端与普通测试均可使用。
 *
 * <p>九个箱体依据观察者所见，而非原版碰撞箱：采用原版玩家模型的比例（头 8x8x8，躯干 8x12x4 并按 6:4 分为上方的胸部与下方的
 * 腹部，手臂与腿 4x12x4，单位为模型像素；每只脚是所在腿末端的十分之一，所有者 2026-12-01），按绘制尺寸取值，并随身体转动。因此手臂会像画面上那样伸出 0.6 宽的碰撞箱。
 * 箱体定义在身体自身的 {@link Frame} 中：x 指向玩家的左侧，y 沿身体从脚底指向头顶，z 指向正面。射线被变换到该坐标系中
 * 再检测，因此转身或躺下的身体与直立时开销相同。</p>
 *
 * <p>两类查询。{@link #strike}、{@link #raycast} 与 {@link #contains} 决定身体是否被击中，可以落空：健康模式开启时，部位
 * 箱体就是玩家被命中所依据的体积（所有者 2026-12-03：原版碰撞箱会让打向肢体或躺倒身体的射击落空），见
 * {@link PlayerHitVolumes}；爆炸的射线同样使用它们。{@link #resolve} 回答一次已确认的命中落在哪个部位，因此总会给出一个
 * 部位：射线最先进入的那个；若射线从所有箱体旁边掠过（武器的瞄准余量、略大于部位的延迟补偿体积），则给出离射线最近的那个。</p>
 */
public final class BodyHitboxRules {
    /**
     * Blocks per pixel of the player model drawn at scale 1: vanilla draws the 32-pixel model 1.875 blocks tall.
     * 以 1 倍缩放绘制的玩家模型每像素对应的方块数：原版把 32 像素的模型画成 1.875 格高。
     */
    public static final double MODEL_PIXEL = 0.9375 / 16.0;
    /** Blocks per pixel of the animal body of {@link BodyStance#ALL_FOURS}. / {@link BodyStance#ALL_FOURS} 动物身体每像素对应的方块数。 */
    public static final double ANIMAL_PIXEL = 1.0 / 16.0;

    // Model pixels. / 模型像素。
    private static final double HEAD_SIZE = 8.0;
    private static final double TORSO_HEIGHT = 12.0;
    /** Chest to abdomen is 6:4: the abdomen is the lower four tenths of the torso. / 胸部与腹部之比为 6:4：腹部是躯干下方的十分之四。 */
    private static final double ABDOMEN_SHARE = 4.0 / 10.0;
    private static final double LEG_LENGTH = 12.0;
    /**
     * Each foot is the far end of its leg, this share of the leg's drawn length (owner 2026-12-01: "about the lowest
     * 10 % of the leg"); the leg keeps the rest. / 每只脚是所在腿的末端，占腿绘制长度的这一比例（所有者 2026-12-01：
     * “大概占腿部底下的 10%”）；其余仍属于腿。
     */
    public static final double FOOT_SHARE = 0.1;
    private static final double LIMB_WIDTH = 4.0;
    private static final double TORSO_HALF_WIDTH = 4.0;
    private static final double BODY_HALF_DEPTH = 2.0;
    /**
     * The sneaking model lowers its head by this much on top of {@link #CROUCH_SINK} (vanilla's sneaking
     * {@code head.pivotY}); the torso and arms keep this drop at their shoulder line. The head drops by it in the head's
     * own pixels, the shoulders in the body's, which differ only for a child. / 潜行模型在 {@link #CROUCH_SINK} 之外再把头
     * 下移的量（原版潜行时的 {@code head.pivotY}）；躯干与手臂的肩线也按此量下移。头部按头部自身的像素下移，肩线按身体的像素
     * 下移，两者仅对幼体不同。
     */
    private static final double CROUCH_DROP = 4.2;
    /**
     * Vanilla draws a sneaking player this many blocks (times its scale) lower as a whole; with {@link #CROUCH_DROP}
     * the crown lands on the 1.5-block sneaking box. / 原版把潜行玩家整体下移这么多格（乘以其缩放）；再加上
     * {@link #CROUCH_DROP}，头顶恰好落在 1.5 格高的潜行碰撞箱上。
     */
    private static final double CROUCH_SINK = 2.0 / 16.0;
    // The sneaking torso leans forward from the shoulders, which stay put: the hips and legs end up behind them.
    // 潜行时躯干自肩部前倾，肩部位置不变：髋部与双腿因而位于肩部后方。
    private static final double CROUCH_LEG_SETBACK = 4.0;
    private static final double CROUCH_ABDOMEN_SETBACK = 4.0;
    private static final double CROUCH_CHEST_SETBACK = 1.5;
    /** The riding model splays its legs: each foot ends this far outside the hip. / 骑乘模型双腿外张：脚尖比髋部向外偏出的量。 */
    private static final double SEATED_LEG_SPLAY = 4.0;
    /** The pig's legs are 6 animal pixels tall. / 猪腿高 6 个动物像素。 */
    private static final double PIG_LEG_HEIGHT = 6.0;

    // A Childish player is drawn as the vanilla baby biped scaled up to its box: head 4/3, body and limbs 8/9.
    // 幼稚玩家按原版幼体双足模型绘制并放大至其碰撞箱：头为 4/3，身体与四肢为 8/9。
    private static final double CHILD_HEAD_FACTOR = 4.0 / 3.0;
    private static final double CHILD_BODY_FACTOR = 8.0 / 9.0;

    // Vanilla draws a swimming or crawling model one block back along the body and 0.3 up; a sleeping one with its
    // soles (standing eye height - 0.1) behind the position. / 原版把游泳或爬行的模型沿身体后移一格并上移 0.3；睡觉的模型
    // 脚底位于位置后方（站立眼高 - 0.1）处。
    private static final double PRONE_BACK_SHIFT = 1.0;
    private static final double PRONE_LIFT = 0.3;
    private static final double STANDING_EYE_HEIGHT = 1.62;
    private static final double SUPINE_EYE_GAP = 0.1;

    private static final Vec3d UP = new Vec3d(0.0, 1.0, 0.0);
    private static final Vec3d WORLD_X = new Vec3d(1.0, 0.0, 0.0);
    private static final Vec3d WORLD_Z = new Vec3d(0.0, 0.0, 1.0);
    /**
     * The part a hit on a whole-body volume ({@link BodyPose#whole}) lands on: the chest, the middle of the trunk and
     * the largest pool. There is no figure to aim at, so every hit on such a body is the same hit.
     * 命中整体体积（{@link BodyPose#whole}）时所落在的部位：胸部，即躯干中部、上限最高的部位。此时没有人形可供瞄准，因此对这样的
     * 身体的每次命中都是同一种命中。
     */
    public static final BodyPart WHOLE_BODY_PART = BodyPart.CHEST;
    private static final int NEAREST_SEARCH_STEPS = 48;

    private BodyHitboxRules() {
    }

    /** One part's box in the body frame. / 单个部位在身体坐标系中的箱体。 */
    public record PartBox(BodyPart part, Box box) {
    }

    /**
     * The body's own coordinate system in the world: {@code origin} is where the soles are, the three unit axes are
     * orthogonal, {@code left x axis = front}. / 身体自身坐标系在世界中的表示：{@code origin} 为脚底所在处，三条单位轴
     * 两两正交，且 {@code left x axis = front}。
     */
    public record Frame(Vec3d origin, Vec3d left, Vec3d axis, Vec3d front) {
        public Vec3d toLocal(Vec3d world) {
            Vec3d offset = world.subtract(origin);
            return new Vec3d(offset.dotProduct(left), offset.dotProduct(axis), offset.dotProduct(front));
        }

        public Vec3d toWorld(Vec3d local) {
            return toWorld(local.x, local.y, local.z);
        }

        public Vec3d toWorld(double x, double y, double z) {
            return new Vec3d(
                    origin.x + left.x * x + axis.x * y + front.x * z,
                    origin.y + left.y * x + axis.y * y + front.y * z,
                    origin.z + left.z * x + axis.z * y + front.z * z);
        }
    }

    /**
     * Where a ray struck a body. {@code direct}: the ray entered {@code part}'s box, {@code distanceSquared} is the
     * squared distance from the ray's start to the entry (0 when it starts inside) and {@code point} the entry.
     * Otherwise the ray entered no box, {@code part} is the nearest one, {@code distanceSquared} the squared gap
     * between ray and box and {@code point} the point of the ray nearest to it. {@code point} is in world space.
     * 射线击中身体的位置。{@code direct}：射线进入了 {@code part} 的箱体，{@code distanceSquared} 为射线起点到进入点的平方
     * 距离（起点在内为 0），{@code point} 为进入点。否则射线未进入任何箱体，{@code part} 为最近的部位，
     * {@code distanceSquared} 为射线与箱体间隙的平方，{@code point} 为射线上离它最近的点。{@code point} 为世界坐标。
     */
    public record Hit(BodyPart part, boolean direct, double distanceSquared, Vec3d point) {
        /**
         * Whether this hit should replace {@code other} as the answer for the same ray against another moment of the
         * same body: a direct hit beats a near miss, then the smaller distance wins; a tie keeps {@code other}.
         * 针对同一射线、同一身体的另一时刻，本次结果是否应取代 {@code other}：直接命中优先于擦边，其次距离更小者优先；
         * 相同则保留 {@code other}。
         */
        public boolean beats(Hit other) {
            if (direct != other.direct) {
                return direct;
            }
            return distanceSquared < other.distanceSquared;
        }
    }

    /**
     * The frame of a pose. A whole-body pose ({@link BodyPose#whole}) has the world's own axes at its position, so
     * its one box is the axis-aligned box it was given.
     * 某个姿态的坐标系。整体体积姿态（{@link BodyPose#whole}）在其位置处采用世界自身的坐标轴，因此它唯一的箱体就是给定的轴对齐箱体。
     */
    public static Frame frame(BodyPose pose) {
        if (pose.whole() != null) {
            return new Frame(pose.position(), WORLD_X, UP, WORLD_Z);
        }
        double yaw = Math.toRadians(pose.bodyYaw());
        Vec3d forward = new Vec3d(-Math.sin(yaw), 0.0, Math.cos(yaw));
        Vec3d left = new Vec3d(Math.cos(yaw), 0.0, Math.sin(yaw));
        double scale = scale(pose.scale());
        return switch (pose.stance()) {
            case STANDING, CROUCHING, SEATED, ALL_FOURS -> new Frame(pose.position(), left, UP, forward);
            case PRONE, GLIDING -> {
                // The body follows the look direction; pitch 0 is level, a positive pitch dips the head.
                // 身体沿视线方向；俯仰角为 0 时水平，为正时头部下沉。
                double pitch = Math.toRadians(pose.pitch());
                Vec3d axis = forward.multiply(Math.cos(pitch)).add(0.0, -Math.sin(pitch), 0.0);
                Vec3d back = forward.multiply(Math.sin(pitch)).add(0.0, Math.cos(pitch), 0.0);
                Vec3d origin = pose.stance() == BodyStance.PRONE
                        ? pose.position().add(axis.multiply(-PRONE_BACK_SHIFT * scale))
                                .add(back.multiply(PRONE_LIFT * scale))
                        : pose.position();
                yield new Frame(origin, left, axis, back.negate());
            }
            // Face up, so the player's left is on the other side than when standing with the same yaw.
            // 面朝上，因此玩家的左侧与以相同偏航角站立时相反。
            case SUPINE -> new Frame(
                    pose.position().subtract(forward.multiply(STANDING_EYE_HEIGHT * scale - SUPINE_EYE_GAP)),
                    left.negate(), forward, UP);
        };
    }

    /**
     * The boxes of a pose, in its {@link #frame}: the nine parts in {@link BodyPart} order, squashed along the frame's
     * z by {@link BodyPose#depth} (about z = 0, where the renderer's own scale is centred), or for a whole-body pose
     * ({@link BodyPose#whole}) that one box as {@link #WHOLE_BODY_PART}.
     * 某个姿态在其 {@link #frame} 中的箱体：按 {@link BodyPart} 顺序的九个部位，并沿坐标系 z 轴按 {@link BodyPose#depth} 压扁
     * （以 z = 0 为中心，即渲染器自身缩放的中心）；整体体积姿态（{@link BodyPose#whole}）则只有那一个箱体，记为
     * {@link #WHOLE_BODY_PART}。
     */
    public static List<PartBox> boxes(BodyPose pose) {
        if (pose.whole() != null) {
            return List.of(new PartBox(WHOLE_BODY_PART, pose.whole()));
        }
        List<PartBox> parts = boxes(pose.stance(), pose.child(), pose.scale());
        double depth = Double.isFinite(pose.depth()) && pose.depth() > 0.0 ? pose.depth() : 1.0;
        if (depth == 1.0) {
            return parts;
        }
        List<PartBox> squashed = new ArrayList<>(parts.size());
        for (PartBox part : parts) {
            Box box = part.box();
            squashed.add(new PartBox(part.part(),
                    new Box(box.minX, box.minY, box.minZ * depth, box.maxX, box.maxY, box.maxZ * depth)));
        }
        return List.copyOf(squashed);
    }

    /**
     * The nine boxes of a stance in the body frame, in {@link BodyPart} declaration order. A crouching body sinks as
     * a whole and lowers its head further: the head keeps its size, the torso and arms shorten, the legs lose what
     * sinks below the soles, and hips and legs move back under the leaning torso. A seated body keeps its trunk and
     * stretches its legs forward; their tops overlap the abdomen's height, where the earlier entry decides. In every
     * stance each foot is the far {@link #FOOT_SHARE} of its leg box's length (the bottom of a standing or sneaking
     * leg, the front end of a seated one), cut off the leg, so the two never overlap.
     * A child is the vanilla baby biped filled to the adult height: every body part is the adult one at
     * {@code CHILD_BODY_FACTOR}, the head sits where the body's neck would be and is drawn at {@code CHILD_HEAD_FACTOR},
     * its sneaking drop included, so a sneaking child's head reaches below its shoulder line.
     * {@link BodyStance#ALL_FOURS} is drawn outside the entity scale and ignores {@code child} and {@code scale}.
     * 某种姿势在身体坐标系中的九个箱体，按 {@link BodyPart} 声明顺序。下蹲的身体整体下沉，头部再额外下移：头保持尺寸，
     * 躯干与手臂变短，腿失去沉到脚底以下的部分，髋部与双腿后移到前倾的躯干下方。坐姿保持躯干不变，双腿向前伸出；腿的
     * 上沿与腹部的高度有重叠，重叠处由先进入者决定。任何姿势下，每只脚都是所在腿箱体长度末端的 {@link #FOOT_SHARE}
     * （站立或潜行时为腿的底部，坐姿时为腿的前端），从腿上切下，因此两者互不重叠。幼体是填充到成人高度的原版幼体双足模型：每个身体部位都是成人部位乘以
     * {@code CHILD_BODY_FACTOR}，头位于身体颈部所在处并按 {@code CHILD_HEAD_FACTOR} 绘制（潜行下移量亦然），因此潜行幼体的
     * 头会低于其肩线。{@link BodyStance#ALL_FOURS} 的绘制不受实体缩放影响，忽略 {@code child} 与 {@code scale}。
     */
    public static List<PartBox> boxes(BodyStance stance, boolean child, double scale) {
        if (stance == BodyStance.ALL_FOURS) {
            return allFours();
        }
        double pixel = MODEL_PIXEL * scale(scale);
        double head = pixel * (child ? CHILD_HEAD_FACTOR : 1.0);
        double body = pixel * (child ? CHILD_BODY_FACTOR : 1.0);

        boolean crouching = stance == BodyStance.CROUCHING;
        double sink = crouching ? CROUCH_SINK * scale(scale) : 0.0;
        double drop = crouching ? CROUCH_DROP : 0.0;
        double hip = LEG_LENGTH * body - sink;
        // The top of the torso and arms. / 躯干与手臂的上沿。
        double shoulder = (LEG_LENGTH + TORSO_HEIGHT - drop) * body - sink;
        // Vanilla's baby biped lowers a sneaking head by head.pivotY inside the head's own (bigger) transform, so a
        // sneaking child's head drops by CROUCH_DROP head pixels while its shoulders drop by CROUCH_DROP body pixels:
        // the head then sinks a little into the shoulders, as drawn. For an adult head == body and the neck is the
        // shoulder line exactly (bit for bit: the correction is drop × 0.0).
        // 原版幼体双足模型在头部自身（更大的）变换内按 head.pivotY 下移潜行的头，因此潜行幼体的头下移 CROUCH_DROP 个头部
        // 像素，而肩线下移 CROUCH_DROP 个身体像素：头会像画面上那样略微陷入肩部。成人 head == body，颈部恰为肩线
        // （逐位相同：修正量为 drop × 0.0）。
        double neck = shoulder - drop * (head - body);
        double waist = hip + (shoulder - hip) * ABDOMEN_SHARE;
        double crown = neck + HEAD_SIZE * head;
        double halfHead = HEAD_SIZE / 2.0 * head;
        double halfTorso = TORSO_HALF_WIDTH * body;
        double halfDepth = BODY_HALF_DEPTH * body;
        double limb = LIMB_WIDTH * body;

        Box leftLeg;
        Box rightLeg;
        Box leftFoot;
        Box rightFoot;
        if (stance == BodyStance.SEATED) {
            // Thighs level with the hips, feet forward and slightly apart: the foot is the front end of the reach.
            // 大腿与髋部齐平，双脚向前并略微分开：脚是前伸长度的最前端。
            double reach = LEG_LENGTH * body;
            double ankle = reach * (1.0 - FOOT_SHARE);
            double outer = (LIMB_WIDTH + SEATED_LEG_SPLAY) * body;
            leftLeg = new Box(0.0, hip - limb, -halfDepth, outer, hip + limb / 2.0, ankle);
            rightLeg = new Box(-outer, hip - limb, -halfDepth, 0.0, hip + limb / 2.0, ankle);
            leftFoot = new Box(0.0, hip - limb, ankle, outer, hip + limb / 2.0, reach);
            rightFoot = new Box(-outer, hip - limb, ankle, 0.0, hip + limb / 2.0, reach);
        } else {
            // The leg box runs from the soles to the hip (a sneaking one shortened by the sink); the foot is its bottom
            // share and is set back with it. / 腿箱体从脚底延伸到髋部（潜行时因下沉而变短）；脚是其底部的那一份，并随腿一起后移。
            double back = crouching ? CROUCH_LEG_SETBACK * body : 0.0;
            double ankle = hip * FOOT_SHARE;
            leftLeg = new Box(0.0, ankle, -halfDepth - back, limb, hip, halfDepth - back);
            rightLeg = new Box(-limb, ankle, -halfDepth - back, 0.0, hip, halfDepth - back);
            leftFoot = new Box(0.0, 0.0, -halfDepth - back, limb, ankle, halfDepth - back);
            rightFoot = new Box(-limb, 0.0, -halfDepth - back, 0.0, ankle, halfDepth - back);
        }
        double chestBack = crouching ? CROUCH_CHEST_SETBACK * body : 0.0;
        double abdomenBack = crouching ? CROUCH_ABDOMEN_SETBACK * body : 0.0;
        return List.of(
                new PartBox(BodyPart.HEAD, new Box(-halfHead, neck, -halfHead, halfHead, crown, halfHead)),
                new PartBox(BodyPart.CHEST, new Box(-halfTorso, waist, -halfDepth - chestBack, halfTorso, shoulder,
                        halfDepth - chestBack)),
                new PartBox(BodyPart.ABDOMEN, new Box(-halfTorso, hip, -halfDepth - abdomenBack, halfTorso, waist,
                        halfDepth - abdomenBack)),
                new PartBox(BodyPart.LEFT_ARM, new Box(halfTorso, hip, -halfDepth, halfTorso + limb, shoulder,
                        halfDepth)),
                new PartBox(BodyPart.RIGHT_ARM, new Box(-halfTorso - limb, hip, -halfDepth, -halfTorso, shoulder,
                        halfDepth)),
                new PartBox(BodyPart.LEFT_LEG, leftLeg),
                new PartBox(BodyPart.RIGHT_LEG, rightLeg),
                new PartBox(BodyPart.LEFT_FOOT, leftFoot),
                new PartBox(BodyPart.RIGHT_FOOT, rightFoot));
    }

    /**
     * The vanilla pig model with the player's head where the Pig trait draws it: trunk 10x8x16, legs 4x6x4, the
     * 8x8x8 head above the front of the trunk. The front legs are the arms, the hind legs the legs, and the feet are the
     * bottom {@link #FOOT_SHARE} of the hind legs. / 原版猪模型，玩家头颅位于猪词条绘制它的位置：躯干 10x8x16，腿 4x6x4，
     * 8x8x8 的头位于躯干前部上方。前腿是手臂，后腿是腿，双脚是后腿底部的 {@link #FOOT_SHARE}。
     */
    private static List<PartBox> allFours() {
        double p = ANIMAL_PIXEL;
        double ankle = PIG_LEG_HEIGHT * FOOT_SHARE * p;
        return List.of(
                new PartBox(BodyPart.HEAD, new Box(-4 * p, 12 * p, 2 * p, 4 * p, 20 * p, 10 * p)),
                new PartBox(BodyPart.CHEST, new Box(-5 * p, 6 * p, 0.0, 5 * p, 14 * p, 8 * p)),
                new PartBox(BodyPart.ABDOMEN, new Box(-5 * p, 6 * p, -8 * p, 5 * p, 14 * p, 0.0)),
                new PartBox(BodyPart.LEFT_ARM, new Box(1 * p, 0.0, 3 * p, 5 * p, 6 * p, 7 * p)),
                new PartBox(BodyPart.RIGHT_ARM, new Box(-5 * p, 0.0, 3 * p, -1 * p, 6 * p, 7 * p)),
                new PartBox(BodyPart.LEFT_LEG, new Box(1 * p, ankle, -9 * p, 5 * p, PIG_LEG_HEIGHT * p, -5 * p)),
                new PartBox(BodyPart.RIGHT_LEG, new Box(-5 * p, ankle, -9 * p, -1 * p, PIG_LEG_HEIGHT * p, -5 * p)),
                new PartBox(BodyPart.LEFT_FOOT, new Box(1 * p, 0.0, -9 * p, 5 * p, ankle, -5 * p)),
                new PartBox(BodyPart.RIGHT_FOOT, new Box(-5 * p, 0.0, -9 * p, -1 * p, ankle, -5 * p)));
    }

    /** {@link #resolve(Frame, List, Vec3d, Vec3d)} on the frame and boxes of {@code pose}. / 对 {@code pose} 的坐标系与箱体执行 {@link #resolve(Frame, List, Vec3d, Vec3d)}。 */
    public static Hit resolve(BodyPose pose, Vec3d start, Vec3d end) {
        return resolve(frame(pose), boxes(pose), start, end);
    }

    /**
     * The part the world-space ray {@code start → end} strikes on a body. Never null and never a miss: see the class
     * comment. Among boxes entered at the same distance, and among equally near boxes, the earlier part in
     * {@code boxes} wins.
     * 世界坐标射线 {@code start → end} 击中身体的部位。永不为 null，也永不落空：见类注释。进入距离相同的箱体之间、以及
     * 同样近的箱体之间，{@code boxes} 中靠前的部位优先。
     */
    public static Hit resolve(Frame frame, List<PartBox> boxes, Vec3d start, Vec3d end) {
        Vec3d from = frame.toLocal(start);
        Vec3d to = frame.toLocal(end);

        BodyPart entered = null;
        double entrySquared = 0.0;
        Vec3d entryPoint = from;
        for (PartBox part : boxes) {
            double squared;
            Vec3d point;
            if (part.box().contains(from)) {
                squared = 0.0;
                point = from;
            } else {
                Optional<Vec3d> entry = part.box().raycast(from, to);
                if (entry.isEmpty()) {
                    continue;
                }
                point = entry.get();
                squared = from.squaredDistanceTo(point);
            }
            if (entered == null || squared < entrySquared) {
                entered = part.part();
                entrySquared = squared;
                entryPoint = point;
            }
        }
        if (entered != null) {
            return new Hit(entered, true, entrySquared, frame.toWorld(entryPoint));
        }

        BodyPart nearest = null;
        double gapSquared = 0.0;
        Vec3d nearestPoint = from;
        for (PartBox part : boxes) {
            double along = nearestAlong(from, to, part.box());
            Vec3d point = from.lerp(to, along);
            double squared = gapSquared(point, part.box());
            if (nearest == null || squared < gapSquared) {
                nearest = part.part();
                gapSquared = squared;
                nearestPoint = point;
            }
        }
        if (nearest == null) {
            throw new IllegalArgumentException("a body has no part boxes");
        }
        return new Hit(nearest, false, gapSquared, frame.toWorld(nearestPoint));
    }

    /**
     * Where a ray first enters a body, for a caller that needs "struck or missed": {@code distance} is the length of
     * the ray up to the entry, 0 when it starts inside {@code part}'s box.
     * 射线最先进入身体的位置，供需要“击中或落空”的调用方使用：{@code distance} 为射线到进入点的长度，起点位于 {@code part} 的
     * 箱体内时为 0。
     */
    public record Strike(BodyPart part, double distance) {
    }

    /**
     * The first part box the world-space ray from {@code start} along the unit vector {@code direction} enters within
     * {@code maxDistance}, or null when it enters none. Unlike {@link #resolve} this can miss: it is for rays that
     * decide themselves whether a body is struck (the rays of a blast), not for a hit a weapon has already
     * established. Boxes are closed, so a ray that only touches a face strikes; among boxes entered at the same
     * distance (a start inside two overlapping ones included) the earlier part in {@code boxes} wins.
     * 自 {@code start} 起、沿单位向量 {@code direction} 的世界坐标射线在 {@code maxDistance} 以内最先进入的部位箱体；一个都
     * 没进入时为 null。与 {@link #resolve} 不同，它可以落空：它服务于自行决定是否击中身体的射线（爆炸的射线），而不是武器已经
     * 确认的命中。箱体为闭集，因此仅贴到某一面的射线也算击中；进入距离相同的箱体之间（包括起点同时位于两个重叠箱体内），
     * {@code boxes} 中靠前的部位优先。
     */
    public static @Nullable Strike strike(Frame frame, List<PartBox> boxes, Vec3d start, Vec3d direction, double maxDistance) {
        if (!(maxDistance >= 0.0)) {
            return null;
        }
        Vec3d from = frame.toLocal(start);
        double dx = direction.dotProduct(frame.left());
        double dy = direction.dotProduct(frame.axis());
        double dz = direction.dotProduct(frame.front());
        BodyPart struck = null;
        double nearest = 0.0;
        for (PartBox part : boxes) {
            double entry = entryDistance(part.box(), from, dx, dy, dz, maxDistance);
            if (entry >= 0.0 && (struck == null || entry < nearest)) {
                struck = part.part();
                nearest = entry;
            }
        }
        return struck == null ? null : new Strike(struck, nearest);
    }

    /**
     * The earliest point at which the world-space ray {@code start → end} enters one of {@code boxes}, each grown by
     * {@code margin} on every side, or empty. It answers as vanilla {@link Box#raycast} answers for one box: a box
     * the ray starts inside is not entered ({@link #contains} asks that), so the two together are the body-part twin
     * of vanilla's entity ray tests. Unlike {@link #resolve} it can miss: it is what decides WHETHER a body is hit
     * where the part boxes are the hit volume (health mode).
     * 世界坐标射线 {@code start → end} 最早进入 {@code boxes}（各边均扩大 {@code margin}）之一的点；没有则为空。其回答方式与
     * 原版 {@link Box#raycast} 对单个箱体的回答一致：射线起点所在的箱体不算“进入”（由 {@link #contains} 回答），两者合起来即为
     * 原版实体射线检测的部位版。与 {@link #resolve} 不同，它可以落空：在部位箱体即命中体积之处（健康模式），由它决定身体
     * 是否被命中。
     */
    public static Optional<Vec3d> raycast(Frame frame, List<PartBox> boxes, Vec3d start, Vec3d end, double margin) {
        Vec3d from = frame.toLocal(start);
        Vec3d to = frame.toLocal(end);
        double grow = grow(margin);
        Vec3d nearest = null;
        double nearestSquared = 0.0;
        for (PartBox part : boxes) {
            Optional<Vec3d> entry = part.box().expand(grow).raycast(from, to);
            if (entry.isPresent()) {
                double squared = from.squaredDistanceTo(entry.get());
                if (nearest == null || squared < nearestSquared) {
                    nearest = entry.get();
                    nearestSquared = squared;
                }
            }
        }
        return nearest == null ? Optional.empty() : Optional.of(frame.toWorld(nearest));
    }

    /**
     * Whether the world-space {@code point} lies inside one of {@code boxes}, each grown by {@code margin}: the
     * body-part twin of vanilla's {@link Box#contains} on an entity's box. / 世界坐标点 {@code point} 是否位于
     * {@code boxes}（各扩大 {@code margin}）之一内部：原版对实体箱体调用 {@link Box#contains} 的部位版。
     */
    public static boolean contains(Frame frame, List<PartBox> boxes, Vec3d point, double margin) {
        Vec3d local = frame.toLocal(point);
        double grow = grow(margin);
        for (PartBox part : boxes) {
            if (part.box().expand(grow).contains(local)) {
                return true;
            }
        }
        return false;
    }

    /**
     * The world-space axis-aligned box around each part box, in {@code boxes} order: where a caller can only take
     * axis-aligned boxes (lag-compensated hit volumes, which are swept and grown as boxes), each part is the box that
     * just holds it. On an upright body turned square to an axis they are the part boxes themselves; turned or lying
     * at an angle they are a little larger.
     * 每个部位箱体在世界坐标中的外接轴对齐箱体，按 {@code boxes} 的顺序：调用方只能接受轴对齐箱体时（以箱体形式扫掠并扩大的
     * 延迟补偿命中体积），每个部位用恰好容纳它的箱体表示。直立且正对坐标轴的身体上它们就是部位箱体本身；转向斜角或躺倒时会略大。
     */
    public static List<Box> worldBoxes(Frame frame, List<PartBox> boxes) {
        List<Box> world = new ArrayList<>(boxes.size());
        for (PartBox part : boxes) {
            Box box = part.box();
            double minX = Double.POSITIVE_INFINITY;
            double minY = Double.POSITIVE_INFINITY;
            double minZ = Double.POSITIVE_INFINITY;
            double maxX = Double.NEGATIVE_INFINITY;
            double maxY = Double.NEGATIVE_INFINITY;
            double maxZ = Double.NEGATIVE_INFINITY;
            for (int corner = 0; corner < 8; corner++) {
                Vec3d point = frame.toWorld(
                        (corner & 1) == 0 ? box.minX : box.maxX,
                        (corner & 2) == 0 ? box.minY : box.maxY,
                        (corner & 4) == 0 ? box.minZ : box.maxZ);
                minX = Math.min(minX, point.x);
                minY = Math.min(minY, point.y);
                minZ = Math.min(minZ, point.z);
                maxX = Math.max(maxX, point.x);
                maxY = Math.max(maxY, point.y);
                maxZ = Math.max(maxZ, point.z);
            }
            world.add(new Box(minX, minY, minZ, maxX, maxY, maxZ));
        }
        return world;
    }

    /**
     * The sphere around every part box of a body in world space, as {@code {x, y, z, radius}}: a cheap test of
     * whether anything can reach the body at all. / 包住某个身体全部部位箱体的世界坐标球，形如 {@code {x, y, z, radius}}：
     * 用于廉价地判断是否有东西可能够到这个身体。
     */
    public static double[] boundingSphere(Frame frame, List<PartBox> boxes) {
        double minX = Double.POSITIVE_INFINITY;
        double minY = Double.POSITIVE_INFINITY;
        double minZ = Double.POSITIVE_INFINITY;
        double maxX = Double.NEGATIVE_INFINITY;
        double maxY = Double.NEGATIVE_INFINITY;
        double maxZ = Double.NEGATIVE_INFINITY;
        for (PartBox part : boxes) {
            Box box = part.box();
            minX = Math.min(minX, box.minX);
            minY = Math.min(minY, box.minY);
            minZ = Math.min(minZ, box.minZ);
            maxX = Math.max(maxX, box.maxX);
            maxY = Math.max(maxY, box.maxY);
            maxZ = Math.max(maxZ, box.maxZ);
        }
        if (boxes.isEmpty()) {
            throw new IllegalArgumentException("a body has no part boxes");
        }
        Vec3d centre = frame.toWorld((minX + maxX) / 2.0, (minY + maxY) / 2.0, (minZ + maxZ) / 2.0);
        double x = (maxX - minX) / 2.0;
        double y = (maxY - minY) / 2.0;
        double z = (maxZ - minZ) / 2.0;
        return new double[] {centre.x, centre.y, centre.z, Math.sqrt(x * x + y * y + z * z)};
    }

    /**
     * Slab test of the ray {@code from + t × (dx, dy, dz)}, {@code 0 ≤ t ≤ maxDistance}, against a closed box: the
     * {@code t} at which it enters (0 when it starts inside), or -1 when it misses.
     * 射线 {@code from + t × (dx, dy, dz)}（{@code 0 ≤ t ≤ maxDistance}）与闭箱体的平板相交检测：返回进入时的 {@code t}
     * （起点在内为 0），未相交时返回 -1。
     */
    private static double entryDistance(Box box, Vec3d from, double dx, double dy, double dz, double maxDistance) {
        double enter = 0.0;
        double exit = maxDistance;
        for (int axis = 0; axis < 3; axis++) {
            double start = axis == 0 ? from.x : axis == 1 ? from.y : from.z;
            double delta = axis == 0 ? dx : axis == 1 ? dy : dz;
            double min = axis == 0 ? box.minX : axis == 1 ? box.minY : box.minZ;
            double max = axis == 0 ? box.maxX : axis == 1 ? box.maxY : box.maxZ;
            if (delta == 0.0) {
                if (start < min || start > max) {
                    return -1.0;
                }
            } else {
                double a = (min - start) / delta;
                double b = (max - start) / delta;
                enter = Math.max(enter, Math.min(a, b));
                exit = Math.min(exit, Math.max(a, b));
                if (enter > exit) {
                    return -1.0;
                }
            }
        }
        return enter;
    }

    /**
     * Squared distance from a point to a box, 0 inside it. / 点到箱体的平方距离，在箱体内为 0。
     */
    static double gapSquared(Vec3d point, Box box) {
        double x = Math.max(Math.max(box.minX - point.x, point.x - box.maxX), 0.0);
        double y = Math.max(Math.max(box.minY - point.y, point.y - box.maxY), 0.0);
        double z = Math.max(Math.max(box.minZ - point.z, point.z - box.maxZ), 0.0);
        return x * x + y * y + z * z;
    }

    /**
     * The fraction {@code 0..1} of the segment at which it is nearest to the box. The distance from a point moving
     * along a line to a convex box is convex in the fraction, so a ternary search finds it.
     * 线段上离箱体最近处所对应的比例 {@code 0..1}。沿直线移动的点到凸箱体的距离是该比例的凸函数，因此可用三分法求得。
     */
    private static double nearestAlong(Vec3d from, Vec3d to, Box box) {
        double low = 0.0;
        double high = 1.0;
        for (int step = 0; step < NEAREST_SEARCH_STEPS; step++) {
            double third = (high - low) / 3.0;
            double a = low + third;
            double b = high - third;
            if (gapSquared(from.lerp(to, a), box) <= gapSquared(from.lerp(to, b), box)) {
                high = b;
            } else {
                low = a;
            }
        }
        return (low + high) / 2.0;
    }

    private static double scale(double scale) {
        return Double.isFinite(scale) && scale > 0.0 ? scale : 1.0;
    }

    private static double grow(double margin) {
        return Double.isFinite(margin) ? Math.max(0.0, margin) : 0.0;
    }
}
