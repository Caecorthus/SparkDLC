package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.SparkDlcEntities;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.attack.api.AttackOutcome;
import dev.caecorthus.sparkdlc.attack.api.Attacks;
import dev.caecorthus.sparkdlc.attack.api.DeathCause;
import dev.caecorthus.sparkdlc.client.role.killer.sackghost.SackGhostInstinctRules;
import dev.caecorthus.sparkdlc.client.role.killer.sackghost.realm.SackGhostBodyOutline;
import dev.caecorthus.sparkdlc.client.role.killer.sackghost.realm.SackGhostBodyOutlineRules;
import dev.caecorthus.sparkdlc.component.AntiFastRoundComponent;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionService;
import dev.caecorthus.sparkdlc.item.ceremonialsword.CeremonialSwordCombatService;
import dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor;
import dev.caecorthus.sparkdlc.role.civilian.guardianangel.GuardianAngelEffects;
import dev.caecorthus.sparkdlc.role.civilian.savior.SaviorPistolService;
import dev.caecorthus.sparkdlc.role.civilian.savior.SaviorRules;
import dev.caecorthus.sparkdlc.role.killer.magician.MagicianPlaybackEntity;
import dev.caecorthus.sparkdlc.role.killer.magician.MagicianPlaybackManager;
import dev.caecorthus.sparkdlc.role.killer.magician.MagicianPuppetHits;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostComponent;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostComponent.Counter;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostEscape;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostFormComponent;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostForms;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostMood;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostProtection;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostRealmService;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostRules;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostTargets;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostVictimComponent;
import dev.caecorthus.sparkdlc.round.revive.FinalDeaths;
import dev.caecorthus.sparkdlc.round.revive.RevivalOfferPackets;
import dev.caecorthus.sparkdlc.round.revive.RevivalOffers;
import dev.doctor4t.wathe.api.Faction;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import io.netty.buffer.Unpooled;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.block.BedBlock;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.enums.BedPart;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.ItemStack;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.PacketCallbacks;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.CustomPayloadC2SPacket;
import net.minecraft.network.packet.c2s.common.SyncedClientOptions;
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
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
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
 * The Sack Ghost's realm: its gates and opening, the lying body and what a weapon does to it, the two untouchable
 * forms (the realm ghost, which only true damage and a body hit reach; the shade, which nothing reaches), the
 * substitute death, the realm melee and its marks, the two ends of the realm and the final deaths. The role's ticker
 * belongs to another part of the feature, so these tests drive {@code SackGhostEscape.tick} and
 * {@code SackGhostRealmService.tick} themselves, in the order the ticker calls them. Where a death is involved the
 * scenario runs in both damage modes.
 * 布袋鬼的里世界：开启门槛与开场、躺卧的本体及武器对它的作用、两种不可触碰的形态（里世界鬼形态只有真实伤害与本体受击能触及；鬼影
 * 什么都触及不到）、替死、里世界近战及其标记、里世界的两种结束方式以及终局死亡。职业计时器属于该功能的另一部分，因此这些测试按
 * 计时器的调用顺序自行驱动 {@code SackGhostEscape.tick} 与 {@code SackGhostRealmService.tick}。凡涉及死亡的场景都在两种伤害模式下
 * 各跑一遍。
 */
public final class SackGhostRealmGameTest implements FabricGameTest {
    private static final Identifier KNIFE = GameConstants.DeathReasons.KNIFE;
    private static final Identifier GUN = GameConstants.DeathReasons.GUN;
    /** The three true-damage reasons of the owner's ruling. / 所有者裁定的三种真实伤害死因。 */
    private static final List<Identifier> TRUE_DAMAGE = List.of(SaviorRules.PISTOL_DEATH_REASON,
            SaviorRules.LIGHTSABER_DEATH_REASON, SparkDlcDeathReasons.CEREMONIAL_BLADE);
    private static final boolean[] MODES = {false, true};

    // ==================== gates and opening / 门槛与开场 ====================

