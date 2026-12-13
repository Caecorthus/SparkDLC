package dev.caecorthus.sparkdlc.gametest;

import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.hitbox.BodyHitboxRules;
import dev.caecorthus.sparkdlc.health.hitbox.BodyHitboxes;
import dev.caecorthus.sparkdlc.health.hitbox.BodyPartHit;
import dev.caecorthus.sparkdlc.health.hitbox.BodyPose;
import dev.caecorthus.sparkdlc.health.hitbox.BodyStance;
import dev.caecorthus.sparkdlc.health.hitbox.BodyYawRules;
import dev.caecorthus.sparkdlc.trait.global.GlobalTraitService;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;

import java.util.List;

/**
 * The body-part hitboxes: the nine boxes of every stance (each foot the far tenth of its leg), the part a ray names on a standing, turned and lying
 * body, the body yaw recomputed from movement, and the same answers read from a real player entity. The expected
 * numbers come from the vanilla player model (32 px drawn 1.875 blocks tall) and the Minecraft yaw convention
 * (yaw 0 faces +Z, yaw 90 faces -X, a player facing +Z has its left hand towards +X), not from the code under test.
 * 部位命中箱：每种姿势的九个箱体（每只脚是所在腿末端的十分之一），射线在站立、转身与躺卧的身体上给出的部位，依据位移重新推算的身体偏航角，以及从真实玩家
 * 实体读出的相同结果。期望数值来自原版玩家模型（32 像素绘制为 1.875 格高）与 Minecraft 的偏航角约定（偏航角 0 朝 +Z，
 * 90 朝 -X，面朝 +Z 的玩家左手在 +X 一侧），而非被测代码。
 */
public final class BodyHitboxGameTest implements FabricGameTest {
    /** One pixel of the player model at scale 1. / 1 倍缩放下玩家模型的一个像素。 */
    private static final double PX = 1.875 / 32.0;
    private static final double EPS = 1.0e-9;
    /**
     * For values that went through a non-cardinal rotation or the nearest-point search.
     * 用于经过非正交旋转或最近点搜索的数值。
     */
    private static final double NEAR = 1.0e-6;
    /** How far in front of and behind the body a test ray starts and ends. / 测试射线在身体前后起止的距离。 */
    private static final double REACH = 3.0;

    private record Ray(Vec3d start, Vec3d end) {
        Ray reversed() {
            return new Ray(end, start);
        }
    }

    /**
     * A point on the body to aim at: sideways towards the player's left, and up from the soles.
     * 身体上的瞄准点：朝玩家左侧的横向偏移，以及距脚底的高度。
     */
    private record Aim(String name, double left, double up, BodyPart part) {
    }

    private static final List<Aim> STANDING_AIMS = List.of(
            new Aim("head", 0.0, 28 * PX, BodyPart.HEAD),
            new Aim("chest", 0.0, 20 * PX, BodyPart.CHEST),
            new Aim("abdomen", 0.0, 14.5 * PX, BodyPart.ABDOMEN),
            new Aim("left arm", 6 * PX, 18 * PX, BodyPart.LEFT_ARM),
            new Aim("right arm", -6 * PX, 18 * PX, BodyPart.RIGHT_ARM),
            new Aim("left leg", 2 * PX, 6 * PX, BodyPart.LEFT_LEG),
            new Aim("right leg", -2 * PX, 6 * PX, BodyPart.RIGHT_LEG),
            new Aim("left foot", 2 * PX, 0.5 * PX, BodyPart.LEFT_FOOT),
            new Aim("right foot", -2 * PX, 0.5 * PX, BodyPart.RIGHT_FOOT));
    /** A standing adult's ankle: a tenth of the 12 px leg. / 站立成人的脚踝：12 像素腿长的十分之一。 */
    private static final double ANKLE = 1.2 * PX;

