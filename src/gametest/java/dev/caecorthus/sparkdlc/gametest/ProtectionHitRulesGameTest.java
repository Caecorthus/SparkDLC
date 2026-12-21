package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.component.WitchPlayerComponent;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.health.BodyDamageRules;
import dev.caecorthus.sparkdlc.health.BodyDamageService;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.attack.api.AttackOutcome;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.item.blade.BladeRules;
import dev.caecorthus.sparkdlc.item.blade.BladeStanceComponent;
import dev.caecorthus.sparkdlc.item.knife.WatheKnife;
import dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor;
import dev.caecorthus.sparkdlc.role.civilian.bear.BearItems;
import dev.caecorthus.sparkdlc.role.civilian.bear.BearRules;
import dev.caecorthus.sparkdlc.attack.api.ClassicProtection;
import dev.caecorthus.sparkdlc.role.civilian.bear.ricochet.BearRicochetService;
import dev.caecorthus.sparkdlc.role.civilian.savior.SaviorRules;
import dev.caecorthus.sparkdlc.role.civilian.judge.JudgeWorldComponent;
import dev.caecorthus.sparkdlc.role.killer.specter.SpecterCowardiceComponent;
import dev.caecorthus.sparkdlc.role.killer.specter.SpecterOtherworldComponent;
import dev.caecorthus.sparkdlc.role.neutral.fiend.FiendFeignService;
import dev.caecorthus.sparkdlc.role.neutral.fiend.FiendParticipation;
import dev.caecorthus.sparkdlc.role.neutral.fiend.FiendRules;
import dev.caecorthus.sparkdlc.trait.api.TraitAssignmentReason;
import dev.caecorthus.sparkdlc.trait.api.TraitRemovalReason;
import dev.caecorthus.sparkdlc.trait.component.TraitPlayerComponent;
import dev.caecorthus.sparkdlc.trait.component.TraitWorldComponent;
import dev.caecorthus.sparkdlc.trait.global.StandsFirmTrait;
import dev.caecorthus.sparkdlc.trait.killer.escape.LastEscapeRoundState;
import dev.caecorthus.sparkdlc.trait.killer.escape.LastEscapeService;
import dev.caecorthus.sparkdlc.util.hitscan.RangedOriginScope;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.GameTimeComponent;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheItems;
import dev.doctor4t.wathe.record.GameRecordManager;
import dev.doctor4t.wathe.util.KnifeStabPayload;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.fabric.api.networking.v1.PacketSender;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtList;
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
import net.minecraft.util.math.random.Random;
import net.minecraft.world.GameMode;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.jester.JesterPlayerComponent;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * The protections of the body-health pool, each through the very rule {@code SparkDLC#registerProtections}
 * registers: every immunity voids a hit (nothing lands, nothing is spent, and the same hit lands once the protecting
 * state is gone, so the rule is what stopped it), the dormant Fiend is a barrier that costs the attacker a kill and
 * pays the Fiend once, the Rys-T ricochet scales only the head of a ranged hit and rolls only for one, its kill hook
 * leaves a victim the pool covers to the hit rule, and a kill that parks the victim as a living spectator is taken
 * back.
 *
 * <p>Every protecting state is set through the feature's own public state (a component, a round state, a role) on
 * players of the test's own and put back in a {@code finally}. The one rule of the test's own is a player-affect
 * policy, registered once through the public API: it refuses nothing but the victims a running test named, so for
 * every other test, and for a real player, it is not there.</p>
 *
 * <p>The harness is that of {@code BodyHitGameTest}: real server players that never join (the victim joins the world
 * only where Wathe's stab receiver must find it), one server task per test, and a {@code finally} that puts every
 * global back.</p>
 *
 * 部位血量池的各项保护，均经由 {@code SparkDLC#registerProtections} 注册的那条规则本身检验：每项免疫都会让受击无效（什么都不
 * 落下、什么都不消耗，而保护状态消失后同一击便会落下，可见挡下它的正是该规则）；休眠魔人是一道屏障，让攻击者付出一次击杀的代价
 * 并只向魔人支付一次报酬；Rys-T 跳弹只缩放远程受击落在头部的部分，且只为这类受击掷骰；它的击杀钩子把血量池覆盖的受害者交给受击
 * 规则；把受害者以存活旁观者身份安置起来的击杀会被取消。
 *
 * <p>每种保护状态都通过该功能自身的公开状态（组件、对局状态、职业）设置在测试自己的玩家身上，并在 {@code finally} 中恢复。测试
 * 自己唯一的规则是一条玩家影响策略，通过公开接口注册一次：它只拒绝正在运行的测试点名的受害者，因此对其他测试和真实玩家而言，
 * 它等于不存在。</p>
 *
 * <p>测试支架沿用 {@code BodyHitGameTest}：从未加入的真实服务端玩家（只有在 Wathe 的刺击接收器必须找到受害者时才让其进入世界）、
 * 每个测试一个服务器任务，并在 {@code finally} 中把所有全局状态恢复原状。</p>
 */
public final class ProtectionHitRulesGameTest implements FabricGameTest {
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
    private static final int[] WHOLE = {35, 85, 70, 60, 60, 65, 65, 20, 20};
    /** The pool after one 7-point knife stab at the bare chest. / 赤裸胸部挨一记 7 点小刀刺击后的血量池。 */
    private static final int[] STABBED = {35, 15, 70, 60, 60, 65, 65, 20, 20};

    /** Victims the registered test policy refuses; no entry is "allow". / 已注册的测试策略拒绝的受害者；没有条目即“放行”。 */
    private static final Set<UUID> REFUSED_TARGETS = ConcurrentHashMap.newKeySet();
    private static boolean policyRegistered;

    // ---- Immunities / 免疫 ----

    /**
     * Last Escape, victim side, as in classic (2026-12-03, mode parity): a knife stab at a victim in its window is
     * refused (the knife does not cool down, the stance goes on, the pool is whole) and lands once the window is over;
     * a hit an attacker in its own window answers for is no longer voided by the rule (classic never refused such a
     * kill; the window's own attacks are refused where they start), so it lands.
     * 脱险，受害方，与原模式相同（2026-12-03，模式互通）：刺向处于窗口内的受害者的一刀被拒绝（小刀不进入冷却，架势继续，血量池
     * 完好），窗口结束后便会落下；由处于自身窗口内的攻击者负责的受击不再被规则判为无效（原模式从不拒绝这样的击杀；窗口内的攻击
     * 在发起处就被拒绝），因此会落下。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void lastEscapeVoidsAHitOnItsHolder(TestContext context) {
        Round round = new Round(context, "escape");
        TraitWorldComponent traits = TraitWorldComponent.KEY.get(round.world);
        LastEscapeRoundState windows = traits.lastEscape();
        boolean idle = !windows.hasAnyActive(round.world.getTime());
        try {
            ServerPlayerEntity attacker = round.attacker;
            ServerPlayerEntity victim = round.victim;
            round.begin(true, WatheRoles.KILLER, WatheRoles.CIVILIAN);
            round.join(victim);
            round.sharpen();

            check(windows.activate(victim.getUuid(), round.world.getTime()) && LastEscapeService.isActive(victim),
                    "the victim's Last Escape window is open");
            round.stab();
            checkPool(round.body, "a stab at a victim in Last Escape", WHOLE);
            check(!cooling(attacker) && round.stance.isActive(), "a refused stab costs nothing");
            check(BodyDamageService.land(stab(victim, attacker).build()) == AttackOutcome.VOIDED,
                    "a hit on a victim in Last Escape is voided");
            checkPool(round.body, "a voided hit on a victim in Last Escape", WHOLE);

            windows.onDeath(victim.getUuid());
            check(!LastEscapeService.isActive(victim), "the victim's window is over");
            round.stance.serverTick();
            round.stab();
            checkPool(round.body, "the same stab once the window is over", STABBED);
            check(!cooling(attacker) && round.stance.isActive(), "a wound costs nothing");

            round.body.restoreAll();
            check(windows.activate(attacker.getUuid(), round.world.getTime()) && LastEscapeService.isActive(attacker),
                    "the attacker's Last Escape window is open");
            AttackOutcome outcome = BodyDamageService.land(stab(victim, attacker).build());
            check(outcome == AttackOutcome.WOUNDED, "a hit by an attacker in Last Escape lands, as in classic: "
                    + outcome);
            checkPool(round.body, "a hit by an attacker in Last Escape", STABBED);
        } finally {
            windows.onDeath(round.attacker.getUuid());
            windows.onDeath(round.victim.getUuid());
            if (idle) {
                windows.clear();
            }
            traits.sync();
            round.restore();
        }
        context.complete();
    }

    /**
     * The faction veto: a hit a player answers for is voided where a player-affect policy refuses it, and lands once
     * the policy allows it again. A hit nobody answers for (an ownerless blast) never asks the policies.
     * 阵营否决：玩家影响策略拒绝时，有玩家负责的受击无效；策略重新放行后它便会落下。无人负责的受击（没有主人的爆炸）从不询问
     * 这些策略。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theFactionVetoVoidsAHitAPolicyRefuses(TestContext context) {
        Round round = new Round(context, "veto");
        try {
            ServerPlayerEntity attacker = round.attacker;
            ServerPlayerEntity victim = round.victim;
            round.begin(true, WatheRoles.KILLER, WatheRoles.CIVILIAN);
            registerTestPolicy();
            REFUSED_TARGETS.add(victim.getUuid());
            check(!SparkFactionApi.allowsPlayerAction(attacker, victim, GameConstants.DeathReasons.KNIFE),
                    "the test policy refuses the attacker's knife on the victim");

            BodyHit ownerless = BodyHit.of(victim, round.world.getDamageSources().explosion(null, null), null,
                    GameConstants.DeathReasons.GRENADE).onEachPart(amounts(0, 4, 0, 0, 0, 0, 0, 0, 0)).build();
            check(BodyDamageService.land(ownerless) == AttackOutcome.WOUNDED,
                    "a hit nobody answers for is not vetoed");
            checkPool(round.body, "an ownerless 4-point blast on the chest", 35, 45, 70, 60, 60, 65, 65, 20, 20);
            round.body.restoreAll();

            voidsThenLands(round, () -> stab(victim, attacker).build(),
                    () -> REFUSED_TARGETS.remove(victim.getUuid()), "a hit the faction veto refuses");
        } finally {
            REFUSED_TARGETS.remove(round.victim.getUuid());
            round.restore();
        }
        context.complete();
    }

    /**
     * The Jester lying still: a Jester in NoellesRoles' stasis is not hit, nor is a Jester in its fake death (here
     * still in survival, so the rule itself acts and not the spectator gate); each lands once the state is over. Not
     * for a reason that leaves the game, and the stasis not for the Ceremonial Sword or the Savior's weapons, as in
     * classic.
     * 静止不动的小丑：处于 NoellesRoles 禁锢中的小丑不会被击中，处于假死中的小丑同样不会（此处仍为生存模式，因此起作用的是规则
     * 本身而非旁观关卡）；状态结束后受击便会落下。离开对局的死因不在此列；仪礼剑与救世主的武器也不在禁锢之列，与原模式相同。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aJesterInStasisOrFakeDeathIsNotHit(TestContext context) {
        Round round = new Round(context, "jester");
        try {
            ServerPlayerEntity attacker = round.attacker;
            ServerPlayerEntity victim = round.victim;
            round.begin(true, WatheRoles.KILLER, Noellesroles.JESTER);
            JesterPlayerComponent jester = JesterPlayerComponent.KEY.get(victim);

            jester.inStasis = true;
            voidsThenLands(round, () -> stab(victim, attacker).build(), () -> jester.inStasis = false,
                    "a hit on a Jester in stasis");

            jester.spectatorTicks = 100;
            check(!victim.isSpectator(), "the fake-dead Jester is kept in survival");
            voidsThenLands(round, () -> stab(victim, attacker).build(), () -> jester.spectatorTicks = 0,
                    "a hit on a Jester in its fake death");

            // A reason that leaves the game is not stopped. / 离开对局的死因不会被挡下。
            jester.inStasis = true;
            AttackOutcome outcome = BodyDamageService.land(BodyHit.of(victim,
                    round.world.getDamageSources().generic(), attacker, GameConstants.DeathReasons.FELL_OUT_OF_TRAIN)
                    .on(LEGS, 1.0F).build());
            check(outcome == AttackOutcome.WOUNDED, "a fall out of the train passes the stasis: " + outcome);
            round.body.restoreAll();

            // The Ceremonial Sword and the Savior's weapons are not stopped by the stasis: classic skips NoellesRoles'
            // whole listener for them (2026-12-03, mode parity). / 仪礼剑与救世主的武器不被禁锢挡下：原模式对它们跳过
            // NoellesRoles 的整个监听（2026-12-03，模式互通）。
            for (Identifier reason : List.of(Identifier.of("sparkdlc", "ceremonial_blade"),
                    SaviorRules.PISTOL_DEATH_REASON, SaviorRules.LIGHTSABER_DEATH_REASON)) {
                outcome = BodyDamageService.land(BodyHit.of(victim,
                        round.world.getDamageSources().playerAttack(attacker), attacker, reason)
                        .on(LEGS, 1.0F).build());
                check(outcome == AttackOutcome.WOUNDED, reason + " passes the stasis, as in classic: " + outcome);
                round.body.restoreAll();
            }
        } finally {
            JesterPlayerComponent jester = JesterPlayerComponent.KEY.get(round.victim);
            jester.inStasis = false;
            jester.spectatorTicks = 0;
            round.restore();
        }
        context.complete();
    }

    /**
     * Stands Firm: a hit by a member of the holder's own faction is voided, one on a player without the trait lands,
     * and the same hit lands once the holder loses the trait.
     * 立场坚定：持有者同阵营成员的受击无效，落在没有该词条的玩家身上的受击会落下，持有者失去词条后同一击也会落下。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void standsFirmVoidsAHitFromTheHoldersOwnFaction(TestContext context) {
        Round round = new Round(context, "firm");
        try {
            ServerPlayerEntity attacker = round.attacker;
            ServerPlayerEntity victim = round.victim;
            round.begin(true, WatheRoles.CIVILIAN, WatheRoles.CIVILIAN);
            TraitPlayerComponent traits = TraitPlayerComponent.KEY.get(victim);
            traits.setActiveTraits(List.of(StandsFirmTrait.ID), TraitAssignmentReason.INTERNAL);
            check(traits.hasActiveTrait(StandsFirmTrait.ID), "the victim stands firm");

            AttackOutcome outcome = BodyDamageService.land(stab(attacker, victim).build());
            check(outcome == AttackOutcome.WOUNDED, "a holder's own hit on a player without the trait lands: "
                    + outcome);
            check(BodyHealthComponent.KEY.get(attacker).health(BodyPart.CHEST) == 15, "the attacker was stabbed");

            voidsThenLands(round, () -> stab(victim, attacker).build(),
                    () -> traits.clearActiveTraits(TraitRemovalReason.INTERNAL), "a civilian's hit on a firm civilian");
        } finally {
            TraitPlayerComponent.KEY.get(round.victim).clearActiveTraits(TraitRemovalReason.INTERNAL);
            round.restore();
        }
        context.complete();
    }

    /**
     * The Judge's sentence binds the sentenced player's hands: its hit does nothing, while a hit on it lands; once
     * the sentence is gone its hit lands.
     * 法官的判决束缚被判刑者的手：其受击毫无作用，而落在其身上的受击照常落下；判决解除后其受击便会落下。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aSentencedPlayersHitDoesNothing(TestContext context) {
        Round round = new Round(context, "sentence");
        JudgeWorldComponent judge = JudgeWorldComponent.KEY.get(round.world);
        NbtCompound before = new NbtCompound();
        judge.writeToNbt(before, round.world.getRegistryManager());
        try {
            ServerPlayerEntity attacker = round.attacker;
            ServerPlayerEntity victim = round.victim;
            round.begin(true, WatheRoles.KILLER, WatheRoles.CIVILIAN);
            sentence(judge, round.world, attacker, victim);
            check(judge.isSentenced(attacker.getUuid()) && !judge.isSentenced(victim.getUuid()),
                    "the attacker, and only the attacker, is sentenced");

            AttackOutcome outcome = BodyDamageService.land(stab(attacker, victim).build());
            check(outcome == AttackOutcome.WOUNDED, "a hit on the sentenced player lands: " + outcome);
            check(BodyHealthComponent.KEY.get(attacker).health(BodyPart.CHEST) == 15, "the sentenced player was hit");

            voidsThenLands(round, () -> stab(victim, attacker).build(), () -> {
                judge.readFromNbt(before, round.world.getRegistryManager());
                check(!judge.isSentenced(attacker.getUuid()), "the sentence is gone");
            }, "a sentenced player's hit");
        } finally {
            judge.readFromNbt(before, round.world.getRegistryManager());
            judge.sync();
            round.restore();
        }
        context.complete();
    }

    /**
     * The Otherworld: while it is open a Specter's hit on a player who is not its target (sane and not a coward) is
     * voided, its hit on a target (low sanity) lands, and once it closes every hit lands.
     * 里世界：开启期间，幽魂对非其目标者（理智正常且不怯懦）的受击无效，对目标（低理智）的受击会落下；里世界关闭后一切受击都会
     * 落下。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theOtherworldVoidsASpectersHitOnANonTarget(TestContext context) {
        Round round = new Round(context, "otherworld");
        SpecterOtherworldComponent otherworld = SpecterOtherworldComponent.KEY.get(round.world);
        boolean wasOpen = otherworld.isActive();
        try {
            ServerPlayerEntity attacker = round.attacker;
            ServerPlayerEntity victim = round.victim;
            round.begin(true, SparkDlcRoles.specter(), WatheRoles.CIVILIAN);
            PlayerMoodComponent mood = PlayerMoodComponent.KEY.get(victim);
            mood.setMood(1.0F);
            check(!SpecterCowardiceComponent.KEY.get(victim).isCoward(), "the victim is no coward");
            otherworld.start(200, null);
            check(otherworld.isActive(), "the Otherworld is open");

            check(BodyDamageService.land(stab(victim, attacker).build()) == AttackOutcome.VOIDED,
                    "a Specter's hit on a sane victim in the Otherworld is voided");
            checkPool(round.body, "a voided hit in the Otherworld", WHOLE);
            mood.setMood(0.0F);
            check(BodyDamageService.land(stab(victim, attacker).build()) == AttackOutcome.WOUNDED,
                    "a Specter's hit on a low-sanity target lands");
            checkPool(round.body, "a hit on an Otherworld target", STABBED);
            round.body.restoreAll();
            mood.setMood(1.0F);

            voidsThenLands(round, () -> stab(victim, attacker).build(), otherworld::clear,
                    "a Specter's hit on a non-target");
        } finally {
            if (!wasOpen) {
                otherworld.clear();
            }
            round.restore();
        }
        context.complete();
    }

    /**
     * The Pig God's chase freeze: a hit on the frozen Pig God is voided and lands once the freeze is over.
     * 皮革噶的的追杀定身：落在被定身的皮革噶的身上的受击无效，定身结束后便会落下。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void thePigGodsChaseFreezeVoidsAHit(TestContext context) {
        Round round = new Round(context, "piggod");
        WitchPlayerComponent witch = WitchPlayerComponent.KEY.get(round.victim);
        WitchPlayerComponent.PigChaseState before = witch.pigChaseState();
        try {
            ServerPlayerEntity attacker = round.attacker;
            ServerPlayerEntity victim = round.victim;
            round.begin(true, WatheRoles.KILLER, SparkDlcRoles.pigGod());
            witch.applyPigChaseState(new WitchPlayerComponent.PigChaseState(40, 0, 0, round.feet.x, round.feet.y,
                    round.feet.z, false));
            check(witch.isPigChaseFreezeActive(), "the Pig God is frozen");
            voidsThenLands(round, () -> stab(victim, attacker).build(), () -> witch.applyPigChaseState(before),
                    "a hit on a frozen Pig God");
        } finally {
            witch.applyPigChaseState(before);
            round.restore();
        }
        context.complete();
    }

    // ---- The dormant Fiend / 休眠魔人 ----

    /**
     * A dormant Fiend is a barrier: a knife stab is blocked whole (the pool is whole, the knife cools down and the
     * stance ends, as for a kill) and pays the Fiend the knife's reward once ({@code KNIFE_GOLD} and
     * {@code KNIFE_NOTES} notes); a plain knife click the same tick is blocked and costs the attacker a kill too, but
     * pays nothing more; a blast is blocked and pays nothing. With no Wathe match record running, as in a game test,
     * the feign the block would start does not start.
     * 休眠魔人是一道屏障：小刀刺击被整个挡下（血量池完好，小刀进入冷却、架势结束，与击杀相同），并向魔人支付一次小刀报酬
     * （{@code KNIFE_GOLD} 金币与 {@code KNIFE_NOTES} 张便签）；同一刻的小刀左键同样被挡下、同样让攻击者付出一次击杀的代价，但
     * 不再支付；爆炸被挡下且不支付任何报酬。没有正在进行的 Wathe 对局记录时（游戏测试中即是如此），挡下所触发的假死不会开始。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aDormantFiendBlocksTheKnifeAndIsPaidOnce(TestContext context) {
        Round round = new Round(context, "fiend");
        try {
            ServerPlayerEntity attacker = round.attacker;
            ServerPlayerEntity fiend = round.victim;
            round.begin(true, WatheRoles.KILLER, SparkDlcRoles.fiend());
            round.world.getServer().setPvpEnabled(true);
            endJoinProtection(fiend);
            round.join(fiend);
            check(FiendParticipation.isDormantFiend(fiend), "the victim is a dormant Fiend");
            check(!GameRecordManager.hasActiveMatch(), "no Wathe match record runs in a game test");
            PlayerShopComponent shop = PlayerShopComponent.KEY.get(fiend);
            int balance = shop.getBalance();
            int notes = fiend.getInventory().count(WatheItems.NOTE);

            round.sharpen();
            round.stab();
            checkPool(round.body, "a stab at a dormant Fiend", WHOLE);
            check(cooling(attacker) && !round.stance.isActive(), "a blocked stab costs a kill");
            check(shop.getBalance() == balance + FiendRules.KNIFE_GOLD, "the Fiend is paid the knife's gold: "
                    + (shop.getBalance() - balance));
            check(fiend.getInventory().count(WatheItems.NOTE) == notes + FiendRules.KNIFE_NOTES,
                    "the Fiend is given the knife's notes");
            check(!round.game.isPlayerDead(fiend.getUuid()) && GameFunctions.isPlayerPlayingAndAlive(fiend),
                    "the Fiend lives");
            check(!FiendFeignService.isFeigning(fiend) && !fiend.isSpectator(),
                    "with no match record the feign does not start");

            // A plain click, the same tick. / 同一刻的左键。
            attacker.getItemCooldownManager().remove(WatheItems.KNIFE);
            fiend.timeUntilRegen = 0;
            attacker.attack(fiend);
            checkPool(round.body, "a knife click at a dormant Fiend", WHOLE);
            check(cooling(attacker), "a blocked click costs a kill");
            check(shop.getBalance() == balance + FiendRules.KNIFE_GOLD
                    && fiend.getInventory().count(WatheItems.NOTE) == notes + FiendRules.KNIFE_NOTES,
                    "the same attacker's knife the same tick is paid once");

            // A blast: blocked, no weapon reward. / 爆炸：被挡下，没有武器报酬。
            AttackOutcome outcome = BodyDamageService.land(BodyHit.of(fiend,
                    round.world.getDamageSources().explosion(null, null), attacker, GameConstants.DeathReasons.GRENADE)
                    .onEachPart(amounts(9, 9, 9, 9, 9, 9, 9, 9, 9)).build(), () -> {
                        throw new GameTestException("a blocked blast runs no kill");
                    });
            check(outcome == AttackOutcome.ABSORBED && outcome.costsAKill(), "a blast is blocked: " + outcome);
            checkPool(round.body, "a blast at a dormant Fiend", WHOLE);
            check(shop.getBalance() == balance + FiendRules.KNIFE_GOLD, "a blast pays nothing");

            // What may kill a dormant Fiend passes it. / 能杀死休眠魔人的死因会穿过它。
            outcome = BodyDamageService.land(BodyHit.of(fiend, round.world.getDamageSources().generic(), attacker,
                    GameConstants.DeathReasons.FELL_OUT_OF_TRAIN).on(LEGS, 1.0F).build());
            check(outcome == AttackOutcome.WOUNDED, "a fall out of the train is not blocked: " + outcome);
        } finally {
            round.restore();
        }
        context.complete();
    }

    // ---- The Rys-T ricochet / Rys-T 跳弹 ----

    /**
     * A ranged hit on a Rys-T wearer's head: when the roll deflects it the head takes a tenth before the helmet's
     * armour (6 points become 0.6: 6 body points, of which 1 − (18.5 − 4.6 / 4) / 25 = 0.306 pass, 2) and the chest its
     * 4 points whole (40), and the helmet wears by the reduced hit (1); when it does not, the head takes the hit
     * through the helmet (1 − (18.5 − 10 / 4) / 25 = 0.36 of 60, 22), the helmet wears 6, and exactly one draw was
     * spent on the roll.
     * 落在 Rys-T 佩戴者头部的远程受击：掷骰弹开时，头部在计算头盔护甲之前只承受十分之一（6 点变为 0.6：6 点部位伤害，其中
     * 1 − (18.5 − 4.6 / 4) / 25 = 0.306 穿过，即 2），胸部全额承受 4 点（40），头盔按削弱后的受击损耗（1）；未弹开时，头部隔着头盔
     * 承受这一击（60 点的 1 − (18.5 − 10 / 4) / 25 = 0.36，即 22），头盔损耗 6，且掷骰恰好消耗了一次随机数。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theRysTScalesOnlyTheHeadOfARangedHit(TestContext context) {
        Round round = new Round(context, "ricochet");
        try {
            ServerPlayerEntity victim = round.victim;
            round.begin(true, WatheRoles.KILLER, WatheRoles.CIVILIAN);
            Random random = victim.getRandom();
            long deflects = seedWhoseFirstDraw(random, true);
            long stays = seedWhoseFirstDraw(random, false);

            ItemStack helmet = wearRysT(victim);
            float reduced = 6.0F * BearRules.RICOCHET_HEAD_SHARE;
            int head = throughArmour(victim, BodyPart.HEAD, BodyDamageRules.fromVanilla(reduced), reduced + 4.0F);
            check(head == 2, "a tenth of the head's 6 points through the helmet: " + head);
            random.setSeed(deflects);
            AttackOutcome outcome = blastInFreshScope(round, 6.0F, 4.0F);
            check(outcome == AttackOutcome.WOUNDED, "the deflected blast wounds: " + outcome);
            checkPool(round.body, "a blast the Rys-T deflected", 35 - head, 45, 70, 60, 60, 65, 65, 20, 20);
            check(helmet.getDamage() == 1, "the helmet wore by the reduced hit: " + helmet.getDamage());

            round.body.restoreAll();
            helmet = wearRysT(victim);
            head = throughArmour(victim, BodyPart.HEAD, 60, 10.0F);
            check(head == 22, "the head's 6 points through the helmet: " + head);
            random.setSeed(stays);
            outcome = blastInFreshScope(round, 6.0F, 4.0F);
            check(outcome == AttackOutcome.WOUNDED, "the blast wounds: " + outcome);
            checkPool(round.body, "a blast the Rys-T did not deflect", 35 - head, 45, 70, 60, 60, 65, 65, 20, 20);
            check(helmet.getDamage() == 6, "the helmet wore by the whole hit: " + helmet.getDamage());
            check(random.nextFloat() == secondDraw(random, stays), "the roll spent exactly one draw");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * The roll is made only for a ranged hit that strikes the head: a knife on the head is taken whole through the
     * helmet with a seed that would deflect (1 − (18.5 − 6 / 4) / 25 = 0.32 of 60, 19) and draws nothing, and a blast
     * that misses the head draws nothing either.
     * 只为击中头部的远程受击掷骰：在本会弹开的种子下，落在头部的小刀隔着头盔全额承受（60 点的 1 − (18.5 − 6 / 4) / 25 = 0.32，即
     * 19），且不消耗随机数；未击中头部的爆炸同样不消耗随机数。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theRysTRollsOnlyForARangedHitOnTheHead(TestContext context) {
        Round round = new Round(context, "noroll");
        try {
            ServerPlayerEntity attacker = round.attacker;
            ServerPlayerEntity victim = round.victim;
            round.begin(true, WatheRoles.KILLER, WatheRoles.CIVILIAN);
            Random random = victim.getRandom();
            long deflects = seedWhoseFirstDraw(random, true);

            wearRysT(victim);
            int head = throughArmour(victim, BodyPart.HEAD, 60, 6.0F);
            check(head == 19, "the knife's 6 points through the helmet: " + head);
            random.setSeed(deflects);
            BodyHit knife = BodyHit.of(victim, round.world.getDamageSources().playerAttack(attacker), attacker,
                    GameConstants.DeathReasons.KNIFE).on(HEAD, 6.0F).build();
            AttackOutcome outcome = RangedOriginScope.call(attacker.getEyePos(), new Object(),
                    () -> BodyDamageService.land(knife));
            check(outcome == AttackOutcome.WOUNDED, "the knife wounds: " + outcome);
            checkPool(round.body, "a knife on the head of a Rys-T wearer", 35 - head, 85, 70, 60, 60, 65, 65, 20, 20);
            check(random.nextFloat() == firstDraw(random, deflects), "a knife rolls nothing");

            round.body.restoreAll();
            random.setSeed(deflects);
            outcome = blastInFreshScope(round, 0.0F, 4.0F);
            check(outcome == AttackOutcome.WOUNDED, "the chest blast wounds: " + outcome);
            checkPool(round.body, "a blast on the chest of a Rys-T wearer", 35, 45, 70, 60, 60, 65, 65, 20, 20);
            check(random.nextFloat() == firstDraw(random, deflects), "a blast that misses the head rolls nothing");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * The Rys-T's kill hook leaves a victim the pool covers to the hit rule: with health mode on it never deflects a
     * kill and rolls nothing; with health mode off it deflects a ranged kill on the roll, as before.
     * Rys-T 的击杀钩子把血量池覆盖的受害者交给受击规则：血量模式开启时它从不弹开击杀，也不掷骰；血量模式关闭时，它照旧按掷骰
     * 弹开远程击杀。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theRysTKillHookLeavesAPoolCoveredVictimToTheHitRule(TestContext context) {
        Round round = new Round(context, "hook");
        try {
            ServerPlayerEntity attacker = round.attacker;
            ServerPlayerEntity victim = round.victim;
            round.begin(true, WatheRoles.KILLER, WatheRoles.CIVILIAN);
            Random random = victim.getRandom();
            long deflects = seedWhoseFirstDraw(random, true);
            long stays = seedWhoseFirstDraw(random, false);
            wearRysT(victim);
            Vec3d origin = blastOrigin(round);

            check(BodyDamageService.applies(victim), "the pool covers the victim");
            random.setSeed(deflects);
            check(!RangedOriginScope.call(origin, new Object(), () -> ClassicProtection.cancels(
                    BearRicochetService.RICOCHET_PROTECTION, victim, attacker, GameConstants.DeathReasons.GRENADE)), "a covered victim's kill is not deflected");
            check(random.nextFloat() == firstDraw(random, deflects), "the hook rolls nothing for a covered victim");

            round.mode.setEnabled(false);
            check(!BodyDamageService.applies(victim), "with health mode off the pool covers nobody");
            random.setSeed(stays);
            check(!RangedOriginScope.call(origin, new Object(), () -> ClassicProtection.cancels(
                    BearRicochetService.RICOCHET_PROTECTION, victim, attacker, GameConstants.DeathReasons.GRENADE)), "a roll that fails deflects nothing");
            random.setSeed(deflects);
            check(RangedOriginScope.call(origin, new Object(), () -> ClassicProtection.cancels(
                    BearRicochetService.RICOCHET_PROTECTION, victim, attacker, GameConstants.DeathReasons.GRENADE)), "a roll that succeeds deflects the kill");
        } finally {
            round.restore();
        }
        context.complete();
    }

    // ---- Death savers / 免死 ----

    /**
     * A kill that parks the victim as a spectator without marking it dead (Depression's fake death, the Jester's
     * fake death, the Cat's takeover, Hiro's victim feign) was taken back: the pool is what it was before the blow,
     * a hit while it is parked does nothing, and once it is back a scratch only wounds.
     * 把受害者以旁观者身份安置、却不将其记为死亡的击杀（抑郁的假死、小丑的假死、猫的接管、希罗受害者的假死）被视为已取消：血量池
     * 恢复为这一击之前的状态，被安置期间的受击毫无作用，回来之后的轻微伤害只会造成受伤。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aKillThatParksTheVictimAsASpectatorIsTakenBack(TestContext context) {
        Round round = new Round(context, "saver");
        try {
            ServerPlayerEntity attacker = round.attacker;
            ServerPlayerEntity victim = round.victim;
            round.begin(true, WatheRoles.KILLER, WatheRoles.CIVILIAN);
            round.body.setHealth(BodyPart.LEFT_LEG, 40);
            int[] kills = new int[1];

            AttackOutcome outcome = BodyDamageService.land(BodyHit.of(victim,
                    round.world.getDamageSources().playerAttack(attacker), attacker, GameConstants.DeathReasons.KNIFE)
                    .on(HEAD, 4.0F).build(), () -> {
                        kills[0]++;
                        victim.changeGameMode(GameMode.SPECTATOR);
                    });
            check(outcome == AttackOutcome.KILL_TAKEN_BACK && kills[0] == 1, "the saved kill was taken back: "
                    + outcome);
            check(victim.isSpectator() && GameFunctions.isPlayerPlayingAndAlive(victim)
                    && !round.game.isPlayerDead(victim.getUuid()), "the victim is parked, alive to Wathe");
            checkPool(round.body, "the pool before the blow that was saved", 35, 85, 70, 60, 60, 40, 65, 20, 20);

            outcome = BodyDamageService.land(stab(victim, attacker).build());
            check(outcome == AttackOutcome.VOIDED, "a parked victim is not hit: " + outcome);
            checkPool(round.body, "a parked victim's pool", 35, 85, 70, 60, 60, 40, 65, 20, 20);

            victim.changeGameMode(GameMode.SURVIVAL);
            outcome = BodyDamageService.damage(victim, LEGS, 1, attacker, GameConstants.DeathReasons.KNIFE);
            check(outcome == AttackOutcome.WOUNDED && GameFunctions.isPlayerPlayingAndAlive(victim),
                    "back in the round a scratch only wounds: " + outcome);
            checkPool(round.body, "a scratch after the return", 35, 85, 70, 60, 60, 39, 65, 20, 20);
        } finally {
            round.victim.changeGameMode(GameMode.SURVIVAL);
            round.restore();
        }
        context.complete();
    }

    // ---- Helpers / 辅助 ----

    /**
     * The hit {@code hit} makes is voided while the protecting state holds (the pool stays whole) and lands, wounding,
     * once {@code clear} ended that state; the pool is whole again afterwards.
     * {@code hit} 所造的受击在保护状态存续时无效（血量池完好），{@code clear} 结束该状态后便会落下并造成受伤；之后血量池再次复原。
     */
    private static void voidsThenLands(Round round, Supplier<BodyHit> hit, Runnable clear, String what) {
        AttackOutcome outcome = BodyDamageService.land(hit.get());
        check(outcome == AttackOutcome.VOIDED, what + " is voided: " + outcome);
        checkPool(round.body, what + ", voided", WHOLE);
        clear.run();
        outcome = BodyDamageService.land(hit.get());
        check(outcome == AttackOutcome.WOUNDED, what + " lands once the protection is gone: " + outcome);
        checkPool(round.body, what + ", landed", STABBED);
        round.body.restoreAll();
    }

    /**
     * Registers the test policy once, through the public API. It allows everything but the victims in
     * {@link #REFUSED_TARGETS}. / 通过公开接口把测试策略注册一次。它放行一切，只拒绝 {@link #REFUSED_TARGETS} 中的受害者。
     */
    private static synchronized void registerTestPolicy() {
        if (policyRegistered) {
            return;
        }
        policyRegistered = true;
        SparkFactionApi.registerPlayerAffectPolicy((actor, target, action, game) ->
                !REFUSED_TARGETS.contains(target.getUuid()));
    }

    /**
     * Sentences {@code sentenced} for 600 ticks in a Judge round of the two players, through the component's saved
     * form (its round state is the Judge feature's own). / 通过组件的存档形式，在由这两名玩家组成的法官回合中判处
     * {@code sentenced} 600 刻（回合状态归法官功能自己所有）。
     */
    private static void sentence(JudgeWorldComponent judge, ServerWorld world, ServerPlayerEntity sentenced,
                                 ServerPlayerEntity other) {
        NbtCompound tag = new NbtCompound();
        tag.putUuid("Match", UUID.nameUUIDFromBytes("sparkdlc-gametest-protection-judge".getBytes(StandardCharsets.UTF_8)));
        tag.putInt("OpeningParticipants", 2);
        NbtList players = new NbtList();
        NbtCompound first = new NbtCompound();
        first.putUuid("Player", sentenced.getUuid());
        first.putLong("SentenceExpiry", world.getTime() + 600L);
        players.add(first);
        NbtCompound second = new NbtCompound();
        second.putUuid("Player", other.getUuid());
        second.putLong("SentenceExpiry", 0L);
        players.add(second);
        tag.put("Players", players);
        judge.readFromNbt(tag, world.getRegistryManager());
    }

    /** A knife stab at the chest, as the blade lands it. / 刺向胸部的一刀，与刀刃落下它的方式相同。 */
    private static BodyHit.Builder stab(ServerPlayerEntity victim, ServerPlayerEntity attacker) {
        return BodyHit.of(victim, victim.getServerWorld().getDamageSources().playerAttack(attacker), attacker,
                GameConstants.DeathReasons.KNIFE).on(CHEST, BladeRules.KNIFE_STAB_DAMAGE);
    }

    /** Puts a fresh Rys-T (visor down) on the victim's head. / 给受害者戴上一顶全新的 Rys-T（面罩放下）。 */
    private static ItemStack wearRysT(ServerPlayerEntity victim) {
        ItemStack helmet = new ItemStack(BearItems.RYS_T);
        victim.equipStack(EquipmentSlot.HEAD, helmet);
        check(victim.getEquippedStack(EquipmentSlot.HEAD) == helmet && helmet.getDamage() == 0,
                "the victim wears a fresh Rys-T");
        return helmet;
    }

    /** A point in front of the victim's head. / 受害者头部前方的一点。 */
    private static Vec3d blastOrigin(Round round) {
        return round.feet.add(-3.0, 1.5, 0.0);
    }

    /**
     * A grenade blast by the attacker with {@code head} and {@code chest} vanilla points, landed in a ranged scope of
     * its own, so the ricochet rolls afresh. / 攻击者的一次手雷爆炸，头部与胸部分别为 {@code head} 与 {@code chest} 点原版
     * 伤害，在其专属的远程作用域内落下，使跳弹重新掷骰。
     */
    private static AttackOutcome blastInFreshScope(Round round, float head, float chest) {
        Vec3d origin = blastOrigin(round);
        BodyHit blast = BodyHit.of(round.victim, round.world.getDamageSources().explosion(null, null), round.attacker,
                GameConstants.DeathReasons.GRENADE).onEachPart(amounts(head, chest, 0, 0, 0, 0, 0, 0, 0))
                .from(origin).build();
        return RangedOriginScope.call(origin, new Object(), () -> BodyDamageService.land(blast, () -> {
            throw new GameTestException("a blast the victim survives runs no kill");
        }));
    }

    /**
     * The body points {@code share} on {@code part} come to through what the victim wears now, for a hit of
     * {@code amount} vanilla points in all (the rounding of {@code BodyDamageRules.applyEach}).
     * 在受害者此刻的穿戴下、全部原版伤害为 {@code amount} 的一击中，{@code part} 上的 {@code share} 点部位伤害实际落下的点数
     * （与 {@code BodyDamageRules.applyEach} 的取整相同）。
     */
    private static int throughArmour(ServerPlayerEntity victim, BodyPart part, int share, float amount) {
        float[] passThrough = BodyDamageService.armorPassThrough(victim, amount);
        float factor = passThrough == null ? 1.0F : passThrough[part.ordinal()];
        if (!(factor < 1.0F)) {
            return share;
        }
        return factor > 0.0F ? (int) Math.round((double) share * factor) : 0;
    }

    /** A seed whose first float is below the ricochet chance, or not. / 第一个浮点数低于（或不低于）跳弹几率的种子。 */
    private static long seedWhoseFirstDraw(Random random, boolean deflects) {
        for (long seed = 0; seed < 10_000; seed++) {
            if (firstDraw(random, seed) < BearRules.RICOCHET_CHANCE == deflects) {
                return seed;
            }
        }
        throw new GameTestException("no seed found whose first draw " + (deflects ? "deflects" : "does not deflect"));
    }

    private static float firstDraw(Random random, long seed) {
        random.setSeed(seed);
        return random.nextFloat();
    }

    private static float secondDraw(Random random, long seed) {
        random.setSeed(seed);
        random.nextFloat();
        return random.nextFloat();
    }

    private static float[] amounts(float head, float chest, float abdomen, float leftArm, float rightArm,
                                   float leftLeg, float rightLeg, float leftFoot, float rightFoot) {
        return new float[] {head, chest, abdomen, leftArm, rightArm, leftLeg, rightLeg, leftFoot, rightFoot};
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
        UUID uuid = UUID.nameUUIDFromBytes(("sparkdlc-gametest-protection-" + name).getBytes(StandardCharsets.UTF_8));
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

    private static void check(boolean condition, String what) {
        if (!condition) {
            throw new GameTestException(what);
        }
    }
}