    /**
     * The realm opens only for a living Sack Ghost at stage 3 whose cooldown is over and who is not the shade; it
     * lasts 30 s (40 s at stage 4), lays a held puppet down as the body and cannot be opened twice.
     * 里世界只为处于 3 阶段、冷却结束且不是鬼影的存活布袋鬼开启；持续 30 秒（4 阶段 40 秒），放下一具被持有的皮套作为本体，且不能
     * 重复开启。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theRealmOpensOnlyThroughItsGates(TestContext context) {
        Stage stage = new Stage(context, false);
        try {
            ServerPlayerEntity ghost = stage.ghost("gate_ghost", 2, 0.0, 0.0);
            ServerPlayerEntity civilian = stage.join("gate_civ", WatheRoles.CIVILIAN, 2.0, 0.0);
            SackGhostComponent state = SackGhostComponent.KEY.get(ghost);

            SackGhostRealmService.tryOpen(ghost);
            check(!SackGhostRealmService.isOpen(ghost) && !state.realmOpen(), "stage 2 opens nothing");
            SackGhostRealmService.tryOpen(civilian);
            check(!SackGhostRealmService.isOpen(civilian), "nobody but a Sack Ghost opens it");

            state.setStage(3);
            state.setRealmCooldown(100);
            SackGhostRealmService.tryOpen(ghost);
            check(!SackGhostRealmService.isOpen(ghost), "nor does a ghost whose realm is on cooldown");
            state.setRealmCooldown(0);

            SackGhostForms.set(ghost, SackGhostFormComponent.SHADE);
            SackGhostRealmService.tryOpen(ghost);
            check(!SackGhostRealmService.isOpen(ghost), "nor the shade");
            SackGhostForms.clear(ghost, SackGhostFormComponent.SHADE);

            stage.game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
            SackGhostRealmService.tryOpen(ghost);
            stage.game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            check(!SackGhostRealmService.isOpen(ghost), "nor anyone outside a running round");

            SackGhostRealmService.tryOpen(ghost);
            MagicianPlaybackEntity body = SackGhostRealmService.body(ghost);
            check(SackGhostRealmService.isOpen(ghost) && state.realmOpen()
                            && state.realmRemaining() == SackGhostRules.REALM_DURATION_STAGE_3_TICKS
                            && SackGhostForms.has(ghost, SackGhostFormComponent.REALM)
                            && hasSpeed(ghost, SackGhostRules.REALM_SPEED_MODIFIER_ID),
                    "a stage 3 ghost opens the realm for 30 s and becomes the ghost form");
            check(body != null && !body.isRemoved() && MagicianPlaybackManager.isHeld(body)
                            && MagicianPlaybackManager.isLive(body)
                            && MagicianPlaybackManager.livePuppets(stage.world).contains(body)
                            && body.getPose() == EntityPose.SLEEPING && state.bodyEntityId() == body.getId()
                            && body.getPos().distanceTo(ghost.getPos()) < 1.0e-6,
                    "the body is a held puppet lying where the ghost stood");
            // The lying box is the drawn body, not the standing one. / 躺卧的碰撞箱对应所画出的身体，而不是站立的。
            Box box = body.getBoundingBox();
            check(box.getLengthY() < 0.6 && Math.max(box.getLengthX(), box.getLengthZ()) > 1.5,
                    "the body's box lies down: " + box);
            check(MagicianPuppetHits.isHittablePuppet(civilian, body)
                    && !MagicianPuppetHits.isHittablePuppet(ghost, body), "weapons of others reach it, its owner's do not");

            SackGhostRealmService.tryOpen(ghost);
            check(SackGhostRealmService.body(ghost) == body
                            && state.realmRemaining() == SackGhostRules.REALM_DURATION_STAGE_3_TICKS,
                    "an open realm is not opened again");

            SackGhostRealmService.end(ghost, false);
            check(!SackGhostRealmService.isOpen(ghost) && !state.realmOpen() && body.isRemoved()
                            && !MagicianPlaybackManager.isHeld(body) && SackGhostRealmService.body(ghost) == null
                            && !SackGhostForms.has(ghost, SackGhostFormComponent.REALM)
                            && !hasSpeed(ghost, SackGhostRules.REALM_SPEED_MODIFIER_ID)
                            && state.realmCooldown() == SackGhostRules.REALM_COOLDOWN_TICKS && state.bodyEntityId() < 0
                            || fail("the end: open " + SackGhostRealmService.isOpen(ghost) + ", body removed "
                            + body.isRemoved() + ", cooldown " + state.realmCooldown() + ", body id "
                            + state.bodyEntityId()),
                    "the end removes the body and the form and starts the 120 s cooldown");

            ServerPlayerEntity elder = stage.ghost("gate_elder", 4, 0.0, 3.0);
            SackGhostRealmService.tryOpen(elder);
            check(SackGhostComponent.KEY.get(elder).realmRemaining() == SackGhostRules.REALM_DURATION_STAGE_4_TICKS,
                    "a stage 4 realm lasts 40 s");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /**
     * The lying body is outlined for everyone (owner 2026-12-14), from what the server syncs: the body carries the
     * held-body flag in its tracked data (sent to every client that tracks it), and the client's own outline function
     * answers the Sack Ghost's role colour for it, not the realm cyan, with no viewer input. The flag lasts while the
     * realm stands still (the server's per-tick sweep, without the ghost's paused ticker, keeps the body); the end
     * removes the body. A Magician's playback copying the ghost and lying asleep never carries it.
     * 躺卧的本体对所有人描边（所有者 2026-12-14），依据服务端同步的信息：本体在追踪数据中带有“被持有的身体”标记（发送给每个追踪它的
     * 客户端），客户端自己的描边函数对它给出布袋鬼的职业色而不是里世界的青色，且不读取观察者。里世界停走时标记仍在（服务端每刻的清扫在
     * 布袋鬼计时器暂停时保留本体）；结束时本体被移除。复制布袋鬼并躺着睡觉的魔术师回放永远不会带这个标记。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theLyingBodyIsOutlinedForEveryoneInTheGhostsColour(TestContext context) {
        check(SackGhostBodyOutlineRules.COLOR == SackGhostRules.ROLE_COLOR
                        && SackGhostBodyOutlineRules.COLOR != SackGhostInstinctRules.LOW_SAN_COLOR
                        && SackGhostBodyOutlineRules.NONE == -1
                        && SackGhostBodyOutlineRules.color(true) == SackGhostBodyOutlineRules.COLOR
                        && SackGhostBodyOutlineRules.color(false) == SackGhostBodyOutlineRules.NONE,
                "the role colour for a held body, not the realm cyan, nothing otherwise");
        Stage stage = new Stage(context, false);
        MagicianPlaybackEntity replay = null;
        try {
            ServerPlayerEntity ghost = stage.ghost("outline_ghost", 3, 0.0, 0.0);
            ServerPlayerEntity magician = stage.join("outline_magician", WatheRoles.KILLER, 2.0, 0.0);
            stage.join("outline_civ", WatheRoles.CIVILIAN, -2.0, 0.0);
            SackGhostComponent state = SackGhostComponent.KEY.get(ghost);

            // A Magician's playback disguised as the ghost and replaying a sleep, spawned as a playback is.
            // 伪装成布袋鬼并回放睡觉的魔术师回放，按回放的方式生成。
            replay = new MagicianPlaybackEntity(SparkDlcEntities.magicianPlayback(), stage.world);
            replay.setIdentity(magician.getUuid(), ghost.getUuid(), ghost.getGameProfile().getName());
            replay.refreshPositionAndAngles(stage.centre.x, stage.centre.y + 0.12, stage.centre.z + 3.0, 0.0F, 0.0F);
            replay.setPose(EntityPose.SLEEPING);
            check(stage.world.spawnEntity(replay), "the replay is spawned");

            SackGhostRealmService.tryOpen(ghost);
            MagicianPlaybackEntity body = SackGhostRealmService.body(ghost);
            check(SackGhostRealmService.isOpen(ghost) && body != null, "the realm is open and the body lies");
            check(body.isHeldBody() && heldBodySent(body),
                    "the body carries the held-body flag in what its spawn sends to every tracking client");
            check(SackGhostBodyOutline.color(body) == SackGhostRules.ROLE_COLOR,
                    "the client's outline answers the Sack Ghost's colour for the body, for any viewer");
            check(replay.isInPose(EntityPose.SLEEPING) && !replay.isHeldBody() && !heldBodySent(replay)
                            && SackGhostBodyOutline.color(replay) == SackGhostBodyOutlineRules.NONE,
                    "a sleeping Magician replay of the ghost is not outlined");
            check(SackGhostBodyOutline.color(ghost) == SackGhostBodyOutlineRules.NONE,
                    "nor is any player");

            // A paused realm: the ghost's ticker does not run, only the service's per-tick sweep does.
            // 暂停的里世界：布袋鬼的计时器不运行，只有服务的每刻清扫运行。
            int remaining = state.realmRemaining();
            for (int i = 0; i < 40; i++) {
                sweep(stage.world.getServer());
            }
            check(SackGhostRealmService.isOpen(ghost) && state.realmRemaining() == remaining && !body.isRemoved()
                            && body.isHeldBody() && SackGhostBodyOutline.color(body) == SackGhostRules.ROLE_COLOR,
                    "a paused realm keeps its body and the outline");

            SackGhostRealmService.end(ghost, false);
            check(body.isRemoved() && SackGhostRealmService.body(ghost) == null,
                    "the end removes the body, and the outline with it");
        } finally {
            if (replay != null) {
                replay.discard();
            }
            stage.restore();
        }
        context.complete();
    }

    /** The realm service's per-server-tick sweep (private). / 里世界服务每服务器刻的清扫（私有）。 */
    private static void sweep(net.minecraft.server.MinecraftServer server) {
        try {
            Method method = SackGhostRealmService.class.getDeclaredMethod("sweep", net.minecraft.server.MinecraftServer.class);
            method.setAccessible(true);
            method.invoke(null, server);
        } catch (ReflectiveOperationException e) {
            throw new GameTestException("SackGhostRealmService.sweep: " + e);
        }
    }

    /**
     * Whether the entity's spawn data (its non-default tracked entries, what a newly tracking client receives) holds
     * the held-body flag set.
     * 实体的生成数据（非默认的追踪条目，即新开始追踪的客户端收到的内容）中是否带有已设置的“被持有的身体”标记。
     */
    private static boolean heldBodySent(MagicianPlaybackEntity puppet) {
        try {
            Field field = MagicianPlaybackEntity.class.getDeclaredField("HELD_BODY");
            field.setAccessible(true);
            int id = ((net.minecraft.entity.data.TrackedData<?>) field.get(null)).id();
            List<net.minecraft.entity.data.DataTracker.SerializedEntry<?>> sent =
                    puppet.getDataTracker().getChangedEntries();
            return sent != null && sent.stream().anyMatch(entry -> entry.id() == id && Boolean.TRUE.equals(entry.value()));
        } catch (ReflectiveOperationException e) {
            throw new GameTestException("MagicianPlaybackEntity.HELD_BODY: " + e);
        }
    }

