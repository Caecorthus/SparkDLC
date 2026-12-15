package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.attack.api.AttackOutcome;
import dev.caecorthus.sparkdlc.attack.api.Attacks;
import dev.caecorthus.sparkdlc.attack.api.DeathCause;
import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesTaotieSeekerBridge;
import dev.caecorthus.sparkdlc.component.AntiFastRoundComponent;
import dev.caecorthus.sparkdlc.component.WitchPlayerComponent;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionService;
import dev.caecorthus.sparkdlc.item.tofana.TofanaProtectionService;
import dev.caecorthus.sparkdlc.item.tofana.TofanaRules;
import dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor;
import dev.caecorthus.sparkdlc.role.civilian.apprentice.ApprenticePlayerComponent;
import dev.caecorthus.sparkdlc.role.civilian.apprentice.abilities.mightyforce.MightyForceAbility;
import dev.caecorthus.sparkdlc.role.civilian.apprentice.abilities.mightyforce.MightyForceCombatService;
import dev.caecorthus.sparkdlc.role.civilian.sherry.SherryComponent;
import dev.caecorthus.sparkdlc.role.killer.magician.MagicianPlaybackEntity;
import dev.caecorthus.sparkdlc.role.killer.sackghost.GhostArt;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostComponent;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostComponent.Counter;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostEscape;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostFormComponent;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostForms;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostRealmService;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostRules;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostService;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostVictimComponent;
import dev.caecorthus.sparkdlc.role.killer.specter.SpecterOtherworldComponent;
import dev.caecorthus.sparkdlc.role.neutral.lonewalker.LoneWalkerMomentDriver;
import dev.caecorthus.sparkdlc.role.neutral.lonewalker.LoneWalkerRules;
import dev.caecorthus.sparkdlc.role.neutral.lonewalker.RefugeeComponent;
import dev.caecorthus.sparkdlc.round.revive.FinalDeaths;
import dev.caecorthus.sparkdlc.skill.api.DirectSkillTargeting;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.trait.civilian.laststand.LastStandService;
import dev.caecorthus.sparkdlc.trait.civilian.laststand.LastStandTrait;
import dev.caecorthus.sparkdlc.trait.component.TraitWorldComponent;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.GameTimeComponent;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.MapVariablesWorldComponent;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheItems;
import dev.doctor4t.wathe.util.GunShootPayload;
import dev.doctor4t.wathe.util.KnifeStabPayload;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.fabric.api.networking.v1.PacketSender;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.PacketCallbacks;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.SyncedClientOptions;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.PlayerManager;
import net.minecraft.server.network.ConnectedClientData;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.assassin.AssassinPlayerComponent;
import org.agmas.noellesroles.packet.AssassinGuessRoleC2SPacket;
import org.agmas.noellesroles.taotie.SwallowedPlayerComponent;
import org.agmas.noellesroles.taotie.TaotiePlayerComponent;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * What reaches the Sack Ghost through its two untouchable forms (owner 2026-12-09), and the Sack Ghost across the
 * Lone Walker Moment's rewind:
 * <ul>
 * <li>the Loose End of Last Stand's Final Moment, whatever weapon it attacks with (any way Wathe counts as able to
 * kill; never a bare fist), kills the realm ghost and the shade; a Loose End outside a Final Moment, a Lone Walker in
 * its Moment and everybody else do not;</li>
 * <li>the Mighty Force kills the realm ghost (the substitute death does not answer) and not the shade, and judges the
 * ghost as a killer;</li>
 * <li>the Tofana elixir's retaliation: answered by the substitute death outside the realm, never in the realm form;</li>
 * <li>a Taotie cannot swallow either form, and a realm ends when its ghost is swallowed all the same;</li>
 * <li>the realm's verdict on a holder of Last Stand and on a Final Moment Loose End;</li>
 * <li>the rewind: an open realm is interrupted, a ghost killed in the Moment comes back as it was, an execution inside
 * the Moment is undone, and no cooldown gets shorter.</li>
 * </ul>
 * Every test fakes an ACTIVE round, runs inside one game-test call (it drives the ticks itself) and puts everything
 * back.
 *
 * 能穿过布袋鬼两种不可触碰形态的东西（所有者 2026-12-09），以及布袋鬼与孤行者时刻回溯的关系：背水一战终局时刻的亡命徒无论用什么
 * 武器（凡是 Wathe 判定能造成击杀的方式；空手不算）都能杀死里世界鬼形态与鬼影，终局时刻之外的亡命徒、时刻中的孤行者以及其他任何人都不能；巨力能杀死里世界鬼形态（替死不作答）
 * 但碰不到鬼影，并把布袋鬼判为杀手；托法娜仙液的反噬在里世界之外由替死接下，在里世界鬼形态下则不然；饕餮吞不下任何一种形态，而
 * 布袋鬼一旦被吞，里世界照样结束；里世界判决对背水一战持有者与终局时刻亡命徒的处理；回溯：开启中的里世界被中断，时刻中被杀的布袋鬼
 * 原样归来，时刻内的处决被撤销，任何冷却都不会变短。每个测试都伪造一局 ACTIVE 对局，在一次游戏测试调用内完成（自行驱动 tick），并
 * 还原一切。
 */
public final class SackGhostCountersGameTest implements FabricGameTest {
    private static final Identifier KNIFE = GameConstants.DeathReasons.KNIFE;
    private static final Identifier GUN = GameConstants.DeathReasons.GUN;
    private static final boolean[] MODES = {false, true};

    /** Exercise Noelle's receiver, including the selection gate and both death interceptors.
     * 走刺客原版收包流程，覆盖选人、里世界免伤与替死三层判断。 */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void assassinationBypassesRealmAndReadySubstitute(TestContext context) {
        for (boolean pool : MODES) {
            for (boolean realm : MODES) {
                Stage stage = new Stage(context, pool);
                try {
                    String suffix = tag(pool) + tag(realm);
                    ServerPlayerEntity ghost = stage.ghost("ag_g" + suffix, 3, 0, 0);
                    ServerPlayerEntity assassin = stage.join("ag_a" + suffix, Noellesroles.ASSASSIN, 1.5, 0);
                    stage.join("ag_c" + suffix, WatheRoles.CIVILIAN, 0, 2);
                    AssassinPlayerComponent guesses = AssassinPlayerComponent.KEY.get(assassin);
                    guesses.reset();
                    guesses.setMaxGuesses(12);
                    guesses.setCooldown(0);
                    check(guesses.canGuess(), "the Assassin is ready");
                    if (realm) SackGhostRealmService.tryOpen(ghost);
                    check(SackGhostRealmService.isOpen(ghost) == realm, "expected realm state");
                    check(DirectSkillTargeting.allows(assassin, ghost) != realm
                                    && DirectSkillTargeting.allows(assassin, ghost, DirectSkillTargeting.Selection.VERDICT),
                            "the realm still blocks ordinary targeting, but permits guesses");
                    MagicianPlaybackEntity body = SackGhostRealmService.body(ghost);
                    int before = guesses.getGuessesRemaining();
                    AssassinGuessRoleC2SPacket packet = new AssassinGuessRoleC2SPacket(
                            ghost.getUuid(), SparkDlcRoles.sackGhost().identifier());
                    invokeStatic(Noellesroles.class, "lambda$registerPackets$6",
                            new Class<?>[]{AssassinGuessRoleC2SPacket.class, ServerPlayNetworking.Context.class},
                            packet, new Sender(assassin));
                    check(guesses.getGuessesRemaining() == before - 1 && stage.game.isPlayerDead(ghost.getUuid()),
                            "a correct guess spends one attempt and kills the ghost " + suffix);
                    check(!SackGhostEscape.inShade(ghost) && SackGhostComponent.KEY.get(ghost).escapeCooldown() == 0
                                    && !SackGhostRealmService.isOpen(ghost) && (body == null || body.isRemoved()),
                            "death closes the realm and never spends substitute death " + suffix);
                } finally {
                    stage.restore();
                }
            }
        }
        context.complete();
    }

    // ==================== the Final Moment's Loose End / 终局时刻的亡命徒 ====================

