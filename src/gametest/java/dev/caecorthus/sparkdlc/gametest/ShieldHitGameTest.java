package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.component.WitchPlayerComponent;
import dev.caecorthus.sparkdlc.health.BodyDamageService;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.health.BodyHitOutcome;
import dev.caecorthus.sparkdlc.health.BodyHitScope;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.item.blade.BladeRules;
import dev.caecorthus.sparkdlc.item.blade.BladeStanceComponent;
import dev.caecorthus.sparkdlc.item.knife.WatheKnife;
import dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor;
import dev.caecorthus.sparkdlc.role.civilian.bodyguard.BodyguardRules;
import dev.caecorthus.sparkdlc.role.civilian.guardianangel.GuardianAngelEffects;
import dev.caecorthus.sparkdlc.role.killer.partyanimal.PartygoerShieldLayers;
import dev.caecorthus.sparkdlc.role.killer.specter.SpecterSecondSkillComponent;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.GameTimeComponent;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerPsychoComponent;
import dev.doctor4t.wathe.cca.PlayerStaminaComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheItems;
import dev.doctor4t.wathe.util.KnifeStabPayload;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.fabric.api.networking.v1.PacketSender;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.item.ItemStack;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.PacketCallbacks;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.SyncedClientOptions;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ConnectedClientData;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import org.agmas.noellesroles.ModEffects;
import org.agmas.noellesroles.professor.IronManPlayerComponent;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * The protections registered as shields on the body-health pool (owner 2026-11-30: a shield takes one whole hit, any
 * size, in the wearer's place and is consumed by it): the Democracy Shield, the Ninja's parry, the Guardian Angel's
 * shield, NoellesRoles' Iron Man and whiskey, the Specter's Otherworld shield and Wathe's psycho armour. Checked on
 * real server players in a faked running round, through the real registered rules and the real Wathe kill: each takes
 * a 0.1 hit whole and is spent by it with the pool untouched, the next hit lands once no layer is left, a real stab one
 * of them absorbs pays the knife's cooldown, the kill of a hit the shields have already answered finds every one of
 * them "not mine", their kill hooks still stop a plain kill, and with health mode off every one of them stops a kill
 * exactly as before. Also the Democracy Shield's front, its stamina price (vanilla's own frontal block included) and
 * the vest, which is armour only for a victim the pool covers.
 *
 * <p>The harness is that of {@code BodyHitGameTest}: real server players that never join, one server task per test,
 * and a {@code finally} that puts every global back.</p>
 *
 * 注册为部位血量池上护盾的各项保护（所有者 2026-11-30：护盾替佩戴者承受一整次受击，无论大小，并被它消耗）：民主盾牌、忍者格挡、
 * 守护天使护盾、NoellesRoles 的铁人与威士忌、幽魂的里世界护盾以及 Wathe 的疯魔护甲。在伪造的进行中对局里，对真实的服务端玩家，
 * 经由真实注册的规则与真实的 Wathe 击杀检验：每一项都把 0.1 的受击整个接下并因此被消耗，血量池不受影响；没有剩余层时下一击照常
 * 落下；被其中一项吸收的真实刺击让小刀付出冷却；护盾已作过答的受击的击杀发现它们每一项都“与我无关”；它们的击杀钩子仍能挡下普通的
 * 击杀；血量模式关闭时每一项都像以往一样挡下击杀。另外检验民主盾牌的正面、其体力代价（含原版自身的正面格挡）以及防弹衣——对血量池
 * 覆盖的受害者它只是护甲。
 *
 * <p>测试支架沿用 {@code BodyHitGameTest}：从未加入的真实服务端玩家、每个测试一个服务器任务，并在 {@code finally} 中把所有全局
 * 状态恢复原状。</p>
 */
public final class ShieldHitGameTest implements FabricGameTest {
    /** One pixel of the player model at scale 1. / 1 倍缩放下玩家模型的一个像素。 */
    private static final double PX = 1.875 / 32.0;
    /** How far in front of the victim the attacker's eyes are. / 攻击者的眼睛位于受害者前方的距离。 */
    private static final double STRIKE_DISTANCE = 2.0;
    /** The victim faces west (-X). / 受害者面朝西（-X）。 */
    private static final float VICTIM_YAW = 90.0F;
    /** An attacker in front of that victim looks east (+X). / 位于该受害者前方的攻击者朝东（+X）看。 */
    private static final float STRIKER_YAW = -90.0F;
    /** The height above the victim's soles at which a look passes the chest. / 视线穿过胸部时距受害者脚底的高度。 */
    private static final double CHEST_UP = 20 * PX;
    /** Stamina ticks the Democracy Shield holder starts with. / 民主盾牌持有者起始的体力刻数。 */
    private static final float STAMINA = 200.0F;
    /** What one blocked knife hit costs: 5 points of 10 ticks. / 挡下一次小刀受击的代价：5 点，每点 10 刻。 */
    private static final float KNIFE_BLOCK_TICKS = BodyguardRules.staminaCostTicks(BodyguardRules.SHIELD_BLOCK_POINTS);

