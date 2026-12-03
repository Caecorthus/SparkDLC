package dev.caecorthus.sparkdlc.gametest;

import dev.caecorthus.sparkdlc.attack.api.Attack;
import dev.caecorthus.sparkdlc.attack.api.Protections;
import dev.caecorthus.sparkdlc.attack.api.ProtectionDecision;
import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.health.BodyDamageRules;
import dev.caecorthus.sparkdlc.health.BodyDamageService;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.BodyHealthRules;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.attack.api.ProtectionAnswer;
import dev.caecorthus.sparkdlc.attack.ProtectionDispatch;
import dev.caecorthus.sparkdlc.attack.api.AttackOutcome;
import dev.caecorthus.sparkdlc.attack.api.ProtectionRule;
import dev.caecorthus.sparkdlc.attack.api.AttackScope;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.item.blade.BladeRules;
import dev.caecorthus.sparkdlc.item.blade.BladeStanceComponent;
import dev.caecorthus.sparkdlc.item.knife.WatheKnife;
import dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor;
import dev.caecorthus.sparkdlc.role.civilian.veteran.VeteranKnifeComponent;
import dev.caecorthus.sparkdlc.role.civilian.veteran.VeteranKnifeService;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.GameTimeComponent;
import dev.doctor4t.wathe.cca.GameWorldComponent;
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
import net.minecraft.entity.damage.DamageSources;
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
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

/**
 * "A shield absorbs a whole hit": what answers a hit on the body-health pool before it lands. The decisions of the
 * dispatcher ({@code attack.ProtectionDispatch}: the order of the two stages, the first answer that stops a hit, what is and
 * is not offered to shields, piercing, scaling) are checked on lists of the test's own, which touch nothing global.
 * The landing point ({@link BodyDamageService#land}) is checked on real server players in a faked running round:
 * an absorbed or voided hit leaves the pool and the armour whole, a scaled one goes through the armour reduced, a
 * knife click and a knife stab pay what the owner decided, a kill that is taken back rolls its hit back, and the
 * scope that tells a kill hook "the shields have already answered" is open exactly around the kill.
 *
 * <p>The rules of the landing tests are registered through the public registration API, once, and stay registered:
 * there is no way to take a rule back, and there must not be one for tests only. They answer "pass" for every victim
 * no running test has given a {@link Script}, and the victims of these tests are players of their own, so for every
 * other test, and for a real player, they are not there.</p>
 *
 * <p>The harness is that of {@code KnifeBladeGameTest}: real server players that never join, one server task per
 * test, and a {@code finally} that puts every global back.</p>
 *
 * “护盾吸收一整次受击”：在受击落到部位血量池之前作答的逻辑。分发器的各项裁决（{@code attack.ProtectionDispatch}：两个阶段的顺序、第一个
 * 挡下受击的答复、哪些受击交给护盾、穿透、缩放）用测试自己的列表检验，不触碰任何全局状态。落点
 * （{@link BodyDamageService#land}）则在伪造的进行中对局里对真实的服务端玩家检验：被吸收或被判无效的受击不动血量池与护甲，
 * 被缩放的受击以削弱后的数值经过护甲，小刀的左键与刺击付出所有者定下的代价，被取消的击杀让其受击回滚，而告知击杀钩子“护盾已经
 * 作过答”的作用域恰好只在击杀期间打开。
 *
 * <p>落点测试所用的规则通过公开的注册接口注册一次，并一直保留：规则无法撤销，也不应为了测试而提供撤销手段。对于没有被正在运行的
 * 测试赋予 {@link Script} 的受害者，它们一律回答“与我无关”；而这些测试的受害者都是各自新建的玩家，因此对其他测试和真实玩家
 * 而言，它们等于不存在。</p>
 *
 * <p>测试支架沿用 {@code KnifeBladeGameTest}：从未加入的真实服务端玩家、每个测试一个服务器任务，并在 {@code finally} 中把所有
 * 全局状态恢复原状。</p>
 */
public final class BodyHitGameTest implements FabricGameTest {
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

    private static final Set<BodyPart> LEGS = EnumSet.of(BodyPart.LEFT_LEG, BodyPart.RIGHT_LEG);
    private static final Set<BodyPart> HEAD = EnumSet.of(BodyPart.HEAD);
    private static final Set<BodyPart> CHEST = EnumSet.of(BodyPart.CHEST);

    /** What the registered test rules answer, per victim; no entry is "pass". / 已注册的测试规则按受害者给出的答复；没有条目即“与我无关”。 */
    private static final Map<UUID, Script> SCRIPTS = new ConcurrentHashMap<>();
    private static boolean registered;

    // ---- The dispatcher, on lists of its own / 分发器，使用自己的列表 ----

