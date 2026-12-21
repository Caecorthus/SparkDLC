package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.SparkDlcEntities;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.entity.M67GrenadeEntity;
import dev.caecorthus.sparkdlc.health.BodyArmorSlot;
import dev.caecorthus.sparkdlc.health.BodyDamageRules;
import dev.caecorthus.sparkdlc.health.BodyDamageService;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.BodyHealthRules;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.health.hitbox.BodyHitboxes;
import dev.caecorthus.sparkdlc.health.hitbox.BodyPose;
import dev.caecorthus.sparkdlc.health.hitbox.BodyStance;
import dev.caecorthus.sparkdlc.item.grenade.BlastBodyRays;
import dev.caecorthus.sparkdlc.item.grenade.BlastRayGeometry;
import dev.caecorthus.sparkdlc.item.grenade.BlastVictims;
import dev.caecorthus.sparkdlc.item.grenade.GrenadeBlastGeometry;
import dev.caecorthus.sparkdlc.item.grenade.GrenadeBlastRules;
import dev.caecorthus.sparkdlc.item.grenade.GrenadeBlastService;
import dev.caecorthus.sparkdlc.item.m67.M67Rules;
import dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor;
import dev.caecorthus.sparkdlc.net.FirePotionLauncherC2SPacket;
import dev.caecorthus.sparkdlc.role.civilian.bear.BearItems;
import dev.caecorthus.sparkdlc.role.killer.bomber.drone.DroneRules;
import dev.caecorthus.sparkdlc.role.witch.potiongunner.PotionGunnerRules;
import dev.caecorthus.sparkdlc.role.witch.potiongunner.PotionShellType;
import dev.caecorthus.sparkdlc.role.witch.potiongunner.launcher.PotionLauncherFireService;
import dev.caecorthus.sparkdlc.role.witch.potiongunner.launcher.PotionLauncherLoad;
import dev.caecorthus.sparkdlc.role.witch.potiongunner.shell.PotionBlastContext;
import dev.caecorthus.sparkdlc.role.witch.potiongunner.shell.PotionBlastHit;
import dev.caecorthus.sparkdlc.role.witch.potiongunner.shell.PotionBlastResolver;
import dev.caecorthus.sparkdlc.role.witch.potiongunner.shell.PotionBlastService;
import dev.caecorthus.sparkdlc.role.witch.potiongunner.shell.PotionShellEntity;
import dev.caecorthus.sparkdlc.role.witch.potiongunner.shell.effect.TrShellEffect;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.cca.GameTimeComponent;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.entity.GrenadeEntity;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheEntities;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.damage.DamageSources;
import net.minecraft.inventory.StackReference;
import net.minecraft.item.ItemStack;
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
import net.minecraft.util.ClickType;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

/**
 * Blasts on the body-health pool (health mode): where the pool covers a player, the Wathe grenade, the M67, the
 * bomb drone and the Potion Gunner's TR shell do not kill outright but cast
 * {@link GrenadeBlastRules#BODY_RAY_COUNT} rays and damage the body part each ray strikes first.
 *
 * <p>The first half needs no world: the directions ({@link BlastRayGeometry#directions}), what a fan of rays strikes
 * in open air, behind a body and from inside a body ({@link BlastRayGeometry#cast}), and the arithmetic of a hit with
 * an amount for each part ({@link BodyDamageRules#applyEach}). The second half runs on the server: real blocks in
 * the way, {@link BodyDamageService#damageEachPartThroughArmor} on a real player, and each blast in a faked running
 * round. The Wathe grenade explodes through Wathe's own {@code onCollision} with every mixin on it, and the TR shell
 * through its resolver and effect. The M67 and the bomb drone only explode for a thrower the player manager knows
 * and in a round Wathe initialised, which a test player and a faked round are not, so their blasts are driven
 * through the entry both call ({@link GrenadeBlastService#victims}, {@link BlastVictims#settle}) with their own
 * radius, damage per ray, killer and death-reason object.</p>
 *
 * <p>Wherever a server result is compared with the pure caster, the expected pool is what the pure rule gives for
 * the same pose in open air: the test then proves the wiring, and the pure tests above prove the rule.</p>
 *
 * 作用于部位血量池的爆炸（血量模式）：血量池覆盖某名玩家时，Wathe 手雷、M67、炸弹无人机与药炮手的 TR 弹不再直接击杀，而是投出
 * {@link GrenadeBlastRules#BODY_RAY_COUNT} 条射线，对每条射线最先击中的身体部位造成伤害。
 *
 * <p>前半部分不需要世界：射线方向（{@link BlastRayGeometry#directions}），一组射线在空旷处、在身体之后以及从身体内部出发时
 * 击中什么（{@link BlastRayGeometry#cast}），以及为每个部位各给一个数值的受击的算术（{@link BodyDamageRules#applyEach}）。
 * 后半部分在服务端运行：途中的真实方块、作用于真实玩家的 {@link BodyDamageService#damageEachPartThroughArmor}，以及伪造的
 * 进行中对局里的每种爆炸。Wathe 手雷经由 Wathe 自身的 {@code onCollision}（连同其上的全部 mixin）爆炸，TR 弹经由其判定器与
 * 效果。M67 与炸弹无人机只为玩家管理器认识的投掷者、并且只在 Wathe 初始化的对局中爆炸，测试玩家与伪造的对局都不满足，因此
 * 它们的爆炸通过二者共同调用的入口（{@link GrenadeBlastService#victims}、{@link BlastVictims#settle}）驱动，使用各自的半径、
 * 每条射线的伤害、凶手与死因对象。</p>
 *
 * <p>凡是把服务端结果与纯计算的投射器相比较之处，期望的血量池都是纯规则对同一姿态在空旷处给出的结果：该测试由此证明接线
 * 正确，而规则本身由上面的纯测试证明。</p>
 */
public final class BlastBodyDamageGameTest implements FabricGameTest {
    private static final Logger LOGGER = LoggerFactory.getLogger("sparkdlc_gametest");
    private static final BodyPart[] PARTS = BodyPart.values();
    private static final GrenadeBlastGeometry.Space OPEN_AIR = (from, to) -> 0.0;
    /** A blast lying on the floor: the centre of a grenade's quarter-block box. / 落在地面上的爆炸：手雷四分之一格碰撞箱的中心。 */
    private static final double FLOOR_BLAST_HEIGHT = 0.125;
    private static final float SOUTH = 0.0F;
    /** Where the thrower of a blast waits: far above the test, out of every blast. / 爆炸投掷者等待的位置：远在测试上方，任何爆炸都够不到。 */
    private static final BlockPos ALOFT = new BlockPos(1, 40, 1);
    private static final List<Kill> KILLS = new ArrayList<>();
    private static boolean listening;
    private static boolean recording;

    /** One committed death, as Wathe reported it. / Wathe 报告的一次已落定的死亡。 */
    private record Kill(ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer, Identifier reason) {
    }

    // ---- The rays / 射线 ----