    private static final Set<BodyPart> HEAD = EnumSet.of(BodyPart.HEAD);
    private static final Set<BodyPart> CHEST = EnumSet.of(BodyPart.CHEST);
    private static final int[] WHOLE = {35, 85, 70, 60, 60, 65, 65};

    /**
     * Every shield takes a 0.1 hit that a player answers for whole: it is spent (the Democracy Shield pays its flat
     * stamina instead), the pool and the outcome say nothing landed, and with the layer gone the same hit lands.
     * 每一项护盾都把一次由玩家负责的 0.1 受击整个接下：它被消耗（民主盾牌则付出固定的体力），血量池与结果都表明什么也没落下；层
     * 没了之后，同样的一击照常落下。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void everyShieldTakesAWholeHitAndTheNextOneLands(TestContext context) {
        Round round = new Round(context, "whole");
        try {
            ServerPlayerEntity victim = round.victim;
            ServerPlayerEntity attacker = round.attacker;
            round.begin(true, WatheRoles.KILLER, WatheRoles.CIVILIAN);
            for (Shield shield : shields(round)) {
                round.body.restoreAll();
                shield.arm.accept(victim);
                check(shield.up.test(victim), shield.name + " is up");
                BodyHitOutcome outcome = click(victim, attacker);
                check(outcome == BodyHitOutcome.ABSORBED, shield.name + " absorbs a 0.1 hit: " + outcome);
                checkPool(round.body, shield.name + ": an absorbed hit leaves the pool whole", WHOLE);
                check(!shield.up.test(victim), shield.name + " is spent by one hit");
                if (shield.layer) {
                    outcome = click(victim, attacker);
                    check(outcome == BodyHitOutcome.WOUNDED, shield.name + ": with the layer gone the hit lands: "
                            + outcome);
                    checkPool(round.body, shield.name + ": the hit after the layer", 35, 84, 70, 60, 60, 65, 65);
                }
                shield.disarm.accept(victim);
            }
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * NoellesRoles' two layers as its listener spends them on a kill: one hit spends Iron Man, else one whiskey
     * level, never both; the reasons the layers exempt pass them unspent. A hit that finds psycho mode with no
     * armour left lands and does not end psycho mode. A victim with several shields spends them in the registered
     * order, one per hit.
     * NoellesRoles 的两层护盾按其监听在击杀时的方式消耗：一次受击消耗铁人，否则消耗一层威士忌，绝不同时消耗两者；护盾层豁免的
     * 死因不消耗它们而直接通过。发现疯魔模式已无剩余护甲的受击照常落下，且不会结束疯魔模式。拥有多项护盾的受害者按注册顺序消耗
     * 它们，每次受击消耗一项。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void ironManGoesFirstAndExemptReasonsPass(TestContext context) {
        Round round = new Round(context, "layers");
        try {
            ServerPlayerEntity victim = round.victim;
            ServerPlayerEntity attacker = round.attacker;
            round.begin(true, WatheRoles.KILLER, WatheRoles.CIVILIAN);
            IronManPlayerComponent ironMan = IronManPlayerComponent.KEY.get(victim);
            ironMan.applyBuff();
            victim.addStatusEffect(new StatusEffectInstance(ModEffects.WHISKEY_SHIELD, 400, 1));

            check(click(victim, attacker) == BodyHitOutcome.ABSORBED, "the first hit is absorbed");
            check(!ironMan.hasBuff() && whiskeyLayers(victim) == 2, "the first hit spent Iron Man only: whiskey "
                    + whiskeyLayers(victim));
            check(click(victim, attacker) == BodyHitOutcome.ABSORBED && whiskeyLayers(victim) == 1,
                    "the second hit spent one whiskey level: " + whiskeyLayers(victim));
            BodyHitOutcome exempt = BodyDamageService.land(BodyHit.of(victim,
                    victim.getDamageSources().playerAttack(attacker), attacker,
                    GameConstants.DeathReasons.SHOT_INNOCENT).on(CHEST, 0.1F).build());
            check(exempt == BodyHitOutcome.WOUNDED && whiskeyLayers(victim) == 1,
                    "an exempt reason passes the whiskey unspent: " + exempt);
            check(click(victim, attacker) == BodyHitOutcome.ABSORBED && whiskeyLayers(victim) == 0,
                    "the third hit spent the last whiskey level");
            check(click(victim, attacker) == BodyHitOutcome.WOUNDED, "then the hit lands");

            PlayerPsychoComponent psycho = PlayerPsychoComponent.KEY.get(victim);
            psycho.psychoTicks = 200;
            psycho.armour = 0;
            check(click(victim, attacker) == BodyHitOutcome.WOUNDED && psycho.getPsychoTicks() == 200,
                    "psycho mode with no armour left lets a hit land and goes on");

            // The order: the Democracy Shield, then Iron Man, then the Guardian Angel, then the psycho armour.
            // 顺序：民主盾牌，然后铁人，然后守护天使，然后疯魔护甲。
            psycho.armour = 1;
            victim.addStatusEffect(new StatusEffectInstance(GuardianAngelEffects.guardianShield(), 200));
            ironMan.applyBuff();
            raiseShield(victim);
            check(click(victim, attacker) == BodyHitOutcome.ABSORBED && ironMan.hasBuff()
                    && PlayerStaminaComponent.KEY.get(victim).getSprintingTicks() < STAMINA,
                    "the Democracy Shield is asked first");
            lowerShield(victim);
            check(click(victim, attacker) == BodyHitOutcome.ABSORBED && !ironMan.hasBuff()
                    && victim.hasStatusEffect(GuardianAngelEffects.guardianShield()), "then Iron Man");
            check(click(victim, attacker) == BodyHitOutcome.ABSORBED && psycho.getArmour() == 1
                    && !victim.hasStatusEffect(GuardianAngelEffects.guardianShield()), "then the Guardian Angel");
            check(click(victim, attacker) == BodyHitOutcome.ABSORBED && psycho.getArmour() == 0,
                    "then the psycho armour");
            psycho.psychoTicks = 0;
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * A real stab through Wathe's receiver that a shield absorbs whole costs what a kill costs: the knife cools down
     * and the stance ends; the victim is untouched and the layer is gone.
     * 经由 Wathe 接收器、被护盾整个吸收的真实刺击付出一次击杀的代价：小刀进入冷却，架势结束；受害者毫发无损，护盾层没了。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void anAbsorbedStabPaysTheKnifeCooldown(TestContext context) {
        Round round = new Round(context, "stab");
        try {
            ServerPlayerEntity attacker = round.attacker;
            ServerPlayerEntity victim = round.victim;
            round.begin(true, WatheRoles.KILLER, WatheRoles.CIVILIAN);
            round.join(victim);
            aim(attacker, round.feet, CHEST_UP);
            round.sharpen();
            victim.addStatusEffect(new StatusEffectInstance(ModEffects.WHISKEY_SHIELD, 400, 0));

            round.stab();
            checkPool(round.body, "a stab the whiskey absorbed", WHOLE);
            check(whiskeyLayers(victim) == 0, "the stab spent the whiskey");
            check(cooling(attacker), "an absorbed stab pays the knife's cooldown");
            check(!round.stance.isActive(), "an absorbed stab ends the stance");
            check(!round.game.isPlayerDead(victim.getUuid()), "an absorbed stab kills nobody");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * One ask per hit. Inside the kill of a hit the shields have already answered, every shield's kill hook answers
     * "not mine": armed right there, none of them stops the kill. Outside it, with health mode on, the same kill hooks
     * still stop a plain Wathe kill (weapons not yet on the pool), each spending itself.
     * 每次受击只问一次。在护盾已作过答的受击的击杀之中，每一项护盾的击杀钩子都回答“与我无关”：即便就在那里挂上护盾，也没有一项
     * 能挡下击杀。在其之外，血量模式开启时，同样的击杀钩子仍会挡下普通的 Wathe 击杀（尚未接入血量池的武器），并各自被消耗。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theKillOfAnAnsweredHitSpendsNoShieldAgain(TestContext context) {
        Round round = new Round(context, "scope");
        try {
            ServerPlayerEntity victim = round.victim;
            ServerPlayerEntity attacker = round.attacker;
            round.begin(true, WatheRoles.KILLER, WatheRoles.CIVILIAN);
            for (Shield shield : shields(round)) {
                round.body.restoreAll();
                BodyHit lethal = BodyHit.of(victim, victim.getDamageSources().playerAttack(attacker), attacker,
                        GameConstants.DeathReasons.KNIFE).on(HEAD, 4.0F).build();
                boolean[] armed = new boolean[1];
                BodyHitOutcome outcome = BodyDamageService.land(lethal, () -> {
                    check(BodyHitScope.shieldsAnswered(victim), "the kill runs in the scope");
                    shield.arm.accept(victim);
                    armed[0] = shield.up.test(victim);
                    GameFunctions.killPlayer(victim, true, attacker, lethal.deathReason());
                });
                check(armed[0], shield.name + " was up in the kill");
                check(outcome == BodyHitOutcome.LETHAL && round.game.isPlayerDead(victim.getUuid()),
                        shield.name + " does not stop the kill of a hit it answered: " + outcome);
                shield.disarm.accept(victim);
                round.revive(victim);

                shield.arm.accept(victim);
                GameFunctions.killPlayer(victim, true, attacker, GameConstants.DeathReasons.KNIFE);
                check(!round.game.isPlayerDead(victim.getUuid()), shield.name + " still stops a plain kill");
                check(!shield.up.test(victim), shield.name + " is spent by the plain kill");
                shield.disarm.accept(victim);
            }
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * A lethal hit that pierced a layer reaches the kill in the scope: the kill spends no second unit of that layer
     * (psycho armour with two layers, whiskey with two levels) and the victim dies.
     * 击穿一层护盾的致死受击在作用域内走到击杀：击杀不会再消耗该护盾的第二个单位（两层的疯魔护甲、两级的威士忌），受害者死亡。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aPiercingLethalHitSpendsOneUnitOnly(TestContext context) {
        Round round = new Round(context, "pierce");
        try {
            ServerPlayerEntity victim = round.victim;
            ServerPlayerEntity attacker = round.attacker;
            round.begin(true, WatheRoles.KILLER, WatheRoles.CIVILIAN);

            PlayerPsychoComponent psycho = PlayerPsychoComponent.KEY.get(victim);
            psycho.psychoTicks = 200;
            psycho.armour = 2;
            int[] armourInKill = {-1};
            BodyHit hit = BodyHit.of(victim, victim.getDamageSources().playerAttack(attacker), attacker,
                    GameConstants.DeathReasons.KNIFE).on(HEAD, 4.0F).piercing(1).build();
            BodyHitOutcome outcome = BodyDamageService.land(hit, () -> {
                armourInKill[0] = psycho.getArmour();
                GameFunctions.killPlayer(victim, true, attacker, hit.deathReason());
            });
            check(armourInKill[0] == 1, "the hit spent one psycho layer: " + armourInKill[0]);
            check(outcome == BodyHitOutcome.LETHAL && round.game.isPlayerDead(victim.getUuid()),
                    "the kill spent no second psycho layer: " + outcome);
            psycho.psychoTicks = 0;
            psycho.armour = 0;
            round.revive(victim);

            victim.addStatusEffect(new StatusEffectInstance(ModEffects.WHISKEY_SHIELD, 400, 1));
            int[] whiskeyInKill = {-1};
            BodyHit second = BodyHit.of(victim, victim.getDamageSources().playerAttack(attacker), attacker,
                    GameConstants.DeathReasons.KNIFE).on(HEAD, 4.0F).piercing(1).build();
            outcome = BodyDamageService.land(second, () -> {
                whiskeyInKill[0] = whiskeyLayers(victim);
                GameFunctions.killPlayer(victim, true, attacker, second.deathReason());
            });
            check(whiskeyInKill[0] == 1, "the hit spent one whiskey level: " + whiskeyInKill[0]);
            // Had the kill spent the level left, it would have been cancelled and rolled back.
            // 若击杀消耗了剩下的那一级，它就会被取消并回滚。
            check(outcome == BodyHitOutcome.LETHAL && round.game.isPlayerDead(victim.getUuid()),
                    "the kill spent no second whiskey level: " + outcome);
            victim.removeStatusEffect(ModEffects.WHISKEY_SHIELD);
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * The Democracy Shield blocks a hit only from the front, whole, for its flat price (5 points, 50 stamina ticks,
     * whatever the damage), and lets a hit from behind land without charging anything. Without an origin it faces the
     * killer, as the kill does; with neither it blocks nothing. A vanilla frontal knife click it blocks costs the same
     * stamina and the attacker's cooldown, a swing inside the hurt cooldown nothing; with health mode off vanilla's
     * block stays free.
     * 民主盾牌只挡正面的受击，整个挡下，付出固定代价（5 点，即 50 刻体力，与伤害无关）；来自背后的受击照常落下且不收取任何代价。
     * 没有来源位置时它以凶手为准，与击杀一致；两者都没有时它什么都不挡。它挡下的正面原版小刀左键付出同样的体力，攻击者付出冷却，
     * 受击冷却期内的挥击不付任何代价；血量模式关闭时原版的格挡仍然免费。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theDemocracyShieldBlocksTheFrontForStamina(TestContext context) {
        Round round = new Round(context, "democracy");
        try {
            ServerPlayerEntity victim = round.victim;
            ServerPlayerEntity attacker = round.attacker;
            round.begin(true, WatheRoles.KILLER, WatheRoles.CIVILIAN);
            raiseShield(victim);
            PlayerStaminaComponent stamina = PlayerStaminaComponent.KEY.get(victim);
            DamageSource source = victim.getDamageSources().playerAttack(attacker);
            Vec3d front = attacker.getEyePos();
            Vec3d behind = new Vec3d(round.feet.x + STRIKE_DISTANCE, front.y, front.z);

            BodyHit big = BodyHit.of(victim, source, attacker, GameConstants.DeathReasons.KNIFE)
                    .on(CHEST, 30.0F).from(front).build();
            check(BodyDamageService.land(big) == BodyHitOutcome.ABSORBED, "a frontal hit is blocked whole");
            checkPool(round.body, "a blocked hit", WHOLE);
            near(stamina.getSprintingTicks(), STAMINA - KNIFE_BLOCK_TICKS, "a block costs its flat price");

            BodyHit fromBehind = BodyHit.of(victim, source, attacker, GameConstants.DeathReasons.KNIFE)
                    .on(CHEST, 0.1F).from(behind).build();
            check(BodyDamageService.land(fromBehind) == BodyHitOutcome.WOUNDED, "a hit from behind lands");
            near(stamina.getSprintingTicks(), STAMINA - KNIFE_BLOCK_TICKS, "a hit from behind costs nothing");

            round.body.restoreAll();
            check(click(victim, attacker) == BodyHitOutcome.ABSORBED, "without an origin it faces the killer");
            near(stamina.getSprintingTicks(), STAMINA - 2 * KNIFE_BLOCK_TICKS, "the same flat price for 0.1");
            BodyHit nobody = BodyHit.of(victim, source, null, GameConstants.DeathReasons.KNIFE)
                    .on(CHEST, 0.1F).build();
            check(BodyDamageService.land(nobody) == BodyHitOutcome.WOUNDED, "with neither origin nor killer it lands");
            BodyHit unpriced = BodyHit.of(victim, source, attacker, GameConstants.DeathReasons.SHOT_INNOCENT)
                    .on(CHEST, 0.1F).from(front).build();
            check(BodyDamageService.land(unpriced) == BodyHitOutcome.WOUNDED, "a reason outside its table lands");
            near(stamina.getSprintingTicks(), STAMINA - 2 * KNIFE_BLOCK_TICKS, "and costs nothing");

            // Vanilla's own frontal block of the knife's plain click. / 原版自身对小刀普通左键的正面格挡。
            round.body.restoreAll();
            round.world.getServer().setPvpEnabled(true);
            endJoinProtection(victim);
            aim(attacker, round.feet, CHEST_UP);
            round.sharpen();
            float before = stamina.getSprintingTicks();
            victim.timeUntilRegen = 0;
            attacker.attack(victim);
            checkPool(round.body, "a click vanilla blocked", WHOLE);
            near(stamina.getSprintingTicks(), before - KNIFE_BLOCK_TICKS, "vanilla's block costs the flat price");
            check(cooling(attacker) && !round.stance.isActive(), "a click the shield blocked costs the attacker a kill");
            before = stamina.getSprintingTicks();
            victim.damage(source, 1.0F);
            near(stamina.getSprintingTicks(), before, "a swing inside the hurt cooldown is no hit and costs nothing");

            round.mode.setEnabled(false);
            attacker.getItemCooldownManager().remove(WatheItems.KNIFE);
            before = stamina.getSprintingTicks();
            victim.timeUntilRegen = 0;
            attacker.attack(victim);
            near(stamina.getSprintingTicks(), before, "with health mode off vanilla's block is free");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * The vest is armour only for a victim the pool covers: a hit on the chest wears it and lands reduced, a plain
     * kill goes through it, and the Partygoer does not count it as a layer. With health mode off it stops one kill
     * and breaks, and counts as a layer, as before.
     * 对血量池覆盖的受害者，防弹衣只是护甲：落在胸部的受击损耗它并以削弱后的数值落下，普通击杀穿过它，派对客也不把它算作一层。
     * 血量模式关闭时它挡下一次击杀后报废，并算作一层，与以往一致。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theVestIsArmourOnlyOnThePool(TestContext context) {
        Round round = new Round(context, "vest");
        try {
            ServerPlayerEntity victim = round.victim;
            ServerPlayerEntity attacker = round.attacker;
            round.begin(true, WatheRoles.KILLER, WatheRoles.CIVILIAN);
            ItemStack vest = new ItemStack(SparkDlcItems.bodyguardVest());
            victim.equipStack(EquipmentSlot.CHEST, vest);
            check(PartygoerShieldLayers.count(victim) == 0, "on the pool the vest is no layer to the Partygoer");

            BodyHitOutcome outcome = BodyDamageService.damageThroughArmor(victim, CHEST, 2.0F,
                    victim.getDamageSources().playerAttack(attacker), attacker, GameConstants.DeathReasons.KNIFE);
            check(outcome == BodyHitOutcome.WOUNDED, "a hit on the vest lands: " + outcome);
            check(round.body.health(BodyPart.CHEST) > 65 && vest.getDamage() > 0
                            && victim.getEquippedStack(EquipmentSlot.CHEST) == vest,
                    "reduced, the vest worn and still on: chest " + round.body.health(BodyPart.CHEST) + ", wear "
                            + vest.getDamage());

            GameFunctions.killPlayer(victim, true, attacker, GameConstants.DeathReasons.KNIFE);
            check(round.game.isPlayerDead(victim.getUuid()), "on the pool the vest stops no kill");
            round.revive(victim);

            round.mode.setEnabled(false);
            victim.equipStack(EquipmentSlot.CHEST, new ItemStack(SparkDlcItems.bodyguardVest()));
            check(PartygoerShieldLayers.count(victim) == 1, "with health mode off the vest is a layer");
            GameFunctions.killPlayer(victim, true, attacker, GameConstants.DeathReasons.KNIFE);
            check(!round.game.isPlayerDead(victim.getUuid()), "with health mode off the vest stops the kill");
            check(victim.getEquippedStack(EquipmentSlot.CHEST).isEmpty(), "and breaks");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * With health mode off every shield stops the real kill exactly as before and is spent by it.
     * 血量模式关闭时，每一项护盾都与以往完全一样地挡下真实的击杀并因此被消耗。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void withHealthModeOffEveryShieldStopsAKillAsBefore(TestContext context) {
        Round round = new Round(context, "off");
        try {
            ServerPlayerEntity victim = round.victim;
            ServerPlayerEntity attacker = round.attacker;
            round.begin(false, WatheRoles.KILLER, WatheRoles.CIVILIAN);
            check(!BodyDamageService.applies(victim), "health mode is off");
            for (Shield shield : shields(round)) {
                shield.arm.accept(victim);
                GameFunctions.killPlayer(victim, true, attacker, GameConstants.DeathReasons.KNIFE);
                check(!round.game.isPlayerDead(victim.getUuid()), shield.name + " stops the kill");
                check(!shield.up.test(victim), shield.name + " is spent by it");
                shield.disarm.accept(victim);
                GameFunctions.killPlayer(victim, true, attacker, GameConstants.DeathReasons.KNIFE);
                check(round.game.isPlayerDead(victim.getUuid()), "without " + shield.name + " the kill commits");
                round.revive(victim);
            }
        } finally {
            round.restore();
        }
        context.complete();
    }

    // ---- Shields / 护盾 ----

    /**
     * One protection, armed with exactly one unit. {@code up} says whether that unit is still there (for the Democracy
     * Shield, which is not consumed: whether its stamina is untouched); {@code layer} whether it is a consumable layer.
     * 一项保护，恰好挂上一个单位。{@code up} 表示该单位是否仍在（民主盾牌不会被消耗：表示其体力是否未被扣除）；{@code layer}
     * 表示它是否是可消耗的护盾层。
     */
    private record Shield(String name, boolean layer, Consumer<ServerPlayerEntity> arm,
                          Predicate<ServerPlayerEntity> up, Consumer<ServerPlayerEntity> disarm) {
    }

