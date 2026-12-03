package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.component.WitchPlayerComponent;
import dev.caecorthus.sparkdlc.health.BodyDamageService;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.attack.api.AttackOutcome;
import dev.caecorthus.sparkdlc.attack.api.AttackScope;
import dev.caecorthus.sparkdlc.attack.api.Attacks;
import dev.caecorthus.sparkdlc.trait.api.TraitAssignmentReason;
import dev.caecorthus.sparkdlc.trait.api.TraitIds;
import dev.caecorthus.sparkdlc.trait.api.TraitRemovalReason;
import dev.caecorthus.sparkdlc.trait.component.TraitPlayerComponent;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.jester.JesterPlayerComponent;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.item.blade.BladeRules;
import dev.caecorthus.sparkdlc.item.blade.BladeStanceComponent;
import dev.caecorthus.sparkdlc.item.knife.WatheKnife;
import dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor;
import dev.caecorthus.sparkdlc.role.civilian.bodyguard.BodyguardRules;
import dev.caecorthus.sparkdlc.role.civilian.guardianangel.GuardianAngelEffects;
import dev.caecorthus.sparkdlc.role.civilian.savior.SaviorRules;
import dev.caecorthus.sparkdlc.role.civilian.usec.UsecAmmoType;
import dev.caecorthus.sparkdlc.role.civilian.usec.UsecShieldPierce;
import dev.caecorthus.sparkdlc.role.killer.partyanimal.PartygoerShieldLayers;
import dev.caecorthus.sparkdlc.role.killer.dream.DreamRole;
import dev.caecorthus.sparkdlc.role.killer.dream.DreamStrengthFixture;
import dev.caecorthus.sparkdlc.role.killer.specter.SpecterSecondSkillComponent;
import dev.caecorthus.sparkdlc.role.neutral.dualfaced.DualFacedCurtainShieldFixture;
import dev.caecorthus.sparkdlc.role.killer.bellringer.BellRingerShieldFixture;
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
import net.minecraft.util.Identifier;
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
 * shield, NoellesRoles' Iron Man and whiskey, the Specter's Otherworld shield, the Two-Faced curtain shield, the Bell
 * Ringer's earned layer and Wathe's psycho armour. Checked on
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
 * 守护天使护盾、NoellesRoles 的铁人与威士忌、幽魂的里世界护盾、双面怜人的谢幕护盾、敲钟人获得的护盾层以及 Wathe 的疯魔护甲。
 * 在伪造的进行中对局里，对真实的服务端玩家，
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
    private static final int[] WHOLE = {35, 85, 70, 60, 60, 65, 65, 20, 20};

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
                AttackOutcome outcome = click(victim, attacker);
                check(outcome == AttackOutcome.ABSORBED, shield.name + " absorbs a 0.1 hit: " + outcome);
                checkPool(round.body, shield.name + ": an absorbed hit leaves the pool whole", WHOLE);
                check(!shield.up.test(victim), shield.name + " is spent by one hit");
                if (shield.layer) {
                    outcome = click(victim, attacker);
                    check(outcome == AttackOutcome.WOUNDED, shield.name + ": with the layer gone the hit lands: "
                            + outcome);
                    checkPool(round.body, shield.name + ": the hit after the layer",
                            35, 84, 70, 60, 60, 65, 65, 20, 20);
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

            check(click(victim, attacker) == AttackOutcome.ABSORBED, "the first hit is absorbed");
            check(!ironMan.hasBuff() && whiskeyLayers(victim) == 2, "the first hit spent Iron Man only: whiskey "
                    + whiskeyLayers(victim));
            check(click(victim, attacker) == AttackOutcome.ABSORBED && whiskeyLayers(victim) == 1,
                    "the second hit spent one whiskey level: " + whiskeyLayers(victim));
            AttackOutcome exempt = BodyDamageService.land(BodyHit.of(victim,
                    victim.getDamageSources().playerAttack(attacker), attacker,
                    GameConstants.DeathReasons.SHOT_INNOCENT).on(CHEST, 0.1F).build());
            check(exempt == AttackOutcome.WOUNDED && whiskeyLayers(victim) == 1,
                    "an exempt reason passes the whiskey unspent: " + exempt);
            check(click(victim, attacker) == AttackOutcome.ABSORBED && whiskeyLayers(victim) == 0,
                    "the third hit spent the last whiskey level");
            check(click(victim, attacker) == AttackOutcome.WOUNDED, "then the hit lands");

            PlayerPsychoComponent psycho = PlayerPsychoComponent.KEY.get(victim);
            psycho.psychoTicks = 200;
            psycho.armour = 0;
            check(click(victim, attacker) == AttackOutcome.WOUNDED && psycho.getPsychoTicks() == 200,
                    "psycho mode with no armour left lets a hit land and goes on");

            // The order: the Democracy Shield, then Iron Man, then the Guardian Angel, then the psycho armour.
            // 顺序：民主盾牌，然后铁人，然后守护天使，然后疯魔护甲。
            psycho.armour = 1;
            victim.addStatusEffect(new StatusEffectInstance(GuardianAngelEffects.guardianShield(), 200));
            ironMan.applyBuff();
            raiseShield(victim);
            check(click(victim, attacker) == AttackOutcome.ABSORBED && ironMan.hasBuff()
                    && PlayerStaminaComponent.KEY.get(victim).getSprintingTicks() < STAMINA,
                    "the Democracy Shield is asked first");
            lowerShield(victim);
            check(click(victim, attacker) == AttackOutcome.ABSORBED && !ironMan.hasBuff()
                    && victim.hasStatusEffect(GuardianAngelEffects.guardianShield()), "then Iron Man");
            check(click(victim, attacker) == AttackOutcome.ABSORBED && psycho.getArmour() == 1
                    && !victim.hasStatusEffect(GuardianAngelEffects.guardianShield()), "then the Guardian Angel");
            check(click(victim, attacker) == AttackOutcome.ABSORBED && psycho.getArmour() == 0,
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
                AttackOutcome outcome = BodyDamageService.land(lethal, () -> {
                    check(AttackScope.answered(victim, AttackScope.Stage.SHIELDS), "the kill runs in the scope");
                    shield.arm.accept(victim);
                    armed[0] = shield.up.test(victim);
                    GameFunctions.killPlayer(victim, true, attacker, lethal.deathReason());
                });
                check(armed[0], shield.name + " was up in the kill");
                check(outcome == AttackOutcome.LETHAL && round.game.isPlayerDead(victim.getUuid()),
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
     * A protection of several layers is several layers to a piercing hit (owner 2026-11-30): psycho armour of two
     * layers takes a hit that pierces one with its second layer, both spent; a lethal hit that pierces two goes
     * through both, and its kill, in the scope, finds nothing to spend and the victim dies. The same for two whiskey
     * levels.
     * 拥有多层的保护对带穿透的受击而言就是多层（所有者 2026-11-30）：两层的疯魔护甲以第二层接下穿透一层的受击，两层都被消耗；
     * 穿透两层的致死受击穿过这两层，其击杀在作用域内没有可消耗的东西，受害者死亡。两级威士忌同理。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aPiercingHitSpendsEveryLayerItPierces(TestContext context) {
        Round round = new Round(context, "pierce");
        try {
            ServerPlayerEntity victim = round.victim;
            ServerPlayerEntity attacker = round.attacker;
            round.begin(true, WatheRoles.KILLER, WatheRoles.CIVILIAN);

            PlayerPsychoComponent psycho = PlayerPsychoComponent.KEY.get(victim);
            psycho.psychoTicks = 200;
            psycho.armour = 2;
            AttackOutcome outcome = BodyDamageService.land(knifeAtHead(victim, attacker, 1));
            check(outcome == AttackOutcome.ABSORBED && psycho.getArmour() == 0,
                    "pierce 1 into two psycho layers: the second absorbs, both spent: " + outcome + ", armour "
                            + psycho.getArmour());
            checkPool(round.body, "an absorbed piercing hit", WHOLE);

            psycho.armour = 2;
            int[] armourInKill = {-1};
            BodyHit two = knifeAtHead(victim, attacker, 2);
            outcome = BodyDamageService.land(two, () -> {
                armourInKill[0] = psycho.getArmour();
                GameFunctions.killPlayer(victim, true, attacker, two.deathReason());
            });
            check(armourInKill[0] == 0, "pierce 2 went through both psycho layers: " + armourInKill[0]);
            check(outcome == AttackOutcome.LETHAL && round.game.isPlayerDead(victim.getUuid()),
                    "and its kill commits: " + outcome);
            psycho.psychoTicks = 0;
            psycho.armour = 0;
            round.revive(victim);

            victim.addStatusEffect(new StatusEffectInstance(ModEffects.WHISKEY_SHIELD, 400, 1));
            outcome = BodyDamageService.land(knifeAtHead(victim, attacker, 1));
            check(outcome == AttackOutcome.ABSORBED && whiskeyLayers(victim) == 0,
                    "pierce 1 into two whiskey levels: the second absorbs, both spent: " + outcome);
            victim.addStatusEffect(new StatusEffectInstance(ModEffects.WHISKEY_SHIELD, 400, 1));
            int[] whiskeyInKill = {-1};
            BodyHit second = knifeAtHead(victim, attacker, 2);
            outcome = BodyDamageService.land(second, () -> {
                whiskeyInKill[0] = whiskeyLayers(victim);
                GameFunctions.killPlayer(victim, true, attacker, second.deathReason());
            });
            check(whiskeyInKill[0] == 0, "pierce 2 went through both whiskey levels: " + whiskeyInKill[0]);
            check(outcome == AttackOutcome.LETHAL && round.game.isPlayerDead(victim.getUuid()),
                    "and its kill commits: " + outcome);
            victim.removeStatusEffect(ModEffects.WHISKEY_SHIELD);
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * The Ceremonial Sword on the pool, as its kill: a hit that pierces everything spends Iron Man and one whiskey
     * level together, the Ninja's parry, the Guardian Angel's shield and one psycho layer, each once, and leaves the
     * Otherworld shield unspent; the kill of a lethal one spends no second whiskey level or psycho layer; the
     * Democracy Shield stops it whole.
     * 血量池上的仪礼剑，与其击杀一致：穿透一切的受击同时消耗铁人与一级威士忌，以及忍者格挡、守护天使护盾与一层疯魔护甲，各一次，
     * 里世界护盾不被消耗；致死一击的击杀不会再消耗第二级威士忌或第二层疯魔护甲；民主盾牌整个挡下它。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theCeremonialSwordSpendsOneUnitOfEachLayerAndPassesTheOtherworld(TestContext context) {
        Round round = new Round(context, "sword");
        try {
            ServerPlayerEntity victim = round.victim;
            ServerPlayerEntity attacker = round.attacker;
            round.begin(true, WatheRoles.KILLER, SparkDlcRoles.ninja());
            Identifier sword = SparkDlcDeathReasons.CEREMONIAL_BLADE;

            armLayers(victim);
            AttackOutcome outcome = BodyDamageService.land(weaponHit(victim, attacker, sword, CHEST, 0.1F,
                    Integer.MAX_VALUE));
            check(outcome == AttackOutcome.WOUNDED, "the sword's hit lands: " + outcome);
            checkLayers(victim, "the sword", false, 1, false, false, 2, 1);

            disarmLayers(victim);
            armLayers(victim);
            BodyHit lethal = weaponHit(victim, attacker, sword, HEAD, 4.0F, Integer.MAX_VALUE);
            int[] inKill = {-1, -1};
            outcome = BodyDamageService.land(lethal, () -> {
                GameFunctions.killPlayer(victim, true, attacker, lethal.deathReason());
                inKill[0] = whiskeyLayers(victim);
                inKill[1] = PlayerPsychoComponent.KEY.get(victim).getArmour();
            });
            check(outcome == AttackOutcome.LETHAL && round.game.isPlayerDead(victim.getUuid()),
                    "the sword's lethal hit kills: " + outcome);
            check(inKill[0] == 1 && inKill[1] == 1, "its kill spent no second whiskey level or psycho layer: whiskey "
                    + inKill[0] + ", armour " + inKill[1]);
            disarmLayers(victim);
            round.revive(victim);

            armLayers(victim);
            raiseShield(victim);
            outcome = BodyDamageService.land(weaponHit(victim, attacker, sword, CHEST, 0.1F, Integer.MAX_VALUE));
            check(outcome == AttackOutcome.ABSORBED, "the Democracy Shield stops the sword whole: " + outcome);
            checkLayers(victim, "behind the Democracy Shield", true, 2, true, true, 2, 2);
            lowerShield(victim);
            disarmLayers(victim);
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * The Dream's brewed strength on the pool (owner ruling 4, 2026-12-03, a pierce floor in both modes): while it
     * lasts each of his hits pierces one layer, so one psycho layer is spent and the hit lands, and of two layers the
     * second absorbs it. Without the strength, or once he is no longer the Dream, the same hit is absorbed. An AXMC
     * round he fires is the round's attack, with the round's own pierce (here none): the floor stays out of it.
     * 部位血量池上巨幕的药水力量（所有者裁决 4，2026-12-03，两种模式下都是穿透下限）：持续期间他的每一击击穿一层，因此一层疯魔
     * 护甲被消耗且这一击落下；两层时第二层接下它。没有力量、或他已不再是巨幕时，同样的一击被吸收。他射出的 AXMC 子弹是该子弹的
     * 攻击，带子弹自身的穿透（此处为零）：下限不介入其中。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theDreamsStrengthPiercesOneLayerOfEachHit(TestContext context) {
        Round round = new Round(context, "dream");
        try {
            ServerPlayerEntity victim = round.victim;
            ServerPlayerEntity attacker = round.attacker;
            round.begin(true, WatheRoles.getRole(DreamRole.ID), WatheRoles.CIVILIAN);
            round.body.restoreAll();
            PlayerPsychoComponent psycho = PlayerPsychoComponent.KEY.get(victim);
            psycho.psychoTicks = 200;

            psycho.armour = 1;
            AttackOutcome outcome = click(victim, attacker);
            check(outcome == AttackOutcome.ABSORBED && psycho.getArmour() == 0,
                    "without the strength one psycho layer absorbs the Dream's click: " + outcome);
            checkPool(round.body, "an absorbed click leaves the pool whole", WHOLE);

            DreamStrengthFixture.grant(attacker);
            check(DreamRole.strengthActive(attacker), "the strength is up");
            psycho.armour = 1;
            outcome = click(victim, attacker);
            check(outcome == AttackOutcome.WOUNDED && psycho.getArmour() == 0,
                    "with the strength the click pierces the one layer and lands: " + outcome);
            checkPool(round.body, "the click that pierced", 35, 84, 70, 60, 60, 65, 65, 20, 20);

            round.body.restoreAll();
            psycho.armour = 2;
            outcome = click(victim, attacker);
            check(outcome == AttackOutcome.ABSORBED && psycho.getArmour() == 0,
                    "with the strength one layer is pierced and the second absorbs: " + outcome);
            checkPool(round.body, "two layers take the strong click", WHOLE);

            psycho.armour = 1;
            outcome = axmc(victim, attacker, UsecAmmoType.FMJ, 0);
            check(outcome == AttackOutcome.ABSORBED && psycho.getArmour() == 0,
                    "an AXMC round keeps its own pierce of none: " + outcome);

            round.game.addRole(attacker, WatheRoles.KILLER);
            check(!DreamRole.strengthActive(attacker), "the strength is the Dream's own");
            psycho.armour = 1;
            outcome = click(victim, attacker);
            check(outcome == AttackOutcome.ABSORBED && psycho.getArmour() == 0,
                    "once he is no longer the Dream the layer absorbs his click: " + outcome);
            psycho.psychoTicks = 0;
            psycho.armour = 0;
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * The AXMC on the pool, as in classic mode (its hit carries the round's pierce and lands inside the round's scope,
     * {@code UsecShieldPierce}, which names the round): it pierces Iron Man, whiskey levels, the Guardian Angel's shield
     * and psycho armour layer by layer for its budget, and the next layer absorbs it; the Ninja's parry, the
     * Otherworld shield and the Democracy Shield stop it whole (the Otherworld shield spending one layer). Outside that
     * scope a piercing gunshot goes through the Otherworld shield layer by layer.
     * 血量池上的 AXMC，与原模式一致（其受击带着子弹的穿透，在标明弹种的子弹作用域 {@code UsecShieldPierce} 内落下）：在预算之内逐层
     * 击穿铁人、威士忌、守护天使护盾与疯魔护甲，下一层吸收它；忍者格挡、里世界护盾与民主盾牌整个挡下它（里世界护盾消耗一层）。在该
     * 作用域之外，带穿透的枪击会逐层击穿里世界护盾。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theAxmcPiercesLayersButNotTheBarriers(TestContext context) {
        Round round = new Round(context, "axmc");
        try {
            ServerPlayerEntity victim = round.victim;
            ServerPlayerEntity attacker = round.attacker;
            round.begin(true, WatheRoles.KILLER, WatheRoles.CIVILIAN);
            Identifier gun = GameConstants.DeathReasons.GUN;

            victim.addStatusEffect(new StatusEffectInstance(ModEffects.WHISKEY_SHIELD, 400, 2));
            AttackOutcome outcome = axmc(victim, attacker, UsecAmmoType.FMJ, 2);
            check(outcome == AttackOutcome.ABSORBED && whiskeyLayers(victim) == 0,
                    "FMJ into three whiskey levels: two pierced, the third absorbs: " + outcome);

            IronManPlayerComponent.KEY.get(victim).applyBuff();
            victim.addStatusEffect(new StatusEffectInstance(GuardianAngelEffects.guardianShield(), 200));
            PlayerPsychoComponent psycho = PlayerPsychoComponent.KEY.get(victim);
            psycho.psychoTicks = 200;
            psycho.armour = 1;
            outcome = axmc(victim, attacker, UsecAmmoType.FMJ, 2);
            check(outcome == AttackOutcome.ABSORBED && !IronManPlayerComponent.KEY.get(victim).hasBuff()
                    && !victim.hasStatusEffect(GuardianAngelEffects.guardianShield()) && psycho.getArmour() == 0,
                    "FMJ pierces Iron Man and the Guardian Angel, the psycho armour absorbs it: " + outcome);
            IronManPlayerComponent.KEY.get(victim).applyBuff();
            victim.addStatusEffect(new StatusEffectInstance(GuardianAngelEffects.guardianShield(), 200));
            victim.addStatusEffect(new StatusEffectInstance(ModEffects.WHISKEY_SHIELD, 400, 0));
            psycho.armour = 2;
            outcome = axmc(victim, attacker, UsecAmmoType.AP, 5);
            check(outcome == AttackOutcome.WOUNDED && !IronManPlayerComponent.KEY.get(victim).hasBuff()
                    && whiskeyLayers(victim) == 0 && !victim.hasStatusEffect(GuardianAngelEffects.guardianShield())
                    && psycho.getArmour() == 0, "AP pierces five layers and lands: " + outcome);
            psycho.psychoTicks = 0;

            SpecterSecondSkillComponent specter = SpecterSecondSkillComponent.KEY.get(victim);
            specter.clear();
            check(specter.activate(2), "the Otherworld window opens");
            outcome = axmc(victim, attacker, UsecAmmoType.AP, 5);
            check(outcome == AttackOutcome.ABSORBED && specter.getShieldLayers() == 1,
                    "the Otherworld shield stops the AXMC with one layer: " + outcome + ", "
                            + specter.getShieldLayers());
            outcome = BodyDamageService.land(weaponHit(victim, attacker, gun, CHEST, 0.1F, 5));
            check(outcome == AttackOutcome.WOUNDED && specter.getShieldLayers() == 0,
                    "outside the AXMC's scope a piercing gunshot goes through it layer by layer: " + outcome);
            specter.clear();

            round.game.addRole(victim, SparkDlcRoles.ninja());
            WitchPlayerComponent.KEY.get(victim).beginNinjaParryWindow(50);
            outcome = axmc(victim, attacker, UsecAmmoType.AP, 5);
            check(outcome == AttackOutcome.ABSORBED && !WitchPlayerComponent.KEY.get(victim).isNinjaParryActive(),
                    "the Ninja's parry stops the AXMC whole: " + outcome);
            round.game.addRole(victim, WatheRoles.CIVILIAN);

            raiseShield(victim);
            outcome = axmc(victim, attacker, UsecAmmoType.FMJ, 2);
            check(outcome == AttackOutcome.ABSORBED, "the Democracy Shield stops the AXMC whole: " + outcome);
            near(PlayerStaminaComponent.KEY.get(victim).getSprintingTicks(),
                    STAMINA - BodyguardRules.staminaCostTicks(BodyguardRules.SHIELD_AXMC_FMJ_POINTS),
                    "at the price of an FMJ round");
            lowerShield(victim);
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * The Savior's weapons on the pool, one attack piercing nine layers as in classic mode: Iron Man and one whiskey
     * level are spent together, the Ninja's parry and the Guardian Angel's shield are pierced, psycho armour and the
     * Otherworld shield are passed unspent, and the kill of a lethal hit spends no second whiskey level; the Democracy
     * Shield stops them whole.
     * 血量池上的救世主武器，与原模式一样是击穿九层的一次攻击：铁人与一级威士忌一同被消耗，忍者格挡与守护天使护盾被击穿，疯魔护甲与
     * 里世界护盾不被消耗而直接通过，致死一击的击杀不会再消耗第二级威士忌；民主盾牌整个挡下它们。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theSaviorStripsLayersButTheDemocracyShieldStopsItWhole(TestContext context) {
        Round round = new Round(context, "savior");
        try {
            ServerPlayerEntity victim = round.victim;
            ServerPlayerEntity attacker = round.attacker;
            round.begin(true, WatheRoles.KILLER, SparkDlcRoles.ninja());

            for (Identifier reason : List.of(SaviorRules.PISTOL_DEATH_REASON, SaviorRules.LIGHTSABER_DEATH_REASON)) {
                armLayers(victim);
                AttackOutcome outcome = BodyDamageService.land(weaponHit(victim, attacker, reason, CHEST, 0.1F, 9));
                check(outcome == AttackOutcome.WOUNDED, reason + " lands: " + outcome);
                checkLayers(victim, reason.toString(), false, 1, false, false, 2, 2);
                disarmLayers(victim);
                round.body.restoreAll();
            }

            victim.addStatusEffect(new StatusEffectInstance(ModEffects.WHISKEY_SHIELD, 400, 1));
            BodyHit lethal = weaponHit(victim, attacker, SaviorRules.PISTOL_DEATH_REASON, HEAD, 4.0F, 9);
            int[] whiskeyInKill = {-1};
            AttackOutcome outcome = BodyDamageService.land(lethal, () -> {
                GameFunctions.killPlayer(victim, true, attacker, lethal.deathReason());
                whiskeyInKill[0] = whiskeyLayers(victim);
            });
            check(outcome == AttackOutcome.LETHAL && round.game.isPlayerDead(victim.getUuid()) && whiskeyInKill[0] == 1,
                    "a lethal Savior hit kills and its kill spends no second whiskey level: " + outcome + ", "
                            + whiskeyInKill[0]);
            victim.removeStatusEffect(ModEffects.WHISKEY_SHIELD);
            round.revive(victim);

            armLayers(victim);
            raiseShield(victim);
            outcome = BodyDamageService.land(weaponHit(victim, attacker, SaviorRules.PISTOL_DEATH_REASON, CHEST, 0.1F,
                    9));
            check(outcome == AttackOutcome.ABSORBED, "the Democracy Shield stops the Savior whole: " + outcome);
            checkLayers(victim, "behind the Democracy Shield", true, 2, true, true, 2, 2);
            lowerShield(victim);
            disarmLayers(victim);
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * Classic mode spends ONE pierce budget per attack, as the pool does (2026-12-03, mode parity): a classic strike that
     * carries a pierce of 1 (what the Dream's brewed strength gives; owner ruling 4) gets through one layer of the
     * Otherworld shield, the curtain and the Bell Ringer's layer, whose hooks used to cancel without looking at any
     * budget, and the next layer, native or not, takes it whole; the native layers spend the same budget (Iron Man
     * pierced, a whiskey level absorbing; psycho armour stripped one layer per pierce). Barriers stay barriers: the
     * Democracy Shield stops a piercing strike whole, the curtain stops the AXMC's round whole and the psycho armour
     * behind it is not touched, as on the pool, where the curtain is asked first.
     * 原模式下每次攻击只花一份穿透额度，与血量池相同（2026-12-03，模式互通）：带 1 点穿透的原模式出手（巨幕药水力量给予的穿透；
     * 所有者裁决 4）穿过里世界护盾、谢幕护盾与敲钟人护盾层的一层——它们的钩子以往取消击杀时不看任何额度——下一层（无论是否原生）
     * 将其整个接下；原生护盾层花费同一份额度（铁人被击穿、一级威士忌吸收；疯魔护甲按每次穿透剥去一层）。屏障仍是屏障：民主盾牌整个
     * 挡下带穿透的出手，谢幕护盾整个挡下 AXMC 子弹，其后的疯魔护甲不被触碰，与血量池先询问谢幕护盾一致。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aClassicStrikeSpendsOneBudgetAsOnThePool(TestContext context) {
        Round round = new Round(context, "classic_budget");
        try {
            ServerPlayerEntity victim = round.victim;
            ServerPlayerEntity attacker = round.attacker;
            round.begin(false, WatheRoles.KILLER, WatheRoles.CIVILIAN);
            check(!BodyDamageService.applies(victim), "health mode is off");
            Identifier knife = GameConstants.DeathReasons.KNIFE;
            PlayerPsychoComponent psycho = PlayerPsychoComponent.KEY.get(victim);

            SpecterSecondSkillComponent specter = SpecterSecondSkillComponent.KEY.get(victim);
            specter.clear();
            check(specter.activate(2), "the Otherworld window opens");
            check(classicStrike(victim, attacker, knife, 0) == AttackOutcome.ABSORBED
                    && specter.getShieldLayers() == 1, "without a pierce one Otherworld layer takes the strike");
            specter.clear();
            check(specter.activate(2), "the Otherworld window opens again");
            AttackOutcome outcome = classicStrike(victim, attacker, knife, 1);
            check(outcome == AttackOutcome.ABSORBED && GameFunctions.isPlayerPlayingAndAlive(victim)
                            && specter.getShieldLayers() == 0,
                    "a pierce of 1 gets through one Otherworld layer and the second takes it: " + outcome);
            specter.clear();

            DualFacedCurtainShieldFixture.arm(victim);
            psycho.psychoTicks = 200;
            psycho.armour = 1;
            outcome = classicStrike(victim, attacker, knife, 1);
            check(outcome == AttackOutcome.ABSORBED && !DualFacedCurtainShieldFixture.up(victim)
                            && psycho.getArmour() == 0 && GameFunctions.isPlayerPlayingAndAlive(victim),
                    "a pierce of 1 gets through the curtain and the psycho armour takes it: " + outcome);
            DualFacedCurtainShieldFixture.arm(victim);
            psycho.armour = 1;
            UsecShieldPierce.run(attacker.getUuid(), victim.getUuid(), UsecAmmoType.FMJ,
                    () -> classicStrike(victim, attacker, GameConstants.DeathReasons.GUN, 2));
            check(GameFunctions.isPlayerPlayingAndAlive(victim) && !DualFacedCurtainShieldFixture.up(victim)
                            && psycho.getArmour() == 1,
                    "the curtain stops the AXMC's round whole, the psycho armour behind it untouched: "
                            + psycho.getArmour());
            DualFacedCurtainShieldFixture.disarm(victim);

            round.game.addRole(victim, SparkDlcRoles.bellRinger());
            BellRingerShieldFixture.arm(victim);
            outcome = classicStrike(victim, attacker, knife, 1);
            check(outcome == AttackOutcome.ABSORBED && !BellRingerShieldFixture.up(victim) && psycho.getArmour() == 0,
                    "a pierce of 1 gets through the Bell Ringer's layer and the psycho armour takes it: " + outcome);
            round.game.addRole(victim, WatheRoles.CIVILIAN);

            psycho.armour = 2;
            outcome = classicStrike(victim, attacker, knife, 1);
            check(outcome == AttackOutcome.ABSORBED && psycho.getArmour() == 0
                            && GameFunctions.isPlayerPlayingAndAlive(victim),
                    "one psycho layer is pierced, Wathe absorbs with the second: " + outcome);
            psycho.armour = 1;
            outcome = classicStrike(victim, attacker, knife, 1);
            check(outcome == AttackOutcome.LETHAL && round.game.isPlayerDead(victim.getUuid()),
                    "a pierce of 1 gets through a single psycho layer and kills: " + outcome);
            psycho.psychoTicks = 0;
            psycho.armour = 0;
            round.revive(victim);

            IronManPlayerComponent ironMan = IronManPlayerComponent.KEY.get(victim);
            ironMan.applyBuff();
            victim.addStatusEffect(new StatusEffectInstance(ModEffects.WHISKEY_SHIELD, 400, 0));
            outcome = classicStrike(victim, attacker, knife, 1);
            check(outcome == AttackOutcome.ABSORBED && !ironMan.hasBuff() && whiskeyLayers(victim) == 0
                            && GameFunctions.isPlayerPlayingAndAlive(victim),
                    "Iron Man is pierced and the whiskey level takes the strike: " + outcome);

            raiseShield(victim);
            outcome = classicStrike(victim, attacker, knife, 3);
            check(outcome == AttackOutcome.ABSORBED && GameFunctions.isPlayerPlayingAndAlive(victim)
                            && PlayerStaminaComponent.KEY.get(victim).getSprintingTicks() < STAMINA,
                    "the Democracy Shield stops a piercing strike whole: " + outcome);
            lowerShield(victim);
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * NoellesRoles' layers on a Jester are asked on the pool as in classic mode: who triggers her moment is this mod's
     * rule (an original innocent without the Impostor trait, {@code SparkTraitsApi.triggersJesterMoment}), not the raw
     * {@code Role.isInnocent()}. An Impostor civilian's shot reaches Iron Man in both modes and is taken by it.
     * NoellesRoles 护盾层在血量池上对小丑的询问方式与原模式相同：谁会触发她的时刻由本模组的规则决定（没有内鬼词条的原始好人，
     * {@code SparkTraitsApi.triggersJesterMoment}），而非原始的 {@code Role.isInnocent()}。带内鬼词条的平民的一枪在两种模式下都到达
     * 铁人并被它接下。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theJesterLayersAnswerAnImpostorAsInClassic(TestContext context) {
        Round round = new Round(context, "jester");
        try {
            ServerPlayerEntity victim = round.victim;
            ServerPlayerEntity attacker = round.attacker;
            round.begin(true, WatheRoles.CIVILIAN, Noellesroles.JESTER);
            TraitPlayerComponent traits = TraitPlayerComponent.KEY.get(attacker);
            traits.setActiveTraits(List.of(TraitIds.IMPOSTOR), TraitAssignmentReason.INTERNAL);
            check(traits.hasActiveTrait(TraitIds.IMPOSTOR), "the shooter is an Impostor");
            IronManPlayerComponent ironMan = IronManPlayerComponent.KEY.get(victim);
            Identifier gun = GameConstants.DeathReasons.GUN;

            ironMan.applyBuff();
            AttackOutcome outcome = BodyDamageService.land(weaponHit(victim, attacker, gun, CHEST, 0.1F, 0));
            check(outcome == AttackOutcome.ABSORBED && !ironMan.hasBuff(),
                    "on the pool Iron Man takes the Impostor's shot: " + outcome);

            round.mode.setEnabled(false);
            ironMan.applyBuff();
            GameFunctions.killPlayer(victim, true, attacker, gun);
            check(GameFunctions.isPlayerPlayingAndAlive(victim) && !ironMan.hasBuff()
                            && !JesterPlayerComponent.KEY.get(victim).isTransitioning(),
                    "in classic mode Iron Man takes it too, and no moment starts");
        } finally {
            TraitPlayerComponent.KEY.get(round.attacker).clearActiveTraits(TraitRemovalReason.INTERNAL);
            round.restore();
        }
        context.complete();
    }

    /**
     * A classic strike (health mode off) for {@code reason} that carries {@code layers} of pierce: its kill call runs
     * as its attack. / 带 {@code layers} 层穿透、以 {@code reason} 发起的原模式出手（血量模式关闭）：其击杀调用即作为它的攻击执行。
     */
    private static AttackOutcome classicStrike(ServerPlayerEntity victim, ServerPlayerEntity attacker,
                                               Identifier reason, int layers) {
        BodyHit hit = weaponHit(victim, attacker, reason, CHEST, 7.0F, layers);
        return Attacks.strike(hit, () -> GameFunctions.killPlayer(victim, true, attacker, reason));
    }

    /** A knife hit on the head that pierces {@code layers}. / 落在头部、穿透 {@code layers} 层的小刀受击。 */
    private static BodyHit knifeAtHead(ServerPlayerEntity victim, ServerPlayerEntity attacker, int layers) {
        return weaponHit(victim, attacker, GameConstants.DeathReasons.KNIFE, HEAD, 4.0F, layers);
    }

    /** A hit for {@code reason} from {@code attacker}'s eyes that pierces {@code layers}. / 以 {@code reason} 来自攻击者眼睛、穿透 {@code layers} 层的受击。 */
    private static BodyHit weaponHit(ServerPlayerEntity victim, ServerPlayerEntity attacker, Identifier reason,
                                     Set<BodyPart> parts, float amount, int layers) {
        return BodyHit.of(victim, victim.getDamageSources().playerAttack(attacker), attacker, reason)
                .on(parts, amount).from(attacker.getEyePos()).piercing(layers).build();
    }

    /**
     * A 0.1 AXMC round at the chest that pierces {@code pierce} layers, landed inside the round's scope as the rifle
     * lands it. / 胸部的一发穿透 {@code pierce} 层的 0.1 AXMC 子弹，如同步枪那样在子弹作用域内落下。
     */
    private static AttackOutcome axmc(ServerPlayerEntity victim, ServerPlayerEntity attacker, UsecAmmoType ammo,
                                       int pierce) {
        AttackOutcome[] outcome = new AttackOutcome[1];
        BodyHit hit = weaponHit(victim, attacker, GameConstants.DeathReasons.GUN, CHEST, 0.1F, pierce);
        UsecShieldPierce.run(attacker.getUuid(), victim.getUuid(), ammo,
                () -> outcome[0] = BodyDamageService.land(hit));
        return outcome[0];
    }

    /**
     * Arms Iron Man, two whiskey levels, the Guardian Angel's shield, the Ninja's parry (the victim must be a Ninja),
     * two Otherworld layers and two psycho layers.
     * 挂上铁人、两级威士忌、守护天使护盾、忍者格挡（受害者须为忍者）、两层里世界护盾与两层疯魔护甲。
     */
    private static void armLayers(ServerPlayerEntity victim) {
        IronManPlayerComponent.KEY.get(victim).applyBuff();
        victim.addStatusEffect(new StatusEffectInstance(ModEffects.WHISKEY_SHIELD, 400, 1));
        victim.addStatusEffect(new StatusEffectInstance(GuardianAngelEffects.guardianShield(), 200));
        WitchPlayerComponent.KEY.get(victim).beginNinjaParryWindow(50);
        SpecterSecondSkillComponent specter = SpecterSecondSkillComponent.KEY.get(victim);
        specter.clear();
        check(specter.activate(2), "the Otherworld window opens");
        PlayerPsychoComponent psycho = PlayerPsychoComponent.KEY.get(victim);
        psycho.psychoTicks = 200;
        psycho.armour = 2;
    }

    private static void disarmLayers(ServerPlayerEntity victim) {
        IronManPlayerComponent ironMan = IronManPlayerComponent.KEY.get(victim);
        if (ironMan.hasBuff()) {
            ironMan.removeBuff();
        }
        victim.removeStatusEffect(ModEffects.WHISKEY_SHIELD);
        victim.removeStatusEffect(GuardianAngelEffects.guardianShield());
        WitchPlayerComponent.KEY.get(victim).clearNinjaParryWindow();
        SpecterSecondSkillComponent.KEY.get(victim).clear();
        PlayerPsychoComponent psycho = PlayerPsychoComponent.KEY.get(victim);
        psycho.psychoTicks = 0;
        psycho.armour = 0;
    }

    private static void checkLayers(ServerPlayerEntity victim, String what, boolean ironMan, int whiskey,
                                    boolean guardianAngel, boolean parry, int otherworld, int psycho) {
        boolean actualIronMan = IronManPlayerComponent.KEY.get(victim).hasBuff();
        int actualWhiskey = whiskeyLayers(victim);
        boolean actualGuardian = victim.hasStatusEffect(GuardianAngelEffects.guardianShield());
        boolean actualParry = WitchPlayerComponent.KEY.get(victim).isNinjaParryActive();
        int actualOtherworld = SpecterSecondSkillComponent.KEY.get(victim).getShieldLayers();
        int actualPsycho = PlayerPsychoComponent.KEY.get(victim).getArmour();
        check(actualIronMan == ironMan && actualWhiskey == whiskey && actualGuardian == guardianAngel
                        && actualParry == parry && actualOtherworld == otherworld && actualPsycho == psycho,
                what + ": Iron Man " + actualIronMan + ", whiskey " + actualWhiskey + ", Guardian Angel "
                        + actualGuardian + ", parry " + actualParry + ", Otherworld " + actualOtherworld
                        + ", psycho " + actualPsycho);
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
            check(BodyDamageService.land(big) == AttackOutcome.ABSORBED, "a frontal hit is blocked whole");
            checkPool(round.body, "a blocked hit", WHOLE);
            near(stamina.getSprintingTicks(), STAMINA - KNIFE_BLOCK_TICKS, "a block costs its flat price");

            BodyHit fromBehind = BodyHit.of(victim, source, attacker, GameConstants.DeathReasons.KNIFE)
                    .on(CHEST, 0.1F).from(behind).build();
            check(BodyDamageService.land(fromBehind) == AttackOutcome.WOUNDED, "a hit from behind lands");
            near(stamina.getSprintingTicks(), STAMINA - KNIFE_BLOCK_TICKS, "a hit from behind costs nothing");

            round.body.restoreAll();
            check(click(victim, attacker) == AttackOutcome.ABSORBED, "without an origin it faces the killer");
            near(stamina.getSprintingTicks(), STAMINA - 2 * KNIFE_BLOCK_TICKS, "the same flat price for 0.1");
            BodyHit nobody = BodyHit.of(victim, source, null, GameConstants.DeathReasons.KNIFE)
                    .on(CHEST, 0.1F).build();
            check(BodyDamageService.land(nobody) == AttackOutcome.WOUNDED, "with neither origin nor killer it lands");
            BodyHit unpriced = BodyHit.of(victim, source, attacker, GameConstants.DeathReasons.SHOT_INNOCENT)
                    .on(CHEST, 0.1F).from(front).build();
            check(BodyDamageService.land(unpriced) == AttackOutcome.WOUNDED, "a reason outside its table lands");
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

            AttackOutcome outcome = BodyDamageService.damageThroughArmor(victim, CHEST, 2.0F,
                    victim.getDamageSources().playerAttack(attacker), attacker, GameConstants.DeathReasons.KNIFE);
            check(outcome == AttackOutcome.WOUNDED, "a hit on the vest lands: " + outcome);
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
                new Shield("the Two-Faced curtain shield", true, DualFacedCurtainShieldFixture::arm,
                        DualFacedCurtainShieldFixture::up, DualFacedCurtainShieldFixture::disarm),
                new Shield("the Bell Ringer's earned layer", true, player -> {
                    round.game.addRole(player, SparkDlcRoles.bellRinger());
                    BellRingerShieldFixture.arm(player);
                }, BellRingerShieldFixture::up, player -> {
                    BellRingerShieldFixture.disarm(player);
                    round.game.addRole(player, WatheRoles.CIVILIAN);
                }),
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
    private static AttackOutcome click(ServerPlayerEntity victim, ServerPlayerEntity attacker) {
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
