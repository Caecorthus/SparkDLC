package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.health.BodyArmorSlot;
import dev.caecorthus.sparkdlc.health.BodyDamageRules;
import dev.caecorthus.sparkdlc.health.BodyDamageService;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.BodyHealthRules;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.doctor4t.wathe.game.GameConstants;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.damage.DamageSources;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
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
import org.jetbrains.annotations.Nullable;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;

/**
 * The two feet of the body-health pool (owner 2026-12-01): ordinary non-vital parts of 20 each, a destroyed foot
 * passes on only {@link BodyDamageRules#DESTROYED_FOOT_OVERFLOW} of what it cannot absorb, a fall lands on both legs
 * and both feet, and boots protect the feet and wear for them. The hitboxes of the feet are
 * {@link BodyHitboxGameTest}'s. Every expected number is worked out by hand from the rules (sharing by maxima, the
 * largest remainders taking the points left, an earlier part winning a tie; vanilla's armour formula), as the
 * comments show, not read from the code under test.
 *
 * <p>The player is a plain {@code ServerPlayerEntity} that never joins and is in no round, as in
 * {@link BodyArmorGameTest}: the service entries used here are not gated, and no hit here is lethal.</p>
 *
 * 部位血量池的双脚（所有者 2026-12-01）：各 20 点的普通非要害部位；被打废的脚只把吸收不了的部分的
 * {@link BodyDamageRules#DESTROYED_FOOT_OVERFLOW} 传出去；摔落落在双腿与双脚上；靴子保护双脚并为其损耗。双脚的命中箱由
 * {@link BodyHitboxGameTest} 检验。所有期望数值都依据规则手工算出（按上限分担，剩余点数按余数从大到小分配，余数相同时靠前的
 * 部位优先；原版护甲公式），如注释所示，而非取自被测代码。
 *
 * <p>与 {@link BodyArmorGameTest} 一样，玩家是一个从未加入、也不在任何对局中的普通 {@code ServerPlayerEntity}：这里用到的
 * 服务入口不做开关判断，也没有任何致死的受击。</p>
 */
public final class BodyFootGameTest implements FabricGameTest {
    private static final Set<BodyPart> LEFT_FOOT = EnumSet.of(BodyPart.LEFT_FOOT);
    private static final Set<BodyPart> LEFT_ARM = EnumSet.of(BodyPart.LEFT_ARM);
    private static final Set<BodyPart> LEGS_AND_FEET =
            EnumSet.of(BodyPart.LEFT_LEG, BodyPart.RIGHT_LEG, BodyPart.LEFT_FOOT, BodyPart.RIGHT_FOOT);
    private static final Set<BodyPart> EVERY_PART = EnumSet.allOf(BodyPart.class);
    private static final float TOLERANCE = 1.0E-4F;