    /**
     * The directions are unit vectors, the same on every call, and spread evenly: they add up to almost nothing,
     * every octant and every hemisphere holds its share, and no two are closer than three quarters of the mean
     * spacing.
     * 方向都是单位向量，每次调用结果相同，并且分布均匀：它们的总和几乎为零，每个卦限与每个半球各占其份，任意两个方向的间距都
     * 不小于平均间距的四分之三。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theRaysAreTheSameEvenlySpreadDirectionsEveryTime(TestContext context) {
        check(GrenadeBlastRules.BODY_RAY_COUNT == 1000, "a blast casts " + GrenadeBlastRules.BODY_RAY_COUNT + " rays");
        List<Vec3d> rays = BlastRayGeometry.bodyRayDirections();
        check(rays.size() == 1000, "the blast's directions: " + rays.size());
        check(rays.equals(BlastRayGeometry.directions(1000)) && rays.equals(BlastRayGeometry.bodyRayDirections()),
                "the directions differ from one call to the next");

        Vec3d sum = Vec3d.ZERO;
        int[] octants = new int[8];
        for (Vec3d ray : rays) {
            check(Math.abs(ray.length() - 1.0) < 1.0e-12, "a direction of length " + ray.length());
            sum = sum.add(ray);
            octants[(ray.x > 0 ? 1 : 0) | (ray.y > 0 ? 2 : 0) | (ray.z > 0 ? 4 : 0)]++;
        }
        check(sum.length() < 0.1, "1000 even directions add up to " + sum);
        for (int count : octants) {
            check(Math.abs(count - 125) <= 2, "the octants hold " + Arrays.toString(octants) + " of 1000 directions");
        }
        for (Vec3d axis : List.of(new Vec3d(1, 0, 0), new Vec3d(0, 0, 1), new Vec3d(1, 2, 3).normalize(),
                new Vec3d(-3, 1, 2).normalize(), new Vec3d(2, -5, 1).normalize())) {
            long ahead = rays.stream().filter(ray -> ray.dotProduct(axis) > 0.0).count();
            check(Math.abs(ahead - 500) <= 4, ahead + " of 1000 directions point along " + axis);
        }

        // 1000 points on the unit sphere own 4π / 1000 each: a spacing of about 0.112. / 单位球面上 1000 个点各占 4π / 1000：间距约 0.112。
        double closest = Double.POSITIVE_INFINITY;
        for (int i = 0; i < rays.size(); i++) {
            for (int j = i + 1; j < rays.size(); j++) {
                closest = Math.min(closest, rays.get(i).distanceTo(rays.get(j)));
            }
        }
        check(closest > 0.75 * Math.sqrt(4.0 * Math.PI / 1000.0), "two directions are only " + closest + " apart");
        context.complete();
    }

    /**
     * Open air, a standing player facing a blast on the floor: fewer rays strike the farther the blast is, none
     * beyond its reach, and the counts are the same every time (pinned at one bearing). The log line is the table of
     * what each of the four blasts does at 1 to 5 blocks.
     * 空旷处，站立的玩家面对地面上的爆炸：爆炸越远击中的射线越少，超出射程则为零，且每次的数量都相同（在一个方位上固定）。
     * 日志给出四种爆炸在 1 到 5 格处各自的结果表。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void inOpenAirFewerRaysStrikeTheFartherTheBlastIs(TestContext context) {
        int[] atFive = new int[6];
        for (int blocks = 1; blocks <= 5; blocks++) {
            atFive[blocks] = total(raysInFront(blocks, 5.0, BlastRayGeometry.Metric.SPHERE));
        }
        check(atFive[1] > atFive[2] && atFive[2] > atFive[3] && atFive[3] > atFive[4] && atFive[4] > atFive[5]
                && atFive[5] > 0, "the rays of a 5-block blast at 1 to 5 blocks: " + Arrays.toString(atFive));
        // About a twentieth of all rays at one block, a hundredth at three. / 一格处约占全部射线的二十分之一，三格处约百分之一。
        check(atFive[1] >= 45 && atFive[1] <= 70 && atFive[3] >= 7 && atFive[3] <= 15,
                "the share of the rays a body takes: " + Arrays.toString(atFive));
        // No randomness: this bearing (the blast south of a player facing south) always gives these counts.
        // 没有随机性：这个方位（爆炸位于面朝南的玩家的南侧）总是得到这些数量。
        check(Arrays.equals(atFive, new int[] {0, 56, 21, 11, 5, 3}), "the pinned ray counts at 1 to 5 blocks: "
                + Arrays.toString(atFive));
        // The feet are the bottom tenth of the leg boxes, so they take the lowest of the rays a leg took before.
        // 双脚是腿部箱体最下方的十分之一，因此它们接走的是原本落在腿上的最低处的射线。
        checkPool(raysInFront(1, 5.0, BlastRayGeometry.Metric.SPHERE), "the rays on each part at 1 block",
                4, 6, 6, 6, 6, 12, 13, 2, 1);
        checkPool(raysInFront(2, 5.0, BlastRayGeometry.Metric.SPHERE), "the rays on each part at 2 blocks",
                3, 2, 2, 3, 3, 3, 4, 1, 0);

        // The reach ends the rays: nothing at 4 blocks from a 3-block grenade, and what a 3-block one strikes at 3
        // blocks is the part of the body within 3 blocks, the feet end of it.
        // 射程终止射线：3 格手雷在 4 格处什么也击不中；它在 3 格处击中的只是身体位于 3 格以内的部分，即靠近脚的一端。
        check(total(raysInFront(4, 3.0, BlastRayGeometry.Metric.SPHERE)) == 0, "a 3-block blast reaches 4 blocks");
        int[] edge = raysInFront(3, 3.0, BlastRayGeometry.Metric.SPHERE);
        check(total(edge) > 0 && total(edge) < atFive[3] && edge[BodyPart.HEAD.ordinal()] == 0
                && edge[BodyPart.CHEST.ordinal()] == 0, "a 3-block blast at 3 blocks: " + Arrays.toString(edge));
        // Within its reach a ray does not care how far the blast could go. / 射程以内，射线不在乎爆炸还能走多远。
        check(Arrays.equals(raysInFront(2, 3.0, BlastRayGeometry.Metric.SPHERE),
                raysInFront(2, 5.0, BlastRayGeometry.Metric.SPHERE)), "a body well inside both blasts");

        logTable();
        context.complete();
    }

    /**
     * A sphere blast measures a ray by its length, a cube blast by the largest offset on one axis: towards a corner
     * of its cube the TR shell strikes a body that a sphere of the same reach does not get to, and along an axis the
     * two end at the same place.
     * 球形爆炸以射线长度为量值，立方体爆炸以单轴上的最大偏移为量值：朝立方体的角落方向，TR 弹能击中同等射程的球够不到的身体；
     * 沿坐标轴方向，两者在同一处终止。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aCubeBlastEndsWhereARayLeavesItsCube(TestContext context) {
        check(BlastRayGeometry.Metric.SPHERE.measure(3.0, 4.0, 0.0) == 5.0
                && BlastRayGeometry.Metric.CUBE.measure(3.0, -4.0, 0.0) == 4.0
                && BlastRayGeometry.Metric.CUBE.measure(1.0, 2.0, -4.5) == 4.5, "the two measures of a point");

        // 4 blocks away on two axes: 5.66 as the crow flies, 4 as the cube measures. / 两个轴上各 4 格：直线距离 5.66，按立方体量为 4。
        BodyPose corner = standing(new Vec3d(0.0, 0.0, 0.0), SOUTH);
        GrenadeBlastGeometry.Point diagonal = new GrenadeBlastGeometry.Point(4.0, FLOOR_BLAST_HEIGHT, 4.0);
        check(total(cast(diagonal, 5.0, BlastRayGeometry.Metric.SPHERE, corner)[0]) == 0,
                "a 5-block sphere reaches a body 5.66 blocks away");
        check(total(cast(diagonal, 5.0, BlastRayGeometry.Metric.CUBE, corner)[0]) > 0,
                "the 10-block cube misses a body in its corner");
        // 5.3 blocks away on one axis: outside both. 4.7: inside both, and struck alike.
        // 单轴上 5.3 格：两者都够不到。4.7 格：两者都能击中，结果相同。
        check(total(raysInFront(5.3, 5.0, BlastRayGeometry.Metric.CUBE)) == 0, "the cube reaches past its face");
        int[] sphere = raysInFront(4.7, 5.0, BlastRayGeometry.Metric.SPHERE);
        int[] cube = raysInFront(4.7, 5.0, BlastRayGeometry.Metric.CUBE);
        check(total(cube) > 0 && total(cube) >= total(sphere), "along an axis the cube strikes " + Arrays.toString(cube)
                + " and the sphere " + Arrays.toString(sphere));
        context.complete();
    }

    /**
     * A ray stops at the first body it strikes: a player right behind another takes far fewer rays than alone, the
     * one in front takes exactly what it takes alone, and no ray is counted twice.
     * 射线在最先击中的身体处停下：紧挨在另一名玩家身后的玩家承受的射线远少于独自一人时，前面那名玩家承受的与独自一人时完全
     * 相同，并且没有射线被重复计数。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aBodyShieldsThePlayerBehindIt(TestContext context) {
        GrenadeBlastGeometry.Point centre = new GrenadeBlastGeometry.Point(0.0, FLOOR_BLAST_HEIGHT, 0.0);
        // Both face the blast, the second half a block behind the first. / 两人都面向爆炸，第二人在第一人身后半格。
        BodyPose front = standing(new Vec3d(0.0, 0.0, -1.5), SOUTH);
        BodyPose behind = standing(new Vec3d(0.0, 0.0, -2.0), SOUTH);
        int[] frontAlone = cast(centre, 5.0, BlastRayGeometry.Metric.SPHERE, front)[0];
        int[] behindAlone = cast(centre, 5.0, BlastRayGeometry.Metric.SPHERE, behind)[0];
        int[][] together = cast(centre, 5.0, BlastRayGeometry.Metric.SPHERE, front, behind);
        check(Arrays.equals(together[0], frontAlone), "the player in front takes " + Arrays.toString(together[0])
                + " with someone behind and " + Arrays.toString(frontAlone) + " alone");
        check(total(behindAlone) >= 20 && total(together[1]) * 4 <= total(behindAlone),
                "the player behind takes " + total(together[1]) + " rays, " + total(behindAlone) + " alone");
        for (BodyPart part : PARTS) {
            check(together[1][part.ordinal()] <= behindAlone[part.ordinal()], "the " + part.id()
                    + " of the player behind takes more rays than alone");
        }
        // The order of the bodies does not matter, only the distance. / 身体的先后顺序无关紧要，只看距离。
        int[][] swapped = cast(centre, 5.0, BlastRayGeometry.Metric.SPHERE, behind, front);
        check(Arrays.equals(swapped[1], together[0]) && Arrays.equals(swapped[0], together[1]),
                "the result depends on the order the bodies are given in");
        // Side by side nobody shields anybody. / 并排站立时谁也挡不住谁。
        BodyPose beside = standing(new Vec3d(1.5, 0.0, -1.5), SOUTH);
        check(Arrays.equals(cast(centre, 5.0, BlastRayGeometry.Metric.SPHERE, front, beside)[0], frontAlone),
                "a player beside another shields it");
        context.complete();
    }

    /**
     * The rule as stated, at its edge: a blast whose centre is inside a body-part box sends every one of its rays
     * into that part of that player, and nobody else is struck, however close they stand. Just outside the box the
     * blast is an ordinary one again.
     * 按规则字面推到边界：爆心位于某个部位箱体内的爆炸，其全部射线都落在该玩家的该部位上，其他人无论站得多近都不会被击中。
     * 爆心一旦在箱体之外，爆炸又恢复常态。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aCentreInsideABodyPartSendsEveryRayIntoIt(TestContext context) {
        BodyPose smothering = standing(new Vec3d(0.0, 0.0, 0.0), SOUTH);
        BodyPose neighbour = standing(new Vec3d(0.0, 0.0, 0.8), SOUTH);
        // A grenade at rest between the feet: 0.1 to the player's left, inside the left leg (0 to 0.234), and 0.125
        // up, above the left foot (the bottom 0.07).
        // 静止在双脚之间的手雷：位于玩家左侧 0.1 处，在左腿箱体内（0 到 0.234），高 0.125，在左脚（最下方 0.07）之上。
        GrenadeBlastGeometry.Point inside = new GrenadeBlastGeometry.Point(0.1, FLOOR_BLAST_HEIGHT, 0.0);
        int[][] struck = cast(inside, 5.0, BlastRayGeometry.Metric.SPHERE, smothering, neighbour);
        check(struck[0][BodyPart.LEFT_LEG.ordinal()] == 1000 && total(struck[0]) == 1000,
                "a blast inside a left leg strikes " + Arrays.toString(struck[0]));
        check(total(struck[1]) == 0, "a blast inside a body strikes the neighbour: " + Arrays.toString(struck[1]));
        // 1000 rays of any blast on one leg empty the whole pool. / 任何一种爆炸的 1000 条射线落在一条腿上都会清空整个血量池。
        int[] pool = fullPool();
        BodyDamageRules.applyEach(pool, bodyPoints(struck[0], M67Rules.BLAST_RAY_DAMAGE));
        check(total(pool) == 0 && BodyDamageRules.isLethal(pool), "the smothering player keeps " + Arrays.toString(pool));

        // A fifth of a block in front of the shins: both are struck. / 小腿前方五分之一格处：两人都会被击中。
        GrenadeBlastGeometry.Point outside = new GrenadeBlastGeometry.Point(0.1, FLOOR_BLAST_HEIGHT, 0.32);
        struck = cast(outside, 5.0, BlastRayGeometry.Metric.SPHERE, smothering, neighbour);
        check(total(struck[0]) > 0 && total(struck[0]) < 1000 && total(struck[1]) > 0,
                "a blast between two players strikes " + total(struck[0]) + " and " + total(struck[1]));
        context.complete();
    }

    // ---- One hit / 一击 ----

    /**
     * A hit with an amount for each part: every part takes its own, what a part cannot absorb overflows to the parts
     * that still have health in proportion to their maximum, an amount on a part already at zero is overflow from
     * the start and meets no armour, and an emptied head or chest is lethal. The numbers are worked out by hand.
     * 为每个部位各给一个数值的受击：每个部位承受自己的数值，吸收不了的部分按上限比例溢出到仍有血量的部位，落在已归零部位上的数值
     * 从一开始就是溢出、不经过护甲，头部或胸部被清空即致死。数值均为手工算出。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aHitLandsItsOwnAmountOnEachPart(TestContext context) {
        int[] pool = fullPool();
        int absorbed = BodyDamageRules.applyEach(pool, pool(20, 30, 0, 0, 0, 40, 0, 0, 0));
        checkPool(pool, "20 on the head, 30 on the chest, 40 on the left leg", 15, 55, 70, 60, 60, 25, 65, 20, 20);
        check(absorbed == 90 && !BodyDamageRules.isLethal(pool), "the pool absorbed " + absorbed + " of 90");

        // 100 on a 60-point arm: 40 overflow over 35 : 85 : 70 : 60 : 65 : 65 : 20 : 20 (of 420) as 3, 8, 7, 6, 6, 6,
        // 2, 2 (3.3, 8.1, 6.7, 5.7, 6.2, 6.2, 1.9, 1.9 rounded down, the 4 points left to the feet, the right arm
        // and the abdomen).
        // 100 点落在 60 点的手臂上：40 点按 35 : 85 : 70 : 60 : 65 : 65 : 20 : 20（共 420）溢出为 3、8、7、6、6、6、2、2
        // （3.3、8.1、6.7、5.7、6.2、6.2、1.9、1.9 向下取整，余下 4 点给双脚、右臂与腹部）。
        pool = fullPool();
        absorbed = BodyDamageRules.applyEach(pool, pool(0, 0, 0, 100, 0, 0, 0, 0, 0));
        checkPool(pool, "100 on the left arm", 32, 77, 63, 0, 54, 59, 59, 18, 18);
        check(absorbed == 100, "the pool absorbed " + absorbed + " of 100");

        // Both legs emptied at once, 5 left over: 1 each to the head, chest, abdomen and arms (shared 35 : 85 : 70 :
        // 60 : 60 : 20 : 20 of 350, the chest and the abdomen get 1 each rounded down and the 3 points left go to the
        // largest remainders, the arms and the head).
        // 双腿同时被清空，余下 5 点：头、胸、腹与双臂各 1 点（按 35 : 85 : 70 : 60 : 60 : 20 : 20 分配，腹部与胸部向下取整
        // 各得 1 点，余下 3 点给余数最大的双臂与头部）。
        pool = fullPool();
        absorbed = BodyDamageRules.applyEach(pool, pool(20, 30, 0, 0, 0, 65, 70, 0, 0));
        checkPool(pool, "both legs emptied and 5 points over", 14, 54, 69, 59, 59, 0, 0, 20, 20);
        check(absorbed == 185, "the pool absorbed " + absorbed + " of 185");

        // 100 on the head behind a Rys-T (0.36): 36 pass, the head takes 35, and the 1 left overflows unreduced to the
        // chest, the largest share of 85 : 70 : 60 : 60 : 65 : 65 : 20 : 20, whatever the chest wears.
        // 100 点隔着 Rys-T（0.36）落在头部：通过 36 点，头部吸收 35 点，余下 1 点不再减免地溢出到胸部（85 : 70 : 60 : 60 :
        // 65 : 65 : 20 : 20 中份额最大者），与胸部穿着什么无关。
        float helmet = BodyDamageRules.passThrough(BodyArmorSlot.HEAD, 2.5F, 2.0F, 1.0F, 10.0F);
        float vest = BodyDamageRules.passThrough(BodyArmorSlot.CHEST, 8.0F, 3.0F, 1.0F, 10.0F);
        for (float chestFactor : new float[] {1.0F, vest}) {
            pool = fullPool();
            absorbed = BodyDamageRules.applyEach(pool, pool(100, 0, 0, 0, 0, 0, 0, 0, 0),
                    factors(helmet, chestFactor, 1.0F, 1.0F));
            checkPool(pool, "100 on the head behind a Rys-T, chest factor " + chestFactor,
                    0, 84, 70, 60, 60, 65, 65, 20, 20);
            check(absorbed == 36 && BodyDamageRules.isLethal(pool), "an emptied head is lethal; absorbed " + absorbed);
        }

        // Each struck part behind its own factor: 20 × 0.36 = 7 on the head, 40 × 0.294 = 12 on the chest, the leg bare.
        // 每个被击中的部位隔着各自的系数：头部 20 × 0.36 = 7，胸部 40 × 0.294 = 12，腿部无护甲。
        pool = fullPool();
        BodyDamageRules.applyEach(pool, pool(20, 40, 0, 0, 0, 40, 0, 0, 0), factors(helmet, vest, 1.0F, 1.0F));
        checkPool(pool, "head, chest and leg behind a Rys-T and a vest", 28, 73, 70, 60, 60, 25, 65, 20, 20);

        // An amount on an arm at zero is the plain overflow of a hit on that arm, vest or not.
        // 落在已归零手臂上的数值，与打在该手臂上的普通溢出完全一致，无论是否穿防弹衣。
        pool = pool(35, 85, 70, 0, 60, 65, 65, 20, 20);
        int[] plain = pool.clone();
        BodyDamageRules.applyEach(pool, pool(0, 0, 0, 38, 0, 0, 0, 0, 0), factors(1.0F, vest, 1.0F, 1.0F));
        BodyDamageRules.apply(plain, EnumSet.of(BodyPart.LEFT_ARM), 38);
        checkPool(pool, "38 on an arm at zero behind a vest", plain);
        check(total(plain) == 420 - 38, "the whole 38 points landed");

        // One part alone is the hit on that part. / 只落在一个部位上时，就是打在该部位上的那一击。
        for (int damage : new int[] {1, 7, 34, 35, 36, 99, 480, 1000}) {
            pool = pool(12, 85, 3, 60, 0, 65, 30, 20, 20);
            plain = pool.clone();
            int each = BodyDamageRules.applyEach(pool, pool(damage, 0, 0, 0, 0, 0, 0, 0, 0));
            int single = BodyDamageRules.apply(plain, EnumSet.of(BodyPart.HEAD), damage);
            checkPool(pool, damage + " on the head alone", plain);
            check(each == single, "the absorbed damage differs: " + each + " and " + single);
        }
        pool = fullPool();
        check(BodyDamageRules.applyEach(pool, pool(0, 0, 0, 0, 0, 0, 0, 0, 0)) == 0
                && total(pool) == BodyHealthRules.TOTAL_MAX, "no amount, no hit");
        context.complete();
    }

    /**
     * All the rays of one blast on one player are one hit through what the player wears: the armour formula takes
     * the sum of the amounts once, each struck part is reduced by its own piece, each piece wears by the vanilla
     * points that landed on what it covers, and the caller's kill call runs once, only when the hit is lethal.
     * 一次爆炸落在同一名玩家身上的全部射线，是隔着其穿戴物的一击：各数值之和只代入护甲公式一次，每个被击中的部位由各自的穿戴物
     * 减免，每件穿戴物按落在其覆盖部位上的原版伤害点数损耗，调用方的击杀调用只执行一次，且仅在这一击致死时执行。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theRaysOfOneBlastAreOneHitThroughArmour(TestContext context) {
        ServerPlayerEntity player = newPlayer(context, "one_hit");
        BodyHealthComponent body = BodyHealthComponent.KEY.get(player);
        DamageSources sources = context.getWorld().getDamageSources();
        DamageSource blast = sources.explosion(null, null);
        int[] kills = new int[1];
        Runnable kill = () -> kills[0]++;

        ItemStack vest = new ItemStack(SparkDlcItems.bodyguardVest());
        ItemStack helmet = new ItemStack(BearItems.RYS_T);
        player.equipStack(EquipmentSlot.CHEST, vest);
        player.equipStack(EquipmentSlot.HEAD, helmet);

        // One ray on the head, two on the chest and two on the left leg at 2 points a ray: a 10-point hit. Against 10
        // the Rys-T passes 0.36 and the vest 0.294: the head takes 20 × 0.36 = 7, the chest 40 × 0.294 = 12, the leg
        // 40. The helmet wears 10 × 20 / 100 = 2, the vest 10 × 40 / 100 = 4. Ray by ray (2-point hits) the Rys-T
        // would pass 0.28 and the head would take 6.
        // 头部一条、胸部两条、左腿两条射线，每条 2 点：共 10 点的一击。对 10 点，Rys-T 通过 0.36、防弹衣通过 0.294：头部承受
        // 20 × 0.36 = 7，胸部承受 40 × 0.294 = 12，腿部承受 40。头盔损耗 10 × 20 / 100 = 2，防弹衣损耗 10 × 40 / 100 = 4。
        // 若逐条射线结算（每次 2 点），Rys-T 只通过 0.28，头部将承受 6 点。
        boolean lethal = BodyDamageService.damageEachPartThroughArmor(player, amounts(2, 4, 0, 0, 0, 4, 0, 0, 0), blast,
                null, GameConstants.DeathReasons.GRENADE, kill).killRan();
        checkPool(body, "a 10-point blast behind a Rys-T and a vest", 28, 73, 70, 60, 60, 25, 65, 20, 20);
        check(!lethal && kills[0] == 0, "a hit the player survives runs no kill");
        check(helmet.getDamage() == 2 && vest.getDamage() == 4,
                "the helmet lost " + helmet.getDamage() + " and the vest " + vest.getDamage());

        // On an arm already at zero the rays are overflow: nothing is reduced and the vest does not wear.
        // 落在已归零手臂上的射线属于溢出：不减免，防弹衣也不损耗。
        body.restoreAll();
        body.setHealth(BodyPart.LEFT_ARM, 0);
        BodyDamageService.damageEachPartThroughArmor(player, amounts(0, 0, 0, 3.8F, 0, 0, 0, 0, 0), blast, null,
                GameConstants.DeathReasons.GRENADE, kill);
        check(body.totalHealth() == 420 - 38, "38 points on an arm at zero leave " + body.totalHealth());
        check(helmet.getDamage() == 2 && vest.getDamage() == 4, "nothing wore: " + helmet.getDamage() + " and "
                + vest.getDamage());

        // A source that bypasses armour: the plain amounts, no wear. / 无视护甲的来源：数值原样落下，不损耗。
        body.restoreAll();
        BodyDamageService.damageEachPartThroughArmor(player, amounts(2, 4, 0, 0, 0, 4, 0, 0, 0), sources.magic(), null,
                GameConstants.DeathReasons.GRENADE, kill);
        checkPool(body, "the same hit by magic", 15, 45, 70, 60, 60, 25, 65, 20, 20);
        check(helmet.getDamage() == 2 && vest.getDamage() == 4 && kills[0] == 0, "magic wore a piece or killed");

        // No ray, no hit. / 没有射线就没有受击。
        body.restoreAll();
        check(!BodyDamageService.damageEachPartThroughArmor(player, amounts(0, 0, 0, 0, 0, 0, 0, 0, 0), blast, null,
                GameConstants.DeathReasons.GRENADE, kill).killRan() && body.totalHealth() == BodyHealthRules.TOTAL_MAX
                && kills[0] == 0,
                "a hit of nothing did something");

        // Nothing worn, 9 points on the chest: 90 empty its 85 and 5 overflow. Lethal: the kill call runs, once.
        // 什么都不穿，胸部 9 点：90 点清空其 85 点，溢出 5 点。致死：击杀调用执行，且只执行一次。
        player.equipStack(EquipmentSlot.CHEST, ItemStack.EMPTY);
        player.equipStack(EquipmentSlot.HEAD, ItemStack.EMPTY);
        lethal = BodyDamageService.damageEachPartThroughArmor(player, amounts(0, 9, 0, 0, 0, 0, 0, 0, 0), blast, null,
                GameConstants.DeathReasons.GRENADE, kill).killRan();
        check(lethal && kills[0] == 1 && body.health(BodyPart.CHEST) == 0
                && body.totalHealth() == BodyHealthRules.TOTAL_MAX - 90,
                "9 points on a bare chest: lethal " + lethal + ", kills " + kills[0] + ", " + body.totalHealth());
        context.complete();
    }

    // ---- In the world / 世界中 ----

    /**
     * Real blocks on the rays, by the grenades' hardness rule: a wall that stops a blast (obsidian) shields the
     * player behind it whatever the reach, a soft wall (planks, 2.33 reach per block) only costs reach, so a blast
     * with enough of it still strikes and one without does not, and a centre inside a stopping block strikes nobody.
     * Without blocks the server casts exactly what the pure caster does.
     * 射线上的真实方块，按手雷的硬度规则：挡住爆炸的墙（黑曜石）无论射程多大都能护住其后的玩家；软墙（木板，每格消耗 2.33
     * 射程）只消耗射程，射程够的爆炸仍能击中，不够的则不能；爆心位于挡住射线的方块内时不击中任何人。没有方块时，服务端投射的
     * 结果与纯计算的投射器完全一致。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void blocksStopOrShortenTheRays(TestContext context) {
        ServerWorld world = context.getWorld();
        ServerPlayerEntity player = newPlayer(context, "behind_a_wall");
        Vec3d feet = stand(context, player, new BlockPos(1, 2, 1));
        // Three blocks in front of the player, on the floor. / 玩家正前方三格处的地面上。
        Vec3d centre = feet.add(0.0, FLOOR_BLAST_HEIGHT, 3.0);
        List<ServerPlayerEntity> bodies = List.of(player);

        int[] open = rays(world, centre, 5.0, bodies, player);
        int[] pure = cast(point(centre), 5.0, BlastRayGeometry.Metric.SPHERE, BodyHitboxes.currentPose(player))[0];
        check(total(open) > 0 && Arrays.equals(open, pure), "in the open the server casts " + Arrays.toString(open)
                + " and the pure caster " + Arrays.toString(pure));
        check(total(rays(world, centre, 4.0, bodies, player)) > 0, "a 4-block blast reaches 3 blocks in the open");

        // A wall one block thick, three wide and three high, between the two. / 两者之间一堵一格厚、三格宽、三格高的墙。
        wall(context, Blocks.OBSIDIAN.getDefaultState());
        check(rays(world, centre, 5.0, bodies, player) == null && rays(world, centre, 12.0, bodies, player) == null,
                "a stopping wall lets a ray through");

        // Planks: one block of them costs 1.33 on top of its length, so 3 blocks become at least 4.33.
        // 木板：穿过一格额外消耗 1.33，因此 3 格至少变成 4.33。
        wall(context, Blocks.OAK_PLANKS.getDefaultState());
        int[] soft = rays(world, centre, 5.0, bodies, player);
        check(soft != null && total(soft) > 0 && total(soft) <= total(open), "behind planks a 5-block blast strikes "
                + Arrays.toString(soft) + ", in the open " + Arrays.toString(open));
        check(rays(world, centre, 4.0, bodies, player) == null, "behind planks a 4-block blast still strikes");

        // The centre inside a stopping block. / 爆心位于挡住射线的方块内。
        wall(context, Blocks.AIR.getDefaultState());
        context.setBlockState(new BlockPos(1, 2, 4), Blocks.OBSIDIAN);
        check(BlockPos.ofFloored(centre).equals(context.getAbsolutePos(new BlockPos(1, 2, 4))),
                "the centre is in the block the test filled");
        check(rays(world, centre, 5.0, bodies, player) == null, "a blast inside a stopping block strikes someone");
        context.setBlockState(new BlockPos(1, 2, 4), Blocks.AIR);
        check(Arrays.equals(rays(world, centre, 5.0, bodies, player), open), "the open blast is back");
        context.complete();
    }

    /**
     * The Wathe grenade in health mode, through Wathe's own {@code onCollision}: a victim at the edge of the blast is
     * wounded by exactly the rays that strike it, at 3 points a ray, is not killed and is never handed to Wathe's
     * kill loop; a victim next to the blast dies by that loop's own kill, with the thrower as killer and Wathe's
     * {@code GRENADE} reason object.
     * 血量模式下的 Wathe 手雷，经由 Wathe 自身的 {@code onCollision}：位于爆炸边缘的受害者恰好被击中它的射线所伤，每条 3 点，
     * 不会被击杀，也绝不会被交给 Wathe 的击杀循环；紧挨爆炸的受害者由该循环自身的击杀致死，凶手为投掷者，死因为 Wathe 的
     * {@code GRENADE} 对象。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aWatheGrenadeWoundsAtItsEdgeAndKillsUpClose(TestContext context) {
        Round round = new Round(context, "wathe_grenade");
        try {
            ServerPlayerEntity thrower = round.enlist("thrower", WatheRoles.KILLER, ALOFT);
            ServerPlayerEntity victim = round.enlist("victim", WatheRoles.CIVILIAN, new BlockPos(1, 2, 1));
            round.begin(true);
            BodyHealthComponent body = BodyHealthComponent.KEY.get(victim);
            check(BodyDamageService.applies(victim), "the pool covers the victim");

            // A quarter block inside the blast's edge, in front of the victim: at 3.5 blocks of reach the rays that
            // get there only wound within the last 0.4 block or so, and kill from half a block inside.
            // 受害者正前方、爆炸边缘以内四分之一格：射程 3.5 格时，只有最外约 0.4 格内到达的射线仅致伤，再往里半格起即致死。
            GrenadeEntity far = grenade(round.world, thrower, victim.getPos().add(0.0, FLOOR_BLAST_HEIGHT,
                    GrenadeBlastRules.WATHE_BLAST_RADIUS - 0.25));
            int[] expected = expectedPool(far, victim, GrenadeBlastRules.WATHE_BLAST_RADIUS,
                    BlastRayGeometry.Metric.SPHERE, GrenadeBlastRules.WATHE_RAY_DAMAGE);
            check(total(expected) < BodyHealthRules.TOTAL_MAX && !BodyDamageRules.isLethal(expected),
                    "the test needs a wounding blast, the rule gives " + Arrays.toString(expected));
            explode(far);
            check(far.isRemoved(), "the grenade exploded");
            checkPool(body, "a Wathe grenade near its edge", expected);
            check(GameFunctions.isPlayerPlayingAndAlive(victim) && !victim.isSpectator() && round.kills().isEmpty()
                    && round.bodiesOf(victim).isEmpty(), "a wounded victim was killed: " + round.kills());

            // One block in front of the victim. / 受害者正前方一格。
            body.restoreAll();
            GrenadeEntity near = grenade(round.world, thrower, victim.getPos().add(0.0, FLOOR_BLAST_HEIGHT, 1.0));
            check(BodyDamageRules.isLethal(expectedPool(near, victim, GrenadeBlastRules.WATHE_BLAST_RADIUS,
                    BlastRayGeometry.Metric.SPHERE, GrenadeBlastRules.WATHE_RAY_DAMAGE)), "one block away is lethal");
            explode(near);
            round.checkKilled(victim, thrower, GameConstants.DeathReasons.GRENADE);
            check(body.totalHealth() == BodyHealthRules.TOTAL_MAX,
                    "a committed death restores the pool: " + body.totalHealth());
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * Where the pool does not apply a blast is what it was: with health mode off the grenade that only wounded a
     * quarter block inside its edge kills outright by the 27-sample rule and no body damage is dealt, and with health
     * mode on a player outside the round is still judged by that rule, casts no shadow on the rays and is handed to
     * the kill call.
     * 血量池不适用之处，爆炸与以往相同：血量模式关闭时，在边缘以内四分之一格处只会致伤的手雷按 27 采样点规则直接击杀，
     * 不造成任何部位伤害；血量模式开启时，对局之外的玩家仍按该规则判定，不为射线投下遮挡，并被交给击杀调用。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void whereThePoolDoesNotApplyABlastKillsBySamplesAsBefore(TestContext context) {
        Round round = new Round(context, "samples");
        try {
            ServerPlayerEntity thrower = round.enlist("thrower", WatheRoles.KILLER, ALOFT);
            ServerPlayerEntity victim = round.enlist("victim", WatheRoles.CIVILIAN, new BlockPos(1, 2, 1));
            ServerPlayerEntity bystander = round.outsider("bystander", ALOFT.up(8));
            round.begin(false);
            BodyHealthComponent body = BodyHealthComponent.KEY.get(victim);
            check(!BodyDamageService.applies(victim), "health mode is off");

            // Health mode off: the list is the 27-sample filter of the candidates, by the same call, and no ray is cast.
            // 血量模式关闭：列表就是对候选者的 27 采样点筛选，走同一个调用，且不投出任何射线。
            GrenadeEntity far = grenade(round.world, thrower, victim.getPos().add(0.0, FLOOR_BLAST_HEIGHT,
                    GrenadeBlastRules.WATHE_BLAST_RADIUS - 0.25));
            List<ServerPlayerEntity> candidates = List.of(victim);
            BlastVictims victims = GrenadeBlastService.victims(round.world, far, candidates,
                    GrenadeBlastRules.WATHE_BLAST_RADIUS);
            check(victims.all().equals(GrenadeBlastService.filterVictims(round.world, far, candidates,
                    GrenadeBlastRules.WATHE_BLAST_RADIUS)) && victims.all().equals(candidates)
                    && !victims.rays().covers(victim) && victims.rays() == BlastBodyRays.NONE,
                    "with health mode off the victims are not the sample filter's");
            GrenadeEntity beyond = grenade(round.world, thrower, victim.getPos().add(0.0, FLOOR_BLAST_HEIGHT,
                    GrenadeBlastRules.WATHE_BLAST_RADIUS + 0.2));
            check(GrenadeBlastService.victims(round.world, beyond, candidates, GrenadeBlastRules.WATHE_BLAST_RADIUS)
                    .all().isEmpty(), "a player whose feet are outside the radius is a victim");

            explode(far);
            round.checkKilled(victim, thrower, GameConstants.DeathReasons.GRENADE);
            check(body.totalHealth() == BodyHealthRules.TOTAL_MAX,
                    "with health mode off the pool was touched: " + body.totalHealth());

            // Health mode on, a player outside the round between the blast and a player of the round: judged by the
            // samples, killed by the caller's call, and no shield for the one behind.
            // 血量模式开启，一名对局之外的玩家位于爆炸与一名对局内玩家之间：按采样点判定，由调用方的调用击杀，且不为身后的人
            // 提供遮挡。
            round.revive(victim);
            round.mode.setEnabled(true);
            check(BodyDamageService.applies(victim) && !BodyDamageService.applies(bystander),
                    "the pool covers the player of the round only");
            bystander.setPosition(victim.getPos().add(0.0, 0.0, 0.5));
            GrenadeEntity mixed = grenade(round.world, thrower, victim.getPos().add(0.0, FLOOR_BLAST_HEIGHT, 2.5));
            candidates = List.of(bystander, victim);
            victims = GrenadeBlastService.victims(round.world, mixed, candidates, M67Rules.BLAST_RADIUS);
            check(victims.all().equals(candidates) && victims.rays().covers(victim)
                    && !victims.rays().covers(bystander), "the victims of a mixed blast: " + victims.all());
            int[] alone = cast(point(mixed.getBoundingBox().getCenter()), M67Rules.BLAST_RADIUS,
                    BlastRayGeometry.Metric.SPHERE, BodyHitboxes.currentPose(victim))[0];
            check(Arrays.equals(victims.rays().on(victim), alone), "a body the pool does not cover stopped rays");
            int[] kills = new int[1];
            // The kill here is a stand-in that makes no kill call, so the attack never reaches Wathe's kill; only that
            // the blast handed the victim to its kill call is checked. / 这里的击杀是不发起击杀调用的替身，因此攻击从未到达
            // Wathe 的击杀；只检查爆炸把受害者交给了它的击杀调用。
            victims.settle(bystander, M67Rules.BLAST_RAY_DAMAGE, thrower, GameConstants.DeathReasons.GRENADE,
                    () -> kills[0]++);
            check(kills[0] == 1, "a victim off the pool is handed to the kill call");
            check(BodyHealthComponent.KEY.get(bystander).totalHealth() == BodyHealthRules.TOTAL_MAX,
                    "a victim off the pool took body damage");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * The M67 and the bomb drone, through the entry both call with their own numbers: 2 points a ray within 5 and 4
     * blocks. A survivor takes the rays as one hit and the blast's kill call is not run; a lethal hit runs it once,
     * and the death carries the killer and the very reason object the blast passed (the drone's own
     * {@code sparkdlc:drone_explosion} since 2026-12-14).
     * M67 与炸弹无人机，通过二者共同调用的入口并使用各自的数值：每条射线 2 点，射程分别为 5 格与 4 格。幸存者把射线作为一击承受，
     * 爆炸的击杀调用不会执行；致死的一击只执行它一次，且死亡带有爆炸传入的凶手与死因对象本身（自 2026-12-14 起无人机使用自有的 {@code sparkdlc:drone_explosion}）。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theM67AndTheBombDroneSettleTheirRaysAsOneHit(TestContext context) {
        Round round = new Round(context, "m67_drone");
        try {
            ServerPlayerEntity owner = round.enlist("owner", WatheRoles.KILLER, ALOFT);
            ServerPlayerEntity victim = round.enlist("victim", WatheRoles.CIVILIAN, new BlockPos(1, 2, 1));
            round.begin(true);
            BodyHealthComponent body = BodyHealthComponent.KEY.get(victim);
            List<ServerPlayerEntity> candidates = List.copyOf(round.world.getPlayers(
                    GameFunctions::isPlayerAliveAndSurvival));
            check(candidates.contains(victim), "the victim is one of the world's players");
            check(M67Rules.BLAST_RAY_DAMAGE == 2.0F && DroneRules.BOMB_BLAST_RAY_DAMAGE == 2.0F
                    && GrenadeBlastRules.WATHE_RAY_DAMAGE == 3.0F && PotionGunnerRules.TR_RAY_DAMAGE == 5.0F,
                    "the owner's damage per ray");

            record Blast(String name, double radius, float damagePerRay, Identifier reason, double survivable) {
            }
            for (Blast blast : List.of(
                    new Blast("M67", M67Rules.BLAST_RADIUS, M67Rules.BLAST_RAY_DAMAGE,
                            GameConstants.DeathReasons.GRENADE, 4.0),
                    new Blast("bomb drone", DroneRules.BOMB_BLAST_RADIUS, DroneRules.BOMB_BLAST_RAY_DAMAGE,
                            SparkDlcDeathReasons.DRONE_EXPLOSION, 3.5))) {
                round.revive(victim);
                int[] kills = new int[1];
                Runnable kill = () -> {
                    kills[0]++;
                    GameFunctions.killPlayer(victim, true, owner, blast.reason());
                };

                Entity far = m67(round.world, victim.getPos().add(0.0, FLOOR_BLAST_HEIGHT, blast.survivable()));
                int[] expected = expectedPool(far, victim, blast.radius(), BlastRayGeometry.Metric.SPHERE,
                        blast.damagePerRay());
                check(total(expected) < BodyHealthRules.TOTAL_MAX && !BodyDamageRules.isLethal(expected),
                        "the test needs a wounding " + blast.name() + ", the rule gives " + Arrays.toString(expected));
                BlastVictims victims = GrenadeBlastService.victims(round.world, far, candidates, blast.radius());
                check(victims.all().equals(List.of(victim)), "the victims of the " + blast.name() + ": "
                        + victims.all());
                check(!victims.settle(victim, blast.damagePerRay(), owner, blast.reason(), kill) && kills[0] == 0
                        && round.kills().isEmpty(), "a survivor of the " + blast.name() + " reached the kill call");
                checkPool(body, "the " + blast.name() + " " + blast.survivable() + " blocks away", expected);

                body.restoreAll();
                Entity near = m67(round.world, victim.getPos().add(0.0, FLOOR_BLAST_HEIGHT, 1.5));
                victims = GrenadeBlastService.victims(round.world, near, candidates, blast.radius());
                check(victims.settle(victim, blast.damagePerRay(), owner, blast.reason(), kill) && kills[0] == 1,
                        "a lethal " + blast.name() + " ran the kill call " + kills[0] + " times");
                round.checkKilled(victim, owner, blast.reason());

                // Beyond the reach nobody is a victim. / 超出射程则没有受害者。
                round.revive(victim);
                Entity beyond = m67(round.world, victim.getPos().add(0.0, FLOOR_BLAST_HEIGHT, blast.radius() + 0.6));
                check(GrenadeBlastService.victims(round.world, beyond, candidates, blast.radius()).all().isEmpty(),
                        "the " + blast.name() + " has a victim beyond its reach");
            }
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * Mode parity (2026-12-03): a blast's victim is ONE attack through the blast's one entry
     * ({@code BlastBodyRays.strike}) and the one entry point of an attack, in both modes. A layer that answers in both
     * modes as a converted shield does ({@link ScriptedLayers}) takes the M67 whole in classic mode (a victim the
     * blast cast no rays at, killed by its old kill) and on the pool (a body its rays struck) alike: the victim lives
     * and its pool is whole, and the attack the layer saw is the blast's declared one in both modes, coming from the
     * blast centre with the blast's own reason and owner; without the layer the same blast kills by its own kill.
     * 模式互通（2026-12-03）：爆炸的一名受害者在两种模式下都是经爆炸唯一的入口（{@code BlastBodyRays.strike}）与攻击唯一的入口的
     * <b>一次</b>攻击。在两种模式下都像已转换护盾那样作答的一层（{@link ScriptedLayers}）在原模式下（爆炸未向其投射线、以旧击杀处死的
     * 受害者）与血量池上（被其射线击中的身体）同样把 M67 整个接下：受害者存活、血量池完好，且该层看到的攻击在两种模式下都是爆炸声明的
     * 那次，来自爆心，带着爆炸自己的死因与主人；没有这一层时，同一次爆炸以其自身的击杀致死。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aBlastIsOneAttackInBothModes(TestContext context) {
        Round round = new Round(context, "blast_parity");
        ServerPlayerEntity victim = null;
        try {
            ServerPlayerEntity owner = round.enlist("owner", WatheRoles.KILLER, ALOFT);
            victim = round.enlist("victim", WatheRoles.CIVILIAN, new BlockPos(1, 2, 1));
            ServerPlayerEntity target = victim;
            round.begin(false);
            BodyHealthComponent body = BodyHealthComponent.KEY.get(victim);
            Runnable kill = () -> GameFunctions.killPlayer(target, true, owner, GameConstants.DeathReasons.GRENADE);
            for (boolean healthMode : new boolean[] {false, true}) {
                round.mode.setEnabled(healthMode);
                String where = healthMode ? " on the pool" : " in classic mode";
                List<ServerPlayerEntity> candidates = List.copyOf(round.world.getPlayers(
                        GameFunctions::isPlayerAliveAndSurvival));
                Entity near = m67(round.world, victim.getPos().add(0.0, FLOOR_BLAST_HEIGHT, 1.5));
                Vec3d centre = near.getBoundingBox().getCenter();
                BlastVictims victims = GrenadeBlastService.victims(round.world, near, candidates,
                        M67Rules.BLAST_RADIUS);
                check(victims.all().contains(victim) && victims.rays().covers(victim) == healthMode,
                        "the victim of the M67" + where + ", a body of it only on the pool");

                ScriptedLayers.give(victim, 1);
                check(!victims.settle(victim, M67Rules.BLAST_RAY_DAMAGE, owner, GameConstants.DeathReasons.GRENADE,
                                kill) && ScriptedLayers.left(victim) == 0,
                        "the layer took the M67 whole" + where);
                check(GameFunctions.isPlayerPlayingAndAlive(victim) && round.kills().isEmpty()
                        && body.totalHealth() == BodyHealthRules.TOTAL_MAX, "an absorbed blast left the victim whole" + where);
                List<ScriptedLayers.Seen> seen = ScriptedLayers.seen(victim);
                check(seen.size() == 1 && seen.get(0).classic() == !healthMode && seen.get(0).origin() != null
                                && seen.get(0).origin().distanceTo(centre) < 1.0e-6
                                && seen.get(0).reason() == GameConstants.DeathReasons.GRENADE
                                && seen.get(0).killer() == owner,
                        "the layer saw the blast's declared attack" + where + ": " + seen);

                victims = GrenadeBlastService.victims(round.world, near, candidates, M67Rules.BLAST_RADIUS);
                check(victims.settle(victim, M67Rules.BLAST_RAY_DAMAGE, owner, GameConstants.DeathReasons.GRENADE,
                        kill), "without the layer the M67 reaches its kill" + where);
                round.checkKilled(victim, owner, GameConstants.DeathReasons.GRENADE);
                round.revive(victim);
            }
        } finally {
            if (victim != null) {
                ScriptedLayers.clear(victim);
            }
            round.restore();
        }
        context.complete();
    }

    /**
     * The TR shell in health mode, through its resolver and effect: its rays run to the faces of its 10-block cube
     * (a body in a corner, more than 5 blocks away, is struck), a target only the limbs of which are struck is
     * wounded at 5 points a ray and lives, and a lethal hit kills by TR's own kill with the gunner and the shell's
     * reason. With health mode off the same shell kills the same target outright and its hit carries no rays.
     * 血量模式下的 TR 弹，经由其判定器与效果：射线一直延伸到其 10 格立方体的各面（位于角落、距离超过 5 格的身体也会被击中），
     * 只有四肢被击中的目标按每条射线 5 点受伤并存活，致死的一击由 TR 自身的击杀致死，凶手为药炮手，死因为炮弹的死因。血量模式
     * 关闭时，同一发炮弹直接击杀同一目标，其命中记录不带射线。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aTrShellCastsItsRaysThroughItsCube(TestContext context) {
        Round round = new Round(context, "tr_shell");
        try {
            ServerPlayerEntity gunner = round.enlist("gunner", WatheRoles.KILLER, ALOFT);
            ServerPlayerEntity victim = round.enlist("victim", WatheRoles.CIVILIAN, new BlockPos(1, 2, 1));
            round.begin(true);
            BodyHealthComponent body = BodyHealthComponent.KEY.get(victim);
            double half = PotionShellType.TR.size() / 2.0;
            check(half == 5.0, "the TR cube is " + PotionShellType.TR.size() + " blocks wide");

            // 4.2 blocks to the victim's left and 1 in front: only an arm and a leg are in the way of a ray.
            // 受害者左侧 4.2 格、前方 1 格：射线只会碰到一条手臂和一条腿。
            Vec3d side = victim.getPos().add(4.2, FLOOR_BLAST_HEIGHT, 1.0);
            int[] struck = cast(point(side), half, BlastRayGeometry.Metric.CUBE, BodyHitboxes.currentPose(victim))[0];
            int[] expected = fullPool();
            BodyDamageRules.applyEach(expected, bodyPoints(struck, PotionGunnerRules.TR_RAY_DAMAGE));
            check(total(struck) > 0 && !BodyDamageRules.isLethal(expected), "the test needs a wounding shell, the rule "
                    + "gives " + Arrays.toString(struck) + " and " + Arrays.toString(expected));
            PotionBlastHit hit = onlyHit(round, side, gunner, victim);
            check(Arrays.equals(hit.bodyRays(), struck) && hit.crow() == null, "the hit carries the rays "
                    + Arrays.toString(hit.bodyRays()) + ", the rule gives " + Arrays.toString(struck));
            TrShellEffect.apply(context(round, side, gunner, List.of(hit)));
            checkPool(body, "a TR shell to the side", expected);
            check(GameFunctions.isPlayerPlayingAndAlive(victim) && round.kills().isEmpty(), "a wounded target died");

            // In the corner of the cube: 4 blocks on two axes, 5.66 away. / 立方体的角落：两个轴上各 4 格，相距 5.66 格。
            body.restoreAll();
            Vec3d corner = victim.getPos().add(4.0, FLOOR_BLAST_HEIGHT, 4.0);
            check(corner.distanceTo(victim.getPos()) > 5.5, "the corner is beyond a 5-block sphere");
            hit = onlyHit(round, corner, gunner, victim);
            check(hit.bodyRays() != null && total(hit.bodyRays()) > 0, "the cube's corner strikes nothing");
            expected = fullPool();
            BodyDamageRules.applyEach(expected, bodyPoints(hit.bodyRays(), PotionGunnerRules.TR_RAY_DAMAGE));
            check(BodyDamageRules.isLethal(expected), "the test needs a lethal shell: " + Arrays.toString(expected));
            TrShellEffect.apply(context(round, corner, gunner, List.of(hit)));
            round.checkKilled(victim, gunner, SparkDlcDeathReasons.POTION_SHELL);

            // Outside the cube, 5.3 blocks along one axis: no hit. / 立方体之外，沿单轴 5.3 格：没有命中。
            round.revive(victim);
            check(PotionBlastResolver.resolve(round.world, victim.getPos().add(0.0, FLOOR_BLAST_HEIGHT, 5.3),
                    PotionShellType.TR, gunner.getUuid(), gunner).isEmpty(), "the shell strikes outside its cube");
            // The three other shells never cast rays, health mode or not. / 其余三种炮弹无论是否开启血量模式都不投射线。
            for (PotionShellType type : List.of(PotionShellType.DK, PotionShellType.AC, PotionShellType.MR)) {
                List<PotionBlastHit> hits = PotionBlastResolver.resolve(round.world,
                        victim.getPos().add(0.0, FLOOR_BLAST_HEIGHT, 1.0), type, gunner.getUuid(), gunner);
                check(hits.size() == 1 && hits.get(0).target() == victim && hits.get(0).bodyRays() == null,
                        "a " + type + " shell resolves " + hits);
            }

            // Health mode off: the side shell that only wounded kills outright. / 血量模式关闭：只会致伤的侧向炮弹直接击杀。
            round.mode.setEnabled(false);
            hit = onlyHit(round, side, gunner, victim);
            check(hit.bodyRays() == null && hit.crow() == null, "with health mode off a hit carries rays");
            TrShellEffect.apply(context(round, side, gunner, List.of(hit)));
            round.checkKilled(victim, gunner, SparkDlcDeathReasons.POTION_SHELL);
            check(body.totalHealth() == BodyHealthRules.TOTAL_MAX,
                    "with health mode off the pool was touched: " + body.totalHealth());
        } finally {
            round.restore();
        }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aTrShotAllowsImmediateReloadAndFire(TestContext context) {
        Round round = new Round(context, "tr_reload");
        ServerPlayerEntity gunner = round.enlist("gunner", SparkDlcRoles.potionGunner(), ALOFT);
        try {
            round.begin(false);
            ItemStack launcher = new ItemStack(SparkDlcItems.potionLauncher());
            gunner.setStackInHand(Hand.MAIN_HAND, launcher);
            for (PotionShellType type : List.of(PotionShellType.TR, PotionShellType.DK)) {
                ItemStack shell = new ItemStack(SparkDlcItems.potionShell(type));
                launcher.onClicked(shell, gunner.playerScreenHandler.getSlot(36), ClickType.RIGHT, gunner,
                        StackReference.EMPTY);
                check(shell.isEmpty() && PotionLauncherLoad.isLoaded(launcher), "could not load " + type);
                PotionLauncherFireService.fire(gunner, new FirePotionLauncherC2SPacket(0.0F, 0.0F));
                check(!PotionLauncherLoad.isLoaded(launcher), "could not fire " + type);
            }
        } finally {
            round.world.getEntitiesByClass(PotionShellEntity.class, gunner.getBoundingBox().expand(2.0),
                    shell -> gunner.getUuid().equals(shell.gunnerUuid())).forEach(Entity::discard);
            round.restore();
        }
        context.complete();
    }

    /**
     * A TR shell pays its gunner no hit reward, through the real blast: not for a target it only wounds (owner
     * 2026-12-14) and not for one it kills (owner 2026-12-12), and its kill pays no kill reward either (owner
     * 2026-12-14), while another kill of the same gunner pays the witch faction's. The same gunner is paid
     * {@link PotionGunnerRules#HIT_REWARD} for the same target by a GW-DK shell, so it is the shell that decides.
     * TR 弹经由真实的爆炸流程不给药炮手任何命中奖励：只炸伤的目标不给（所有者 2026-12-14），炸死的目标也不给（所有者
     * 2026-12-12），它的击杀也不发击杀奖励（所有者 2026-12-14），而同一名药炮手的其他击杀照常发魔女阵营的击杀奖励。同一名药炮手用 GW-DK 弹炸到同一目标照常得到 {@link PotionGunnerRules#HIT_REWARD}，可见决定这一点的是炮弹。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aTrShellPaysItsGunnerNothing(TestContext context) {
        Round round = new Round(context, "tr_reward");
        try {
            ServerPlayerEntity gunner = round.enlist("gunner", SparkDlcRoles.potionGunner(), ALOFT);
            ServerPlayerEntity victim = round.enlist("victim", WatheRoles.CIVILIAN, new BlockPos(1, 2, 1));
            round.begin(true);
            BodyHealthComponent body = BodyHealthComponent.KEY.get(victim);
            PlayerShopComponent purse = PlayerShopComponent.KEY.get(gunner);
            purse.setBalance(100);

            // The wounding shell of aTrShellCastsItsRaysThroughItsCube. / 即 aTrShellCastsItsRaysThroughItsCube 中只致伤的那一发。
            PotionBlastService.detonate(shell(round, gunner, PotionShellType.TR),
                    victim.getPos().add(4.2, FLOOR_BLAST_HEIGHT, 1.0));
            check(GameFunctions.isPlayerPlayingAndAlive(victim) && round.kills().isEmpty()
                    && body.totalHealth() < BodyHealthRules.TOTAL_MAX, "the test needs a wounded survivor: "
                    + body.totalHealth() + ", " + round.kills());
            check(purse.getBalance() == 100, "a TR shell paid for a survivor: " + purse.getBalance());

            // The same gunner and target with a GW-DK shell: paid. / 同一名药炮手与目标，换成 GW-DK 弹：照常付钱。
            PotionBlastService.detonate(shell(round, gunner, PotionShellType.DK),
                    victim.getPos().add(0.0, FLOOR_BLAST_HEIGHT, 1.0));
            check(purse.getBalance() == 100 + PotionGunnerRules.HIT_REWARD, "a GW-DK shell pays its hit reward: "
                    + purse.getBalance());

            // A TR shell that kills pays nothing either: no hit reward and no kill reward (owner 2026-12-14).
            // 炸死人的 TR 弹同样一分不给：没有命中奖励，也没有击杀奖励（所有者 2026-12-14）。
            body.restoreAll();
            int beforeKill = purse.getBalance();
            PotionBlastService.detonate(shell(round, gunner, PotionShellType.TR),
                    victim.getPos().add(0.0, FLOOR_BLAST_HEIGHT, 1.0));
            round.checkKilled(victim, gunner, SparkDlcDeathReasons.POTION_SHELL);
            check(purse.getBalance() == beforeKill, "a TR kill paid the gunner: " + beforeKill + " -> "
                    + purse.getBalance());

            // Any other kill of the same gunner still pays the witch faction's kill reward.
            // 同一名药炮手的其他击杀照常发魔女阵营的击杀奖励。
            round.revive(victim);
            GameFunctions.killPlayer(victim, true, gunner, GameConstants.DeathReasons.KNIFE);
            round.checkKilled(victim, gunner, GameConstants.DeathReasons.KNIFE);
            check(purse.getBalance() == beforeKill + GameConstants.MONEY_PER_KILL, "a knife kill pays the faction's "
                    + "kill reward: " + beforeKill + " -> " + purse.getBalance());
        } finally {
            round.restore();
        }
        context.complete();
    }

    // ---- Helpers ----

    /**
     * The rays a blast {@code blocks} in front of a standing player, on the floor, puts on each part in open air.
     * 位于站立玩家正前方 {@code blocks} 格地面上的爆炸，在空旷处落在其各部位上的射线数。
     */
    private static int[] raysInFront(double blocks, double reach, BlastRayGeometry.Metric metric) {
        return cast(new GrenadeBlastGeometry.Point(0.0, FLOOR_BLAST_HEIGHT, blocks), reach, metric,
                standing(Vec3d.ZERO, SOUTH))[0];
    }

