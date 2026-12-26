package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.attack.api.AttackOutcome;
import dev.caecorthus.sparkdlc.attack.api.AttackScope;
import dev.caecorthus.sparkdlc.attack.api.Attacks;
import dev.caecorthus.sparkdlc.attack.api.Protections;
import dev.caecorthus.sparkdlc.cooldown.api.AdminCooldownClear;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.faction.target.PlayerAffectGuard;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionComponent;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionRules;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionService;
import dev.caecorthus.sparkdlc.health.medical.MedicalEffects;
import dev.caecorthus.sparkdlc.item.rope.RopeStrangleService;
import dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor;
import dev.caecorthus.sparkdlc.role.civilian.barbarian.BarbarianProtection;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.DecreeMurderProtection;
import dev.caecorthus.sparkdlc.role.civilian.guardianangel.GuardianAngelEffects;
import dev.caecorthus.sparkdlc.role.civilian.hanna.HannaFloatService;
import dev.caecorthus.sparkdlc.role.civilian.judge.JudgeKillAttribution;
import dev.caecorthus.sparkdlc.role.civilian.knight.duel.KnightDuelInterference;
import dev.caecorthus.sparkdlc.role.civilian.knight.duel.KnightDuelWorldComponent;
import dev.caecorthus.sparkdlc.role.civilian.piggod.PigGodFeatureService;
import dev.caecorthus.sparkdlc.role.killer.hunter.HunterPlayerComponent;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.combat.RivalBladeEvasion;
import dev.caecorthus.sparkdlc.role.killer.catkiller.CatKillerProtection;
import dev.caecorthus.sparkdlc.role.killer.remiliaservant.RemiliaServantProtection;
import dev.caecorthus.sparkdlc.role.neutral.furandoru.FurandoruProtection;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostProtection;
import dev.caecorthus.sparkdlc.role.killer.blackraven.crow.hit.BlackRavenCrowTargets;
import dev.caecorthus.sparkdlc.role.killer.hiro.returning.HiroReturnComponent;
import dev.caecorthus.sparkdlc.role.killer.dio.DioCarnival;
import dev.caecorthus.sparkdlc.role.killer.hiro.returning.HiroReturnService;
import dev.caecorthus.sparkdlc.role.killer.specter.SpecterOtherworldService;
import dev.caecorthus.sparkdlc.role.neutral.ferryman.FerrymanPardonService;
import dev.caecorthus.sparkdlc.role.neutral.ferryman.FerrymanPlayerComponent;
import dev.caecorthus.sparkdlc.role.neutral.fiend.FiendImmunityService;
import dev.caecorthus.sparkdlc.role.neutral.jester.JesterMomentService;
import dev.caecorthus.sparkdlc.trait.global.StandsFirmService;
import dev.caecorthus.sparkdlc.trait.killer.escape.LastEscapeService;
import dev.caecorthus.sparkdlc.util.ExactItemCooldowns;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.api.event.RoleAssigned;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerPoisonComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheItems;
import dev.doctor4t.wathe.util.ShopUtils;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.loader.impl.launch.FabricLauncherBase;
import net.minecraft.entity.Entity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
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
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import org.agmas.noellesroles.ModItems;
import org.agmas.noellesroles.Noellesroles;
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
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The immunity stage written once (2026-12-03, mode parity): the registry's immunity order is the real classic order of
 * the kill hooks (read from the class Mixin produces), and owner ruling 3 ("这个也改") in both damage modes: Hiro's
 * Return fires on an attack before any shield is spent; a third party's attack on a shielded duelist is punished; the
 * Charon's pardon holds a lethal attack before the shields and its replay asks only the protections after it. Also
 * owner ruling 5 for the duel (a third party's wound that bleeds the Knight's target out steals it), the Rope's attack
 * passing shields in both modes, and a self-check of the immunity fixtures of the parity test in both modes.
 *
 * <p>The harness is that of {@code AttackCoreGameTest}: fresh server players that never join, a faked running round,
 * and a {@code finally} that puts every global back.</p>
 *
 * 只写一次的免疫阶段（2026-12-03，模式互通）：登记表中的免疫顺序就是原模式各击杀钩子的真实顺序（从 Mixin 实际生成的类中读出），
 * 以及两种伤害模式下的所有者裁决 3（「这个也改」）：希罗的死亡回归在任何护盾被消耗之前因攻击触发；第三方对带盾决斗者的攻击会受罚；
 * 卡戎的宽恕在护盾之前扣住致命攻击，其重放只询问排在它之后的保护。另有决斗的所有者裁决 5（第三方的伤口让骑士的决斗目标流血而死即算
 * 抢走目标）、绳索的攻击在两种模式下都穿过护盾，以及对照测试中各免疫夹具在两种模式下的自检。
 *
 * <p>测试支架沿用 {@code AttackCoreGameTest}：从未加入的新建服务端玩家、伪造的进行中对局，以及在 {@code finally} 中把所有全局状态
 * 恢复原状。</p>
 */