    /**
     * Every immunity is asked before any shield, each list in its own order; the first shield that absorbs ends the
     * hit and no later rule is asked; an immunity that voids ends it before any shield is asked, so nothing is
     * consumed; and a barrier ends it like an absorbing layer.
     * 所有免疫先于任何护盾被询问，两张列表各按自己的顺序；第一个吸收的护盾即结束这一击，其后的规则不再被询问；判其无效的免疫会在
     * 询问任何护盾之前结束它，因此不消耗任何东西；屏障与吸收层一样会结束它。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void immunitiesAnswerBeforeShieldsAndTheFirstThatStopsAHitEndsIt(TestContext context) {
        ServerPlayerEntity victim = newPlayer(context, "order_victim");
        ServerPlayerEntity attacker = newPlayer(context, "order_attacker");
        BodyHit hit = stab(victim, attacker).build();
        check(hit.offeredToShields(), "a hit a player answers for is offered to shields");

        List<String> asked = new ArrayList<>();
        ProtectionDecision decision = ProtectionDispatch.decide(
                List.of(rule(asked, "i1", ProtectionAnswer.pass()), rule(asked, "i2", ProtectionAnswer.pass())),
                List.of(rule(asked, "s1", ProtectionAnswer.pass()), rule(asked, "s2", ProtectionAnswer.pass())), hit);
        check(asked.equals(List.of("i1", "i2", "s1", "s2")), "the order of asking: " + asked);
        check(decision.verdict() == ProtectionDecision.Verdict.LANDS && decision.factors() == null
                && decision.layersSpent() == 0 && decision.shieldsAsked(), "a hit nobody stops lands: " + decision);

        asked.clear();
        decision = ProtectionDispatch.decide(
                List.of(rule(asked, "i1", ProtectionAnswer.pass())),
                List.of(rule(asked, "s1", ProtectionAnswer.pass()), rule(asked, "s2", ProtectionAnswer.absorbed()),
                        rule(asked, "s3", ProtectionAnswer.absorbed())), hit);
        check(asked.equals(List.of("i1", "s1", "s2")), "the first shield that absorbs is the last one asked: " + asked);
        check(decision.verdict() == ProtectionDecision.Verdict.ABSORBED && decision.layersSpent() == 0
                && decision.shieldsAsked(), "the first absorb wins: " + decision);

        asked.clear();
        decision = ProtectionDispatch.decide(
                List.of(rule(asked, "i1", ProtectionAnswer.pass()), rule(asked, "i2", ProtectionAnswer.voided()),
                        rule(asked, "i3", ProtectionAnswer.pass())),
                List.of(rule(asked, "s1", ProtectionAnswer.absorbed())), hit);
        check(asked.equals(List.of("i1", "i2")), "a voided hit asks nobody else, no shield among them: " + asked);
        check(decision.verdict() == ProtectionDecision.Verdict.VOIDED && decision.layersSpent() == 0
                && !decision.shieldsAsked(), "void consumes nothing: " + decision);

        asked.clear();
        decision = ProtectionDispatch.decide(List.of(),
                List.of(rule(asked, "s1", ProtectionAnswer.blocked()), rule(asked, "s2", ProtectionAnswer.absorbed())), hit);
        check(asked.equals(List.of("s1")) && decision.verdict() == ProtectionDecision.Verdict.ABSORBED,
                "a barrier takes the hit: " + asked + " " + decision);
        context.complete();
    }

    /**
     * What is offered to shields is decided by the dispatcher, once: every hit a player answers for or a weapon
     * dealt; not environment damage, which has neither, and not a hit that ignores shields. Immunities see all of
     * them.
     * 哪些受击交给护盾由分发器统一判定一次：凡是有玩家负责或由武器造成的受击；既无玩家负责又非武器造成的环境伤害不在其中，无视
     * 护盾的受击也不在其中。免疫则会见到所有这些受击。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void environmentDamageAndHitsThatIgnoreShieldsSkipTheShieldsButNotTheImmunities(TestContext context) {
        ServerPlayerEntity victim = newPlayer(context, "scope_victim");
        ServerPlayerEntity attacker = newPlayer(context, "scope_attacker");
        DamageSources sources = context.getWorld().getDamageSources();

        BodyHit fall = BodyHit.of(victim, sources.fall(), null, GameConstants.DeathReasons.VANILLA_DEATH)
                .on(LEGS, 2.0F).withoutWeapon().build();
        check(!fall.offeredToShields() && !fall.weapon() && fall.killer() == null,
                "a fall is environment damage: no weapon, nobody answers for it");
        List<String> asked = new ArrayList<>();
        ProtectionDecision decision = ProtectionDispatch.decide(
                List.of(rule(asked, "i1", ProtectionAnswer.pass())),
                List.of(rule(asked, "s1", ProtectionAnswer.absorbed())), fall);
        check(asked.equals(List.of("i1")) && decision.verdict() == ProtectionDecision.Verdict.LANDS
                && !decision.shieldsAsked(), "a fall asks the immunities and no shield: " + asked + " " + decision);
        decision = ProtectionDispatch.decide(List.of(rule(asked, "i2", ProtectionAnswer.voided())),
                List.of(rule(asked, "s1", ProtectionAnswer.absorbed())), fall);
        check(decision.verdict() == ProtectionDecision.Verdict.VOIDED, "an immunity voids a fall: " + decision);

        // An unnamed punch has no weapon identity, but a player answers for it. / 未命名的拳击没有武器身份，但有玩家为之负责。
        BodyHit punch = BodyHit.of(victim, sources.playerAttack(attacker), attacker,
                GameConstants.DeathReasons.VANILLA_DEATH).on(CHEST, 1.0F).withoutWeapon().build();
        check(punch.offeredToShields() && !punch.weapon(), "a hit a player answers for is offered");
        // A weapon nobody answers for (an ownerless blast). / 无人负责的武器（没有主人的爆炸）。
        BodyHit ownerless = BodyHit.of(victim, sources.explosion(null, null), null, GameConstants.DeathReasons.GRENADE)
                .onEachPart(amounts(0, 4, 0, 0, 0, 0, 0, 0, 0)).build();
        check(ownerless.offeredToShields() && ownerless.weapon() && ownerless.killer() == null,
                "a weapon's hit is offered even with nobody answering for it");

        BodyHit rope = stab(victim, attacker).ignoringShields().build();
        check(!rope.offeredToShields() && rope.ignoresShields(), "a hit that ignores shields is not offered");
        asked.clear();
        decision = ProtectionDispatch.decide(
                List.of(rule(asked, "i1", ProtectionAnswer.pass())),
                List.of(rule(asked, "s1", ProtectionAnswer.absorbed()), rule(asked, "s2", ProtectionAnswer.blocked())), rope);
        check(asked.equals(List.of("i1")) && decision.verdict() == ProtectionDecision.Verdict.LANDS
                && decision.layersSpent() == 0 && !decision.shieldsAsked(),
                "a hit that ignores shields spends none: " + asked + " " + decision);
        decision = ProtectionDispatch.decide(List.of(rule(asked, "i2", ProtectionAnswer.voided())), List.of(), rope);
        check(decision.verdict() == ProtectionDecision.Verdict.VOIDED, "an immunity still voids it: " + decision);
        context.complete();
    }

    /**
     * Piercing is the dispatcher's arithmetic: a hit that pierces N layers spends N absorbing layers and lands in
     * full, and layer N + 1 absorbs it whole; a protection of several layers is asked again for each layer the hit
     * pierces (owner 2026-11-30), until it has none left (it passes, the next rule is asked) or the budget is out (its
     * next layer absorbs the hit); a barrier stops it at any budget; a layer that says it is spent does not use the
     * budget and is not asked again.
     * 穿透是分发器的算术：穿透 N 层的受击消耗 N 层吸收护盾后全额落下，第 N + 1 层会把它整个吸收；拥有多层的保护在这一击每击穿
     * 其一层时都会被再次询问（所有者 2026-11-30），直到它没有剩余的层（放行，询问下一条规则）或额度用完（它的下一层吸收这一击）；
     * 屏障无论额度多少都能挡下它；自称“已消耗”的那一层不占用额度，也不会被再次询问。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aPiercingHitSpendsItsBudgetOfLayersAndTheNextLayerAbsorbsIt(TestContext context) {
        ServerPlayerEntity victim = newPlayer(context, "pierce_victim");
        ServerPlayerEntity attacker = newPlayer(context, "pierce_attacker");
        ProtectionRule barrier = hit -> ProtectionAnswer.blocked();
        ProtectionRule other = hit -> ProtectionAnswer.pass();

        BodyHit plain = stab(victim, attacker).build();
        check(plain.pierce() == 0 && stab(victim, attacker).piercing(-3).build().pierce() == 0,
                "an ordinary hit pierces nothing");
        Layers first = new Layers(1);
        Layers second = new Layers(1);
        checkDecision(ProtectionDispatch.decide(List.of(), List.of(first, second), plain),
                ProtectionDecision.Verdict.ABSORBED, 0, "no pierce: the first layer absorbs");
        check(first.left == 0 && second.left == 1 && first.asked == 1 && second.asked == 0,
                "no pierce: one layer spent, the next protection never asked");

        BodyHit two = stab(victim, attacker).piercing(2).build();
        checkDecision(ProtectionDispatch.decide(List.of(), List.of(new Layers(1), other, new Layers(1)), two),
                ProtectionDecision.Verdict.LANDS, 2, "pierce 2 through two one-layer protections lands");
        List<String> asked = new ArrayList<>();
        checkDecision(ProtectionDispatch.decide(List.of(), List.of(named(asked, "s1", new Layers(1)),
                        named(asked, "s2", new Layers(1)), named(asked, "s3", new Layers(1)),
                        named(asked, "s4", new Layers(1))), two),
                ProtectionDecision.Verdict.ABSORBED, 2, "pierce 2: the third layer absorbs");
        check(asked.equals(List.of("s1", "s1", "s2", "s2", "s3")),
                "each pierced protection is asked again and passes, the fourth is never asked: " + asked);
        checkDecision(ProtectionDispatch.decide(List.of(), List.of(new Layers(1), barrier, new Layers(1)), two),
                ProtectionDecision.Verdict.ABSORBED, 1, "a barrier stops a hit that still pierces");

        // One protection of several layers is several layers. / 一项多层的保护就是多层。
        Layers whiskey = new Layers(3);
        Layers after = new Layers(1);
        checkDecision(ProtectionDispatch.decide(List.of(), List.of(whiskey, after), two),
                ProtectionDecision.Verdict.ABSORBED, 2, "pierce 2 into three layers of one protection: its third absorbs");
        check(whiskey.left == 0 && whiskey.asked == 3 && after.asked == 0,
                "all three spent, asked three times, the next protection never asked: " + whiskey.left);
        whiskey = new Layers(2);
        after = new Layers(0);
        checkDecision(ProtectionDispatch.decide(List.of(), List.of(whiskey, after), two),
                ProtectionDecision.Verdict.LANDS, 2, "pierce 2 through two layers of one protection lands");
        check(whiskey.left == 0 && whiskey.asked == 3 && after.asked == 1,
                "it passes once it has none left and the next one is asked: " + whiskey.asked);
        BodyHit five = stab(victim, attacker).piercing(5).build();
        whiskey = new Layers(2);
        Layers psycho = new Layers(2);
        checkDecision(ProtectionDispatch.decide(List.of(), List.of(whiskey, psycho, new Layers(4)), five),
                ProtectionDecision.Verdict.ABSORBED, 5, "pierce 5 into 2 + 2 + 4 layers: the sixth absorbs");

        checkDecision(ProtectionDispatch.decide(List.of(), List.of(ignored -> ProtectionAnswer.spent(), other), plain),
                ProtectionDecision.Verdict.LANDS, 1, "a spent layer lets the hit go on");
        checkDecision(ProtectionDispatch.decide(List.of(),
                        List.<ProtectionRule>of(ignored -> ProtectionAnswer.spent(), new Layers(1), new Layers(1)), plain),
                ProtectionDecision.Verdict.ABSORBED, 1, "a spent layer, then the next layer absorbs");
        BodyHit one = stab(victim, attacker).piercing(1).build();
        asked.clear();
        checkDecision(ProtectionDispatch.decide(List.of(), List.of(rule(asked, "spent", ProtectionAnswer.spent()),
                        new Layers(1), new Layers(1), new Layers(1)), one),
                ProtectionDecision.Verdict.ABSORBED, 2, "a spent layer does not use the pierce budget");
        check(asked.equals(List.of("spent")), "a spent layer is not asked again: " + asked);

        BodyHit everything = stab(victim, attacker).piercing(Integer.MAX_VALUE).build();
        checkDecision(ProtectionDispatch.decide(List.of(), List.<ProtectionRule>of(new Layers(2), new Layers(1),
                        ignored -> ProtectionAnswer.spent(), new Layers(3), new Layers(1)), everything),
                ProtectionDecision.Verdict.LANDS, 8, "a hit that pierces everything spends every layer it meets");
        context.complete();
    }

    /**
     * A test protection of {@code left} layers: each ask spends one and answers absorbed, then it passes.
     * 测试用的保护，共 {@code left} 层：每次询问扣掉一层并答复 absorbed，之后放行。
     */
    private static final class Layers implements ProtectionRule {
        int left;
        int asked;

