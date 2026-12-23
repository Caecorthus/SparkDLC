package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.attack.ClassicAttack;
import dev.caecorthus.sparkdlc.attack.ProtectionDispatch;
import dev.caecorthus.sparkdlc.attack.api.Attack;
import dev.caecorthus.sparkdlc.attack.api.AttackOutcome;
import dev.caecorthus.sparkdlc.attack.api.AttackScope;
import dev.caecorthus.sparkdlc.attack.api.Attacks;
import dev.caecorthus.sparkdlc.attack.api.DeathCause;
import dev.caecorthus.sparkdlc.attack.api.ProtectionAnswer;
import dev.caecorthus.sparkdlc.attack.api.ProtectionRule;
import dev.caecorthus.sparkdlc.attack.api.Protections;
import dev.caecorthus.sparkdlc.health.BodyDamageService;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionComponent;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionRules;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionService;
import dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor;
import dev.caecorthus.sparkdlc.role.civilian.guardianangel.GuardianAngelEffects;
import dev.caecorthus.sparkdlc.role.civilian.guardianangel.GuardianAngelFeatureService;
import dev.caecorthus.sparkdlc.role.civilian.usec.UsecAmmoType;
import dev.caecorthus.sparkdlc.role.civilian.usec.UsecShieldPierce;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.loader.impl.launch.FabricLauncherBase;
import net.minecraft.entity.Entity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.PacketCallbacks;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.SyncedClientOptions;
import net.minecraft.server.PlayerManager;
import net.minecraft.server.network.ConnectedClientData;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.mixin.transformer.IMixinTransformer;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The shared core of attacks ({@code attack}, 2026-12-03, mode parity): the outer kill wrap encloses every other wrap
 * of Wathe's {@code killPlayer}, a classic kill call is an implicit attack whose protections answer through the classic
 * adapter with the dispatcher's arithmetic on one pierce budget (the AXMC's scope still feeding it), a classic strike's
 * declared attack and its consequences, owner ruling 1 (a bleed-out's kill asks no protection), and the death cause of
 * a bleed-out resolving to the wounding weapon while the wound's declared consequences carry over by themselves.
 * 攻击的共享核心（{@code attack}，2026-12-03，模式互通）：最外层击杀包装包住 Wathe {@code killPlayer} 上的其他所有包装；原模式的
 * 一次击杀调用是一次隐式攻击，其各项保护经原模式适配器、以分发器的算术在唯一的穿透额度上作答（AXMC 的作用域仍在为之供给）；
 * 原模式出手声明的攻击及其后果；所有者裁决 1（流血致死的击杀不询问任何保护）；以及流血致死的死因解析为造成伤口的武器，同时伤口
 * 声明的后果会自行带过去。
 */
public final class AttackCoreGameTest implements FabricGameTest {
    private static final Identifier TEST_SHIELD = Identifier.of("sparkdlc_gametest", "attack_core_shield");
    private static final Identifier TEST_IMMUNITY = Identifier.of("sparkdlc_gametest", "attack_core_immunity");
    private static final int CHEST = BodyPart.CHEST.maxHealth();

    /**
     * The outer kill wrap is the outermost {@code @WrapMethod} of the five-argument {@code killPlayer}: read from the
     * class Mixin really produces, the method itself calls this wrap's handler and no other wrap's (the traits' 2000,
     * the outermost until now, included).
     * 最外层击杀包装是五参 {@code killPlayer} 最外层的 {@code @WrapMethod}：从 Mixin 实际生成的类中读取，该方法本身只调用本包装的
     * 处理方法，不调用任何其他包装的（包括此前最外层的词条的 2000）。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theAttackWrapIsTheOutermostWrapOfKillPlayer(TestContext context) throws IOException {
        String name = "dev.doctor4t.wathe.game.GameFunctions";
        byte[] preMixin = FabricLauncherBase.getLauncher().getClassByteArray(name, true);
        byte[] applied = ((IMixinTransformer) MixinEnvironment.getCurrentEnvironment().getActiveTransformer())
                .transformClassBytes(name, name, preMixin);
        ClassNode node = new ClassNode();
        new ClassReader(applied).accept(node, 0);
        List<String> outer = null;
        for (MethodNode method : node.methods) {
            if (method.name.equals("killPlayer") && method.desc.endsWith("Z)V")
                    && method.desc.chars().filter(ch -> ch == ';').count() == 3) {
                outer = new ArrayList<>();
                for (AbstractInsnNode insn : method.instructions) {
                    if (insn instanceof MethodInsnNode call && call.owner.equals(node.name)
                            && call.name.contains("$sparkdlc$")) {
                        outer.add(call.name.substring(call.name.indexOf("$sparkdlc$") + 1));
                    }
                }
            }
        }
        check(outer != null, "the five-argument killPlayer is there");
        check(outer.equals(List.of("sparkdlc$openAttack")),
                "killPlayer calls the attack wrap and nothing else of the mod: " + outer);
        context.complete();
    }

    /**
     * The classic adapter's arithmetic, on attacks the test opens itself and protections it does not register: an
     * absorbing layer a pierce gets through spends that pierce and the same rule is asked again (absorbed whole by the
     * next layer, or passed when it has none left); a barrier stops the attack whatever the budget; a spent layer goes
     * on without touching the budget; a voided immunity stops it as VOIDED; the budget is one for every protection of
     * the attack; a shield is not asked about an attack that ignores shields; a scaling means pass.
     * 原模式适配器的算术，作用于测试自行打开的攻击与未注册的保护：被穿透的吸收层花掉那次穿透，并就同一条规则再问一次（被下一层整个
     * 吸收，或在没有剩余层时放行）；屏障无论额度都挡下攻击；spent 的一层继续且不动额度；免疫判无效即以 VOIDED 结束；一次攻击的所有
     * 保护共用一份额度；无视护盾的攻击不询问护盾；缩放即放行。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theClassicAdapterPiercesWithTheDispatchersArithmetic(TestContext context) {
        Round round = new Round(context, "adapter");
        try {
            // Two layers, one pierce: the first is pierced, the second absorbs the attack whole.
            // 两层、一次穿透：第一层被击穿，第二层整个吸收攻击。
            Layers twoLayers = new Layers(2, ProtectionAnswer.absorbed());
            ClassicAttack attack = round.open(1, false);
            check(attack.pierce() == 1 && attack.classic(), "a declared pierce of 1 is the budget");
            check(attack.ask(shield(twoLayers)), "the second layer absorbs it: cancel");
            check(twoLayers.asked == 2 && attack.layersSpent() == 1 && attack.pierceLeft() == 0,
                    "asked twice, one layer pierced, the budget spent: " + attack);
            check(attack.shieldTookWhole() && attack.outcome() == AttackOutcome.ABSORBED
                            && attack.answers().size() == 1
                            && attack.answers().getFirst().stop() == ProtectionDispatch.Stop.ABSORBED
                            && attack.answers().getFirst().layersSpent() == 1,
                    "recorded: absorbed whole after one pierced layer: " + attack.answers());

            // One layer, two pierces: pierced, then the rule passes; a pierce is left.
            // 一层、两次穿透：被击穿后规则放行；还剩一次穿透。
            Layers oneLayer = new Layers(1, ProtectionAnswer.absorbed());
            attack = round.open(2, false);
            check(!attack.ask(shield(oneLayer)), "a piercing attack gets through its one layer");
            check(oneLayer.asked == 2 && oneLayer.left == 0 && attack.layersSpent() == 1 && attack.pierceLeft() == 1,
                    "the layer is spent, one pierce is left: " + attack);
            check(!attack.shieldTookWhole() && attack.outcome() == AttackOutcome.LETHAL, "nothing stopped it");

            // The budget is one for the attack: the next protection meets what is left of it.
            // 一次攻击只有一份额度：下一项保护面对的是剩下的额度。
            Layers next = new Layers(2, ProtectionAnswer.absorbed());
            check(attack.ask(shield(next)) && next.asked == 2 && attack.pierceLeft() == 0
                            && attack.layersSpent() == 2,
                    "the last pierce gets through one layer of the next shield, its second layer absorbs: " + attack);

            // A barrier stops it whatever the budget and spends no pierce. / 屏障无论额度都挡下它，且不花穿透。
            Layers barrier = new Layers(1, ProtectionAnswer.blocked());
            attack = round.open(3, false);
            check(attack.ask(shield(barrier)) && barrier.asked == 1 && attack.pierceLeft() == 3
                            && attack.layersSpent() == 0 && attack.outcome() == AttackOutcome.ABSORBED
                            && attack.shieldTookWhole(),
                    "blocked with three pierces left: " + attack);

            // A spent layer goes on, the budget untouched. / spent 的一层继续，额度不动。
            Layers spent = new Layers(1, ProtectionAnswer.spent());
            attack = round.open(0, false);
            check(!attack.ask(shield(spent)) && spent.asked == 1 && attack.layersSpent() == 1
                            && attack.pierceLeft() == 0 && attack.outcome() == AttackOutcome.LETHAL,
                    "spent: the attack goes on: " + attack);

            // An immunity's void stops it as VOIDED, and is no shield. / 免疫的无效以 VOIDED 结束，且不算护盾。
            Layers immunity = new Layers(1, ProtectionAnswer.voided());
            attack = round.open(2, false);
            check(attack.ask(new Protections.Entry(TEST_IMMUNITY, AttackScope.Stage.IMMUNITIES, immunity))
                            && attack.outcome() == AttackOutcome.VOIDED && !attack.shieldTookWhole()
                            && attack.pierceLeft() == 2,
                    "voided: " + attack);

            // A shield is not asked about an attack that ignores shields; a scaling passes.
            // 无视护盾的攻击不询问护盾；缩放即放行。
            Layers ignored = new Layers(1, ProtectionAnswer.absorbed());
            attack = round.open(0, true);
            check(!attack.ask(shield(ignored)) && ignored.asked == 0, "an attack that ignores shields asks none");
            Layers scaling = new Layers(1, BodyPart.HEAD.scaled(0.1F));
            attack = round.open(0, false);
            check(!attack.ask(shield(scaling)) && scaling.asked == 1 && attack.answers().isEmpty(),
                    "a scaling is a pass for a classic attack");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * A classic kill call is an implicit attack (health mode off): the Guardian Angel's shield, converted, takes a knife
     * kill whole and is spent; the scope of an AXMC round pierces nothing by itself (the round declares its pierce on
     * its attack); the death resolves to the weapon and the killer of the attack the call opened. A classic strike
     * makes its attack that of the next kill call: absorbed it pays a kill's cost only, pierced it kills and pays both.
     * 原模式的一次击杀调用是一次隐式攻击（血量模式关闭）：已转换的守护天使护盾整个接下一次小刀击杀并被消耗；AXMC 子弹的作用域本身
     * 不击穿任何东西（子弹在其攻击上声明穿透）；死亡解析为这次调用所开攻击的武器与凶手。原模式出手把其攻击作为下一次击杀调用的攻击：
     * 被吸收时只付出击杀的代价，被穿透时击杀并两者都付。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aClassicKillCallIsAnImplicitAttack(TestContext context) {
        Round round = new Round(context, "implicit");
        try {
            round.begin(false);
            ServerPlayerEntity attacker = round.attacker;
            ServerPlayerEntity victim = round.victim;
            shield(victim);
            GameFunctions.killPlayer(victim, true, attacker, GameConstants.DeathReasons.KNIFE);
            check(GameFunctions.isPlayerPlayingAndAlive(victim) && !shielded(victim),
                    "the Guardian Angel's shield takes the knife kill whole and is spent");
            check(DeathCause.last(victim) == null, "no death, no cause");

            shield(victim);
            UsecShieldPierce.run(attacker.getUuid(), victim.getUuid(), UsecAmmoType.FMJ,
                    () -> GameFunctions.killPlayer(victim, true, attacker, GameConstants.DeathReasons.GUN));
            check(GameFunctions.isPlayerPlayingAndAlive(victim) && !shielded(victim),
                    "a kill call inside an AXMC round's scope pierces nothing by itself: the shield takes it");
            GameFunctions.killPlayer(victim, true, attacker, GameConstants.DeathReasons.GUN);
            check(!GameFunctions.isPlayerPlayingAndAlive(victim), "with the shield spent the gun kill call kills");
            DeathCause cause = DeathCause.last(victim);
            check(cause != null && cause.kind() == DeathCause.Kind.INSTANT
                            && GameConstants.DeathReasons.GUN.equals(cause.weapon())
                            && GameConstants.DeathReasons.GUN.equals(cause.rawReason()) && cause.attacker() == attacker,
                    "the death resolves to the gun and the shooter of the implicit attack: " + cause);

            // A classic strike. / 原模式出手。
            ServerPlayerEntity second = round.third;
            shield(second);
            int[] died = {0};
            int[] paid = {0};
            AttackOutcome absorbed = Attacks.strike(round.knife(second, 0, died, paid),
                    () -> GameFunctions.killPlayer(second, true, attacker, GameConstants.DeathReasons.KNIFE));
            check(absorbed == AttackOutcome.ABSORBED && GameFunctions.isPlayerPlayingAndAlive(second)
                            && !shielded(second) && paid[0] == 1 && died[0] == 0,
                    "absorbed: the cost of a kill only: " + absorbed + ", paid " + paid[0] + ", died " + died[0]);
            shield(second);
            AttackOutcome pierced = Attacks.strike(round.knife(second, 1, died, paid),
                    () -> GameFunctions.killPlayer(second, true, attacker, GameConstants.DeathReasons.KNIFE));
            check(pierced == AttackOutcome.LETHAL && pierced.victimDied(second) && !shielded(second)
                            && paid[0] == 2 && died[0] == 1,
                    "a declared pierce gets through and kills: " + pierced + ", paid " + paid[0] + ", died " + died[0]);
            check(Attacks.strike(round.knife(second, 0, died, paid), () -> {
            }) == AttackOutcome.VOIDED && paid[0] == 2, "a strike whose kill call never comes is voided");
        } finally {
            round.restore();
        }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void finalizationForgetsDeathsEvenWithoutAPlayerReset(TestContext context) {
        Round round = new Round(context, "departed");
        try {
            round.begin(false);
            GameFunctions.killPlayer(round.victim, true, round.attacker, GameConstants.DeathReasons.KNIFE);
            DeathCause cause = DeathCause.last(round.victim);
            check(cause != null && cause.attacker() == round.attacker, "the killer is available during the round");

            // Disconnected victims are absent from Wathe's reset loop. / 已断线的受害者不在 Wathe 的重置名单里。
            GameEvents.ON_FINISH_FINALIZE.invoker().onFinishFinalize(round.world, round.game);
            check(DeathCause.last(round.victim) == null, "the finished round kept a departed player's death");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * Owner ruling 1 (2026-12-03, "不能"): shields cannot save a player from bleeding out. The kill of a bleed-out runs
     * with both stages answered, so the Guardian Angel's shield, which takes a knife hit whole on the pool, neither
     * answers that kill nor is spent by it.
     * 所有者裁决 1（2026-12-03，「不能」）：护盾不能救流血至死的玩家。流血致死的击杀在两个阶段都已作答的状态下执行，因此在血量池上
     * 会整个接下一次小刀受击的守护天使护盾，对这次击杀既不作答，也不被它消耗。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aBleedOutKillIsNoAttackAndSpendsNoShield(TestContext context) {
        Round round = new Round(context, "ruling1");
        try {
            round.begin(true);
            ServerPlayerEntity victim = round.victim;
            shield(victim);
            int[] died = {0};
            int[] paid = {0};
            AttackOutcome stab = Attacks.strike(round.knife(victim, 0, died, paid),
                    () -> GameFunctions.killPlayer(victim, true, round.attacker, GameConstants.DeathReasons.KNIFE));
            check(stab == AttackOutcome.ABSORBED && !shielded(victim) && round.body.health(BodyPart.CHEST) == CHEST,
                    "on the pool the shield takes a knife hit whole: " + stab);

            shield(victim);
            round.body.setHealth(BodyPart.CHEST, 1);
            int[] points = new int[BodyPart.values().length];
            points[BodyPart.CHEST.ordinal()] = 5;
            AttackOutcome bleed = BodyDamageService.damageByCondition(victim, points, round.attacker,
                    SparkDlcDeathReasons.BLEED_OUT);
            check(bleed == AttackOutcome.LETHAL && !GameFunctions.isPlayerPlayingAndAlive(victim),
                    "the bleed tick kills: no shield takes it back: " + bleed);
            check(shielded(victim), "the shield was not spent on the bleed-out");
            DeathCause cause = DeathCause.last(victim);
            check(cause != null && cause.kind() == DeathCause.Kind.BLED_OUT
                            && SparkDlcDeathReasons.BLEED_OUT.equals(cause.rawReason()) && cause.attacker() == round.attacker,
                    "a bleed-out without a stored wound cause resolves to the bleed-out itself: " + cause);
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * A knife hit that only wounds owes its declared consequences to a later bleed-out of its own wound, by itself;
     * when that wound bleeds the victim out, the death cause resolves to the knife and the stabber (kind BLED_OUT, the
     * raw reason still the bleed-out), and the consequences are paid then, once.
     * 只造成伤势的小刀受击，会自行把它声明的后果欠给其自身伤口之后的流血致死；当该伤口让受害者流血而死时，死因解析为小刀与持刀者
     * （类别 BLED_OUT，原始死因仍是流血致死），后果也在那时支付，仅一次。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aBleedOutResolvesToTheWoundingWeaponAndPaysItsConsequences(TestContext context) {
        Round round = new Round(context, "bleedcause");
        Map<UUID, ServerPlayerEntity> online = onlinePlayers(round.world);
        try {
            round.begin(true);
            ServerPlayerEntity attacker = round.attacker;
            ServerPlayerEntity victim = round.victim;
            online.put(attacker.getUuid(), attacker);
            int[] died = {0};
            int[] paid = {0};
            BodyHit stab = BodyHit.of(victim, round.world.getDamageSources().playerAttack(attacker), attacker,
                            GameConstants.DeathReasons.KNIFE)
                    .on(EnumSet.of(BodyPart.CHEST), 7.0F)
                    .whenVictimDies(() -> died[0]++)
                    .whenKillIsPaid(() -> paid[0]++)
                    .build();
            AttackOutcome outcome = Attacks.strike(stab,
                    () -> GameFunctions.killPlayer(victim, true, attacker, GameConstants.DeathReasons.KNIFE));
            check(outcome == AttackOutcome.WOUNDED && round.body.health(BodyPart.CHEST) == 15 && died[0] == 0
                            && paid[0] == 0,
                    "the stab only wounds and pays nothing yet: " + outcome + ", chest "
                            + round.body.health(BodyPart.CHEST));
            BodyConditionService.settleWounds();
            check(round.condition.isBleeding(BodyPart.CHEST)
                            && attacker.getUuid().equals(round.condition.credit(BodyPart.CHEST))
                            && GameConstants.DeathReasons.KNIFE.equals(round.condition.cause(BodyPart.CHEST))
                            && round.condition.owesOnBleedOut(BodyPart.CHEST),
                    "the chest bleeds, a knife's wound credited to the stabber, owing the declared consequences");
            round.body.setHealth(BodyPart.CHEST, 1);
            int interval = BodyConditionRules.bleedInterval(round.condition.bleedingTier(BodyPart.CHEST));
            for (int tick = 0; tick < interval && GameFunctions.isPlayerPlayingAndAlive(victim); tick++) {
                BodyConditionService.tick(victim);
            }
            check(!GameFunctions.isPlayerPlayingAndAlive(victim), "the victim bled out");
            DeathCause cause = DeathCause.last(victim);
            check(cause != null && cause.kind() == DeathCause.Kind.BLED_OUT
                            && GameConstants.DeathReasons.KNIFE.equals(cause.weapon())
                            && SparkDlcDeathReasons.BLEED_OUT.equals(cause.rawReason()) && cause.attacker() == attacker
                            && cause.ofCondition(),
                    "the bleed-out resolves to the knife and the stabber: " + cause);
            check(died[0] == 1 && paid[0] == 1, "the consequences are paid at the bleed-out, once: died " + died[0]
                    + ", paid " + paid[0]);
        } finally {
            online.remove(round.attacker.getUuid());
            round.restore();
        }
        context.complete();
    }

    private static Protections.Entry shield(ProtectionRule rule) {
        return new Protections.Entry(TEST_SHIELD, AttackScope.Stage.SHIELDS, rule);
    }

    private static void shield(ServerPlayerEntity player) {
        player.addStatusEffect(new StatusEffectInstance(GuardianAngelEffects.guardianShield(), 200));
        check(shielded(player), "the Guardian Angel's shield is on " + player.getNameForScoreboard());
        check(Protections.entry(GuardianAngelFeatureService.SHIELD_PROTECTION) != null,
                "the Guardian Angel's shield is a registered protection");
    }

    private static boolean shielded(ServerPlayerEntity player) {
        return player.hasStatusEffect(GuardianAngelEffects.guardianShield());
    }

    /**
     * A test protection of {@code left} layers: each ask answers {@code answer} while a layer is left (spending it),
     * then passes. / 测试用的保护，共 {@code left} 层：尚有层时每次询问答复 {@code answer}（并扣掉一层），之后放行。
     */
    private static final class Layers implements ProtectionRule {
        final ProtectionAnswer answer;
        int left;
        int asked;

        Layers(int layers, ProtectionAnswer answer) {
            this.left = layers;
            this.answer = answer;
        }

        @Override
        public ProtectionAnswer answer(Attack attack) {
            asked++;
            if (left <= 0) {
                return ProtectionAnswer.pass();
            }
            left--;
            return answer;
        }
    }

    /**
     * A faked running round around a fresh attacker, a fresh victim standing in the test structure and a third
     * player; {@link #restore} puts everything back. / 围绕一名新建攻击者、一名站在测试结构内的新建受害者与第三名玩家伪造的
     * 进行中对局；{@link #restore} 会恢复一切。
     */
    private static final class Round {
        final ServerWorld world;
        final GameWorldComponent game;
        final HealthModeComponent mode;
        final ServerPlayerEntity attacker;
        final ServerPlayerEntity victim;
        final ServerPlayerEntity third;
        final BodyHealthComponent body;
        final BodyConditionComponent condition;
        private final GameWorldComponent.GameStatus statusBefore;
        private final boolean modeBefore;

        Round(TestContext context, String name) {
            world = context.getWorld();
            game = GameWorldComponent.KEY.get(world);
            mode = HealthModeComponent.KEY.get(world.getServer().getScoreboard());
            statusBefore = game.getGameStatus();
            modeBefore = mode.isEnabled();
            attacker = newPlayer(context, name + "_attacker");
            victim = newPlayer(context, name + "_victim");
            third = newPlayer(context, name + "_third");
            Vec3d feet = Vec3d.ofBottomCenter(context.getAbsolutePos(new BlockPos(1, 2, 1)));
            victim.setPosition(feet);
            third.setPosition(feet.add(0.0, 0.0, 2.0));
            attacker.setPosition(feet.add(-2.0, 0.0, 0.0));
            body = BodyHealthComponent.KEY.get(victim);
            condition = BodyConditionComponent.KEY.get(victim);
            if (statusBefore == GameWorldComponent.GameStatus.STOPPING && game.getRoles().isEmpty()) {
                game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
            }
            check(!game.isRunning(), "no round runs when a test starts: " + statusBefore);
        }

        void begin(boolean healthMode) {
            mode.setEnabled(healthMode);
            game.addRole(attacker, WatheRoles.KILLER);
            game.addRole(victim, WatheRoles.CIVILIAN);
            game.addRole(third, WatheRoles.CIVILIAN);
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            check(GameFunctions.isPlayerPlayingAndAlive(victim) && GameFunctions.isPlayerPlayingAndAlive(third),
                    "the faked round counts the victims as alive");
        }

        /** A classic attack on the victim with a declared pierce, opened by the test. / 测试打开的、声明了穿透的原模式攻击。 */
        ClassicAttack open(int pierce, boolean ignoresShields) {
            BodyHit.Builder hit = BodyHit.of(victim, world.getDamageSources().playerAttack(attacker), attacker,
                    GameConstants.DeathReasons.KNIFE).on(EnumSet.of(BodyPart.CHEST), 1.0F).piercing(pierce);
            if (ignoresShields) {
                hit.ignoringShields();
            }
            return ClassicAttack.open(victim, attacker, GameConstants.DeathReasons.KNIFE, false, hit.build());
        }

        /**
         * A lethal knife hit by the attacker on {@code target} with a declared pierce, counting its consequences.
         * 攻击者对 {@code target} 的一次致死小刀受击，声明了穿透，并计数其后果。
         */
        BodyHit knife(ServerPlayerEntity target, int pierce, int[] died, int[] paid) {
            DamageSource source = world.getDamageSources().playerAttack(attacker);
            return BodyHit.of(target, source, attacker, GameConstants.DeathReasons.KNIFE)
                    .on(EnumSet.of(BodyPart.CHEST), 20.0F)
                    .piercing(pierce)
                    .whenVictimDies(() -> died[0]++)
                    .whenKillIsPaid(() -> paid[0]++)
                    .build();
        }

        void restore() {
            for (ServerPlayerEntity player : List.of(attacker, victim, third)) {
                BodyConditionService.reset(player);
                BodyHealthComponent.KEY.get(player).restoreAll();
                player.removeStatusEffect(GuardianAngelEffects.guardianShield());
            }
            if (game.getGameStatus() != statusBefore) {
                game.setGameStatus(statusBefore);
            }
            for (ServerPlayerEntity player : List.of(attacker, victim, third)) {
                UUID uuid = player.getUuid();
                game.getRoles().remove(uuid);
                game.getGameProfiles().remove(uuid);
                ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().remove(uuid);
                world.getEntitiesByClass(PlayerBodyEntity.class, new Box(player.getPos(), player.getPos()).expand(16.0),
                        corpse -> uuid.equals(corpse.getPlayerUuid())).forEach(Entity::discard);
            }
            mode.setEnabled(modeBefore);
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<UUID, ServerPlayerEntity> onlinePlayers(ServerWorld world) {
        try {
            Field field = PlayerManager.class.getDeclaredField("playerMap");
            field.setAccessible(true);
            return (Map<UUID, ServerPlayerEntity>) field.get(world.getServer().getPlayerManager());
        } catch (ReflectiveOperationException e) {
            throw new GameTestException("the player manager has no player map: " + e);
        }
    }

    private static ServerPlayerEntity newPlayer(TestContext context, String name) {
        ServerWorld world = context.getWorld();
        UUID uuid = UUID.nameUUIDFromBytes(("sparkdlc-gametest-attack-core-" + name).getBytes(StandardCharsets.UTF_8));
        ServerPlayerEntity player = new ServerPlayerEntity(world.getServer(), world, new GameProfile(uuid, name),
                SyncedClientOptions.createDefault());
        new DeafNetworkHandler(player);
        return player;
    }

    /** Sends nothing; its superclass makes it the player's handler. / 不发送任何数据；其父类使它成为该玩家的处理器。 */
    private static final class DeafNetworkHandler extends ServerPlayNetworkHandler {
        DeafNetworkHandler(ServerPlayerEntity player) {
            super(player.getServer(), new ClientConnection(NetworkSide.CLIENTBOUND), player,
                    ConnectedClientData.createDefault(player.getGameProfile(), false));
        }

        @Override
        public void send(Packet<?> packet, @Nullable PacketCallbacks callbacks) {
        }
    }

    private static void check(boolean condition, String what) {
        if (!condition) {
            throw new GameTestException(what);
        }
    }
}