    private static int[][] cast(GrenadeBlastGeometry.Point centre, double reach, BlastRayGeometry.Metric metric,
                                BodyPose... bodies) {
        return BlastRayGeometry.cast(centre, List.of(bodies), OPEN_AIR, reach, metric);
    }

    /** A grown player standing at {@code feet}; yaw 0 faces south, towards +z. / 站在 {@code feet} 处的成年玩家；偏航角 0 面朝南（+z）。 */
    private static BodyPose standing(Vec3d feet, float yaw) {
        return new BodyPose(BodyStance.STANDING, false, feet, yaw, 0.0F, 1.0);
    }

    private static GrenadeBlastGeometry.Point point(Vec3d centre) {
        return new GrenadeBlastGeometry.Point(centre.x, centre.y, centre.z);
    }

    /** What the server's rays put on {@code player}, or null. / 服务端射线落在 {@code player} 身上的结果，没有则为 null。 */
    private static int @Nullable [] rays(ServerWorld world, Vec3d centre, double reach, List<ServerPlayerEntity> bodies,
                                         ServerPlayerEntity player) {
        BlastBodyRays rays = GrenadeBlastService.bodyRays(world, centre, reach, BlastRayGeometry.Metric.SPHERE, null,
                bodies);
        check(rays.covers(player), "the player is a body of the blast");
        return rays.on(player);
    }