    /**
     * Every stance has nine non-empty boxes in {@link BodyPart} order with the left parts on positive x, mirrored by
     * the right ones. Standing at scale 1 they are the player model: crown 1.875, neck 1.40625, hip 0.703125, soles
     * 0, the ankle a tenth of the leg (1.2 px) up, the abdomen the lower four tenths (4.8 px) of the torso, arms out to 0.46875. Scale 0.5 halves every coordinate (the animal
     * body ignores scale), and a child keeps the total height with a head one third of it.
     * 每种姿势都有九个非空箱体，按 {@link BodyPart} 顺序排列，左侧部位位于 x 正向，并与右侧部位镜像对称。1 倍缩放站立时即为
     * 玩家模型：头顶 1.875，颈部 1.40625，髋部 0.703125，脚底 0，脚踝在腿长十分之一（1.2 像素）处，腹部为躯干下方的十分之四（4.8 像素），手臂外沿到 0.46875。0.5 倍缩放使
     * 所有坐标减半（动物身体忽略缩放）；幼体总高度不变，头占其三分之一。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theBoxesOfEveryStanceFollowThePlayerModel(TestContext context) {
        for (BodyStance stance : BodyStance.values()) {
            List<BodyHitboxRules.PartBox> boxes = BodyHitboxRules.boxes(stance, false, 1.0);
            check(boxes.size() == BodyPart.values().length, stance + " has " + boxes.size() + " boxes");
            for (BodyPart part : BodyPart.values()) {
                BodyHitboxRules.PartBox box = boxes.get(part.ordinal());
                check(box.part() == part, stance + ": box " + part.ordinal() + " is " + box.part());
                check(box.box().getLengthX() > 0 && box.box().getLengthY() > 0 && box.box().getLengthZ() > 0,
                        stance + ": " + part.id() + " is empty: " + box.box());
            }
            checkMirrored(stance, box(boxes, BodyPart.LEFT_ARM), box(boxes, BodyPart.RIGHT_ARM));
            checkMirrored(stance, box(boxes, BodyPart.LEFT_LEG), box(boxes, BodyPart.RIGHT_LEG));
            checkMirrored(stance, box(boxes, BodyPart.LEFT_FOOT), box(boxes, BodyPart.RIGHT_FOOT));
        }

        List<BodyHitboxRules.PartBox> standing = BodyHitboxRules.boxes(BodyStance.STANDING, false, 1.0);
        Box head = box(standing, BodyPart.HEAD);
        Box chest = box(standing, BodyPart.CHEST);
        Box abdomen = box(standing, BodyPart.ABDOMEN);
        Box leftArm = box(standing, BodyPart.LEFT_ARM);
        Box rightArm = box(standing, BodyPart.RIGHT_ARM);
        Box leftLeg = box(standing, BodyPart.LEFT_LEG);
        Box rightLeg = box(standing, BodyPart.RIGHT_LEG);
        checkNear(head.maxY, 1.875, "standing crown");
        checkNear(head.minY, 1.40625, "standing head bottom");
        checkNear(head.minX, -4 * PX, "standing head right face");
        checkNear(head.maxX, 4 * PX, "standing head left face");
        checkNear(head.minZ, -4 * PX, "standing head back face");
        checkNear(head.maxZ, 4 * PX, "standing head front face");
        checkNear(chest.maxY, 1.40625, "standing chest top (neck)");
        checkNear(chest.minY, 16.8 * PX, "standing chest bottom (4.8 px above the hip)");
        checkNear(abdomen.maxY, 16.8 * PX, "standing abdomen top");
        checkNear(chest.getLengthY() * 4.0, abdomen.getLengthY() * 6.0, "chest to abdomen is 6:4");
        checkNear(abdomen.minY, 0.703125, "standing abdomen bottom (hip)");
        check(chest.minY >= abdomen.maxY - EPS, "the chest sits above the abdomen: " + chest + " / " + abdomen);
        for (Box torso : List.of(chest, abdomen)) {
            checkNear(torso.minX, -4 * PX, "standing torso right side");
            checkNear(torso.maxX, 4 * PX, "standing torso left side");
        }
        checkNear(leftArm.minX, 4 * PX, "standing left arm inner side");
        checkNear(leftArm.maxX, 0.46875, "standing left arm outer side");
        checkNear(rightArm.minX, -0.46875, "standing right arm outer side");
        checkNear(leftArm.maxY, 1.40625, "standing shoulder");
        checkNear(leftArm.minY, 0.703125, "standing hand");
        checkNear(leftLeg.minY, ANKLE, "standing left leg bottom (ankle)");
        checkNear(rightLeg.minY, ANKLE, "standing right leg bottom (ankle)");
        checkNear(leftLeg.maxY, 0.703125, "standing left leg top (hip)");
        checkNear(leftLeg.minX, 0.0, "standing left leg inner side");
        checkNear(leftLeg.maxX, 4 * PX, "standing left leg outer side");
        for (BodyPart foot : List.of(BodyPart.LEFT_FOOT, BodyPart.RIGHT_FOOT)) {
            Box box = box(standing, foot);
            checkNear(box.minY, 0.0, "standing " + foot.id() + " sole");
            checkNear(box.maxY, ANKLE, "standing " + foot.id() + " top (ankle)");
            checkNear(box.getLengthX(), 4 * PX, "standing " + foot.id() + " width");
            checkNear(box.getLengthZ(), 4 * PX, "standing " + foot.id() + " depth");
        }
        checkNear(box(standing, BodyPart.LEFT_FOOT).minX, 0.0, "standing left foot inner side");

        for (BodyStance stance : BodyStance.values()) {
            List<BodyHitboxRules.PartBox> full = BodyHitboxRules.boxes(stance, false, 1.0);
            List<BodyHitboxRules.PartBox> half = BodyHitboxRules.boxes(stance, false, 0.5);
            double factor = stance == BodyStance.ALL_FOURS ? 1.0 : 0.5;
            for (BodyPart part : BodyPart.values()) {
                checkSameBox(box(half, part), scaled(box(full, part), factor),
                        stance + " " + part.id() + " at scale 0.5");
            }
        }

        List<BodyHitboxRules.PartBox> child = BodyHitboxRules.boxes(BodyStance.STANDING, true, 1.0);
        Box childHead = box(child, BodyPart.HEAD);
        checkNear(childHead.maxY, 1.875, "child crown");
        checkNear(childHead.getLengthY(), 1.875 / 3.0, "child head height");
        checkNear(box(child, BodyPart.LEFT_FOOT).minY, 0.0, "child sole");
        checkNear(box(child, BodyPart.LEFT_FOOT).maxY, ANKLE * 8.0 / 9.0, "child ankle (a tenth of its 8/9 leg)");
        checkNear(box(child, BodyPart.LEFT_LEG).minY, ANKLE * 8.0 / 9.0, "child leg bottom");
        checkNear(box(child, BodyPart.CHEST).maxY, childHead.minY, "child neck");
        context.complete();
    }

    /**
     * Crouching: the whole body sinks 2/16 block and the head a further 4.2 px, so the crown lands on the 1.5-block
     * sneaking box and the hip at 0.578125; the head keeps its 8 px, the feet still start at 0 and end a tenth of the
     * 0.578125 leg up, and legs, feet and abdomen sit 4 px, the chest 1.5 px, behind the shoulders. Seated: the trunk
     * is the standing one, the legs reach 12 px forward, from 4 px below to 2 px above the hip, the foot the front
     * 1.2 px of that reach; in that overlap a shot from behind is the abdomen's, one from the front a foot's (the
     * soles face it). All fours: head in front, chest ahead of the abdomen, hind legs behind the front legs, the feet
     * the bottom tenth (0.6 px) of the hind legs.
     * 下蹲：整个身体下沉 2/16 格，头部再下移 4.2 像素，因此头顶落在 1.5 格高的潜行碰撞箱上，髋部位于 0.578125；头保持 8
     * 像素，脚仍从 0 起、止于 0.578125 腿长的十分之一处，腿、脚与腹部位于肩部后方 4 像素，胸部在后方 1.5 像素。坐姿：躯干与
     * 站立时相同，双腿向前伸出 12 像素，上下范围为髋部以下 4 像素到以上 2 像素，脚是前伸长度最前端的 1.2 像素；在该重叠高度，
     * 从背后射来的属于腹部，从正面射来的属于脚（脚底朝向射线）。四足：头在前，胸在腹之前，后腿在前腿之后，双脚是后腿底部的
     * 十分之一（0.6 像素）。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void crouchingSeatedAndAllFoursRearrangeTheBoxes(TestContext context) {
        List<BodyHitboxRules.PartBox> standing = BodyHitboxRules.boxes(BodyStance.STANDING, false, 1.0);

        List<BodyHitboxRules.PartBox> crouching = BodyHitboxRules.boxes(BodyStance.CROUCHING, false, 1.0);
        Box head = box(crouching, BodyPart.HEAD);
        check(Math.abs(head.maxY - 1.5) < 0.01, "the crouching crown lands on the 1.5 sneaking box: " + head.maxY);
        checkNear(head.maxY, (32 - 4.2) * PX - 0.125, "crouching crown");
        check(head.maxY < box(standing, BodyPart.HEAD).maxY, "crouching lowers the crown: " + head.maxY);
        checkNear(head.getLengthX(), 8 * PX, "crouching head width");
        checkNear(head.getLengthY(), 8 * PX, "crouching head height");
        checkNear(head.getLengthZ(), 8 * PX, "crouching head depth");
        checkNear(head.getCenter().z, 0.0, "crouching head centre z");
        checkNear(box(crouching, BodyPart.ABDOMEN).minY, 0.578125, "crouching hip");
        checkNear(box(crouching, BodyPart.CHEST).maxY, head.minY, "crouching neck");
        checkNear(box(crouching, BodyPart.CHEST).getCenter().z, -1.5 * PX, "crouching chest centre z");
        checkNear(box(crouching, BodyPart.ABDOMEN).getCenter().z, -4 * PX, "crouching abdomen centre z");
        for (BodyPart leg : List.of(BodyPart.LEFT_LEG, BodyPart.RIGHT_LEG)) {
            Box box = box(crouching, leg);
            checkNear(box.minY, 0.0578125, "crouching " + leg.id() + " bottom (ankle)");
            checkNear(box.maxY, 0.578125, "crouching " + leg.id() + " top (hip)");
            checkNear(box.getCenter().z, -4 * PX, "crouching " + leg.id() + " centre z");
            check(box.getCenter().z < head.getCenter().z, "crouching " + leg.id() + " sits behind the shoulders");
        }
        for (BodyPart foot : List.of(BodyPart.LEFT_FOOT, BodyPart.RIGHT_FOOT)) {
            Box box = box(crouching, foot);
            checkNear(box.minY, 0.0, "crouching " + foot.id() + " sole");
            checkNear(box.maxY, 0.0578125, "crouching " + foot.id() + " top (ankle)");
            checkNear(box.getCenter().z, -4 * PX, "crouching " + foot.id() + " centre z (set back with the leg)");
        }

        List<BodyHitboxRules.PartBox> seated = BodyHitboxRules.boxes(BodyStance.SEATED, false, 1.0);
        for (BodyPart trunk : List.of(BodyPart.HEAD, BodyPart.CHEST, BodyPart.ABDOMEN, BodyPart.LEFT_ARM,
                BodyPart.RIGHT_ARM)) {
            checkSameBox(box(seated, trunk), box(standing, trunk), "seated " + trunk.id());
        }
        double hip = box(seated, BodyPart.ABDOMEN).minY;
        checkNear(hip, 12 * PX, "seated hip");
        for (BodyPart leg : List.of(BodyPart.LEFT_LEG, BodyPart.RIGHT_LEG)) {
            Box box = box(seated, leg);
            checkNear(box.maxZ, 10.8 * PX, "seated " + leg.id() + " reach (up to the ankle)");
            check(box.maxZ > box(seated, BodyPart.CHEST).maxZ && box.maxZ > box(seated, BodyPart.ABDOMEN).maxZ,
                    "seated " + leg.id() + " reaches forward of the trunk: " + box);
            checkNear(box.maxY, hip + 2 * PX, "seated " + leg.id() + " top");
            checkNear(box.minY, hip - 4 * PX, "seated " + leg.id() + " bottom");
        }
        for (BodyPart foot : List.of(BodyPart.LEFT_FOOT, BodyPart.RIGHT_FOOT)) {
            Box box = box(seated, foot);
            checkNear(box.minZ, 10.8 * PX, "seated " + foot.id() + " back (the ankle)");
            checkNear(box.maxZ, 12 * PX, "seated " + foot.id() + " front (the reach)");
            checkNear(box.maxY, hip + 2 * PX, "seated " + foot.id() + " top");
            checkNear(box.minY, hip - 4 * PX, "seated " + foot.id() + " bottom");
            checkNear(box.getLengthX(), 8 * PX, "seated " + foot.id() + " width (splayed like its leg)");
        }
        Vec3d feet = new Vec3d(4.5, 80.0, 9.25);
        BodyPose seatedPose = new BodyPose(BodyStance.SEATED, false, feet, 0.0F, 0.0F, 1.0);
        for (Aim aim : List.of(new Aim("left thigh", 2 * PX, 13 * PX, BodyPart.LEFT_FOOT),
                new Aim("right thigh", -2 * PX, 13 * PX, BodyPart.RIGHT_FOOT))) {
            Ray front = frontRay(feet, 0, aim.left(), aim.up());
            BodyHitboxRules.Hit fromFront = resolve(seatedPose, front);
            checkDirect(fromFront, aim.part(), "seated, from the front at the " + aim.name());
            checkNear(fromFront.distanceSquared(), square(REACH - 12 * PX), NEAR, "seated front entry distance");
            checkDirect(resolve(seatedPose, front.reversed()), BodyPart.ABDOMEN,
                    "seated, from behind at the " + aim.name());
        }

        List<BodyHitboxRules.PartBox> allFours = BodyHitboxRules.boxes(BodyStance.ALL_FOURS, false, 1.0);
        Box pigHead = box(allFours, BodyPart.HEAD);
        check(pigHead.getCenter().z > 0.0, "the head of a body on all fours is in front: " + pigHead);
        check(pigHead.maxZ >= box(allFours, BodyPart.CHEST).maxZ - EPS, "nothing of the trunk is ahead of the head");
        check(box(allFours, BodyPart.CHEST).minZ >= box(allFours, BodyPart.ABDOMEN).maxZ - EPS,
                "on all fours the chest is the front half of the trunk");
        check(box(allFours, BodyPart.LEFT_LEG).maxZ <= box(allFours, BodyPart.LEFT_ARM).minZ + EPS
                        && box(allFours, BodyPart.RIGHT_LEG).maxZ <= box(allFours, BodyPart.RIGHT_ARM).minZ + EPS,
                "on all fours the hind legs (the legs) are behind the front legs (the arms)");
        for (BodyPart side : List.of(BodyPart.LEFT_LEG, BodyPart.RIGHT_LEG)) {
            BodyPart foot = side == BodyPart.LEFT_LEG ? BodyPart.LEFT_FOOT : BodyPart.RIGHT_FOOT;
            checkNear(box(allFours, side).minY, 0.6 / 16.0, "all fours " + side.id() + " bottom (ankle)");
            checkNear(box(allFours, side).maxY, 6.0 / 16.0, "all fours " + side.id() + " top");
            checkNear(box(allFours, foot).minY, 0.0, "all fours " + foot.id() + " sole");
            checkNear(box(allFours, foot).maxY, 0.6 / 16.0, "all fours " + foot.id() + " top");
            checkNear(box(allFours, foot).minZ, box(allFours, side).minZ, "all fours " + foot.id() + " under its leg");
            checkNear(box(allFours, foot).maxX, box(allFours, side).maxX, "all fours " + foot.id() + " under its leg");
        }
        check(box(allFours, BodyPart.LEFT_ARM).minY == 0.0, "the front legs stay whole arms down to the ground");
        for (BodyPart part : BodyPart.values()) {
            checkSameBox(box(BodyHitboxRules.boxes(BodyStance.ALL_FOURS, true, 1.0), part), box(allFours, part),
                    "all fours " + part.id() + " as a child");
        }
        context.complete();
    }

    /**
     * A sneaking Childish player at its real scale 0.75 is the vanilla baby biped (head parts scaled 0.75 and moved
     * 16 px down inside that scale, body parts scaled 0.5 and moved 24 px down) filled by 32/18 to the adult height,
     * drawn 2/16 × 0.75 block lower as a whole. Vanilla's sneaking {@code head.pivotY} 4.2 is applied inside the head
     * transform, so the head drops 4.2 × 4/3 px, while the torso and arms keep the adult's shoulder line (the head
     * pivot) in the body transform, 4.2 × 8/9 px lower: the head sinks into the shoulders. Every body part is the
     * adult layout at 8/9; the head no longer pokes 0.082 block above the drawn one, and its crown stays under the
     * 1.125-block sneaking box. A ray in that band hits what is drawn there.
     * 潜行的幼稚玩家在其真实缩放 0.75 下即原版幼体双足模型（头部部件缩放 0.75 并在该缩放内下移 16 像素，身体部件缩放 0.5
     * 并下移 24 像素），再按 32/18 填充到成人高度，整体下移 2/16 × 0.75 格。原版潜行的 {@code head.pivotY} 4.2 作用于头部
     * 变换内，因此头下移 4.2 × 4/3 像素，而躯干与手臂在身体变换内保持成人的肩线（头部支点），下移 4.2 × 8/9 像素：头陷入
     * 肩部。每个身体部位都是成人布局乘以 8/9；头不再比绘制的高出 0.082 格，头顶仍低于 1.125 格的潜行碰撞箱。该区间内的
     * 射线命中画面上画在那里的部位。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aSneakingChildMatchesTheBabyModel(TestContext context) {
        double scale = 0.75;
        double sink = 2.0 / 16.0 * scale;
        double fill = 32.0 / (8.0 * 0.75 + 24.0 * 0.5);
        double headPx = PX * scale * 0.75 * fill;
        double bodyPx = PX * scale * 0.5 * fill;
        List<BodyHitboxRules.PartBox> boxes = BodyHitboxRules.boxes(BodyStance.CROUCHING, true, scale);
        Box head = box(boxes, BodyPart.HEAD);
        Box chest = box(boxes, BodyPart.CHEST);
        Box abdomen = box(boxes, BodyPart.ABDOMEN);

        checkNear(head.minY, babyHeight(0.75, 16.0, 4.2, scale) - sink, "sneaking child head bottom");
        checkNear(head.maxY, babyHeight(0.75, 16.0, 4.2 - 8.0, scale) - sink, "sneaking child crown");
        checkNear(head.minY, 0.59765625, "sneaking child head bottom in blocks");
        checkNear(head.maxY, 1.06640625, "sneaking child crown in blocks");
        check(head.maxY < 1.5 * scale, "the sneaking child's crown stays inside its sneaking box: " + head.maxY);
        checkNear(head.getLengthX(), 8 * headPx, "sneaking child head width");
        checkNear(head.getLengthZ(), 8 * headPx, "sneaking child head depth");
        checkNear(head.getCenter().z, 0.0, "sneaking child head centre z");

        double shoulder = babyHeight(0.5, 24.0, 4.2, scale) - sink;
        double hip = babyHeight(0.5, 24.0, 12.0, scale) - sink;
        check(head.minY < shoulder, "the sneaking child's head sinks into its shoulders: " + head.minY);
        checkNear(chest.maxY, shoulder, "sneaking child chest top (shoulder line)");
        checkNear(chest.maxY, 0.6796875, "sneaking child shoulder line in blocks");
        checkNear(abdomen.minY, hip, "sneaking child hip");
        checkNear(chest.minY, hip + (shoulder - hip) * 0.4, "sneaking child waist");
        checkNear(chest.getCenter().z, -1.5 * bodyPx, "sneaking child chest centre z");
        checkNear(abdomen.getCenter().z, -4 * bodyPx, "sneaking child abdomen centre z");
        for (BodyPart arm : List.of(BodyPart.LEFT_ARM, BodyPart.RIGHT_ARM)) {
            Box box = box(boxes, arm);
            checkNear(box.maxY, shoulder, "sneaking child " + arm.id() + " top");
            checkNear(box.minY, hip, "sneaking child " + arm.id() + " bottom");
            checkNear(box.getLengthX(), 4 * bodyPx, "sneaking child " + arm.id() + " width");
        }
        for (BodyPart leg : List.of(BodyPart.LEFT_LEG, BodyPart.RIGHT_LEG)) {
            Box box = box(boxes, leg);
            checkNear(box.minY, hip * 0.1, "sneaking child " + leg.id() + " bottom (ankle)");
            checkNear(box.maxY, hip, "sneaking child " + leg.id() + " top (hip)");
            checkNear(box.getCenter().z, -4 * bodyPx, "sneaking child " + leg.id() + " centre z");
        }
        for (BodyPart foot : List.of(BodyPart.LEFT_FOOT, BodyPart.RIGHT_FOOT)) {
            Box box = box(boxes, foot);
            checkNear(box.minY, 0.0, "sneaking child " + foot.id() + " sole");
            checkNear(box.maxY, hip * 0.1, "sneaking child " + foot.id() + " top (a tenth of the drawn leg)");
            checkNear(box.getCenter().z, -4 * bodyPx, "sneaking child " + foot.id() + " centre z");
        }
        // Every body part is the adult crouching one, lifted by the sink, at 8/9, lowered again.
        // 每个身体部位都是成人下蹲部位抬起下沉量、乘以 8/9、再降回。
        List<BodyHitboxRules.PartBox> adult = BodyHitboxRules.boxes(BodyStance.CROUCHING, false, scale);
        for (BodyPart part : BodyPart.values()) {
            if (part == BodyPart.HEAD) {
                continue;
            }
            Box expected = scaled(box(adult, part).offset(0.0, sink, 0.0), 8.0 / 9.0).offset(0.0, -sink, 0.0);
            Box actual = box(boxes, part);
            if (part == BodyPart.LEFT_LEG || part == BodyPart.RIGHT_LEG) {
                // The legs are cut at the soles, which do not sink, and lose their bottom tenth to the feet.
                // 腿在脚底处截断（脚底不下沉），底部的十分之一归脚。
                expected = new Box(expected.minX, hip * 0.1, expected.minZ, expected.maxX, expected.maxY,
                        expected.maxZ);
            } else if (part == BodyPart.LEFT_FOOT || part == BodyPart.RIGHT_FOOT) {
                expected = new Box(expected.minX, 0.0, expected.minZ, expected.maxX, hip * 0.1, expected.maxZ);
            }
            checkSameBox(actual, expected, "sneaking child " + part.id() + " is the adult one at 8/9");
        }

        Vec3d feet = new Vec3d(-2.5, 70.0, 6.5);
        BodyPose pose = new BodyPose(BodyStance.CROUCHING, true, feet, 0.0F, 0.0F, scale);
        double band = (head.minY + chest.maxY) / 2.0;
        BodyHitboxRules.Hit low = resolve(pose, frontRay(feet, 0, 0.0, band));
        checkDirect(low, BodyPart.HEAD, "a sneaking child's chin, from the front");
        checkNear(low.distanceSquared(), square(REACH - 4 * headPx), NEAR, "entry into the sneaking child's face");
        // Halfway up the 0.082 block the head used to poke above the drawn crown. / 头部曾高出绘制头顶的 0.082 格的中点。
        double aboveCrown = head.maxY + 0.041;
        checkNearMiss(resolve(pose, frontRay(feet, 0, 0.0, aboveCrown)), BodyPart.HEAD, aboveCrown - head.maxY,
                "above the sneaking child's drawn crown");
        context.complete();
    }

    /**
     * Each foot is the far tenth of its leg (owner 2026-12-01) in every stance, worked out from the model: standing,
     * lying and gliding the leg is 12 px from the soles, the foot its bottom 1.2 px; sneaking the drawn leg is the
     * 0.578125 left above the soles, the foot its bottom 0.0578125, set back 4 px with the leg; seated the leg
     * reaches 12 px forward and the foot is its front 1.2 px; a child's leg is 12 × 8/9 px; on all fours the hind
     * legs are 6 animal px and the feet their bottom 0.6 px, while the front legs (the arms) keep no foot. In each,
     * a ray from the side at the middle of the foot (ankle height) enters the foot and one at the middle of the rest of
     * the leg (the shin) enters the leg, on either side, also in a turned or pitched frame.
     * 任何姿势下每只脚都是所在腿末端的十分之一（所有者 2026-12-01），依据模型算出：站立、躺卧与滑翔时腿自脚底起 12 像素，
     * 脚是其底部的 1.2 像素；潜行时绘制的腿是脚底以上剩下的 0.578125，脚是其底部的 0.0578125，并随腿后移 4 像素；坐姿时腿向前
     * 伸出 12 像素，脚是其前端的 1.2 像素；幼体的腿为 12 × 8/9 像素；四足时后腿高 6 个动物像素，双脚是其底部的 0.6 像素，
     * 前腿（手臂）没有脚。每种情况下，从侧面射向脚中部（脚踝高度）的射线进入脚，射向腿其余部分中部（小腿）的射线进入腿，
     * 左右两侧皆然，在转身或俯仰的坐标系中亦然。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void eachFootIsTheFarTenthOfItsLeg(TestContext context) {
        double animal = 1.0 / 16.0;
        // {stance, child, leg length along the leg (blocks), set-back z of the leg centre (blocks)}
        // {姿势、是否幼体、沿腿方向的腿长（格）、腿中心的后移 z（格）}
        Object[][] upright = {
                {BodyStance.STANDING, false, 12 * PX, 0.0},
                {BodyStance.PRONE, false, 12 * PX, 0.0},
                {BodyStance.GLIDING, false, 12 * PX, 0.0},
                {BodyStance.SUPINE, false, 12 * PX, 0.0},
                {BodyStance.CROUCHING, false, 12 * PX - 0.125, -4 * PX},
                {BodyStance.STANDING, true, 12 * PX * 8.0 / 9.0, 0.0},
        };
        Vec3d feet = new Vec3d(3.5, 66.0, -11.25);
        for (Object[] row : upright) {
            BodyStance stance = (BodyStance) row[0];
            boolean child = (boolean) row[1];
            double leg = (double) row[2];
            double back = (double) row[3];
            List<BodyHitboxRules.PartBox> boxes = BodyHitboxRules.boxes(stance, child, 1.0);
            String what = stance + (child ? " child" : "");
            for (BodyPart side : List.of(BodyPart.LEFT_LEG, BodyPart.RIGHT_LEG)) {
                BodyPart foot = side == BodyPart.LEFT_LEG ? BodyPart.LEFT_FOOT : BodyPart.RIGHT_FOOT;
                Box legBox = box(boxes, side);
                Box footBox = box(boxes, foot);
                checkNear(footBox.minY, 0.0, what + " " + foot.id() + " sole");
                checkNear(footBox.maxY, leg * 0.1, what + " " + foot.id() + " top (ankle)");
                checkNear(legBox.minY, leg * 0.1, what + " " + side.id() + " bottom (ankle)");
                checkNear(legBox.maxY, leg, what + " " + side.id() + " top (hip)");
                checkNear(footBox.getCenter().z, back, what + " " + foot.id() + " centre z");
                checkSameBox(new Box(footBox.minX, 0.0, footBox.minZ, footBox.maxX, 0.0, footBox.maxZ),
                        new Box(legBox.minX, 0.0, legBox.minZ, legBox.maxX, 0.0, legBox.maxZ),
                        what + " " + foot.id() + " is under its leg");
            }
            for (float pitch : new float[] {0.0F, 30.0F}) {
                BodyPose pose = new BodyPose(stance, child, feet, 270.0F, pitch, 1.0);
                checkSideRays(pose, leg * 0.05, (leg * 0.1 + leg) / 2.0, back, "y", what + " pitch " + pitch);
            }
        }

        List<BodyHitboxRules.PartBox> seated = BodyHitboxRules.boxes(BodyStance.SEATED, false, 1.0);
        for (BodyPart side : List.of(BodyPart.LEFT_LEG, BodyPart.RIGHT_LEG)) {
            BodyPart foot = side == BodyPart.LEFT_LEG ? BodyPart.LEFT_FOOT : BodyPart.RIGHT_FOOT;
            checkNear(box(seated, foot).maxZ, 12 * PX, "seated " + foot.id() + " toe (the reach)");
            checkNear(box(seated, foot).minZ, 10.8 * PX, "seated " + foot.id() + " ankle");
            checkNear(box(seated, side).maxZ, 10.8 * PX, "seated " + side.id() + " front (the ankle)");
            checkNear(box(seated, side).minZ, -2 * PX, "seated " + side.id() + " back");
        }
        BodyPose seatedPose = new BodyPose(BodyStance.SEATED, false, feet, 270.0F, 0.0F, 1.0);
        double seatedHeight = 12 * PX - 1 * PX;
        checkSideRays(seatedPose, 11.4 * PX, 4.4 * PX, seatedHeight, "z", "seated");

        List<BodyHitboxRules.PartBox> allFours = BodyHitboxRules.boxes(BodyStance.ALL_FOURS, false, 1.0);
        for (BodyPart side : List.of(BodyPart.LEFT_LEG, BodyPart.RIGHT_LEG)) {
            BodyPart foot = side == BodyPart.LEFT_LEG ? BodyPart.LEFT_FOOT : BodyPart.RIGHT_FOOT;
            checkNear(box(allFours, foot).maxY, 0.6 * animal, "all fours " + foot.id() + " top");
            checkNear(box(allFours, side).minY, 0.6 * animal, "all fours " + side.id() + " bottom");
        }
        BodyPose pig = new BodyPose(BodyStance.ALL_FOURS, false, feet, 270.0F, 0.0F, 1.0);
        checkSideRays(pig, 0.3 * animal, 3.3 * animal, -7 * animal, "y", "all fours");
        context.complete();
    }

    /**
     * Rays across the body along its own x (from the far left for the left side, the far right for the right) at
     * {@code footAt} and {@code legAt} along {@code along} ("y" up the leg, "z" forward), the other of the two at
     * {@code other}: the first enters the foot, the second the leg. / 沿身体自身 x 方向横穿身体的射线（左侧从最左方、右侧从
     * 最右方射入），在 {@code along}（"y" 沿腿向上，"z" 向前）方向上位于 {@code footAt} 与 {@code legAt}，另一方向位于
     * {@code other}：前者进入脚，后者进入腿。
     */
    private static void checkSideRays(BodyPose pose, double footAt, double legAt, double other, String along,
                                      String what) {
        BodyHitboxRules.Frame frame = BodyHitboxRules.frame(pose);
        for (int sign : new int[] {1, -1}) {
            double x = sign * 2 * PX;
            BodyPart foot = sign > 0 ? BodyPart.LEFT_FOOT : BodyPart.RIGHT_FOOT;
            BodyPart leg = sign > 0 ? BodyPart.LEFT_LEG : BodyPart.RIGHT_LEG;
            for (boolean atFoot : new boolean[] {true, false}) {
                double at = atFoot ? footAt : legAt;
                double y = along.equals("y") ? at : other;
                double z = along.equals("y") ? other : at;
                Vec3d start = frame.toWorld(x + sign * REACH, y, z);
                Vec3d end = frame.toWorld(x - sign * REACH, y, z);
                checkDirect(BodyHitboxRules.resolve(pose, start, end), atFoot ? foot : leg,
                        what + ", from the side at the " + (atFoot ? "ankle of the " : "shin of the ")
                                + (atFoot ? foot : leg).id());
            }
        }
    }