    /**
     * Owner 2026-12-09: "终局时刻的亡命徒可以伤害到布袋鬼（任何攻击手段。无视布袋鬼的无敌）", then "空手不算。我的意思是如果有
     * 武器（wathe 判定能造成击杀的方式）就可以". An attack of the Final Moment's Loose End through the kill protocol passes
     * both forms; on the realm ghost the substitute death does not answer it, outside the realm it does (and the shade
     * it leaves is killed by the next attack). Its bare fist (vanilla damage) is refused like anybody's. A Loose End
     * who is no Loose End of the Final Moment, and anybody else, is voided as before.
     * 所有者 2026-12-09：终局时刻的亡命徒经击杀协议的攻击（任何武器）穿过两种形态；对里世界鬼形态，替死不作答，在里世界之外则作答
     * （留下的鬼影会被下一次攻击杀死）。它的空手（原版伤害）与其他人一样被拒绝。不属于终局时刻的亡命徒以及其他任何人照旧无效。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theFinalMomentLooseEndKillsBothForms(TestContext context) {
        for (boolean pool : MODES) {
            Stage stage = new Stage(context, pool);
            String mode = pool ? " (health mode)" : " (classic mode)";
            try {
                ServerPlayerEntity realmGhost = stage.ghost("le_realm" + tag(pool), 3, 0.0, 0.0);
                ServerPlayerEntity other = stage.ghost("le_other" + tag(pool), 3, 2.0, 2.0);
                SackGhostRealmService.tryOpen(realmGhost);
                MagicianPlaybackEntity body = SackGhostRealmService.body(realmGhost);
                check(SackGhostRealmService.isOpen(realmGhost) && body != null, "the realm is open" + mode);
                ServerPlayerEntity civilian = stage.join("le_civ" + tag(pool), WatheRoles.CIVILIAN, -2.0, 2.0);
                ServerPlayerEntity plain = stage.join("le_plain" + tag(pool), WatheRoles.LOOSE_END, 2.0, -2.0);
                ServerPlayerEntity looseEnd = stage.join("le_final" + tag(pool), WatheRoles.LOOSE_END, -2.0, -2.0);

                // No Final Moment: a Loose End is anybody. / 没有终局时刻：亡命徒与其他人无异。
                check(strike(realmGhost, looseEnd, KNIFE, 0) == AttackOutcome.VOIDED
                                && !allowsDamage(realmGhost, attackOf(looseEnd)),
                        "outside a Final Moment a Loose End cannot touch the realm ghost" + mode);

                stage.finalMomentLooseEnd(looseEnd);
                check(strike(realmGhost, civilian, KNIFE, 0) == AttackOutcome.VOIDED
                                && strike(realmGhost, plain, GUN, 0) == AttackOutcome.VOIDED
                                && !allowsDamage(realmGhost, attackOf(civilian))
                                && !allowsDamage(realmGhost, attackOf(plain))
                                && SackGhostRealmService.isOpen(realmGhost),
                        "a civilian and a Loose End the Final Moment did not make are voided still" + mode);
                check(!allowsDamage(realmGhost, attackOf(looseEnd)),
                        "the Final Moment Loose End's bare fist is no weapon: refused by the realm ghost" + mode);

                // Outside the realm the substitute death answers him too; the shade does not stop his next attack.
                // 在里世界之外，替死同样接下他的攻击；鬼影挡不住他的下一次攻击。
                strike(other, looseEnd, KNIFE, 0);
                check(GameFunctions.isPlayerPlayingAndAlive(other) && SackGhostEscape.inShade(other),
                        "outside the realm the substitute death answers the Loose End" + mode);
                check(!DirectSkillTargeting.allows(civilian, other, DirectSkillTargeting.Selection.VERDICT),
                        "an already active shade remains untargetable" + mode);
                check(strike(other, civilian, GUN, 0) == AttackOutcome.VOIDED
                                && !allowsDamage(other, attackOf(civilian)) && !allowsDamage(other, attackOf(looseEnd)),
                        "the shade voids a civilian's weapon and refuses everybody's fist" + mode);
                AttackOutcome onShade = strike(other, looseEnd, KNIFE, 0);
                DeathCause shadeCause = DeathCause.last(other);
                check(onShade.killRan() && stage.game.isPlayerDead(other.getUuid())
                                && shadeCause != null && KNIFE.equals(shadeCause.weapon())
                                && shadeCause.attacker() == looseEnd,
                        "the Final Moment Loose End kills the shade" + mode + ": " + onShade + " " + shadeCause);
                // The role's ticker clears a dead ghost on its next tick, the form with it. / 职业计时器在下一刻清理死去的布袋鬼及其形态。
                SackGhostService.tick(other);
                check(!SackGhostForms.intangible(other), "a dead shade keeps no form" + mode);

                // The realm ghost, its substitute death charged. / 里世界鬼形态，替死已充能。
                check(SackGhostComponent.KEY.get(realmGhost).escapeCooldown() == 0, "the substitute death is charged");
                AttackOutcome onRealm = strike(realmGhost, looseEnd, GUN, 0);
                DeathCause realmCause = DeathCause.last(realmGhost);
                check(onRealm.killRan() && stage.game.isPlayerDead(realmGhost.getUuid())
                                && !SackGhostForms.intangible(realmGhost) && !SackGhostRealmService.isOpen(realmGhost)
                                && body.isRemoved() && realmCause != null && GUN.equals(realmCause.weapon())
                                && realmCause.attacker() == looseEnd,
                        "the Final Moment Loose End kills the realm ghost for good" + mode + ": " + onRealm + " "
                                + realmCause);
            } finally {
                stage.restore();
            }
        }
        context.complete();
    }

    /**
     * Owner 2026-12-15: in her own kind Otherworld a Specter kills everyone, "包括开启里世界的布袋鬼": the realm ghost, its
     * substitute death not answering; never the shade.
     * 所有者 2026-12-15：在自己的善良里世界中，幽魂能杀死所有人，包括开启里世界的布袋鬼，替死不作答；但碰不到鬼影。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theKindSpecterKillsTheRealmGhost(TestContext context) {
        for (boolean pool : MODES) {
            Stage stage = new Stage(context, pool);
            SpecterOtherworldComponent otherworld = SpecterOtherworldComponent.KEY.get(stage.world);
            String mode = pool ? " (health mode)" : " (classic mode)";
            try {
                ServerPlayerEntity realmGhost = stage.ghost("ks_realm" + tag(pool), 3, 0.0, 0.0);
                ServerPlayerEntity other = stage.ghost("ks_other" + tag(pool), 3, 2.0, 2.0);
                ServerPlayerEntity specter = stage.join("ks_spec" + tag(pool), SparkDlcRoles.specter(), -2.0, -2.0);
                SackGhostRealmService.tryOpen(realmGhost);
                check(strike(realmGhost, specter, KNIFE, 0) == AttackOutcome.VOIDED, "no window, no reach" + mode);
                otherworld.start(200, specter.getUuid());
                strike(other, specter, KNIFE, 0);
                check(SackGhostEscape.inShade(other) && strike(other, specter, KNIFE, 0) == AttackOutcome.VOIDED,
                        "the substitute death answers outside the realm, and its shade is safe" + mode);
                check(strike(realmGhost, specter, KNIFE, 0).killRan() && stage.game.isPlayerDead(realmGhost.getUuid())
                        && !SackGhostEscape.inShade(realmGhost), "the realm ghost dies for good" + mode);
            } finally {
                otherworld.clear();
                stage.restore();
            }
        }
        context.complete();
    }

    /**
     * The Loose End's own weapons through their real paths, at the realm ghost: Wathe's revolver packet (both modes)
     * and Wathe's knife stab packet (classic mode, where a stab is a kill). The same weapons in a civilian's hands do
     * nothing.
     * 亡命徒自己的武器经真实路径打向里世界鬼形态：Wathe 左轮的数据包（两种模式）与 Wathe 刀刺的数据包（原模式，刺击即击杀）。同样的
     * 武器在平民手里毫无作用。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theLooseEndsOwnWeaponsReachTheRealmGhost(TestContext context) {
        for (boolean pool : MODES) {
            Stage stage = new Stage(context, pool);
            String mode = pool ? " (health mode)" : " (classic mode)";
            float backfire = stage.game.getBackfireChance();
            try {
                stage.game.setBackfireChance(0.0F);
                ServerPlayerEntity shot = stage.ghost("ow_shot" + tag(pool), 3, 2.0, 2.0);
                ServerPlayerEntity stabbed = stage.ghost("ow_stabbed" + tag(pool), 3, 0.0, -2.0);
                SackGhostRealmService.tryOpen(shot);
                SackGhostRealmService.tryOpen(stabbed);
                check(SackGhostRealmService.isOpen(shot) && SackGhostRealmService.isOpen(stabbed), "both realms are open");
                BodyHealthComponent shotPool = BodyHealthComponent.KEY.get(shot);
                if (pool) {
                    // Room for a shot on any part. / 让任何部位都容得下一枪。
                    shotPool.scaleMaxAndFill(3.0);
                }
                int whole = shotPool.totalHealth();

                ServerPlayerEntity civilian = stage.join("ow_civ" + tag(pool), WatheRoles.CIVILIAN, -2.0, 2.0);
                ServerPlayerEntity looseEnd = stage.join("ow_final" + tag(pool), WatheRoles.LOOSE_END, -2.0, 2.0);
                stage.finalMomentLooseEnd(looseEnd);

                // The revolver. / 左轮。
                shoot(civilian, shot);
                check(GameFunctions.isPlayerPlayingAndAlive(shot) && shotPool.totalHealth() == whole
                        && SackGhostRealmService.isOpen(shot), "a civilian's revolver does nothing to the realm ghost" + mode);
                shoot(looseEnd, shot);
                if (pool) {
                    check(shotPool.totalHealth() < whole, "the Loose End's revolver wounds the realm ghost" + mode);
                } else {
                    DeathCause cause = DeathCause.last(shot);
                    check(stage.game.isPlayerDead(shot.getUuid()) && !SackGhostRealmService.isOpen(shot)
                                    && cause != null && cause.attacker() == looseEnd,
                            "the Loose End's revolver kills the realm ghost" + mode + ": " + cause);
                }

                // The knife: in classic mode a stab is the kill. / 小刀：原模式下刺击即击杀。
                if (!pool) {
                    stab(civilian, stabbed, stage);
                    check(GameFunctions.isPlayerPlayingAndAlive(stabbed) && SackGhostRealmService.isOpen(stabbed),
                            "a civilian's knife does nothing to the realm ghost" + mode);
                    stab(looseEnd, stabbed, stage);
                    DeathCause cause = DeathCause.last(stabbed);
                    check(stage.game.isPlayerDead(stabbed.getUuid()) && !SackGhostEscape.inShade(stabbed)
                                    && cause != null && KNIFE.equals(cause.weapon()) && cause.attacker() == looseEnd,
                            "the Loose End's knife kills the realm ghost" + mode + ": " + cause);
                }
            } finally {
                stage.game.setBackfireChance(backfire);
                stage.restore();
            }
        }
        context.complete();
    }

    // ==================== Mighty Force / 巨力 ====================

    /**
     * Owner 2026-12-09: "巨力（橘雪莉 + 预备魔女）也可以击杀布袋鬼". The strike is true damage: it kills the realm ghost with
     * the substitute death charged, and the shade voids it. The ghost is a killer to the misfire rule: the witch
     * keeps her life and her Mighty Force.
     * 所有者 2026-12-09：巨力（橘雪莉 + 预备魔女）也可以击杀布袋鬼。这一击是真实伤害：替死已充能时也能杀死里世界鬼形态，鬼影则使其
     * 无效。对误杀规则而言布袋鬼是杀手：魔女保住性命与巨力。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void mightyForceKillsTheRealmGhostNotTheShade(TestContext context) {
        for (boolean pool : MODES) {
            Stage stage = new Stage(context, pool);
            String mode = pool ? " (health mode)" : " (classic mode)";
            GameWorldComponent.ShootInnocentPunishment policy = stage.game.getShootInnocentPunishment();
            try {
                stage.game.setShootInnocentPunishment(GameWorldComponent.ShootInnocentPunishment.KILL_SHOOTER);
                ServerPlayerEntity first = stage.ghost("mf_first" + tag(pool), 3, 0.0, 0.0);
                ServerPlayerEntity second = stage.ghost("mf_second" + tag(pool), 3, 2.0, 2.0);
                ServerPlayerEntity shade = stage.ghost("mf_shade" + tag(pool), 3, -2.0, 2.0);
                SackGhostRealmService.tryOpen(first);
                SackGhostRealmService.tryOpen(second);
                check(SackGhostRealmService.isOpen(first) && SackGhostRealmService.isOpen(second), "both realms are open");
                ServerPlayerEntity witch = stage.join("mf_witch" + tag(pool), SparkDlcRoles.apprenticeWitch(), -2.0, 0.0);
                ServerPlayerEntity sherry = stage.join("mf_sherry" + tag(pool), SparkDlcRoles.sherry(), 2.0, 0.0);

                // The Apprentice Witch. / 预备魔女。
                aim(witch, first.getEyePos());
                check(apprenticeStrike(witch, first) == ActionResult.SUCCESS, "the Apprentice's strike is accepted" + mode);
                DeathCause cause = DeathCause.last(first);
                check(stage.game.isPlayerDead(first.getUuid()) && !SackGhostForms.intangible(first)
                                && !SackGhostRealmService.isOpen(first) && cause != null
                                && SparkDlcDeathReasons.MIGHTY_FORCE.equals(cause.weapon()) && cause.attacker() == witch,
                        "the Mighty Force kills the realm ghost, substitute death charged" + mode + ": " + cause);
                check(GameFunctions.isPlayerPlayingAndAlive(witch)
                                && !ApprenticePlayerComponent.KEY.get(witch).isMightyForceForfeited(),
                        "the Sack Ghost is a killer to the misfire rule" + mode);

                // Sherry. / 橘雪莉。
                aim(sherry, second.getEyePos());
                SherryComponent.KEY.get(sherry).beginMightyWindow(MightyForceAbility.WINDOW_TICKS);
                check(MightyForceCombatService.tryHandleAttack(sherry, stage.world, Hand.MAIN_HAND, second)
                        == ActionResult.SUCCESS, "Sherry's strike is accepted" + mode);
                check(stage.game.isPlayerDead(second.getUuid()) && !SackGhostEscape.inShade(second)
                                && GameFunctions.isPlayerPlayingAndAlive(sherry),
                        "Sherry's Mighty Force kills the realm ghost too" + mode);

                // The shade voids it. / 鬼影使其无效。
                strike(shade, witch, KNIFE, 0);
                check(GameFunctions.isPlayerPlayingAndAlive(shade) && SackGhostEscape.inShade(shade),
                        "the third ghost is the shade" + mode);
                int whole = BodyHealthComponent.KEY.get(shade).totalHealth();
                witch.setPosition(stage.centre.add(-2.0, 0.0, 0.0));
                aim(witch, shade.getEyePos());
                check(apprenticeStrike(witch, shade) == ActionResult.SUCCESS, "the strike at the shade is taken" + mode);
                check(GameFunctions.isPlayerPlayingAndAlive(shade) && SackGhostEscape.inShade(shade)
                                && BodyHealthComponent.KEY.get(shade).totalHealth() == whole,
                        "the shade voids the Mighty Force" + mode);
            } finally {
                stage.game.setShootInnocentPunishment(policy);
                stage.restore();
            }
        }
        context.complete();
    }

    // ==================== Tofana / 托法娜仙液 ====================

    /**
     * Owner 2026-12-09: "巫女的涎液可以反噬". A soul devour of a holder of the elixir is taken back and comes back on the
     * ghost two ticks later: outside the realm the substitute death answers it (the shade), and the retaliation is no
     * attack, so the shade does not void a second one. In the realm ghost form the substitute death does not answer:
     * the ghost dies with it charged.
     * 所有者 2026-12-09：巫女的涎液可以反噬。对仙液持有者的魂噬被撤回，并在两刻之后反噬布袋鬼：在里世界之外由替死接下（化为鬼影），
     * 而反噬不是攻击，因此鬼影挡不住第二次反噬。里世界鬼形态下替死不作答：即使替死已充能，布袋鬼也会死。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void tofanaRetaliationReachesTheGhost(TestContext context) {
        for (boolean pool : MODES) {
            Stage stage = new Stage(context, pool);
            String mode = pool ? " (health mode)" : " (classic mode)";
            try {
                // Outside the realm, through the real devour. / 在里世界之外，经由真正的魂噬。
                ServerPlayerEntity ghost = stage.ghost("tf_ghost" + tag(pool), 1, 0.0, 0.0);
                ServerPlayerEntity holder = stage.join("tf_holder" + tag(pool), WatheRoles.CIVILIAN, 2.0, 0.0);
                holder.getInventory().setStack(4, new ItemStack(SparkDlcItems.tofanaElixir()));
                PlayerMoodComponent.KEY.get(holder).setMood(0.10F);
                charge(ghost);
                check(attack(ghost, holder) == ActionResult.SUCCESS, "the devour takes the click" + mode);
                check(GameFunctions.isPlayerPlayingAndAlive(holder) && count(holder, SparkDlcItems.tofanaElixir()) == 0,
                        "the elixir takes the devour back and is spent" + mode);
                check(GameFunctions.isPlayerPlayingAndAlive(ghost) && !SackGhostEscape.inShade(ghost),
                        "the retaliation waits for its tick" + mode);
                drainRetaliations();
                SackGhostComponent state = SackGhostComponent.KEY.get(ghost);
                check(GameFunctions.isPlayerPlayingAndAlive(ghost) && SackGhostEscape.inShade(ghost)
                                && state.escapeCooldown() == SackGhostRules.ESCAPE_COOLDOWN_TICKS,
                        "outside the realm the substitute death answers the retaliation" + mode);

                holder.getInventory().setStack(4, new ItemStack(SparkDlcItems.tofanaElixir()));
                check(TofanaProtectionService.protect(holder, ghost, false), "a second elixir answers a second kill");
                drainRetaliations();
                DeathCause cause = DeathCause.last(ghost);
                check(stage.game.isPlayerDead(ghost.getUuid()) && cause != null
                                && TofanaRules.DEATH_REASON_ID.equals(cause.rawReason()),
                        "the shade does not void a retaliation" + mode + ": " + cause);

                // The realm ghost form, the substitute death charged. / 里世界鬼形态，替死已充能。
                ServerPlayerEntity realmGhost = stage.ghost("tf_realm" + tag(pool), 3, 0.0, 2.0);
                SackGhostRealmService.tryOpen(realmGhost);
                check(SackGhostRealmService.isOpen(realmGhost)
                        && SackGhostComponent.KEY.get(realmGhost).escapeCooldown() == 0, "the realm is open, charged");
                ServerPlayerEntity second = stage.join("tf_second" + tag(pool), WatheRoles.CIVILIAN, 2.0, 2.0);
                second.getInventory().setStack(0, new ItemStack(SparkDlcItems.tofanaElixir()));
                check(TofanaProtectionService.protect(second, realmGhost, false), "the elixir answers the realm ghost's kill");
                drainRetaliations();
                DeathCause realmCause = DeathCause.last(realmGhost);
                check(stage.game.isPlayerDead(realmGhost.getUuid()) && !SackGhostForms.intangible(realmGhost)
                                && !SackGhostRealmService.isOpen(realmGhost) && realmCause != null
                                && TofanaRules.DEATH_REASON_ID.equals(realmCause.rawReason()),
                        "the retaliation kills the realm ghost, substitute death charged" + mode + ": " + realmCause);
            } finally {
                stage.restore();
            }
        }
        context.complete();
    }

    // ==================== Taotie / 饕餮 ====================

    /**
     * Owner 2026-12-09: "布袋鬼在里世界无法被饕餮吞噬". NoellesRoles' own {@code swallowPlayer} refuses the realm ghost and the
     * shade without starting the Taotie's cooldown, and swallows the same ghost once it is tangible. The reverse: a
     * ghost swallowed while its realm is open loses the realm at the next sweep, and a swallowed ghost opens none.
     * 所有者 2026-12-09：布袋鬼在里世界无法被饕餮吞噬。NoellesRoles 自己的 {@code swallowPlayer} 拒绝里世界鬼形态与鬼影，且不启动饕餮
     * 的冷却；同一只布袋鬼恢复实体后即可被吞。反过来：里世界开启时被吞下的布袋鬼会在下一次巡查时失去里世界，被吞的布袋鬼也开不了
     * 里世界。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aTaotieCannotSwallowEitherForm(TestContext context) {
        Stage stage = new Stage(context, false);
        try {
            ServerPlayerEntity ghost = stage.ghost("tt_ghost", 3, 0.0, 0.0);
            SackGhostRealmService.tryOpen(ghost);
            MagicianPlaybackEntity body = SackGhostRealmService.body(ghost);
            check(SackGhostRealmService.isOpen(ghost) && body != null, "the realm is open");
            ServerPlayerEntity taotie = stage.join("tt_taotie", Noellesroles.TAOTIE, 1.5, 0.0);
            TaotiePlayerComponent stomach = TaotiePlayerComponent.KEY.get(taotie);
            stomach.setSwallowCooldown(0);

            check(!stomach.swallowPlayer(ghost) && !NoellesTaotieSeekerBridge.isSwallowed(ghost)
                            && stomach.getSwallowCooldown() == 0 && stomach.getSwallowedCount() == 0
                            && SackGhostRealmService.isOpen(ghost),
                    "a Taotie cannot swallow the realm ghost, and its cooldown does not start");

            // Swallowed by other means while the realm is open: the sweep ends the realm. / 里世界开启时以其他方式被吞：巡查结束里世界。
            SwallowedPlayerComponent swallowed = SwallowedPlayerComponent.KEY.get(ghost);
            swallowed.setSwallowed(taotie.getUuid());
            check(NoellesTaotieSeekerBridge.isSwallowed(ghost) && SackGhostRealmService.isOpen(ghost),
                    "the ghost is swallowed with its realm open");
            sweepRealms(stage.world.getServer());
            SackGhostComponent state = SackGhostComponent.KEY.get(ghost);
            check(!SackGhostRealmService.isOpen(ghost) && body.isRemoved() && !SackGhostForms.intangible(ghost)
                    && !state.realmOpen(), "the realm of a swallowed ghost is ended");
            state.setRealmCooldown(0);
            SackGhostRealmService.tryOpen(ghost);
            check(!SackGhostRealmService.isOpen(ghost), "a swallowed ghost opens no realm");
            swallowed.release(stage.centre);
            check(!NoellesTaotieSeekerBridge.isSwallowed(ghost) && GameFunctions.isPlayerPlayingAndAlive(ghost),
                    "the ghost is out again");

            // The shade. / 鬼影。
            strike(ghost, taotie, KNIFE, 0);
            check(SackGhostEscape.inShade(ghost), "the ghost is the shade");
            taotie.setPosition(stage.centre.add(1.5, 0.0, 0.0));
            check(!stomach.swallowPlayer(ghost) && !NoellesTaotieSeekerBridge.isSwallowed(ghost)
                    && stomach.getSwallowCooldown() == 0, "a Taotie cannot swallow the shade");

            // Tangible again, the very same call swallows it. / 恢复实体后，同一个调用就能吞下它。
            SackGhostEscape.end(ghost);
            check(stomach.swallowPlayer(ghost) && NoellesTaotieSeekerBridge.isSwallowed(ghost),
                    "the same Taotie swallows the same ghost once it is tangible");
            swallowed.release(stage.centre);
        } finally {
            stage.restore();
        }
        context.complete();
    }

    // ==================== the verdict, Last Stand and the Final Moment / 判决、背水一战与终局时刻 ====================

    /**
     * The realm's verdict is a forced kill with a terminal death reason: a condemned holder of Last Stand dies without
     * the trait's fake death (so the verdict never starts a Final Moment by itself), and a condemned Loose End of a
     * running Final Moment is executed like anybody else, as by every other forced kill.
     * 里世界的判决是带终结死因的强制击杀：被判死的背水一战持有者直接死亡，词条的假死不会开始（因此判决本身不会引发终局时刻）；进行中
     * 的终局时刻的亡命徒若被判死，也与其他人一样被处决，与其他所有强制击杀一致。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theVerdictSparesNeitherLastStandNorTheFinalMomentLooseEnd(TestContext context) {
        for (boolean pool : MODES) {
            Stage stage = new Stage(context, pool);
            String mode = pool ? " (health mode)" : " (classic mode)";
            try {
                ServerPlayerEntity ghost = stage.ghost("vd_ghost" + tag(pool), 4, 0.0, 0.0);
                ServerPlayerEntity holder = stage.join("vd_holder" + tag(pool), WatheRoles.CIVILIAN, 2.0, 0.0);
                ServerPlayerEntity looseEnd = stage.join("vd_final" + tag(pool), WatheRoles.LOOSE_END, 0.0, 2.0);
                SparkTraitsApi.restoreActiveTraitsForRuntime(holder, List.of(LastStandTrait.ID), List.of());
                check(SparkTraitsApi.hasActiveTrait(holder, LastStandTrait.ID), "the holder has Last Stand");
                check(SparkTraitsApi.isTerminalDeathReason(SparkDlcDeathReasons.SACK_GHOST_CONDEMNED)
                                && !SparkTraitsApi.isTerminalDeathReason(SparkDlcDeathReasons.SOUL_DEVOUR)
                                && !SparkTraitsApi.isTerminalDeathReason(SparkDlcDeathReasons.SACK_GHOST_PARASITE),
                        "only the verdict is trait-terminal: Last Stand may answer a devour or a Parasite execution");
                stage.finalMomentLooseEnd(looseEnd);
                PlayerMoodComponent.KEY.get(holder).setMood(0.10F);
                PlayerMoodComponent.KEY.get(looseEnd).setMood(0.10F);

                SackGhostRealmService.tryOpen(ghost);
                check(SackGhostRealmService.isOpen(ghost), "the realm is open");
                realmTicks(ghost, SackGhostRules.REALM_OPENING_LOCK_TICKS);
                mark(ghost, holder);
                mark(ghost, looseEnd);

                SackGhostComponent state = SackGhostComponent.KEY.get(ghost);
                state.set(Counter.REALM_REMAINING, 1);
                realmTicks(ghost, 1);
                DeathCause holderCause = DeathCause.last(holder);
                check(!SackGhostRealmService.isOpen(ghost) && stage.game.isPlayerDead(holder.getUuid())
                                && holderCause != null
                                && SparkDlcDeathReasons.SACK_GHOST_CONDEMNED.equals(holderCause.rawReason()),
                        "the verdict kills the holder of Last Stand" + mode + ": " + holderCause);
                check(!SparkTraitsApi.isLastStandPending(holder)
                                && !LastStandService.hasTriggeredThisRound(stage.world, holder.getUuid())
                                && FinalDeaths.isSealed(holder.getUuid()),
                        "Last Stand's fake death does not start for a verdict, and the death is final" + mode);
                DeathCause looseEndCause = DeathCause.last(looseEnd);
                check(stage.game.isPlayerDead(looseEnd.getUuid()) && looseEndCause != null
                                && SparkDlcDeathReasons.SACK_GHOST_CONDEMNED.equals(looseEndCause.rawReason())
                                && FinalDeaths.isSealed(looseEnd.getUuid()),
                        "a condemned Final Moment Loose End is executed like anybody else" + mode + ": " + looseEndCause);
            } finally {
                stage.restore();
            }
        }
        context.complete();
    }

    // ==================== the Lone Walker Moment's rewind / 孤行者时刻的回溯 ====================

    /**
     * A realm that is open when the Moment opens keeps running, and the Moment's Lone Walker gets no way through the
     * forms. The rewind then interrupts the realm before anybody is put back: the body is gone, nobody is executed, no
     * victim keeps a mark, the ghost stands at its body (not where its ghost form roamed) in no form, with the stage,
     * fear and arts of the snapshot; a cooldown is the larger of the snapshot's and what was left.
     * 时刻开启时已经开启的里世界继续运行，时刻中的孤行者也穿不过两种形态。随后的回溯在放回任何人之前中断里世界：本体消失、无人被处决、
     * 没有受害者留着标记，布袋鬼站在本体处（而不是鬼形态游荡到的位置）、不处于任何形态，带着快照中的阶段、恐惧与诡物；每项冷却取快照
     * 值与剩余值中较大的一个。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theRewindInterruptsAnOpenRealm(TestContext context) {
        Stage stage = new Stage(context, false);
        try {
            ServerPlayerEntity ghost = stage.ghost("rw_ghost", 3, 0.0, 0.0);
            ServerPlayerEntity victim = stage.join("rw_victim", WatheRoles.CIVILIAN, 2.0, 0.0);
            SackGhostComponent state = SackGhostComponent.KEY.get(ghost);
            PlayerMoodComponent.KEY.get(victim).setMood(0.10F);
            state.setFear(12.0F);
            state.setDrawCooldown(500);
            ghost.getInventory().setStack(0, new ItemStack(SparkDlcItems.ghostArt(GhostArt.VEIL)));
            ghost.getInventory().setStack(1, new ItemStack(SparkDlcItems.ghostArt(GhostArt.SEIZE)));

            SackGhostRealmService.tryOpen(ghost);
            MagicianPlaybackEntity body = SackGhostRealmService.body(ghost);
            check(SackGhostRealmService.isOpen(ghost) && body != null, "the realm is open");
            Vec3d bodyPlace = body.getPos();
            realmTicks(ghost, SackGhostRules.REALM_OPENING_LOCK_TICKS);
            mark(ghost, victim);
            // The mark's drain fed the fear: what the snapshot holds. / 标记时的抽取增加了恐惧：这就是快照中的数值。
            float fear = state.fear();
            Vec3d roaming = stage.centre.add(2.0, 0.0, 2.0);
            ghost.setPosition(roaming);

            ServerPlayerEntity walker = stage.openMoment("rw_walker", -2.0, -2.0);
            check(SackGhostRealmService.isOpen(ghost) && SackGhostForms.has(ghost, SackGhostFormComponent.REALM)
                    && state.isMarked(victim.getUuid()), "a realm open when the Moment opens keeps running");
            check(strike(ghost, walker, KNIFE, 0) == AttackOutcome.VOIDED && !allowsDamage(ghost, attackOf(walker)),
                    "the Lone Walker of the Moment gets no way through the realm ghost form");

            // What the Moment changes and the rewind takes back, or keeps. / 时刻中改变、而回溯撤销或保留的东西。
            state.setStage(4);
            state.setFear(fear + 60.0F);
            state.setDrawCooldown(100);
            state.setEscapeCooldown(2000);
            ghost.getInventory().clear();

            stage.rewind(walker);
            check(!SackGhostRealmService.isOpen(ghost) && body.isRemoved() && !SackGhostForms.intangible(ghost)
                            && !state.realmOpen() && !hasSpeed(ghost, SackGhostRules.REALM_SPEED_MODIFIER_ID),
                    "the rewind interrupts the realm: no form, no body");
            SackGhostVictimComponent flags = SackGhostVictimComponent.KEY.get(victim);
            check(GameFunctions.isPlayerPlayingAndAlive(victim) && !FinalDeaths.isSealed(victim.getUuid())
                            && !state.isMarked(victim.getUuid()) && !flags.condemned() && !flags.pressured(),
                    "nobody is executed and no victim keeps a mark");
            check(GameFunctions.isPlayerPlayingAndAlive(ghost) && state.started() && state.stage() == 3
                            && Math.abs(state.fear() - fear) < 1.0e-3F
                            && count(ghost, SparkDlcItems.ghostArt(GhostArt.VEIL)) == 1
                            && count(ghost, SparkDlcItems.ghostArt(GhostArt.SEIZE)) == 1,
                    "the ghost has the stage, fear and arts of the snapshot: stage " + state.stage() + ", fear "
                            + state.fear() + " (snapshot " + fear + ")");
            // Across the floor only: the return place is a spot to stand on, and the test's players hang in the air.
            // 只比较水平距离：返回位置是可站立的落点，而测试中的玩家悬在空中。
            check(across(ghost.getPos(), bodyPlace) < 1.5 && across(ghost.getPos(), roaming) > 1.5,
                    "the ghost stands at its body, not where its ghost form roamed: " + across(ghost.getPos(), bodyPlace)
                            + " from the body, " + across(ghost.getPos(), roaming) + " from where it roamed");
            check(state.drawCooldown() == 500 && state.escapeCooldown() == 2000
                            && state.realmCooldown() == SackGhostRules.REALM_COOLDOWN_TICKS,
                    "no cooldown gets shorter: draw " + state.drawCooldown() + ", substitute "
                            + state.escapeCooldown() + ", realm " + state.realmCooldown());
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /**
     * A ghost the Moment killed (through its substitute death and its shade) comes back alive in no form with the
     * stage, fear, money and inventory of the snapshot, is neither begun anew nor handed the kit again (also when its
     * role was changed meanwhile and the rewind puts it back), and its spent substitute death stays spent.
     * 在时刻中被杀的布袋鬼（经过替死与鬼影）归来时存活、不处于任何形态，带着快照中的阶段、恐惧、金币与物品栏，既不会重新开始也不会
     * 再次领取开局物资（即使其身份在此期间被改变、由回溯放回也是如此），用掉的替死依然是用掉的。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aGhostKilledInTheMomentComesBackAsItWas(TestContext context) {
        for (boolean pool : MODES) {
            Stage stage = new Stage(context, pool);
            String mode = pool ? " (health mode, role changed meanwhile)" : " (classic mode)";
            try {
                ServerPlayerEntity ghost = stage.ghost("kb_ghost" + tag(pool), 3, 0.0, 0.0);
                ServerPlayerEntity killer = stage.join("kb_killer" + tag(pool), WatheRoles.CIVILIAN, 2.0, 0.0);
                SackGhostComponent state = SackGhostComponent.KEY.get(ghost);
                state.setFear(12.0F);
                state.setDrawCooldown(37);
                ghost.getInventory().setStack(0, new ItemStack(SparkDlcItems.ghostArt(GhostArt.VEIL)));
                ghost.getInventory().setStack(1, new ItemStack(SparkDlcItems.ghostArt(GhostArt.PUSH)));
                ghost.getInventory().setStack(2, new ItemStack(SparkDlcItems.ghostArt(GhostArt.SEIZE)));
                PlayerShopComponent.KEY.get(ghost).setBalance(77);

                ServerPlayerEntity walker = stage.openMoment("kb_walker" + tag(pool), -2.0, -2.0);
                // The snapshot's money (the Refugee's death before the Moment may have paid the killers).
                // 快照中的金币（时刻之前难民的死亡可能已向杀手发放过金币）。
                int money = PlayerShopComponent.KEY.get(ghost).getBalance();
                PlayerShopComponent.KEY.get(ghost).setBalance(money + 300);
                strike(ghost, killer, KNIFE, 0);
                check(SackGhostEscape.inShade(ghost) && state.escapeCooldown() == SackGhostRules.ESCAPE_COOLDOWN_TICKS,
                        "the substitute death answers the first kill" + mode);
                escapeTicks(ghost, SackGhostRules.ESCAPE_DURATION_TICKS);
                check(!SackGhostEscape.inShade(ghost), "the shade is over" + mode);
                int left = state.escapeCooldown();
                strike(ghost, killer, KNIFE, 0);
                check(stage.game.isPlayerDead(ghost.getUuid()), "the second kill is the ghost's death" + mode);
                SackGhostService.tick(ghost);
                check(!state.started(), "the role's ticker clears a dead ghost" + mode);
                if (pool) {
                    stage.game.addRole(ghost, WatheRoles.KILLER);
                }

                stage.rewind(walker);
                check(GameFunctions.isPlayerPlayingAndAlive(ghost) && !ghost.isSpectator()
                                && SackGhostRules.isSackGhost(stage.game.getRole(ghost))
                                && !SackGhostForms.intangible(ghost) && stage.corpses(ghost).isEmpty(),
                        "the ghost is back, alive, a Sack Ghost, in no form" + mode);
                check(state.started() && state.stage() == 3 && Math.abs(state.fear() - 12.0F) < 1.0e-3F,
                        "with the stage and fear of the snapshot" + mode + ": stage " + state.stage() + ", fear "
                                + state.fear());
                check(count(ghost, SparkDlcItems.ghostArt(GhostArt.VEIL)) == 1
                                && count(ghost, SparkDlcItems.ghostArt(GhostArt.PUSH)) == 1
                                && count(ghost, SparkDlcItems.ghostArt(GhostArt.SEIZE)) == 1
                                && PlayerShopComponent.KEY.get(ghost).getBalance() == money
                                && money != SackGhostRules.START_BALANCE,
                        "with the arts and money of the snapshot, the kit not handed out again" + mode + ": balance "
                                + PlayerShopComponent.KEY.get(ghost).getBalance() + " (snapshot " + money + ")");
                check(state.drawCooldown() == 37 && state.escapeCooldown() == left && left > 0,
                        "the draw cooldown is the snapshot's and the spent substitute death stays spent" + mode
                                + ": draw " + state.drawCooldown() + ", substitute " + state.escapeCooldown());

                SackGhostService.tick(ghost);
                check(state.started() && state.stage() >= 3 && state.drawCooldown() <= 37
                                && count(ghost, SparkDlcItems.ghostArt(GhostArt.VEIL)) == 1
                                && PlayerShopComponent.KEY.get(ghost).getBalance() == money,
                        "the ticker does not begin the restored ghost anew" + mode);
            } finally {
                stage.restore();
            }
        }
        context.complete();
    }

    /**
     * The Moment's own rule, "被杀的人都会活过来": a marked victim the realm executes inside the Moment (a final death)
     * comes back with the rewind, and the seal goes with the death. The realm that ended during the Moment keeps its
     * cooldown, and role skills stay blocked while the Moment runs.
     * 时刻自己的规则“被杀的人都会活过来”：时刻中被里世界处决的被标记者（终局死亡）随回溯归来，封存随这次死亡一并解除。在时刻中结束的
     * 里世界保留其冷却；时刻进行期间职业技能保持封锁。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void anExecutionInsideTheMomentIsUndone(TestContext context) {
        for (boolean pool : MODES) {
            Stage stage = new Stage(context, pool);
            String mode = pool ? " (health mode)" : " (classic mode)";
            try {
                ServerPlayerEntity ghost = stage.ghost("ex_ghost" + tag(pool), 3, 0.0, 0.0);
                ServerPlayerEntity victim = stage.join("ex_victim" + tag(pool), WatheRoles.CIVILIAN, 2.0, 0.0);
                ServerPlayerEntity shade = stage.ghost("ex_shade" + tag(pool), 1, 0.0, 2.0);
                SackGhostComponent state = SackGhostComponent.KEY.get(ghost);
                PlayerMoodComponent.KEY.get(victim).setMood(0.10F);
                SackGhostRealmService.tryOpen(ghost);
                check(SackGhostRealmService.isOpen(ghost), "the realm is open" + mode);
                realmTicks(ghost, SackGhostRules.REALM_OPENING_LOCK_TICKS);
                mark(ghost, victim);
                strike(shade, victim, KNIFE, 0);
                check(SackGhostEscape.inShade(shade), "the second ghost is the shade when the Moment opens" + mode);

                ServerPlayerEntity walker = stage.openMoment("ex_walker" + tag(pool), -2.0, -2.0);
                check(SackGhostRealmService.isOpen(ghost) && SparkTraitsApi.isRoleSkillBlocked(ghost),
                        "the realm runs on, role skills are blocked" + mode);

                state.set(Counter.REALM_REMAINING, 1);
                realmTicks(ghost, 1);
                check(!SackGhostRealmService.isOpen(ghost) && stage.game.isPlayerDead(victim.getUuid())
                        && FinalDeaths.isSealed(victim.getUuid()), "the realm executes the marked inside the Moment" + mode);
                realmTicks(ghost, 10);
                int left = state.realmCooldown();
                SackGhostRealmService.tryOpen(ghost);
                check(!SackGhostRealmService.isOpen(ghost), "no realm opens inside the Moment" + mode);

                stage.rewind(walker);
                check(GameFunctions.isPlayerPlayingAndAlive(victim) && !victim.isSpectator()
                                && !FinalDeaths.isSealed(victim.getUuid()) && stage.corpses(victim).isEmpty()
                                && !SackGhostVictimComponent.KEY.get(victim).condemned(),
                        "everyone killed during the Moment comes back, the seal lifted" + mode);
                check(!SackGhostRealmService.isOpen(ghost) && !SackGhostForms.intangible(ghost)
                                && state.realmCooldown() == left && left > 0,
                        "the realm that ended in the Moment keeps its cooldown" + mode + ": " + state.realmCooldown());
                SackGhostComponent shadeState = SackGhostComponent.KEY.get(shade);
                check(GameFunctions.isPlayerPlayingAndAlive(shade) && !SackGhostForms.intangible(shade)
                                && !hasSpeed(shade, SackGhostRules.SHADE_SPEED_MODIFIER_ID)
                                && shadeState.escapeRemaining() == 0 && shadeState.escapeCooldown() > 0,
                        "a ghost snapshotted as the shade comes back tangible, its substitute death spent" + mode);
            } finally {
                stage.restore();
            }
        }
        context.complete();
    }

    // ==================== harness / 测试支架 ====================

    private static String tag(boolean pool) {
        return pool ? "_p" : "_c";
    }

    /** One attack with {@code reason} that would kill: 1000 damage on the head, or the classic kill. / 一次足以致死的攻击。 */
    private static AttackOutcome strike(ServerPlayerEntity victim, ServerPlayerEntity attacker, Identifier reason,
                                        int pierce) {
        BodyHit hit = BodyHit.of(victim, attackOf(attacker), attacker, reason)
                .on(EnumSet.of(BodyPart.HEAD), 1000.0F)
                .piercing(pierce)
                .build();
        return Attacks.strike(hit, () -> GameFunctions.killPlayer(victim, true, attacker, reason));
    }