public final class ImmunityParityGameTest implements FabricGameTest {
    /** Watched (attacker, target) pairs of the counting policy, with the asks counted. / 计数策略关注的（攻击者、目标）对及询问次数。 */
    private static final Map<UUID, int[]> VETO_ASKS = new ConcurrentHashMap<>();
    private static boolean countingPolicyRegistered;

    /**
     * The registry's immunities are in the real classic order: the expected list, and the HEAD hooks of the immunities
     * in the body of Wathe's {@code killPlayer} called in that same order (read from the class Mixin produces). The two
     * wraps come first, the traits' (Last Escape, 2000) outside the Judge's (500), as the attack core's test reads.
     * 登记表中的免疫按原模式的真实顺序排列：预期的列表，以及 Wathe {@code killPlayer} 方法体中各免疫的 HEAD 钩子以同一顺序被调用
     * （从 Mixin 实际生成的类中读出）。两层包装在前，词条的（脱险，2000）在法官的（500）之外，与攻击核心的测试读出的一致。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theImmunitiesAreAskedInTheRealClassicOrder(TestContext context) throws IOException {
        List<Identifier> expected = List.of(LastEscapeService.WINDOW_PROTECTION,
                JudgeKillAttribution.SENTENCE_PROTECTION, HiroReturnService.RETURN_PROTECTION,
                PlayerAffectGuard.PROTECTION, JesterMomentService.FAKE_CORPSE_PROTECTION,
                KnightDuelInterference.PROTECTION, BlackRavenCrowTargets.KILL_LINK_PROTECTION,
                RopeStrangleService.INTERRUPT_PROTECTION, SpecterOtherworldService.TARGET_VOID_PROTECTION,
                DioCarnival.SAVE_PROTECTION, FiendImmunityService.DORMANT_PROTECTION, FerrymanPardonService.PARDON_PROTECTION,
                HannaFloatService.INTERRUPT_PROTECTION, JesterMomentService.STASIS_PROTECTION,
                StandsFirmService.PROTECTION, PigGodFeatureService.CHASE_FREEZE_PROTECTION,
                RivalBladeEvasion.PROTECTION, CatKillerProtection.PROTECTION,
                RemiliaServantProtection.PROTECTION, FurandoruProtection.PROTECTION,
                SackGhostProtection.PROTECTION, BarbarianProtection.PROTECTION,
                DecreeMurderProtection.PROTECTION,
                MedicalEffects.RESISTANCE_PROTECTION);
        List<Identifier> registered = Protections.ids(AttackScope.Stage.IMMUNITIES).stream()
                .filter(id -> id.getNamespace().equals("sparkdlc")).toList();
        check(registered.equals(expected), "the immunities in the real classic order: " + registered);

        String name = "dev.doctor4t.wathe.game.GameFunctions";
        byte[] preMixin = FabricLauncherBase.getLauncher().getClassByteArray(name, true);
        byte[] applied = ((IMixinTransformer) MixinEnvironment.getCurrentEnvironment().getActiveTransformer())
                .transformClassBytes(name, name, preMixin);
        ClassNode node = new ClassNode();
        new ClassReader(applied).accept(node, 0);
        List<String> body = null;
        for (MethodNode method : node.methods) {
            List<String> calls = new ArrayList<>();
            for (AbstractInsnNode insn : method.instructions) {
                if (insn instanceof MethodInsnNode call && call.owner.equals(node.name)
                        && call.name.contains("$sparkdlc$")) {
                    calls.add(call.name.substring(call.name.indexOf("$sparkdlc$") + 1));
                }
            }
            if (calls.contains("sparkdlc$protectDormantFiend")) {
                check(body == null, "one killPlayer body calls the Fiend's hook");
                body = calls;
            }
        }
        check(body != null, "the killPlayer body is there");
        // The HEAD hooks of immunities 3 to 11 (Dio's 9a among them), in the registry's order (the later ones are KillPlayer.BEFORE listeners,
        // Hanna's ahead of the default phase). / 第 3 至 11 项免疫的 HEAD 钩子，按登记表的顺序（其后各项是 KillPlayer.BEFORE
        // 监听，汉娜的位于默认阶段之前）。
        List<String> hooks = List.of("sparkdlc$returnOnAttack", "sparkdlc$guardPlayerAttributedDeath",
                "sparkdlc$jesterFakeDeathImmunity", "sparkdlc$punishDuelInterference",
                "sparkdlc$endSubstitutedCrowSession", "sparkdlc$interruptRopeStrangle",
                "sparkdlc$blockOtherworldKillOnInvalidTarget", "sparkdlc$startFinalCarnivalInsteadOfDying",
                "sparkdlc$protectDormantFiend",
                "sparkdlc$holdCharonKill");
        int previous = -1;
        for (String hook : hooks) {
            int at = body.indexOf(hook);
            check(at >= 0 && at == body.lastIndexOf(hook), hook + " is called once in the killPlayer body: " + body);
            check(at > previous, hook + " runs after the hook before it in the registry: " + body);
            previous = at;
        }
        context.complete();
    }

    /**
     * Owner ruling 3, Hiro: an attack by a player during her window fires the Return before any shield is spent, in
     * both modes: the attack is blocked, her Guardian Angel's shield is still on, the pool is whole and the window is
     * closed. On the pool a wound fires it as a kill attempt does in classic mode.
     * 所有者裁决 3，希罗：窗口期内玩家的攻击在两种模式下都会在任何护盾被消耗之前触发回归：攻击被挡下，她的守护天使护盾仍在，血量池完好，
     * 窗口关闭。在血量池上，一次伤势与原模式下的一次击杀尝试一样会触发回归。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void hirosReturnFiresBeforeAnyShieldInBothModes(TestContext context) {
        for (boolean pool : new boolean[]{false, true}) {
            Round round = new Round(context, "hiro_" + pool);
            try {
                round.begin(pool, WatheRoles.KILLER, SparkDlcRoles.nikaidoHiro());
                ServerPlayerEntity hiro = round.victim;
                HiroReturnComponent window = HiroReturnComponent.KEY.get(hiro);
                window.openWindow(round.world.getTime() + 300, HiroReturnComponent.RecordPoint.of(hiro));
                shield(hiro);
                AttackOutcome outcome = Attacks.strike(round.knife(hiro, 7.0F), round.kill(hiro));
                check(outcome == AttackOutcome.ABSORBED, mode(pool) + "the Return blocks the attack: " + outcome);
                check(shielded(hiro), mode(pool) + "her shield is not spent");
                check(GameFunctions.isPlayerPlayingAndAlive(hiro) && round.wholePool(hiro),
                        mode(pool) + "she lives, her pool whole");
                check(!window.isWindowActive(round.world.getTime()), mode(pool) + "the Return closed the window");
            } finally {
                round.restore();
            }
        }
        context.complete();
    }

    /**
     * Owner ruling 3, the Knight's duel: a third party's attack on a duelist whose Guardian Angel's shield then takes it
     * is punished in both modes: the third party dies of duel interference, the shield is spent, the duelist lives and
     * so does the Knight.
     * 所有者裁决 3，骑士决斗：第三方对决斗者的攻击随后被其守护天使护盾接下，在两种模式下都会受罚：第三方死于决斗干扰，护盾被消耗，
     * 决斗者存活，骑士也存活。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aThirdPartysAttackOnAShieldedDuelistIsPunishedInBothModes(TestContext context) {
        for (boolean pool : new boolean[]{false, true}) {
            Round round = new Round(context, "duel_" + pool);
            try {
                round.begin(pool, WatheRoles.KILLER, WatheRoles.CIVILIAN);
                round.game.addRole(round.third, SparkDlcRoles.knight());
                duel(round.world, "begin", new Class<?>[]{UUID.class, UUID.class, long.class},
                        round.third.getUuid(), round.victim.getUuid(), round.world.getTime() + 200);
                shield(round.victim);
                AttackOutcome outcome = Attacks.strike(round.knife(round.victim, 7.0F), round.kill(round.victim));
                check(outcome == AttackOutcome.ABSORBED && !shielded(round.victim),
                        mode(pool) + "the shield takes the attack and is spent: " + outcome);
                check(!GameFunctions.isPlayerPlayingAndAlive(round.attacker),
                        mode(pool) + "the third party is punished all the same");
                check(GameFunctions.isPlayerPlayingAndAlive(round.victim)
                                && GameFunctions.isPlayerPlayingAndAlive(round.third),
                        mode(pool) + "the duelist and the Knight live");
            } finally {
                duel(round.world, "clearState", new Class<?>[0]);
                round.restore();
            }
        }
        context.complete();
    }

    /**
     * Owner ruling 5 for the duel (health mode): a civilian third party's knife wound on the Knight's target is punished
     * at once, and when the target later bleeds out of it the death counts as that knife's kill by that player: the
     * Knight dies of a stolen target, as for a knife kill in classic mode.
     * 决斗的所有者裁决 5（血量模式）：平民第三方对骑士决斗目标造成的小刀伤口会立即受罚；目标随后因此流血而死时，这次死亡算作该玩家那把
     * 小刀的击杀：骑士因目标被抢而死，与原模式下的小刀击杀相同。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aThirdPartysWoundThatBleedsOutTheTargetStealsIt(TestContext context) {
        Round round = new Round(context, "duel_bleed");
        Map<UUID, ServerPlayerEntity> online = onlinePlayers(round.world);
        try {
            round.begin(true, WatheRoles.CIVILIAN, WatheRoles.CIVILIAN);
            ServerPlayerEntity knight = round.third;
            ServerPlayerEntity target = round.victim;
            ServerPlayerEntity thirdParty = round.attacker;
            round.game.addRole(knight, SparkDlcRoles.knight());
            // The Knight is looked up in the world when his target is stolen. / 目标被抢时在世界中查找骑士。
            round.join(knight);
            online.put(thirdParty.getUuid(), thirdParty);
            duel(round.world, "begin", new Class<?>[]{UUID.class, UUID.class, long.class},
                    knight.getUuid(), target.getUuid(), round.world.getTime() + 400);
            AttackOutcome outcome = Attacks.strike(round.knife(target, 7.0F), round.kill(target));
            check(outcome == AttackOutcome.WOUNDED, "the stab wounds the target: " + outcome);
            check(!GameFunctions.isPlayerPlayingAndAlive(thirdParty), "the third party is punished at once");
            check(GameFunctions.isPlayerPlayingAndAlive(knight), "the Knight lives while the target does");
            BodyConditionService.settleWounds();
            BodyConditionComponent condition = BodyConditionComponent.KEY.get(target);
            check(condition.isBleeding(BodyPart.CHEST)
                            && thirdParty.getUuid().equals(condition.credit(BodyPart.CHEST)),
                    "the target bleeds from the third party's knife");
            BodyHealthComponent.KEY.get(target).setHealth(BodyPart.CHEST, 1);
            int interval = BodyConditionRules.bleedInterval(condition.bleedingTier(BodyPart.CHEST));
            for (int tick = 0; tick < interval && GameFunctions.isPlayerPlayingAndAlive(target); tick++) {
                BodyConditionService.tick(target);
            }
            check(!GameFunctions.isPlayerPlayingAndAlive(target), "the target bled out");
            check(!GameFunctions.isPlayerPlayingAndAlive(knight), "the Knight dies of a stolen target");
        } finally {
            online.remove(round.attacker.getUuid());
            duel(round.world, "clearState", new Class<?>[0]);
            round.restore();
        }
        context.complete();
    }

    /**
     * Owner ruling 3, the Charon: in both modes a lethal attack on a Charon whose Guardian Angel's shield is up is held
     * by the pardon before any shield (blocked, the shield still on, the window open); when the window runs out the held
     * attack replays: the shield, after the pardon, takes it now, while the faction veto, before the pardon, is not asked
     * again.
     * 所有者裁决 3，卡戎：两种模式下，针对守护天使护盾在身的卡戎的致命攻击都会先于任何护盾被宽恕扣住（挡下，护盾仍在，窗口开启）；窗口
     * 到期时重放被扣住的攻击：排在宽恕之后的护盾此刻接下它，而排在宽恕之前的阵营否决不会再被询问。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theCharonsPardonHoldsBeforeTheShieldsAndItsReplayAsksOnlyLaterOnes(TestContext context) {
        registerCountingPolicy();
        for (boolean pool : new boolean[]{false, true}) {
            Round round = new Round(context, "charon_" + pool);
            Map<UUID, ServerPlayerEntity> online = onlinePlayers(round.world);
            try {
                // The replay looks its killer up among the online players. / 重放在在线玩家中查找其凶手。
                online.put(round.attacker.getUuid(), round.attacker);
                round.begin(pool, WatheRoles.KILLER, SparkDlcRoles.ferryman());
                ServerPlayerEntity charon = round.victim;
                FerrymanPlayerComponent ferryman = FerrymanPlayerComponent.KEY.get(charon);
                ferryman.setCooldown(0);
                shield(charon);
                int[] asks = {0};
                VETO_ASKS.put(charon.getUuid(), asks);
                AttackOutcome outcome = Attacks.strike(round.knife(charon, 20.0F), round.kill(charon));
                check(outcome == AttackOutcome.ABSORBED && ferryman.isPardoning(),
                        mode(pool) + "the pardon holds the lethal attack: " + outcome);
                check(shielded(charon) && GameFunctions.isPlayerPlayingAndAlive(charon),
                        mode(pool) + "before any shield: the shield is still on");
                int asked = asks[0];
                check(asked >= 1, mode(pool) + "the faction veto was asked about the attack");
                expireWindow(charon, ferryman);
                check(!ferryman.isPardoning(), mode(pool) + "the window ran out");
                check(GameFunctions.isPlayerPlayingAndAlive(charon) && !shielded(charon),
                        mode(pool) + "the replay is taken by the shield after the pardon");
                check(asks[0] == asked, mode(pool) + "the replay asks no immunity before the pardon again: "
                        + asked + " then " + asks[0]);
            } finally {
                online.remove(round.attacker.getUuid());
                VETO_ASKS.remove(round.victim.getUuid());
                round.restore();
            }
        }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void tofanaOnAnExpiredPardonLetsTheAttackerAnswerTheCounterKill(TestContext context) {
        Round round = new Round(context, "held_tofana");
        Map<UUID, ServerPlayerEntity> online = onlinePlayers(round.world);
        try {
            online.put(round.attacker.getUuid(), round.attacker);
            round.begin(false, SparkDlcRoles.saint(), SparkDlcRoles.ferryman());
            FerrymanPlayerComponent charon = FerrymanPlayerComponent.KEY.get(round.victim);
            FerrymanPlayerComponent saint = FerrymanPlayerComponent.KEY.get(round.attacker);
            charon.setCooldown(0);
            saint.setCooldown(0);
            PlayerShopComponent.KEY.get(round.attacker).setBalance(75);
            round.victim.getInventory().setStack(4, SparkDlcItems.tofanaElixir().getDefaultStack());
            Attacks.strike(round.knife(round.victim, 20.0F), round.kill(round.victim));
            check(charon.isPardoning() && round.victim.getInventory().count(SparkDlcItems.tofanaElixir()) == 1,
                    "a held kill has not spent the elixir yet");
            expireWindow(round.victim, charon);
            check(GameFunctions.isPlayerPlayingAndAlive(round.victim)
                            && round.victim.getInventory().count(SparkDlcItems.tofanaElixir()) == 0,
                    "the Saint's knife, unlike her bullet, triggers Tofana on replay");
            check(saint.isPardoning() && FerrymanPardonService.onPress(round.attacker),
                    "the retaliation is a new kill the Saint can refuse immediately");
        } finally {
            online.remove(round.attacker.getUuid());
            round.restore();
        }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void saintPaysOnlyForAnAvailablePress(TestContext context) {
        Round round = new Round(context, "saint_press");
        try {
            round.begin(false, WatheRoles.KILLER, SparkDlcRoles.saint());
            ServerPlayerEntity saint = round.victim;
            RoleAssigned.EVENT.invoker().assignRole(saint, SparkDlcRoles.saint());
            check(ShopUtils.getShopEntriesForPlayer(saint).stream()
                    .noneMatch(entry -> entry.getActualStack().isOf(SparkDlcItems.holyFlash())), "no Holy Flash");
            FerrymanPlayerComponent skill = FerrymanPlayerComponent.KEY.get(saint);
            PlayerShopComponent purse = PlayerShopComponent.KEY.get(saint);
            purse.setBalance(75);
            check(skill.cooldownTicks() == 1200 && !FerrymanPardonService.onPress(saint)
                    && purse.getBalance() == 75, "60 s opening cooldown, no charge");
            skill.setCooldown(0);
            purse.setBalance(74);
            check(!FerrymanPardonService.onPress(saint) && skill.cooldownTicks() == 0 && purse.getBalance() == 74,
                    "cannot whiff on credit");
            purse.setBalance(75);
            check(!FerrymanPardonService.onPress(saint) && skill.cooldownTicks() == 600 && purse.getBalance() == 0,
                    "a whiff costs 75 and 30 seconds");
        } finally {
            round.restore();
        }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void saintCanRefuseDeathFromASecondPoisonNeedle(TestContext context) {
        for (boolean pool : new boolean[]{false, true}) {
            Round round = new Round(context, "needle_" + pool);
            try {
                round.begin(pool, Noellesroles.POISONER, SparkDlcRoles.saint());
                ServerPlayerEntity poisoner = round.attacker;
                round.join(poisoner);
                ServerPlayerEntity saint = round.victim;
                FerrymanPlayerComponent skill = FerrymanPlayerComponent.KEY.get(saint);
                skill.setCooldown(0);
                PlayerShopComponent.KEY.get(saint).setBalance(75);
                PlayerPoisonComponent poison = PlayerPoisonComponent.KEY.get(saint);
                poisoner.setStackInHand(Hand.MAIN_HAND, ModItems.POISON_NEEDLE.getDefaultStack());
                ModItems.POISON_NEEDLE.useOnEntity(poisoner.getMainHandStack(), poisoner, saint, Hand.MAIN_HAND);
                poison.serverTick();
                poisoner.setStackInHand(Hand.OFF_HAND, ModItems.CATALYST.getDefaultStack());
                ModItems.CATALYST.use(round.world, poisoner, Hand.OFF_HAND);
                ModItems.POISON_NEEDLE.useOnEntity(poisoner.getMainHandStack(), poisoner, saint, Hand.MAIN_HAND);
                check(poison.poisonTicks == 1, mode(pool) + "second needle brings poison down to one tick");
                // The second interaction and the key can reach the server before the same player tick.
                // 第二针和按键可能在同一次玩家刻之前到达服务端。
                boolean refused = FerrymanPardonService.onPress(saint);
                poison.serverTick();
                check(refused && GameFunctions.isPlayerPlayingAndAlive(saint) && !skill.isPardoning()
                                && PlayerShopComponent.KEY.get(saint).getBalance() == 0 && skill.cooldownTicks() == 90 * 20,
                        mode(pool) + "pressing on the second needle must refuse death, not pay for a whiff");
            } finally {
                round.restore();
            }
        }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void armedSaintRefusesOnlyALethalHitAndCountersItsWeapon(TestContext context) {
        for (boolean pool : new boolean[]{false, true}) {
            Round round = new Round(context, "saint_" + pool);
            try {
                round.begin(pool, WatheRoles.KILLER, SparkDlcRoles.saint());
                ServerPlayerEntity saint = round.victim;
                FerrymanPlayerComponent skill = FerrymanPlayerComponent.KEY.get(saint);
                skill.setCooldown(0);
                PlayerShopComponent purse = PlayerShopComponent.KEY.get(saint);
                purse.setBalance(100);
                saint.getInventory().setStack(3, WatheItems.REVOLVER.getDefaultStack());
                round.attacker.getInventory().setStack(0, WatheItems.KNIFE.getDefaultStack());
                if (pool) {
                    check(Attacks.strike(round.knife(saint, 0.1F), round.kill(saint)) == AttackOutcome.WOUNDED
                            && !skill.isPardoning(), "a scratch opens no window");
                }
                Attacks.strike(round.knife(saint, 20.0F), round.kill(saint));
                check(skill.pardonDeadlineTick() == round.world.getTime() + 30 && purse.getBalance() == 100,
                        mode(pool) + "the 1.5 s window alone costs nothing");
                round.attacker.getItemCooldownManager().set(WatheItems.KNIFE, 1200);
                round.attacker.getInventory().setStack(0, WatheItems.BAT.getDefaultStack());
                check(FerrymanPardonService.onPress(saint) && !skill.isPardoning() && !skill.hasPendingMark()
                        && skill.cooldownTicks() == 1800 && purse.getBalance() == 25,
                        mode(pool) + "75 coins, 90 seconds, no Charon mark");
                check(ExactItemCooldowns.remainingTicks(round.attacker, WatheItems.KNIFE) == 200
                        && !round.attacker.getItemCooldownManager().isCoolingDown(WatheItems.BAT),
                        "the original knife, not the new bat, cools for 10 s");
                HunterPlayerComponent root = HunterPlayerComponent.KEY.get(round.attacker);
                check(round.attacker.getStatusEffect(StatusEffects.GLOWING).getDuration() == 200, "10 s glow");
                for (int tick = 0; tick < 59; tick++) {
                    root.serverTick();
                }
                check(root.isRooted(), "still rooted after 59 ticks");
                root.serverTick();
                check(!root.isRooted(), "free after three seconds");
            } finally {
                AdminCooldownClear.beforeRemove(round.attacker, WatheItems.KNIFE);
                round.restore();
            }
        }
        context.complete();
    }

    /**
     * The Rope's attack ignores shields in both modes, one encoding ("不破盾"): in classic mode its kill goes through a
     * Guardian Angel's shield without spending it; on the pool its choke lands on the head, the shield still on.
     * 绳索的攻击在两种模式下都无视护盾，同一种写法（「不破盾」）：原模式下其击杀穿过守护天使护盾且不消耗它；在血量池上其勒颈落在头部，
     * 护盾仍在。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theRopesAttackPassesShieldsInBothModes(TestContext context) {
        for (boolean pool : new boolean[]{false, true}) {
            Round round = new Round(context, "rope_" + pool);
            try {
                round.begin(pool, WatheRoles.KILLER, WatheRoles.CIVILIAN);
                ServerPlayerEntity victim = round.victim;
                shield(victim);
                AttackOutcome outcome = RopeStrangleService.strike(round.attacker, victim,
                        () -> GameFunctions.killPlayer(victim, true, round.attacker, SparkDlcDeathReasons.STRANGLED));
                check(shielded(victim), mode(pool) + "the shield is not spent: " + outcome);
                if (pool) {
                    check(outcome == AttackOutcome.WOUNDED
                                    && BodyHealthComponent.KEY.get(victim).health(BodyPart.HEAD)
                                    < BodyPart.HEAD.maxHealth(),
                            "on the pool the choke lands on the head: " + outcome);
                } else {
                    check(outcome == AttackOutcome.LETHAL && !GameFunctions.isPlayerPlayingAndAlive(victim),
                            "in classic mode the strangle kills through the shield: " + outcome);
                }
            } finally {
                round.restore();
            }
        }
        context.complete();
    }

    private static String mode(boolean pool) {
        return pool ? "on the pool, " : "in classic mode, ";
    }

    private static void shield(ServerPlayerEntity player) {
        player.addStatusEffect(new StatusEffectInstance(GuardianAngelEffects.guardianShield(), 200));
        check(shielded(player), "the Guardian Angel's shield is on " + player.getNameForScoreboard());
    }

    private static boolean shielded(ServerPlayerEntity player) {
        return player.hasStatusEffect(GuardianAngelEffects.guardianShield());
    }

    /** Runs out the Charon's window now, as its tick does when the deadline is reached. / 立即让卡戎的窗口到期，与其刻在期限到达时所做的相同。 */
    private static void expireWindow(ServerPlayerEntity charon, FerrymanPlayerComponent ferryman) {
        try {
            Method resolve = FerrymanPardonService.class.getDeclaredMethod("resolveExpiredWindow",
                    ServerPlayerEntity.class, FerrymanPlayerComponent.class);
            resolve.setAccessible(true);
            resolve.invoke(null, charon, ferryman);
        } catch (java.lang.reflect.InvocationTargetException failure) {
            throw new GameTestException("the replay failed: " + failure.getCause());
        } catch (ReflectiveOperationException failure) {
            throw new GameTestException("cannot run the window out: " + failure);
        }
    }