    /**
     * A horizontal ray enters the part it is aimed at, from the front and from behind alike, and enters it on the
     * model's surface (the head 4 px, the chest 2 px from the body axis). The player's left is where the Minecraft
     * convention puts it (towards +Z when facing -X), so the same world rays hit the other arm and leg once the body
     * has turned by 180 degrees. A ray that starts inside the head reports distance 0 at its own start.
     * 水平射线无论来自正面还是背后，都进入其瞄准的部位，且进入点位于模型表面（头部距身体轴线 4 像素，胸部 2 像素）。玩家的
     * 左侧符合 Minecraft 约定（面朝 -X 时在 +Z 一侧），因此身体转过 180 度后，同样的世界射线会击中另一侧的手臂和腿。起点在
     * 头部内的射线在其起点处报告距离 0。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aRayEntersThePartItIsAimedAt(TestContext context) {
        Vec3d feet = new Vec3d(10.5, 64.0, -3.25);
        int yaw = 90;
        BodyPose facingWest = standing(feet, yaw);
        BodyPose facingEast = standing(feet, yaw + 180);
        for (Aim aim : STANDING_AIMS) {
            Ray front = frontRay(feet, yaw, aim.left(), aim.up());
            checkDirect(resolve(facingWest, front), aim.part(), "from the front at the " + aim.name());
            checkDirect(resolve(facingWest, front.reversed()), aim.part(), "from behind at the " + aim.name());
            checkDirect(resolve(facingEast, front), opposite(aim.part()),
                    "the same ray at the " + aim.name() + " after the body turned by 180");
            checkDirect(resolve(facingEast, front.reversed()), opposite(aim.part()),
                    "the same reversed ray at the " + aim.name() + " after the body turned by 180");
        }

        BodyHitboxRules.Hit head = resolve(facingWest, frontRay(feet, yaw, 0.0, 28 * PX));
        checkNear(head.distanceSquared(), square(REACH - 4 * PX), "distance to the face");
        checkSamePoint(head.point(), around(feet, yaw, 0.0, 28 * PX, 4 * PX), EPS, "entry into the face");
        BodyHitboxRules.Hit back = resolve(facingWest, frontRay(feet, yaw, 0.0, 20 * PX).reversed());
        checkNear(back.distanceSquared(), square(REACH - 2 * PX), "distance to the back");
        checkSamePoint(back.point(), around(feet, yaw, 0.0, 20 * PX, -2 * PX), EPS, "entry into the back");

        Vec3d inside = around(feet, yaw, 1 * PX, 29 * PX, -1 * PX);
        BodyHitboxRules.Hit fromInside = BodyHitboxRules.resolve(facingWest, inside, around(feet, yaw, 0.0, 0.0, 5.0));
        checkDirect(fromInside, BodyPart.HEAD, "a ray starting inside the head");
        check(fromInside.distanceSquared() == 0.0, "a ray starting inside the head is at distance "
                + fromInside.distanceSquared());
        checkSamePoint(fromInside.point(), inside, EPS, "a ray starting inside the head enters at its start");

        // Yaw 45 faces half-way between +Z and -X; the left hand is half-way between +X and +Z.
        // 偏航角 45 朝向 +Z 与 -X 的正中；左手位于 +X 与 +Z 的正中。
        double diagonal = Math.sqrt(0.5);
        Vec3d front45 = new Vec3d(-diagonal, 0.0, diagonal);
        Vec3d left45 = new Vec3d(diagonal, 0.0, diagonal);
        BodyPose facingSouthWest = standing(feet, 45);
        Vec3d face = feet.add(0.0, 28 * PX, 0.0);
        BodyHitboxRules.Hit diagonalHead = BodyHitboxRules.resolve(facingSouthWest,
                face.add(front45.multiply(REACH)), face.subtract(front45.multiply(REACH)));
        checkDirect(diagonalHead, BodyPart.HEAD, "yaw 45, from the front at the head");
        checkNear(diagonalHead.distanceSquared(), square(REACH - 4 * PX), NEAR, "yaw 45, distance to the face");
        Vec3d leftElbow = feet.add(0.0, 18 * PX, 0.0).add(left45.multiply(6 * PX));
        checkDirect(BodyHitboxRules.resolve(facingSouthWest, leftElbow.add(front45.multiply(REACH)),
                leftElbow.subtract(front45.multiply(REACH))), BodyPart.LEFT_ARM, "yaw 45, at the left arm");
        Vec3d rightElbow = feet.add(0.0, 18 * PX, 0.0).subtract(left45.multiply(6 * PX));
        checkDirect(BodyHitboxRules.resolve(facingSouthWest, rightElbow.add(front45.multiply(REACH)),
                rightElbow.subtract(front45.multiply(REACH))), BodyPart.RIGHT_ARM, "yaw 45, at the right arm");
        context.complete();
    }

    /**
     * A ray that enters no box is never a miss: it is not {@code direct}, names the part it passes closest to,
     * reports the squared gap and a point on the ray. Four centimetres above the crown that is the head, five beside
     * an arm that arm; a zero-length ray (a point attack) in front of a foot at ankle height names that foot, and
     * one inside the shin that leg.
     * 未进入任何箱体的射线也不会落空：它不是 {@code direct}，给出离它最近的部位，并报告间隙的平方以及射线上的一个点。头顶上方
     * 4 厘米处是头部，手臂外侧 5 厘米处是该手臂；位于某只脚前方、脚踝高度的零长度射线（点状攻击）给出那只脚，小腿内的则给出
     * 那条腿。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aRayBesideEveryBoxNamesTheNearestPart(TestContext context) {
        Vec3d feet = new Vec3d(10.5, 64.0, -3.25);
        int yaw = 90;
        BodyPose pose = standing(feet, yaw);

        Ray above = frontRay(feet, yaw, 0.0, 32 * PX + 0.04);
        BodyHitboxRules.Hit overHead = resolve(pose, above);
        checkNearMiss(overHead, BodyPart.HEAD, 0.04, "a ray 0.04 above the crown");
        checkOnRay(overHead.point(), above, "the nearest point of the ray above the crown");
        double alongFront = overHead.point().subtract(feet).dotProduct(front(yaw));
        check(Math.abs(alongFront) <= 4 * PX + NEAR, "the nearest point above the crown is over the head, but it is "
                + alongFront + " in front of the body axis");

        for (Aim aim : List.of(new Aim("left arm", 8 * PX + 0.05, 18 * PX, BodyPart.LEFT_ARM),
                new Aim("right arm", -8 * PX - 0.05, 18 * PX, BodyPart.RIGHT_ARM))) {
            Ray beside = frontRay(feet, yaw, aim.left(), aim.up());
            BodyHitboxRules.Hit hit = resolve(pose, beside);
            checkNearMiss(hit, aim.part(), 0.05, "a ray 0.05 beside the " + aim.name());
            checkOnRay(hit.point(), beside, "the nearest point of the ray beside the " + aim.name());
            checkNearMiss(resolve(pose, beside.reversed()), aim.part(), 0.05,
                    "a ray from behind 0.05 beside the " + aim.name());
        }

        for (Aim aim : List.of(new Aim("left foot", 2 * PX, 0.05, BodyPart.LEFT_FOOT),
                new Aim("right foot", -2 * PX, 0.05, BodyPart.RIGHT_FOOT))) {
            Vec3d point = around(feet, yaw, aim.left(), aim.up(), 0.3);
            BodyHitboxRules.Hit hit = BodyHitboxRules.resolve(pose, point, point);
            checkNearMiss(hit, aim.part(), 0.3 - 2 * PX, "a point 0.3 in front of the " + aim.name());
            checkSamePoint(hit.point(), point, NEAR, "the nearest point of a zero-length ray");
        }
        Vec3d inTheShin = around(feet, yaw, 2 * PX, 0.2, 0.0);
        BodyHitboxRules.Hit shin = BodyHitboxRules.resolve(pose, inTheShin, inTheShin);
        checkDirect(shin, BodyPart.LEFT_LEG, "a zero-length ray inside the left leg");
        check(shin.distanceSquared() == 0.0, "a point inside the left leg is at distance " + shin.distanceSquared());
        context.complete();
    }

    /**
     * A prone body at yaw 0 lies face down along +Z: the head ahead of the position, the legs behind it, everything
     * within 0.6 blocks above the feet level, the left side still towards +X. A supine body lies along its yaw with
     * the head towards it (the bed's head, where the position is), its soles (1.62 * scale - 0.1) blocks behind the
     * position, and, being face up, its left arm on the other world side than a standing body of the same yaw.
     * 偏航角为 0 的俯卧身体面朝下沿 +Z 躺着：头在位置前方，腿在后方，全部位于脚底高度以上 0.6 格之内，左侧仍朝 +X。仰卧的
     * 身体沿其偏航角躺着，头朝该方向（床头，即位置所在处），脚底位于位置后方 (1.62 * 缩放 - 0.1) 格处；由于面朝上，其左臂
     * 与相同偏航角站立的身体相比位于世界的另一侧。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void lyingBodiesLieAlongTheirYaw(TestContext context) {
        Vec3d feet = new Vec3d(-7.5, 70.0, 22.25);

        BodyPose prone = new BodyPose(BodyStance.PRONE, false, feet, 0.0F, 0.0F, 1.0);
        Box proneHead = worldBox(prone, BodyPart.HEAD);
        check(proneHead.minZ > feet.z, "a prone head at yaw 0 is ahead (+Z) of the position: " + proneHead);
        for (BodyPart leg : List.of(BodyPart.LEFT_LEG, BodyPart.RIGHT_LEG, BodyPart.LEFT_FOOT,
                BodyPart.RIGHT_FOOT)) {
            Box box = worldBox(prone, leg);
            check(box.maxZ < feet.z, "a prone " + leg.id() + " at yaw 0 is behind (-Z) the position: " + box);
        }
        check(worldBox(prone, BodyPart.LEFT_FOOT).maxZ <= worldBox(prone, BodyPart.LEFT_LEG).minZ + EPS,
                "a prone foot is the far end of its leg");
        for (BodyPart part : BodyPart.values()) {
            Box box = worldBox(prone, part);
            check(box.minY >= feet.y - EPS && box.maxY <= feet.y + 0.6 + EPS,
                    "a prone " + part.id() + " lies within 0.6 above the feet level: " + box);
        }
        check(worldBox(prone, BodyPart.LEFT_ARM).getCenter().x > feet.x
                        && worldBox(prone, BodyPart.RIGHT_ARM).getCenter().x < feet.x,
                "face down at yaw 0 the left arm stays towards +X");
        for (BodyPart part : BodyPart.values()) {
            checkDirect(resolve(prone, fromAbove(worldBox(prone, part).getCenter())), part,
                    "prone, from above at the " + part.id());
        }

        // Yaw 90: the bed's head is towards -X. / 偏航角 90：床头朝 -X。
        BodyPose supine = new BodyPose(BodyStance.SUPINE, false, feet, 90.0F, 0.0F, 1.0);
        Box head = worldBox(supine, BodyPart.HEAD);
        Box leftLeg = worldBox(supine, BodyPart.LEFT_LEG);
        Box leftFoot = worldBox(supine, BodyPart.LEFT_FOOT);
        double chestX = worldBox(supine, BodyPart.CHEST).getCenter().x;
        double abdomenX = worldBox(supine, BodyPart.ABDOMEN).getCenter().x;
        check(head.getCenter().x < chestX && chestX < abdomenX && abdomenX < leftLeg.getCenter().x
                        && leftLeg.getCenter().x < leftFoot.getCenter().x,
                "a supine body at yaw 90 runs head, chest, abdomen, legs, feet from -X to +X");
        checkNear(leftFoot.maxX - head.minX, 1.875, "length of a supine body along its yaw");
        checkNear(leftFoot.maxX, feet.x + 1.52, "supine soles");
        checkNear(leftFoot.minX, leftLeg.maxX, "supine ankle");
        checkNear(leftFoot.getLengthX(), ANKLE, "supine foot length");
        checkNear(worldBox(supine, BodyPart.RIGHT_FOOT).maxX, feet.x + 1.52, "supine right sole");
        double lowest = Double.MAX_VALUE;
        double highest = -Double.MAX_VALUE;
        for (BodyPart part : BodyPart.values()) {
            lowest = Math.min(lowest, worldBox(supine, part).minY);
            highest = Math.max(highest, worldBox(supine, part).maxY);
        }
        check(highest - lowest <= 0.5, "a supine body lies flat, but it is " + (highest - lowest) + " high");
        Vec3d pillow = head.getCenter().subtract(feet);
        check(pillow.horizontalLength() < 0.5,
                "a supine head rests in the bed's head block, the position's: " + pillow);

        BodyPose upright = standing(feet, 90);
        check(worldBox(upright, BodyPart.LEFT_ARM).getCenter().z > feet.z
                        && worldBox(upright, BodyPart.RIGHT_ARM).getCenter().z < feet.z,
                "standing at yaw 90 the left arm is towards +Z");
        check(worldBox(supine, BodyPart.LEFT_ARM).getCenter().z < feet.z
                        && worldBox(supine, BodyPart.RIGHT_ARM).getCenter().z > feet.z,
                "supine at yaw 90 the left arm is towards -Z: " + worldBox(supine, BodyPart.LEFT_ARM));
        check(worldBox(supine, BodyPart.LEFT_LEG).getCenter().z < feet.z
                        && worldBox(supine, BodyPart.RIGHT_LEG).getCenter().z > feet.z,
                "supine at yaw 90 the left leg is towards -Z: " + worldBox(supine, BodyPart.LEFT_LEG));
        for (BodyPart part : BodyPart.values()) {
            checkDirect(resolve(supine, fromAbove(worldBox(supine, part).getCenter())), part,
                    "supine, from above at the " + part.id());
        }

        BodyPose smallSupine = new BodyPose(BodyStance.SUPINE, false, feet, 90.0F, 0.0F, 0.5);
        checkNear(worldBox(smallSupine, BodyPart.LEFT_FOOT).maxX, feet.x + (1.62 * 0.5 - 0.1),
                "supine soles at scale 0.5");
        checkNear(worldBox(smallSupine, BodyPart.LEFT_FOOT).maxX - worldBox(smallSupine, BodyPart.HEAD).minX,
                1.875 * 0.5, "length of a supine body at scale 0.5");
        context.complete();
    }

    /**
     * The body yaw a client would draw: a standing body is dragged to within 50 degrees of the head and no farther,
     * a walking body converges on the movement direction, a body walking backwards keeps facing where the player
     * looks, and an arm swing pulls the body to the look direction even while it moves sideways.
     * 客户端会绘制的身体偏航角：站立的身体被拉到距头部 50 度以内且不会更多，行走的身体收敛到移动方向，后退的身体保持朝向
     * 玩家的视线方向，挥臂会把身体拉向视线方向，即使它正在横向移动。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theBodyYawFollowsHeadMovementAndSwing(TestContext context) {
        float dragged = BodyYawRules.next(0.0F, 90.0F, 0.0, 0.0, false);
        check(apart(dragged, 90.0F) <= 50.001F, "a head 90 from a standing body leaves the body at " + dragged);
        check(dragged >= 0.0F && dragged <= 90.0F, "the body turns towards the head, not past it: " + dragged);
        float still = BodyYawRules.next(0.0F, 30.0F, 0.0, 0.0, false);
        check(still == 0.0F, "a standing body with the head 30 away does not turn: " + still);

        // Looking and walking west (-X, yaw 90). / 面朝西（-X，偏航角 90）并向西行走。
        float west = walk(50.0F, 90.0F, -0.2, 0.0, false);
        check(apart(west, 90.0F) < 0.5F, "walking west for 40 ticks leaves the body at " + west);
        // Looking south (yaw 0), walking towards yaw -30, i.e. +Z with some +X.
        // 面朝南（偏航角 0），朝偏航角 -30 的方向行走，即 +Z 并带一些 +X。
        float strafing = walk(0.0F, 0.0F, 0.2 * 0.5, 0.2 * Math.sqrt(0.75), false);
        check(apart(strafing, -30.0F) < 0.5F, "walking towards yaw -30 for 40 ticks leaves the body at " + strafing);

        // Looking south, walking north. / 面朝南，向北行走。
        float backwards = walk(30.0F, 0.0F, 0.0, -0.2, false);
        check(apart(backwards, 0.0F) < 0.5F, "walking backwards for 40 ticks leaves the body at " + backwards);
        float backwardsWest = walk(90.0F, 90.0F, 0.2, 0.0, false);
        check(apart(backwardsWest, 90.0F) < 0.5F, "walking backwards while looking west leaves the body at "
                + backwardsWest);

        float swung = BodyYawRules.next(0.0F, 40.0F, 0.0, 0.0, true);
        check(swung > 0.0F && swung <= 40.0F, "one tick of swinging turns the body towards the look yaw: " + swung);
        check(BodyYawRules.next(0.0F, 40.0F, 0.0, 0.0, false) == 0.0F, "without a swing the body stays");
        float swinging = walk(0.0F, 40.0F, 0.0, 0.0, true);
        check(apart(swinging, 40.0F) < 0.5F, "swinging for 40 ticks leaves the body at " + swinging);
        // Looking south, walking east (+X, yaw -90). / 面朝南，向东行走（+X，偏航角 -90）。
        float sideways = walk(0.0F, 0.0F, 0.2, 0.0, false);
        check(apart(sideways, 0.0F) > 30.0F, "walking sideways turns the body away from the look yaw: " + sideways);
        check(apart(sideways, 0.0F) <= 50.001F, "the body never leaves the head by more than 50: " + sideways);
        float sidewaysSwinging = walk(0.0F, 0.0F, 0.2, 0.0, true);
        check(apart(sidewaysSwinging, 0.0F) < 0.5F, "swinging while walking sideways keeps the body at the look yaw: "
                + sidewaysSwinging);
        context.complete();
    }

    /**
     * A real player entity is read into the same poses: standing at scale 1 and not a child, crouching after
     * {@link EntityPose#CROUCHING}, prone and level out of water after {@link EntityPose#SWIMMING} whatever its
     * pitch. A mock player has no pose history, so its current pose alone answers a ray at head height: the head,
     * entered on the face.
     * 真实的玩家实体被读取为同样的姿态：站立时缩放为 1 且不是幼体，设为 {@link EntityPose#CROUCHING} 后为下蹲，设为
     * {@link EntityPose#SWIMMING} 后在水外无论俯仰角如何都是水平俯卧。模拟玩家没有姿态历史，因此仅凭其当前姿态回答头部高度的
     * 射线：头部，进入点在脸上。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aPlayerEntityIsReadIntoItsPoseAndHit(TestContext context) {
        PlayerEntity player = context.createMockPlayer(GameMode.SURVIVAL);
        Vec3d feet = Vec3d.ofBottomCenter(context.getAbsolutePos(new BlockPos(1, 2, 1)));
        int yaw = 90;
        player.setPosition(feet);
        player.setYaw(yaw);
        player.bodyYaw = yaw;
        player.setPitch(40.0F);

        BodyPose standing = BodyHitboxes.poseOf(player, player.bodyYaw);
        check(standing.stance() == BodyStance.STANDING, "a fresh mock player is " + standing.stance());
        check(standing.scale() == 1.0, "a fresh mock player has scale " + standing.scale());
        check(!standing.child(), "a fresh mock player is not a child");
        check(standing.bodyYaw() == 90.0F, "the pose takes the given body yaw: " + standing.bodyYaw());
        checkSamePoint(standing.position(), feet, EPS, "the pose stands at the player's position");

        player.setPose(EntityPose.CROUCHING);
        BodyPose crouching = BodyHitboxes.poseOf(player, player.bodyYaw);
        check(crouching.stance() == BodyStance.CROUCHING, "a crouching mock player is " + crouching.stance());
        player.setPose(EntityPose.SWIMMING);
        BodyPose crawling = BodyHitboxes.poseOf(player, player.bodyYaw);
        check(crawling.stance() == BodyStance.PRONE, "a swimming-pose mock player is " + crawling.stance());
        check(crawling.pitch() == 0.0F, "a crawling body out of water is level, but its pitch is " + crawling.pitch());
        check(crawling.bodyYaw() == 90.0F, "a crawling body keeps the given yaw: " + crawling.bodyYaw());
        player.setPose(EntityPose.STANDING);

        Ray ray = frontRay(feet, yaw, 0.0, 28 * PX);
        BodyPartHit hit = BodyHitboxes.resolve(null, player, ray.start(), ray.end());
        check(hit.part() == BodyPart.HEAD && hit.direct(), "a ray at the mock player's head height: " + hit);
        checkOnRay(hit.point(), ray, "the entry into the mock player's head");
        checkSamePoint(hit.point(), around(feet, yaw, 0.0, 28 * PX, 4 * PX), EPS,
                "the entry into the mock player's face");
        BodyPartHit fromBehind = BodyHitboxes.resolve(null, player, ray.end(), ray.start());
        check(fromBehind.part() == BodyPart.HEAD && fromBehind.direct(), "a ray from behind at head height: "
                + fromBehind);
        Ray overHead = frontRay(feet, yaw, 0.0, 32 * PX + 0.04);
        BodyPartHit near = BodyHitboxes.resolve(null, player, overHead.start(), overHead.end());
        check(near.part() == BodyPart.HEAD && !near.direct(), "a ray just above the mock player's head: " + near);
        context.complete();
    }

    /**
     * A real player carrying the Childish trait's synced scale modifier ({@code sparkdlc:childish_scale}, -0.25 of
     * the total) is read as a child at scale 0.75, and its sneaking head is hit where the baby model draws it: a ray
     * at its chin, below the shoulder line, enters the face. Without the modifier it is an adult at scale 1 again.
     * 带有幼稚词条同步体型修饰符（{@code sparkdlc:childish_scale}，总值 -0.25）的真实玩家被读取为缩放 0.75 的幼体，其潜行的
     * 头在幼体模型绘制之处被命中：射向下巴（低于肩线）的射线进入脸部。去掉修饰符后又是缩放为 1 的成人。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aChildishPlayerIsReadAsAChildAtItsScale(TestContext context) {
        PlayerEntity player = context.createMockPlayer(GameMode.SURVIVAL);
        Vec3d feet = Vec3d.ofBottomCenter(context.getAbsolutePos(new BlockPos(1, 2, 1)));
        int yaw = 180;
        player.setPosition(feet);
        player.setYaw(yaw);
        player.bodyYaw = yaw;
        EntityAttributeInstance scale = player.getAttributeInstance(EntityAttributes.GENERIC_SCALE);
        check(scale != null, "a mock player has a scale attribute");
        scale.addTemporaryModifier(new EntityAttributeModifier(GlobalTraitService.CHILDISH_SCALE_MODIFIER_ID,
                GlobalTraitService.CHILDISH_SCALE_MODIFIER_VALUE, EntityAttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        check(GlobalTraitService.CHILDISH_SCALE_MODIFIER_ID.toString().equals("sparkdlc:childish_scale"),
                "the Childish modifier id is " + GlobalTraitService.CHILDISH_SCALE_MODIFIER_ID);
        player.calculateDimensions();

        BodyPose standing = BodyHitboxes.poseOf(player, player.bodyYaw);
        check(standing.child(), "a player with the Childish modifier is read as a child");
        checkNear(standing.scale(), 0.75, "a Childish player's scale");
        check(standing.stance() == BodyStance.STANDING, "a standing Childish player is " + standing.stance());

        player.setPose(EntityPose.CROUCHING);
        BodyPose crouching = BodyHitboxes.poseOf(player, player.bodyYaw);
        check(crouching.child() && crouching.stance() == BodyStance.CROUCHING && crouching.scale() == 0.75,
                "a sneaking Childish player is " + crouching);
        double chin = babyHeight(0.75, 16.0, 4.2 - 0.5, 0.75) - 2.0 / 16.0 * 0.75;
        check(chin < babyHeight(0.5, 24.0, 4.2, 0.75) - 2.0 / 16.0 * 0.75, "the chin is below the shoulder line");
        Ray ray = frontRay(feet, yaw, 0.0, chin);
        BodyPartHit hit = BodyHitboxes.resolve(null, player, ray.start(), ray.end());
        check(hit.part() == BodyPart.HEAD && hit.direct(), "a ray at the sneaking Childish player's chin: " + hit);
        checkSamePoint(hit.point(), around(feet, yaw, 0.0, chin, 0.234375), EPS,
                "the entry into the sneaking Childish player's face");
        player.setPose(EntityPose.STANDING);

        scale.removeModifier(GlobalTraitService.CHILDISH_SCALE_MODIFIER_ID);
        player.calculateDimensions();
        BodyPose adult = BodyHitboxes.poseOf(player, player.bodyYaw);
        check(!adult.child() && adult.scale() == 1.0, "without the modifier the player is an adult again: " + adult);
        context.complete();
    }

    /**
     * A pose with {@link BodyPose#depth} 0.5 (the camouflaged Stowaway, whose model is drawn at half depth) keeps
     * every box's width and height and halves its front-to-back extent about the body's centre plane. A sideways ray
     * through the chest 1.5 px in front of that plane crosses the full-depth body and misses the flat one; a frontal
     * ray 6 px to the left still strikes the left arm, entering 1 px in front of the plane.
     * {@link BodyPose#depth} 为 0.5 的姿态（已变色的偷渡客，其模型按一半厚度绘制）保持每个箱体的宽度与高度，并以身体中心面为准
     * 把前后厚度减半。在该面前方 1.5 像素处横穿胸部的射线穿过完整厚度的身体，却错过压扁的身体；左侧 6 像素处的正面射线仍击中
     * 左臂，进入点位于该面前方 1 像素处。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aHalfDepthPoseKeepsItsWidthAndHeight(TestContext context) {
        Vec3d feet = new Vec3d(10.5, 64.0, -3.25);
        int yaw = 90;
        BodyPose full = standing(feet, yaw);
        BodyPose flat = new BodyPose(BodyStance.STANDING, false, feet, yaw, 0.0F, 1.0, null, 0.5);
        List<BodyHitboxRules.PartBox> fullBoxes = BodyHitboxRules.boxes(full);
        List<BodyHitboxRules.PartBox> flatBoxes = BodyHitboxRules.boxes(flat);
        for (BodyPart part : BodyPart.values()) {
            Box wide = box(fullBoxes, part);
            checkSameBox(box(flatBoxes, part), new Box(wide.minX, wide.minY, wide.minZ * 0.5, wide.maxX, wide.maxY,
                    wide.maxZ * 0.5), part.id() + " at half depth");
        }

        Vec3d sideStart = around(feet, yaw, REACH, 20 * PX, 1.5 * PX);
        Vec3d sideEnd = around(feet, yaw, -REACH, 20 * PX, 1.5 * PX);
        check(BodyHitboxRules.raycast(BodyHitboxRules.frame(full), fullBoxes, sideStart, sideEnd, 0.0).isPresent(),
                "a sideways ray 1.5 px in front of the centre plane crosses the full-depth body");
        check(BodyHitboxRules.raycast(BodyHitboxRules.frame(flat), flatBoxes, sideStart, sideEnd, 0.0).isEmpty(),
                "the same ray misses the half-depth body");

        BodyHitboxRules.Hit arm = resolve(flat, frontRay(feet, yaw, 6 * PX, 18 * PX));
        checkDirect(arm, BodyPart.LEFT_ARM, "half depth, from the front at the left arm");
        checkNear(arm.distanceSquared(), square(REACH - 1 * PX), "half depth, distance to the arm's front");
        context.complete();
    }

    /**
     * The horizontal direction a Minecraft yaw faces, for the four cardinal yaws: 0 south (+Z), 90 west (-X),
     * 180 north (-Z), 270 east (+X). / Minecraft 偏航角在四个正方向上的水平朝向：0 南（+Z），90 西（-X），180 北（-Z），
     * 270 东（+X）。
     */
    private static Vec3d front(int yaw) {
        return switch (Math.floorMod(yaw, 360)) {
            case 0 -> new Vec3d(0.0, 0.0, 1.0);
            case 90 -> new Vec3d(-1.0, 0.0, 0.0);
            case 180 -> new Vec3d(0.0, 0.0, -1.0);
            case 270 -> new Vec3d(1.0, 0.0, 0.0);
            default -> throw new GameTestException("not a cardinal yaw: " + yaw);
        };
    }

