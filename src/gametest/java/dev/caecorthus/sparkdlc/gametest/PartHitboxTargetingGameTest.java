package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.compat.tacz.TaczGuns;
import dev.caecorthus.sparkdlc.health.BodyDamageService;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.health.hitbox.BodyHitboxes;
import dev.caecorthus.sparkdlc.health.hitbox.BodyPartHit;
import dev.caecorthus.sparkdlc.health.hitbox.PlayerHitVolumes;
import dev.caecorthus.sparkdlc.util.hitscan.PlayerHitboxHistory;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.projectile.ArrowEntity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.PacketCallbacks;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.SyncedClientOptions;
import net.minecraft.server.network.ConnectedClientData;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * With health mode on a player is hit through its body-part boxes, not its vanilla box (owner 2026-12-03): vanilla's
 * entity ray picks ({@code ProjectileUtil.raycast}, the crosshair; {@code ProjectileUtil.getEntityCollision}, Wathe's
 * gun and knife picks and vanilla projectiles), the lag-compensated hitscan volumes and the {@link PlayerHitVolumes}
 * queries all find an arm that sticks out of the vanilla box and a sleeping body lying far outside its 0.2-block box,
 * and none of them finds the empty space inside the vanilla box in front of the chest. With health mode off every one
 * answers as the vanilla box did. The victim faces +Z, so its left arm is on +X (Minecraft's yaw convention), and a
 * mock player has no pose history, so its current pose is the one tested.
 *
 * <p>A bullet of TACZ Refabricated picks through none of those: TACZ tests the entities on its path itself. That test
 * ({@code EntityUtil.getHitResult}, {@code findEntitiesOnPath}) is checked the same way, and that the part it entered
 * is the part the bullet's damage lands on ({@code compat.tacz.TaczBulletHits}). TACZ is optional and not on the
 * compile classpath, so it is reached by reflection, and without it those tests pass without checking anything.</p>
 *
 * 健康模式开启时，玩家按其身体部位箱体、而非原版碰撞箱被命中（所有者 2026-12-03）：原版的实体射线选取
 * （{@code ProjectileUtil.raycast} 即准星；{@code ProjectileUtil.getEntityCollision} 即 Wathe 的枪与刀选靶及原版投射物）、延迟补偿的
 * 即时射线体积以及 {@link PlayerHitVolumes} 的各项查询，都能找到伸出原版碰撞箱的手臂与躺在其 0.2 格碰撞箱之外很远处的睡觉身体，
 * 且都找不到原版碰撞箱内胸前的空当。健康模式关闭时，每一项都与原版碰撞箱的回答一致。受害者面朝 +Z，因此其左臂在 +X 一侧
 * （Minecraft 的偏航角约定）；模拟玩家没有姿态历史，因此测试的是其当前姿态。
 *
 * <p>TACZ Refabricated 的子弹不经过上述任何一种选取：TACZ 自行检测子弹路径上的实体。该检测（{@code EntityUtil.getHitResult}、
 * {@code findEntitiesOnPath}）在这里按同样方式检验，并检验它判定进入的部位就是该子弹伤害所落的部位
 * （{@code compat.tacz.TaczBulletHits}）。TACZ 是可选模组，不在编译类路径上，因此经反射调用；没有它时这些测试不做任何检查直接通过。</p>
 */
public final class PartHitboxTargetingGameTest implements FabricGameTest {
    /** One pixel of the player model at scale 1. / 1 倍缩放下玩家模型的一个像素。 */
    private static final double PX = 1.875 / 32.0;
    private static final double EPS = 1.0e-6;
    /** Arm height of a standing body: between the hand (12 px) and the shoulder (24 px). / 站立身体的手臂高度。 */
    private static final double ARM_HEIGHT = 18 * PX;
    /** Inside the left arm (4..8 px), outside the 0.3 half-width of the vanilla box. / 左臂内、原版碰撞箱半宽 0.3 之外。 */
    private static final double ARM_SIDE = 0.4;
    /** In front of the chest (2 px deep), still inside the vanilla box. / 胸前（深 2 像素）之外，仍在原版碰撞箱内。 */
    private static final double CHEST_GAP = 0.25;
    /** Head height of a standing body: between the neck (24 px) and the crown (32 px). / 站立身体的头部高度：颈部（24 像素）与头顶（32 像素）之间。 */
    private static final double HEAD_HEIGHT = 28 * PX;
    /**
     * A quarter pixel under the neck: the chest, yet within the quarter block around eye height (1.62) that TACZ's own
     * rule calls a headshot. / 颈部以下四分之一像素：属于胸部，却仍在 TACZ 自身规则判为爆头的“眼睛高度（1.62）上下四分之一格”之内。
     */
    private static final double UNDER_NECK_HEIGHT = 23.75 * PX;
    /** Leg height of a standing body: between the ankle (1.2 px) and the hip (12 px). / 站立身体的腿部高度：脚踝（1.2 像素）与髋部（12 像素）之间。 */
    private static final double LEG_HEIGHT = 6 * PX;
    /** Inside the left leg (0..4 px). / 左腿内（0..4 像素）。 */
    private static final double LEG_SIDE = 2 * PX;
    /**
     * How far behind a sleeper's position a shot comes straight down: onto the shins (the soles are 1.52 behind), and,
     * an arrow's quarter block of half width counted, still more than a block from the 0.2 box.
     * 射击在睡觉者位置后方多远处垂直落下：打在小腿上（脚底在后方 1.52 格），且算上箭四分之一格的半宽后，距 0.2 格碰撞箱仍超过一格。
     */
    private static final double SLEEPER_SHINS_BACK = 1.42;
    /** The margin of TACZ's own entity lookup around a bullet's path. / TACZ 自身围绕子弹路径查找实体的余量。 */
    private static final double TACZ_LOOKUP_REACH = 1.0;
    /** That margin where players are hit through their part boxes. / 玩家按部位箱体命中时的该余量。 */
    private static final double BODY_LOOKUP_REACH = 3.0;
    private static final Logger LOGGER = LoggerFactory.getLogger("sparkdlc_gametest");

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theArmOutsideTheVanillaBoxIsHitOnlyInHealthMode(TestContext context) {
        Scene scene = new Scene(context, "arm");
        try {
            Vec3d feet = scene.victim.getPos();
            // Along -Z through the left arm. / 沿 -Z 穿过左臂。
            Vec3d start = feet.add(ARM_SIDE, ARM_HEIGHT, 3.0);
            Vec3d end = feet.add(ARM_SIDE, ARM_HEIGHT, -3.0);

            scene.healthMode(true);
            EntityHitResult crosshair = scene.crosshair(start, end);
            check(crosshair != null && crosshair.getEntity() == scene.victim,
                    "health mode: the crosshair does not find the arm: " + crosshair);
            checkNear(crosshair.getPos().z, feet.z + 2 * PX, "health mode: the crosshair enters the arm's front face");
            checkNear(crosshair.getPos().x, feet.x + ARM_SIDE, "health mode: the crosshair entry stays on the ray");
            check(scene.collision(start, end, 0.0F) == scene.victim, "health mode: a gun pick misses the arm");
            check(scene.collision(start, end, 0.3F) == scene.victim, "health mode: a projectile misses the arm");
            BodyPartHit part = BodyHitboxes.resolve(null, scene.victim, start, end);
            check(part.part() == BodyPart.LEFT_ARM && part.direct(), "the ray is not on the left arm: " + part);
            Vec3d inArm = feet.add(ARM_SIDE, ARM_HEIGHT, 0.0);
            check(PlayerHitVolumes.contains(scene.victim, inArm, 0.0), "health mode: the arm is not in the volumes");
            check(inAny(PlayerHitboxHistory.hitVolumes(scene.shooter, scene.victim, 0.0), inArm),
                    "health mode: no lag-compensated volume holds the arm");
            check(inAny(PlayerHitboxHistory.projectileHitVolumes(scene.victim, 0.0), inArm),
                    "health mode: no projectile volume holds the arm");
            check(PlayerHitVolumes.intersects(scene.victim, new Box(inArm, inArm).expand(0.01)),
                    "health mode: a small box at the arm does not touch the player");

            scene.healthMode(false);
            check(scene.crosshair(start, end) == null, "vanilla: the crosshair found an arm outside the box");
            check(scene.collision(start, end, 0.0F) == null, "vanilla: a gun pick found an arm outside the box");
            check(!PlayerHitVolumes.contains(scene.victim, inArm, 0.0), "vanilla: the arm is in the volume");
            check(!inAny(PlayerHitboxHistory.hitVolumes(scene.shooter, scene.victim, 0.0), inArm),
                    "vanilla: a lag-compensated volume holds the arm");
            check(PlayerHitVolumes.current(scene.victim).equals(List.of(scene.victim.getBoundingBox())),
                    "vanilla: the current volumes are not the vanilla box");
        } finally {
            scene.restore();
        }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theEmptyFrontOfTheVanillaBoxIsHitOnlyWithoutHealthMode(TestContext context) {
        Scene scene = new Scene(context, "gap");
        try {
            Vec3d feet = scene.victim.getPos();
            // Along -X in front of the chest and arms. / 沿 -X 掠过胸前与双臂之前。
            Vec3d start = feet.add(3.0, ARM_HEIGHT, CHEST_GAP);
            Vec3d end = feet.add(-3.0, ARM_HEIGHT, CHEST_GAP);
            Vec3d inGap = feet.add(0.0, ARM_HEIGHT, CHEST_GAP);

            scene.healthMode(true);
            check(scene.crosshair(start, end) == null, "health mode: the crosshair found the empty front");
            check(scene.collision(start, end, 0.0F) == null, "health mode: a gun pick found the empty front");
            check(!PlayerHitVolumes.contains(scene.victim, inGap, 0.0), "health mode: the empty front is in the body");
            check(!inAny(PlayerHitboxHistory.hitVolumes(scene.shooter, scene.victim, 0.0), inGap),
                    "health mode: a lag-compensated volume holds the empty front");
            // A projectile's 0.3 margin reaches the chest from 0.25 out. / 投射物 0.3 的余量可从 0.25 外够到胸部。
            check(scene.collision(start, end, 0.3F) == scene.victim, "health mode: the margin of a projectile is lost");

            scene.healthMode(false);
            EntityHitResult crosshair = scene.crosshair(start, end);
            check(crosshair != null && crosshair.getEntity() == scene.victim,
                    "vanilla: the crosshair misses the box: " + crosshair);
            checkNear(crosshair.getPos().x, scene.victim.getBoundingBox().maxX, "vanilla: entry on the box face");
            check(scene.collision(start, end, 0.0F) == scene.victim, "vanilla: a gun pick misses the box");
            check(PlayerHitVolumes.contains(scene.victim, inGap, 0.0), "vanilla: the box does not hold the front");
            check(inAny(PlayerHitboxHistory.hitVolumes(scene.shooter, scene.victim, 0.0), inGap),
                    "vanilla: no lag-compensated volume holds the front");
        } finally {
            scene.restore();
        }
        context.complete();
    }

    /**
     * A sleeping body lies along its yaw with the soles about 1.5 blocks behind the position, while vanilla shrinks
     * its box to 0.2 at the position: a shot down onto the legs hits only in health mode, and the envelope reaches it.
     * 睡觉的身体沿其偏航角躺下，脚底约在位置后方 1.5 格处，而原版把其碰撞箱缩为位置处的 0.2 格：向下打在腿上的射击只有在健康
     * 模式下才命中，包络也能够到那里。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aSleepingBodyIsHitWhereItLies(TestContext context) {
        Scene scene = new Scene(context, "sleeper");
        try {
            scene.victim.setPose(EntityPose.SLEEPING);
            check(scene.victim.getBoundingBox().getLengthX() < 0.3, "vanilla did not shrink the sleeping box: "
                    + scene.victim.getBoundingBox());
            Vec3d feet = scene.victim.getPos();
            Vec3d start = feet.add(0.05, 2.0, -1.2);
            Vec3d end = feet.add(0.05, -1.0, -1.2);

            scene.healthMode(true);
            EntityHitResult crosshair = scene.crosshair(start, end);
            check(crosshair != null && crosshair.getEntity() == scene.victim,
                    "health mode: the crosshair misses the sleeping legs: " + crosshair);
            check(scene.collision(start, end, 0.0F) == scene.victim, "health mode: a knife pick misses the legs");
            BodyPartHit part = BodyHitboxes.resolve(null, scene.victim, start, end);
            check((part.part() == BodyPart.LEFT_LEG || part.part() == BodyPart.RIGHT_LEG) && part.direct(),
                    "the shot down at the shins is not on a leg: " + part);
            check(PlayerHitVolumes.envelope(scene.victim).contains(feet.add(0.05, 0.0, -1.2)),
                    "health mode: the envelope does not reach the legs");

            scene.healthMode(false);
            check(scene.crosshair(start, end) == null, "vanilla: the crosshair found legs outside the 0.2 box");
            check(scene.collision(start, end, 0.0F) == null, "vanilla: a pick found legs outside the 0.2 box");
        } finally {
            scene.victim.setPose(EntityPose.STANDING);
            scene.restore();
        }
        context.complete();
    }

    /**
     * TACZ's own test of one entity for a bullet flying {@code start → end}. Health mode on: the arm beside the
     * vanilla box is hit and the empty front inside it is not, a headshot is a hit on the head box and nothing else,
     * and the part the bullet entered is the part its damage lands on. Health mode off: TACZ's test of the vanilla
     * box is back.
     * TACZ 自身对沿 {@code start → end} 飞行的子弹所做的单个实体检测。健康模式开启：原版碰撞箱旁的手臂被命中，箱内胸前的空当不被
     * 命中；爆头就是命中头部箱体，别无其他；子弹进入的部位就是其伤害所落的部位。健康模式关闭：恢复为 TACZ 对原版碰撞箱的检测。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aTaczBulletIsTestedAgainstThePartBoxesOnlyInHealthMode(TestContext context) {
        TaczSeam tacz = tacz("a bullet's test against the part boxes");
        if (tacz == null) {
            context.complete();
            return;
        }
        Scene scene = new Scene(context, "tacz");
        try {
            standStill(scene.victim);
            Vec3d feet = scene.victim.getPos();
            // Along -Z through the left arm; along -X in front of the chest and arms.
            // 沿 -Z 穿过左臂；沿 -X 掠过胸前与双臂之前。
            Vec3d armStart = feet.add(ARM_SIDE, ARM_HEIGHT, 3.0);
            Vec3d armEnd = feet.add(ARM_SIDE, ARM_HEIGHT, -3.0);
            Vec3d gapStart = feet.add(3.0, ARM_HEIGHT, CHEST_GAP);
            Vec3d gapEnd = feet.add(-3.0, ARM_HEIGHT, CHEST_GAP);

            scene.healthMode(true);
            Shot arm = tacz.fire(scene, armStart, armEnd);
            check(arm.hit() != null && arm.hit().entity() == scene.victim,
                    "health mode: a bullet misses the arm: " + arm.hit());
            checkNear(arm.hit().pos().z, feet.z + 2 * PX, "health mode: the bullet enters the arm's front face");
            checkNear(arm.hit().pos().x, feet.x + ARM_SIDE, "health mode: the bullet's entry stays on its path");
            check(!arm.hit().headshot(), "health mode: a hit on the arm is a headshot");
            checkStruck(scene, arm.bullet(), BodyPart.LEFT_ARM, "health mode: a bullet that entered the left arm");

            Shot gap = tacz.fire(scene, gapStart, gapEnd);
            check(gap.hit() == null, "health mode: a bullet found the empty front: " + gap.hit());

            // Along -Z through the head, under the neck and through the left leg. / 沿 -Z 穿过头部、颈部下方与左腿。
            Shot head = tacz.fire(scene, feet.add(0.0, HEAD_HEIGHT, 3.0), feet.add(0.0, HEAD_HEIGHT, -3.0));
            check(head.hit() != null && head.hit().entity() == scene.victim,
                    "health mode: a bullet misses the head: " + head.hit());
            check(head.hit().headshot(), "health mode: a hit on the head box is no headshot");
            checkStruck(scene, head.bullet(), BodyPart.HEAD, "health mode: a bullet that entered the head");

            Shot neck = tacz.fire(scene, feet.add(0.0, UNDER_NECK_HEIGHT, 3.0),
                    feet.add(0.0, UNDER_NECK_HEIGHT, -3.0));
            check(neck.hit() != null && neck.hit().entity() == scene.victim,
                    "health mode: a bullet misses the top of the chest: " + neck.hit());
            check(!neck.hit().headshot(), "health mode: a hit under the head box is a headshot");
            checkStruck(scene, neck.bullet(), BodyPart.CHEST, "health mode: a bullet that entered under the neck");

            Shot leg = tacz.fire(scene, feet.add(LEG_SIDE, LEG_HEIGHT, 3.0), feet.add(LEG_SIDE, LEG_HEIGHT, -3.0));
            check(leg.hit() != null && leg.hit().entity() == scene.victim,
                    "health mode: a bullet misses the leg: " + leg.hit());
            check(!leg.hit().headshot(), "health mode: a hit on the leg is a headshot");
            checkStruck(scene, leg.bullet(), BodyPart.LEFT_LEG, "health mode: a bullet that entered the left leg");

            scene.healthMode(false);
            Shot vanillaArm = tacz.fire(scene, armStart, armEnd);
            check(vanillaArm.hit() == null, "vanilla: a bullet found an arm outside the box: " + vanillaArm.hit());
            Shot vanillaGap = tacz.fire(scene, gapStart, gapEnd);
            check(vanillaGap.hit() != null && vanillaGap.hit().entity() == scene.victim,
                    "vanilla: a bullet misses the box: " + vanillaGap.hit());
        } finally {
            scene.restore();
        }
        context.complete();
    }

    /**
     * The part TACZ's test found a bullet to enter outranks the ray the body-health pool would cast for that bullet
     * itself: a bullet lying on a path to the left leg and flying along it lands on the leg while nobody resolved
     * it, on the head once its test found the head, and another bullet on the same flight is not concerned. With
     * health mode off the test names no part, so the flight ray decides again.
     * TACZ 的检测判定子弹进入的部位，优先于部位血量池自己为该子弹投出的射线：一颗位于通往左腿的路径上并沿其飞行的子弹，在无人判定时
     * 落在腿上；其检测找到头部之后落在头上；同一飞行路径上的另一颗子弹不受影响。健康模式关闭时该检测不指明任何部位，因此仍由
     * 飞行射线决定。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void thePartATaczBulletEnteredOutranksItsFlightRay(TestContext context) {
        TaczSeam tacz = tacz("the part a bullet entered against its flight ray");
        if (tacz == null) {
            context.complete();
            return;
        }
        Scene scene = new Scene(context, "told");
        try {
            standStill(scene.victim);
            Vec3d feet = scene.victim.getPos();
            Vec3d headStart = feet.add(0.0, HEAD_HEIGHT, 3.0);
            Vec3d headEnd = feet.add(0.0, HEAD_HEIGHT, -3.0);
            Vec3d legStart = feet.add(LEG_SIDE, LEG_HEIGHT, 3.0);
            Vec3d legEnd = feet.add(LEG_SIDE, LEG_HEIGHT, -3.0);

            scene.healthMode(true);
            ArrowEntity bullet = bullet(scene, legStart, legEnd);
            checkStruck(scene, bullet, BodyPart.LEFT_LEG, "a bullet nobody resolved, flying at the left leg");
            // Nothing moves: only TACZ's test is asked, about a path through the head.
            // 什么都不移动：只向 TACZ 的检测询问一条穿过头部的路径。
            BulletHit head = tacz.hitResult(bullet, scene.victim, headStart, headEnd);
            check(head != null && head.entity() == scene.victim && head.headshot(),
                    "health mode: the bullet's test misses the head: " + head);
            check(bullet.getBoundingBox().getCenter().distanceTo(legStart) < EPS
                            && bullet.getVelocity().distanceTo(legEnd.subtract(legStart)) < EPS,
                    "the bullet still lies on the path to the leg");
            checkStruck(scene, bullet, BodyPart.HEAD, "a bullet found to enter the head, still flying at the left leg");
            checkStruck(scene, bullet(scene, legStart, legEnd), BodyPart.LEFT_LEG,
                    "another bullet on the same flight, resolved by nobody");

            scene.healthMode(false);
            ArrowEntity plain = bullet(scene, legStart, legEnd);
            check(tacz.hitResult(plain, scene.victim, headStart, headEnd) != null,
                    "vanilla: a bullet at head height misses the box");
            checkStruck(scene, plain, BodyPart.LEFT_LEG, "vanilla: a bullet TACZ tested against the box");
        } finally {
            scene.restore();
        }
        context.complete();
    }

    /**
     * TACZ gathers the entities to test from a box around the bullet's path, by their vanilla boxes: a sleeper's 0.2
     * box is more than a block from a shot down onto its shins. With health mode on the lookup reaches the whole body,
     * so the shot is found, on a leg; with health mode off TACZ's own reach is back and the shot finds nobody.
     * TACZ 从围绕子弹路径的箱体中、按原版碰撞箱收集待检测的实体：睡觉者 0.2 格的碰撞箱距离向下打在其小腿上的射击超过一格。健康模式
     * 开启时该查找够得到整个身体，因此这一枪被找到，落在腿上；健康模式关闭时恢复为 TACZ 自己的余量，这一枪找不到任何人。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aTaczBulletFindsASleepingBodyBesideItsVanillaBox(TestContext context) {
        TaczSeam tacz = tacz("the lookup around a bullet's path");
        if (tacz == null) {
            context.complete();
            return;
        }
        Scene scene = new Scene(context, "taczbed");
        try {
            standStill(scene.victim);
            scene.victim.setPose(EntityPose.SLEEPING);
            Box box = scene.victim.getBoundingBox();
            check(box.getLengthX() < 0.3, "vanilla did not shrink the sleeping box: " + box);
            Vec3d feet = scene.victim.getPos();
            Vec3d start = feet.add(0.05, 2.0, -SLEEPER_SHINS_BACK);
            Vec3d end = feet.add(0.05, -1.0, -SLEEPER_SHINS_BACK);

            scene.healthMode(true);
            ArrowEntity bullet = bullet(scene, start, end);
            // What TACZ looks entities up in, before its margin. / TACZ 查找实体所用的箱体，尚未加余量。
            Box path = bullet.getBoundingBox().stretch(bullet.getVelocity());
            check(!path.expand(TACZ_LOOKUP_REACH).intersects(box),
                    "the shot is within TACZ's own reach of the sleeping box, so it would prove nothing");
            check(path.expand(BODY_LOOKUP_REACH).intersects(box), "the shot is out of the widened reach as well");
            BodyPartHit part = BodyHitboxes.resolve(null, scene.victim, start, end);
            check((part.part() == BodyPart.LEFT_LEG || part.part() == BodyPart.RIGHT_LEG) && part.direct(),
                    "the shot down at the shins is not on a leg: " + part);

            List<BulletHit> found = tacz.entitiesOnPath(bullet, start, end);
            BulletHit hit = resultFor(found, scene.victim);
            check(hit != null, "health mode: the lookup misses the body lying beside its box: " + found);
            check(!hit.headshot(), "health mode: a hit on a sleeper's leg is a headshot");
            checkStruck(scene, bullet, part.part(), "health mode: a bullet that entered a sleeper's leg");

            scene.healthMode(false);
            ArrowEntity plain = bullet(scene, start, end);
            found = tacz.entitiesOnPath(plain, start, end);
            check(resultFor(found, scene.victim) == null, "vanilla: a bullet found legs outside the 0.2 box: " + found);
        } finally {
            scene.victim.setPose(EntityPose.STANDING);
            scene.restore();
        }
        context.complete();
    }

    private static boolean inAny(List<Box> volumes, Vec3d point) {
        for (Box volume : volumes) {
            if (volume.contains(point)) {
                return true;
            }
        }
        return false;
    }

    /**
     * TACZ's entity test, or null when TACZ is not on this runtime: said in the log, and the test passes unchecked.
     * TACZ 的实体检测；TACZ 不在运行环境中时为 null：在日志中说明，测试不做检查直接通过。
     */
    private static @Nullable TaczSeam tacz(String what) {
        if (!TaczGuns.isLoaded()) {
            LOGGER.info("PartHitboxTargetingGameTest: TACZ is not on this runtime, {} is not checked", what);
            return null;
        }
        return new TaczSeam();
    }

    /**
     * A vanilla arrow of the scene's shooter standing in for a TACZ bullet (TACZ's test takes any projectile): the
     * middle of its box is at {@code start} and it moves {@code start → end} in one tick, so the box TACZ looks
     * entities up in lies around that path, and so does the ray the body-health pool casts for a projectile itself.
     * Not spawned.
     * 以场景射手的一支原版箭充当 TACZ 子弹（TACZ 的检测接受任何投射物）：其碰撞箱中心位于 {@code start}，并在一刻内沿
     * {@code start → end} 移动，因此 TACZ 查找实体所用的箱体围绕这条路径，部位血量池自己为投射物投出的射线也沿着它。不生成到世界中。
     */
    private static ArrowEntity bullet(Scene scene, Vec3d start, Vec3d end) {
        ArrowEntity bullet = EntityType.ARROW.create(scene.world);
        if (bullet == null) {
            throw new GameTestException("no arrow entity");
        }
        bullet.setOwner(scene.shooter);
        bullet.setPosition(start.x, start.y - bullet.getHeight() / 2.0, start.z);
        bullet.setVelocity(end.subtract(start));
        return bullet;
    }

    /**
     * Makes {@code player} motionless for TACZ's own test of the vanilla box. TACZ stretches and shifts that box by
     * the target's move since the last tick: nothing for a player its latency fix has no record of, but
     * {@code position - lastRender} when that fix is switched off, and {@code setPosition} leaves a mock player's
     * {@code lastRender} where its constructor spawned it.
     * 让 {@code player} 对 TACZ 自身的原版碰撞箱检测而言静止不动。TACZ 会按目标上一刻以来的位移拉伸并平移该碰撞箱：其延迟修正
     * 对没有记录的玩家取零，但该修正关闭时取 {@code 位置 - lastRender}；而 {@code setPosition} 不会改动模拟玩家的
     * {@code lastRender}，它仍停留在构造函数放置它的地方。
     */
    private static void standStill(ServerPlayerEntity player) {
        player.refreshPositionAndAngles(player.getX(), player.getY(), player.getZ(), player.getYaw(),
                player.getPitch());
    }

    /**
     * Checks the parts the body-health pool lands a vanilla hit on the victim on when its direct source is
     * {@code bullet}: exactly {@code expected}. / 检验直接来源为 {@code bullet} 的原版受击被部位血量池落在受害者的哪些部位：
     * 恰为 {@code expected}。
     */
    private static void checkStruck(Scene scene, ArrowEntity bullet, BodyPart expected, String what) {
        Set<BodyPart> struck = BodyDamageService.targetsOf(scene.victim,
                scene.world.getDamageSources().arrow(bullet, scene.shooter));
        check(struck.equals(EnumSet.of(expected)), what + " lands on " + struck + ", not on " + expected);
    }

    /** The result for {@code entity} among {@code hits}, or null. / {@code hits} 中属于 {@code entity} 的结果；没有则为 null。 */
    private static @Nullable BulletHit resultFor(List<BulletHit> hits, Entity entity) {
        for (BulletHit hit : hits) {
            if (hit.entity() == entity) {
                return hit;
            }
        }
        return null;
    }

    /** What TACZ's {@code EntityResult} says. / TACZ 的 {@code EntityResult} 的内容。 */
    private record BulletHit(Entity entity, Vec3d pos, boolean headshot) {
    }

    /** A bullet and what TACZ's test answered for it, null for "not hit". / 一颗子弹及 TACZ 的检测对它的回答，null 表示“未命中”。 */
    private record Shot(ArrowEntity bullet, @Nullable BulletHit hit) {
    }

    /**
     * TACZ's {@code com.tacz.guns.util.EntityUtil}, reached by reflection because TACZ is not on the compile
     * classpath; a development runtime has it in yarn names, so the parameter types are the ones written here. A
     * failure to reach it, or an exception thrown inside it, is a {@link GameTestException} that says which.
     * TACZ 的 {@code com.tacz.guns.util.EntityUtil}；TACZ 不在编译类路径上，因此经反射调用。开发运行环境中的 TACZ 使用 yarn 名称，
     * 因此参数类型即这里所写的类型。无法访问它，或其内部抛出异常，都会成为说明原因的 {@link GameTestException}。
     */
    private static final class TaczSeam {
        // EntityResult getHitResult(ProjectileEntity bullet, Entity entity, Vec3d start, Vec3d end), protected static
        private final Method getHitResult;
        // List<EntityResult> findEntitiesOnPath(ProjectileEntity bullet, Vec3d start, Vec3d end), public static
        private final Method findEntitiesOnPath;

        TaczSeam() {
            try {
                Class<?> util = Class.forName("com.tacz.guns.util.EntityUtil");
                getHitResult = util.getDeclaredMethod("getHitResult", ProjectileEntity.class, Entity.class,
                        Vec3d.class, Vec3d.class);
                getHitResult.setAccessible(true);
                findEntitiesOnPath = util.getDeclaredMethod("findEntitiesOnPath", ProjectileEntity.class,
                        Vec3d.class, Vec3d.class);
                findEntitiesOnPath.setAccessible(true);
            } catch (ReflectiveOperationException | RuntimeException failure) {
                throw failed("cannot reach TACZ's EntityUtil", failure);
            }
        }

        /** TACZ's test of {@code target} for {@code bullet} flying {@code start → end}. / TACZ 对沿 {@code start → end} 飞行的 {@code bullet} 检测 {@code target}。 */
        @Nullable BulletHit hitResult(ProjectileEntity bullet, Entity target, Vec3d start, Vec3d end) {
            return read(call(getHitResult, bullet, target, start, end));
        }

        /** A fresh bullet along {@code start → end} and TACZ's test of the victim for it. / 沿 {@code start → end} 的一颗新子弹，以及 TACZ 为它对受害者所做的检测。 */
        Shot fire(Scene scene, Vec3d start, Vec3d end) {
            ArrowEntity bullet = bullet(scene, start, end);
            return new Shot(bullet, hitResult(bullet, scene.victim, start, end));
        }

        /** Everything TACZ finds for {@code bullet} flying {@code start → end}. / TACZ 为沿 {@code start → end} 飞行的 {@code bullet} 找到的全部结果。 */
        List<BulletHit> entitiesOnPath(ProjectileEntity bullet, Vec3d start, Vec3d end) {
            Object answer = call(findEntitiesOnPath, bullet, start, end);
            if (!(answer instanceof List<?> results)) {
                throw new GameTestException("TACZ's findEntitiesOnPath answered " + answer);
            }
            List<BulletHit> hits = new ArrayList<>();
            for (Object result : results) {
                hits.add(read(result));
            }
            return hits;
        }

        private static @Nullable Object call(Method method, Object... arguments) {
            try {
                return method.invoke(null, arguments);
            } catch (InvocationTargetException failure) {
                // What TACZ, or the mod's handler inside it, threw. / TACZ 或其中本模组的处理器抛出的异常。
                throw failed("TACZ's " + method.getName() + " threw", failure.getCause());
            } catch (ReflectiveOperationException | RuntimeException failure) {
                throw failed("cannot call TACZ's " + method.getName(), failure);
            }
        }

        private static @Nullable BulletHit read(@Nullable Object result) {
            if (result == null) {
                return null;
            }
            try {
                Class<?> type = result.getClass();
                return new BulletHit((Entity) type.getMethod("getEntity").invoke(result),
                        (Vec3d) type.getMethod("getHitPos").invoke(result),
                        (Boolean) type.getMethod("isHeadshot").invoke(result));
            } catch (ReflectiveOperationException | RuntimeException failure) {
                throw failed("cannot read TACZ's result " + result.getClass().getName(), failure);
            }
        }

        private static GameTestException failed(String what, @Nullable Throwable cause) {
            GameTestException failure = new GameTestException(what + ": " + cause);
            if (cause != null) {
                failure.initCause(cause);
            }
            return failure;
        }
    }

    /**
     * A shooter aloft and a victim standing at (1, 2, 1) facing +Z, both real server players in the world; the
     * health-mode switch is put back by {@link #restore}.
     * 空中的射手与站在 (1, 2, 1)、面朝 +Z 的受害者，两者都是世界中的真实服务端玩家；健康模式开关由 {@link #restore} 恢复。
     */
    private static final class Scene {
        final ServerWorld world;
        final ServerPlayerEntity shooter;
        final ServerPlayerEntity victim;
        private final HealthModeComponent mode;
        private final boolean modeBefore;

        Scene(TestContext context, String name) {
            world = context.getWorld();
            mode = HealthModeComponent.KEY.get(world.getServer().getScoreboard());
            modeBefore = mode.isEnabled();
            shooter = newPlayer(context, name + "_shooter");
            shooter.setPosition(Vec3d.ofBottomCenter(context.getAbsolutePos(new BlockPos(4, 6, 4))));
            victim = newPlayer(context, name + "_victim");
            victim.setPosition(Vec3d.ofBottomCenter(context.getAbsolutePos(new BlockPos(1, 2, 1))));
            victim.setYaw(0.0F);
            victim.setHeadYaw(0.0F);
            victim.bodyYaw = 0.0F;
            victim.setPitch(0.0F);
            check(world.spawnEntity(shooter) && world.spawnEntity(victim), "the players are in the world");
        }

        void healthMode(boolean on) {
            mode.setEnabled(on);
            check(PlayerHitVolumes.usesBodyParts(world) == on, "the switch does not answer " + on);
        }

        /** Vanilla's crosshair pick along the ray, as {@code GameRenderer} asks it. / 沿射线的原版准星选取。 */
        @Nullable EntityHitResult crosshair(Vec3d start, Vec3d end) {
            Box search = new Box(start, end).expand(1.0);
            return ProjectileUtil.raycast(shooter, start, end, search, onlyVictim(), start.squaredDistanceTo(end));
        }

        /** Vanilla's entity collision along the ray with {@code margin}. / 沿射线、余量为 {@code margin} 的原版实体碰撞。 */
        @Nullable Entity collision(Vec3d start, Vec3d end, float margin) {
            Box search = new Box(start, end).expand(1.0);
            EntityHitResult hit = ProjectileUtil.getEntityCollision(world, shooter, start, end, search, onlyVictim(),
                    margin);
            return hit == null ? null : hit.getEntity();
        }

        private Predicate<Entity> onlyVictim() {
            return entity -> entity == victim;
        }

        void restore() {
            mode.setEnabled(modeBefore);
            for (ServerPlayerEntity player : List.of(shooter, victim)) {
                if (!player.isRemoved()) {
                    player.remove(Entity.RemovalReason.DISCARDED);
                }
            }
        }
    }

    /** See {@code ProjectileBodyHitGameTest#newPlayer}. / 见 {@code ProjectileBodyHitGameTest#newPlayer}。 */
    private static ServerPlayerEntity newPlayer(TestContext context, String name) {
        ServerWorld world = context.getWorld();
        UUID uuid = UUID.nameUUIDFromBytes(("sparkdlc-gametest-part-hitbox-" + name)
                .getBytes(StandardCharsets.UTF_8));
        ServerPlayerEntity player = new ServerPlayerEntity(world.getServer(), world, new GameProfile(uuid, name),
                SyncedClientOptions.createDefault());
        new DeafNetworkHandler(player);
        return player;
    }

    /** Sends nothing; its superclass makes it the player's handler. / 不发送任何数据；其父类会把它设为该玩家的处理器。 */
    private static final class DeafNetworkHandler extends ServerPlayNetworkHandler {
        DeafNetworkHandler(ServerPlayerEntity player) {
            super(player.getServer(), new ClientConnection(NetworkSide.CLIENTBOUND), player,
                    ConnectedClientData.createDefault(player.getGameProfile(), false));
        }

        @Override
        public void send(Packet<?> packet, @Nullable PacketCallbacks callbacks) {
        }
    }

    private static void checkNear(double actual, double expected, String what) {
        check(Math.abs(actual - expected) < EPS, what + ": expected " + expected + " but was " + actual);
    }

    private static void check(boolean condition, String what) {
        if (!condition) {
            throw new GameTestException(what);
        }
    }
}