    /**
     * The opening: darkness for everyone alive, the two-second freeze for the ghost's enemies only, and no melee
     * until it is over.
     * 开场：所有存活者陷入黑暗，只有布袋鬼的敌人被定住两秒，并且在此期间不能近战。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theOpeningFreezesEnemiesNotKillerTeammates(TestContext context) {
        Stage stage = new Stage(context, false);
        try {
            ServerPlayerEntity ghost = stage.ghost("open_ghost", 3, 0.0, 0.0);
            ServerPlayerEntity civilian = stage.join("open_civ", WatheRoles.CIVILIAN, 2.0, 0.0);
            ServerPlayerEntity killer = stage.join("open_killer", WatheRoles.KILLER, 0.0, 2.0);
            SackGhostRealmService.tryOpen(ghost);
            check(SackGhostRealmService.isOpen(ghost), "the realm is open");
            check(SackGhostVictimComponent.KEY.get(civilian).suppressTicks() == SackGhostRules.REALM_OPENING_LOCK_TICKS,
                    "an enemy is frozen for the opening");
            check(SackGhostVictimComponent.KEY.get(killer).suppressTicks() == 0
                    && SackGhostVictimComponent.KEY.get(ghost).suppressTicks() == 0, "a killer teammate is not");
            check(civilian.hasStatusEffect(StatusEffects.DARKNESS) && killer.hasStatusEffect(StatusEffects.DARKNESS),
                    "everyone alive goes dark");

            float before = SackGhostMood.mood(civilian);
            check(attack(ghost, civilian) == ActionResult.FAIL && SackGhostMood.mood(civilian) == before,
                    "the ghost cannot hit during the opening, and its fist does nothing else");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    // ==================== the ghost form / 鬼形态 ====================

    /**
     * The heart of the role (owner 2026-12-09): the realm ghost voids a knife and a gun whatever they pierce, and
     * the Savior Pistol, the Savior Lightsaber and the Ceremonial Sword kill it; the substitute death, though
     * charged, does not answer those three in the realm.
     * 该职业的核心（所有者 2026-12-09）：里世界鬼形态使小刀与枪无效，无论其穿透多少；救世主手枪、救世主光剑与仪式剑能杀死它；即使
     * 替死已充能，在里世界中也不对这三者作答。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theRealmGhostVoidsEverythingButTrueDamage(TestContext context) {
        for (boolean pool : MODES) {
            Stage stage = new Stage(context, pool);
            String mode = pool ? " (health mode)" : " (classic mode)";
            try {
                ServerPlayerEntity savior = stage.join("form_att" + tag(pool), WatheRoles.CIVILIAN, 2.0, 0.0);
                ServerPlayerEntity ghost = stage.ghost("form_ghost" + tag(pool), 3, 0.0, 0.0);
                SackGhostRealmService.tryOpen(ghost);
                check(SackGhostRealmService.isOpen(ghost), "the realm is open" + mode);
                for (Identifier reason : List.of(KNIFE, GUN, GameConstants.DeathReasons.BAT)) {
                    for (int pierce : new int[] {0, 1, Integer.MAX_VALUE}) {
                        AttackOutcome outcome = strike(ghost, savior, reason, pierce);
                        check(outcome == AttackOutcome.VOIDED && GameFunctions.isPlayerPlayingAndAlive(ghost)
                                        && SackGhostRealmService.isOpen(ghost) && !SackGhostEscape.inShade(ghost)
                                        && BodyHealthComponent.KEY.get(ghost).totalHealth()
                                        == BodyHealthComponent.KEY.get(ghost).totalMaxHealth(),
                                reason + " piercing " + pierce + " is voided by the ghost form" + mode + ": " + outcome);
                    }
                }
                check(SackGhostComponent.KEY.get(ghost).escapeCooldown() == 0, "and the substitute death is unspent");

                int index = 0;
                for (Identifier reason : TRUE_DAMAGE) {
                    ServerPlayerEntity victim = index == 0 ? ghost
                            : stage.ghost("form_g" + index + tag(pool), 3, 0.0, 3.0 * index);
                    if (index > 0) {
                        SackGhostRealmService.tryOpen(victim);
                    }
                    index++;
                    MagicianPlaybackEntity body = SackGhostRealmService.body(victim);
                    check(SackGhostRealmService.isOpen(victim) && body != null
                            && SackGhostComponent.KEY.get(victim).escapeCooldown() == 0,
                            "a realm ghost with a charged substitute death" + mode);
                    AttackOutcome outcome = strike(victim, savior, reason, SaviorRules.SHIELD_LAYERS_PIERCED);
                    check(outcome.killRan() && stage.game.isPlayerDead(victim.getUuid())
                                    && !SackGhostEscape.inShade(victim),
                            reason + " kills the realm ghost; the substitute death does not answer" + mode + ": "
                                    + outcome);
                    check(!SackGhostRealmService.isOpen(victim) && body.isRemoved()
                                    && !SackGhostForms.intangible(victim),
                            "and its death ends the realm" + mode);
                    DeathCause cause = DeathCause.last(victim);
                    check(cause != null && reason.equals(cause.weapon()) && cause.attacker() == savior,
                            "the death is the weapon's and the attacker's" + mode + ": " + cause);
                }
            } finally {
                stage.restore();
            }
        }
        context.complete();
    }

    /**
     * Outside the realm the three weapons are weapons like any other: a charged substitute death answers them.
     * 在里世界之外，这三件武器与其他武器无异：已充能的替死会接下它们。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void outsideTheRealmTheSubstituteDeathAnswersTheThreeWeapons(TestContext context) {
        for (boolean pool : MODES) {
            Stage stage = new Stage(context, pool);
            String mode = pool ? " (health mode)" : " (classic mode)";
            try {
                ServerPlayerEntity savior = stage.join("out_att" + tag(pool), WatheRoles.CIVILIAN, 2.0, 0.0);
                int index = 0;
                for (Identifier reason : TRUE_DAMAGE) {
                    ServerPlayerEntity ghost = stage.ghost("out_g" + index + tag(pool), 3, 0.0, 3.0 * index++);
                    SackGhostComponent state = SackGhostComponent.KEY.get(ghost);
                    AttackOutcome outcome = strike(ghost, savior, reason, SaviorRules.SHIELD_LAYERS_PIERCED);
                    check(GameFunctions.isPlayerPlayingAndAlive(ghost) && SackGhostEscape.inShade(ghost)
                                    && state.escapeCooldown() == SackGhostRules.ESCAPE_COOLDOWN_TICKS
                                    && state.escapeRemaining() == SackGhostRules.ESCAPE_DURATION_TICKS,
                            reason + " outside the realm is answered by the substitute death" + mode + ": " + outcome);
                    check(outcome.killRan() && !stage.game.isPlayerDead(ghost.getUuid())
                            && stage.corpses(ghost).isEmpty(), "the kill ran and was taken back" + mode + ": " + outcome);
                }
            } finally {
                stage.restore();
            }
        }
        context.complete();
    }

    /**
     * The three weapons themselves, through their own server paths (classic mode, where each hit is a kill): the
     * Savior Pistol's shot, the Savior Lightsaber's strike and the Ceremonial Sword's slash kill a realm ghost whose
     * substitute death is charged. None of the holders is a Savior or a Grand Witch: an item reads no role.
     * 三件武器本身，经各自的服务端路径（原模式，每次命中即击杀）：救世主手枪的射击、救世主光剑的挥砍与仪式剑的斩击都能杀死替死已
     * 充能的里世界鬼形态。持有者都不是救世主或大魔女：物品不读取职业。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theThreeWeaponsThemselvesKillTheRealmGhost(TestContext context) {
        Stage stage = new Stage(context, false);
        try {
            // Each holder joins after the opening, whose two-second freeze stops an enemy's weapons like any stun.
            // 每名持有者都在开场之后加入：开场的两秒压制与其他眩晕一样会让敌人的武器失效。
            // The Savior Pistol. / 救世主手枪。
            ServerPlayerEntity shot = stage.ghost("real_shot", 3, 0.0, 0.0);
            SackGhostRealmService.tryOpen(shot);
            check(SackGhostRealmService.isOpen(shot), "the first realm is open");
            ServerPlayerEntity holder = stage.join("real_holder_a", WatheRoles.CIVILIAN, 0.0, -2.0);
            holder.setStackInHand(Hand.MAIN_HAND, new ItemStack(SparkDlcItems.saviorPistol()));
            face(holder, shot);
            saviorShot(holder, shot);
            checkKilledInRealm(stage, shot, holder, SaviorRules.PISTOL_DEATH_REASON, "the Savior Pistol");

            // The Savior Lightsaber. / 救世主光剑。
            ServerPlayerEntity cut = stage.ghost("real_cut", 3, 0.0, 0.0);
            SackGhostRealmService.tryOpen(cut);
            check(SackGhostRealmService.isOpen(cut), "the second realm is open");
            holder = stage.join("real_holder_b", WatheRoles.CIVILIAN, 0.0, -2.0);
            holder.setStackInHand(Hand.MAIN_HAND, new ItemStack(SparkDlcItems.saviorLightsaber()));
            face(holder, cut);
            charge(holder);
            check(attack(holder, cut) == ActionResult.SUCCESS, "the lightsaber strike is accepted");
            checkKilledInRealm(stage, cut, holder, SaviorRules.LIGHTSABER_DEATH_REASON, "the Savior Lightsaber");

            // The Ceremonial Sword. / 仪式剑。
            ServerPlayerEntity slashed = stage.ghost("real_slash", 3, 0.0, 0.0);
            SackGhostRealmService.tryOpen(slashed);
            check(SackGhostRealmService.isOpen(slashed), "the third realm is open");
            holder = stage.join("real_holder_c", WatheRoles.CIVILIAN, 0.0, -2.0);
            holder.setStackInHand(Hand.MAIN_HAND, new ItemStack(SparkDlcItems.ceremonialSword()));
            face(holder, slashed);
            CeremonialSwordCombatService.killWithCeremonialSword(holder, slashed,
                    CeremonialSwordCombatService.Blow.SLASH);
            checkKilledInRealm(stage, slashed, holder, SparkDlcDeathReasons.CEREMONIAL_BLADE, "the Ceremonial Sword");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    private static void checkKilledInRealm(Stage stage, ServerPlayerEntity ghost, ServerPlayerEntity holder,
                                           Identifier reason, String weapon) {
        DeathCause cause = DeathCause.last(ghost);
        check(stage.game.isPlayerDead(ghost.getUuid()) && !SackGhostEscape.inShade(ghost)
                        && !SackGhostRealmService.isOpen(ghost),
                weapon + " kills the realm ghost and ends its realm");
        check(cause != null && reason.equals(cause.weapon()) && cause.attacker() == holder,
                weapon + "'s kill is its own: " + cause);
    }

    // ==================== the body / 本体 ====================

    /**
     * A weapon that reaches the lying body is that weapon's attack on the ghost: it kills a ghost whose substitute
     * death is on cooldown, turns one whose substitute death is charged into the shade (the realm ends either way),
     * is absorbed by a shield without ending the realm, and is a miss for a killer teammate and the owner. True
     * damage on the body kills even with the substitute death charged.
     * 触及躺卧本体的武器即该武器对布袋鬼的攻击：替死在冷却时杀死布袋鬼，替死已充能时把它变为鬼影（两种情况里世界都结束），被护盾吸收
     * 时里世界不结束；杀手队友与主人本人的命中按未命中处理。对本体的真实伤害即使替死已充能也会致死。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aWeaponOnTheBodyIsTheWeaponsAttackOnTheGhost(TestContext context) {
        for (boolean pool : MODES) {
            Stage stage = new Stage(context, pool);
            String mode = pool ? " (health mode)" : " (classic mode)";
            try {
                ServerPlayerEntity civilian = stage.join("body_civ" + tag(pool), WatheRoles.CIVILIAN, 2.0, 0.0);
                ServerPlayerEntity teammate = stage.join("body_mate" + tag(pool), WatheRoles.KILLER, -2.0, 0.0);

                // On cooldown: the owner dies. / 冷却中：主人死亡。
                ServerPlayerEntity spent = stage.ghost("body_spent" + tag(pool), 3, 0.0, 0.0);
                SackGhostComponent spentState = SackGhostComponent.KEY.get(spent);
                spentState.setEscapeCooldown(500);
                SackGhostRealmService.tryOpen(spent);
                MagicianPlaybackEntity body = SackGhostRealmService.body(spent);
                check(body != null, "the body lies" + mode);
                check(!MagicianPlaybackManager.endPuppet(body, teammate, KNIFE, "knife")
                                && !MagicianPlaybackManager.endPuppet(body, spent, KNIFE, "knife")
                                && SackGhostRealmService.isOpen(spent) && GameFunctions.isPlayerPlayingAndAlive(spent),
                        "a killer teammate's and the owner's own weapon miss the body" + mode);
                check(MagicianPlaybackManager.endPuppet(body, civilian, KNIFE, "knife"), "a knife hits the body" + mode);
                DeathCause cause = DeathCause.last(spent);
                check(stage.game.isPlayerDead(spent.getUuid()) && !SackGhostRealmService.isOpen(spent)
                                && body.isRemoved() && cause != null && KNIFE.equals(cause.weapon())
                                && cause.attacker() == civilian,
                        "and kills the owner as the knife's kill, ending the realm" + mode + ": " + cause);
                check(stage.corpses(teammate).isEmpty() && stage.corpses(civilian).isEmpty(),
                        "no decoy corpse is left for anyone else" + mode);

                // Charged: the shade. / 已充能：鬼影。
                ServerPlayerEntity charged = stage.ghost("body_charged" + tag(pool), 3, 0.0, 3.0);
                SackGhostComponent chargedState = SackGhostComponent.KEY.get(charged);
                SackGhostRealmService.tryOpen(charged);
                body = SackGhostRealmService.body(charged);
                check(body != null && MagicianPlaybackManager.endPuppet(body, civilian, GUN, "gun"),
                        "a gun hits the second body" + mode);
                check(GameFunctions.isPlayerPlayingAndAlive(charged) && SackGhostEscape.inShade(charged)
                                && !SackGhostForms.has(charged, SackGhostFormComponent.REALM)
                                && !SackGhostRealmService.isOpen(charged) && body.isRemoved()
                                && chargedState.escapeCooldown() == SackGhostRules.ESCAPE_COOLDOWN_TICKS
                                && chargedState.realmCooldown() == SackGhostRules.REALM_COOLDOWN_TICKS,
                        "the substitute death answers: the realm ends and the ghost is the shade" + mode);

                // A shield absorbs it; the realm goes on. / 护盾吸收；里世界继续。
                ServerPlayerEntity shielded = stage.ghost("body_shield" + tag(pool), 3, 0.0, 6.0);
                SackGhostRealmService.tryOpen(shielded);
                body = SackGhostRealmService.body(shielded);
                shielded.addStatusEffect(new StatusEffectInstance(GuardianAngelEffects.guardianShield(), 400, 0));
                check(body != null && MagicianPlaybackManager.endPuppet(body, civilian, KNIFE, "knife"),
                        "a knife hits the shielded ghost's body" + mode);
                check(!shielded.hasStatusEffect(GuardianAngelEffects.guardianShield())
                                && GameFunctions.isPlayerPlayingAndAlive(shielded)
                                && SackGhostRealmService.isOpen(shielded) && !body.isRemoved()
                                && SackGhostForms.has(shielded, SackGhostFormComponent.REALM)
                                && !SackGhostEscape.inShade(shielded)
                                && SackGhostComponent.KEY.get(shielded).escapeCooldown() == 0,
                        "the shield takes it: nobody dies, nothing is spent but the shield, the realm goes on" + mode);

                // True damage on the body, substitute death charged: death. / 对本体的真实伤害，替死已充能：死亡。
                check(MagicianPlaybackManager.endPuppet(body, civilian, SaviorRules.PISTOL_DEATH_REASON, "pistol")
                                && stage.game.isPlayerDead(shielded.getUuid()) && !SackGhostEscape.inShade(shielded)
                                && !SackGhostRealmService.isOpen(shielded),
                        "the Savior Pistol on the body kills through a charged substitute death" + mode);
            } finally {
                stage.restore();
            }
        }
        context.complete();
    }

    // ==================== melee and marks / 近战与标记 ====================

    /**
     * The realm melee: 50 SAN (70 at stage 4) boosted by the realm, once a second, marks at an empty mood; a target
     * without real mood loses 10 of 20 virtual health and is marked after two hits; a killer teammate is never hit.
     * 里世界近战：50 SAN（4 阶段 70），带里世界加成，每秒一次，心情值归零即标记；没有真实心情值的目标失去 20 点虚拟血量中的 10 点，
     * 两击后被标记；杀手队友永远不会被击中。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theRealmMeleeDrainsAndMarks(TestContext context) {
        Stage stage = new Stage(context, false);
        try {
            ServerPlayerEntity ghost = stage.ghost("melee_ghost", 3, 0.0, 0.0);
            ServerPlayerEntity civilian = stage.join("melee_civ", WatheRoles.CIVILIAN, 2.0, 0.0);
            ServerPlayerEntity teammate = stage.join("melee_mate", WatheRoles.KILLER, -2.0, 0.0);
            ServerPlayerEntity far = stage.join("melee_far", WatheRoles.CIVILIAN, 6.0, 0.0);
            Role fakeMood = WatheRoles.ROLES.stream()
                    .filter(role -> role.getFaction() == Faction.NEUTRAL && role.getMoodType() == Role.MoodType.FAKE)
                    .findFirst().orElseThrow(() -> new GameTestException("no neutral role with a fake mood"));
            ServerPlayerEntity neutral = stage.join("melee_neutral", fakeMood, 0.0, 2.0);
            check(!SackGhostMood.hasRealMood(neutral) && SackGhostTargets.roleEnemy(ghost, neutral, stage.game),
                    fakeMood.identifier() + " is an enemy without real mood");
            SackGhostComponent state = SackGhostComponent.KEY.get(ghost);
            PlayerMoodComponent.KEY.get(civilian).setMood(1.0F);
            PlayerMoodComponent.KEY.get(far).setMood(1.0F);

            SackGhostRealmService.tryOpen(ghost);
            realmTicks(ghost, SackGhostRules.REALM_OPENING_LOCK_TICKS);
            check(SackGhostRealmService.isOpen(ghost) && state.hitCooldown() == 0, "the opening is over");

            check(attack(ghost, far) == ActionResult.FAIL && SackGhostMood.mood(far) == 1.0F
                    && state.hitCooldown() == 0, "a victim out of reach is not hit");
            check(attack(ghost, teammate) == ActionResult.FAIL && state.hitCooldown() == 0
                    && state.markCount() == 0, "a killer teammate is not hit");

            float fearBefore = state.fear();
            check(attack(ghost, civilian) == ActionResult.FAIL, "the realm melee replaces the fist");
            float expected = SackGhostRules.moodAfterDrain(1.0F, SackGhostRules.realmMeleeSan(3), true);
            check(SackGhostRules.realmMeleeSan(3) == 50 && Math.abs(SackGhostMood.mood(civilian) - expected) < 1.0e-5F
                            && expected > 0.0F && expected < 0.5F,
                    "a hit drains 50 SAN, boosted: " + SackGhostMood.mood(civilian) + " vs " + expected);
            check(state.hitCooldown() == SackGhostRules.HIT_INTERVAL_TICKS && state.fear() > fearBefore
                            && !state.isMarked(civilian.getUuid())
                            && SackGhostVictimComponent.KEY.get(civilian).realmHitFlash() > 0,
                    "it feeds the fear, starts the one-second interval and marks nobody above 0");
            attack(ghost, civilian);
            check(Math.abs(SackGhostMood.mood(civilian) - expected) < 1.0e-5F, "no second hit inside the interval");

            realmTicks(ghost, SackGhostRules.HIT_INTERVAL_TICKS);
            attack(ghost, civilian);
            check(SackGhostRules.isEmptyMood(SackGhostMood.mood(civilian)) && state.isMarked(civilian.getUuid())
                            && SackGhostVictimComponent.KEY.get(civilian).condemned(),
                    "the hit that empties the mood marks the victim");

            // Virtual health: 10 of 20 a hit. / 虚拟血量：每击 20 点中的 10 点。
            realmTicks(ghost, SackGhostRules.HIT_INTERVAL_TICKS);
            attack(ghost, neutral);
            check(state.virtualHealth(neutral.getUuid()) == 10 && !state.isMarked(neutral.getUuid()),
                    "the first hit takes half the virtual health: " + state.virtualHealth(neutral.getUuid()));
            realmTicks(ghost, SackGhostRules.HIT_INTERVAL_TICKS);
            attack(ghost, neutral);
            check(state.virtualHealth(neutral.getUuid()) == 0 && state.isMarked(neutral.getUuid())
                    && state.markCount() == 2, "the second hit marks the neutral");
            SackGhostRealmService.end(ghost, false);

            // Stage 4: 70 SAN, one hit from a full mood. / 4 阶段：70 SAN，满心情值一击归零。
            // Inside the test's own walls: the barrier around a test structure blocks the line of sight.
            // 位于本测试自己的围墙之内：测试结构外围的屏障方块会挡住视线。
            ServerPlayerEntity elder = stage.ghost("melee_elder", 4, 2.0, -2.0);
            SackGhostComponent elderState = SackGhostComponent.KEY.get(elder);
            PlayerMoodComponent.KEY.get(far).setMood(1.0F);
            far.setPosition(elder.getPos().add(-1.5, 0.0, 0.0));
            SackGhostRealmService.tryOpen(elder);
            check(SackGhostRealmService.isOpen(elder), "the stage 4 realm is open");
            realmTicks(elder, SackGhostRules.REALM_OPENING_LOCK_TICKS);
            attack(elder, far);
            check(SackGhostRules.realmMeleeSan(4) == 70 && elderState.hitCooldown() == SackGhostRules.HIT_INTERVAL_TICKS,
                    "the stage 4 hit lands");
            check(SackGhostRules.isEmptyMood(SackGhostMood.mood(far)) && elderState.isMarked(far.getUuid()),
                    "a stage 4 hit drains 70 SAN, boosted, and marks at once: " + SackGhostMood.mood(far));
        } finally {
            stage.restore();
        }
        context.complete();
    }

    // ==================== the two ends / 两种结束 ====================

    /**
     * The natural end executes the marked with the condemned reason, shield or not, and seals them: no revival offer
     * reaches them, while an ordinary dead player is still offered one. The unmarked live on.
     * 自然结束以“被判决”的死因处决被标记者（无论有无护盾），并将其封存：复活邀请到不了他们手上，而普通死者仍能收到。未被标记者存活。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theNaturalEndExecutesTheMarkedForGood(TestContext context) {
        for (boolean pool : MODES) {
            Stage stage = new Stage(context, pool);
            String mode = pool ? " (health mode)" : " (classic mode)";
            try {
                ServerPlayerEntity ghost = stage.ghost("end_ghost" + tag(pool), 4, 0.0, 0.0);
                ServerPlayerEntity marked = stage.join("end_marked" + tag(pool), WatheRoles.CIVILIAN, 2.0, 0.0);
                ServerPlayerEntity spared = stage.join("end_spared" + tag(pool), WatheRoles.CIVILIAN, 0.0, 2.0);
                ServerPlayerEntity ordinary = stage.join("end_plain" + tag(pool), WatheRoles.CIVILIAN, 6.0, 6.0);
                SackGhostComponent state = SackGhostComponent.KEY.get(ghost);
                PlayerMoodComponent.KEY.get(marked).setMood(1.0F);
                announceOfferChannel(marked);
                announceOfferChannel(ordinary);

                SackGhostRealmService.tryOpen(ghost);
                realmTicks(ghost, SackGhostRules.REALM_OPENING_LOCK_TICKS);
                attack(ghost, marked);
                check(state.isMarked(marked.getUuid()) && state.markCount() == 1, "one victim is marked" + mode);
                marked.addStatusEffect(new StatusEffectInstance(GuardianAngelEffects.guardianShield(), 400, 0));

                state.set(Counter.REALM_REMAINING, 1);
                realmTicks(ghost, 1);
                DeathCause cause = DeathCause.last(marked);
                check(!SackGhostRealmService.isOpen(ghost) && stage.game.isPlayerDead(marked.getUuid())
                                && cause != null && SparkDlcDeathReasons.SACK_GHOST_CONDEMNED.equals(cause.rawReason())
                                && cause.attacker() == ghost,
                        "the natural end executes the marked, shield or not" + mode + ": " + cause);
                check(GameFunctions.isPlayerPlayingAndAlive(spared) && GameFunctions.isPlayerPlayingAndAlive(ghost)
                                && !SackGhostVictimComponent.KEY.get(marked).condemned()
                                && state.markCount() == 0 && state.realmCooldown() == SackGhostRules.REALM_COOLDOWN_TICKS,
                        "nobody else dies and the marks are gone" + mode);

                GameFunctions.killPlayer(ordinary, true, null, GameConstants.DeathReasons.GENERIC, true);
                check(stage.game.isPlayerDead(ordinary.getUuid()) && marked.isSpectator() && ordinary.isSpectator(),
                        "an ordinary death beside it" + mode);
                check(FinalDeaths.isSealed(marked.getUuid()) && !FinalDeaths.isSealed(ordinary.getUuid())
                        && !FinalDeaths.isSealed(spared.getUuid()), "only the executed is sealed" + mode);
                List<Boolean> plainAnswers = new ArrayList<>();
                UUID plain = RevivalOffers.offer(ordinary, plainAnswers::add);
                check(plain != null, "an ordinary dead player is offered a revival" + mode);
                RevivalOffers.cancel(ordinary, plain);
                List<Boolean> answers = new ArrayList<>();
                check(RevivalOffers.offer(marked, answers::add) == null && answers.isEmpty()
                        && !RevivalOffers.hasOpenOffer(marked), "a final death is offered none" + mode);
            } finally {
                stage.restore();
            }
        }
        context.complete();
    }

    /**
     * An interrupted end executes nobody: the marks are dropped and nobody is sealed.
     * 被中断的结束不处决任何人：标记作废，也没有人被封存。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void anInterruptedEndExecutesNobody(TestContext context) {
        Stage stage = new Stage(context, false);
        try {
            ServerPlayerEntity ghost = stage.ghost("cut_ghost", 4, 0.0, 0.0);
            ServerPlayerEntity marked = stage.join("cut_marked", WatheRoles.CIVILIAN, 2.0, 0.0);
            SackGhostComponent state = SackGhostComponent.KEY.get(ghost);
            PlayerMoodComponent.KEY.get(marked).setMood(1.0F);
            SackGhostRealmService.tryOpen(ghost);
            realmTicks(ghost, SackGhostRules.REALM_OPENING_LOCK_TICKS);
            attack(ghost, marked);
            check(state.isMarked(marked.getUuid()) && SackGhostVictimComponent.KEY.get(marked).condemned(),
                    "the victim is marked");

            SackGhostRealmService.end(ghost, false);
            check(GameFunctions.isPlayerPlayingAndAlive(marked) && !FinalDeaths.isSealed(marked.getUuid())
                            && state.markCount() == 0 && !SackGhostVictimComponent.KEY.get(marked).condemned()
                            && !SackGhostRealmService.isOpen(ghost),
                    "an interrupted realm executes nobody and drops its marks");

            // A realm whose ghost loses the role is interrupted by its own upkeep. / 布袋鬼失去身份时，里世界由自身维护中断。
            state.setRealmCooldown(0);
            ghost.setPosition(stage.centre);
            PlayerMoodComponent.KEY.get(marked).setMood(1.0F);
            SackGhostRealmService.tryOpen(ghost);
            MagicianPlaybackEntity body = SackGhostRealmService.body(ghost);
            realmTicks(ghost, SackGhostRules.REALM_OPENING_LOCK_TICKS);
            attack(ghost, marked);
            check(body != null && state.isMarked(marked.getUuid()), "marked again in a second realm");
            stage.game.addRole(ghost, WatheRoles.KILLER);
            SackGhostRealmService.tick(ghost, state);
            check(!SackGhostRealmService.isOpen(ghost) && body.isRemoved()
                            && GameFunctions.isPlayerPlayingAndAlive(marked)
                            && !SackGhostForms.has(ghost, SackGhostFormComponent.REALM),
                    "a realm without its ghost's role ends as interrupted");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /**
     * The ghost returns to its body when the realm ends, wherever it roamed; and a free bed in sight takes the body.
     * 里世界结束时布袋鬼回到本体处，无论它游荡到了哪里；视线内的空床会成为本体的安放处。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theGhostReturnsToItsBody(TestContext context) {
        Stage stage = new Stage(context, false);
        try {
            for (int x = 0; x <= 7; x++) {
                for (int z = 0; z <= 7; z++) {
                    context.setBlockState(new BlockPos(x, 1, z), Blocks.STONE.getDefaultState());
                }
            }
            ServerPlayerEntity ghost = stage.ghost("back_ghost", 3, -2.0, -2.0);
            SackGhostComponent state = SackGhostComponent.KEY.get(ghost);
            Vec3d start = ghost.getPos();
            SackGhostRealmService.tryOpen(ghost);
            MagicianPlaybackEntity body = SackGhostRealmService.body(ghost);
            check(body != null && body.getPos().distanceTo(start) < 1.0e-6, "without a bed the body lies where it stood");
            ghost.setPosition(start.add(4.0, 0.0, 4.0));
            SackGhostRealmService.end(ghost, false);
            check(ghost.getPos().distanceTo(start) < 1.5, "the ghost is back at its body: "
                    + ghost.getPos().subtract(start));

            // A bed: head two blocks east of the foot. / 一张床：床头在床脚以东两格处。
            BlockPos foot = context.getAbsolutePos(new BlockPos(5, 2, 2));
            BlockPos head = foot.offset(Direction.EAST);
            BlockState bed = Blocks.RED_BED.getDefaultState().with(BedBlock.FACING, Direction.EAST);
            stage.world.setBlockState(foot, bed.with(BedBlock.PART, BedPart.FOOT), 2 | 16);
            stage.world.setBlockState(head, bed.with(BedBlock.PART, BedPart.HEAD), 2 | 16);
            state.setRealmCooldown(0);
            ghost.setPosition(Vec3d.ofBottomCenter(foot.offset(Direction.SOUTH, 2)));
            SackGhostRealmService.tryOpen(ghost);
            body = SackGhostRealmService.body(ghost);
            Vec3d pillow = Vec3d.ofBottomCenter(head).add(0.0, 0.6875, 0.0);
            check(body != null && body.getPos().distanceTo(pillow) < 1.0e-6
                            && body.lyingDirection() == Direction.EAST,
                    "the body lies on the bed, head on the pillow: " + (body == null ? null : body.getPos()) + " vs "
                            + pillow);
            Box box = body.getBoundingBox();
            check(box.getLengthX() > 1.5 && box.getLengthZ() < 1.0 && box.maxX <= head.getX() + 1.3
                    && box.minX >= foot.getX() - 0.5, "its box lies along the bed: " + box);
            ghost.setPosition(start);
            SackGhostRealmService.end(ghost, false);
            check(ghost.getPos().distanceTo(pillow) < 3.0 && ghost.getPos().distanceTo(start) > 1.0,
                    "the ghost gets up beside its bed: " + ghost.getPos());

            // The bed is broken under the body: it drops to the floor and the stored origin follows.
            // 身下的床被破坏：本体落到地面，记录的本体位置随之更新。
            state.setRealmCooldown(0);
            ghost.setPosition(Vec3d.ofBottomCenter(foot.offset(Direction.SOUTH, 2)));
            SackGhostRealmService.tryOpen(ghost);
            body = SackGhostRealmService.body(ghost);
            check(body != null && body.getPos().distanceTo(pillow) < 1.0e-6, "on the bed again");
            stage.world.setBlockState(head, Blocks.AIR.getDefaultState(), 2 | 16);
            stage.world.setBlockState(foot, Blocks.AIR.getDefaultState(), 2 | 16);
            realmTicks(ghost, 1);
            Vec3d floor = Vec3d.ofBottomCenter(head);
            check(SackGhostRealmService.isOpen(ghost) && !body.isRemoved() && body.getPos().distanceTo(floor) < 1.0e-6
                            && state.bodyOrigin() != null && state.bodyOrigin().distanceTo(floor) < 1.0e-6,
                    "a broken bed lays the body on the floor; the realm goes on: " + body.getPos());
        } finally {
            stage.restore();
        }
        context.complete();
    }

    // ==================== the substitute death / 替死 ====================

    /**
     * The shade: a committed death of a charged ghost becomes 12 untouchable seconds in which nothing, the three
     * weapons included, reaches it and it can neither attack nor open the realm; the charge is back 150 s after it
     * fired. A ghost on cooldown simply dies.
     * 鬼影：已充能的布袋鬼的一次落定死亡化为 12 秒不可触碰的时间，其间包括那三件武器在内什么都触及不到它，它也不能攻击或开启里世界；
     * 充能在触发 150 秒后恢复。冷却中的布袋鬼照常死亡。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theShadeIsUntouchableLastsTwelveSecondsAndRecharges(TestContext context) {
        for (boolean pool : MODES) {
            Stage stage = new Stage(context, pool);
            String mode = pool ? " (health mode)" : " (classic mode)";
            try {
                ServerPlayerEntity ghost = stage.ghost("shade_ghost" + tag(pool), 3, 0.0, 0.0);
                ServerPlayerEntity civilian = stage.join("shade_civ" + tag(pool), WatheRoles.CIVILIAN, 2.0, 0.0);
                SackGhostComponent state = SackGhostComponent.KEY.get(ghost);

                AttackOutcome outcome = strike(ghost, civilian, KNIFE, 0);
                check(outcome.killRan() && GameFunctions.isPlayerPlayingAndAlive(ghost)
                                && !ghost.isSpectator() && SackGhostEscape.inShade(ghost)
                                && state.escapeRemaining() == SackGhostRules.ESCAPE_DURATION_TICKS
                                && state.escapeCooldown() == SackGhostRules.ESCAPE_COOLDOWN_TICKS
                                && hasSpeed(ghost, SackGhostRules.SHADE_SPEED_MODIFIER_ID)
                                && stage.corpses(ghost).isEmpty(),
                        "a knife kill becomes the shade: no death, no corpse" + mode + ": " + outcome);
                check(!BodyHealthComponent.KEY.get(ghost).isLethal(), "the pool is not left lethal" + mode);
                // The shade's hands are locked: no attack, no item use, a held knife or gun included.
                // 鬼影的双手被锁：不能攻击，也不能使用物品，手中的刀枪也不例外。
                check(dev.caecorthus.sparkdlc.role.neutral.taotie.TaotieHeadDaze.isDazed(ghost),
                        "the shade can use nothing it holds" + mode);

                List<Identifier> reasons = new ArrayList<>(TRUE_DAMAGE);
                reasons.add(KNIFE);
                reasons.add(GUN);
                for (Identifier reason : reasons) {
                    AttackOutcome voided = strike(ghost, civilian, reason, Integer.MAX_VALUE);
                    check(voided == AttackOutcome.VOIDED && GameFunctions.isPlayerPlayingAndAlive(ghost)
                            && SackGhostEscape.inShade(ghost), reason + " is voided by the shade" + mode + ": " + voided);
                }
                SackGhostRealmService.tryOpen(ghost);
                PlayerMoodComponent.KEY.get(civilian).setMood(1.0F);
                check(!SackGhostRealmService.isOpen(ghost) && attack(ghost, civilian) == ActionResult.FAIL
                        && SackGhostMood.mood(civilian) == 1.0F, "the shade opens no realm and attacks nobody" + mode);

                escapeTicks(ghost, SackGhostRules.ESCAPE_DURATION_TICKS - 1);
                check(SackGhostEscape.inShade(ghost) && state.escapeRemaining() == 1, "239 ticks later still the shade");
                check(dev.caecorthus.sparkdlc.role.neutral.taotie.TaotieHeadDaze.isDazed(ghost)
                                && dev.caecorthus.sparkdlc.role.neutral.taotie.TaotieHeadDazeComponent.KEY.get(ghost)
                                .getDazeTicks() <= 20,
                        "the lock is kept up in instalments of a second, so it ends with the shade" + mode);
                escapeTicks(ghost, 1);
                check(!SackGhostEscape.inShade(ghost) && state.escapeRemaining() == 0
                                && !hasSpeed(ghost, SackGhostRules.SHADE_SPEED_MODIFIER_ID)
                                && state.escapeCooldown()
                                == SackGhostRules.ESCAPE_COOLDOWN_TICKS - SackGhostRules.ESCAPE_DURATION_TICKS,
                        "the shade lasts 240 ticks; the recharge runs from the moment it fired" + mode);

                // Recharged: it answers again. / 充能恢复：再次作答。
                state.setEscapeCooldown(1);
                escapeTicks(ghost, 1);
                check(state.escapeCooldown() == 0, "the charge is back");
                BodyHealthComponent.KEY.get(ghost).restoreAll();
                outcome = strike(ghost, civilian, GUN, 0);
                check(outcome.killRan() && SackGhostEscape.inShade(ghost),
                        "a recharged substitute death answers again" + mode + ": " + outcome);
                SackGhostEscape.end(ghost);
                check(!SackGhostEscape.inShade(ghost)
                        && state.escapeCooldown() == SackGhostRules.ESCAPE_COOLDOWN_TICKS, "end drops the shade only");

                // On cooldown: death. / 冷却中：死亡。
                BodyHealthComponent.KEY.get(ghost).restoreAll();
                outcome = strike(ghost, civilian, KNIFE, 0);
                check(outcome.killRan() && stage.game.isPlayerDead(ghost.getUuid()),
                        "a ghost whose substitute death recharges dies" + mode + ": " + outcome);
            } finally {
                stage.restore();
            }
        }
        context.complete();
    }

    /**
     * Forced kills are not attacks: they kill the realm ghost (ending the realm), the shade and a charged ghost alike.
     * 强制击杀不是攻击：里世界鬼形态（并结束里世界）、鬼影与已充能的布袋鬼都会被它杀死。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void forcedKillsStillKill(TestContext context) {
        for (boolean pool : MODES) {
            Stage stage = new Stage(context, pool);
            String mode = pool ? " (health mode)" : " (classic mode)";
            try {
                ServerPlayerEntity inRealm = stage.ghost("force_realm" + tag(pool), 3, 0.0, 0.0);
                SackGhostRealmService.tryOpen(inRealm);
                MagicianPlaybackEntity body = SackGhostRealmService.body(inRealm);
                check(body != null, "the realm is open" + mode);
                GameFunctions.killPlayer(inRealm, true, null, GameConstants.DeathReasons.GENERIC, true);
                check(stage.game.isPlayerDead(inRealm.getUuid()) && !SackGhostRealmService.isOpen(inRealm)
                        && body.isRemoved() && !SackGhostEscape.inShade(inRealm),
                        "a forced kill kills the realm ghost and ends its realm" + mode);

                ServerPlayerEntity shade = stage.ghost("force_shade" + tag(pool), 3, 0.0, 3.0);
                ServerPlayerEntity civilian = stage.join("force_civ" + tag(pool), WatheRoles.CIVILIAN, 2.0, 0.0);
                strike(shade, civilian, KNIFE, 0);
                check(SackGhostEscape.inShade(shade), "the shade" + mode);
                GameFunctions.killPlayer(shade, true, null, GameConstants.DeathReasons.GENERIC, true);
                check(stage.game.isPlayerDead(shade.getUuid()), "a forced kill kills the shade" + mode);

                ServerPlayerEntity charged = stage.ghost("force_plain" + tag(pool), 3, 0.0, 6.0);
                GameFunctions.killPlayer(charged, true, civilian, KNIFE, true);
                check(stage.game.isPlayerDead(charged.getUuid()) && !SackGhostEscape.inShade(charged)
                                && SackGhostComponent.KEY.get(charged).escapeCooldown() == 0,
                        "the substitute death does not answer a forced kill" + mode);
            } finally {
                stage.restore();
            }
        }
        context.complete();
    }

    /**
     * Vanilla damage never touches the two forms, and touches everyone else.
     * 原版伤害碰不到这两种形态，对其他人照常生效。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void vanillaDamageNeverTouchesTheForms(TestContext context) {
        Stage stage = new Stage(context, false);
        try {
            ServerPlayerEntity ghost = stage.ghost("vanilla_ghost", 3, 0.0, 0.0);
            ServerPlayerEntity civilian = stage.join("vanilla_civ", WatheRoles.CIVILIAN, 2.0, 0.0);
            check(SackGhostProtection.PROTECTION.equals(SackGhostRules.FORM_PROTECTION_ID), "the protection's id");
            float health = ghost.getHealth();
            DamageSource punch = stage.world.getDamageSources().playerAttack(civilian);
            DamageSource magic = stage.world.getDamageSources().magic();
            check(allowsDamage(ghost, punch) && allowsDamage(civilian, magic), "nobody is refused without a form");
            SackGhostForms.set(ghost, SackGhostFormComponent.REALM);
            check(!allowsDamage(ghost, punch) && !allowsDamage(ghost, magic) && !ghost.damage(punch, 4.0F)
                    && ghost.getHealth() == health, "the realm ghost takes no vanilla damage");
            check(allowsDamage(ghost, stage.world.getDamageSources().outOfWorld())
                    && allowsDamage(ghost, stage.world.getDamageSources().genericKill()),
                    "the void and /kill still pass");
            SackGhostForms.clear(ghost, SackGhostFormComponent.REALM);
            SackGhostForms.set(ghost, SackGhostFormComponent.SHADE);
            check(!allowsDamage(ghost, punch) && !ghost.damage(magic, 4.0F) && ghost.getHealth() == health,
                    "nor does the shade");
            check(allowsDamage(civilian, punch), "and everyone else still does");
            SackGhostForms.clear(ghost, SackGhostFormComponent.SHADE);
        } finally {
            stage.restore();
        }
        context.complete();
    }

    // ==================== harness / 测试支架 ====================

    private static String tag(boolean pool) {
        return pool ? "_p" : "_c";
    }

    /** For a message built only on failure inside a condition chain. / 用于在条件链中仅在失败时构造消息。 */
    private static boolean fail(String what) {
        throw new GameTestException(what);
    }