    private static List<Shield> shields(Round round) {
        return List.of(
                new Shield("the Democracy Shield", false, ShieldHitGameTest::raiseShield,
                        player -> PlayerStaminaComponent.KEY.get(player).getSprintingTicks() >= STAMINA,
                        ShieldHitGameTest::lowerShield),
                new Shield("the Ninja's parry", true, player -> {
                    round.game.addRole(player, SparkDlcRoles.ninja());
                    WitchPlayerComponent.KEY.get(player).beginNinjaParryWindow(50);
                }, player -> WitchPlayerComponent.KEY.get(player).isNinjaParryActive(), player -> {
                    WitchPlayerComponent.KEY.get(player).clearNinjaParryWindow();
                    round.game.addRole(player, WatheRoles.CIVILIAN);
                }),
                new Shield("the Guardian Angel's shield", true,
                        player -> player.addStatusEffect(new StatusEffectInstance(GuardianAngelEffects.guardianShield(),
                                200)),
                        player -> player.hasStatusEffect(GuardianAngelEffects.guardianShield()),
                        player -> player.removeStatusEffect(GuardianAngelEffects.guardianShield())),
                new Shield("Iron Man", true, player -> IronManPlayerComponent.KEY.get(player).applyBuff(),
                        player -> IronManPlayerComponent.KEY.get(player).hasBuff(),
                        player -> IronManPlayerComponent.KEY.get(player).removeBuff()),
                new Shield("the whiskey shield", true,
                        player -> player.addStatusEffect(new StatusEffectInstance(ModEffects.WHISKEY_SHIELD, 400, 0)),
                        player -> player.hasStatusEffect(ModEffects.WHISKEY_SHIELD),
                        player -> player.removeStatusEffect(ModEffects.WHISKEY_SHIELD)),
                new Shield("the Otherworld shield", true, player -> {
                    SpecterSecondSkillComponent specter = SpecterSecondSkillComponent.KEY.get(player);
                    specter.clear();
                    check(specter.activate(1), "the Otherworld window opens");
                }, player -> SpecterSecondSkillComponent.KEY.get(player).getShieldLayers() > 0,
                        player -> SpecterSecondSkillComponent.KEY.get(player).clear()),
                new Shield("the psycho armour", true, player -> {
                    PlayerPsychoComponent psycho = PlayerPsychoComponent.KEY.get(player);
                    psycho.psychoTicks = 200;
                    psycho.armour = 1;
                }, player -> PlayerPsychoComponent.KEY.get(player).getArmour() > 0, player -> {
                    PlayerPsychoComponent psycho = PlayerPsychoComponent.KEY.get(player);
                    psycho.psychoTicks = 0;
                    psycho.armour = 0;
                })
        );
    }