    private static DamageSource attackOf(ServerPlayerEntity attacker) {
        return attacker.getServerWorld().getDamageSources().playerAttack(attacker);
    }

    /** The attacker's left click on {@code target}, through every listener. / 攻击者对目标的左键，经过所有监听器。 */
    private static ActionResult attack(ServerPlayerEntity attacker, ServerPlayerEntity target) {
        return AttackEntityCallback.EVENT.invoker().interact(attacker, attacker.getWorld(), Hand.MAIN_HAND, target, null);
    }

    /** Realm melee hits until {@code victim} carries the mark. / 用里世界近战打到 {@code victim} 带上标记为止。 */
    private static void mark(ServerPlayerEntity ghost, ServerPlayerEntity victim) {
        SackGhostComponent state = SackGhostComponent.KEY.get(ghost);
        for (int hit = 0; hit < 4 && !state.isMarked(victim.getUuid()); hit++) {
            state.setHitCooldown(0);
            attack(ghost, victim);
        }
        check(state.isMarked(victim.getUuid()) && SackGhostVictimComponent.KEY.get(victim).condemned(),
                victim.getGameProfile().getName() + " is marked");
    }

    /** What the role's ticker does for the realm part each unpaused tick. / 职业计时器每个未暂停刻为里世界部分所做的事。 */
    private static void realmTicks(ServerPlayerEntity ghost, int ticks) {
        SackGhostComponent state = SackGhostComponent.KEY.get(ghost);
        for (int i = 0; i < ticks; i++) {
            state.tickDown(Counter.REALM_COOLDOWN);
            state.tickDown(Counter.HIT_COOLDOWN);
            SackGhostEscape.tick(ghost, state);
            SackGhostRealmService.tick(ghost, state);
        }
    }