        Layers(int layers) {
            this.left = layers;
        }

        @Override
        public ProtectionAnswer answer(Attack hit) {
            asked++;
            if (left <= 0) {
                return ProtectionAnswer.pass();
            }
            left--;
            return ProtectionAnswer.absorbed();
        }
    }

    private static ProtectionRule named(List<String> asked, String name, ProtectionRule rule) {
        return hit -> {
            asked.add(name);
            return rule.answer(hit);
        };
    }

    /**
     * The ray helpers of the builder: a ray, a projectile's flight and the shooter's look each land the amount on the
     * part they strike, through the armour, and say where the hit comes from (the ray's start, one step back along
     * the flight, the shooter's eyes). A look that passes over the victim still lands, on the part nearest to it.
     * 构造器的射线辅助方法：射线、投射物的飞行轨迹与射手的视线都把伤害量落在其击中的部位上（经过护甲），并说明这一击来自何处
     * （射线起点、沿飞行轨迹后退一步处、射手的眼睛）。从受害者头顶越过的视线仍会落下，落在离它最近的部位。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aRayAProjectileAndALookLandOnThePartTheyStrike(TestContext context) {
        ServerPlayerEntity victim = newPlayer(context, "ray_victim");
        ServerPlayerEntity shooter = newPlayer(context, "ray_shooter");
        Vec3d feet = stand(context, victim);
        DamageSource source = context.getWorld().getDamageSources().playerAttack(shooter);
        double z = feet.z + 2 * PX;

        Vec3d start = new Vec3d(feet.x - 3.0, feet.y + 28 * PX, z);
        Vec3d end = new Vec3d(feet.x + 3.0, feet.y + 28 * PX, z);
        BodyHit head = BodyHit.of(victim, source, shooter, GameConstants.DeathReasons.GUN)
                .onRay(null, start, end, 5.0F).build();
        check(head.strikes(BodyPart.HEAD) && head.amount() == 5.0F && head.origin() == start,
                "a ray at the head lands on the head and comes from its start: " + Arrays.toString(parts(head)));
        BodyHit lagged = BodyHit.of(victim, source, shooter, GameConstants.DeathReasons.GUN)
                .onRay(shooter, start, end, 5.0F).build();
        check(lagged.strikes(BodyPart.HEAD), "the same ray, rewound for a shooter: " + Arrays.toString(parts(lagged)));

        Vec3d legs = new Vec3d(feet.x - 0.5, feet.y + 6 * PX, z);
        Vec3d motion = new Vec3d(0.8, 0.0, 0.0);
        BodyHit arrow = BodyHit.of(victim, source, shooter, GameConstants.DeathReasons.GUN)
                .onProjectile(legs, motion, 2.0F).build();
        check(strikesALeg(arrow) && arrow.origin().equals(legs.subtract(motion)),
                "a projectile at the legs lands on a leg and comes from one step back: "
                        + Arrays.toString(parts(arrow)) + " from " + arrow.origin());
        BodyHit afterMove = BodyHit.of(victim, source, shooter, GameConstants.DeathReasons.GUN)
                .onProjectile(new Vec3d(feet.x + 0.1, legs.y, z), motion, 2.0F).build();
        check(strikesALeg(afterMove), "a projectile already inside the body still finds the leg it entered: "
                + Arrays.toString(parts(afterMove)));

        aim(shooter, feet, CHEST_UP);
        BodyHit chest = BodyHit.of(victim, source, shooter, GameConstants.DeathReasons.GUN).onLook(shooter, 3.0F).build();
        check(chest.strikes(BodyPart.CHEST) && chest.amount() == 3.0F && chest.origin().equals(shooter.getEyePos()),
                "a look at the chest lands on the chest and comes from the eyes: " + Arrays.toString(parts(chest)));
        aim(shooter, feet, 60 * PX);
        BodyHit over = BodyHit.of(victim, source, shooter, GameConstants.DeathReasons.GUN).onLook(shooter, 3.0F).build();
        check(over.strikes(BodyPart.HEAD), "a look over the head lands on the nearest part, the head: "
                + Arrays.toString(parts(over)));
        context.complete();
    }

    private static BodyPart[] parts(BodyHit hit) {
        return Arrays.stream(BodyPart.values()).filter(hit::strikes).toArray(BodyPart[]::new);
    }

    private static boolean strikesALeg(BodyHit hit) {
        return parts(hit).length == 1 && (hit.strikes(BodyPart.LEFT_LEG) || hit.strikes(BodyPart.RIGHT_LEG));
    }

    /**
     * Scaling: the factors of several rules multiply per part and only a hit that lands carries them; a factor is
     * kept within 0..1.
     * 缩放：多条规则的系数按部位相乘，只有落下的受击才带有系数；系数被限制在 0..1。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void scalingFactorsMultiplyPerPart(TestContext context) {
        ServerPlayerEntity victim = newPlayer(context, "scale_victim");
        ServerPlayerEntity attacker = newPlayer(context, "scale_attacker");
        BodyHit hit = stab(victim, attacker).build();
        ProtectionRule head = ignored -> BodyPart.HEAD.scaled(0.1F);
        ProtectionRule half = ignored -> ProtectionAnswer.scaled(
                new float[] {0.5F, 0.5F, 0.5F, 0.5F, 0.5F, 0.5F, 0.5F, 0.5F, 0.5F});

        ProtectionDecision decision = ProtectionDispatch.decide(List.of(), List.of(head, half), hit);
        check(decision.verdict() == ProtectionDecision.Verdict.LANDS && decision.factors() != null,
                "a scaled hit lands with its factors: " + decision);
        near(decision.factor(BodyPart.HEAD.ordinal()), 0.05F, "the head, scaled twice");
        near(decision.factor(BodyPart.CHEST.ordinal()), 0.5F, "the chest, scaled once");
        check(decision.layersSpent() == 0, "scaling spends nothing: " + decision.layersSpent());

        decision = ProtectionDispatch.decide(List.of(), List.of(head, ignored -> ProtectionAnswer.absorbed()), hit);
        check(decision.verdict() == ProtectionDecision.Verdict.ABSORBED && decision.factors() == null,
                "an absorbed hit carries no factors: " + decision);

        near(BodyPart.HEAD.scaled(7.0F).factor(BodyPart.HEAD.ordinal()), 1.0F, "a factor above 1");
        near(BodyPart.HEAD.scaled(-1.0F).factor(BodyPart.HEAD.ordinal()), 0.0F, "a factor below 0");
        near(BodyPart.HEAD.scaled(Float.NaN).factor(BodyPart.HEAD.ordinal()), 1.0F, "a factor that is NaN");
        near(BodyPart.HEAD.scaled(0.1F).factor(BodyPart.CHEST.ordinal()), 1.0F, "a part the answer leaves alone");
        near(ProtectionAnswer.absorbed().factor(BodyPart.HEAD.ordinal()), 1.0F, "an answer that scales nothing");
        context.complete();
    }

    /**
     * The value a rule reads: who, why (the very death-reason object), what lands on each part, in vanilla points,
     * and what the hit is to shields. A shared hit's amount on a part is its share as the pool stands.
     * 规则读取的值：谁、因何（死因对象本身）、各部位上落下多少原版点数，以及这一击对护盾而言是什么。分担式受击在某部位上的量即按
     * 当前血量池算出的份额。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aHitSaysWhatLandsOnEachPart(TestContext context) {
        ServerPlayerEntity victim = newPlayer(context, "value_victim");
        ServerPlayerEntity attacker = newPlayer(context, "value_attacker");
        BodyHealthComponent body = BodyHealthComponent.KEY.get(victim);
        DamageSources sources = context.getWorld().getDamageSources();
        DamageSource source = sources.playerAttack(attacker);
        Vec3d origin = new Vec3d(1.0, 2.0, 3.0);

        BodyHit hit = BodyHit.of(victim, source, attacker, GameConstants.DeathReasons.KNIFE)
                .on(LEGS, 2.0F).from(origin).piercing(3).build();
        check(hit.victim() == victim && hit.killer() == attacker && hit.source() == source && hit.weapon()
                && hit.deathReason() == GameConstants.DeathReasons.KNIFE && hit.origin() == origin
                && hit.pierce() == 3 && !hit.ignoresShields(), "the hit carries what it was built with");
        checkAmounts(hit, "2 points on both legs", 0, 0, 0, 0, 0, 1, 1, 0, 0);
        check(hit.strikes(BodyPart.LEFT_LEG) && !hit.strikes(BodyPart.HEAD), "the legs are struck, the head is not");
        check(stab(victim, attacker).build().origin() == null, "an origin nobody gave is unknown");

        body.setHealth(BodyPart.LEFT_LEG, 0);
        checkAmounts(BodyHit.of(victim, source, attacker, GameConstants.DeathReasons.KNIFE).on(LEGS, 2.0F).build(),
                "2 points on the legs, the left one at zero", 0, 0, 0, 0, 0, 0, 2, 0, 0);
        body.setHealth(BodyPart.RIGHT_LEG, 0);
        checkAmounts(BodyHit.of(victim, source, attacker, GameConstants.DeathReasons.KNIFE).on(LEGS, 2.0F).build(),
                "2 points on legs that are both at zero", 0, 0, 0, 0, 0, 1, 1, 0, 0);
        body.restoreAll();

        checkAmounts(BodyHit.of(victim, source, attacker, GameConstants.DeathReasons.KNIFE)
                        .onEachPart(amounts(2, 4, Float.NaN, -1, 0, 4, 0, 0, 0)).build(),
                "an amount for each part", 2, 4, 0, 0, 0, 4, 0, 0, 0);
        checkAmounts(BodyHit.of(victim, source, attacker, GameConstants.DeathReasons.KNIFE)
                        .unarmored(HEAD, 35).build(),
                "35 body points on the head", 3.5F, 0, 0, 0, 0, 0, 0, 0, 0);
        checkAmounts(BodyHit.of(victim, source, attacker, GameConstants.DeathReasons.KNIFE).on(HEAD, 0.0F).build(),
                "a hit of nothing", 0, 0, 0, 0, 0, 0, 0, 0, 0);
        boolean refused = false;
        try {
            BodyHit.of(victim, source, attacker, GameConstants.DeathReasons.KNIFE).build();
        } catch (IllegalStateException expected) {
            refused = true;
        }
        check(refused, "a hit that lands nothing cannot be built");

        // What a weapon pays for (owner, 2026-11-30). / 武器为之付出代价的结局（所有者，2026-11-30）。
        check(!AttackOutcome.VOIDED.costsAKill() && !AttackOutcome.VOIDED.landed() && !AttackOutcome.VOIDED.killRan(),
                "a voided hit costs nothing and did nothing");
        check(AttackOutcome.ABSORBED.costsAKill() && !AttackOutcome.ABSORBED.landed()
                && !AttackOutcome.ABSORBED.killRan(), "an absorbed hit costs a kill and touched nobody");
        check(!AttackOutcome.WOUNDED.costsAKill() && AttackOutcome.WOUNDED.landed()
                && !AttackOutcome.WOUNDED.killRan(), "a wound costs nothing");
        for (AttackOutcome killed : List.of(AttackOutcome.LETHAL, AttackOutcome.KILL_TAKEN_BACK)) {
            check(killed.costsAKill() && killed.landed() && killed.killRan(), killed + " is a kill that ran");
        }
        context.complete();
    }

    // ---- The landing point / 落点 ----

    /**
     * A hit a shield absorbs is taken whole in the victim's place: the pool is untouched, the armour does not wear,
     * the victim shows nothing and the layer is gone, so the next hit lands. A hit an immunity voids asks no shield
     * and spends nothing. The registered immunity is asked before the registered shield.
     * 被护盾吸收的受击由护盾替受害者整个承受：血量池不变，护甲不损耗，受害者没有任何表现，而那一层没了，因此下一击会落下。被免疫
     * 判为无效的受击不询问任何护盾，也不消耗任何东西。已注册的免疫先于已注册的护盾被询问。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void anAbsorbedHitLeavesThePoolAndTheArmourWhole(TestContext context) {
        Round round = new Round(context, "absorb");
        try {
            ServerPlayerEntity victim = round.victim;
            ServerPlayerEntity attacker = round.attacker;
            round.begin(true, WatheRoles.KILLER, WatheRoles.CIVILIAN);
            ItemStack vest = new ItemStack(SparkDlcItems.bodyguardVest());
            victim.equipStack(EquipmentSlot.CHEST, vest);
            Script script = round.script(victim);
            int[] shown = new int[1];

            script.layers = 1;
            AttackOutcome outcome = BodyDamageService.land(stab(victim, attacker).onLanding(() -> shown[0]++).build());
            check(outcome == AttackOutcome.ABSORBED, "the layer takes the stab: " + outcome);
            checkPool(round.body, "a stab a shield absorbed", 35, 85, 70, 60, 60, 65, 65, 20, 20);
            check(vest.getDamage() == 0 && shown[0] == 0 && script.layers == 0,
                    "nothing wore, nothing was shown and the layer is gone: " + vest.getDamage() + ", " + shown[0]);
            check(script.immunityAsked.size() == 1 && script.shieldAsked.size() == 1, "each rule was asked once");

            // 7 vanilla points behind a whole vest: 70 × 0.266 = 19 (see KnifeBladeGameTest). / 隔着完好的防弹衣 7 点原版伤害。
            outcome = BodyDamageService.land(stab(victim, attacker).onLanding(() -> shown[0]++).build());
            check(outcome == AttackOutcome.WOUNDED, "with the layer gone the next stab lands: " + outcome);
            checkPool(round.body, "a stab at the chest behind a vest", 35, 66, 70, 60, 60, 65, 65, 20, 20);
            check(vest.getDamage() == 7 && shown[0] == 1, "the vest wore and the hurt was shown once");

            script.layers = 1;
            script.immunity = hit -> ProtectionAnswer.voided();
            int shieldAsked = script.shieldAsked.size();
            outcome = BodyDamageService.land(stab(victim, attacker).onLanding(() -> shown[0]++).build());
            check(outcome == AttackOutcome.VOIDED, "the immunity voids the stab: " + outcome);
            checkPool(round.body, "a stab an immunity voided", 35, 66, 70, 60, 60, 65, 65, 20, 20);
            check(vest.getDamage() == 7 && shown[0] == 1 && script.layers == 1
                    && script.shieldAsked.size() == shieldAsked, "a voided hit spends no layer and asks no shield");
            check(GameFunctions.isPlayerPlayingAndAlive(victim), "nobody died");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * Factors reach the armour step: the hit becomes a hit of the reduced amounts, so the armour formula and the
     * wear see them. Behind a whole Bodyguard vest (20 armour, 9 toughness on the chest slot) 10 points on the chest
     * pass 1 − (20 − 10 / 4.25) / 25 = 0.294: 29 of 100, wear 10. Halved to 5 they pass 1 − (20 − 5 / 4.25) / 25 =
     * 0.247: 12 of 50, wear 5. A hit scaled down to nothing does nothing.
     * 系数会到达护甲这一步：这一击变为削弱后数值的一击，护甲公式与损耗看到的都是它们。隔着完好的保镖防弹衣（胸部槽 20 护甲、
     * 9 韧性），胸部 10 点的穿透系数为 1 − (20 − 10 / 4.25) / 25 = 0.294：100 点中的 29 点，损耗 10。减半为 5 点时穿透系数为
     * 1 − (20 − 5 / 4.25) / 25 = 0.247：50 点中的 12 点，损耗 5。被缩放到零的受击什么都不做。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void scaledFactorsReachTheArmourStep(TestContext context) {
        Round round = new Round(context, "scaled");
        try {
            ServerPlayerEntity victim = round.victim;
            ServerPlayerEntity attacker = round.attacker;
            DamageSource source = round.world.getDamageSources().playerAttack(attacker);
            round.begin(true, WatheRoles.KILLER, WatheRoles.CIVILIAN);
            ItemStack vest = new ItemStack(SparkDlcItems.bodyguardVest());
            victim.equipStack(EquipmentSlot.CHEST, vest);
            Script script = round.script(victim);

            AttackOutcome outcome = BodyDamageService.damageThroughArmor(victim, CHEST, 10.0F, source, attacker,
                    GameConstants.DeathReasons.KNIFE);
            check(outcome == AttackOutcome.WOUNDED, "10 points behind a vest wound: " + outcome);
            checkPool(round.body, "10 points on the chest behind a vest", 35, 56, 70, 60, 60, 65, 65, 20, 20);
            check(vest.getDamage() == 10, "the vest lost " + vest.getDamage());

            round.body.restoreAll();
            vest.setDamage(0);
            script.shield = hit -> BodyPart.CHEST.scaled(0.5F);
            outcome = BodyDamageService.damageThroughArmor(victim, CHEST, 10.0F, source, attacker,
                    GameConstants.DeathReasons.KNIFE);
            check(outcome == AttackOutcome.WOUNDED, "the halved hit wounds: " + outcome);
            checkPool(round.body, "10 points on the chest, halved, behind a vest", 35, 73, 70, 60, 60, 65, 65, 20, 20);
            check(vest.getDamage() == 5, "the vest lost " + vest.getDamage() + " to the halved hit");

            // A hit with an amount per part: only the head's amount is scaled. 2 × 0.1 = 0.2 points, 2 body points;
            // the chest, bare now, takes its 4 points whole.
            // 逐部位给值的受击：只有头部的数值被缩放。2 × 0.1 = 0.2 点，即 2 点部位伤害；此时没有护甲的胸部全额承受 4 点。
            round.body.restoreAll();
            victim.equipStack(EquipmentSlot.CHEST, ItemStack.EMPTY);
            script.shield = hit -> BodyPart.HEAD.scaled(0.1F);
            outcome = BodyDamageService.damageEachPartThroughArmor(victim, amounts(2, 4, 0, 0, 0, 0, 0, 0, 0),
                    round.world.getDamageSources().explosion(null, null), attacker, GameConstants.DeathReasons.GRENADE,
                    () -> {
                        throw new GameTestException("a hit the victim survives runs no kill");
                    });
            check(outcome == AttackOutcome.WOUNDED, "the ricochet wounds: " + outcome);
            checkPool(round.body, "2 on the head at a tenth, 4 on the chest", 33, 45, 70, 60, 60, 65, 65, 20, 20);

            round.body.restoreAll();
            script.shield = hit -> BodyPart.CHEST.scaled(0.0F);
            int[] shown = new int[1];
            outcome = BodyDamageService.land(stab(victim, attacker).onLanding(() -> shown[0]++).build());
            check(outcome == AttackOutcome.VOIDED && shown[0] == 0, "a hit scaled to nothing does nothing: " + outcome);
            checkPool(round.body, "a hit scaled to nothing", 35, 85, 70, 60, 60, 65, 65, 20, 20);
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * The owner's scope through the real hook: a 0.1 knife click is offered to a shield, absorbed whole, and costs
     * the attacker what a kill costs (the cooldown, the stance); the pool is whole. The shield sees the hit as it
     * is: 0.1 points, the attacker, the knife's own death-reason constant, the attacker's position. A fall is not
     * offered to the shield and lands, yet an immunity voids it; an unnamed hit a player answers for is offered.
     * 所有者定下的范围，经由真实钩子检验：0.1 的小刀左键会交给护盾，被整个吸收，并让攻击者付出一次击杀的代价（冷却、架势）；血量池
     * 完好。护盾看到的就是这一击本来的样子：0.1 点、攻击者、小刀自己的死因常量、攻击者的位置。摔落不交给护盾而照常落下，但免疫可以
     * 判其无效；有玩家负责的未命名受击则会交给护盾。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aPlainClickIsAbsorbedWholeAndAFallIsNotOfferedToShields(TestContext context) {
        Round round = new Round(context, "click");
        try {
            ServerPlayerEntity attacker = round.attacker;
            ServerPlayerEntity victim = round.victim;
            DamageSources sources = round.world.getDamageSources();
            round.begin(true, WatheRoles.KILLER, WatheRoles.CIVILIAN);
            round.world.getServer().setPvpEnabled(true);
            endJoinProtection(victim);
            aim(attacker, round.feet, CHEST_UP);
            round.sharpen();
            Script script = round.script(victim);

            script.layers = 1;
            attacker.attack(victim);
            checkPool(round.body, "a knife click a shield absorbed", 35, 85, 70, 60, 60, 65, 65, 20, 20);
            check(script.layers == 0 && script.shieldAsked.size() == 1, "the click spent the layer");
            BodyHit click = script.shieldAsked.get(0);
            check(click.amount() == BladeRules.KNIFE_PLAIN_DAMAGE && click.strikes(BodyPart.CHEST)
                    && click.killer() == attacker && click.weapon()
                    && click.deathReason() == GameConstants.DeathReasons.KNIFE, "the shield sees the knife's click: "
                    + click.amount() + " by " + click.killer() + " as " + click.deathReason());
            check(click.origin() != null && click.origin().distanceTo(attacker.getPos()) < 1.0e-6,
                    "the click comes from the attacker: " + click.origin());
            check(cooling(attacker), "an absorbed click pays the cooldown");
            check(!round.stance.isActive(), "an absorbed click ends the stance");
            check(!round.game.isPlayerDead(victim.getUuid()), "an absorbed click kills nobody");

            attacker.getItemCooldownManager().remove(WatheItems.KNIFE);
            victim.timeUntilRegen = 0;
            attacker.attack(victim);
            checkPool(round.body, "the next click, with the layer gone", 35, 84, 70, 60, 60, 65, 65, 20, 20);
            check(!cooling(attacker), "a click the victim survived costs nothing");

            // A fall: nobody answers for it and no weapon dealt it. Its 20 body points land on the legs and feet,
            // shared 65 : 65 : 20 : 20 (of 170): 7.6, 7.6, 2.4, 2.4 round down to 7, 7, 2, 2 and the two points left
            // go to the largest remainders, the legs: 8, 8, 2, 2.
            // 摔落：无人负责，也并非武器造成。它的 20 点部位伤害按 65 : 65 : 20 : 20（共 170）落在双腿与双脚上：7.6、7.6、
            // 2.4、2.4 向下取整为 7、7、2、2，余下的两点给余数最大的双腿：8、8、2、2。
            round.body.restoreAll();
            script.layers = 1;
            int shieldAsked = script.shieldAsked.size();
            int immunityAsked = script.immunityAsked.size();
            victim.timeUntilRegen = 0;
            victim.damage(sources.fall(), 2.0F);
            checkPool(round.body, "a 2-point fall with a shield up", 35, 85, 70, 60, 60, 57, 57, 18, 18);
            check(script.layers == 1 && script.shieldAsked.size() == shieldAsked, "a fall is not offered to the shield");
            check(script.immunityAsked.size() == immunityAsked + 1, "the immunity was asked about the fall");
            BodyHit fall = script.immunityAsked.get(immunityAsked);
            check(!fall.weapon() && fall.killer() == null && !fall.offeredToShields()
                    && fall.deathReason() == GameConstants.DeathReasons.VANILLA_DEATH, "a fall is environment damage");
            script.immunity = hit -> ProtectionAnswer.voided();
            victim.timeUntilRegen = 0;
            victim.damage(sources.fall(), 2.0F);
            checkPool(round.body, "a fall an immunity voided", 35, 85, 70, 60, 60, 57, 57, 18, 18);
            script.immunity = hit -> ProtectionAnswer.pass();

            // A player's hit that no weapon named. / 没有任何武器为之命名的玩家攻击。
            round.body.restoreAll();
            attacker.getInventory().setStack(0, ItemStack.EMPTY);
            victim.timeUntilRegen = 0;
            victim.damage(sources.playerAttack(attacker), 1.0F);
            checkPool(round.body, "an unnamed hit a shield absorbed", 35, 85, 70, 60, 60, 65, 65, 20, 20);
            check(script.layers == 0, "a hit a player answers for is offered to the shield");
            BodyHit punch = script.shieldAsked.get(script.shieldAsked.size() - 1);
            check(!punch.weapon() && punch.killer() == attacker, "it has no weapon identity, but somebody answers");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * The knife's stab through Wathe's receiver: one an immunity voids costs nothing (no cooldown, the stance goes
     * on, the pool is whole), a wound costs nothing either, and one a shield absorbs whole costs what a kill costs:
     * the cooldown, and the stance ends. The shield sees the stab from the attacker's eyes.
     * 经由 Wathe 接收器的小刀刺击：被免疫判为无效的一刺不付出任何代价（没有冷却，架势继续，血量池完好），未致死的一刺同样不付出
     * 代价，而被护盾整个吸收的一刺付出一次击杀的代价：进入冷却，架势结束。护盾看到的刺击来自攻击者的眼睛。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void anAbsorbedStabCostsAKillAndAVoidedOneCostsNothing(TestContext context) {
        Round round = new Round(context, "stab");
        try {
            ServerPlayerEntity attacker = round.attacker;
            ServerPlayerEntity victim = round.victim;
            round.begin(true, WatheRoles.KILLER, WatheRoles.CIVILIAN);
            round.join(victim);
            aim(attacker, round.feet, CHEST_UP);
            round.sharpen();
            Script script = round.script(victim);

            script.immunity = hit -> ProtectionAnswer.voided();
            script.layers = 1;
            round.stab();
            checkPool(round.body, "a stab an immunity voided", 35, 85, 70, 60, 60, 65, 65, 20, 20);
            check(!cooling(attacker) && round.stance.isActive(), "a voided stab costs nothing");
            check(script.layers == 1 && script.shieldAsked.isEmpty(), "a voided stab reaches no shield");

            script.immunity = hit -> ProtectionAnswer.pass();
            script.layers = 0;
            round.stance.serverTick();
            round.stab();
            checkPool(round.body, "a stab that lands", 35, 15, 70, 60, 60, 65, 65, 20, 20);
            check(!cooling(attacker) && round.stance.isActive(), "a wound costs nothing");

            script.layers = 1;
            round.stance.serverTick();
            round.stab();
            checkPool(round.body, "a stab a shield absorbed", 35, 15, 70, 60, 60, 65, 65, 20, 20);
            check(script.layers == 0, "the stab spent the layer");
            BodyHit stab = script.shieldAsked.get(script.shieldAsked.size() - 1);
            check(stab.amount() == BladeRules.KNIFE_STAB_DAMAGE && stab.strikes(BodyPart.CHEST)
                    && stab.killer() == attacker && stab.deathReason() == GameConstants.DeathReasons.KNIFE
                    && stab.origin() != null && stab.origin().distanceTo(attacker.getEyePos()) < 1.0e-6,
                    "the shield sees the stab: " + stab.amount() + " from " + stab.origin());
            check(cooling(attacker), "an absorbed stab pays the cooldown");
            check(!round.stance.isActive(), "an absorbed stab ends the stance");
            check(!round.game.isPlayerDead(victim.getUuid()) && round.bodiesOf(victim).isEmpty(),
                    "an absorbed stab kills nobody");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * The Veteran pays for a kill with a counted use: a stab a shield absorbs whole spends one, with no cooldown,
     * and ends the stance; a stab an immunity voids spends none.
     * 老兵以计次作为击杀的代价：被护盾整个吸收的一刺扣一次次数，没有冷却，并结束架势；被免疫判为无效的一刺不扣次数。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void anAbsorbedStabSpendsAVeteranUse(TestContext context) {
        Round round = new Round(context, "veteran");
        try {
            ServerPlayerEntity attacker = round.attacker;
            ServerPlayerEntity victim = round.victim;
            round.begin(true, WatheRoles.VETERAN, WatheRoles.KILLER);
            round.join(victim);
            VeteranKnifeService.assignForRole(attacker, WatheRoles.VETERAN);
            VeteranKnifeComponent uses = VeteranKnifeComponent.KEY.get(attacker);
            check(uses.getStabUsesLeft() == 2, "a Veteran starts with two uses: " + uses.getStabUsesLeft());
            aim(attacker, round.feet, CHEST_UP);
            Script script = round.script(victim);

            round.use();
            check(round.stance.isActive(), "the Veteran's use key raises the stance at once");
            script.immunity = hit -> ProtectionAnswer.voided();
            round.stab();
            checkPool(round.body, "the Veteran's stab an immunity voided", 35, 85, 70, 60, 60, 65, 65, 20, 20);
            check(uses.getStabUsesLeft() == 2 && round.stance.isActive(), "a voided stab spends no use");

            script.immunity = hit -> ProtectionAnswer.pass();
            script.layers = 1;
            round.stance.serverTick();
            round.stab();
            checkPool(round.body, "the Veteran's stab a shield absorbed", 35, 85, 70, 60, 60, 65, 65, 20, 20);
            check(script.layers == 0 && uses.getStabUsesLeft() == 1, "an absorbed stab spends a use: "
                    + uses.getStabUsesLeft());
            check(!cooling(attacker), "the Veteran has no cooldown");
            check(!round.stance.isActive(), "an absorbed stab ends the Veteran's stance");
            check(!round.game.isPlayerDead(victim.getUuid()) && !round.game.isPlayerDead(attacker.getUuid()),
                    "nobody died");
        } finally {
            VeteranKnifeService.reset(round.attacker);
            round.restore();
        }
        context.complete();
    }

    /**
     * A kill that was taken back did not happen: after a lethal hit whose kill leaves the victim playing and alive,
     * the pool is what it was before that hit, the armour wear stays, and a later scratch only wounds. A kill that
     * restored the pool itself ("died and came back") is not rolled back. A pool that was already lethal before the
     * hit does not stay so. A committed death is a death, and the only outcome {@code victimDied} says yes to.
     * 被取消的击杀等于没有发生：致死受击的击杀之后受害者仍在局中存活时，血量池恢复为这一击之前的状态，护甲损耗保留，之后的轻微
     * 伤害只会造成受伤。自行恢复了血量池的击杀（“死而复返”）不会被回滚。在这一击之前就已致死的血量池不会继续致死。落定的死亡
     * 就是死亡，也是 {@code victimDied} 唯一回答“是”的结果。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aKillThatIsTakenBackRollsTheHitBack(TestContext context) {
        Round round = new Round(context, "rollback");
        try {
            ServerPlayerEntity victim = round.victim;
            ServerPlayerEntity attacker = round.attacker;
            DamageSource source = round.world.getDamageSources().playerAttack(attacker);
            round.begin(true, WatheRoles.KILLER, WatheRoles.CIVILIAN);
            ItemStack vest = new ItemStack(SparkDlcItems.bodyguardVest());
            victim.equipStack(EquipmentSlot.CHEST, vest);
            int[] kills = new int[1];

            // 40 points on the chest behind the vest pass 1 − (20 − 40 / 4.25) / 25 = 0.576: 231 of 400 empty the
            // chest. The vest wears 40.
            // 胸部 40 点隔着防弹衣的穿透系数为 1 − (20 − 40 / 4.25) / 25 = 0.576：400 点中的 231 点打空胸部。防弹衣损耗 40。
            round.body.setHealth(BodyPart.LEFT_LEG, 40);
            AttackOutcome outcome = BodyDamageService.land(
                    BodyHit.of(victim, source, attacker, GameConstants.DeathReasons.KNIFE).on(CHEST, 40.0F).build(),
                    () -> {
                        kills[0]++;
                        check(round.body.health(BodyPart.CHEST) == 0, "the kill runs on a lethal pool");
                    });
            check(outcome == AttackOutcome.KILL_TAKEN_BACK && kills[0] == 1 && !outcome.victimDied(victim),
                    "the kill ran and was taken back, nobody died: " + outcome);
            checkPool(round.body, "the pool before the blow that was taken back", 35, 85, 70, 60, 60, 40, 65, 20, 20);
            check(vest.getDamage() == 40, "the armour wear of the blow stays: " + vest.getDamage());
            outcome = BodyDamageService.damage(victim, LEGS, 1, attacker, GameConstants.DeathReasons.KNIFE);
            check(outcome == AttackOutcome.WOUNDED && GameFunctions.isPlayerPlayingAndAlive(victim)
                    && !outcome.victimDied(victim), "a later scratch does not kill: " + outcome);
            checkPool(round.body, "a scratch after the rollback", 35, 85, 70, 60, 60, 39, 65, 20, 20);

            // "Died and came back": the kill restores the pool itself. / “死而复返”：击杀自行恢复了血量池。
            victim.equipStack(EquipmentSlot.CHEST, ItemStack.EMPTY);
            outcome = BodyDamageService.land(
                    BodyHit.of(victim, source, attacker, GameConstants.DeathReasons.KNIFE).on(HEAD, 4.0F).build(),
                    () -> {
                        kills[0]++;
                        round.body.restoreAll();
                    });
            check(outcome == AttackOutcome.LETHAL && kills[0] == 2, "a kill that restored the pool is not taken back: "
                    + outcome);
            check(!outcome.victimDied(victim), "a victim who died and came back did not die of the hit");
            checkPool(round.body, "the pool a reborn victim was given", 35, 85, 70, 60, 60, 65, 65, 20, 20);

            // Already lethal before the hit: the rollback leaves the vital part at 1. / 受击之前就已致死：回滚后要害部位为 1。
            round.body.setHealth(BodyPart.HEAD, 0);
            round.body.setHealth(BodyPart.LEFT_ARM, 30);
            outcome = BodyDamageService.land(
                    BodyHit.of(victim, source, attacker, GameConstants.DeathReasons.KNIFE).on(LEGS, 0.2F).build(),
                    () -> kills[0]++);
            check(outcome == AttackOutcome.KILL_TAKEN_BACK && kills[0] == 3, "a scratch on a lethal pool tries the"
                    + " kill: " + outcome);
            checkPool(round.body, "a pool that was lethal before the hit", 1, 85, 70, 30, 60, 65, 65, 20, 20);
            outcome = BodyDamageService.damage(victim, LEGS, 2, attacker, GameConstants.DeathReasons.KNIFE);
            check(outcome == AttackOutcome.WOUNDED, "the lethal state did not stick: " + outcome);
            int[] pool = {0, 0, 5, 6, 7, 8, 9, 10, 11};
            check(Arrays.equals(BodyDamageRules.rolledBack(pool), new int[] {1, 1, 5, 6, 7, 8, 9, 10, 11})
                    && pool[0] == 0, "the vital parts of a rolled-back pool are at least 1");

            // A committed death. / 落定的死亡。
            round.body.restoreAll();
            outcome = BodyDamageService.damage(victim, HEAD, 35, attacker, GameConstants.DeathReasons.KNIFE);
            check(outcome == AttackOutcome.LETHAL && round.game.isPlayerDead(victim.getUuid())
                    && outcome.victimDied(victim), "a kill nothing takes back is a death: " + outcome);
            checkPool(round.body, "the pool after a committed death", 35, 85, 70, 60, 60, 65, 65, 20, 20);
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * "The shields have already answered this hit" is true for the victim exactly while the kill of a hit the
     * shields were asked about runs: not before, not after, not for anybody else, and not in the kill of
     * environment damage or of a hit that ignores shields. A kill made later by other code keeps it open until that
     * code is done, and is rolled back then if it was taken back.
     * “护盾已经就这一击作过答”只在护盾被询问过的受击的击杀执行期间、且只对其受害者成立：之前不成立，之后不成立，对其他人不成立，
     * 在环境伤害或无视护盾的受击的击杀中也不成立。由其他代码稍后发起的击杀会让它保持打开直到那段代码结束，届时若击杀已被取消则
     * 进行回滚。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theScopeIsOpenExactlyAroundTheKillOfAHitTheShieldsAnswered(TestContext context) {
        Round round = new Round(context, "scope");
        try {
            ServerPlayerEntity victim = round.victim;
            ServerPlayerEntity attacker = round.attacker;
            DamageSources sources = round.world.getDamageSources();
            DamageSource source = sources.playerAttack(attacker);
            round.begin(true, WatheRoles.KILLER, WatheRoles.CIVILIAN);
            BodyHealthComponent attackerBody = BodyHealthComponent.KEY.get(attacker);
            List<String> seen = new ArrayList<>();

            BodyHit lethal = BodyHit.of(victim, source, attacker, GameConstants.DeathReasons.KNIFE)
                    .on(HEAD, 4.0F).build();
            check(!AttackScope.answered(victim, AttackScope.Stage.SHIELDS), "no kill runs yet");
            AttackOutcome outcome = BodyDamageService.land(lethal, () -> {
                seen.add("kill");
                check(AttackScope.answered(victim, AttackScope.Stage.SHIELDS) && AttackScope.answeredAttack(victim) == lethal,
                        "inside the kill the shields have answered this hit");
                check(!AttackScope.answered(attacker, AttackScope.Stage.SHIELDS) && AttackScope.answeredAttack(attacker) == null,
                        "nobody else's shields have answered anything");
                // A hit landed inside the kill, on somebody else, has a scope of its own.
                // 击杀过程中落在另一人身上的受击有自己的作用域。
                BodyHit nested = BodyHit.of(attacker, sources.playerAttack(victim), victim,
                        GameConstants.DeathReasons.KNIFE).on(HEAD, 4.0F).build();
                AttackOutcome inner = BodyDamageService.land(nested, () -> {
                    seen.add("nested kill");
                    check(AttackScope.answeredAttack(attacker) == nested && AttackScope.answeredAttack(victim) == lethal,
                            "both kills are running");
                });
                check(inner == AttackOutcome.KILL_TAKEN_BACK && !AttackScope.answered(attacker, AttackScope.Stage.SHIELDS)
                        && AttackScope.answered(victim, AttackScope.Stage.SHIELDS), "the nested scope closed, the outer one is open");
            });
            check(outcome == AttackOutcome.KILL_TAKEN_BACK && seen.equals(List.of("kill", "nested kill")),
                    "both kills ran: " + seen);
            check(!AttackScope.answered(victim, AttackScope.Stage.SHIELDS) && !AttackScope.answered(attacker, AttackScope.Stage.SHIELDS),
                    "after the kill the scope is closed");
            checkPool(round.body, "the victim after the kill that was taken back", 35, 85, 70, 60, 60, 65, 65, 20, 20);
            check(attackerBody.totalHealth() == BodyHealthRules.TOTAL_MAX,
                    "the attacker after the nested kill that was taken back");

            // The shields were never asked about these two. / 这两种受击从未询问过护盾。
            BodyHit anvil = BodyHit.of(victim, sources.generic(), null, GameConstants.DeathReasons.VANILLA_DEATH)
                    .on(HEAD, 4.0F).withoutWeapon().build();
            outcome = BodyDamageService.land(anvil, () -> {
                seen.add("environment kill");
                check(!AttackScope.answered(victim, AttackScope.Stage.SHIELDS), "the kill of environment damage is outside the scope");
            });
            check(outcome == AttackOutcome.KILL_TAKEN_BACK, "the environment kill ran: " + outcome);
            BodyHit rope = BodyHit.of(victim, source, attacker, GameConstants.DeathReasons.KNIFE)
                    .on(HEAD, 4.0F).ignoringShields().build();
            outcome = BodyDamageService.land(rope, () -> {
                seen.add("rope kill");
                check(!AttackScope.answered(victim, AttackScope.Stage.SHIELDS), "the kill of a hit that ignores shields is outside it");
            });
            check(outcome == AttackOutcome.KILL_TAKEN_BACK && seen.size() == 4, "every kill ran: " + seen);

            // A kill somebody else makes later. / 由他人稍后发起的击杀。
            round.body.setHealth(BodyPart.LEFT_LEG, 40);
            BodyHit blast = BodyHit.of(victim, sources.explosion(null, null), attacker,
                    GameConstants.DeathReasons.GRENADE).onEachPart(amounts(4, 0, 0, 0, 0, 0, 0, 0, 0)).build();
            BodyDamageService.runWithDeferredKills(() -> {
                AttackOutcome deferred = BodyDamageService.land(blast, BodyDamageService.KILL_LATER);
                check(deferred == AttackOutcome.LETHAL, "the victim is the caller's to kill: " + deferred);
                check(AttackScope.answeredAttack(victim) == blast && round.body.isLethal(),
                        "until the loop is done the hit stays open and the pool lethal");
            });
            check(!AttackScope.answered(victim, AttackScope.Stage.SHIELDS), "the loop is done: the scope is closed");
            checkPool(round.body, "a later kill that never came", 35, 85, 70, 60, 60, 40, 65, 20, 20);

            BodyDamageService.runWithDeferredKills(() -> {
                check(BodyDamageService.land(blast, BodyDamageService.KILL_LATER) == AttackOutcome.LETHAL,
                        "the victim is the caller's to kill again");
                GameFunctions.killPlayer(victim, true, attacker, GameConstants.DeathReasons.GRENADE);
            });
            check(round.game.isPlayerDead(victim.getUuid()) && !AttackScope.answered(victim, AttackScope.Stage.SHIELDS),
                    "the later kill was committed");
            checkPool(round.body, "the pool after the committed later kill", 35, 85, 70, 60, 60, 65, 65, 20, 20);

            round.revive(victim);
            round.body.setHealth(BodyPart.LEFT_LEG, 40);
            outcome = BodyDamageService.land(blast, BodyDamageService.KILL_LATER);
            check(outcome == AttackOutcome.KILL_TAKEN_BACK && !AttackScope.answered(victim, AttackScope.Stage.SHIELDS),
                    "outside any loop a later kill is settled at once: " + outcome);
            checkPool(round.body, "a later kill outside any loop", 35, 85, 70, 60, 60, 40, 65, 20, 20);
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * The generic gate: a victim in spectator mode is not there to be hit, even while Wathe counts it as playing
     * and alive (which is all {@code applies} asks). No rule is asked and nothing lands. What vanilla lets hurt a
     * spectator ({@code /kill}, the void) still lands.
     * 通用关卡：处于旁观模式的受害者并不在场，即便 Wathe 仍认定其在局中存活（{@code applies} 只问这一点）。不询问任何规则，也没有
     * 任何东西落下。原版允许伤及旁观者的来源（{@code /kill}、虚空）仍会落下。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aSpectatorTakesNoBodyDamage(TestContext context) {
        Round round = new Round(context, "spectator");
        try {
            ServerPlayerEntity victim = round.victim;
            ServerPlayerEntity attacker = round.attacker;
            DamageSources sources = round.world.getDamageSources();
            round.begin(true, WatheRoles.KILLER, WatheRoles.CIVILIAN);
            Script script = round.script(victim);
            script.layers = 1;

            victim.changeGameMode(GameMode.SPECTATOR);
            check(victim.isSpectator() && BodyDamageService.applies(victim),
                    "a spectator Wathe counts as alive is covered by the pool");
            int[] shown = new int[1];
            AttackOutcome outcome = BodyDamageService.land(stab(victim, attacker).onLanding(() -> shown[0]++).build());
            check(outcome == AttackOutcome.VOIDED && shown[0] == 0, "a stab at a spectator does nothing: " + outcome);
            outcome = BodyDamageService.damageEachPartThroughArmor(victim, amounts(9, 9, 0, 0, 0, 0, 0, 0, 0),
                    sources.explosion(null, null), attacker, GameConstants.DeathReasons.GRENADE, () -> {
                        throw new GameTestException("a spectator is not killed by a blast");
                    });
            check(outcome == AttackOutcome.VOIDED, "a blast on a spectator does nothing: " + outcome);
            checkPool(round.body, "a spectator's pool", 35, 85, 70, 60, 60, 65, 65, 20, 20);
            check(script.layers == 1 && script.immunityAsked.isEmpty() && script.shieldAsked.isEmpty(),
                    "no rule is asked about a hit on a spectator");

            outcome = BodyDamageService.land(BodyHit.of(victim, sources.genericKill(), null,
                    GameConstants.DeathReasons.VANILLA_DEATH).on(LEGS, 2.0F).withoutWeapon().build(), () -> { });
            check(outcome == AttackOutcome.WOUNDED, "what vanilla lets hurt a spectator lands: " + outcome);
            checkPool(round.body, "a spectator's pool after 2 points of /kill damage",
                    35, 85, 70, 60, 60, 55, 55, 20, 20);

            victim.changeGameMode(GameMode.SURVIVAL);
            round.body.restoreAll();
            outcome = BodyDamageService.land(stab(victim, attacker).build());
            check(outcome == AttackOutcome.ABSORBED && script.layers == 0, "back in survival the stab is a hit again: "
                    + outcome);
        } finally {
            round.restore();
        }
        context.complete();
    }

    // ---- Test rules / 测试规则 ----

    /** What the registered test rules answer for one victim, and what they were asked. / 已注册的测试规则对某名受害者的答复及其被询问的记录。 */
    private static final class Script {
        Function<BodyHit, ProtectionAnswer> immunity = hit -> ProtectionAnswer.pass();
        /** Asked when {@link #layers} is 0; a positive count absorbs first. / {@link #layers} 为 0 时询问；层数为正时先吸收。 */
        Function<BodyHit, ProtectionAnswer> shield = hit -> ProtectionAnswer.pass();
        int layers;
        final List<BodyHit> immunityAsked = new ArrayList<>();
        final List<BodyHit> shieldAsked = new ArrayList<>();
    }