    /**
     * The pool the pure rule leaves a full, unarmoured {@code victim} after the blast of {@code blast} in open air.
     * 纯规则给出的结果：满血且无护甲的 {@code victim} 在空旷处承受 {@code blast} 的爆炸之后的血量池。
     */
    private static int[] expectedPool(Entity blast, ServerPlayerEntity victim, double reach,
                                      BlastRayGeometry.Metric metric, float damagePerRay) {
        int[] struck = cast(point(blast.getBoundingBox().getCenter()), reach, metric,
                BodyHitboxes.currentPose(victim))[0];
        int[] pool = fullPool();
        BodyDamageRules.applyEach(pool, bodyPoints(struck, damagePerRay));
        return pool;
    }

    /** Rays at {@code damagePerRay} vanilla points each, in body points. / 每条 {@code damagePerRay} 点原版伤害的射线，折算为部位伤害点。 */
    private static int[] bodyPoints(int[] rays, float damagePerRay) {
        int[] damage = new int[PARTS.length];
        for (BodyPart part : PARTS) {
            damage[part.ordinal()] = BodyDamageRules.fromVanilla(rays[part.ordinal()] * damagePerRay);
        }
        return damage;
    }

    /**
     * A Wathe grenade of {@code thrower} whose box is centred on {@code centre}; never spawned. The subclass only
     * opens the protected collision method, so the explosion is Wathe's own with every mixin on it.
     * {@code thrower} 的 Wathe 手雷，碰撞箱中心位于 {@code centre}；从不加入世界。子类仅仅公开受保护的碰撞方法，因此爆炸就是
     * Wathe 自身的爆炸，连同其上的全部 mixin。
     */
    private static GrenadeEntity grenade(ServerWorld world, ServerPlayerEntity thrower, Vec3d centre) {
        GrenadeEntity grenade = new ExplodingGrenade(world);
        grenade.setOwner(thrower);
        centreOn(grenade, centre);
        return grenade;
    }