    /** The Democracy Shield in the main hand, raised long enough to block, with a full bar. / 主手的民主盾牌，举起足够久可格挡，体力满。 */
    private static void raiseShield(ServerPlayerEntity player) {
        if (player.isUsingItem()) {
            player.clearActiveItem();
        }
        player.getInventory().selectedSlot = 0;
        player.getInventory().setStack(0, new ItemStack(SparkDlcItems.democracyShield()));
        player.setCurrentHand(Hand.MAIN_HAND);
        setUseTicks(player, 10);
        PlayerStaminaComponent stamina = PlayerStaminaComponent.KEY.get(player);
        stamina.setMaxSprintTime((int) STAMINA);
        stamina.setSprintingTicks(STAMINA);
        stamina.setExhausted(false);
    }

    private static void lowerShield(ServerPlayerEntity player) {
        player.clearActiveItem();
        player.getInventory().setStack(0, ItemStack.EMPTY);
        PlayerStaminaComponent.KEY.get(player).reset();
    }

    /** A 0.1 hit on the chest that {@code attacker} answers for, as the knife's click. / 由 {@code attacker} 负责、落在胸部的 0.1 受击，如同小刀的左键。 */
    private static BodyHitOutcome click(ServerPlayerEntity victim, ServerPlayerEntity attacker) {
        return BodyDamageService.damageThroughArmor(victim, CHEST, BladeRules.KNIFE_PLAIN_DAMAGE,
                victim.getDamageSources().playerAttack(attacker), attacker, GameConstants.DeathReasons.KNIFE);
    }