    /** One attack with {@code reason} that would kill: 1000 damage on the head, or the classic kill. / 一次足以致死的攻击。 */
    private static AttackOutcome strike(ServerPlayerEntity victim, ServerPlayerEntity attacker, Identifier reason,
                                        int pierce) {
        BodyHit hit = BodyHit.of(victim, victim.getServerWorld().getDamageSources().playerAttack(attacker), attacker,
                        reason)
                .on(EnumSet.of(BodyPart.HEAD), 1000.0F)
                .piercing(pierce)
                .build();
        return Attacks.strike(hit, () -> GameFunctions.killPlayer(victim, true, attacker, reason));
    }

    /** The attacker's left click on {@code target}, through every listener. / 攻击者对目标的左键，经过所有监听器。 */
    private static ActionResult attack(ServerPlayerEntity attacker, ServerPlayerEntity target) {
        return AttackEntityCallback.EVENT.invoker().interact(attacker, attacker.getWorld(), Hand.MAIN_HAND, target, null);
    }

    /**
     * What the role's ticker does for this part each unpaused tick: its own count of the realm cooldown and the melee
     * interval, then the two calls, in its order.
     * 职业计时器每个未暂停刻为本部分所做的事：它自己对里世界冷却与近战间隔的倒数，然后按其顺序进行两次调用。
     */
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