    private static void explode(GrenadeEntity grenade) {
        ((ExplodingGrenade) grenade).explode();
    }

    private static final class ExplodingGrenade extends GrenadeEntity {
        ExplodingGrenade(World world) {
            super(WatheEntities.GRENADE, world);
        }

        void explode() {
            Vec3d pos = getPos();
            onCollision(BlockHitResult.createMissed(pos, Direction.UP, BlockPos.ofFloored(pos)));
        }
    }

    /** An M67 entity as the blast entity of a sphere blast; never spawned, never ticked. / 充当球形爆炸实体的 M67；从不加入世界，也从不 tick。 */
    private static Entity m67(ServerWorld world, Vec3d centre) {
        M67GrenadeEntity grenade = new M67GrenadeEntity(SparkDlcEntities.m67(), world);
        centreOn(grenade, centre);
        return grenade;
    }

    private static void centreOn(Entity entity, Vec3d centre) {
        entity.setPosition(centre.x, centre.y - entity.getHeight() / 2.0, centre.z);
        check(entity.getBoundingBox().getCenter().distanceTo(centre) < 1.0e-9, "the blast is where the test put it");
    }

    private static PotionBlastHit onlyHit(Round round, Vec3d centre, ServerPlayerEntity gunner,
                                          ServerPlayerEntity victim) {
        List<PotionBlastHit> hits = PotionBlastResolver.resolve(round.world, centre, PotionShellType.TR,
                gunner.getUuid(), gunner);
        check(hits.size() == 1 && hits.get(0).target() == victim, "the TR shell resolves " + hits);
        return hits.get(0);
    }

