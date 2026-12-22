package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.health.BodyDamageRules;
import dev.caecorthus.sparkdlc.health.BodyDamageService;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.attack.api.AttackOutcome;
import dev.caecorthus.sparkdlc.health.BodyHealthRules;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.GameTimeComponent;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerPsychoComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheDataComponentTypes;
import dev.doctor4t.wathe.index.WatheItems;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.damage.DamageSources;
import net.minecraft.entity.mob.ZombieEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.ArrowEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.PacketCallbacks;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.SyncedClientOptions;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.network.ConnectedClientData;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Damage to the body-health pool: the arithmetic of a hit ({@link BodyDamageRules}), the stored result
 * ({@link BodyHealthComponent#damage}), the parts a vanilla damage source lands on
 * ({@link BodyDamageService#targetsOf}) and the hook itself, on a real server player in a faked running round:
 * vanilla damage becomes body damage only with health mode on and only for a player Wathe counts as playing and
 * alive, and a vital part at zero kills through Wathe. The expected numbers are worked out by hand from the rule
 * (shares in proportion to each part's maximum, 35 : 85 : 70 : 60 : 60 : 65 : 65 : 20 : 20), not read from the code
 * under test.
 *
 * <p>The player of the hook tests is a plain {@code ServerPlayerEntity} that never joins: it is in no player list and
 * no world, so nothing ticks it and Wathe's round tick never sees it. Fabric's {@code FakePlayer} cannot be used, it
 * is invulnerable to every source. Each of those tests runs inside one server task and puts the round, the roles, the
 * dead set, the switch and the clock back in a {@code finally}: every game test shares the one server.</p>
 *
 * 对部位血量池的伤害：一次受击的算术（{@link BodyDamageRules}）、存储的结果（{@link BodyHealthComponent#damage}）、原版伤害
 * 来源所落的部位（{@link BodyDamageService#targetsOf}），以及钩子本身——在伪造的进行中对局里对真实的服务端玩家检验：只有
 * 血量模式开启、且玩家被 Wathe 认定在局中存活时，原版伤害才会变为部位伤害；要害部位归零则经由 Wathe 击杀。期望数值依据规则
 * （按各部位上限 35 : 85 : 70 : 60 : 60 : 65 : 65 : 20 : 20 的比例分担）手工算出，而非取自被测代码。
 *
 * <p>钩子测试中的玩家是一个从未加入的普通 {@code ServerPlayerEntity}：它不在任何玩家列表与世界中，因此没有任何逻辑 tick 它，
 * Wathe 的对局 tick 也看不到它。Fabric 的 {@code FakePlayer} 不可用，它对所有伤害来源无敌。这些测试各自在一个服务器任务内
 * 完成，并在 {@code finally} 中把对局、身份、死亡名单、开关与时钟恢复原状：所有游戏测试共用同一个服务器。</p>
 */
public final class BodyDamageGameTest implements FabricGameTest {
    /** One pixel of the player model at scale 1. / 1 倍缩放下玩家模型的一个像素。 */
    private static final double PX = 1.875 / 32.0;
    /** How far in front of the victim a striker stands. / 攻击者站在受害者前方的距离。 */
    private static final double STRIKE_DISTANCE = 2.0;
    /** The victim faces west (-X); its left hand is then towards +Z. / 受害者面朝西（-X），其左手朝 +Z。 */
    private static final float VICTIM_YAW = 90.0F;
    /** A striker in front of that victim looks east (+X). / 位于该受害者前方的攻击者朝东（+X）看。 */
    private static final float STRIKER_YAW = -90.0F;

    private static final Set<BodyPart> EVERY_PART = EnumSet.allOf(BodyPart.class);
    private static final Set<BodyPart> LEGS = EnumSet.of(BodyPart.LEFT_LEG, BodyPart.RIGHT_LEG);
    private static final Set<BodyPart> LEGS_AND_FEET = EnumSet.of(BodyPart.LEFT_LEG, BodyPart.RIGHT_LEG,
            BodyPart.LEFT_FOOT, BodyPart.RIGHT_FOOT);
    private static final Set<BodyPart> HEAD = EnumSet.of(BodyPart.HEAD);
    private static final Set<BodyPart> CHEST = EnumSet.of(BodyPart.CHEST);
    private static final Set<BodyPart> LEFT_ARM = EnumSet.of(BodyPart.LEFT_ARM);

    /**
     * Vanilla damage is worth ten body points each, rounded; zero, a negative amount and NaN are nothing, any positive
     * amount is at least one point, and nothing is worth more than the whole pool (480).
     * 每点原版伤害折合十点部位伤害并四舍五入；零、负数与 NaN 不算伤害，任何正数至少一点，且不会超过整个血量池（480）。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void vanillaDamageIsWorthTenBodyPointsEach(TestContext context) {
        check(BodyDamageRules.VANILLA_DAMAGE_SCALE == 10, "scale: " + BodyDamageRules.VANILLA_DAMAGE_SCALE);
        for (float nothing : new float[] {0.0F, -0.0F, -0.5F, -1000.0F, Float.NaN, Float.NEGATIVE_INFINITY}) {
            checkBodyDamage(nothing, 0);
        }
        for (float tiny : new float[] {Float.MIN_VALUE, 0.001F, 0.01F, 0.04F, 0.1F}) {
            checkBodyDamage(tiny, 1);
        }
        checkBodyDamage(0.26F, 3);
        checkBodyDamage(1.0F, 10);
        checkBodyDamage(2.0F, 20);
        checkBodyDamage(3.5F, 35);
        checkBodyDamage(20.0F, 200);
        checkBodyDamage(43.9F, 439);
        checkBodyDamage(47.9F, 479);
        for (float huge : new float[] {48.0F, 48.1F, 1000.0F, Float.MAX_VALUE, Float.POSITIVE_INFINITY}) {
            checkBodyDamage(huge, BodyHealthRules.TOTAL_MAX);
        }
        check(BodyHealthRules.TOTAL_MAX == 480, "the whole pool: " + BodyHealthRules.TOTAL_MAX);
        context.complete();
    }

    /**
     * A hit lands on the parts it names and nowhere else: one part takes it alone, the two legs share it evenly (an
     * odd amount to the point), and the whole body shares it 35 : 85 : 70 : 60 : 60 : 65 : 65 : 20 : 20. Whatever the
     * amount, the pool absorbs exactly the damage and no part loses more than one point off its exact share.
     * 一次受击只落在其指明的部位上：单个部位独自承担，双腿平分（奇数也精确到点），全身按 35 : 85 : 70 : 60 : 60 : 65 : 65 : 20 : 20
     * 分担。无论伤害多少，血量池吸收的恰好等于伤害量，且任何部位的损失与其精确份额相差不超过一点。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aHitIsSharedInProportionToEachPartsMaximum(TestContext context) {
        int[] pool = fullPool();
        check(BodyDamageRules.apply(pool, HEAD, 10) == 10, "a 10-point hit on the head is absorbed whole");
        checkPool(pool, "a 10-point hit on the head", 25, 85, 70, 60, 60, 65, 65, 20, 20);
        check(!BodyDamageRules.isLethal(pool), "a head at 25 is not lethal");

        pool = fullPool();
        check(BodyDamageRules.apply(pool, LEGS, 20) == 20, "a 20-point hit on the legs is absorbed whole");
        checkPool(pool, "a 20-point hit on the legs", 35, 85, 70, 60, 60, 55, 55, 20, 20);
        for (int damage = 1; damage <= 130; damage++) {
            pool = fullPool();
            int absorbed = BodyDamageRules.apply(pool, LEGS, damage);
            int left = BodyPart.LEFT_LEG.maxHealth() - pool[BodyPart.LEFT_LEG.ordinal()];
            int right = BodyPart.RIGHT_LEG.maxHealth() - pool[BodyPart.RIGHT_LEG.ordinal()];
            check(absorbed == damage && left + right == damage && Math.abs(left - right) <= 1,
                    damage + " points on the legs: absorbed " + absorbed + ", left " + left + ", right " + right);
            check(total(pool) == BodyHealthRules.TOTAL_MAX - damage,
                    damage + " points on the legs touch nothing else: " + Arrays.toString(pool));
        }

        // 96 is a fifth of the pool: every part loses exactly a fifth of its maximum.
        // 96 是血量池的五分之一：每个部位恰好损失其上限的五分之一。
        pool = fullPool();
        check(BodyDamageRules.apply(pool, EVERY_PART, 96) == 96, "96 points on the whole body are absorbed whole");
        checkPool(pool, "96 points on the whole body", 28, 68, 56, 48, 48, 52, 52, 16, 16);
        // 20 points: exact shares 1.46, 3.54, 2.92, 2.5, 2.5, 2.71, 2.71, 0.83, 0.83; the six points the rounded-down
        // shares leave go to the largest remainders (the abdomen, both feet, both legs, the chest).
        // 20 点：精确份额为 1.46、3.54、2.92、2.5、2.5、2.71、2.71、0.83、0.83；向下取整后余下的六点分给余数最大的部位
        // （腹部、双脚、双腿、胸）。
        pool = fullPool();
        check(BodyDamageRules.apply(pool, EVERY_PART, 20) == 20, "20 points on the whole body are absorbed whole");
        checkPool(pool, "20 points on the whole body", 34, 81, 67, 58, 58, 62, 62, 19, 19);
        for (int damage = 1; damage <= BodyHealthRules.TOTAL_MAX; damage++) {
            pool = fullPool();
            int absorbed = BodyDamageRules.apply(pool, EVERY_PART, damage);
            check(absorbed == damage && total(pool) == BodyHealthRules.TOTAL_MAX - damage,
                    damage + " points on the whole body: absorbed " + absorbed + ", left " + Arrays.toString(pool));
            for (BodyPart part : BodyPart.values()) {
                int lost = part.maxHealth() - pool[part.ordinal()];
                int exactTimesTotal = damage * part.maxHealth();
                int roundedDown = exactTimesTotal / BodyHealthRules.TOTAL_MAX;
                int roundedUp = (exactTimesTotal + BodyHealthRules.TOTAL_MAX - 1) / BodyHealthRules.TOTAL_MAX;
                check(lost >= roundedDown && lost <= roundedUp, damage + " points on the whole body take " + lost
                        + " off the " + part.id() + ", expected " + roundedDown + " or " + roundedUp);
            }
        }
        context.complete();
    }

    /**
     * What a part cannot absorb because it reached zero goes on to every part that still has health, again by
     * maximum: a destroyed limb shields nothing, a hit on a part already at zero (or on no part at all) is all
     * overflow, and the overflow of an overflow goes on in the same way. The pool absorbs less than the damage only
     * when it ran empty, and then every part is at zero.
     * 某部位因归零而吸收不了的部分，会按上限比例继续分给所有仍有血量的部位：被打废的肢体不挡任何伤害，打在已归零的部位上
     * （或不指明任何部位）的伤害全部溢出，溢出再溢出时同样如此。只有血量池被清空时，吸收量才小于伤害量，此时所有部位均为零。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void whatAZeroedPartCannotAbsorbOverflowsToTheRest(TestContext context) {
        // 100 on a 60-point arm: 40 overflow to the other eight parts (maxima 420 in all), exact shares 3.33, 8.10,
        // 6.67, 5.71, 6.19, 6.19, 1.90, 1.90. / 60 点的手臂受 100 点：40 点溢出到其余八个部位（上限合计 420），精确份额为
        // 3.33、8.10、6.67、5.71、6.19、6.19、1.90、1.90。
        int[] pool = fullPool();
        check(BodyDamageRules.apply(pool, LEFT_ARM, 100) == 100, "100 points on an arm are absorbed whole");
        checkPool(pool, "100 points on the left arm", 32, 77, 63, 0, 54, 59, 59, 18, 18);
        check(!BodyDamageRules.isLethal(pool), "a destroyed arm and its overflow are not lethal");

        // The arm is gone already: 84 points are a fifth of what the other eight parts hold.
        // 手臂已经归零：84 点是其余八个部位总量的五分之一。
        pool = pool(35, 85, 70, 0, 60, 65, 65, 20, 20);
        check(BodyDamageRules.apply(pool, LEFT_ARM, 84) == 84, "84 points on a zeroed arm are absorbed whole");
        checkPool(pool, "84 points on an arm already at zero", 28, 68, 56, 0, 48, 52, 52, 16, 16);
        pool = fullPool();
        check(BodyDamageRules.apply(pool, EnumSet.noneOf(BodyPart.class), 96) == 96, "96 points on no part at all");
        checkPool(pool, "96 points on no part at all", 28, 68, 56, 48, 48, 52, 52, 16, 16);

        // Both legs gone and one point over: it lands on one other part. / 双腿归零后多出一点：它落在另一个部位上。
        pool = fullPool();
        check(BodyDamageRules.apply(pool, LEGS, 131) == 131, "131 points on the legs are absorbed whole");
        check(pool[BodyPart.LEFT_LEG.ordinal()] == 0 && pool[BodyPart.RIGHT_LEG.ordinal()] == 0
                && total(pool) == BodyHealthRules.TOTAL_MAX - 131, "131 points on the legs: " + Arrays.toString(pool));

        // The overflow of an overflow: the arm empties, its overflow empties a head that had one point left, and
        // what the head could not take goes on to the rest. / 溢出的再溢出：手臂清空，其溢出清空只剩一点的头部，头部吸收
        // 不了的部分继续分给其余部位。
        pool = pool(1, 85, 70, 60, 60, 65, 65, 20, 20);
        check(BodyDamageRules.apply(pool, LEFT_ARM, 98) == 98, "98 points on an arm with a head at 1 are absorbed");
        check(pool[BodyPart.HEAD.ordinal()] == 0 && pool[BodyPart.LEFT_ARM.ordinal()] == 0
                && total(pool) == 446 - 98, "98 points on an arm with a head at 1: " + Arrays.toString(pool));
        for (BodyPart part : List.of(BodyPart.CHEST, BodyPart.ABDOMEN, BodyPart.RIGHT_ARM, BodyPart.LEFT_LEG,
                BodyPart.RIGHT_LEG, BodyPart.LEFT_FOOT, BodyPart.RIGHT_FOOT)) {
            check(pool[part.ordinal()] > 0, "the overflow leaves the " + part.id() + " with health: "
                    + Arrays.toString(pool));
        }
        check(BodyDamageRules.isLethal(pool), "an overflow that empties the head is lethal");

        pool = fullPool();
        check(BodyDamageRules.apply(pool, EVERY_PART, 480) == 480, "480 points empty the pool exactly");
        checkPool(pool, "480 points on the whole body", 0, 0, 0, 0, 0, 0, 0, 0, 0);
        for (Set<BodyPart> targets : List.of(HEAD, LEGS, LEFT_ARM, EVERY_PART)) {
            pool = fullPool();
            int absorbed = BodyDamageRules.apply(pool, targets, 1000);
            check(absorbed == BodyHealthRules.TOTAL_MAX,
                    "1000 points on " + targets + " absorb only the pool: " + absorbed);
            checkPool(pool, "1000 points on " + targets, 0, 0, 0, 0, 0, 0, 0, 0, 0);
            check(BodyDamageRules.apply(pool, targets, 5) == 0, "an empty pool absorbs nothing");
            checkPool(pool, "5 points on an empty pool", 0, 0, 0, 0, 0, 0, 0, 0, 0);
        }
        pool = pool(0, 0, 0, 0, 0, 0, 7, 0, 0);
        check(BodyDamageRules.apply(pool, HEAD, 9) == 7, "9 points on a pool of 7 absorb 7");
        checkPool(pool, "9 points on a pool of 7", 0, 0, 0, 0, 0, 0, 0, 0, 0);

        for (int nothing : new int[] {0, -1, -1000}) {
            pool = fullPool();
            check(BodyDamageRules.apply(pool, EVERY_PART, nothing) == 0, nothing + " points absorb nothing");
            checkPool(pool, nothing + " points on the whole body", 35, 85, 70, 60, 60, 65, 65, 20, 20);
        }
        context.complete();
    }

    /**
     * A pool is lethal exactly when the head or the chest is at zero: the abdomen, all four limbs and both feet at zero
     * are not lethal while both vital parts hold a single point.
     * 血量池恰好在头部或胸部归零时为致死状态：只要两个要害部位各剩一点，腹部、四肢与双脚全部归零也不致死。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aPoolIsLethalExactlyWhenAVitalPartIsAtZero(TestContext context) {
        check(BodyPart.HEAD.vital() && BodyPart.CHEST.vital(), "head and chest are vital");
        check(!BodyDamageRules.isLethal(fullPool()), "a full pool is not lethal");
        check(!BodyDamageRules.isLethal(pool(1, 1, 0, 0, 0, 0, 0, 0, 0)),
                "abdomen, limbs and feet at zero are not lethal while head and chest hold a point");
        check(BodyDamageRules.isLethal(pool(0, 85, 70, 60, 60, 65, 65, 20, 20)), "a head at zero is lethal");
        check(BodyDamageRules.isLethal(pool(35, 0, 70, 60, 60, 65, 65, 20, 20)), "a chest at zero is lethal");
        check(BodyDamageRules.isLethal(pool(0, 0, 0, 0, 0, 0, 0, 0, 0)), "an empty pool is lethal");
        for (BodyPart part : BodyPart.values()) {
            int[] pool = fullPool();
            pool[part.ordinal()] = 0;
            boolean vital = part == BodyPart.HEAD || part == BodyPart.CHEST;
            check(part.vital() == vital, part.id() + " vital: " + part.vital());
            check(BodyDamageRules.isLethal(pool) == vital, "only the " + part.id() + " at zero is lethal: "
                    + BodyDamageRules.isLethal(pool));

            // The same through a hit: exactly the part's maximum empties it and nothing else.
            // 经由一次受击得到同样的结果：恰好等于该部位上限的伤害只清空它本身。
            pool = fullPool();
            check(BodyDamageRules.apply(pool, EnumSet.of(part), part.maxHealth()) == part.maxHealth()
                            && pool[part.ordinal()] == 0
                            && total(pool) == BodyHealthRules.TOTAL_MAX - part.maxHealth(),
                    "its maximum on the " + part.id() + " empties it alone: " + Arrays.toString(pool));
            check(BodyDamageRules.isLethal(pool) == vital, "the " + part.id() + " emptied by a hit is lethal: "
                    + BodyDamageRules.isLethal(pool));
            pool = fullPool();
            BodyDamageRules.apply(pool, EnumSet.of(part), part.maxHealth() - 1);
            check(pool[part.ordinal()] == 1 && !BodyDamageRules.isLethal(pool),
                    "one point short of the " + part.id() + "'s maximum is not lethal: " + Arrays.toString(pool));
        }
        context.complete();
    }

    /**
     * The component stores what a hit leaves and answers whether the pool is lethal afterwards, which it also is on a
     * later hit when it already was; a restored pool is not lethal any more.
     * 组件保存一次受击后的数值，并回答之后血量池是否处于致死状态；此前已致死时，之后的受击同样回答致死；恢复后的血量池不再致死。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theComponentStoresAHitAndAnswersWhetherItIsLethal(TestContext context) {
        PlayerEntity player = context.createMockPlayer(GameMode.SURVIVAL);
        BodyHealthComponent body = BodyHealthComponent.KEY.get(player);
        check(!body.damage(HEAD, 10), "10 points on the head are not lethal");
        checkPool(body, "10 points on the head", 25, 85, 70, 60, 60, 65, 65, 20, 20);
        check(!body.damage(LEGS, 20), "20 points on the legs are not lethal");
        checkPool(body, "then 20 points on the legs", 25, 85, 70, 60, 60, 55, 55, 20, 20);
        check(!body.damage(LEGS, 0) && !body.damage(LEGS, -4), "no damage is not lethal");
        checkPool(body, "then no damage", 25, 85, 70, 60, 60, 55, 55, 20, 20);
        check(body.damage(HEAD, 25), "the rest of the head is lethal");
        checkPool(body, "then the rest of the head", 0, 85, 70, 60, 60, 55, 55, 20, 20);
        check(body.totalHealth() == 425, "total after the lethal hit: " + body.totalHealth());
        check(body.damage(LEGS, 0), "a pool that is lethal already answers lethal to no damage");
        check(body.damage(LEGS, 2), "a pool that is lethal already answers lethal to a hit elsewhere");
        checkPool(body, "then 2 points on the legs", 0, 85, 70, 60, 60, 54, 54, 20, 20);

        body.restoreAll();
        check(!body.damage(CHEST, 84), "84 points on the chest are not lethal");
        check(body.damage(CHEST, 1), "the last point of the chest is lethal");
        checkPool(body, "an emptied chest", 35, 0, 70, 60, 60, 65, 65, 20, 20);
        body.restoreAll();
        check(body.damage(EVERY_PART, 9999), "emptying the pool is lethal");
        check(body.totalHealth() == 0, "an emptied pool totals " + body.totalHealth());
        context.complete();
    }

    /**
     * Where a vanilla source lands without looking at a ray: a fall on both legs and both feet; an anvil, a falling
     * block or a stalactite on the head, wherever the thing itself is; an explosion on the whole body even when an
     * entity carries it; and every source without a direct entity, or whose direct entity is the victim, on the whole
     * body.
     * 不需要射线即可判定落点的原版伤害来源：摔落落在双腿与双脚；铁砧、下落方块或钟乳石落在头部，不论该实体本身在哪里；爆炸落在
     * 全身，即使由某个实体造成；没有直接实体、或直接实体就是受害者本人的来源，一律落在全身。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aSourceWithoutARayLandsOnLegsHeadOrTheWholeBody(TestContext context) {
        ServerWorld world = context.getWorld();
        DamageSources sources = world.getDamageSources();
        ServerPlayerEntity victim = newPlayer(context, "source_victim");
        Vec3d feet = stand(context, victim);

        checkTargets(victim, sources.fall(), LEGS_AND_FEET, "a fall");

        // Lying beside the victim's feet: the tag decides, not where the block is.
        // 放在受害者脚边：决定落点的是标签，而不是方块所在的位置。
        Entity block = create(EntityType.FALLING_BLOCK, world);
        block.setPosition(feet.x - 1.0, feet.y, feet.z);
        checkTargets(victim, sources.fallingAnvil(block), HEAD, "a falling anvil");
        checkTargets(victim, sources.fallingBlock(block), HEAD, "a falling block");
        checkTargets(victim, sources.fallingStalactite(block), HEAD, "a falling stalactite");

        // A striker that looks the victim in the face: its explosion is still the whole body's.
        // 正对受害者面部的攻击者：它造成的爆炸仍然落在全身。
        ZombieEntity bomber = create(EntityType.ZOMBIE, world);
        aim(bomber, feet, 2 * PX, 28 * PX, 28 * PX);
        checkTargets(victim, sources.mobAttack(bomber), HEAD, "the bomber's own hit");
        checkTargets(victim, sources.explosion(bomber, bomber), EVERY_PART, "an explosion carried by an entity");
        checkTargets(victim, sources.explosion(null, null), EVERY_PART, "an explosion without an entity");

        checkTargets(victim, sources.generic(), EVERY_PART, "generic damage");
        checkTargets(victim, sources.onFire(), EVERY_PART, "burning");
        checkTargets(victim, sources.inFire(), EVERY_PART, "standing in fire");
        checkTargets(victim, sources.magic(), EVERY_PART, "magic");
        checkTargets(victim, sources.drown(), EVERY_PART, "drowning");
        checkTargets(victim, sources.starve(), EVERY_PART, "starving");
        checkTargets(victim, sources.outOfWorld(), EVERY_PART, "the void");
        checkTargets(victim, sources.mobAttack(victim), EVERY_PART, "a hit whose direct entity is the victim");
        context.complete();
    }

    /**
     * A direct hit by an entity lands on the one part its ray strikes. A living striker's ray runs from its eyes
     * along its look: two blocks in front of the victim, level with the head, it names the head; pitched down from
     * there it names the chest, the abdomen or the leg it points at; beside the body, an arm. A mob and a player
     * striker answer alike. Anything else strikes along its flight (an arrow), or, standing still, towards the middle
     * of the victim.
     * 实体的直接命中落在其射线击中的那一个部位。生物攻击者的射线从眼睛出发沿视线延伸：位于受害者前方两格、与头部等高时给出
     * 头部；从那里向下俯视时给出其指向的胸部、腹部或腿；在身体侧面则给出手臂。怪物与玩家攻击者的结果相同。其他实体沿其飞行
     * 方向命中（箭），静止时则朝向受害者的中心。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aDirectHitLandsOnThePartItsRayStrikes(TestContext context) {
        ServerWorld world = context.getWorld();
        DamageSources sources = world.getDamageSources();
        ServerPlayerEntity victim = newPlayer(context, "ray_victim");
        Vec3d feet = stand(context, victim);

        ZombieEntity zombie = create(EntityType.ZOMBIE, world);
        ServerPlayerEntity brawler = newPlayer(context, "ray_striker");
        for (LivingEntity striker : List.of(zombie, brawler)) {
            DamageSource source = striker instanceof PlayerEntity player ? sources.playerAttack(player)
                    : sources.mobAttack(striker);
            String who = striker instanceof PlayerEntity ? "a player" : "a mob";
            // Eyes level with the middle of the head (28 px up), in line with the victim's left leg (2 px left).
            // 眼睛与头部中心等高（距脚底 28 像素），并与受害者的左腿对齐（偏左 2 像素）。
            aim(striker, feet, 2 * PX, 28 * PX, 28 * PX);
            checkTargets(victim, source, HEAD, who + " looking at the head");
            aim(striker, feet, 2 * PX, 28 * PX, 20 * PX);
            checkTargets(victim, source, CHEST, who + " looking down at the chest");
            aim(striker, feet, 2 * PX, 28 * PX, 14.5 * PX);
            checkTargets(victim, source, EnumSet.of(BodyPart.ABDOMEN), who + " looking down at the abdomen");
            aim(striker, feet, 2 * PX, 28 * PX, 6 * PX);
            checkTargets(victim, source, EnumSet.of(BodyPart.LEFT_LEG), who + " looking down at the left leg");
            aim(striker, feet, -2 * PX, 28 * PX, 6 * PX);
            checkTargets(victim, source, EnumSet.of(BodyPart.RIGHT_LEG), who + " looking down at the right leg");
            aim(striker, feet, 6 * PX, 18 * PX, 18 * PX);
            checkTargets(victim, source, LEFT_ARM, who + " level with the left arm");
            aim(striker, feet, -6 * PX, 18 * PX, 18 * PX);
            checkTargets(victim, source, EnumSet.of(BodyPart.RIGHT_ARM), who + " level with the right arm");
        }

        ArrowEntity arrow = create(EntityType.ARROW, world);
        DamageSource shot = sources.arrow(arrow, null);
        Vec3d headHigh = inFrontOf(feet, 2 * PX, 28 * PX);
        arrow.setPosition(headHigh.x, headHigh.y - arrow.getHeight() / 2.0, headHigh.z);
        check(arrow.getBoundingBox().getCenter().distanceTo(headHigh) < 1.0e-9, "the arrow is where the test put it");
        arrow.setVelocity(1.5, 0.0, 0.0);
        checkTargets(victim, shot, HEAD, "an arrow flying level at the head");
        arrow.setVelocity(STRIKE_DISTANCE, -22 * PX, 0.0);
        checkTargets(victim, shot, EnumSet.of(BodyPart.LEFT_LEG), "an arrow flying down at the left leg");
        // The middle of a standing player's box is 0.9 above the feet, 15.36 px: the abdomen (12 to 16.8 px).
        // 站立玩家碰撞箱的中心在脚底以上 0.9 格，即 15.36 像素：属于腹部（12 到 16.8 像素）。
        Vec3d middle = victim.getBoundingBox().getCenter();
        check(Math.abs(middle.y - feet.y - 0.9) < 1.0e-6, "the middle of the victim's box: " + (middle.y - feet.y));
        arrow.setVelocity(Vec3d.ZERO);
        arrow.setPosition(middle.x - STRIKE_DISTANCE, middle.y - arrow.getHeight() / 2.0, middle.z);
        checkTargets(victim, shot, EnumSet.of(BodyPart.ABDOMEN), "an arrow at rest level with the middle");
        context.complete();
    }

    /**
     * The hook, health mode on, in a running round: vanilla damage that reaches {@code applyDamage} becomes ten body
     * points each on the parts the source names, and vanilla health does not move. What vetoes or shapes vanilla
     * damage before {@code applyDamage} still does: the join protection of a fresh player refuses the hit, a hit
     * inside the hurt cooldown is refused, and a stronger one there only counts for the difference.
     * 钩子（血量模式开启、对局进行中）：到达 {@code applyDamage} 的原版伤害按每点十点折算，落在来源指明的部位上，原版血量不变。
     * 在 {@code applyDamage} 之前否决或改变原版伤害的逻辑依然有效：新玩家的加入保护会拒绝受击，受击冷却内的受击被拒绝，
     * 冷却内更强的一击只计入差值。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void vanillaDamageInARoundBecomesBodyDamage(TestContext context) {
        Round round = new Round(context, "hook_on");
        try {
            ServerPlayerEntity player = round.player;
            DamageSources sources = round.world.getDamageSources();
            round.begin(true);
            check(BodyDamageService.applies(player), "health mode on, playing and alive: the pool takes damage over");
            float health = player.getHealth();
            check(health == 20.0F, "a fresh player has " + health + " health");

            check(!player.damage(sources.fall(), 2.0F), "a player that just joined is protected");
            checkPool(round.body, "a hit during the join protection", 35, 85, 70, 60, 60, 65, 65, 20, 20);
            endJoinProtection(player);

            // A fall is shared 65 : 65 : 20 : 20 by the legs and the feet: 20 points are 8, 8, 2, 2, and the 10 points
            // of the difference below are 4, 4, 1, 1. / 摔落由双腿与双脚按 65 : 65 : 20 : 20 分担：20 点为 8、8、2、2，
            // 下面差值的 10 点为 4、4、1、1。
            check(player.damage(sources.fall(), 2.0F), "a 2-point fall hurts");
            checkPool(round.body, "a 2-point fall", 35, 85, 70, 60, 60, 57, 57, 18, 18);
            check(!player.damage(sources.fall(), 2.0F), "the same fall inside the hurt cooldown is refused");
            checkPool(round.body, "the same fall inside the hurt cooldown", 35, 85, 70, 60, 60, 57, 57, 18, 18);
            player.damage(sources.fall(), 3.0F);
            checkPool(round.body, "a 3-point fall inside the cooldown of a 2-point one",
                    35, 85, 70, 60, 60, 53, 53, 17, 17);

            round.body.restoreAll();
            Entity anvil = create(EntityType.FALLING_BLOCK, round.world);
            anvil.setPosition(round.feet.x, round.feet.y + 3.0, round.feet.z);
            hit(player, sources.fallingAnvil(anvil), 2.0F);
            checkPool(round.body, "a 2-point anvil", 15, 85, 70, 60, 60, 65, 65, 20, 20);

            round.body.restoreAll();
            hit(player, sources.generic(), 2.0F);
            checkPool(round.body, "2 points of generic damage", 34, 81, 67, 58, 58, 62, 62, 19, 19);

            round.body.restoreAll();
            hit(player, sources.onFire(), 1.0F);
            check(round.body.totalHealth() == 470, "1 point of burning leaves " + round.body.totalHealth());
            for (BodyPart part : BodyPart.values()) {
                check(part.maxHealth() - round.body.health(part) <= 2, "burning is spread over the whole body, but the "
                        + part.id() + " is at " + round.body.health(part));
            }

            ZombieEntity striker = create(EntityType.ZOMBIE, round.world);
            DamageSource strike = aimedStrike(sources, striker);
            round.body.restoreAll();
            aim(striker, round.feet, 2 * PX, 28 * PX, 28 * PX);
            hit(player, strike, 2.0F);
            checkPool(round.body, "a 2-point strike at the head", 15, 85, 70, 60, 60, 65, 65, 20, 20);
            round.body.restoreAll();
            aim(striker, round.feet, 2 * PX, 28 * PX, 6 * PX);
            hit(player, strike, 2.0F);
            checkPool(round.body, "a 2-point strike at the left leg", 35, 85, 70, 60, 60, 45, 65, 20, 20);

            // Whatever the amount, the pool has taken the damage over. / 无论伤害量多少，血量池都已接管这次伤害。
            round.body.restoreAll();
            check(BodyDamageService.onVanillaDamage(player, sources.generic(), 0.0F)
                            && BodyDamageService.onVanillaDamage(player, sources.generic(), Float.NaN),
                    "no damage is still taken over");
            checkPool(round.body, "no damage", 35, 85, 70, 60, 60, 65, 65, 20, 20);

            check(player.getHealth() == health, "vanilla health moved in a round: " + player.getHealth());
            check(!round.game.isPlayerDead(player.getUuid()), "nothing here was lethal");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * Armour in a round counts once (owner 2026-12-01: armour is vanilla armour). Health mode off: Wathe keeps vanilla
     * health, the pool is untouched, and an anvil on an iron helmet wears it as vanilla does ({@code damageHelmet},
     * max(1, 2 / 4) = 1). Health mode on: vanilla takes its quarter off a helmeted head first (2 to 1.5), the pool
     * reads the helmet's own attributes (2 armour, 15 on the head) and lets 0.43 of 15 points through, 6, and only
     * body damage wears it, round(1.5) = 2, vanilla's 1 being kept off; a DLC mask is worn by body damage alone
     * either way. An arrow at rest strikes the abdomen behind a diamond chestplate (8 / 2, 20 armour and 6 toughness
     * in the chest slot): 0.2229 of 20 points, 4, and a wear of 2; vanilla's own reduction and {@code damageArmor}
     * never run, since the hook cancels {@code applyDamage}. Vanilla health never moves.
     * 对局中护甲只计一次（负责人 2026-12-01：护甲即原版护甲）。血量模式关闭：Wathe 保持原版血量，血量池不变，铁砧砸在铁头盔上时
     * 按原版方式损耗它（{@code damageHelmet}，max(1, 2 / 4) = 1）。血量模式开启：原版先对戴着头部物品的头减去四分之一（2 变为
     * 1.5），血量池读取头盔自身的属性（2 护甲，头部为 15），15 点中通过 0.43，即 6 点，且只有部位伤害会损耗它，round(1.5) = 2，
     * 原版的 1 点被挡下；DLC 面具无论如何都只由部位伤害损耗。静止的箭击中钻石胸甲（8 / 2，在胸部槽为 20 护甲、6 韧性）后的腹部：
     * 20 点通过 0.2229，即 4 点，损耗 2 点；原版自身的减免与 {@code damageArmor} 从不执行，因为钩子取消了 {@code applyDamage}。
     * 原版血量始终不变。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void armourInARoundIsCountedOnce(TestContext context) {
        Round round = new Round(context, "armour_once");
        try {
            ServerPlayerEntity player = round.player;
            DamageSources sources = round.world.getDamageSources();
            endJoinProtection(player);
            Entity anvil = create(EntityType.FALLING_BLOCK, round.world);
            anvil.setPosition(round.feet.x, round.feet.y + 3.0, round.feet.z);
            ItemStack helmet = new ItemStack(Items.IRON_HELMET);
            player.equipStack(EquipmentSlot.HEAD, helmet);

            round.begin(false);
            hit(player, sources.fallingAnvil(anvil), 2.0F);
            checkPool(round.body, "an anvil with health mode off", 35, 85, 70, 60, 60, 65, 65, 20, 20);
            check(helmet.getDamage() == 1, "vanilla wore the helmet by " + helmet.getDamage() + ", expected 1");

            round.mode.setEnabled(true);
            helmet.setDamage(0);
            hit(player, sources.fallingAnvil(anvil), 2.0F);
            checkPool(round.body, "a 2-point anvil on an iron helmet", 29, 85, 70, 60, 60, 65, 65, 20, 20);
            check(helmet.getDamage() == 2, "the helmet lost " + helmet.getDamage() + ", expected body damage's 2 alone");

            ItemStack mask = new ItemStack(SparkDlcItems.cqcmMask());
            player.equipStack(EquipmentSlot.HEAD, mask);
            round.mode.setEnabled(false);
            hit(player, sources.fallingAnvil(anvil), 2.0F);
            check(mask.getDamage() == 0, "vanilla wore the mask by " + mask.getDamage());
            round.mode.setEnabled(true);
            round.body.restoreAll();
            hit(player, sources.fallingAnvil(anvil), 2.0F);
            check(mask.getDamage() == 2, "the mask lost " + mask.getDamage() + ", expected body damage's 2 alone");

            player.equipStack(EquipmentSlot.HEAD, ItemStack.EMPTY);
            ItemStack chestplate = new ItemStack(Items.DIAMOND_CHESTPLATE);
            player.equipStack(EquipmentSlot.CHEST, chestplate);
            round.body.restoreAll();
            ArrowEntity arrow = create(EntityType.ARROW, round.world);
            Vec3d middle = player.getBoundingBox().getCenter();
            arrow.setPosition(middle.x - STRIKE_DISTANCE, middle.y - arrow.getHeight() / 2.0, middle.z);
            hit(player, sources.arrow(arrow, null), 2.0F);
            checkPool(round.body, "a 2-point arrow at the abdomen behind a diamond chestplate",
                    35, 85, 66, 60, 60, 65, 65, 20, 20);
            check(chestplate.getDamage() == 2, "the chestplate lost " + chestplate.getDamage() + ", expected 2");

            check(player.getHealth() == 20.0F, "vanilla health moved in a round: " + player.getHealth());
            check(!round.game.isPlayerDead(player.getUuid()), "nothing here was lethal");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * Protection enchantments in health mode (owner 2026-12-01), as vanilla's enchantment step: one whole-body factor
     * 1 − min(20, protection) / 25 on the body points, after the armour, boots included; the armour formula and the
     * wear keep the vanilla amount. Protection IV on boots alone (protection 4, 0.84): a 2-point arrow at the abdomen
     * is 1.68, 17 points instead of 20, and the boots do not wear. A 10-point arrow behind a diamond chestplate that
     * carries Protection IV: 8.4, 84 points, through the chestplate's 0.3143 at the vanilla 10 (not 8.4), 26 instead
     * of 31, and a wear of 10. Feather Falling IV on the boots (12, 0.52) on a 4-point fall, which bypasses armour:
     * 2.08, 21 points on the legs and feet instead of 40. Blast Protection IV (8, 0.68) on a 2-point blast at the
     * chest: 1.36, 14. A sonic boom (BYPASSES_ENCHANTMENTS) and a hit that meets no armour by design are not reduced.
     * Vanilla health never moves.
     * 血量模式下的保护类附魔（所有者 2026-12-01），与原版附魔步骤一致：在护甲之后，对部位伤害点数乘以一个全身系数
     * 1 − min(20, 保护值) / 25，靴子也算；护甲公式与损耗看到的仍是原版数值。只有靴子带保护 IV（保护值 4，0.84）：射向腹部的
     * 2 点箭为 1.68，即 17 点而非 20 点，靴子不损耗。带保护 IV 的钻石胸甲后的 10 点箭：8.4，即 84 点，再乘以胸甲在原版 10
     * （而非 8.4）下的 0.3143，得 26 而非 31，损耗 10。靴子带摔落缓冲 IV（12，0.52）时 4 点摔落（无视护甲）：2.08，双腿与双脚共
     * 21 点而非 40 点。爆炸保护 IV（8，0.68）下落在胸部的 2 点爆炸：1.36，即 14 点。音爆（BYPASSES_ENCHANTMENTS）与按设计
     * 不经过护甲的受击不被减免。原版血量始终不变。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void protectionEnchantmentsReduceBodyDamage(TestContext context) {
        Round round = new Round(context, "enchanted");
        try {
            ServerPlayerEntity player = round.player;
            DamageSources sources = round.world.getDamageSources();
            endJoinProtection(player);
            round.begin(true);
            Vec3d middle = player.getBoundingBox().getCenter();

            ItemStack boots = enchanted(round.world, Items.IRON_BOOTS, Enchantments.PROTECTION, 4);
            player.equipStack(EquipmentSlot.FEET, boots);
            ArrowEntity arrow = create(EntityType.ARROW, round.world);
            arrow.setPosition(middle.x - STRIKE_DISTANCE, middle.y - arrow.getHeight() / 2.0, middle.z);
            hit(player, sources.arrow(arrow, null), 2.0F);
            checkPool(round.body, "a 2-point arrow at the abdomen with Protection IV boots",
                    35, 85, 53, 60, 60, 65, 65, 20, 20);
            check(boots.getDamage() == 0, "the boots wore by " + boots.getDamage());

            round.body.restoreAll();
            ItemStack chestplate = enchanted(round.world, Items.DIAMOND_CHESTPLATE, Enchantments.PROTECTION, 4);
            player.equipStack(EquipmentSlot.FEET, ItemStack.EMPTY);
            player.equipStack(EquipmentSlot.CHEST, chestplate);
            hit(player, sources.arrow(arrow, null), 10.0F);
            checkPool(round.body, "a 10-point arrow behind a Protection IV diamond chestplate",
                    35, 85, 44, 60, 60, 65, 65, 20, 20);
            check(chestplate.getDamage() == 10, "the chestplate lost " + chestplate.getDamage() + ", expected 10");

            round.body.restoreAll();
            player.equipStack(EquipmentSlot.CHEST, ItemStack.EMPTY);
            player.equipStack(EquipmentSlot.FEET,
                    enchanted(round.world, Items.IRON_BOOTS, Enchantments.FEATHER_FALLING, 4));
            hit(player, sources.fall(), 4.0F);
            int[] fell = values(round.body);
            check(total(fell) == total(fullPool()) - 21 && fell[BodyPart.HEAD.ordinal()] == 35
                            && fell[BodyPart.CHEST.ordinal()] == 85,
                    "a 4-point fall with Feather Falling IV takes 21 from the legs and feet: " + Arrays.toString(fell));

            round.body.restoreAll();
            player.equipStack(EquipmentSlot.FEET,
                    enchanted(round.world, Items.IRON_BOOTS, Enchantments.BLAST_PROTECTION, 4));
            float[] blast = new float[BodyPart.values().length];
            blast[BodyPart.CHEST.ordinal()] = 2.0F;
            BodyDamageService.damageEachPartThroughArmor(player, blast, sources.explosion(null, null), null,
                    GameConstants.DeathReasons.VANILLA_DEATH, () -> { });
            checkPool(round.body, "a 2-point blast at the chest with Blast Protection IV",
                    35, 71, 70, 60, 60, 65, 65, 20, 20);

            round.body.restoreAll();
            player.equipStack(EquipmentSlot.FEET, enchanted(round.world, Items.IRON_BOOTS, Enchantments.PROTECTION, 4));
            BodyDamageService.damageThroughArmor(player, EnumSet.of(BodyPart.CHEST), 2.0F, sources.sonicBoom(arrow),
                    null, GameConstants.DeathReasons.VANILLA_DEATH);
            BodyDamageService.damage(player, EnumSet.of(BodyPart.HEAD), 20, null,
                    GameConstants.DeathReasons.VANILLA_DEATH);
            checkPool(round.body, "a sonic boom and an unarmoured hit beside Protection IV",
                    15, 65, 70, 60, 60, 65, 65, 20, 20);

            check(player.getHealth() == 20.0F, "vanilla health moved in a round: " + player.getHealth());
            check(!round.game.isPlayerDead(player.getUuid()), "nothing here was lethal");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * Nothing changes where the pool does not apply. Health mode off in a round: the pool is untouched and vanilla
     * health does not move either (Wathe's own cancel). Health mode on, but no round, no role, or a player the round
     * counts as dead: the pool is untouched and vanilla health drops as usual.
     * 血量池不适用之处一切照旧。对局中血量模式关闭：血量池不变，原版血量同样不变（Wathe 自身的取消）。血量模式开启，但没有对局、
     * 没有身份、或玩家已被对局记为死亡：血量池不变，原版血量照常下降。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void withoutHealthModeOrOutsideARoundThePoolIsUntouched(TestContext context) {
        Round round = new Round(context, "hook_off");
        try {
            ServerPlayerEntity player = round.player;
            DamageSources sources = round.world.getDamageSources();
            endJoinProtection(player);
            Entity anvil = create(EntityType.FALLING_BLOCK, round.world);

            round.begin(false);
            check(!BodyDamageService.applies(player), "health mode off: the pool does not apply");
            check(!BodyDamageService.onVanillaDamage(player, sources.fall(), 2.0F), "health mode off: not taken over");
            hit(player, sources.fall(), 2.0F);
            hit(player, sources.fallingAnvil(anvil), 2.0F);
            hit(player, sources.generic(), 2.0F);
            checkPool(round.body, "health mode off in a round", 35, 85, 70, 60, 60, 65, 65, 20, 20);
            check(player.getHealth() == 20.0F, "Wathe keeps vanilla health in a round: " + player.getHealth());

            // The same round with the switch on, for a player it counts as dead, then for one without a role.
            // 同一对局、开关开启：先是被记为死亡的玩家，再是没有身份的玩家。
            round.mode.setEnabled(true);
            check(BodyDamageService.applies(player), "health mode on in the round: the pool applies");
            round.game.markPlayerDead(player.getUuid());
            check(!BodyDamageService.applies(player), "a dead player: the pool does not apply");
            hit(player, sources.fall(), 2.0F);
            checkPool(round.body, "a dead player in a round", 35, 85, 70, 60, 60, 65, 65, 20, 20);
            check(player.getHealth() == 18.0F, "a dead player's vanilla health after a 2-point fall: "
                    + player.getHealth());
            round.revive();
            round.game.getRoles().remove(player.getUuid());
            check(!BodyDamageService.applies(player), "a player without a role: the pool does not apply");
            hit(player, sources.generic(), 2.0F);
            checkPool(round.body, "a player without a role in a round", 35, 85, 70, 60, 60, 65, 65, 20, 20);
            check(player.getHealth() == 16.0F, "vanilla health after 2 more points without a role: "
                    + player.getHealth());

            round.end();
            round.enlist(player, WatheRoles.CIVILIAN);
            check(HealthModeComponent.isEnabled(round.world) && !round.game.isRunning(), "health mode on, no round");
            check(!BodyDamageService.applies(player), "outside a round: the pool does not apply");
            check(!BodyDamageService.onVanillaDamage(player, sources.fall(), 2.0F), "outside a round: not taken over");
            hit(player, sources.fall(), 2.0F);
            check(player.getHealth() == 14.0F, "vanilla health after a 2-point fall outside a round: "
                    + player.getHealth());
            hit(player, sources.fallingAnvil(anvil), 2.0F);
            check(player.getHealth() == 12.0F, "vanilla health after a 2-point anvil outside a round: "
                    + player.getHealth());
            checkPool(round.body, "health mode on outside a round", 35, 85, 70, 60, 60, 65, 65, 20, 20);
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * Lethal damage through the hook: legs and feet brought to zero, and their overflow, do not kill; a head brought to
     * zero by an anvil, or a chest by a strike, makes Wathe mark the player dead, leave a body with the death reason
     * {@code wathe:vanilla_death}, and move the player to spectator, with vanilla health untouched.
     * 经由钩子的致命伤害：双腿与双脚归零及其溢出不会致死；被铁砧砸到归零的头部、或被直接命中打到归零的胸部，会让 Wathe 把玩家记为
     * 死亡、留下死因为 {@code wathe:vanilla_death} 的尸体，并把玩家设为旁观者，而原版血量不变。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aVitalPartBroughtToZeroKillsThroughWathe(TestContext context) {
        for (BodyPart vital : List.of(BodyPart.HEAD, BodyPart.CHEST)) {
            Round round = new Round(context, "lethal_" + vital.id());
            try {
                ServerPlayerEntity player = round.player;
                DamageSources sources = round.world.getDamageSources();
                endJoinProtection(player);
                round.begin(true);

                // 130 points shared 65 : 65 : 20 : 20 are 50, 50, 15, 15. The 50 points of the next fall are 19, 19, 6,
                // 6: the legs take 15 each and pass 4 each on, the feet take 5 each and pass round(1 × 0.2) = 0, so 8
                // overflow to the rest and 48 land in all.
                // 130 点按 65 : 65 : 20 : 20 分担为 50、50、15、15。下一次摔落的 50 点为 19、19、6、6：双腿各吸收 15 点、各传出
                // 4 点，双脚各吸收 5 点、各传出 round(1 × 0.2) = 0 点，因此 8 点溢出到其余部位，共落下 48 点。
                hit(player, sources.fall(), 13.0F);
                checkPool(round.body, "a 13-point fall", 35, 85, 70, 60, 60, 15, 15, 5, 5);
                hit(player, sources.fall(), 5.0F);
                check(round.body.totalHealth() == BodyHealthRules.TOTAL_MAX - 130 - 48
                        && round.body.health(BodyPart.HEAD) > 0 && round.body.health(BodyPart.CHEST) > 0,
                        "a 5-point fall that empties legs and feet overflows: " + Arrays.toString(values(round.body)));
                check(!round.game.isPlayerDead(player.getUuid()) && round.bodies().isEmpty() && !player.isSpectator(),
                        "legs and feet at zero do not kill");

                round.body.restoreAll();
                if (vital == BodyPart.HEAD) {
                    Entity anvil = create(EntityType.FALLING_BLOCK, round.world);
                    hit(player, sources.fallingAnvil(anvil), 3.4F);
                    checkPool(round.body, "a 3.4-point anvil", 1, 85, 70, 60, 60, 65, 65, 20, 20);
                    check(!round.game.isPlayerDead(player.getUuid()), "a head at 1 does not kill");
                    hit(player, sources.fallingAnvil(anvil), 0.1F);
                } else {
                    ZombieEntity striker = create(EntityType.ZOMBIE, round.world);
                    DamageSource strike = aimedStrike(sources, striker);
                    aim(striker, round.feet, 2 * PX, 28 * PX, 20 * PX);
                    hit(player, strike, 8.4F);
                    checkPool(round.body, "an 8.4-point strike at the chest", 35, 1, 70, 60, 60, 65, 65, 20, 20);
                    check(!round.game.isPlayerDead(player.getUuid()), "a chest at 1 does not kill");
                    hit(player, strike, 0.1F);
                }

                check(round.game.isPlayerDead(player.getUuid()), "a " + vital.id() + " at zero: Wathe marks the player"
                        + " dead (pool " + Arrays.toString(values(round.body)) + ")");
                check(!GameFunctions.isPlayerPlayingAndAlive(player) && player.isSpectator(),
                        "the dead player left the round as a spectator");
                List<PlayerBodyEntity> bodies = round.bodies();
                check(bodies.size() == 1, "the death leaves one body: " + bodies.size());
                check(GameConstants.DeathReasons.VANILLA_DEATH.equals(bodies.get(0).getDeathReason()),
                        "the body's death reason: " + bodies.get(0).getDeathReason());
                // A committed death restores the pool (BodyHealthService). / 落定的死亡会恢复血量池（BodyHealthService）。
                checkPool(round.body, "the pool after the death", 35, 85, 70, 60, 60, 65, 65, 20, 20);
                check(player.getHealth() == 20.0F, "vanilla health after the death: " + player.getHealth());
            } finally {
                round.restore();
            }
        }
        context.complete();
    }

    /**
     * A committed death restores the pool; a kill that is taken back in a round rolls its blow back; outside a round
     * a kill leaves the vital part at zero. Outside a round Wathe's kill does nothing: nobody dies, the player is
     * not playing and alive, and the head stays at zero. In the round, any further damage to that pool kills, and
     * the death fills every part again. A kill that Wathe's psycho armour absorbs leaves the player alive and the
     * pool as it was before the blow (a blow that was cancelled did not happen): a scratch afterwards only wounds,
     * and the same blow again, with the armour gone, is the death.
     * 落定的死亡会恢复血量池；对局中被取消的击杀会让那一击回滚；对局之外的击杀让要害部位停留在零。对局之外 Wathe 的击杀不做任何
     * 事：无人死亡，玩家并非在局中存活，头部停留在零。进入对局后，对该血量池的任何后续伤害都会击杀，而死亡会重新补满所有部位。
     * 被 Wathe 的狂暴护甲吸收的击杀让玩家存活，血量池恢复为这一击之前的状态（被取消的一击等于没有发生）：之后的轻微伤害只会
     * 造成受伤，而护甲耗尽后同样的一击即为死亡。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aCommittedDeathRestoresThePoolAndAKillTakenBackRollsTheBlowBack(TestContext context) {
        Round round = new Round(context, "commit");
        try {
            ServerPlayerEntity player = round.player;
            UUID uuid = player.getUuid();
            round.mode.setEnabled(true);

            // Not committed: no round, so the player is not playing and alive. / 未落定：没有对局，玩家并非在局中存活。
            check(!round.game.isRunning() && !GameFunctions.isPlayerPlayingAndAlive(player), "no round is running");
            check(BodyDamageService.damage(player, HEAD, 35, null, GameConstants.DeathReasons.VANILLA_DEATH)
                    == AttackOutcome.LETHAL, "emptying the head is lethal outside a round too");
            checkPool(round.body, "a kill outside a round", 0, 85, 70, 60, 60, 65, 65, 20, 20);
            check(!round.game.isPlayerDead(uuid) && round.bodies().isEmpty() && !player.isSpectator(),
                    "a kill outside a round kills nobody");
            check(BodyDamageService.damage(player, LEGS, 2, null, GameConstants.DeathReasons.VANILLA_DEATH)
                    == AttackOutcome.LETHAL, "a pool with the head at zero stays lethal");
            checkPool(round.body, "a second kill outside a round", 0, 85, 70, 60, 60, 64, 64, 20, 20);
            check(!round.game.isPlayerDead(uuid), "the second kill outside a round kills nobody either");

            // Committed: the same pool in a round; one point anywhere tries again and kills.
            // 落定：同一血量池进入对局；任意部位的一点伤害都会再次尝试并击杀。
            round.begin(true);
            check(BodyDamageService.damage(player, LEFT_ARM, 1, null, GameConstants.DeathReasons.VANILLA_DEATH)
                    == AttackOutcome.LETHAL, "one more point on a pool with the head at zero is lethal");
            check(round.game.isPlayerDead(uuid), "in a round the kill is committed");
            checkPool(round.body, "the pool after a committed death", 35, 85, 70, 60, 60, 65, 65, 20, 20);
            check(round.bodies().size() == 1, "the committed death leaves a body: " + round.bodies().size());

            // Brought back into the round, then a kill that the psycho armour absorbs. The blow is environment
            // damage (no weapon, nobody answers for it), which the shields are not asked about, so the armour meets
            // it at the kill: a hit offered to shields would be absorbed by it before landing (ShieldHitGameTest).
            // 回到对局中，然后是一次被狂暴护甲吸收的击杀。这一击是环境伤害（没有武器、无人负责），不会就它询问护盾，因此护甲在
            // 击杀时才遇到它：交给护盾的受击会在落下之前就被护甲吸收（ShieldHitGameTest）。
            round.revive();
            player.changeGameMode(GameMode.SURVIVAL);
            check(GameFunctions.isPlayerPlayingAndAlive(player), "the revived player is playing and alive again");
            PlayerPsychoComponent psycho = PlayerPsychoComponent.KEY.get(player);
            psycho.psychoTicks = 200;
            psycho.armour = 1;
            check(BodyDamageService.land(BodyHit.of(player, player.getDamageSources().generic(), null,
                    GameConstants.DeathReasons.VANILLA_DEATH).unarmored(CHEST, 85).withoutWeapon().build())
                    == AttackOutcome.KILL_TAKEN_BACK, "emptying the chest is lethal, and that kill is taken back");
            check(psycho.getArmour() == 0, "the psycho armour absorbed the kill: " + psycho.getArmour());
            check(!round.game.isPlayerDead(uuid) && round.bodies().isEmpty(), "an absorbed kill kills nobody");
            checkPool(round.body, "a blow whose kill was taken back did not happen",
                    35, 85, 70, 60, 60, 65, 65, 20, 20);
            check(BodyDamageService.damage(player, LEGS, 1, null, GameConstants.DeathReasons.VANILLA_DEATH)
                    == AttackOutcome.WOUNDED, "a later scratch only wounds");
            check(!round.game.isPlayerDead(uuid), "a scratch after a kill that was taken back kills nobody");
            checkPool(round.body, "a scratch on the legs", 35, 85, 70, 60, 60, 64, 65, 20, 20);
            check(BodyDamageService.damage(player, CHEST, 85, null, GameConstants.DeathReasons.VANILLA_DEATH)
                    == AttackOutcome.LETHAL, "emptying the chest again is lethal");
            check(round.game.isPlayerDead(uuid), "with the armour gone the same blow kills");
            checkPool(round.body, "the pool after the second committed death",
                    35, 85, 70, 60, 60, 65, 65, 20, 20);
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * A player's lowered maximum holds on a real server player in a round: a whole-body hit is shared by the current
     * maxima ({@code 35 : 85 : 70 : 30 : 60 : 65 : 65 : 20 : 20} with a 30-point left arm), a kill the psycho armour
     * takes back rolls the blow back within those maxima, a heal stops at them, and a committed death restores every
     * maximum with the health ({@code restoreAll}).
     * 降低的上限在对局中的真实服务端玩家身上保持有效：全身受击按当前上限分担（左臂上限 30 时为
     * {@code 35 : 85 : 70 : 30 : 60 : 65 : 65 : 20 : 20}），被狂暴护甲取消的击杀在这些上限内回滚，治疗止于上限，已生效的死亡连同血量
     * 一起恢复全部上限（{@code restoreAll}）。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aLoweredMaximumHoldsThroughHitsRollbackAndDeath(TestContext context) {
        Round round = new Round(context, "maxima");
        try {
            ServerPlayerEntity player = round.player;
            round.begin(true);
            round.body.setMaxHealth(BodyPart.LEFT_ARM, 30);
            checkPool(round.body, "a 30-point left arm", 35, 85, 70, 30, 60, 65, 65, 20, 20);
            check(BodyDamageService.damage(player, EVERY_PART, 41, null, GameConstants.DeathReasons.VANILLA_DEATH)
                    == AttackOutcome.WOUNDED, "41 on the whole body wounds");
            checkPool(round.body, "41 shared by the current maxima", 32, 77, 64, 27, 55, 59, 59, 18, 18);

            PlayerPsychoComponent psycho = PlayerPsychoComponent.KEY.get(player);
            psycho.psychoTicks = 200;
            psycho.armour = 1;
            check(BodyDamageService.land(BodyHit.of(player, player.getDamageSources().generic(), null,
                    GameConstants.DeathReasons.VANILLA_DEATH).unarmored(CHEST, 85).withoutWeapon().build())
                    == AttackOutcome.KILL_TAKEN_BACK, "emptying the chest is lethal, and that kill is taken back");
            checkPool(round.body, "the blow rolled back", 32, 77, 64, 27, 55, 59, 59, 18, 18);
            check(round.body.maxHealth(BodyPart.LEFT_ARM) == 30, "the rollback keeps the lowered maximum");

            check(round.body.heal(BodyPart.LEFT_ARM, 10) == 3 && round.body.heal(BodyPart.HEAD, 10) == 3,
                    "a heal stops at the current maximum");
            checkPool(round.body, "after the heals", 35, 77, 64, 30, 55, 59, 59, 18, 18);

            check(BodyDamageService.damage(player, CHEST, 85, null, GameConstants.DeathReasons.VANILLA_DEATH)
                    == AttackOutcome.LETHAL && round.game.isPlayerDead(player.getUuid()), "emptying the chest kills");
            checkPool(round.body, "the pool after the death", 35, 85, 70, 60, 60, 65, 65, 20, 20);
            check(round.body.maxHealth(BodyPart.LEFT_ARM) == 60
                            && round.body.totalMaxHealth() == BodyHealthRules.TOTAL_MAX,
                    "a committed death restores the maxima");
        } finally {
            round.body.restoreAll();
            round.restore();
        }
        context.complete();
    }

    /**
     * A player's hit goes through the hook like any other direct hit, and the attacking player is the killer of the
     * death it causes: Wathe reloads the killer's spent derringer on a kill, and only a kill that names a killer does.
     * 玩家的攻击与其他直接命中一样经过钩子，且由此造成的死亡以攻击者为击杀者：Wathe 会在击杀时为击杀者重新装填打空的德林加
     * 手枪，而只有指明了击杀者的击杀才会如此。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theAttackingPlayerIsTheKillerOfTheDeath(TestContext context) {
        Round round = new Round(context, "killer_victim");
        try {
            ServerPlayerEntity victim = round.player;
            ServerPlayerEntity attacker = newPlayer(context, "killer_striker");
            endJoinProtection(victim);
            round.begin(true);
            round.enlist(attacker, WatheRoles.KILLER);
            // Vanilla refuses a player's hit on a server without PvP. / 未开启 PvP 的服务器上，原版会拒绝玩家的攻击。
            round.world.getServer().setPvpEnabled(true);
            ItemStack derringer = new ItemStack(WatheItems.DERRINGER);
            derringer.set(WatheDataComponentTypes.USED, true);
            attacker.getInventory().setStack(0, derringer);

            DamageSource punch = round.world.getDamageSources().playerAttack(attacker);
            aim(attacker, round.feet, 2 * PX, 28 * PX, 28 * PX);
            hit(victim, punch, 3.4F);
            checkPool(round.body, "a player's 3.4-point hit at the head", 1, 85, 70, 60, 60, 65, 65, 20, 20);
            check(!round.game.isPlayerDead(victim.getUuid()) && Boolean.TRUE.equals(derringer.get(
                    WatheDataComponentTypes.USED)), "a head at 1: nobody died and nothing was reloaded");
            hit(victim, punch, 0.1F);
            check(round.game.isPlayerDead(victim.getUuid()), "a player's hit that empties the head kills");
            checkPool(round.body, "the pool after the death", 35, 85, 70, 60, 60, 65, 65, 20, 20);
            check(Boolean.FALSE.equals(derringer.get(WatheDataComponentTypes.USED)),
                    "the attacker is the killer: Wathe reloaded its derringer, but USED is "
                            + derringer.get(WatheDataComponentTypes.USED));
            check(!round.game.isPlayerDead(attacker.getUuid()) && victim.getHealth() == 20.0F,
                    "the attacker lives and vanilla health did not move");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * A faked running round around one fresh server player. Nothing global is touched before {@link #begin}; and
     * {@link #restore} puts back everything a test may have changed: the round status, the role, profile and death of
     * every player it enlisted, the psycho counter, the health-mode switch, the round clock (a civilian's death adds
     * time to it), the server's PvP switch and the bodies the deaths left.
     * 围绕一名新建服务端玩家伪造的进行中对局。在 {@link #begin} 之前不触碰任何全局状态；{@link #restore} 会把测试可能改动的
     * 一切恢复原状：对局状态、每名被编入对局的玩家的身份、档案与死亡记录、狂暴计数、血量模式开关、对局时钟（平民死亡会给它
     * 加时间）、服务器的 PvP 开关，以及死亡留下的尸体。
     */
    private static final class Round {
        final ServerWorld world;
        final GameWorldComponent game;
        final HealthModeComponent mode;
        final ServerPlayerEntity player;
        final BodyHealthComponent body;
        final Vec3d feet;
        private final GameTimeComponent clock;
        private final GameWorldComponent.GameStatus statusBefore;
        private final boolean modeBefore;
        private final int timeBefore;
        private final int psychosBefore;
        private final boolean pvpBefore;
        private final List<UUID> enlisted = new ArrayList<>();

        Round(TestContext context, String name) {
            world = context.getWorld();
            game = GameWorldComponent.KEY.get(world);
            mode = HealthModeComponent.KEY.get(world.getServer().getScoreboard());
            clock = GameTimeComponent.KEY.get(world);
            statusBefore = game.getGameStatus();
            modeBefore = mode.isEnabled();
            timeBefore = clock.getTime();
            psychosBefore = game.getPsychosActive();
            pvpBefore = world.getServer().isPvpEnabled();
            player = newPlayer(context, name);
            feet = stand(context, player);
            body = BodyHealthComponent.KEY.get(player);
            // Wathe stops the game of every world when the server starts (SERVER_STARTED) and that STOPPING, which
            // counts as running, lasts the 60 ticks of its fade. A test that the runner starts inside them begins
            // from INACTIVE all the same; restore() puts the STOPPING back so that Wathe finishes its own stop.
            // Wathe 在服务器启动时（SERVER_STARTED）停止每个世界的对局，这个算作“进行中”的 STOPPING 会持续其 60 刻的淡出。
            // 被测试运行器安排在这段时间内开始的测试同样从 INACTIVE 起步；restore() 会把 STOPPING 放回去，让 Wathe
            // 完成它自己的停止流程。
            if (statusBefore == GameWorldComponent.GameStatus.STOPPING && game.getRoles().isEmpty()) {
                game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
            }
            check(!game.isRunning(), "no round runs when a test starts: " + statusBefore);
        }

        /** The player gets a role and the round runs. / 赋予玩家身份并让对局进入进行状态。 */
        void begin(boolean healthMode) {
            mode.setEnabled(healthMode);
            enlist(player, WatheRoles.CIVILIAN);
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            check(game.isRunning() && GameFunctions.isPlayerPlayingAndAlive(player),
                    "the faked round counts the player as playing and alive");
        }

        void end() {
            game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
        }

        /** Gives a player a role of the round. / 赋予某名玩家本局的一个身份。 */
        void enlist(ServerPlayerEntity member, Role role) {
            enlisted.add(member.getUuid());
            game.addRole(member, role);
        }

        /**
         * Takes the player back out of Wathe's dead set (Wathe has no method for it) and clears the bodies.
         * 把玩家移出 Wathe 的死亡名单（Wathe 没有对应的方法），并清除尸体。
         */
        void revive() {
            ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().remove(player.getUuid());
            bodies().forEach(Entity::discard);
        }

        List<PlayerBodyEntity> bodies() {
            UUID uuid = player.getUuid();
            return world.getEntitiesByClass(PlayerBodyEntity.class, new Box(feet, feet).expand(16.0),
                    corpse -> uuid.equals(corpse.getPlayerUuid()));
        }

        void restore() {
            if (game.getGameStatus() != statusBefore) {
                game.setGameStatus(statusBefore);
            }
            enlisted.add(player.getUuid());
            for (UUID member : enlisted) {
                game.getRoles().remove(member);
                game.getGameProfiles().remove(member);
                ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().remove(member);
            }
            revive();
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
     * A real server player that never joins the server: vulnerable like any player (Fabric's {@code FakePlayer} is
     * invulnerable to everything), with a connection that goes nowhere so that the packets a hit, a sync or a death
     * send have somewhere to go.
     * 一个从未加入服务器的真实服务端玩家：与任何玩家一样会受伤（Fabric 的 {@code FakePlayer} 对一切无敌），并带有一个不通向
     * 任何地方的连接，使受击、同步或死亡发出的数据包有处可去。
     */
    private static ServerPlayerEntity newPlayer(TestContext context, String name) {
        ServerWorld world = context.getWorld();
        UUID uuid = UUID.nameUUIDFromBytes(("sparkdlc-gametest-body-damage-" + name).getBytes(StandardCharsets.UTF_8));
        GameProfile profile = new GameProfile(uuid, name);
        ServerPlayerEntity player = new ServerPlayerEntity(world.getServer(), world, profile,
                SyncedClientOptions.createDefault());
        new DeafNetworkHandler(player);
        check(player.networkHandler != null && !player.isSpectator() && !player.isCreative(),
                "a new server player is connected and in survival");
        return player;
    }

    /**
     * Sends nothing. The constructor of its superclass makes it the player's handler.
     * 不发送任何数据。其父类构造函数会把它设为该玩家的处理器。
     */
    private static final class DeafNetworkHandler extends ServerPlayNetworkHandler {
        DeafNetworkHandler(ServerPlayerEntity player) {
            super(player.getServer(), new ClientConnection(NetworkSide.CLIENTBOUND), player,
                    ConnectedClientData.createDefault(player.getGameProfile(), false));
        }

        @Override
        public void send(Packet<?> packet, @Nullable PacketCallbacks callbacks) {
        }
    }

    /**
     * A server player refuses nearly all damage for its first 60 ticks, and this one is never ticked. The counter is
     * private and nothing public ends it, so the test ends it by name (the development run uses the names of the
     * source).
     * 服务端玩家在最初 60 刻内几乎拒绝一切伤害，而这个玩家从不被 tick。该计数器是私有的，也没有公开方法能结束它，因此测试按
     * 字段名把它归零（开发环境运行时使用源码中的名称）。
     */
    private static void endJoinProtection(ServerPlayerEntity player) {
        try {
            Field ticks = ServerPlayerEntity.class.getDeclaredField("joinInvulnerabilityTicks");
            ticks.setAccessible(true);
            ticks.setInt(player, 0);
        } catch (ReflectiveOperationException failure) {
            throw new GameTestException("cannot end the join protection of the test player: " + failure);
        }
    }

    // Keep the mob as the ray source. Crediting it as the attacker would zero generic damage on Peaceful.
    // 只用生物的视线定位命中部位。若同时把它记为攻击者，和平难度会将通用伤害降为零。
    private static DamageSource aimedStrike(DamageSources sources, LivingEntity striker) {
        return new DamageSource(sources.generic().getTypeRegistryEntry(), striker, null);
    }

    /**
     * One hit after the hurt cooldown of the previous one ran out (20 ticks in which vanilla refuses or shrinks a
     * hit; the test player is never ticked).
     * 在上一次受击的冷却结束之后的一次受击（冷却为 20 刻，其间原版会拒绝或削减受击；测试玩家从不被 tick）。
     */
    private static void hit(ServerPlayerEntity player, DamageSource source, float amount) {
        player.timeUntilRegen = 0;
        player.damage(source, amount);
    }

    /** Stands the player in the test structure, facing west. / 让玩家站在测试结构中，面朝西。 */
    private static Vec3d stand(TestContext context, ServerPlayerEntity player) {
        Vec3d feet = Vec3d.ofBottomCenter(context.getAbsolutePos(new BlockPos(1, 2, 1)));
        player.setPosition(feet);
        player.setYaw(VICTIM_YAW);
        player.setHeadYaw(VICTIM_YAW);
        player.bodyYaw = VICTIM_YAW;
        player.setPitch(0.0F);
        return feet;
    }

    /**
     * The point {@link #STRIKE_DISTANCE} in front of a victim standing at {@code feet}, that far to its left and
     * above its soles. / 位于站在 {@code feet} 处的受害者前方 {@link #STRIKE_DISTANCE}、偏左与高出脚底相应距离的点。
     */
    private static Vec3d inFrontOf(Vec3d feet, double left, double up) {
        return new Vec3d(feet.x - STRIKE_DISTANCE, feet.y + up, feet.z + left);
    }

    /**
     * Puts the striker's eyes {@link #STRIKE_DISTANCE} in front of the victim, {@code left} of its axis and
     * {@code eyeUp} above its soles, looking straight at the victim's plane and pitched so that the look passes the
     * body axis {@code targetUp} above the soles. A living entity looks along its head yaw.
     * 把攻击者的眼睛放在受害者前方 {@link #STRIKE_DISTANCE} 处，偏离其轴线 {@code left}、高出其脚底 {@code eyeUp}，正对受害者
     * 所在平面，并调整俯仰角，使视线在脚底以上 {@code targetUp} 处穿过身体轴线。生物沿其头部偏航角观察。
     */
    private static void aim(LivingEntity striker, Vec3d feet, double left, double eyeUp, double targetUp) {
        Vec3d eyes = inFrontOf(feet, left, eyeUp);
        striker.setPosition(eyes.x, eyes.y - striker.getStandingEyeHeight(), eyes.z);
        striker.setYaw(STRIKER_YAW);
        striker.setHeadYaw(STRIKER_YAW);
        // A positive pitch looks down. / 俯仰角为正表示向下看。
        striker.setPitch((float) Math.toDegrees(Math.atan2(eyeUp - targetUp, STRIKE_DISTANCE)));
        check(striker.getEyePos().distanceTo(eyes) < 1.0e-6, "the striker's eyes are where the test put them: "
                + striker.getEyePos() + " for " + eyes);
        Vec3d look = striker.getRotationVec(1.0F);
        check(look.x > 0.0 && Math.abs(look.z) < 1.0e-6, "the striker looks east at the victim: " + look);
    }

    /** A new {@code item} with {@code enchantment} at {@code level}. / 带有 {@code level} 级 {@code enchantment} 的新 {@code item}。 */
    private static ItemStack enchanted(ServerWorld world, Item item, RegistryKey<Enchantment> enchantment, int level) {
        ItemStack stack = new ItemStack(item);
        stack.addEnchantment(world.getRegistryManager().get(RegistryKeys.ENCHANTMENT).getEntry(enchantment)
                .orElseThrow(), level);
        return stack;
    }

    private static <T extends Entity> T create(EntityType<T> type, ServerWorld world) {
        T entity = type.create(world);
        if (entity == null) {
            throw new GameTestException("no " + type + " entity");
        }
        return entity;
    }

    private static void checkTargets(ServerPlayerEntity victim, DamageSource source, Set<BodyPart> expected,
            String what) {
        Set<BodyPart> targets = BodyDamageService.targetsOf(victim, source);
        check(targets.equals(expected), what + " lands on " + targets + ", expected " + expected);
    }

    private static void checkBodyDamage(float vanilla, int expected) {
        int damage = BodyDamageRules.fromVanilla(vanilla);
        check(damage == expected, vanilla + " vanilla damage is " + damage + " body points, expected " + expected);
    }

    /** A pool in {@link BodyPart} order. / 按 {@link BodyPart} 顺序给出的血量池。 */
    private static int[] pool(int head, int chest, int abdomen, int leftArm, int rightArm, int leftLeg, int rightLeg,
                              int leftFoot, int rightFoot) {
        return new int[] {head, chest, abdomen, leftArm, rightArm, leftLeg, rightLeg, leftFoot, rightFoot};
    }

    private static int[] fullPool() {
        return pool(35, 85, 70, 60, 60, 65, 65, 20, 20);
    }

    private static int total(int[] pool) {
        return Arrays.stream(pool).sum();
    }

    private static int[] values(BodyHealthComponent body) {
        int[] values = new int[BodyPart.values().length];
        for (BodyPart part : BodyPart.values()) {
            values[part.ordinal()] = body.health(part);
        }
        return values;
    }

    private static void checkPool(BodyHealthComponent body, String what, int... expected) {
        checkPool(values(body), what, expected);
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
