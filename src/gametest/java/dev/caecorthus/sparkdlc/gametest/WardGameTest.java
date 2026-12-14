package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.attack.api.AttackOutcome;
import dev.caecorthus.sparkdlc.health.BodyDamageService;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.ward.WardComponent;
import dev.caecorthus.sparkdlc.health.ward.WardRules;
import dev.caecorthus.sparkdlc.health.ward.Wards;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.game.GameConstants;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.damage.DamageSource;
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
import org.jetbrains.annotations.Nullable;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;

/**
 * The ward (灵障, {@code health.ward}; owner 2026-12-13: one number for the whole player, takes all of a hit while it
 * lasts, no upper limit): its arithmetic ({@link WardRules}) and its place in the pool's landing
 * ({@link BodyDamageService#land}, step 4a) on a real server player: a hit it takes whole, a hit that outlasts it
 * (shared and part by part), armour and the protection enchantments behind it, a condition's damage going past it, the lethal forecast, stacking
 * without limit, and Wathe's {@code ResetPlayer} clearing it. The expected numbers are worked out by hand.
 *
 * <p>The player is a plain {@code ServerPlayerEntity} that never joins and is in no round, as in
 * {@link BodyArmorGameTest}: the service entries used here are not gated, and no hit here is lethal.</p>
 *
 * 灵障（{@code health.ward}；所有者 2026-12-13：整名玩家只有一个数值，尚存时承受受击的全部伤害，没有上限）：它的算术
 * （{@link WardRules}）以及它在血量池落点中的位置（{@link BodyDamageService#land} 第 4a 步），在真实服务端玩家身上检验：被它整个
 * 承受的受击、超出它的受击（分担式与逐部位）、它身后的护甲与保护类附魔、越过它的伤病状态伤害、致死预判、无上限叠加，以及 Wathe 的
 * {@code ResetPlayer} 将其清空。期望数值均为手工算出。
 *
 * <p>与 {@link BodyArmorGameTest} 一样，玩家是一个从未加入、也不在任何对局中的普通 {@code ServerPlayerEntity}：这里用到的服务入口
 * 不做开关判断，也没有任何致死的受击。</p>
 */
public final class WardGameTest implements FabricGameTest {
    private static final Set<BodyPart> HEAD = EnumSet.of(BodyPart.HEAD);
    private static final Set<BodyPart> CHEST = EnumSet.of(BodyPart.CHEST);