    /** A match shell of {@code type} as the launcher makes it, not spawned. / 与炮筒所造一致的一颗 {@code type} 对局炮弹，未加入世界。 */
    private static PotionShellEntity shell(Round round, ServerPlayerEntity gunner, PotionShellType type) {
        PotionShellEntity shell = new PotionShellEntity(round.world, gunner);
        shell.setItem(new ItemStack(SparkDlcItems.potionShell(type)));
        return shell;
    }

    private static PotionBlastContext context(Round round, Vec3d centre, ServerPlayerEntity gunner,
                                              List<PotionBlastHit> hits) {
        return new PotionBlastContext(round.world, centre, PotionShellType.TR, gunner.getUuid(), gunner, hits);
    }

    /** The wall of {@link #blocksStopOrShortenTheRays}: x 0-2, y 2-4, z 3. / {@link #blocksStopOrShortenTheRays} 中的墙：x 0-2、y 2-4、z 3。 */
    private static void wall(TestContext context, BlockState state) {
        for (int x = 0; x <= 2; x++) {
            for (int y = 2; y <= 4; y++) {
                context.setBlockState(new BlockPos(x, y, 3), state);
            }
        }
    }

    /**
     * Logs what each blast does to a standing, unarmoured player facing it, the blast on the floor 1 to 5 blocks in
     * front (south of a player facing south). / 记录每种爆炸对正面朝向它的站立无护甲玩家的作用，爆炸位于其正前方 1 到 5 格的
     * 地面上（玩家面朝南，爆炸在其南侧）。
     */
    private static void logTable() {
        record Blast(String name, double reach, BlastRayGeometry.Metric metric, float damagePerRay) {
        }
        StringBuilder table = new StringBuilder("[SparkDLC blast table] open air, standing, facing the blast, centre "
                + FLOOR_BLAST_HEIGHT + " above the floor; rays per part as " + Arrays.toString(PARTS));
        for (Blast blast : List.of(
                new Blast("Wathe grenade", GrenadeBlastRules.WATHE_BLAST_RADIUS, BlastRayGeometry.Metric.SPHERE,
                        GrenadeBlastRules.WATHE_RAY_DAMAGE),
                new Blast("M67", M67Rules.BLAST_RADIUS, BlastRayGeometry.Metric.SPHERE, M67Rules.BLAST_RAY_DAMAGE),
                new Blast("bomb drone", DroneRules.BOMB_BLAST_RADIUS, BlastRayGeometry.Metric.SPHERE,
                        DroneRules.BOMB_BLAST_RAY_DAMAGE),
                new Blast("TR shell", PotionShellType.TR.size() / 2.0, BlastRayGeometry.Metric.CUBE,
                        PotionGunnerRules.TR_RAY_DAMAGE))) {
            for (int blocks = 1; blocks <= 5; blocks++) {
                int[] struck = raysInFront(blocks, blast.reach(), blast.metric());
                int[] pool = fullPool();
                BodyDamageRules.applyEach(pool, bodyPoints(struck, blast.damagePerRay()));
                int least = Integer.MAX_VALUE;
                int most = 0;
                for (int bearing = 0; bearing < 16; bearing++) {
                    double angle = Math.PI * bearing / 8.0;
                    float yaw = (float) Math.toDegrees(-angle);
                    // The same blast seen from 16 bearings: the player turned to face it each time.
                    // 从 16 个方位看同一次爆炸：玩家每次都转身面向它。
                    int rays = total(cast(new GrenadeBlastGeometry.Point(Math.sin(angle) * blocks, FLOOR_BLAST_HEIGHT,
                            Math.cos(angle) * blocks), blast.reach(), blast.metric(),
                            standing(Vec3d.ZERO, yaw + 0.0F))[0]);
                    least = Math.min(least, rays);
                    most = Math.max(most, rays);
                }
                table.append('\n').append("[SparkDLC blast table] ").append(blast.name()).append(" at ").append(blocks)
                        .append(": ").append(total(struck)).append(" rays ").append(Arrays.toString(struck))
                        .append(" (").append(least).append('-').append(most).append(" over 16 bearings) -> ")
                        .append(BodyDamageRules.isLethal(pool) ? "DEAD" : "pool " + Arrays.toString(pool));
            }
        }
        LOGGER.info(table.toString());
    }