    private static boolean hasSpeed(ServerPlayerEntity player, Identifier modifier) {
        EntityAttributeInstance speed = player.getAttributeInstance(EntityAttributes.GENERIC_MOVEMENT_SPEED);
        return speed != null && speed.getModifier(modifier) != null;
    }

    /** Turns {@code player} to look at the middle of {@code target}. / 让玩家看向目标的中部。 */
    private static void face(ServerPlayerEntity player, ServerPlayerEntity target) {
        Vec3d to = new Vec3d(target.getX(), target.getBodyY(0.5), target.getZ()).subtract(player.getEyePos());
        float yaw = (float) (Math.toDegrees(Math.atan2(to.z, to.x)) - 90.0);
        float pitch = (float) -Math.toDegrees(Math.atan2(to.y, Math.sqrt(to.x * to.x + to.z * to.z)));
        player.setYaw(yaw);
        player.setHeadYaw(yaw);
        player.setBodyYaw(yaw);
        player.setPitch(pitch);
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

    /** The Savior Pistol's packet of {@code shooter} at {@code target}, through its server handler. / 救世主手枪的数据包，经其服务端处理器。 */
    private static void saviorShot(ServerPlayerEntity shooter, ServerPlayerEntity target) {
        shooter.getItemCooldownManager().remove(SparkDlcItems.saviorPistol());
        try {
            Method shoot = SaviorPistolService.class.getDeclaredMethod("shoot", ServerPlayerEntity.class, int.class);
            shoot.setAccessible(true);
            shoot.invoke(null, shooter, target.getId());
        } catch (InvocationTargetException failure) {
            throw failure.getCause() instanceof RuntimeException runtime ? runtime
                    : new GameTestException("the Savior's pistol failed: " + failure.getCause());
        } catch (ReflectiveOperationException failure) {
            throw new GameTestException("cannot reach the Savior's pistol handler: " + failure);
        }
    }

    /** See {@code RemiliaGameTest.announceOfferChannel}. / 见 {@code RemiliaGameTest.announceOfferChannel}。 */
    private static void announceOfferChannel(ServerPlayerEntity player) {
        Identifier channel = RevivalOfferPackets.Offer.ID.id();
        PacketByteBuf wire = new PacketByteBuf(Unpooled.buffer());
        wire.writeIdentifier(Identifier.ofVanilla("register"));
        wire.writeBytes(channel.toString().getBytes(StandardCharsets.US_ASCII));
        player.networkHandler.onCustomPayload(CustomPayloadC2SPacket.CODEC.decode(wire));
        check(ServerPlayNetworking.canSend(player, RevivalOfferPackets.Offer.ID),
                player.getGameProfile().getName() + " can receive the revival offer");
    }

    /**
     * A faked ACTIVE round in one damage mode, with players who are in the world and online; everything is put back
     * by {@link #restore}. / 伪造的一局 ACTIVE 对局（指定伤害模式），玩家位于世界中且在线；{@link #restore} 恢复一切。
     */
    private static final class Stage {
        final ServerWorld world;
        final GameWorldComponent game;
        final Vec3d centre;
        private final HealthModeComponent mode;
        private final boolean modeBefore;
        private final Map<UUID, ServerPlayerEntity> online;
        private final List<ServerPlayerEntity> playerList;
        private final List<ServerPlayerEntity> cast = new ArrayList<>();
        private final GameWorldComponent.GameStatus statusBefore;

        Stage(TestContext context, boolean healthMode) {
            world = context.getWorld();
            game = GameWorldComponent.KEY.get(world);
            mode = HealthModeComponent.KEY.get(world.getServer().getScoreboard());
            modeBefore = mode.isEnabled();
            online = onlinePlayers(world);
            playerList = playerList(world);
            statusBefore = game.getGameStatus();
            centre = Vec3d.ofBottomCenter(context.getAbsolutePos(new BlockPos(4, 2, 4)));
            // See BodyDamageGameTest.Round: a test may start inside the fade of Wathe's own stop at server start.
            // 见 BodyDamageGameTest.Round：测试可能在服务器启动时 Wathe 自身停止流程的淡出期间开始。
            if (statusBefore == GameWorldComponent.GameStatus.STOPPING && game.getRoles().isEmpty()) {
                game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
            }
            check(!game.isRunning(), "no round runs when a test starts: " + statusBefore);
            check(!AntiFastRoundComponent.KEY.get(world.getScoreboard()).hasOpenWindow(), "no safe-time window is open");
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
            check(state.stage() == ghostStage && state.escapeCooldown() == 0 && state.realmCooldown() == 0,
                    name + " starts at stage " + ghostStage + " with both cooldowns over");
            return ghost;
        }

        List<PlayerBodyEntity> corpses(ServerPlayerEntity player) {
            UUID uuid = player.getUuid();
            return world.getEntitiesByClass(PlayerBodyEntity.class, new Box(centre, centre).expand(32.0),
                    corpse -> uuid.equals(corpse.getPlayerUuid()));
        }

        void restore() {
            for (ServerPlayerEntity player : cast) {
                MagicianPlaybackEntity body = SackGhostRealmService.body(player);
                // INACTIVE while the realms are dropped: no execution, no teleport. / 清理里世界时置为 INACTIVE：不处决、不传送。
                game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
                SackGhostRealmService.end(player, false);
                SackGhostEscape.end(player);
                game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
                check(body == null || body.isRemoved(), "no body outlives its test");
            }
            for (ServerPlayerEntity player : cast) {
                UUID uuid = player.getUuid();
                player.clearStatusEffects();
                BodyConditionService.reset(player);
                BodyHealthComponent.KEY.get(player).restoreAll();
                SackGhostComponent.KEY.get(player).clear();
                SackGhostFormComponent.KEY.get(player).clear();
                SackGhostVictimComponent.KEY.get(player).clear();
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
        UUID uuid = UUID.nameUUIDFromBytes(("sparkdlc-gametest-sack-ghost-realm-" + name)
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