    /**
     * The arithmetic: the ward takes the smaller of itself and the hit; what is left of a hit keeps its proportions
     * and sums to exactly the rest, and a larger ward never leaves more on any part; adding saturates and never goes
     * below 0.
     * 算术：灵障承受自身与受击中较小的一个；受击剩余的部分保持比例且总和恰为余量，且灵障越大，任何部位剩下的都不会更多；增加时
     * 饱和，且不低于 0。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theArithmeticIsExact(TestContext context) {
        check(WardRules.soaked(100, 30) == 30 && WardRules.soaked(10, 30) == 10 && WardRules.soaked(0, 30) == 0
                && WardRules.soaked(-5, 30) == 0, "the ward takes the smaller of itself and the hit");
        checkArray(WardRules.remaining(new int[] {10, 20, 0}, 15), "half of 10 / 20", 5, 10, 0);
        // Equal parts give a point each in turn, the earlier part first: 2 of 30 leave 9 / 9 / 10, 3 leave 9 / 9 / 9
        // (not 8 / 10 / 10 and then 9 / 9 / 9, which would put a point back on the first part), 7 leave 7 / 8 / 8.
        // 相等的部位轮流各扣一点，靠前的先扣：30 点中扣 2 点剩 9 / 9 / 10，扣 3 点剩 9 / 9 / 9（而不是先 8 / 10 / 10 再
        // 9 / 9 / 9，那样会把一点加回第一个部位），扣 7 点剩 7 / 8 / 8。
        checkArray(WardRules.remaining(new int[] {10, 10, 10}, 2), "2 of 30", 9, 9, 10);
        checkArray(WardRules.remaining(new int[] {10, 10, 10}, 3), "3 of 30", 9, 9, 9);
        checkArray(WardRules.remaining(new int[] {10, 10, 10}, 7), "7 of 30", 7, 8, 8);
        // Every ward from nothing to the whole hit: the rest is exact, within the hit, and never grows with the ward.
        // 从没有灵障到整击全收的每一个灵障值：余量精确、不超出受击本身，且绝不随灵障增大而变多。
        for (int[] hit : new int[][] {{10, 10, 10}, {35, 85, 70, 1, 0, 3}, {1, 1, 1, 1, 1, 1, 1, 1, 1}, {480, 7},
                {2, 33, 5, 0, 19}}) {
            int total = Arrays.stream(hit).sum();
            int[] previous = hit;
            for (int ward = 0; ward <= total + 1; ward++) {
                int[] rest = WardRules.remaining(hit, ward);
                check(Arrays.stream(rest).sum() == Math.max(0, total - ward), "a ward of " + ward + " leaves "
                        + Arrays.toString(rest) + " of " + Arrays.toString(hit));
                for (int part = 0; part < hit.length; part++) {
                    check(rest[part] >= 0 && rest[part] <= previous[part], "a ward of " + ward + " leaves more on part "
                            + part + " than one of " + (ward - 1) + ": " + Arrays.toString(rest) + " after "
                            + Arrays.toString(previous));
                }
                previous = rest;
            }
        }
        checkArray(WardRules.remaining(new int[] {1, 1, 1}, 2), "2 of three single points", 0, 0, 1);
        checkArray(WardRules.remaining(new int[] {4, 6}, 0), "nothing taken", 4, 6);
        checkArray(WardRules.remaining(new int[] {4, 6}, 99), "more than the hit", 0, 0);
        check(WardRules.added(5, 7) == 12 && WardRules.added(5, -7) == 0
                        && WardRules.added(Integer.MAX_VALUE, 1) == Integer.MAX_VALUE
                        && WardRules.added(2_000_000_000, 2_000_000_000) == Integer.MAX_VALUE,
                "adding saturates at the int's end and at 0");
        context.complete();
    }

    /**
     * A hit smaller than the ward lands on the ward alone: it counts as landed (the hurt and {@code onLanding} show,
     * the outcome is a wound), the ward pays every point and no part loses anything.
     * 小于灵障的受击只落在灵障上：它算作落下（表现受击并执行 {@code onLanding}，结局为伤势），灵障承担每一点，没有部位失去血量。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aHitSmallerThanTheWardLeavesTheBodyWhole(TestContext context) {
        ServerPlayerEntity player = newPlayer(context, "whole");
        BodyHealthComponent body = BodyHealthComponent.KEY.get(player);
        check(Wards.set(player, 100) == 100 && Wards.points(player) == 100, "the ward is set to 100");
        int[] shown = new int[1];
        AttackOutcome outcome = BodyDamageService.land(BodyHit.of(player, player.getDamageSources().generic(), null,
                GameConstants.DeathReasons.VANILLA_DEATH).unarmored(CHEST, 30).onLanding(() -> shown[0]++).build());
        check(outcome == AttackOutcome.WOUNDED, "a hit the ward took whole is a wound, was " + outcome);
        check(shown[0] == 1, "a hit the ward took whole still shows as a hit, once: " + shown[0]);
        check(Wards.points(player) == 70, "the ward paid 30 of 100: " + Wards.points(player));
        checkPool(body, "nothing reached the body", 35, 85, 70, 60, 60, 65, 65, 20, 20);
        context.complete();
    }

    /**
     * A hit larger than the ward uses it up and the rest lands: 30 points on the chest behind a ward of 10 take 20
     * from the chest, as body points and as a vanilla amount alike.
     * 大于灵障的受击会耗尽灵障，剩余部分落下：隔着 10 点灵障落在胸部的 30 点让胸部失去 20 点，以部位伤害点给出与以原版数值给出
     * 时结果相同。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aHitLargerThanTheWardOverflowsToTheBody(TestContext context) {
        ServerPlayerEntity player = newPlayer(context, "overflow");
        BodyHealthComponent body = BodyHealthComponent.KEY.get(player);
        Wards.set(player, 10);
        check(BodyDamageService.damage(player, CHEST, 30, null, GameConstants.DeathReasons.VANILLA_DEATH)
                == AttackOutcome.WOUNDED, "the rest of the hit wounds");
        check(Wards.points(player) == 0, "the ward is used up: " + Wards.points(player));
        checkPool(body, "20 of 30 reached the chest", 35, 65, 70, 60, 60, 65, 65, 20, 20);

        // 3 vanilla points are 30 body points; nothing is worn, so the cactus source changes nothing.
        // 3 点原版伤害即 30 点部位伤害；什么都没穿，因此仙人掌来源不改变任何结果。
        Wards.set(player, 10);
        BodyDamageService.damageThroughArmor(player, CHEST, 3.0F, player.getDamageSources().cactus(), null,
                GameConstants.DeathReasons.VANILLA_DEATH);
        check(Wards.points(player) == 0, "the second ward is used up too");
        checkPool(body, "another 20 reached the chest", 35, 45, 70, 60, 60, 65, 65, 20, 20);
        context.complete();
    }

    /**
     * A hit with an amount of its own on each part loses the ward's share in proportion: 10 on the head and 20 on
     * the chest behind a ward of 15 land as 5 and 10.
     * 每个部位各有一个数值的受击按比例扣除灵障承受的部分：隔着 15 点灵障，头部 10 点与胸部 20 点落下 5 点与 10 点。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aHitOnSeveralPartsKeepsItsProportions(TestContext context) {
        ServerPlayerEntity player = newPlayer(context, "parts");
        BodyHealthComponent body = BodyHealthComponent.KEY.get(player);
        Wards.set(player, 15);
        float[] amounts = new float[BodyPart.values().length];
        amounts[BodyPart.HEAD.ordinal()] = 1.0F;
        amounts[BodyPart.CHEST.ordinal()] = 2.0F;
        AttackOutcome outcome = BodyDamageService.damageEachPartThroughArmor(player, amounts,
                player.getDamageSources().cactus(), null, GameConstants.DeathReasons.VANILLA_DEATH,
                () -> {
                    throw new GameTestException("a hit that is not lethal must not kill");
                });
        check(outcome == AttackOutcome.WOUNDED, "the rest of the hit wounds, was " + outcome);
        check(Wards.points(player) == 0, "the ward is used up: " + Wards.points(player));
        checkPool(body, "5 on the head and 10 on the chest", 30, 75, 70, 60, 60, 65, 65, 20, 20);
        context.complete();
    }

    /**
     * The ward stands in front of armour: a hit it takes whole wears nothing, and what is left of a larger hit meets
     * the armour as the smaller hit it now is.
     * 灵障挡在护甲之前：被它整个承受的受击不损耗任何穿戴物，更大的受击剩下的部分则作为变小了的一击经过护甲。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theWardStandsInFrontOfArmour(TestContext context) {
        ServerPlayerEntity player = newPlayer(context, "armour");
        BodyHealthComponent body = BodyHealthComponent.KEY.get(player);
        ItemStack vest = new ItemStack(SparkDlcItems.bodyguardVest());
        player.equipStack(EquipmentSlot.CHEST, vest);
        DamageSource cactus = player.getDamageSources().cactus();

        Wards.set(player, 50);
        BodyDamageService.damageThroughArmor(player, CHEST, 2.0F, cactus, null,
                GameConstants.DeathReasons.VANILLA_DEATH);
        check(Wards.points(player) == 30, "the ward paid the 20 points: " + Wards.points(player));
        check(player.getEquippedStack(EquipmentSlot.CHEST).getDamage() == 0, "the vest is not worn by a hit the ward took");
        checkPool(body, "nothing reached the body", 35, 85, 70, 60, 60, 65, 65, 20, 20);

        // 5 vanilla points are 50 body points; 30 go to the ward and 2 vanilla points are left, which the vest
        // (20 armour, 9 toughness in the chest slot) lets 0.21882 of through: 20 points become 4.
        // 5 点原版伤害即 50 点部位伤害；30 点由灵障承受，剩下 2 点原版伤害，防弹衣（胸部槽 20 护甲、9 韧性）放过其中的
        // 0.21882：20 点变为 4 点。
        BodyDamageService.damageThroughArmor(player, CHEST, 5.0F, cactus, null,
                GameConstants.DeathReasons.VANILLA_DEATH);
        check(Wards.points(player) == 0, "the ward is used up: " + Wards.points(player));
        checkPool(body, "4 points got through the vest", 35, 81, 70, 60, 60, 65, 65, 20, 20);
        check(player.getEquippedStack(EquipmentSlot.CHEST).getDamage() == 2,
                "the vest wore by the 2 vanilla points that reached it: "
                        + player.getEquippedStack(EquipmentSlot.CHEST).getDamage());
        context.complete();
    }

    /**
     * A ward never makes a hit worse (the rest of a hit is never worth more than the hit was). With Protection IV
     * boots (0.84 on every part) 0.16 vanilla points on the head and on the chest are 2 body points each and land as
     * 1 and 1. A ward of 1 takes its point from the head; the chest's amount is left as it was, so it still lands as
     * 1, not as the 2 a round trip through whole body points would make of it. And a shared hit beyond the whole
     * pool (100 vanilla points on a 480-point pool) counts as the pool it is capped at: behind a ward of 479 one
     * point is left, which Protection I boots (0.96) do not turn back into two.
     * 灵障绝不会让一击变得更重（受击剩余的部分绝不比原来的受击更值钱）。穿着保护 IV 的靴子（每个部位 0.84）时，头部与胸部各
     * 0.16 点原版伤害各折合 2 点，落下 1 点与 1 点。1 点灵障从头部扣掉它那一点；胸部的数值保持原样，因此仍落下 1 点，而不是先折成
     * 整数点再折回去之后变成的 2 点。超出整个血量池的分担式受击（480 点的血量池挨 100 点原版伤害）按封顶后的血量池计：隔着 479 点
     * 灵障只剩一点，保护 I 的靴子（0.96）不会把它变回两点。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aWardNeverMakesAHitWorse(TestContext context) {
        ServerPlayerEntity player = newPlayer(context, "worse");
        BodyHealthComponent body = BodyHealthComponent.KEY.get(player);
        DamageSource cactus = player.getDamageSources().cactus();
        ServerWorld world = context.getWorld();
        float[] amounts = new float[BodyPart.values().length];
        amounts[BodyPart.HEAD.ordinal()] = 0.16F;
        amounts[BodyPart.CHEST.ordinal()] = 0.16F;

        player.equipStack(EquipmentSlot.FEET, enchanted(world, Enchantments.PROTECTION, 4));
        BodyDamageService.damageEachPartThroughArmor(player, amounts, cactus, null,
                GameConstants.DeathReasons.VANILLA_DEATH, () -> { });
        checkPool(body, "without a ward: 1 and 1", 34, 84, 70, 60, 60, 65, 65, 20, 20);
        body.restoreAll();
        Wards.set(player, 1);
        BodyDamageService.damageEachPartThroughArmor(player, amounts, cactus, null,
                GameConstants.DeathReasons.VANILLA_DEATH, () -> { });
        check(Wards.points(player) == 0, "the ward is used up: " + Wards.points(player));
        checkPool(body, "behind a ward of 1: still 1 and 1, never 2 on the chest", 34, 84, 70, 60, 60, 65, 65, 20, 20);

        body.restoreAll();
        player.equipStack(EquipmentSlot.FEET, enchanted(world, Enchantments.PROTECTION, 1));
        Wards.set(player, 479);
        AttackOutcome outcome = BodyDamageService.damageThroughArmor(player, HEAD, 100.0F, cactus, null,
                GameConstants.DeathReasons.VANILLA_DEATH);
        check(outcome == AttackOutcome.WOUNDED && Wards.points(player) == 0,
                "479 of the 480 points went to the ward: " + outcome + ", " + Wards.points(player));
        checkPool(body, "one point is left of a hit capped at the pool, not two", 34, 85, 70, 60, 60, 65, 65, 20, 20);
        context.complete();
    }

    /**
     * A condition's damage is inside the body already: the ward does not take it.
     * 伤病状态造成的伤害已经在身体之内：灵障不承受它。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aConditionGoesPastTheWard(TestContext context) {
        ServerPlayerEntity player = newPlayer(context, "condition");
        BodyHealthComponent body = BodyHealthComponent.KEY.get(player);
        Wards.set(player, 100);
        int[] points = new int[BodyPart.values().length];
        points[BodyPart.CHEST.ordinal()] = 5;
        BodyDamageService.damageByCondition(player, points, null, SparkDlcDeathReasons.BLEED_OUT);
        check(Wards.points(player) == 100, "the ward is untouched by a condition: " + Wards.points(player));
        checkPool(body, "the bleeding took 5 from the chest", 35, 80, 70, 60, 60, 65, 65, 20, 20);
        context.complete();
    }

    /**
     * The lethal forecast counts the ward, to the point: 100 points on the head (35) kill without a ward and behind
     * one of 65 (35 get through), not behind one of 66 (34 get through) or of 100; a hit the ward takes whole is
     * never lethal, also on a head that is at 0 already; the forecast takes nothing from the ward.
     * 致死预判把灵障算在内，精确到点：落在头部（35）的 100 点在没有灵障或隔着 65 点灵障（漏过 35 点）时致死，隔着 66 点（漏过 34
     * 点）或 100 点灵障时不致死；被灵障整个承受的受击从不致死，头部已经为 0 时也一样；预判不从灵障中扣除任何东西。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theLethalForecastCountsTheWard(TestContext context) {
        ServerPlayerEntity player = newPlayer(context, "forecast");
        BodyHit shared = BodyHit.of(player, player.getDamageSources().generic(), null,
                GameConstants.DeathReasons.VANILLA_DEATH).unarmored(HEAD, 100).build();
        float[] amounts = new float[BodyPart.values().length];
        amounts[BodyPart.HEAD.ordinal()] = 10.0F;
        BodyHit eachPart = BodyHit.of(player, player.getDamageSources().cactus(), null,
                GameConstants.DeathReasons.VANILLA_DEATH).onEachPart(amounts).build();
        for (BodyHit hit : new BodyHit[] {shared, eachPart}) {
            Wards.set(player, 0);
            check(BodyDamageService.wouldBeLethal(hit), "100 on the head kill without a ward");
            Wards.set(player, 65);
            check(BodyDamageService.wouldBeLethal(hit), "the 35 points a ward of 65 lets through kill");
            check(Wards.points(player) == 65, "the forecast takes nothing from the ward");
            Wards.set(player, 66);
            check(!BodyDamageService.wouldBeLethal(hit), "the 34 points a ward of 66 lets through do not");
            check(Wards.points(player) == 66, "the forecast takes nothing from the ward");
            Wards.set(player, 100);
            check(!BodyDamageService.wouldBeLethal(hit), "a ward of 100 takes all of them");
            check(Wards.points(player) == 100, "the forecast takes nothing from the ward");
        }
        BodyHealthComponent body = BodyHealthComponent.KEY.get(player);
        checkPool(body, "the forecast writes nothing", 35, 85, 70, 60, 60, 65, 65, 20, 20);
        // As the landing: it writes nothing and runs no kill for a hit the ward takes whole, whatever the pool holds.
        // 与落点一致：对被灵障整个承受的受击，无论血量池如何，它都不写入、也不执行击杀。
        body.setHealth(BodyPart.HEAD, 0);
        Wards.set(player, 100);
        for (BodyHit hit : new BodyHit[] {shared, eachPart}) {
            check(!BodyDamageService.wouldBeLethal(hit), "a hit the ward takes whole is not lethal on a head at 0");
        }
        context.complete();
    }

    /**
     * Wards stack without an upper limit, a negative grant takes away and stops at 0, and Wathe's
     * {@code ResetPlayer} takes the ward away.
     * 灵障可以无上限地叠加，负数的给予即扣除且止于 0，Wathe 的 {@code ResetPlayer} 会清空灵障。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void wardsStackWithoutLimitAndAResetClearsThem(TestContext context) {
        ServerPlayerEntity player = newPlayer(context, "stack");
        check(Wards.points(player) == 0, "a player starts without a ward");
        check(Wards.grant(player, 1_000_000) == 1_000_000 && Wards.grant(player, 1_000_000) == 2_000_000,
                "two grants add up far above the body's own points");
        check(Wards.grant(player, -500_000) == 1_500_000, "a negative grant takes away");
        check(Wards.grant(player, Integer.MAX_VALUE) == Integer.MAX_VALUE, "the int is the only limit");
        check(Wards.grant(player, Integer.MIN_VALUE) == 0, "never below 0");
        // Sent to the same recipients as the pool: the owner, not somebody who merely stands nearby.
        // 收件人与血量池相同：拥有者，而不是仅仅站在附近的人。
        ServerPlayerEntity bystander = newPlayer(context, "bystander");
        check(WardComponent.KEY.get(player).shouldSyncWith(player)
                && !WardComponent.KEY.get(player).shouldSyncWith(bystander),
                "the ward is synced to its owner and not to a bystander");
        Wards.set(player, 40);
        ResetPlayer.EVENT.invoker().onReset(player);
        check(Wards.points(player) == 0, "ResetPlayer clears the ward: " + Wards.points(player));
        context.complete();
    }

    // ---- Helpers ----

    /** A real server player that never joins, as in {@link BodyArmorGameTest}. / 与 {@link BodyArmorGameTest} 相同的、从未加入的真实服务端玩家。 */
    private static ServerPlayerEntity newPlayer(TestContext context, String name) {
        ServerWorld world = context.getWorld();
        UUID uuid = UUID.nameUUIDFromBytes(("sparkdlc-gametest-ward-" + name).getBytes(StandardCharsets.UTF_8));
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

    /** Iron boots with {@code enchantment}; they cover the feet only. / 带 {@code enchantment} 的铁靴；只覆盖双脚。 */
    private static ItemStack enchanted(ServerWorld world, RegistryKey<Enchantment> enchantment, int level) {
        ItemStack stack = new ItemStack(Items.IRON_BOOTS);
        stack.addEnchantment(world.getRegistryManager().get(RegistryKeys.ENCHANTMENT).getEntry(enchantment)
                .orElseThrow(), level);
        return stack;
    }

    private static void checkPool(BodyHealthComponent body, String what, int... expected) {
        int[] values = new int[BodyPart.values().length];
        for (BodyPart part : BodyPart.values()) {
            values[part.ordinal()] = body.health(part);
        }
        checkArray(values, what, expected);
    }

    private static void checkArray(int[] actual, String what, int... expected) {
        check(Arrays.equals(actual, expected), what + ": expected " + Arrays.toString(expected) + " but was "
                + Arrays.toString(actual));
    }

    private static void check(boolean condition, String what) {
        if (!condition) {
            throw new GameTestException(what);
        }
    }
}