    /** Stands the player on the block, facing south. / 让玩家站在该方块上，面朝南。 */
    private static Vec3d stand(TestContext context, ServerPlayerEntity player, BlockPos block) {
        Vec3d feet = Vec3d.ofBottomCenter(context.getAbsolutePos(block));
        player.setPosition(feet);
        player.setYaw(SOUTH);
        player.setHeadYaw(SOUTH);
        player.bodyYaw = SOUTH;
        player.setPitch(0.0F);
        return feet;
    }

    /**
     * A faked running round. Nothing global is touched before {@link #begin}; {@link #restore} puts back the round
     * status, the role, profile and death of everyone enlisted, the psycho counter, the health-mode switch, the
     * round clock, the PvP switch and the bodies the deaths left, and takes every player out of the world again.
     * 伪造的进行中对局。在 {@link #begin} 之前不触碰任何全局状态；{@link #restore} 会恢复对局状态、每名被编入者的身份、档案与
     * 死亡记录、狂暴计数、血量模式开关、对局时钟、PvP 开关与死亡留下的尸体，并把每名玩家重新移出世界。
     */
    private static final class Round {
        final ServerWorld world;
        final GameWorldComponent game;
        final HealthModeComponent mode;
        private final TestContext context;
        private final String name;
        private final GameTimeComponent clock;
        private final GameWorldComponent.GameStatus statusBefore;
        private final boolean modeBefore;
        private final int timeBefore;
        private final int psychosBefore;
        private final boolean pvpBefore;
        private final List<ServerPlayerEntity> members = new ArrayList<>();
        private final List<Role> roles = new ArrayList<>();
        private final List<ServerPlayerEntity> joined = new ArrayList<>();
        private final List<Vec3d> spots = new ArrayList<>();