    private static int whiskeyLayers(ServerPlayerEntity player) {
        StatusEffectInstance whiskey = player.getStatusEffect(ModEffects.WHISKEY_SHIELD);
        return whiskey == null ? 0 : whiskey.getAmplifier() + 1;
    }

    // ---- Harness (see BodyHitGameTest) / 测试支架（见 BodyHitGameTest） ----

    /**
     * A faked running round around a fresh attacker, who holds a Wathe knife in the selected hotbar slot, and a
     * fresh victim. Nothing global is touched before {@link #begin}; {@link #restore} puts back the round status, the
     * roles, profiles and deaths of both players, the psycho counter, the health-mode switch, the round clock, the
     * PvP switch and the bodies, and takes the victim out of the world again.
     * 围绕一名新建攻击者（其选中的快捷栏格中持有 Wathe 小刀）与一名新建受害者伪造的进行中对局。在 {@link #begin} 之前不触碰任何
     * 全局状态；{@link #restore} 会恢复对局状态、两名玩家的身份、档案与死亡记录、狂暴计数、血量模式开关、对局时钟、PvP 开关与
     * 尸体，并把受害者重新移出世界。
     */
    private static final class Round {
        final ServerWorld world;
        final GameWorldComponent game;
        final HealthModeComponent mode;
        final ServerPlayerEntity attacker;
        final ServerPlayerEntity victim;
        final BodyHealthComponent body;
        final BladeStanceComponent stance;
        final Vec3d feet;
        private final GameTimeComponent clock;
        private final GameWorldComponent.GameStatus statusBefore;
        private final boolean modeBefore;
        private final int timeBefore;
        private final int psychosBefore;
        private final boolean pvpBefore;
        private boolean joined;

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
            attacker = newPlayer(context, name + "_attacker");
            victim = newPlayer(context, name + "_victim");
            feet = stand(context, victim);
            body = BodyHealthComponent.KEY.get(victim);
            stance = BladeStanceComponent.KEY.get(attacker);
            attacker.getInventory().selectedSlot = 0;
            attacker.getInventory().setStack(0, new ItemStack(WatheItems.KNIFE));
            aim(attacker, feet, CHEST_UP);
            // See BodyDamageGameTest.Round: a test may start inside the fade of Wathe's own stop at server start.
            // 见 BodyDamageGameTest.Round：测试可能在服务器启动时 Wathe 自身停止流程的淡出期间开始。
            if (statusBefore == GameWorldComponent.GameStatus.STOPPING && game.getRoles().isEmpty()) {
                game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
            }
            check(!game.isRunning(), "no round runs when a test starts: " + statusBefore);
        }