    private static void duel(ServerWorld world, String method, Class<?>[] types, Object... arguments) {
        KnightDuelWorldComponent duel = KnightDuelWorldComponent.KEY.get(world);
        if (method.equals("clearState") && !duel.active()) {
            return;
        }
        try {
            Method call = KnightDuelWorldComponent.class.getDeclaredMethod(method, types);
            call.setAccessible(true);
            call.invoke(duel, arguments);
        } catch (ReflectiveOperationException failure) {
            throw new GameTestException("cannot " + method + " the duel: " + failure);
        }
    }

    /**
     * A player-affect policy that refuses nothing and counts the asks about a watched target, registered once through
     * the public API. / 一条什么都不拒绝、只为被关注的目标计数询问次数的玩家影响策略，经公开接口注册一次。
     */
    private static synchronized void registerCountingPolicy() {
        if (countingPolicyRegistered) {
            return;
        }
        countingPolicyRegistered = true;
        SparkFactionApi.registerPlayerAffectPolicy((actor, target, action, game) -> {
            int[] asks = VETO_ASKS.get(target.getUuid());
            if (asks != null) {
                asks[0]++;
            }
            return true;
        });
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
        private final GameWorldComponent.GameStatus statusBefore;
        private final boolean modeBefore;
        private final List<ServerPlayerEntity> joined = new ArrayList<>();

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
            if (statusBefore == GameWorldComponent.GameStatus.STOPPING && game.getRoles().isEmpty()) {
                game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
            }
        }