    /**
     * Registers the two test rules once, through the public API. They pass for every victim without a script.
     * 通过公开接口把两条测试规则注册一次。对没有脚本的受害者它们一律放行。
     */
    /** The scripted test rules' ids (test-only protections, asked only for a scripted victim). / 脚本化测试规则的 id。 */
    static final net.minecraft.util.Identifier SCRIPTED_IMMUNITY =
            net.minecraft.util.Identifier.of("sparkdlc_gametest", "scripted_immunity");
    static final net.minecraft.util.Identifier SCRIPTED_SHIELD =
            net.minecraft.util.Identifier.of("sparkdlc_gametest", "scripted_shield");

    private static synchronized void registerTestRules() {
        if (registered) {
            return;
        }
        registered = true;
        Protections.registerImmunity(SCRIPTED_IMMUNITY, attack -> {
            Script script = SCRIPTS.get(attack.victim().getUuid());
            if (script == null || !(attack instanceof BodyHit hit)) {
                return ProtectionAnswer.pass();
            }
            script.immunityAsked.add(hit);
            return script.immunity.apply(hit);
        });
        Protections.registerShield(SCRIPTED_SHIELD, attack -> {
            Script script = SCRIPTS.get(attack.victim().getUuid());
            if (script == null || !(attack instanceof BodyHit hit)) {
                return ProtectionAnswer.pass();
            }
            script.shieldAsked.add(hit);
            if (script.layers > 0) {
                script.layers--;
                return ProtectionAnswer.absorbed();
            }
            return script.shield.apply(hit);
        });
    }