        Round(TestContext context, String name) {
            this.context = context;
            this.name = name;
            world = context.getWorld();
            game = GameWorldComponent.KEY.get(world);
            mode = HealthModeComponent.KEY.get(world.getServer().getScoreboard());
            clock = GameTimeComponent.KEY.get(world);
            statusBefore = game.getGameStatus();
            modeBefore = mode.isEnabled();
            timeBefore = clock.getTime();
            psychosBefore = game.getPsychosActive();
            pvpBefore = world.getServer().isPvpEnabled();
            // See BodyDamageGameTest.Round: a test may start inside the fade of Wathe's own stop at server start.
            // 见 BodyDamageGameTest.Round：测试可能在服务器启动时 Wathe 自身停止流程的淡出期间开始。
            if (statusBefore == GameWorldComponent.GameStatus.STOPPING && game.getRoles().isEmpty()) {
                game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
            }
            check(!game.isRunning(), "no round runs when a test starts: " + statusBefore);
            startRecording();
        }

        /** A fresh player of the round, standing on {@code block} and in the world. / 本局的一名新玩家，站在 {@code block} 上并位于世界中。 */
        ServerPlayerEntity enlist(String who, Role role, BlockPos block) {
            ServerPlayerEntity player = outsider(who, block);
            members.add(player);
            roles.add(role);
            return player;
        }

        /** A fresh player in the world who has no role in the round. / 位于世界中、但在本局没有身份的一名新玩家。 */
        ServerPlayerEntity outsider(String who, BlockPos block) {
            ServerPlayerEntity player = newPlayer(context, name + "_" + who);
            spots.add(stand(context, player, block));
            check(world.spawnEntity(player) && world.getPlayers().contains(player), who + " is in the world");
            joined.add(player);
            return player;
        }

        void begin(boolean healthMode) {
            mode.setEnabled(healthMode);
            for (int index = 0; index < members.size(); index++) {
                game.addRole(members.get(index), roles.get(index));
            }
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            for (ServerPlayerEntity member : members) {
                check(game.isRunning() && GameFunctions.isPlayerPlayingAndAlive(member),
                        "the faked round counts its players as alive");
            }
            KILLS.clear();
        }

        /** The deaths Wathe committed since the round began or the last check. / 自对局开始或上次检查以来 Wathe 落定的死亡。 */
        List<Kill> kills() {
            return List.copyOf(KILLS);
        }

        /**
         * Exactly one death was committed since the last check: {@code victim}'s, by {@code killer}, with the very
         * {@code reason} object, and it left one body with that reason.
         * 自上次检查以来恰好落定了一次死亡：{@code victim} 的死亡，凶手为 {@code killer}，死因就是 {@code reason} 这个对象本身，
         * 并留下一具带有该死因的尸体。
         */
        void checkKilled(ServerPlayerEntity victim, ServerPlayerEntity killer, Identifier reason) {
            check(KILLS.size() == 1, "one death is committed: " + KILLS);
            Kill kill = KILLS.get(0);
            check(kill.victim() == victim && kill.killer() == killer, "the death is " + kill);
            check(kill.reason() == reason, "the death reason is not the blast's own object: " + kill.reason());
            check(!GameFunctions.isPlayerPlayingAndAlive(victim) && victim.isSpectator(), "the victim is dead");
            List<PlayerBodyEntity> bodies = bodiesOf(victim);
            check(bodies.size() == 1 && reason.equals(bodies.get(0).getDeathReason()), "the death leaves one body with "
                    + "the reason: " + bodies.size());
            KILLS.clear();
        }

        /** Brings a dead player back into the round, whole and where it stood. / 让死亡的玩家回到对局，状态完整并站回原位。 */
        void revive(ServerPlayerEntity player) {
            ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().remove(player.getUuid());
            bodiesOf(player).forEach(Entity::discard);
            player.changeGameMode(net.minecraft.world.GameMode.SURVIVAL);
            player.setPosition(spots.get(joined.indexOf(player)));
            BodyHealthComponent.KEY.get(player).restoreAll();
            KILLS.clear();
            check(GameFunctions.isPlayerPlayingAndAlive(player) && !player.isSpectator(), "the revived player is alive");
        }

        List<PlayerBodyEntity> bodiesOf(ServerPlayerEntity player) {
            UUID uuid = player.getUuid();
            Vec3d spot = spots.get(joined.indexOf(player));
            return world.getEntitiesByClass(PlayerBodyEntity.class, new Box(spot, spot).expand(16.0),
                    corpse -> uuid.equals(corpse.getPlayerUuid()));
        }

        void restore() {
            stopRecording();
            if (game.getGameStatus() != statusBefore) {
                game.setGameStatus(statusBefore);
            }
            for (ServerPlayerEntity player : joined) {
                game.getRoles().remove(player.getUuid());
                game.getGameProfiles().remove(player.getUuid());
                ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().remove(player.getUuid());
                bodiesOf(player).forEach(Entity::discard);
                player.remove(Entity.RemovalReason.DISCARDED);
            }
            if (game.getPsychosActive() != psychosBefore) {
                game.setPsychosActive(psychosBefore);
            }
            mode.setEnabled(modeBefore);
            if (clock.getTime() != timeBefore) {
                clock.setTime(timeBefore);
            }
            world.getServer().setPvpEnabled(pvpBefore);
        }
    }

    /**
     * Records every death Wathe commits while a {@link Round} is open. The listener is registered once and stays;
     * it does nothing outside a round of this class.
     * 在 {@link Round} 打开期间记录 Wathe 落定的每一次死亡。监听器只注册一次并一直保留；在本类的对局之外不做任何事。
     */
    private static synchronized void startRecording() {
        if (!listening) {
            listening = true;
            KillPlayer.AFTER.register((victim, killer, reason) -> {
                if (recording) {
                    KILLS.add(new Kill(victim, killer, reason));
                }
            });
        }
        recording = true;
        KILLS.clear();
    }

    private static synchronized void stopRecording() {
        recording = false;
        KILLS.clear();
    }

    /** See {@code BodyDamageGameTest#newPlayer}. / 见 {@code BodyDamageGameTest#newPlayer}。 */
    private static ServerPlayerEntity newPlayer(TestContext context, String name) {
        ServerWorld world = context.getWorld();
        UUID uuid = UUID.nameUUIDFromBytes(("sparkdlc-gametest-blast-body-" + name).getBytes(StandardCharsets.UTF_8));
        ServerPlayerEntity player = new ServerPlayerEntity(world.getServer(), world, new GameProfile(uuid, name),
                SyncedClientOptions.createDefault());
        new DeafNetworkHandler(player);
        check(player.networkHandler != null && !player.isSpectator() && !player.isCreative(),
                "a new server player is connected and in survival");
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

    private static float[] amounts(float head, float chest, float abdomen, float leftArm, float rightArm,
                                   float leftLeg, float rightLeg, float leftFoot, float rightFoot) {
        return new float[] {head, chest, abdomen, leftArm, rightArm, leftLeg, rightLeg, leftFoot, rightFoot};
    }

    /** Pass-through factors by slot. / 按槽位给出的穿透系数。 */
    private static float[] factors(float head, float chest, float legs, float feet) {
        float[] factors = new float[PARTS.length];
        for (BodyPart part : PARTS) {
            factors[part.ordinal()] = switch (BodyArmorSlot.of(part)) {
                case HEAD -> head;
                case CHEST -> chest;
                case LEGS -> legs;
                case FEET -> feet;
            };
        }
        return factors;
    }

    private static int[] pool(int head, int chest, int abdomen, int leftArm, int rightArm, int leftLeg, int rightLeg,
                              int leftFoot, int rightFoot) {
        return new int[] {head, chest, abdomen, leftArm, rightArm, leftLeg, rightLeg, leftFoot, rightFoot};
    }

    private static int[] fullPool() {
        return pool(35, 85, 70, 60, 60, 65, 65, 20, 20);
    }

    private static int total(int[] values) {
        return Arrays.stream(values).sum();
    }

    private static void checkPool(BodyHealthComponent body, String what, int... expected) {
        int[] values = new int[PARTS.length];
        for (BodyPart part : PARTS) {
            values[part.ordinal()] = body.health(part);
        }
        checkPool(values, what, expected);
    }

    private static void checkPool(int[] actual, String what, int... expected) {
        check(Arrays.equals(actual, expected), what + ": expected " + Arrays.toString(expected) + " but was "
                + Arrays.toString(actual));
    }

    private static void check(boolean condition, String what) {
        if (!condition) {
            throw new GameTestException(what);
        }
    }
}