    private static void escapeTicks(ServerPlayerEntity ghost, int ticks) {
        SackGhostComponent state = SackGhostComponent.KEY.get(ghost);
        for (int i = 0; i < ticks; i++) {
            SackGhostEscape.tick(ghost, state);
        }
    }

    private static boolean allowsDamage(ServerPlayerEntity player, DamageSource source) {
        return ServerLivingEntityEvents.ALLOW_DAMAGE.invoker().allowDamage(player, source, 4.0F);
    }

    private static double across(Vec3d first, Vec3d second) {
        return Math.hypot(first.x - second.x, first.z - second.z);
    }

    private static boolean hasSpeed(ServerPlayerEntity player, Identifier modifier) {
        EntityAttributeInstance speed = player.getAttributeInstance(EntityAttributes.GENERIC_MOVEMENT_SPEED);
        return speed != null && speed.getModifier(modifier) != null;
    }

    private static int count(ServerPlayerEntity player, Item item) {
        int count = 0;
        for (int slot = 0; slot < player.getInventory().size(); slot++) {
            ItemStack stack = player.getInventory().getStack(slot);
            if (stack.isOf(item)) {
                count += stack.getCount();
            }
        }
        return count;
    }

    /** Turns {@code player} to look at {@code point}, the previous rotation too (server rays read it). / 让玩家看向该点，上一刻的朝向一并设置。 */
    private static void aim(ServerPlayerEntity player, Vec3d point) {
        Vec3d to = point.subtract(player.getEyePos());
        float yaw = (float) (Math.toDegrees(Math.atan2(to.z, to.x)) - 90.0);
        float pitch = (float) -Math.toDegrees(Math.atan2(to.y, Math.sqrt(to.x * to.x + to.z * to.z)));
        player.setYaw(yaw);
        player.setHeadYaw(yaw);
        player.setBodyYaw(yaw);
        player.setPitch(pitch);
        player.prevYaw = yaw;
        player.prevHeadYaw = yaw;
        player.prevPitch = pitch;
    }