    private static ProtectionRule rule(List<String> asked, String name, ProtectionAnswer answer) {
        return hit -> {
            asked.add(name);
            return answer;
        };
    }

    /** A knife stab at the chest, as the blade lands it. / 刺向胸部的一刀，与刀刃落下它的方式相同。 */
    private static BodyHit.Builder stab(ServerPlayerEntity victim, ServerPlayerEntity attacker) {
        return BodyHit.of(victim, victim.getServerWorld().getDamageSources().playerAttack(attacker), attacker,
                GameConstants.DeathReasons.KNIFE).on(CHEST, BladeRules.KNIFE_STAB_DAMAGE);
    }

    private static float[] amounts(float head, float chest, float abdomen, float leftArm, float rightArm,
                                   float leftLeg, float rightLeg, float leftFoot, float rightFoot) {
        return new float[] {head, chest, abdomen, leftArm, rightArm, leftLeg, rightLeg, leftFoot, rightFoot};
    }

    private static void checkDecision(ProtectionDecision decision, ProtectionDecision.Verdict verdict,
                                      int layersSpent, String what) {
        check(decision.verdict() == verdict && decision.layersSpent() == layersSpent, what + ": expected " + verdict
                + " with " + layersSpent + " layers spent but was " + decision.verdict() + " with "
                + decision.layersSpent());
    }