    /** A player facing south has its left hand towards east, and so on round. / 面朝南的玩家左手朝东，依此类推。 */
    private static Vec3d left(int yaw) {
        return front(yaw - 90);
    }

    /**
     * The world point that far to the left of, above and in front of a body standing at {@code feet}.
     * 位于站在 {@code feet} 处的身体左方、上方、前方相应距离的世界坐标点。
     */
    private static Vec3d around(Vec3d feet, int yaw, double left, double up, double forward) {
        return feet.add(left(yaw).multiply(left)).add(0.0, up, 0.0).add(front(yaw).multiply(forward));
    }

    /** A horizontal ray through the body from in front of it to behind it. / 从身体前方穿到后方的水平射线。 */
    private static Ray frontRay(Vec3d feet, int yaw, double left, double up) {
        return new Ray(around(feet, yaw, left, up, REACH), around(feet, yaw, left, up, -REACH));
    }

    private static Ray fromAbove(Vec3d point) {
        return new Ray(point.add(0.0, REACH, 0.0), point.subtract(0.0, REACH, 0.0));
    }

    private static BodyPose standing(Vec3d feet, float yaw) {
        return new BodyPose(BodyStance.STANDING, false, feet, yaw, 0.0F, 1.0);
    }

    private static BodyHitboxRules.Hit resolve(BodyPose pose, Ray ray) {
        return BodyHitboxRules.resolve(pose, ray.start(), ray.end());
    }