    private static void charge(ServerPlayerEntity player) {
        try {
            Field ticks = LivingEntity.class.getDeclaredField("lastAttackedTicks");
            ticks.setAccessible(true);
            ticks.setInt(player, 100);
        } catch (ReflectiveOperationException failure) {
            throw new GameTestException("cannot charge the attack of the test player: " + failure);
        }
        check(player.getAttackCooldownProgress(0.0F) >= 1.0F, "the attack is fully charged");
    }

    /** The Apprentice Witch opens her Mighty Force window and strikes. / 预备魔女开启巨力窗口并出拳。 */
    private static ActionResult apprenticeStrike(ServerPlayerEntity witch, ServerPlayerEntity target) {
        WitchPlayerComponent mana = WitchPlayerComponent.KEY.get(witch);
        mana.setActiveSkill(MightyForceAbility.ID);
        mana.beginMightyForceWindow(MightyForceAbility.WINDOW_TICKS);
        ActionResult result = MightyForceCombatService.tryHandleAttack(witch, witch.getWorld(), Hand.MAIN_HAND, target);
        check(!mana.hasActiveMightyForce(), "the strike spent the window");
        return result;
    }

    /** {@code shooter}'s Wathe revolver packet at {@code target}, through Wathe's receiver. / 射手的 Wathe 左轮数据包，经 Wathe 的接收器。 */
    private static void shoot(ServerPlayerEntity shooter, ServerPlayerEntity target) {
        shooter.getInventory().selectedSlot = 0;
        shooter.getInventory().setStack(0, new ItemStack(WatheItems.REVOLVER));
        shooter.getItemCooldownManager().remove(WatheItems.REVOLVER);
        aim(shooter, new Vec3d(target.getX(), target.getBodyY(0.6), target.getZ()));
        new GunShootPayload.Receiver().receive(new GunShootPayload(target.getId()), new Sender(shooter));
    }