    private static void checkAmounts(BodyHit hit, String what, float... expected) {
        float total = 0.0F;
        for (BodyPart part : BodyPart.values()) {
            near(hit.amount(part), expected[part.ordinal()], what + ", the " + part.id());
            total += expected[part.ordinal()];
        }
        near(hit.amount(), total, what + ", in all");
    }

    private static void near(float actual, float expected, String what) {
        check(Math.abs(actual - expected) < 1.0e-4F, what + ": expected " + expected + " but was " + actual);
    }

    // ---- Harness (see KnifeBladeGameTest) / 测试支架（见 KnifeBladeGameTest） ----

    /**
     * A faked running round around a fresh attacker, who holds a Wathe knife in the selected hotbar slot, and a
     * fresh victim. Nothing global is touched before {@link #begin}; {@link #restore} puts back the round status, the
     * roles, profiles and deaths of both players, the psycho counter, the health-mode switch, the round clock, the
     * PvP switch and the bodies, takes the victim out of the world again and drops the scripts of both players.
     * 围绕一名新建攻击者（其选中的快捷栏格中持有 Wathe 小刀）与一名新建受害者伪造的进行中对局。在 {@link #begin} 之前不触碰任何
     * 全局状态；{@link #restore} 会恢复对局状态、两名玩家的身份、档案与死亡记录、狂暴计数、血量模式开关、对局时钟、PvP 开关与
     * 尸体，把受害者重新移出世界，并丢弃两名玩家的脚本。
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

        /** The script of {@code player}'s test rules, registered on first use. / {@code player} 的测试规则脚本，首次使用时注册规则。 */
        Script script(ServerPlayerEntity player) {
            registerTestRules();
            Script script = new Script();
            SCRIPTS.put(player.getUuid(), script);
            return script;
        }

