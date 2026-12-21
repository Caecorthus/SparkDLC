package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.attack.api.AttackOutcome;
import dev.caecorthus.sparkdlc.attack.api.Attacks;
import dev.caecorthus.sparkdlc.attack.api.DeathCause;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionComponent;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionRules;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionService;
import dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor;
import dev.caecorthus.sparkdlc.role.civilian.noisemaker.NoisemakerGlowService;
import dev.caecorthus.sparkdlc.role.civilian.recruit.RecruitRules;
import dev.caecorthus.sparkdlc.role.killer.bomber.BomberRules;
import dev.caecorthus.sparkdlc.role.killer.bomber.BomberTrapService;
import dev.caecorthus.sparkdlc.role.killer.ninja.NinjaRules;
import dev.caecorthus.sparkdlc.role.neutral.dualfaced.DancerFeignService;
import dev.caecorthus.sparkdlc.role.neutral.dualfaced.DualFacedRoles;
import dev.caecorthus.sparkdlc.role.neutral.dualfaced.DualFacedWeapons;
import dev.caecorthus.sparkdlc.trait.api.TraitAssignmentReason;
import dev.caecorthus.sparkdlc.trait.civilian.jester.JesterTrait;
import dev.caecorthus.sparkdlc.trait.component.TraitPlayerComponent;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.cca.WorldBlackoutComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.PacketCallbacks;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.SyncedClientOptions;
import net.minecraft.network.packet.s2c.play.GameMessageS2CPacket;
import net.minecraft.server.PlayerManager;
import net.minecraft.server.network.ConnectedClientData;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.text.TranslatableTextContent;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import org.agmas.noellesroles.Noellesroles;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Death-cause consumers (owner ruling 5, 2026-12-03, "修一下"): a consumer that judges a death by weapon treats a
 * bleed-out as the kill of the weapon that wounded, by the attacker who wounded ({@code attack.api.DeathCause}), and
 * state a kill reads "at the kill" is judged at the attack when the death comes later ({@code WoundFacts}). Each test
 * fakes a running health-mode round, lands a chest wound that bleeds whatever the roll, rolls it, and ticks the
 * victim's conditions until the bleeding kills.
 * 死因的消费方（所有者裁决 5，2026-12-03，「修一下」）：按武器评判死亡的消费方把流血致死当作造成伤口的武器、由造成伤口的攻击者
 * 完成的击杀（{@code attack.api.DeathCause}）；一次击杀“在击杀时”读取的状态，在死亡晚于攻击时按攻击时评判（{@code WoundFacts}）。
 * 每个测试都伪造一局进行中的血量模式对局，落下一处无论掷骰结果如何都会出血的胸部伤口，掷骰后推进受害者的伤病状态直到出血致死。
 */