    private static BodyPart opposite(BodyPart part) {
        return switch (part) {
            case LEFT_ARM -> BodyPart.RIGHT_ARM;
            case RIGHT_ARM -> BodyPart.LEFT_ARM;
            case LEFT_LEG -> BodyPart.RIGHT_LEG;
            case RIGHT_LEG -> BodyPart.LEFT_LEG;
            case LEFT_FOOT -> BodyPart.RIGHT_FOOT;
            case RIGHT_FOOT -> BodyPart.LEFT_FOOT;
            default -> part;
        };
    }

    private static Box box(List<BodyHitboxRules.PartBox> boxes, BodyPart part) {
        for (BodyHitboxRules.PartBox box : boxes) {
            if (box.part() == part) {
                return box.box();
            }
        }
        throw new GameTestException("no box for " + part.id());
    }

    /**
     * A part's box in the world. Only for a pose whose frame is axis-aligned (a cardinal yaw, pitch 0): two opposite
     * corners then span the whole box. / 某部位在世界中的箱体。仅适用于坐标系与世界轴对齐的姿态（正方向偏航角、俯仰角 0）：
     * 此时两个对角即可张成整个箱体。
     */
    private static Box worldBox(BodyPose pose, BodyPart part) {
        BodyHitboxRules.Frame frame = BodyHitboxRules.frame(pose);
        Box local = box(BodyHitboxRules.boxes(pose), part);
        return new Box(frame.toWorld(local.minX, local.minY, local.minZ),
                frame.toWorld(local.maxX, local.maxY, local.maxZ));
    }