        void begin(boolean healthMode, Role attackerRole, Role victimRole) {
            mode.setEnabled(healthMode);
            game.addRole(attacker, attackerRole);
            game.addRole(victim, victimRole);
            game.addRole(third, WatheRoles.CIVILIAN);
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            check(GameFunctions.isPlayerPlayingAndAlive(victim) && GameFunctions.isPlayerPlayingAndAlive(attacker),
                    "the faked round counts the players as alive");
        }

        /** Puts {@code player} in the world, until {@link #restore}. / 让 {@code player} 进入世界，直到 {@link #restore}。 */
        void join(ServerPlayerEntity player) {
            check(world.spawnEntity(player) && world.getEntityById(player.getId()) == player,
                    player.getNameForScoreboard() + " is in the world");
            joined.add(player);
        }

        /** A knife hit by the attacker on the chest of {@code target}. / 攻击者对 {@code target} 胸部的一次小刀受击。 */
        BodyHit knife(ServerPlayerEntity target, float amount) {
            return BodyHit.of(target, world.getDamageSources().playerAttack(attacker), attacker,
                    GameConstants.DeathReasons.KNIFE).on(EnumSet.of(BodyPart.CHEST), amount).build();
        }

        /** The attacker's knife kill call on {@code target}. / 攻击者对 {@code target} 的小刀击杀调用。 */
        Runnable kill(ServerPlayerEntity target) {
            return () -> GameFunctions.killPlayer(target, true, attacker, GameConstants.DeathReasons.KNIFE);
        }

        boolean wholePool(ServerPlayerEntity player) {
            BodyHealthComponent pool = BodyHealthComponent.KEY.get(player);
            for (BodyPart part : BodyPart.values()) {
                if (pool.health(part) != part.maxHealth()) {
                    return false;
                }
            }
            return true;
        }

        void restore() {
            for (ServerPlayerEntity player : List.of(attacker, victim, third)) {
                BodyConditionService.reset(player);
                BodyHealthComponent.KEY.get(player).restoreAll();
                player.removeStatusEffect(GuardianAngelEffects.guardianShield());
                FerrymanPlayerComponent ferryman = FerrymanPlayerComponent.KEY.get(player);
                if (ferryman.isPardoning()) {
                    ferryman.closePardon();
                }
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
            for (ServerPlayerEntity player : joined) {
                player.remove(Entity.RemovalReason.DISCARDED);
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
        UUID uuid = UUID.nameUUIDFromBytes(("sparkdlc-gametest-immunity-parity-" + name)
                .getBytes(StandardCharsets.UTF_8));
        ServerPlayerEntity player = new ServerPlayerEntity(world.getServer(), world,
                new GameProfile(uuid, name.length() > 16 ? name.substring(0, 16) : name),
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