        /** Puts the victim into the world, where Wathe's receiver finds it by its entity id. / 把受害者放入世界，使 Wathe 的接收器能按实体 id 找到它。 */
        void join(ServerPlayerEntity player) {
            check(world.spawnEntity(player) && world.getEntityById(player.getId()) == player,
                    "the victim is in the world");
            joined = true;
        }

        /** One press of the use key with the main-hand knife, as the server handles it. / 服务端处理的一次主手小刀使用键。 */
        void use() {
            attacker.interactionManager.interactItem(attacker, world, attacker.getMainHandStack(), Hand.MAIN_HAND);
        }

        /** Raises the knife and holds it for its windup: the stance starts. / 举起小刀并按住到前摇：架势开始。 */
        void sharpen() {
            use();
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
                SCRIPTS.remove(player.getUuid());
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
        UUID uuid = UUID.nameUUIDFromBytes(("sparkdlc-gametest-body-hit-" + name).getBytes(StandardCharsets.UTF_8));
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

    private static int[] values(BodyHealthComponent body) {
        int[] values = new int[BodyPart.values().length];
        for (BodyPart part : BodyPart.values()) {
            values[part.ordinal()] = body.health(part);
        }
        return values;
    }

    private static void checkPool(BodyHealthComponent body, String what, int... expected) {
        int[] actual = values(body);
        check(Arrays.equals(actual, expected), what + ": expected " + Arrays.toString(expected) + " but was "
                + Arrays.toString(actual));
    }

    private static void check(boolean condition, String what) {
        if (!condition) {
            throw new GameTestException(what);
        }
    }
}