    /**
     * Height above the soles, in blocks at entity scale {@code scale} before any sneaking sink, of the model y
     * {@code modelY} (px, y down, soles at 24) of a part drawn by vanilla's baby biped: {@code partScale} and
     * {@code partOffset} are AnimalModel's child scale and y offset for that part (head 0.75 and 16, body 0.5 and 24),
     * and the Childish renderer fills the 18 px baby to the 32 px adult height.
     * 原版幼体双足模型所绘部件中模型 y 值 {@code modelY}（像素，向下为正，脚底为 24）在实体缩放 {@code scale} 下、未计潜行
     * 下沉时距脚底的高度（格）：{@code partScale} 与 {@code partOffset} 为 AnimalModel 对该部件的幼体缩放与 y 偏移（头 0.75 与
     * 16，身体 0.5 与 24），幼稚渲染再把 18 像素的幼体填充到 32 像素的成人高度。
     */
    private static double babyHeight(double partScale, double partOffset, double modelY, double scale) {
        double fill = 32.0 / (8.0 * 0.75 + 24.0 * 0.5);
        return PX * scale * fill * (24.0 - partScale * (modelY + partOffset));
    }

    private static Box scaled(Box box, double factor) {
        return new Box(box.minX * factor, box.minY * factor, box.minZ * factor, box.maxX * factor, box.maxY * factor,
                box.maxZ * factor);
    }