    /** {@code attacker}'s Wathe knife stab packet at {@code target}, from beside it. / 攻击者从目标身旁发出的 Wathe 刀刺数据包。 */
    private static void stab(ServerPlayerEntity attacker, ServerPlayerEntity target, Stage stage) {
        attacker.setPosition(target.getPos().add(-1.5, 0.0, 0.0));
        attacker.getInventory().selectedSlot = 0;
        attacker.getInventory().setStack(0, new ItemStack(WatheItems.KNIFE));
        attacker.getItemCooldownManager().remove(WatheItems.KNIFE);
        aim(attacker, new Vec3d(target.getX(), target.getBodyY(0.6), target.getZ()));
        new KnifeStabPayload.Receiver().receive(new KnifeStabPayload(target.getId()), new Sender(attacker));
    }

    /** Runs the two server ticks a queued Tofana retaliation waits. / 执行排队的托法娜反噬所等待的两个服务端刻。 */
    private static void drainRetaliations() {
        invokeStatic(TofanaProtectionService.class, "drainRetaliations", new Class<?>[0]);
        invokeStatic(TofanaProtectionService.class, "drainRetaliations", new Class<?>[0]);
    }

    /** The realm service's own end-of-tick sweep. / 里世界服务自己的刻末巡查。 */
    private static void sweepRealms(MinecraftServer server) {
        invokeStatic(SackGhostRealmService.class, "sweep", new Class<?>[]{MinecraftServer.class}, server);
    }