    /**
     * The feet are the last two parts, 20 each, not vital, and the pool is 480; only the feet pass on a fifth.
     * 双脚是最后两个部位，各 20 点，非要害，血量池为 480；只有双脚按五分之一向外传递。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theFeetAreTwoOrdinaryPartsOfTwenty(TestContext context) {
        BodyPart[] parts = BodyPart.values();
        check(parts.length == 9 && parts[7] == BodyPart.LEFT_FOOT && parts[8] == BodyPart.RIGHT_FOOT,
                "the feet are appended after the legs: " + Arrays.toString(parts));
        check(BodyPart.LEFT_FOOT.maxHealth() == 20 && BodyPart.RIGHT_FOOT.maxHealth() == 20, "a foot has 20");
        check(!BodyPart.LEFT_FOOT.vital() && !BodyPart.RIGHT_FOOT.vital(), "a foot is not vital");
        check(BodyHealthRules.TOTAL_MAX == 35 + 85 + 70 + 60 + 60 + 65 + 65 + 20 + 20 && BodyHealthRules.TOTAL_MAX == 480,
                "the pool is " + BodyHealthRules.TOTAL_MAX);
        check(BodyDamageRules.DESTROYED_FOOT_OVERFLOW == 0.2, "a destroyed foot passes on 0.2");
        for (BodyPart part : parts) {
            double expected = part == BodyPart.LEFT_FOOT || part == BodyPart.RIGHT_FOOT ? 0.2 : 1.0;
            check(BodyDamageRules.overflowFactor(part) == expected,
                    part.id() + " overflows at " + BodyDamageRules.overflowFactor(part));
        }
        check(BodyPart.byId("left_foot") == BodyPart.LEFT_FOOT && BodyPart.byId("right_foot") == BodyPart.RIGHT_FOOT,
                "the feet are named left_foot and right_foot");
        int[] pool = fullPool();
        pool[BodyPart.LEFT_FOOT.ordinal()] = 0;
        pool[BodyPart.RIGHT_FOOT.ordinal()] = 0;
        check(!BodyDamageRules.isLethal(pool), "two destroyed feet are not lethal");
        context.complete();
    }

    /**
     * Damage on a foot already at zero spreads at a fifth: 50 on it are 10 over the other eight parts (460 of
     * maxima). 10 × 35, 85, 70, 60, 60, 65, 65, 20 / 460 floors to 0, 1, 1, 1, 1, 1, 1, 0 (6), and the four points left
     * go to the largest remainders, chest 390, head 350, abdomen 240, right foot 200. applyEach is the same. The
     * rounding is to the nearest point: 2 pass on round(0.4) = 0, 3 and 7 pass on 1 (to the chest), 8 pass on 2.
     * 落在已归零的脚上的伤害按五分之一扩散：50 点即 10 点摊到其余八个部位（上限共 460）。10 × 35、85、70、60、60、65、65、20 /
     * 460 向下取整为 0、1、1、1、1、1、1、0（共 6），余下 4 点给余数最大者：胸 390、头 350、腹 240、右脚 200。applyEach 相同。
     * 取整为四舍五入：2 点传出 round(0.4) = 0，3 点与 7 点传出 1（给胸部），8 点传出 2。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aDestroyedFootSpreadsAFifthOfWhatLandsOnIt(TestContext context) {
        int[] pool = fullPool();
        pool[BodyPart.LEFT_FOOT.ordinal()] = 0;
        int absorbed = BodyDamageRules.apply(pool, LEFT_FOOT, 50);
        check(absorbed == 10, "50 on a destroyed foot: the pool absorbed " + absorbed);
        checkPool(pool, "50 on a destroyed foot", 34, 83, 68, 59, 59, 64, 64, 0, 19);

        pool = fullPool();
        pool[BodyPart.LEFT_FOOT.ordinal()] = 0;
        absorbed = BodyDamageRules.applyEach(pool, onEach(BodyPart.LEFT_FOOT, 50));
        check(absorbed == 10, "50 on a destroyed foot, each part its own: the pool absorbed " + absorbed);
        checkPool(pool, "50 on a destroyed foot, each part its own", 34, 83, 68, 59, 59, 64, 64, 0, 19);

        int[][] small = {{2, 0, 85}, {3, 1, 84}, {7, 1, 84}, {8, 2, 84}};
        for (int[] row : small) {
            pool = fullPool();
            pool[BodyPart.LEFT_FOOT.ordinal()] = 0;
            absorbed = BodyDamageRules.apply(pool, LEFT_FOOT, row[0]);
            check(absorbed == row[1] && pool[BodyPart.CHEST.ordinal()] == row[2],
                    row[0] + " on a destroyed foot pass on " + absorbed + ", the chest is at "
                            + pool[BodyPart.CHEST.ordinal()]);
        }

        // An arm passes everything on: 50 on a destroyed left arm are 50 over the other eight (420 of maxima).
        // 手臂全部传出：落在已归零左臂上的 50 点全部摊到其余八个部位（上限共 420）。
        pool = fullPool();
        pool[BodyPart.LEFT_ARM.ordinal()] = 0;
        absorbed = BodyDamageRules.apply(pool, LEFT_ARM, 50);
        check(absorbed == 50, "50 on a destroyed arm: the pool absorbed " + absorbed);
        context.complete();
    }

    /**
     * A hit that destroys a foot passes on a fifth of the rest: 70 on a whole left foot, which absorbs 20, leave 50,
     * of which 10 spread exactly as above. Behind a boots factor of 0.5 the share is 35 first, the foot absorbs 20,
     * and the 15 left pass on round(3) = 3: 3 × maxima / 460 floors to nothing and the remainders chest 255,
     * abdomen 210 and left leg 195 (tied with the right leg, the earlier wins) take one each. Two feet of 60 each
     * (applyEach) leave 40 each and pass on 8 + 8 = 16 over the seven other parts (440): 1, 3, 2, 2, 2, 2, 2 by
     * floor, then abdomen 240 and left leg 160. A 70-point hit on a left arm passes on all of its 10: 0, 2, 1, 1, 1,
     * 1, 0, 0 by floor over 420, then head 350, abdomen 280 and both legs 230.
     * 打废某只脚的一击把剩余部分的五分之一传出：70 点打在完好的左脚上，脚吸收 20，剩 50，其中 10 点与上例完全相同地扩散。隔着
     * 0.5 的靴子系数时份额先为 35，脚吸收 20，剩下的 15 传出 round(3) = 3：3 × 上限 / 460 向下取整全为零，余数最大的胸 255、
     * 腹 210 与左腿 195（与右腿相同，靠前者优先）各得一点。双脚各 60 点（applyEach）各剩 40，传出 8 + 8 = 16 点摊到其余七个
     * 部位（440）：向下取整为 1、3、2、2、2、2、2，再给腹 240 与左腿 160。70 点打在左臂上则把剩余的 10 点全部传出：在 420
     * 上向下取整为 0、2、1、1、1、1、0、0，再给头 350、腹 280 与双腿 230。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aHitThatDestroysAFootSpillsAFifthOfTheRest(TestContext context) {
        int[] pool = fullPool();
        int absorbed = BodyDamageRules.apply(pool, LEFT_FOOT, 70);
        check(absorbed == 30, "70 on a whole foot: the pool absorbed " + absorbed);
        checkPool(pool, "70 on a whole foot", 34, 83, 68, 59, 59, 64, 64, 0, 19);

        pool = fullPool();
        absorbed = BodyDamageRules.applyEach(pool, onEach(BodyPart.LEFT_FOOT, 70));
        check(absorbed == 30, "70 on a whole foot, each part its own: the pool absorbed " + absorbed);
        checkPool(pool, "70 on a whole foot, each part its own", 34, 83, 68, 59, 59, 64, 64, 0, 19);

        float[] boots = unarmored();
        boots[BodyPart.LEFT_FOOT.ordinal()] = 0.5F;
        boots[BodyPart.RIGHT_FOOT.ordinal()] = 0.5F;
        pool = fullPool();
        absorbed = BodyDamageRules.apply(pool, LEFT_FOOT, 70, boots);
        check(absorbed == 23, "70 on a booted foot: the pool absorbed " + absorbed);
        checkPool(pool, "70 on a booted foot", 35, 84, 69, 60, 60, 64, 65, 0, 20);

        pool = fullPool();
        int[] bothFeet = onEach(BodyPart.LEFT_FOOT, 60);
        bothFeet[BodyPart.RIGHT_FOOT.ordinal()] = 60;
        absorbed = BodyDamageRules.applyEach(pool, bothFeet);
        check(absorbed == 56, "60 on each foot: the pool absorbed " + absorbed);
        checkPool(pool, "60 on each foot", 34, 82, 67, 58, 58, 62, 63, 0, 0);

        pool = fullPool();
        absorbed = BodyDamageRules.apply(pool, LEFT_ARM, 70);
        check(absorbed == 70, "70 on a whole arm: the pool absorbed " + absorbed);
        checkPool(pool, "70 on a whole arm", 34, 83, 68, 0, 59, 63, 63, 20, 20);
        context.complete();
    }

    /**
     * A shared hit on targets that are all at zero is shared among them by their maxima first: 34 on destroyed legs
     * and feet are 13, 13, 4, 4, which pass on 13 + 13 + round(0.8) + round(0.8) = 28 over the five parts left (310):
     * 3, 7, 6, 5, 5 by floor (26), then chest 210 and left arm 130 (tied with the right arm, the earlier wins).
     * 目标部位全部归零的分担式受击先按上限在这些目标之间分担：落在已打废的双腿与双脚上的 34 点为 13、13、4、4，传出
     * 13 + 13 + round(0.8) + round(0.8) = 28 点摊到剩下的五个部位（310）：向下取整为 3、7、6、5、5（共 26），再给胸 210 与
     * 左臂 130（与右臂相同，靠前者优先）。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aHitOnDeadLegsAndFeetSharesBeforeItSpills(TestContext context) {
        int[] pool = fullPool();
        for (BodyPart part : LEGS_AND_FEET) {
            pool[part.ordinal()] = 0;
        }
        int absorbed = BodyDamageRules.apply(pool, LEGS_AND_FEET, 34);
        check(absorbed == 28, "34 on dead legs and feet: the pool absorbed " + absorbed);
        checkPool(pool, "34 on dead legs and feet", 32, 77, 64, 54, 55, 0, 0, 0, 0);
        context.complete();
    }

    /**
     * A fall lands on both legs and both feet, 65 : 65 : 20 : 20: a 2-point fall is 20 body points, 7, 7, 2, 2 by
     * floor (remainders 110, 110, 60, 60) and the two points left to the legs, so 8, 8, 2, 2. A fall bypasses armour:
     * boots neither reduce it nor wear. With both feet destroyed the legs take it all, 10 each, and nothing spills.
     * 摔落落在双腿与双脚上，按 65 : 65 : 20 : 20 分担：2 点摔落即 20 点部位伤害，向下取整为 7、7、2、2（余数 110、110、60、
     * 60），余下两点给双腿，即 8、8、2、2。摔落无视护甲：靴子既不减免也不损耗。双脚都已打废时由双腿全部承受，各 10 点，没有溢出。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aFallLandsOnTheLegsAndTheFeet(TestContext context) {
        ServerPlayerEntity player = newPlayer(context, "foot_fall");
        BodyHealthComponent body = BodyHealthComponent.KEY.get(player);
        DamageSource fall = context.getWorld().getDamageSources().fall();
        check(BodyDamageService.targetsOf(player, fall).equals(LEGS_AND_FEET),
                "a fall lands on " + BodyDamageService.targetsOf(player, fall));

        ItemStack boots = new ItemStack(Items.IRON_BOOTS);
        player.equipStack(EquipmentSlot.FEET, boots);
        hit(player, BodyDamageService.targetsOf(player, fall), 2.0F, fall);
        checkPool(body, "a 2-point fall", 35, 85, 70, 60, 60, 57, 57, 18, 18);
        check(boots.getDamage() == 0, "a fall wore the boots by " + boots.getDamage());

        body.restoreAll();
        body.setHealth(BodyPart.LEFT_FOOT, 0);
        body.setHealth(BodyPart.RIGHT_FOOT, 0);
        hit(player, BodyDamageService.targetsOf(player, fall), 2.0F, fall);
        checkPool(body, "a 2-point fall on destroyed feet", 35, 85, 70, 60, 60, 55, 55, 0, 0);
        context.complete();
    }

    /**
     * Iron boots (2 armour, no toughness) protect the feet at 7 × 2 = 14 armour: against a 2-point hit
     * {@code 14 − 2 / 2 = 13}, a 0.52 reduction, so a 20-point hit on a foot is round(9.6) = 10, and the boots wear the
     * 2 vanilla points that landed on what they cover. At 193 of 195 left they are 14 × 193 / 195 = 13.856 armour,
     * and against a 10-point hit on the whole body {@code 13.856 − 10 / 2 = 8.856}, a 0.354 reduction, 0.646 through:
     * of the shares 7, 18, 15, 12, 12, 14, 14, 4, 4 each foot takes round(2.58) = 3,
     * nothing else is covered, and the boots wear max(1, round(10 × 8 / 100)) = 1. A hit on a foot already at zero
     * is overflow: no reduction, no wear, a fifth passed on (as in {@link #aDestroyedFootSpreadsAFifthOfWhatLandsOnIt}).
     * 铁靴（2 护甲、无韧性）以 7 × 2 = 14 护甲保护双脚：对 2 点的一击为 {@code 14 − 2 / 2 = 13}，即减免 0.52，因此落在脚上的
     * 20 点部位伤害为 round(9.6) = 10，靴子按落在其覆盖部位上的 2 点原版伤害损耗。剩 193 / 195 时为 14 × 193 / 195 = 13.856
     * 护甲，对全身 10 点的一击为 {@code 13.856 − 10 / 2 = 8.856}，即减免 0.354、穿透 0.646：份额 7、18、15、12、12、14、14、4、4
     * 中每只脚承受 round(2.58) = 3，其余部位不受覆盖，靴子损耗
     * max(1, round(10 × 8 / 100)) = 1。落在已归零的脚上的一击属于溢出：不减免、不损耗，传出五分之一（同
     * {@link #aDestroyedFootSpreadsAFifthOfWhatLandsOnIt}）。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void bootsProtectTheFeetAndWearForThem(TestContext context) {
        ServerPlayerEntity player = newPlayer(context, "foot_boots");
        BodyHealthComponent body = BodyHealthComponent.KEY.get(player);
        DamageSources sources = context.getWorld().getDamageSources();
        DamageSource blast = sources.explosion(null, null);
        check(BodyArmorSlot.of(BodyPart.LEFT_FOOT) == BodyArmorSlot.FEET
                        && BodyArmorSlot.of(BodyPart.RIGHT_FOOT) == BodyArmorSlot.FEET
                        && Arrays.equals(BodyArmorSlot.FEET.parts(),
                                new BodyPart[] {BodyPart.LEFT_FOOT, BodyPart.RIGHT_FOOT}),
                "the boots cover both feet and nothing else");

        ItemStack boots = new ItemStack(Items.IRON_BOOTS);
        player.equipStack(EquipmentSlot.FEET, boots);
        float[] factors = BodyDamageService.armorPassThrough(player, 2.0F);
        check(factors != null, "iron boots protect");
        for (BodyPart part : BodyPart.values()) {
            float expected = part == BodyPart.LEFT_FOOT || part == BodyPart.RIGHT_FOOT ? 0.48F : 1.0F;
            near(factors[part.ordinal()], expected, part.id() + " behind iron boots against 2");
        }
        hit(player, LEFT_FOOT, 2.0F, blast);
        checkPool(body, "a 2-point hit on a booted foot", 35, 85, 70, 60, 60, 65, 65, 10, 20);
        check(boots.getDamage() == 2, "the boots lost " + boots.getDamage());

        body.restoreAll();
        near(BodyDamageService.armorPassThrough(player, 10.0F)[BodyPart.LEFT_FOOT.ordinal()],
                1.0F - (14.0F * 193.0F / 195.0F - 5.0F) / 25.0F, "a foot behind iron boots at 193 / 195 against 10");
        hit(player, EVERY_PART, 10.0F, blast);
        checkPool(body, "10 points on the whole body in iron boots", 28, 67, 55, 48, 48, 51, 51, 17, 17);
        check(boots.getDamage() == 3, "the boots lost " + boots.getDamage() + " in all");

        body.restoreAll();
        body.setHealth(BodyPart.LEFT_FOOT, 0);
        hit(player, LEFT_FOOT, 5.0F, blast);
        checkPool(body, "50 on a destroyed booted foot", 34, 83, 68, 59, 59, 64, 64, 0, 19);
        check(boots.getDamage() == 3, "a hit on a destroyed foot wore the boots: " + boots.getDamage());
        context.complete();
    }

    // ---- Helpers ----

    private static boolean hit(ServerPlayerEntity player, Set<BodyPart> targets, float amount, DamageSource source) {
        return BodyDamageService.damageThroughArmor(player, targets, amount, source, null,
                GameConstants.DeathReasons.VANILLA_DEATH).killRan();
    }

    /** A real server player that never joins, as in {@link BodyArmorGameTest}. / 与 {@link BodyArmorGameTest} 相同的从未加入的真实服务端玩家。 */
    private static ServerPlayerEntity newPlayer(TestContext context, String name) {
        ServerWorld world = context.getWorld();
        UUID uuid = UUID.nameUUIDFromBytes(("sparkdlc-gametest-body-foot-" + name).getBytes(StandardCharsets.UTF_8));
        ServerPlayerEntity player = new ServerPlayerEntity(world.getServer(), world, new GameProfile(uuid, name),
                SyncedClientOptions.createDefault());
        new DeafNetworkHandler(player);
        check(!player.isSpectator() && !player.isCreative(), "a new server player is in survival");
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

    private static int[] fullPool() {
        return BodyHealthRules.baseMax();
    }

    private static int[] onEach(BodyPart part, int points) {
        int[] damage = new int[BodyPart.values().length];
        damage[part.ordinal()] = points;
        return damage;
    }

    private static float[] unarmored() {
        float[] factors = new float[BodyPart.values().length];
        Arrays.fill(factors, 1.0F);
        return factors;
    }

    private static void checkPool(BodyHealthComponent body, String what, int... expected) {
        int[] values = new int[BodyPart.values().length];
        for (BodyPart part : BodyPart.values()) {
            values[part.ordinal()] = body.health(part);
        }
        checkPool(values, what, expected);
    }

    private static void checkPool(int[] actual, String what, int... expected) {
        check(Arrays.equals(actual, expected), what + ": expected " + Arrays.toString(expected) + " but was "
                + Arrays.toString(actual));
    }

    private static void near(float actual, float expected, String what) {
        check(Math.abs(actual - expected) <= TOLERANCE, what + ": expected " + expected + " but was " + actual);
    }

    private static void check(boolean condition, String what) {
        if (!condition) {
            throw new GameTestException(what);
        }
    }
}