    /** Forty ticks of the same movement, look and swing. / 以相同的位移、视线与挥臂状态推进四十刻。 */
    private static float walk(float bodyYaw, float yaw, double dx, double dz, boolean swinging) {
        float body = bodyYaw;
        for (int tick = 0; tick < 40; tick++) {
            body = BodyYawRules.next(body, yaw, dx, dz, swinging);
        }
        return body;
    }

    private static float apart(float yaw, float other) {
        return Math.abs(MathHelper.wrapDegrees(yaw - other));
    }

    private static double square(double value) {
        return value * value;
    }

    private static void checkMirrored(BodyStance stance, Box left, Box right) {
        check(left.getCenter().x > 0.0 && right.getCenter().x < 0.0,
                stance + ": the left part is on positive x: " + left + " / " + right);
        check(Math.abs(left.minX + right.maxX) <= EPS && Math.abs(left.maxX + right.minX) <= EPS
                        && Math.abs(left.minY - right.minY) <= EPS && Math.abs(left.maxY - right.maxY) <= EPS
                        && Math.abs(left.minZ - right.minZ) <= EPS && Math.abs(left.maxZ - right.maxZ) <= EPS,
                stance + ": left and right mirror each other: " + left + " / " + right);
    }

    private static void checkSameBox(Box actual, Box expected, String what) {
        check(Math.abs(actual.minX - expected.minX) <= EPS && Math.abs(actual.minY - expected.minY) <= EPS
                        && Math.abs(actual.minZ - expected.minZ) <= EPS && Math.abs(actual.maxX - expected.maxX) <= EPS
                        && Math.abs(actual.maxY - expected.maxY) <= EPS && Math.abs(actual.maxZ - expected.maxZ) <= EPS,
                what + ": expected " + expected + " but was " + actual);
    }