        void begin(boolean healthMode, Role attackerRole, Role victimRole) {
            mode.setEnabled(healthMode);
            game.addRole(attacker, attackerRole);
            game.addRole(victim, victimRole);
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            check(game.isRunning() && GameFunctions.isPlayerPlayingAndAlive(attacker)
                    && GameFunctions.isPlayerPlayingAndAlive(victim), "the faked round counts both players as alive");
        }

        /** Puts the victim into the world, where Wathe's receiver finds it by its entity id. / 把受害者放入世界，使 Wathe 的接收器能按实体 id 找到它。 */
        void join(ServerPlayerEntity player) {
            check(world.spawnEntity(player) && world.getEntityById(player.getId()) == player,
                    "the victim is in the world");
            joined = true;
        }

        /** Raises the knife and holds it for its windup: the stance starts. / 举起小刀并按住到前摇：架势开始。 */
        void sharpen() {
            attacker.interactionManager.interactItem(attacker, world, attacker.getMainHandStack(), Hand.MAIN_HAND);
            check(attacker.isUsingItem(), "the use key raises the knife");
            setUseTicks(attacker, WatheKnife.WINDUP_TICKS);
            stance.serverTick();
            check(stance.isActive() && stance.ticksLeft() == BladeRules.STANCE_TICKS, "sharpening raised the stance");
        }