    /** Calls a private static method of production code; the rules forbid a test-only accessor. / 调用生产代码的私有静态方法；规则禁止只为测试服务的访问器。 */
    private static void invokeStatic(Class<?> owner, String name, Class<?>[] types, Object... arguments) {
        try {
            Method method = owner.getDeclaredMethod(name, types);
            method.setAccessible(true);
            method.invoke(null, arguments);
        } catch (InvocationTargetException failure) {
            throw failure.getCause() instanceof RuntimeException runtime ? runtime
                    : new GameTestException(name + " failed: " + failure.getCause());
        } catch (ReflectiveOperationException failure) {
            throw new GameTestException("cannot reach " + owner.getSimpleName() + "." + name + ": " + failure);
        }
    }

    /** The sender of a faked client packet. / 伪造的客户端数据包的发送者。 */
    private record Sender(ServerPlayerEntity player) implements ServerPlayNetworking.Context {
        @Override
        public MinecraftServer server() {
            return player.getServer();
        }

        @Override
        public PacketSender responseSender() {
            return ServerPlayNetworking.getSender(player);
        }
    }

    /**
     * A faked ACTIVE round in one damage mode, with players who are in the world and online, able to run a Lone
     * Walker Moment and to fake a Final Moment; everything is put back by {@link #restore}.
     * 伪造的一局 ACTIVE 对局（指定伤害模式），玩家位于世界中且在线，可运行一次孤行者时刻，也可伪造终局时刻；{@link #restore} 恢复一切。
     */
    private static final class Stage {
        final ServerWorld world;
        final GameWorldComponent game;
        final Vec3d centre;
        private final HealthModeComponent mode;
        private final boolean modeBefore;
        private final GameTimeComponent clock;
        private final int clockBefore;
        private final MapVariablesWorldComponent map;
        private final Box playAreaBefore;
        private final Map<UUID, ServerPlayerEntity> online;
        private final List<ServerPlayerEntity> playerList;
        private final List<ServerPlayerEntity> cast = new ArrayList<>();
        private final GameWorldComponent.GameStatus statusBefore;
        private long now;
        private boolean finalMoment;