    private static void checkDirect(BodyHitboxRules.Hit hit, BodyPart part, String what) {
        check(hit.direct() && hit.part() == part, what + ": expected a direct hit on " + part.id() + " but was " + hit);
    }

    private static void checkNearMiss(BodyHitboxRules.Hit hit, BodyPart part, double gap, String what) {
        check(!hit.direct() && hit.part() == part && Math.abs(hit.distanceSquared() - gap * gap) <= NEAR,
                what + ": expected a near miss of " + part.id() + " with squared gap " + gap * gap + " but was " + hit);
    }

    private static void checkOnRay(Vec3d point, Ray ray, String what) {
        double detour = ray.start().distanceTo(point) + point.distanceTo(ray.end()) - ray.start().distanceTo(ray.end());
        check(Math.abs(detour) <= NEAR, what + " is not on the ray: " + point + " for " + ray);
    }

    private static void checkSamePoint(Vec3d actual, Vec3d expected, double tolerance, String what) {
        check(actual.distanceTo(expected) <= tolerance, what + ": expected " + expected + " but was " + actual);
    }

    private static void checkNear(double actual, double expected, String what) {
        checkNear(actual, expected, EPS, what);
    }

    private static void checkNear(double actual, double expected, double tolerance, String what) {
        check(Math.abs(actual - expected) <= tolerance, what + ": expected " + expected + " but was " + actual);
    }

    private static void check(boolean condition, String what) {
        if (!condition) {
            throw new GameTestException(what);
        }
    }
}