        /** The attacker's stab packet at the victim, through Wathe's receiver. / 攻击者刺向受害者的数据包，经由 Wathe 的接收器。 */
        void stab() {
            new KnifeStabPayload.Receiver().receive(new KnifeStabPayload(victim.getId()), new Sender(attacker));
        }

        /** Brings a dead player back into the round, whole and where the victim stands. / 让死亡的玩家回到对局，状态完整并站回原位。 */
        void revive(ServerPlayerEntity player) {
            ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().remove(player.getUuid());
            bodiesOf(player).forEach(Entity::discard);
            player.changeGameMode(GameMode.SURVIVAL);
            player.setPosition(feet);
            player.setHeadYaw(VICTIM_YAW);
            BodyHealthComponent.KEY.get(player).restoreAll();
            check(GameFunctions.isPlayerPlayingAndAlive(player) && !player.isSpectator(), "the revived player is alive");
        }

        List<PlayerBodyEntity> bodiesOf(ServerPlayerEntity player) {
            UUID uuid = player.getUuid();
            return world.getEntitiesByClass(PlayerBodyEntity.class, new Box(feet, feet).expand(16.0),
                    corpse -> uuid.equals(corpse.getPlayerUuid()));
        }

        void restore() {
            if (game.getGameStatus() != statusBefore) {
                game.setGameStatus(statusBefore);
            }
            for (ServerPlayerEntity player : List.of(attacker, victim)) {
                game.getRoles().remove(player.getUuid());
                game.getGameProfiles().remove(player.getUuid());
                ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().remove(player.getUuid());
                bodiesOf(player).forEach(Entity::discard);
            }
            if (joined) {
                victim.remove(Entity.RemovalReason.DISCARDED);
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

    /** The context of a packet {@code player} sent. / {@code player} 所发数据包的上下文。 */
    private record Sender(ServerPlayerEntity player) implements ServerPlayNetworking.Context {
        @Override
        public MinecraftServer server() {
            return player.getServer();
        }

        @Override
        public PacketSender responseSender() {
            throw new UnsupportedOperationException("a knife stab answers nothing");
        }
    }

    /** See {@code BodyDamageGameTest#newPlayer}. / 见 {@code BodyDamageGameTest#newPlayer}。 */
    private static ServerPlayerEntity newPlayer(TestContext context, String name) {
        ServerWorld world = context.getWorld();
        UUID uuid = UUID.nameUUIDFromBytes(("sparkdlc-gametest-shield-hit-" + name).getBytes(StandardCharsets.UTF_8));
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

    /** See {@code BodyDamageGameTest#endJoinProtection}. / 见 {@code BodyDamageGameTest#endJoinProtection}。 */
    private static void endJoinProtection(ServerPlayerEntity player) {
        try {
            Field ticks = ServerPlayerEntity.class.getDeclaredField("joinInvulnerabilityTicks");
            ticks.setAccessible(true);
            ticks.setInt(player, 0);
        } catch (ReflectiveOperationException failure) {
            throw new GameTestException("cannot end the join protection of the test player: " + failure);
        }
    }

    /** See {@code KnifeBladeGameTest#setUseTicks}. / 见 {@code KnifeBladeGameTest#setUseTicks}。 */
    private static void setUseTicks(ServerPlayerEntity player, int ticks) {
        check(player.isUsingItem(), "an item is in use");
        try {
            Field left = LivingEntity.class.getDeclaredField("itemUseTimeLeft");
            left.setAccessible(true);
            left.setInt(player, player.getActiveItem().getMaxUseTime(player) - ticks);
        } catch (ReflectiveOperationException failure) {
            throw new GameTestException("cannot age the item use of the test player: " + failure);
        }
        check(player.getItemUseTime() == ticks, "the item use is " + player.getItemUseTime() + " ticks old");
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

    /** See {@code KnifeBladeGameTest#aim}. / 见 {@code KnifeBladeGameTest#aim}。 */
    private static void aim(ServerPlayerEntity attacker, Vec3d feet, double targetUp) {
        double eyeUp = 28 * PX;
        Vec3d eyes = new Vec3d(feet.x - STRIKE_DISTANCE, feet.y + eyeUp, feet.z + 2 * PX);
        attacker.setPosition(eyes.x, eyes.y - attacker.getStandingEyeHeight(), eyes.z);
        attacker.setYaw(STRIKER_YAW);
        attacker.setHeadYaw(STRIKER_YAW);
        // A positive pitch looks down. / 俯仰角为正表示向下看。
        attacker.setPitch((float) Math.toDegrees(Math.atan2(eyeUp - targetUp, STRIKE_DISTANCE)));
        check(attacker.getEyePos().distanceTo(eyes) < 1.0e-6, "the attacker's eyes are where the test put them");
    }

    private static boolean cooling(ServerPlayerEntity player) {
        return player.getItemCooldownManager().isCoolingDown(WatheItems.KNIFE);
    }

    private static void checkPool(BodyHealthComponent body, String what, int... expected) {
        int[] actual = new int[BodyPart.values().length];
        for (BodyPart part : BodyPart.values()) {
            actual[part.ordinal()] = body.health(part);
        }
        check(Arrays.equals(actual, expected), what + ": expected " + Arrays.toString(expected) + " but was "
                + Arrays.toString(actual));
    }

    private static void near(float actual, float expected, String what) {
        check(Math.abs(actual - expected) < 1.0e-3F, what + ": expected " + expected + " but was " + actual);
    }

    private static void check(boolean condition, String what) {
        if (!condition) {
            throw new GameTestException(what);
        }
    }
}