        Stage(TestContext context, boolean healthMode) {
            world = context.getWorld();
            game = GameWorldComponent.KEY.get(world);
            mode = HealthModeComponent.KEY.get(world.getServer().getScoreboard());
            modeBefore = mode.isEnabled();
            clock = GameTimeComponent.KEY.get(world);
            clockBefore = clock.getTime();
            map = MapVariablesWorldComponent.KEY.get(world);
            playAreaBefore = map.getPlayArea();
            online = onlinePlayers(world);
            playerList = playerList(world);
            statusBefore = game.getGameStatus();
            now = world.getTime();
            centre = Vec3d.ofBottomCenter(context.getAbsolutePos(new BlockPos(4, 2, 4)));
            // See BodyDamageGameTest.Round: a test may start inside the fade of Wathe's own stop at server start.
            // 见 BodyDamageGameTest.Round：测试可能在服务器启动时 Wathe 自身停止流程的淡出期间开始。
            if (statusBefore == GameWorldComponent.GameStatus.STOPPING && game.getRoles().isEmpty()) {
                game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
            }
            check(!game.isRunning(), "no round runs when a test starts: " + statusBefore);
            check(!AntiFastRoundComponent.KEY.get(world.getScoreboard()).hasOpenWindow(), "no safe-time window is open");
            check(!RefugeeComponent.isMomentActive(world), "no Lone Walker Moment runs when a test starts");
            // A lamp-less play area of one block, so the Moment's blackout scan is instant (LoneWalkerMomentGameTest).
            // 一格无灯的游戏区，时刻的停电扫描瞬间完成（见 LoneWalkerMomentGameTest）。
            map.setPlayArea(new Box(context.getAbsolutePos(new BlockPos(1, 2, 1))));
            mode.setEnabled(healthMode);
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
        }

        ServerPlayerEntity join(String name, Role role, double east, double south) {
            ServerPlayerEntity player = newPlayer(world, name);
            player.setPosition(centre.add(east, 0.0, south));
            game.addRole(player, role);
            cast.add(player);
            check(world.spawnEntity(player) && world.getPlayers().contains(player), name + " is in the world");
            online.put(player.getUuid(), player);
            playerList.add(player);
            check(GameFunctions.isPlayerPlayingAndAlive(player), "the faked round counts " + name + " as alive");
            return player;
        }

        /** A Sack Ghost at {@code stage} whose substitute death is charged. / 处于指定阶段、替死已充能的布袋鬼。 */
        ServerPlayerEntity ghost(String name, int ghostStage, double east, double south) {
            ServerPlayerEntity ghost = join(name, SparkDlcRoles.sackGhost(), east, south);
            SackGhostComponent state = SackGhostComponent.KEY.get(ghost);
            state.begin(8);
            state.setStage(ghostStage);
            state.setDrawCooldown(0);
            check(state.stage() == ghostStage && state.escapeCooldown() == 0 && state.realmCooldown() == 0,
                    name + " starts at stage " + ghostStage + " with both cooldowns over");
            return ghost;
        }

        /**
         * Fakes a running Final Moment whose Loose End is {@code player} (the trait's own two flags, as
         * {@code SecondStrikeHitGameTest} does). / 伪造一个进行中的终局时刻，其亡命徒为 {@code player}（词条自己的两个标记）。
         */
        void finalMomentLooseEnd(ServerPlayerEntity player) {
            TraitWorldComponent traits = TraitWorldComponent.KEY.get(world);
            check(finalMoment || !traits.isFinalMomentActive(), "no Final Moment runs when the test starts");
            check(game.getRole(player) == WatheRoles.LOOSE_END, "the player plays the Loose End");
            finalMoment = true;
            traits.setFinalMomentActive(true);
            traits.markFinalMomentLooseEnd(player.getUuid());
            check(SparkTraitsApi.isFinalMomentActive(world) && SparkTraitsApi.isFinalMomentLooseEnd(player),
                    "the player is the Final Moment's Loose End");
        }

        /**
         * A Refugee joins, dies and comes due at once: the Lone Walker Moment opens through its real code. Returns
         * the Lone Walker. / 一名难民加入、死亡并立即到期：孤行者时刻经真实代码开启。返回孤行者。
         */
        ServerPlayerEntity openMoment(String name, double east, double south) {
            ServerPlayerEntity refugee = join(name, WatheRoles.CIVILIAN, east, south);
            GameFunctions.killPlayer(refugee, true, null, KNIFE, true);
            check(game.isPlayerDead(refugee.getUuid()), "the Refugee is dead");
            LoneWalkerMomentDriver.open(world, refugee, now);
            check(RefugeeComponent.isMomentActive(world) && GameFunctions.isPlayerPlayingAndAlive(refugee)
                    && LoneWalkerRules.isLoneWalker(game.getRole(refugee)), "the Moment runs and its Lone Walker is up");
            return refugee;
        }

        /** The Lone Walker dies and the next tick rewinds. / 孤行者死亡，下一刻回溯。 */
        void rewind(ServerPlayerEntity loneWalker) {
            GameFunctions.killPlayer(loneWalker, true, null, KNIFE, true);
            check(game.isPlayerDead(loneWalker.getUuid()), "the Lone Walker is dead");
            LoneWalkerMomentDriver.tick(world, ++now);
            check(!RefugeeComponent.isMomentActive(world), "the Moment is over");
        }

        List<PlayerBodyEntity> corpses(ServerPlayerEntity player) {
            UUID uuid = player.getUuid();
            return world.getEntitiesByClass(PlayerBodyEntity.class, new Box(centre, centre).expand(32.0),
                    corpse -> uuid.equals(corpse.getPlayerUuid()));
        }

        void restore() {
            LoneWalkerMomentDriver.reset(world);
            if (finalMoment) {
                TraitWorldComponent.KEY.get(world).clearRoundState();
            }
            for (ServerPlayerEntity player : cast) {
                MagicianPlaybackEntity body = SackGhostRealmService.body(player);
                // INACTIVE while the realms are dropped: no execution, no teleport. / 清理里世界时置为 INACTIVE：不处决、不传送。
                game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
                SackGhostService.reset(player);
                game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
                check(body == null || body.isRemoved(), "no body outlives its test");
            }
            for (ServerPlayerEntity player : cast) {
                UUID uuid = player.getUuid();
                player.clearStatusEffects();
                SwallowedPlayerComponent.KEY.get(player).reset();
                TaotiePlayerComponent.KEY.get(player).reset();
                LastStandService.clearPlayer(player);
                BodyConditionService.reset(player);
                BodyHealthComponent.KEY.get(player).restoreAll();
                SackGhostComponent.KEY.get(player).clear();
                SackGhostFormComponent.KEY.get(player).clear();
                SackGhostVictimComponent.KEY.get(player).clear();
                FinalDeaths.lift(uuid);
                corpses(player).forEach(Entity::discard);
                online.remove(uuid, player);
                playerList.remove(player);
                game.getRoles().remove(uuid);
                game.getGameProfiles().remove(uuid);
                ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().remove(uuid);
                player.remove(Entity.RemovalReason.DISCARDED);
            }
            cast.clear();
            mode.setEnabled(modeBefore);
            map.setPlayArea(playAreaBefore);
            if (clock.getTime() != clockBefore) {
                clock.setTime(clockBefore);
            }
            if (game.getGameStatus() != statusBefore) {
                game.setGameStatus(statusBefore);
            }
        }
    }

    /** Vanilla's list of online players ({@code PlayerManager#getPlayerList}). / 原版在线玩家列表。 */
    @SuppressWarnings("unchecked")
    private static List<ServerPlayerEntity> playerList(ServerWorld world) {
        try {
            Field field = PlayerManager.class.getDeclaredField("players");
            field.setAccessible(true);
            return (List<ServerPlayerEntity>) field.get(world.getServer().getPlayerManager());
        } catch (ReflectiveOperationException e) {
            throw new GameTestException("the player manager has no player list: " + e);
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

    private static ServerPlayerEntity newPlayer(ServerWorld world, String name) {
        check(name.length() <= 16, "a profile name of at most 16 characters: " + name);
        UUID uuid = UUID.nameUUIDFromBytes(("sparkdlc-gametest-sack-ghost-counters-" + name)
                .getBytes(StandardCharsets.UTF_8));
        ServerPlayerEntity player = new ServerPlayerEntity(world.getServer(), world, new GameProfile(uuid, name),
                SyncedClientOptions.createDefault());
        new SilentNetworkHandler(player);
        check(player.networkHandler != null && !player.isSpectator() && !player.isCreative(),
                "a new server player is connected and in survival");
        return player;
    }

    /** Sends nothing. / 不发送任何数据包。 */
    private static final class SilentNetworkHandler extends ServerPlayNetworkHandler {
        SilentNetworkHandler(ServerPlayerEntity player) {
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