public final class DeathCauseConsumersGameTest implements FabricGameTest {
    private static final String NINJA_BOUNTY_KEY = "message.sparkdlc.ninja.bounty";

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void noisemakerOnlyLightsLivingPlayersAndSkipsTwoDeathCauses(TestContext context) {
        Round round = new Round(context, "glow");
        try {
            ServerPlayerEntity killer = round.player("killer", WatheRoles.KILLER, 0);
            ServerPlayerEntity bomb = round.player("bomb", Noellesroles.NOISEMAKER, 2);
            ServerPlayerEntity guess = round.player("guess", Noellesroles.NOISEMAKER, 4);
            ServerPlayerEntity knife = round.player("knife", Noellesroles.NOISEMAKER, 6);
            ServerPlayerEntity ally = round.player("ally", WatheRoles.CIVILIAN, 8);
            round.begin();
            round.mode.setEnabled(false);
            GameFunctions.killPlayer(bomb, true, killer, Noellesroles.DEATH_REASON_BOMB);
            GameFunctions.killPlayer(guess, true, killer, Noellesroles.DEATH_REASON_ASSASSINATED);
            check(!killer.hasStatusEffect(StatusEffects.GLOWING), "neither the bomb nor the guess reveals the killer");
            List<UUID> online = round.players.stream().map(Entity::getUuid).toList();
            check(NoisemakerGlowService.backpackTargets(round.game, online)
                            .equals(List.of(killer.getUuid(), knife.getUuid(), ally.getUuid())),
                    "both dead players leave the backpack list without changing the survivors' order");
            NoisemakerGlowService.tryUseBackpackGlow(knife, ally.getUuid());
            check(ally.hasStatusEffect(StatusEffects.GLOWING)
                            && ally.getStatusEffect(StatusEffects.GLOWING).getDuration() == 15 * 20,
                    "the selected living player glows for 15 seconds");
            GameFunctions.killPlayer(knife, true, killer, GameConstants.DeathReasons.KNIFE);
            check(killer.hasStatusEffect(StatusEffects.GLOWING), "a knife kill still reveals the killer");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * The hidden Jester trait: a good player's gunshot wound that bleeds its holder out converts the holder into
     * NoellesRoles' Jester and starts the Jester's fake death, exactly as the shot itself would have; the holder does
     * not die. / 隐藏小丑词条：好人的枪伤让持有者流血致死时，持有者转为 NoellesRoles 的小丑并进入小丑假死，与那一枪本身击杀时
     * 完全相同；持有者不会死亡。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aGunWoundThatBleedsOutTriggersTheJesterTrait(TestContext context) {
        Round round = new Round(context, "jester");
        try {
            ServerPlayerEntity shooter = round.player("shooter", WatheRoles.CIVILIAN, 0);
            ServerPlayerEntity jester = round.player("holder", WatheRoles.CIVILIAN, 2);
            round.player("killer", WatheRoles.KILLER, 4);
            round.begin();
            TraitPlayerComponent.KEY.get(jester).setActiveTraits(List.of(JesterTrait.ID), TraitAssignmentReason.COMMAND);
            round.wound(shooter, jester, GameConstants.DeathReasons.GUN);
            round.bleedOut(jester);
            check(round.game.isRole(jester, Noellesroles.JESTER) && !round.game.isPlayerDead(jester.getUuid()),
                    "the bleed-out of a good player's gunshot wound turns the holder into the Jester, alive");
            check(DeathCause.last(jester) == null, "no death was committed");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * The Recruit's knife table: a good player who bleeds out of the Recruit's knife wound is the knife's kill, so the
     * Recruit loses the knife's sanity and dies of the innocent kill, as for a stab that kills at once.
     * 新兵的刀表：因新兵的刀伤流血而死的好人算作这把刀的击杀，因此新兵失去用刀的理智并因误杀而死，与当场刺死时相同。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aRecruitsKnifeWoundThatBleedsOutIsTheKnifesKill(TestContext context) {
        Round round = new Round(context, "recruit");
        try {
            ServerPlayerEntity recruit = round.player("recruit", SparkDlcRoles.recruit(), 0);
            ServerPlayerEntity victim = round.player("victim", WatheRoles.CIVILIAN, 2);
            round.player("killer", WatheRoles.KILLER, 4);
            round.begin();
            check(RecruitRules.isGood(victim, round.game), "the victim is a good player");
            round.wound(recruit, victim, GameConstants.DeathReasons.KNIFE);
            round.bleedOut(victim);
            DeathCause cause = DeathCause.last(victim);
            check(cause != null && cause.kind() == DeathCause.Kind.BLED_OUT
                            && GameConstants.DeathReasons.KNIFE.equals(cause.weapon()) && cause.attacker() == recruit,
                    "the victim bled out of the Recruit's knife wound: " + cause);
            check(round.game.isPlayerDead(recruit.getUuid()), "the Recruit dies of the innocent kill");
            DeathCause punished = DeathCause.last(recruit);
            check(punished != null && GameConstants.DeathReasons.SHOT_INNOCENT.equals(punished.weapon()),
                    "the Recruit's death is the innocent-kill punishment: " + punished);
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * The Two-Faced Dancer: a wound the Dancer's gun dealt on the pool bleeds its victim out into a feign, as the shot
     * itself would have, never into a real death; the same Dancer's wound dealt outside the Dancer gun bleeds out
     * into a real death. / 双面怜人的独舞者：独舞者之枪在血量池上造成的伤口让受害者流血“致死”时，与那一枪本身一样转为假死，绝不成为
     * 真实死亡；同一名独舞者不经独舞者之枪造成的伤口流血致死时则是真实死亡。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aDancerGunWoundThatBleedsOutFeigns(TestContext context) {
        Round round = new Round(context, "dancer");
        try {
            ServerPlayerEntity dancer = round.player("dancer", DualFacedRoles.resolve(DualFacedRoles.DANCER), 0);
            ServerPlayerEntity target = round.player("target", WatheRoles.CIVILIAN, 2);
            ServerPlayerEntity other = round.player("other", WatheRoles.CIVILIAN, 4);
            round.player("killer", WatheRoles.KILLER, 6);
            round.begin();
            // The Dancer looks south (+z) at the target two blocks away, both up in the open air as in
            // DualFacedWeaponsGameTest. / 独舞者朝南（+z）看向两格外的目标，两人都悬在空中，与 DualFacedWeaponsGameTest 相同。
            Vec3d at = Vec3d.ofCenter(context.getAbsolutePos(new BlockPos(1, 12, 1)));
            dancer.refreshPositionAndAngles(at.x, at.y, at.z, 0.0F, 0.0F);
            target.refreshPositionAndAngles(at.x, at.y, at.z + 2.0, 0.0F, 0.0F);
            dancer.setStackInHand(Hand.MAIN_HAND, DualFacedWeapons.dancerGun());
            AttackOutcome[] shot = {null};
            DualFacedWeapons.receive(dancer, target.getId(), false, id -> {
                check(id == target.getId(), "the Dancer gun hits the target");
                shot[0] = round.strike(dancer, target, GameConstants.DeathReasons.GUN);
                DualFacedWeapons.accepted(dancer);
            });
            check(shot[0] == AttackOutcome.WOUNDED, "the Dancer's shot only wounds: " + shot[0]);
            round.roll(dancer, target, GameConstants.DeathReasons.GUN);
            round.bleedOut(target);
            check(DancerFeignService.isFeigned(target) && !round.game.isPlayerDead(target.getUuid()),
                    "the bleed-out of the Dancer gun's wound is a feign, not a death");
            check(DeathCause.last(target) == null, "no death was committed");

            round.wound(dancer, other, GameConstants.DeathReasons.GUN);
            round.bleedOut(other);
            check(round.game.isPlayerDead(other.getUuid()) && !DancerFeignService.isFeigned(other),
                    "a wound dealt outside the Dancer gun bleeds out into a real death");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * The Ninja's dark-kill bounty is judged at the attack: a wound dealt in the dark (a blackout) that bleeds out once
     * the Ninja stands in full light pays the bounty; a wound dealt in full light that bleeds out during a blackout
     * pays none. / 忍者的黑暗赏金按攻击时评判：在黑暗中（停电）造成、在忍者已身处强光时才流血致死的伤口支付赏金；在强光下造成、
     * 在停电期间流血致死的伤口不支付。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theNinjaBountyIsJudgedAtTheAttack(TestContext context) throws ReflectiveOperationException {
        Round round = new Round(context, "ninja");
        WorldBlackoutComponent blackout = WorldBlackoutComponent.KEY.get(round.world);
        Field ticks = WorldBlackoutComponent.class.getDeclaredField("ticks");
        ticks.setAccessible(true);
        int ticksBefore = ticks.getInt(blackout);
        try {
            ServerPlayerEntity ninja = round.player("ninja", SparkDlcRoles.ninja(), 0);
            ServerPlayerEntity first = round.player("first", WatheRoles.CIVILIAN, 2);
            ServerPlayerEntity second = round.player("second", WatheRoles.CIVILIAN, 4);
            round.player("spare", WatheRoles.CIVILIAN, 6);
            round.begin();
            Vec3d ground = ninja.getPos();
            // Far above the build limit the sky light is full whatever the structure and the time of day.
            // 远高于建筑上限处，无论结构与时间如何，天空光照都是满的。
            Vec3d lit = new Vec3d(ground.x, round.world.getTopY() + 64.0, ground.z);
            check(round.world.getBaseLightLevel(BlockPos.ofFloored(lit), 0) > NinjaRules.DARKNESS_MAX_RAW_BRIGHTNESS,
                    "the lit spot is bright");

            ticks.setInt(blackout, 200);
            check(blackout.isBlackoutActive(), "a blackout darkens the Ninja's wound");
            round.wound(ninja, first, GameConstants.DeathReasons.KNIFE);
            ticks.setInt(blackout, 0);
            ninja.setPosition(lit);
            round.messages(ninja).clear();
            round.bleedOut(first);
            check(round.game.isPlayerDead(first.getUuid()), "the first victim bled out");
            check(round.count(ninja, NINJA_BOUNTY_KEY) == 1,
                    "a wound dealt in the dark pays the bounty when it bleeds out in the light");

            ninja.setPosition(lit);
            round.wound(ninja, second, GameConstants.DeathReasons.KNIFE);
            ticks.setInt(blackout, 200);
            round.messages(ninja).clear();
            round.bleedOut(second);
            check(round.game.isPlayerDead(second.getUuid()), "the second victim bled out");
            check(round.count(ninja, NINJA_BOUNTY_KEY) == 0,
                    "a wound dealt in the light pays nothing when it bleeds out in the dark");
        } finally {
            ticks.setInt(blackout, ticksBefore);
            round.restore();
        }
        context.complete();
    }

    /**
     * The kill-reward exemption of the TR shell (owner 2026-12-14) judges by weapon: a victim who bleeds out of a TR
     * wound pays whoever fired it no direct kill reward, on the custom-faction payment (a witch-faction gunner) and on
     * Wathe's own kill money (a killer) alike, while the same two are paid for a knife wound that bleeds out.
     * TR 弹的击杀奖励豁免（所有者 2026-12-14）按武器评判：因 TR 伤口流血而死的受害者不给开炮者任何直接击杀奖励，自定义阵营的发放
     * （魔女阵营的药炮手）与 Wathe 自身的击杀奖金（杀手）皆然；而同样两人造成的刀伤流血致死照常发钱。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aTrWoundThatBleedsOutPaysNoKillReward(TestContext context) {
        Round round = new Round(context, "tr_reward");
        try {
            ServerPlayerEntity gunner = round.player("gunner", SparkDlcRoles.potionGunner(), 0);
            ServerPlayerEntity killer = round.player("killer", WatheRoles.KILLER, 2);
            List<ServerPlayerEntity> victims = new ArrayList<>();
            for (int index = 0; index < 4; index++) {
                victims.add(round.player("victim" + index, WatheRoles.CIVILIAN, 4 + 2 * index));
            }
            round.player("spare", WatheRoles.CIVILIAN, 12);
            round.begin();
            int next = 0;
            for (ServerPlayerEntity shooter : List.of(gunner, killer)) {
                int byShell = bleedOutGain(round, shooter, victims.get(next++), SparkDlcDeathReasons.POTION_SHELL);
                int byKnife = bleedOutGain(round, shooter, victims.get(next++), GameConstants.DeathReasons.KNIFE);
                check(byKnife - byShell == GameConstants.MONEY_PER_KILL, "a TR bleed-out pays " + shooter.getName()
                        .getString() + " the kill reward a knife bleed-out pays: " + byShell + " against " + byKnife);
            }
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * The Bomber's drone-kill bonus (owner 2026-12-14) judges by weapon: a victim who bleeds out of a bomb drone's
     * wound pays the real Bomber {@link BomberRules#DRONE_KILL_BONUS} more than a knife bleed-out does, and pays a
     * Wathe killer, who is no Bomber, nothing more.
     * 炸弹客的无人机击杀奖励（所有者 2026-12-14）按武器评判：因炸弹无人机的伤口流血而死，真正的炸弹客比刀伤流血致死多得
     * {@link BomberRules#DRONE_KILL_BONUS}；不是炸弹客的 Wathe 杀手则不多得。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aDroneWoundThatBleedsOutPaysTheBomberItsBonus(TestContext context) {
        Round round = new Round(context, "drone_reward");
        try {
            ServerPlayerEntity bomber = round.player("bomber", Noellesroles.BOMBER, 0);
            ServerPlayerEntity killer = round.player("killer", WatheRoles.KILLER, 2);
            List<ServerPlayerEntity> victims = new ArrayList<>();
            for (int index = 0; index < 4; index++) {
                victims.add(round.player("victim" + index, WatheRoles.CIVILIAN, 4 + 2 * index));
            }
            ServerPlayerEntity carrier = round.player("carrier", WatheRoles.CIVILIAN, 12);
            round.player("spare", WatheRoles.CIVILIAN, 14);
            round.begin();
            int next = 0;
            int bomberByDrone = 0;
            for (ServerPlayerEntity pilot : List.of(bomber, killer)) {
                int byDrone = bleedOutGain(round, pilot, victims.get(next++), SparkDlcDeathReasons.DRONE_EXPLOSION);
                int byKnife = bleedOutGain(round, pilot, victims.get(next++), GameConstants.DeathReasons.KNIFE);
                int bonus = pilot == bomber ? BomberRules.DRONE_KILL_BONUS : 0;
                check(byDrone - byKnife == bonus, "a drone bleed-out pays " + pilot.getName().getString() + " "
                        + bonus + " more than a knife bleed-out: " + byDrone + " against " + byKnife);
                if (pilot == bomber) {
                    bomberByDrone = byDrone;
                }
            }
            // A carrier of the Bomber's own bomb who bleeds out of his drone wound pays no NoellesRoles carrier
            // bounty on top, as when the drone used the bomb reason.
            // 带着炸弹客自己炸弹的人因其无人机伤口流血而死，不额外付 NoellesRoles 的携弹者赏金，与无人机使用炸弹死因时相同。
            check(BomberTrapService.tryAttachTimedBomb(carrier, bomber.getUuid()), "the carrier gets the Bomber's bomb");
            int byDroneCarrier = bleedOutGain(round, bomber, carrier, SparkDlcDeathReasons.DRONE_EXPLOSION);
            check(byDroneCarrier == bomberByDrone, "a bleeding carrier pays the Bomber no carrier bounty: "
                    + byDroneCarrier + " against " + bomberByDrone);
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * What {@code shooter}'s purse gains when {@code victim} bleeds out of the shooter's wound of {@code reason}.
     * {@code victim} 因 {@code shooter} 以 {@code reason} 造成的伤口流血而死时，{@code shooter} 的余额增加多少。
     */
    private static int bleedOutGain(Round round, ServerPlayerEntity shooter, ServerPlayerEntity victim,
                                    Identifier reason) {
        PlayerShopComponent purse = PlayerShopComponent.KEY.get(shooter);
        round.wound(shooter, victim, reason);
        int before = purse.getBalance();
        round.bleedOut(victim);
        DeathCause cause = DeathCause.last(victim);
        check(cause != null && cause.kind() == DeathCause.Kind.BLED_OUT && reason.equals(cause.weapon())
                && cause.attacker() == shooter, "the victim bled out of the shooter's wound: " + cause);
        return purse.getBalance() - before;
    }

    /**
     * A faked running health-mode round around players made by the test; {@link #restore} puts everything back.
     * 围绕测试所建玩家伪造的进行中血量模式对局；{@link #restore} 会恢复一切。
     */
    private static final class Round {
        final TestContext context;
        final ServerWorld world;
        final GameWorldComponent game;
        final HealthModeComponent mode;
        final String name;
        final List<ServerPlayerEntity> players = new ArrayList<>();
        private final GameWorldComponent.GameStatus statusBefore;
        private final boolean modeBefore;

        Round(TestContext context, String name) {
            this.context = context;
            this.name = name;
            world = context.getWorld();
            game = GameWorldComponent.KEY.get(world);
            mode = HealthModeComponent.KEY.get(world.getServer().getScoreboard());
            statusBefore = game.getGameStatus();
            modeBefore = mode.isEnabled();
            // See BodyDamageGameTest.Round. / 见 BodyDamageGameTest.Round。
            if (statusBefore == GameWorldComponent.GameStatus.STOPPING && game.getRoles().isEmpty()) {
                game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
            }
            check(!game.isRunning(), "no round runs when a test starts: " + statusBefore);
        }

        /** A new online player in the world, with {@code role}, {@code east} blocks east. / 一名新的在线玩家。 */
        ServerPlayerEntity player(String who, Role role, int east) {
            UUID uuid = UUID.nameUUIDFromBytes(("sparkdlc-gametest-death-cause-" + name + "-" + who)
                    .getBytes(StandardCharsets.UTF_8));
            ServerPlayerEntity player = new ServerPlayerEntity(world.getServer(), world,
                    new GameProfile(uuid, name + "_" + who), SyncedClientOptions.createDefault());
            new CapturingNetworkHandler(player);
            player.setPosition(Vec3d.ofBottomCenter(context.getAbsolutePos(new BlockPos(1 + east, 2, 1))));
            player.changeGameMode(GameMode.SURVIVAL);
            world.onPlayerConnected(player);
            onlinePlayers(world).put(uuid, player);
            game.addRole(player, role);
            players.add(player);
            return player;
        }

        void begin() {
            mode.setEnabled(true);
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            for (ServerPlayerEntity player : players) {
                check(GameFunctions.isPlayerPlayingAndAlive(player),
                        "the faked round counts " + player.getNameForScoreboard() + " as alive");
            }
        }

        /**
         * A 7-point chest hit by {@code attacker} on {@code victim}, struck through the entry point, which the victim
         * survives with 15 of 85. / {@code attacker} 对 {@code victim} 胸部的一次 7 点受击，经入口出手，受害者以 85 中的 15 点承受住。
         */
        AttackOutcome strike(ServerPlayerEntity attacker, ServerPlayerEntity victim, Identifier reason) {
            BodyHit hit = BodyHit.of(victim, world.getDamageSources().playerAttack(attacker), attacker, reason)
                    .on(EnumSet.of(BodyPart.CHEST), 7.0F)
                    .build();
            return Attacks.strike(hit, () -> GameFunctions.killPlayer(victim, true, attacker, reason));
        }

        /** {@link #strike} that only wounds, then {@link #roll}. / 只造成伤势的 {@link #strike}，随后 {@link #roll}。 */
        void wound(ServerPlayerEntity attacker, ServerPlayerEntity victim, Identifier reason) {
            AttackOutcome outcome = strike(attacker, victim, reason);
            check(outcome == AttackOutcome.WOUNDED, "the hit only wounds: " + outcome);
            roll(attacker, victim, reason);
        }

        /**
         * Rolls the wounds of this tick: 70 points on the chest bleed whatever the roll, credited to the attacker, a
         * wound of {@code reason}. / 对本刻的伤口掷骰：胸部 70 点无论掷骰结果如何都会出血，记在攻击者名下，起因为 {@code reason}。
         */
        void roll(ServerPlayerEntity attacker, ServerPlayerEntity victim, Identifier reason) {
            BodyConditionService.settleWounds();
            BodyConditionComponent condition = BodyConditionComponent.KEY.get(victim);
            check(condition.isBleeding(BodyPart.CHEST) && attacker.getUuid().equals(condition.credit(BodyPart.CHEST))
                            && reason.equals(condition.cause(BodyPart.CHEST)),
                    "the chest bleeds, credited to the attacker, a wound of " + reason);
        }

        /** Leaves the chest at 1 and ticks the victim's conditions until a bleed tick has run. / 让胸部只剩 1 并推进伤病状态。 */
        void bleedOut(ServerPlayerEntity victim) {
            BodyConditionComponent condition = BodyConditionComponent.KEY.get(victim);
            BodyHealthComponent.KEY.get(victim).setHealth(BodyPart.CHEST, 1);
            int interval = BodyConditionRules.bleedInterval(condition.bleedingTier(BodyPart.CHEST));
            for (int tick = 0; tick < interval && GameFunctions.isPlayerPlayingAndAlive(victim); tick++) {
                BodyConditionService.tick(victim);
            }
        }

        List<TranslatableTextContent> messages(ServerPlayerEntity player) {
            return ((CapturingNetworkHandler) player.networkHandler).messages;
        }

        int count(ServerPlayerEntity player, String key) {
            return (int) messages(player).stream().filter(message -> key.equals(message.getKey())).count();
        }

        void restore() {
            Map<UUID, ServerPlayerEntity> online = onlinePlayers(world);
            for (ServerPlayerEntity player : players) {
                ResetPlayer.EVENT.invoker().onReset(player);
            }
            if (game.getGameStatus() != statusBefore) {
                game.setGameStatus(statusBefore);
            }
            for (ServerPlayerEntity player : players) {
                UUID uuid = player.getUuid();
                BodyConditionService.reset(player);
                BodyHealthComponent.KEY.get(player).restoreAll();
                game.getRoles().remove(uuid);
                game.getGameProfiles().remove(uuid);
                ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().remove(uuid);
                world.getEntitiesByClass(PlayerBodyEntity.class, new Box(player.getPos(), player.getPos()).expand(16.0),
                        corpse -> uuid.equals(corpse.getPlayerUuid())).forEach(Entity::discard);
                world.getEntitiesByClass(ItemEntity.class, new Box(player.getPos(), player.getPos()).expand(16.0),
                        item -> true).forEach(Entity::discard);
                online.remove(uuid, player);
                world.removePlayer(player, Entity.RemovalReason.DISCARDED);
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

    /**
     * Sends nothing, but keeps the translatable chat and action-bar messages the player was sent.
     * 不发送任何数据，但保留发给该玩家的可翻译聊天与动作栏消息。
     */
    private static final class CapturingNetworkHandler extends ServerPlayNetworkHandler {
        final List<TranslatableTextContent> messages = new ArrayList<>();

        CapturingNetworkHandler(ServerPlayerEntity player) {
            super(player.getServer(), new ClientConnection(NetworkSide.CLIENTBOUND), player,
                    ConnectedClientData.createDefault(player.getGameProfile(), false));
        }

        @Override
        public void send(Packet<?> packet, @Nullable PacketCallbacks callbacks) {
            if (packet instanceof GameMessageS2CPacket message
                    && message.content().getContent() instanceof TranslatableTextContent text) {
                messages.add(text);
            }
        }
    }

    private static void check(boolean condition, String what) {
        if (!condition) {
            throw new GameTestException(what);
        }
    }
}
