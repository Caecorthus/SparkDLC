package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.attack.api.AttackOutcome;
import dev.caecorthus.sparkdlc.attack.api.AttackRepeat;
import dev.caecorthus.sparkdlc.attack.api.ProtectionAnswer;
import dev.caecorthus.sparkdlc.attack.api.Protections;
import dev.caecorthus.sparkdlc.health.BodyDamageService;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.health.condition.BodyConditions;
import dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.Entity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.damage.DamageTypes;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.PacketCallbacks;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.SyncedClientOptions;
import net.minecraft.network.packet.s2c.play.DamageTiltS2CPacket;
import net.minecraft.network.packet.s2c.play.EntityDamageS2CPacket;
import net.minecraft.network.packet.s2c.play.PlaySoundS2CPacket;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.server.network.ConnectedClientData;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The vanilla hurt of a hit on the body-health pool (the hit's default, {@link BodyHit.Builder#withoutHurtShown}, owner
 * 2026-12-03), checked
 * on the packets the server actually sends: the hurt packet to the victim, the camera tilt towards where the hit came
 * from (its origin, otherwise its source's position) and only for a source vanilla knocks back with, the hurt sound for
 * every other player around and never for the victim; a condition's damage (a broken leg's strain, a bleed tick) shows
 * it without a tilt and only when it takes something from the pool; one hurt per victim per server tick, shown again in
 * a later tick; nothing for a hit an immunity voids or a shield absorbs, nor for a hit built without it; the
 * plain body damage ({@link BodyDamageService#damage}) shows it; the repeat of a blow vanilla's shield blocked
 * ({@link BodyDamageService#landAfterVanillaBlock}) shows the packet and the tilt but no second sound.
 *
 * <p>The harness is that of {@code BodyHitGameTest}: real server players in a faked running round with health mode
 * on, one server task per test (the last test runs a second one a tick later, after putting everything back), and a
 * {@code finally} that puts every global back. Each player's handler sends nothing and keeps every packet it is asked
 * to send. A victim the hurt packet must reach is put into the world, where its entity tracker is; the victim and a
 * bystander standing a few blocks away are put into the server's player list, which the hurt sound goes through. The
 * immunity and the shield of {@link #aVoidedOrAbsorbedHitShowsNothing} and the repeat of
 * {@link #aRepeatAfterAVanillaBlockShowsThePacketAndTheTiltButNoSecondSound} are registered once through the public API
 * and answer "pass" (or "no") for every victim no running test has scripted, as in {@code BodyHitGameTest}.</p>
 *
 * 部位血量池上一次受击的原版受击表现（受击的默认表现，{@link BodyHit.Builder#withoutHurtShown}，所有者 2026-12-03），以服务端实际发出的数据包检验：
 * 发给受害者的受击数据包；朝这一击来处（其来源位置，否则其伤害来源的位置）的镜头倾斜，且只针对原版会造成击退的来源；发给周围
 * 其他每名玩家、但绝不发给受害者的受击音。伤病状态的伤害（骨折腿的劳损、出血跳伤）表现受击但不倾斜镜头，且只在从血量池中扣掉了
 * 东西时才表现；每名受害者每个服务器刻只表现一次受击，之后的刻会再次表现；被免疫判为无效或被护盾吸收的受击、以及构造时声明不表现
 * 的受击，什么都不表现；普通的部位伤害（{@link BodyDamageService#damage}）表现受击；原版盾牌挡下的一击的重复
 * （{@link BodyDamageService#landAfterVanillaBlock}）表现数据包与倾斜，但不再播第二次受击音。
 *
 * <p>测试支架沿用 {@code BodyHitGameTest}：在开启血量模式的伪造进行中对局里使用真实的服务端玩家，每个测试一个服务器任务（最后
 * 一个测试在恢复一切之后，于下一刻再运行一个任务），并在 {@code finally} 中把所有全局状态恢复原状。每名玩家的处理器不发送任何
 * 数据，但记下被要求发送的每个数据包。受击数据包必须送达的受害者被放入世界，其实体追踪器在那里；受害者与站在几格之外的旁观者被
 * 加入服务器的玩家列表，受击音经由该列表发出。{@link #aVoidedOrAbsorbedHitShowsNothing} 所用的免疫与护盾，以及
 * {@link #aRepeatAfterAVanillaBlockShowsThePacketAndTheTiltButNoSecondSound} 所用的重复规则通过公开接口注册一次，与
 * {@code BodyHitGameTest} 一样，对没有被正在运行的测试编排的受害者一律回答“与我无关”（或“不重复”）。</p>
 */
public final class BodyHurtGameTest implements FabricGameTest {
    /** Every player faces west (-X), so the tilt's "minus the yaw" counts. / 所有玩家面朝西（-X），使倾斜公式中的“减去偏航角”起作用。 */
    private static final float YAW = 90.0F;
    /** Vanilla's degrees per radian in {@code tiltScreen}. / 原版 {@code tiltScreen} 中每弧度的度数。 */
    private static final double DEGREES = 57.2957763671875;
    private static final Set<BodyPart> CHEST = EnumSet.of(BodyPart.CHEST);
    /** Any seed: the victim's random is set to it to see whether the hurt draws from it. / 任意种子：把受害者的随机数设为它，以观察受击表现是否从中取数。 */
    private static final long OWN_SEED = 20261203L;

    // Inside the 8-block empty structure; all within the 16 blocks the hurt sound carries.
    // 位于 8 格的空结构之内；彼此都在受击音传播的 16 格之内。
    private static final BlockPos VICTIM_AT = new BlockPos(2, 2, 1);
    private static final BlockPos SECOND_VICTIM_AT = new BlockPos(2, 2, 3);
    private static final BlockPos ATTACKER_AT = new BlockPos(5, 2, 2);
    /** Level with the victim, facing it: a vanilla blow's look strikes it. / 与受害者平齐并面朝它：原版打击的视线会击中它。 */
    private static final BlockPos STRIKER_AT = new BlockPos(5, 2, 1);
    private static final BlockPos BYSTANDER_AT = new BlockPos(5, 2, 5);

    /** What the registered test immunity answers, per victim; no entry is "pass". / 已注册的测试免疫按受害者给出的答复；没有条目即“与我无关”。 */
    private static final Map<UUID, ProtectionAnswer> IMMUNITY = new ConcurrentHashMap<>();
    /** What the registered test shield answers, per victim; no entry is "pass". / 已注册的测试护盾按受害者给出的答复；没有条目即“与我无关”。 */
    private static final Map<UUID, ProtectionAnswer> SHIELD = new ConcurrentHashMap<>();
    /** The victims the registered test repeat lands again; anyone else is "no". / 已注册的测试重复规则让其再落一次的受害者；其余一律“不重复”。 */
    private static final Set<UUID> REPEATED = ConcurrentHashMap.newKeySet();
    private static final Identifier TEST_IMMUNITY = Identifier.of("sparkdlc_gametest", "body_hurt_immunity");
    private static final Identifier TEST_SHIELD = Identifier.of("sparkdlc_gametest", "body_hurt_shield");
    private static final Identifier TEST_REPEAT = Identifier.of("sparkdlc_gametest", "body_hurt_repeat");
    private static boolean registered;

    /**
     * A weapon's hit that shows the hurt: the victim is sent one hurt packet for itself, with the generic source as
     * every weapon's hurt packet had before, and one tilt towards the hit's origin by vanilla's formula; every other
     * player around hears the player hurt sound at the victim, the victim does not; none of it draws from the
     * victim's own random. Without an origin the tilt points at the source's position (the attacker).
     * 表现受击的武器受击：受害者收到一个关于自己的受击数据包，与以前各武器的受击数据包一样使用通用伤害来源，并按原版公式收到一个
     * 朝向这一击来处的倾斜；周围其他每名玩家在受害者处听到玩家受击音，受害者自己则听不到；这些都不从受害者自己的随机数中取数。
     * 没有来处时，倾斜朝向伤害来源的位置（攻击者）。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aWeaponHitShowsTheHurtTheTiltTowardsItsOriginAndTheSoundToOthers(TestContext context) {
        Round round = new Round(context);
        ServerPlayerEntity attacker = newPlayer(context, "weapon_attacker", ATTACKER_AT);
        ServerPlayerEntity victim = newPlayer(context, "weapon_victim", VICTIM_AT);
        ServerPlayerEntity sourced = newPlayer(context, "weapon_sourced", SECOND_VICTIM_AT);
        ServerPlayerEntity bystander = newPlayer(context, "weapon_ear", BYSTANDER_AT);
        try {
            round.play(attacker, WatheRoles.KILLER);
            round.play(victim, WatheRoles.CIVILIAN);
            round.play(sourced, WatheRoles.CIVILIAN);
            round.join(victim, sourced);
            round.list(victim, sourced, bystander);
            round.begin();

            // East of the victim and a little south, so neither the sign nor the order of atan2 can hide.
            // 位于受害者以东略偏南，使 atan2 的符号与参数顺序都无处隐藏。
            Vec3d origin = victim.getPos().add(3.0, 1.5, 1.0);
            BodyHealthComponent body = BodyHealthComponent.KEY.get(victim);
            // The victim's own random is what protections roll with (the Rys-T): the hurt must not draw from it.
            // 受害者自己的随机数是保护据以掷骰的（Rys-T）：受击表现不得从中取数。
            victim.getRandom().setSeed(OWN_SEED);
            float firstOwnDraw = victim.getRandom().nextFloat();
            victim.getRandom().setSeed(OWN_SEED);
            AttackOutcome outcome = BodyDamageService.land(hit(victim, attacker).from(origin).build());
            check(outcome == AttackOutcome.WOUNDED, "the hit lands: " + outcome);
            check(body.health(BodyPart.CHEST) < body.maxHealth(BodyPart.CHEST), "the chest took the hit");
            check(victim.getRandom().nextFloat() == firstOwnDraw, "the hurt drew nothing from the victim's own random");

            List<EntityDamageS2CPacket> hurt = hurtPackets(victim, victim);
            check(hurt.size() == 1, "the victim is sent one hurt packet for itself: " + hurt.size());
            check(hurt.get(0).sourceType().matchesKey(DamageTypes.GENERIC),
                    "the hurt packet carries the generic source: " + hurt.get(0).sourceType());
            checkTilt(victim, origin, "the tilt towards the origin");
            checkHeard(bystander, victim, 1, "the bystander");
            check(hurtSounds(victim).isEmpty(), "the victim is not sent the hurt sound by the server");
            // The other victim is one of the players around. / 另一名受害者也是周围的玩家之一。
            checkHeard(sourced, victim, 1, "the second victim, standing by");
            check(sent(bystander, DamageTiltS2CPacket.class).isEmpty()
                    && sent(sourced, DamageTiltS2CPacket.class).isEmpty(), "the tilt is the victim's alone");

            // No origin: the tilt points at where the source is, the attacker's feet.
            // 没有来处：倾斜朝向伤害来源所在之处，即攻击者的脚下。
            round.forget();
            outcome = BodyDamageService.land(hit(sourced, attacker).build());
            check(outcome == AttackOutcome.WOUNDED, "the second hit lands: " + outcome);
            check(hurtPackets(sourced, sourced).size() == 1, "the second victim is sent one hurt packet");
            checkTilt(sourced, attacker.getPos(), "the tilt towards the attacker");
            checkHeard(bystander, sourced, 1, "the bystander, after the second hit");
            checkHeard(victim, sourced, 1, "the first victim, standing by");
            check(hurtSounds(sourced).isEmpty(), "the second victim is not sent its own hurt sound");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * A condition's damage shows the hurt as vanilla's generic damage does, with no tilt: a broken leg's strain on a
     * whole leg. A strain on a leg already at 0 takes nothing and shows nothing; it is the victim's first damage in
     * the tick, so no one-per-tick rule keeps it quiet, and the same victim's next condition damage, a tick of a leg
     * at 0 and a whole one, takes something and shows.
     * 伤病状态的伤害与原版的 generic 伤害一样表现受击、不倾斜镜头：骨折的腿对一条完好的腿造成的劳损。对已为 0 的腿造成的劳损
     * 什么都没扣掉，也什么都不表现；这是该受害者在本刻受到的第一次伤害，因此并不是每刻一次的规则让它沉默，而同一受害者接下来的
     * 伤病状态伤害（同时落在一条为 0 的腿与一条完好的腿上的一跳）扣掉了东西，于是表现受击。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aConditionShowsTheHurtWithoutATiltAndOnlyWhenItTakesSomething(TestContext context) {
        Round round = new Round(context);
        ServerPlayerEntity whole = newPlayer(context, "strain_whole", VICTIM_AT);
        ServerPlayerEntity broken = newPlayer(context, "strain_broken", SECOND_VICTIM_AT);
        ServerPlayerEntity bystander = newPlayer(context, "strain_ear", BYSTANDER_AT);
        try {
            round.play(whole, WatheRoles.CIVILIAN);
            round.play(broken, WatheRoles.CIVILIAN);
            round.join(whole, broken);
            round.list(whole, broken, bystander);
            round.begin();
            check(round.world.getDamageSources().generic().isIn(DamageTypeTags.NO_KNOCKBACK),
                    "vanilla knocks back with no generic damage");

            BodyHealthComponent body = BodyHealthComponent.KEY.get(whole);
            int leg = body.health(BodyPart.LEFT_LEG);
            AttackOutcome outcome = BodyConditions.strain(whole, BodyPart.LEFT_LEG, 2);
            check(outcome == AttackOutcome.WOUNDED && body.health(BodyPart.LEFT_LEG) == leg - 2,
                    "the strain lands on the whole leg: " + outcome + ", " + body.health(BodyPart.LEFT_LEG));
            check(hurtPackets(whole, whole).size() == 1, "the strained victim is sent one hurt packet");
            check(sent(whole, DamageTiltS2CPacket.class).isEmpty() && whole.getDamageTiltYaw() == 0.0F,
                    "a condition tilts nothing: " + whole.getDamageTiltYaw());
            checkHeard(bystander, whole, 1, "the bystander, after the strain");
            check(hurtSounds(whole).isEmpty(), "the strained victim is not sent its own hurt sound");

            BodyHealthComponent brokenBody = BodyHealthComponent.KEY.get(broken);
            brokenBody.setHealth(BodyPart.LEFT_LEG, 0);
            int rightLeg = brokenBody.health(BodyPart.RIGHT_LEG);
            round.forget();
            outcome = BodyConditions.strain(broken, BodyPart.LEFT_LEG, 2);
            check(brokenBody.health(BodyPart.LEFT_LEG) == 0, "a leg at 0 stays at 0: " + outcome);
            check(hurtPackets(broken, broken).isEmpty(), "a strain that takes nothing sends no hurt packet");
            check(hurtSounds(bystander).isEmpty(), "a strain that takes nothing is not heard");

            int[] points = new int[BodyPart.values().length];
            points[BodyPart.LEFT_LEG.ordinal()] = 2;
            points[BodyPart.RIGHT_LEG.ordinal()] = 2;
            outcome = BodyDamageService.damageByCondition(broken, points, null, GameConstants.DeathReasons.GENERIC);
            check(outcome == AttackOutcome.WOUNDED && brokenBody.health(BodyPart.RIGHT_LEG) == rightLeg - 2,
                    "the tick lands on the whole leg: " + outcome + ", " + brokenBody.health(BodyPart.RIGHT_LEG));
            check(hurtPackets(broken, broken).size() == 1, "a tick that takes something from one part shows the hurt");
            check(sent(broken, DamageTiltS2CPacket.class).isEmpty(), "and tilts nothing");
            checkHeard(bystander, broken, 1, "the bystander, after the tick");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * Hits that land on one victim in one server tick show one hurt, whatever their kind (two weapon hits and a
     * strain): one hurt packet, one tilt, one sound; every hit still lands. The rule is per victim: another victim hit
     * in the same tick shows its own hurt.
     * 同一服务器刻内落在同一受害者身上的受击只表现一次受击，无论其种类（两次武器受击与一次劳损）：一个受击数据包、一次倾斜、一声
     * 受击音；每一击照样落下。该规则按受害者计：同一刻内被击中的另一名受害者表现它自己的受击。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void hitsInOneTickShowOneHurtPerVictim(TestContext context) {
        Round round = new Round(context);
        ServerPlayerEntity attacker = newPlayer(context, "tick_attacker", ATTACKER_AT);
        ServerPlayerEntity victim = newPlayer(context, "tick_victim", VICTIM_AT);
        ServerPlayerEntity other = newPlayer(context, "tick_other", SECOND_VICTIM_AT);
        ServerPlayerEntity bystander = newPlayer(context, "tick_ear", BYSTANDER_AT);
        try {
            round.play(attacker, WatheRoles.KILLER);
            round.play(victim, WatheRoles.CIVILIAN);
            round.play(other, WatheRoles.CIVILIAN);
            round.join(victim, other);
            round.list(victim, other, bystander);
            round.begin();

            BodyHealthComponent body = BodyHealthComponent.KEY.get(victim);
            int chest = body.health(BodyPart.CHEST);
            int leg = body.health(BodyPart.LEFT_LEG);
            Vec3d origin = attacker.getEyePos();
            check(BodyDamageService.land(hit(victim, attacker).from(origin).build())
                    == AttackOutcome.WOUNDED, "the first hit lands");
            int afterFirst = body.health(BodyPart.CHEST);
            check(BodyDamageService.land(hit(victim, attacker).from(origin).build())
                    == AttackOutcome.WOUNDED, "the second hit lands");
            check(BodyConditions.strain(victim, BodyPart.LEFT_LEG, 2) == AttackOutcome.WOUNDED, "the strain lands");
            check(afterFirst < chest && body.health(BodyPart.CHEST) < afterFirst
                    && body.health(BodyPart.LEFT_LEG) == leg - 2, "every hit was written to the pool");
            check(hurtPackets(victim, victim).size() == 1,
                    "one hurt packet in the tick: " + hurtPackets(victim, victim).size());
            check(sent(victim, DamageTiltS2CPacket.class).size() == 1,
                    "one tilt in the tick: " + sent(victim, DamageTiltS2CPacket.class).size());
            checkHeard(bystander, victim, 1, "the bystander, after three hits on one victim");

            check(BodyDamageService.land(hit(other, attacker).from(origin).build())
                    == AttackOutcome.WOUNDED, "the other victim's hit lands");
            check(hurtPackets(other, other).size() == 1, "the other victim shows its own hurt in the same tick");
            checkHeard(bystander, other, 2, "the bystander, after the other victim's hit");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * The one-per-tick rule ends with the tick: the victim whose second hit was quiet shows the next tick's hit. The
     * victim stays out of the world here (the faked round is put back while the test waits a tick, and the world must
     * not tick a test player), so what is checked is what reaches its handler directly, the tilt, and the sound.
     * 每刻一次的规则随刻结束：第二击没有表现的受害者会表现下一刻的受击。这里受害者始终不进入世界（测试等待一刻期间伪造的对局已被
     * 恢复，世界也不应运转测试玩家），因此检验的是直接送达其处理器的倾斜，以及受击音。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theSameVictimShowsTheHurtAgainInALaterTick(TestContext context) {
        ServerPlayerEntity attacker = newPlayer(context, "later_attacker", ATTACKER_AT);
        ServerPlayerEntity victim = newPlayer(context, "later_victim", VICTIM_AT);
        ServerPlayerEntity bystander = newPlayer(context, "later_ear", BYSTANDER_AT);
        int firstTick = context.getWorld().getServer().getTicks();
        Round first = new Round(context);
        try {
            first.play(attacker, WatheRoles.KILLER);
            first.play(victim, WatheRoles.CIVILIAN);
            first.list(victim, bystander);
            first.begin();
            BodyDamageService.land(hit(victim, attacker).build());
            BodyDamageService.land(hit(victim, attacker).build());
            check(sent(victim, DamageTiltS2CPacket.class).size() == 1, "one tilt in the first tick");
            checkHeard(bystander, victim, 1, "the bystander, in the first tick");
        } finally {
            first.restore();
        }
        context.waitAndRun(1, () -> {
            check(context.getWorld().getServer().getTicks() > firstTick, "a later server tick");
            Round later = new Round(context);
            try {
                later.play(attacker, WatheRoles.KILLER);
                later.play(victim, WatheRoles.CIVILIAN);
                later.list(victim, bystander);
                later.begin();
                check(BodyDamageService.land(hit(victim, attacker).build()) == AttackOutcome.WOUNDED,
                        "the later hit lands");
                check(sent(victim, DamageTiltS2CPacket.class).size() == 1, "the later hit tilts again");
                checkHeard(bystander, victim, 1, "the bystander, in the later tick");
            } finally {
                later.restore();
            }
            context.complete();
        });
    }

    /**
     * A hit an immunity voids or a shield absorbs never lands, so it shows nothing: no hurt packet, no tilt, no
     * sound, the pool whole. It does not use up the victim's hurt of the tick either: the next hit, which lands,
     * shows it.
     * 被免疫判为无效或被护盾吸收的受击从未落下，因此什么都不表现：没有受击数据包、没有倾斜、没有受击音，血量池完好。它也不会用掉
     * 受害者本刻的那一次受击表现：随后落下的一击照常表现。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aVoidedOrAbsorbedHitShowsNothing(TestContext context) {
        Round round = new Round(context);
        ServerPlayerEntity attacker = newPlayer(context, "stopped_attacker", ATTACKER_AT);
        ServerPlayerEntity victim = newPlayer(context, "stopped_victim", VICTIM_AT);
        ServerPlayerEntity bystander = newPlayer(context, "stopped_ear", BYSTANDER_AT);
        registerTestRules();
        try {
            round.play(attacker, WatheRoles.KILLER);
            round.play(victim, WatheRoles.CIVILIAN);
            round.join(victim);
            round.list(victim, bystander);
            round.begin();
            BodyHealthComponent body = BodyHealthComponent.KEY.get(victim);
            int chest = body.health(BodyPart.CHEST);

            IMMUNITY.put(victim.getUuid(), ProtectionAnswer.voided());
            AttackOutcome outcome = BodyDamageService.land(hit(victim, attacker).build());
            check(outcome == AttackOutcome.VOIDED, "the immunity voids the hit: " + outcome);
            checkNothingShown(victim, bystander, "a voided hit");
            IMMUNITY.remove(victim.getUuid());

            SHIELD.put(victim.getUuid(), ProtectionAnswer.absorbed());
            outcome = BodyDamageService.land(hit(victim, attacker).build());
            check(outcome == AttackOutcome.ABSORBED, "the shield absorbs the hit: " + outcome);
            checkNothingShown(victim, bystander, "an absorbed hit");
            SHIELD.remove(victim.getUuid());
            check(body.health(BodyPart.CHEST) == chest, "the pool is whole: " + body.health(BodyPart.CHEST));

            outcome = BodyDamageService.land(hit(victim, attacker).build());
            check(outcome == AttackOutcome.WOUNDED, "the unstopped hit lands: " + outcome);
            check(hurtPackets(victim, victim).size() == 1 && sent(victim, DamageTiltS2CPacket.class).size() == 1,
                    "the hit that lands shows the hurt");
            checkHeard(bystander, victim, 1, "the bystander, after the hit that lands");
        } finally {
            IMMUNITY.remove(victim.getUuid());
            SHIELD.remove(victim.getUuid());
            round.restore();
        }
        context.complete();
    }

    /**
     * A hit built {@link BodyHit.Builder#withoutHurtShown()} lands and shows nothing: the callers whose hit comes
     * through vanilla's {@code damage}, or that show their own (the rope), rely on it. The same hit with the default,
     * right after, shows it, so the quiet one did not use up the tick either.
     * 以 {@link BodyHit.Builder#withoutHurtShown()} 构造的受击照样落下，但什么都不表现：受击经由原版 {@code damage} 而来、
     * 或自行表现的调用方（绳索）依赖这一点。随后采用默认表现的同一受击会表现它，因此那次安静的受击也没有用掉本刻的表现。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aHitWithoutHurtShownShowsNothing(TestContext context) {
        Round round = new Round(context);
        ServerPlayerEntity attacker = newPlayer(context, "quiet_attacker", ATTACKER_AT);
        ServerPlayerEntity victim = newPlayer(context, "quiet_victim", VICTIM_AT);
        ServerPlayerEntity bystander = newPlayer(context, "quiet_ear", BYSTANDER_AT);
        try {
            round.play(attacker, WatheRoles.KILLER);
            round.play(victim, WatheRoles.CIVILIAN);
            round.join(victim);
            round.list(victim, bystander);
            round.begin();
            BodyHealthComponent body = BodyHealthComponent.KEY.get(victim);
            int chest = body.health(BodyPart.CHEST);
            Vec3d origin = attacker.getEyePos();

            AttackOutcome outcome = BodyDamageService.land(hit(victim, attacker).from(origin).withoutHurtShown().build());
            check(outcome == AttackOutcome.WOUNDED && body.health(BodyPart.CHEST) < chest,
                    "the quiet hit lands: " + outcome + ", " + body.health(BodyPart.CHEST));
            checkNothingShown(victim, bystander, "a hit built without the hurt");

            outcome = BodyDamageService.land(hit(victim, attacker).from(origin).build());
            check(outcome == AttackOutcome.WOUNDED, "the showing hit lands: " + outcome);
            check(hurtPackets(victim, victim).size() == 1, "the showing hit sends the hurt packet");
            checkTilt(victim, origin, "the showing hit's tilt");
            checkHeard(bystander, victim, 1, "the bystander, after the showing hit");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * The plain body damage ({@link BodyDamageService#damage}: points, no armour, the generic source) shows the hurt
     * when it lands: the hurt packet and the sound for the players around, and no tilt, as vanilla's generic damage.
     * 普通的部位伤害（{@link BodyDamageService#damage}：点数、不计护甲、通用伤害来源）落下时表现受击：受击数据包与给周围玩家的
     * 受击音，且与原版的 generic 伤害一样不倾斜镜头。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void plainBodyDamageShowsTheHurtWithoutATilt(TestContext context) {
        Round round = new Round(context);
        ServerPlayerEntity attacker = newPlayer(context, "plain_attacker", ATTACKER_AT);
        ServerPlayerEntity victim = newPlayer(context, "plain_victim", VICTIM_AT);
        ServerPlayerEntity bystander = newPlayer(context, "plain_ear", BYSTANDER_AT);
        try {
            round.play(attacker, WatheRoles.KILLER);
            round.play(victim, WatheRoles.CIVILIAN);
            round.join(victim);
            round.list(victim, bystander);
            round.begin();
            BodyHealthComponent body = BodyHealthComponent.KEY.get(victim);
            int chest = body.health(BodyPart.CHEST);

            AttackOutcome outcome = BodyDamageService.damage(victim, CHEST, 10, attacker,
                    GameConstants.DeathReasons.GENERIC);
            check(outcome == AttackOutcome.WOUNDED && body.health(BodyPart.CHEST) == chest - 10,
                    "10 points land on the chest: " + outcome + ", " + body.health(BodyPart.CHEST));
            check(hurtPackets(victim, victim).size() == 1, "the victim is sent one hurt packet");
            check(sent(victim, DamageTiltS2CPacket.class).isEmpty() && victim.getDamageTiltYaw() == 0.0F,
                    "a generic hit tilts nothing: " + victim.getDamageTiltYaw());
            checkHeard(bystander, victim, 1, "the bystander");
            check(hurtSounds(victim).isEmpty(), "the victim is not sent its own hurt sound");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * A blow vanilla's raised shield stopped ({@link BodyDamageService#landAfterVanillaBlock}) lands nothing and shows
     * nothing unless a {@link AttackRepeat} lands it again. The repeat that lands shows what the block did not, the
     * hurt packet and the tilt towards the attacker, but no hurt sound: vanilla's {@code damage} already played it to
     * everybody around for the blocked blow. A repeat that only wounds still counts as absorbed (the attacker pays as
     * for any absorbed hit).
     * 被原版举起的盾挡下的一击（{@link BodyDamageService#landAfterVanillaBlock}）在没有 {@link AttackRepeat} 让它再落一次时，
     * 什么都不落下、什么都不表现。落下的重复一击补上格挡没有表现的内容，即受击数据包与朝向攻击者的倾斜，但没有受击音：原版的
     * {@code damage} 已经为被挡下的那一击向周围每个人播放过了。只造成伤势的重复仍算作被吸收（攻击者付出的代价与任何被吸收的受击
     * 相同）。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aRepeatAfterAVanillaBlockShowsThePacketAndTheTiltButNoSecondSound(TestContext context) {
        Round round = new Round(context);
        ServerPlayerEntity attacker = newPlayer(context, "block_attacker", STRIKER_AT);
        ServerPlayerEntity victim = newPlayer(context, "block_victim", VICTIM_AT);
        ServerPlayerEntity bystander = newPlayer(context, "block_ear", BYSTANDER_AT);
        registerTestRules();
        try {
            round.play(attacker, WatheRoles.KILLER);
            round.play(victim, WatheRoles.CIVILIAN);
            round.join(victim);
            round.list(victim, bystander);
            round.begin();
            check(BodyDamageService.applies(victim), "the pool applies to the victim in the faked round");
            BodyHealthComponent body = BodyHealthComponent.KEY.get(victim);
            int whole = total(body);
            DamageSource blow = round.world.getDamageSources().playerAttack(attacker);

            AttackOutcome outcome = BodyDamageService.landAfterVanillaBlock(victim, blow, 1.0F);
            check(outcome == AttackOutcome.ABSORBED && total(body) == whole,
                    "with nothing to repeat it the blocked blow lands nothing: " + outcome + ", " + total(body));
            checkNothingShown(victim, bystander, "a blocked blow nothing repeats");

            REPEATED.add(victim.getUuid());
            outcome = BodyDamageService.landAfterVanillaBlock(victim, blow, 1.0F);
            check(outcome == AttackOutcome.ABSORBED, "a repeat that only wounds counts as absorbed: " + outcome);
            check(total(body) < whole, "the repeat landed on the pool: " + total(body) + " of " + whole);
            check(hurtPackets(victim, victim).size() == 1, "the repeat sends the hurt packet the block did not");
            checkTilt(victim, attacker.getPos(), "the repeat's tilt towards the attacker");
            check(hurtSounds(bystander).isEmpty() && hurtSounds(victim).isEmpty(),
                    "the repeat plays no second hurt sound: " + hurtSounds(bystander).size());
        } finally {
            REPEATED.remove(victim.getUuid());
            round.restore();
        }
        context.complete();
    }

    // ---- Test rules / 测试规则 ----

    /**
     * Registers the test immunity, shield and repeat once, through the public API. They pass (or do not repeat) for
     * every victim without an entry.
     * 通过公开接口把测试免疫、测试护盾与测试重复规则注册一次。对没有条目的受害者它们一律放行（或不重复）。
     */
    private static synchronized void registerTestRules() {
        if (registered) {
            return;
        }
        registered = true;
        Protections.registerImmunity(TEST_IMMUNITY,
                attack -> IMMUNITY.getOrDefault(attack.victim().getUuid(), ProtectionAnswer.pass()));
        Protections.registerShield(TEST_SHIELD,
                attack -> SHIELD.getOrDefault(attack.victim().getUuid(), ProtectionAnswer.pass()));
        Protections.registerRepeat(TEST_REPEAT, attack -> REPEATED.contains(attack.victim().getUuid()));
    }

    /** The health left in every part of {@code body}. / {@code body} 各部位剩余血量之和。 */
    private static int total(BodyHealthComponent body) {
        int total = 0;
        for (BodyPart part : BodyPart.values()) {
            total += body.health(part);
        }
        return total;
    }

    /** A weapon's hit of 1 vanilla point on the chest, as a knife lands it. / 一次落在胸部的 1 点原版伤害武器受击，与小刀落下它的方式相同。 */
    private static BodyHit.Builder hit(ServerPlayerEntity victim, ServerPlayerEntity attacker) {
        return BodyHit.of(victim, victim.getServerWorld().getDamageSources().playerAttack(attacker), attacker,
                GameConstants.DeathReasons.KNIFE).on(CHEST, 1.0F);
    }

    // ---- What was sent / 已发送的内容 ----

    /** The packets of {@code type} {@code player} was sent since the last {@link Round#forget}. / 自上次清空以来发给 {@code player} 的某类数据包。 */
    private static <T> List<T> sent(ServerPlayerEntity player, Class<T> type) {
        List<T> found = new ArrayList<>();
        for (Packet<?> packet : ((RecordingNetworkHandler) player.networkHandler).sent) {
            if (type.isInstance(packet)) {
                found.add(type.cast(packet));
            }
        }
        return found;
    }

    /** The hurt packets for {@code of} that {@code player} was sent. / 发给 {@code player} 的、关于 {@code of} 的受击数据包。 */
    private static List<EntityDamageS2CPacket> hurtPackets(ServerPlayerEntity player, ServerPlayerEntity of) {
        List<EntityDamageS2CPacket> found = new ArrayList<>();
        for (EntityDamageS2CPacket packet : sent(player, EntityDamageS2CPacket.class)) {
            if (packet.entityId() == of.getId()) {
                found.add(packet);
            }
        }
        return found;
    }

    /** The player hurt sounds {@code player} was sent. / 发给 {@code player} 的玩家受击音。 */
    private static List<PlaySoundS2CPacket> hurtSounds(ServerPlayerEntity player) {
        List<PlaySoundS2CPacket> found = new ArrayList<>();
        for (PlaySoundS2CPacket packet : sent(player, PlaySoundS2CPacket.class)) {
            if (packet.getSound().value() == SoundEvents.ENTITY_PLAYER_HURT) {
                found.add(packet);
            }
        }
        return found;
    }

    /**
     * {@code listener} has heard {@code count} hurt sounds so far, the last one at {@code victim}.
     * {@code listener} 至今听到了 {@code count} 声受击音，最后一声位于 {@code victim} 处。
     */
    private static void checkHeard(ServerPlayerEntity listener, ServerPlayerEntity victim, int count, String who) {
        List<PlaySoundS2CPacket> sounds = hurtSounds(listener);
        check(sounds.size() == count, who + " heard " + sounds.size() + " hurt sounds, expected " + count);
        PlaySoundS2CPacket last = sounds.get(count - 1);
        // The packet keeps positions in eighths of a block and reads them back as floats, which millions of blocks out,
        // where the test structures are, lose about a block; so the victim's position is compared as such a packet
        // carries it. / 数据包以八分之一格保存位置，读回时为 float，在测试结构所在的数百万格之外会损失约一格；因此受害者的位置
        // 按这种数据包携带它的方式比较。
        PlaySoundS2CPacket at = new PlaySoundS2CPacket(last.getSound(), last.getCategory(), victim.getX(),
                victim.getY(), victim.getZ(), last.getVolume(), last.getPitch(), last.getSeed());
        check(last.getX() == at.getX() && last.getY() == at.getY() && last.getZ() == at.getZ(),
                who + " heard the hurt at " + last.getX() + ", " + last.getY() + ", " + last.getZ()
                        + ", not at the victim's " + at.getX() + ", " + at.getY() + ", " + at.getZ());
    }

    /**
     * {@code victim} was sent exactly one tilt, and both it and the server's tilt are vanilla's
     * {@code atan2(dz, dx) * 57.2957763671875 - yaw} towards {@code from}.
     * {@code victim} 恰好收到一次倾斜，且它与服务端记录的倾斜都等于朝向 {@code from} 的原版
     * {@code atan2(dz, dx) * 57.2957763671875 - yaw}。
     */
    private static void checkTilt(ServerPlayerEntity victim, Vec3d from, String what) {
        float expected = (float) (MathHelper.atan2(from.z - victim.getZ(), from.x - victim.getX()) * DEGREES
                - victim.getYaw());
        List<DamageTiltS2CPacket> tilts = sent(victim, DamageTiltS2CPacket.class);
        check(tilts.size() == 1 && tilts.get(0).id() == victim.getId(), what + ": one tilt for the victim, "
                + tilts.size());
        near(victim.getDamageTiltYaw(), expected, what + ", on the server");
        near(tilts.get(0).yaw(), expected, what + ", in the packet");
    }

    private static void checkNothingShown(ServerPlayerEntity victim, ServerPlayerEntity bystander, String what) {
        check(hurtPackets(victim, victim).isEmpty(), what + " sends no hurt packet");
        check(sent(victim, DamageTiltS2CPacket.class).isEmpty() && victim.getDamageTiltYaw() == 0.0F,
                what + " tilts nothing: " + victim.getDamageTiltYaw());
        check(hurtSounds(bystander).isEmpty() && hurtSounds(victim).isEmpty(), what + " is not heard");
    }

    // ---- Harness (see BodyHitGameTest) / 测试支架（见 BodyHitGameTest） ----

    /**
     * A faked running round with health mode on. Nothing global is touched before {@link #begin} but what
     * {@code BodyHitGameTest.Round} also touches (Wathe's stop fading out at server start); {@link #restore} puts back
     * the round status, the health-mode switch, the roles, profiles and deaths of the players in the round, takes the
     * players it put into the world out again and the players it listed off the server's player list.
     * 开启血量模式的伪造进行中对局。在 {@link #begin} 之前，除 {@code BodyHitGameTest.Round} 同样会触碰的内容（服务器启动时
     * Wathe 自身停止流程的淡出）之外不触碰任何全局状态；{@link #restore} 会恢复对局状态、血量模式开关、对局中玩家的身份、档案与
     * 死亡记录，把它放入世界的玩家重新移出，并把它加入的玩家从服务器玩家列表中移除。
     */
    private static final class Round {
        final ServerWorld world;
        final GameWorldComponent game;
        final HealthModeComponent mode;
        private final GameWorldComponent.GameStatus statusBefore;
        private final boolean modeBefore;
        private final List<ServerPlayerEntity> playing = new ArrayList<>();
        private final List<ServerPlayerEntity> joined = new ArrayList<>();
        private final List<ServerPlayerEntity> listed = new ArrayList<>();

        Round(TestContext context) {
            world = context.getWorld();
            game = GameWorldComponent.KEY.get(world);
            mode = HealthModeComponent.KEY.get(world.getServer().getScoreboard());
            statusBefore = game.getGameStatus();
            modeBefore = mode.isEnabled();
            // See BodyDamageGameTest.Round: a test may start inside the fade of Wathe's own stop at server start.
            // 见 BodyDamageGameTest.Round：测试可能在服务器启动时 Wathe 自身停止流程的淡出期间开始。
            if (statusBefore == GameWorldComponent.GameStatus.STOPPING && game.getRoles().isEmpty()) {
                game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
            }
            check(!game.isRunning(), "no round runs when a test starts: " + statusBefore);
        }

        void play(ServerPlayerEntity player, Role role) {
            game.addRole(player, role);
            playing.add(player);
        }

        /** Puts the players into the world, where their entity trackers are. / 把玩家放入世界，其实体追踪器在那里。 */
        void join(ServerPlayerEntity... players) {
            for (ServerPlayerEntity player : players) {
                check(world.spawnEntity(player) && world.getEntityById(player.getId()) == player,
                        player.getGameProfile().getName() + " is in the world");
                joined.add(player);
            }
        }

        /** Adds the players to the server's player list, which a sound goes through. / 把玩家加入服务器玩家列表，音效经由该列表发出。 */
        void list(ServerPlayerEntity... players) {
            for (ServerPlayerEntity player : players) {
                world.getServer().getPlayerManager().getPlayerList().add(player);
                listed.add(player);
            }
        }

        void begin() {
            mode.setEnabled(true);
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            check(game.isRunning(), "the faked round runs");
            for (ServerPlayerEntity player : playing) {
                check(GameFunctions.isPlayerPlayingAndAlive(player),
                        "the faked round counts " + player.getGameProfile().getName() + " as alive");
            }
            forget();
        }

        /** Forgets what every player of the round was sent so far. / 忘掉对局中每名玩家至今收到的数据包。 */
        void forget() {
            for (List<ServerPlayerEntity> players : List.of(playing, joined, listed)) {
                for (ServerPlayerEntity player : players) {
                    ((RecordingNetworkHandler) player.networkHandler).sent.clear();
                }
            }
        }

        void restore() {
            if (game.getGameStatus() != statusBefore) {
                game.setGameStatus(statusBefore);
            }
            for (ServerPlayerEntity player : listed) {
                world.getServer().getPlayerManager().getPlayerList().remove(player);
            }
            for (ServerPlayerEntity player : joined) {
                if (!player.isRemoved()) {
                    player.remove(Entity.RemovalReason.DISCARDED);
                }
            }
            for (ServerPlayerEntity player : playing) {
                game.getRoles().remove(player.getUuid());
                game.getGameProfiles().remove(player.getUuid());
                ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().remove(player.getUuid());
            }
            mode.setEnabled(modeBefore);
        }
    }

    /**
     * A new server player standing at {@code at} in the test structure, facing west, connected through a handler
     * that keeps what it is sent. See {@code BodyDamageGameTest#newPlayer}.
     * 一名站在测试结构中 {@code at} 处、面朝西的新服务端玩家，经由记下所收数据包的处理器连接。见 {@code BodyDamageGameTest#newPlayer}。
     */
    private static ServerPlayerEntity newPlayer(TestContext context, String name, BlockPos at) {
        ServerWorld world = context.getWorld();
        UUID uuid = UUID.nameUUIDFromBytes(("sparkdlc-gametest-body-hurt-" + name).getBytes(StandardCharsets.UTF_8));
        ServerPlayerEntity player = new ServerPlayerEntity(world.getServer(), world, new GameProfile(uuid, name),
                SyncedClientOptions.createDefault());
        new RecordingNetworkHandler(player);
        player.setPosition(Vec3d.ofBottomCenter(context.getAbsolutePos(at)));
        player.setYaw(YAW);
        player.setHeadYaw(YAW);
        player.bodyYaw = YAW;
        player.setPitch(0.0F);
        check(player.networkHandler instanceof RecordingNetworkHandler && !player.isSpectator()
                && player.getDamageTiltYaw() == 0.0F, "a new server player is connected, in survival and untilted");
        return player;
    }

    /**
     * Sends nothing and keeps every packet it is asked to send; its superclass makes it the player's handler.
     * 不发送任何数据，但记下被要求发送的每个数据包；其父类会把它设为该玩家的处理器。
     */
    private static final class RecordingNetworkHandler extends ServerPlayNetworkHandler {
        final List<Packet<?>> sent = new ArrayList<>();

        RecordingNetworkHandler(ServerPlayerEntity player) {
            super(player.getServer(), new ClientConnection(NetworkSide.CLIENTBOUND), player,
                    ConnectedClientData.createDefault(player.getGameProfile(), false));
        }

        @Override
        public void send(Packet<?> packet, @Nullable PacketCallbacks callbacks) {
            sent.add(packet);
        }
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
