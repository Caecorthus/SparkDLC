package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.item.staticrope.StaticRopeRules;
import dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor;
import dev.caecorthus.sparkdlc.role.CrossoverKillerShopDiscount;
import dev.caecorthus.sparkdlc.role.civilian.apprentice.abilities.murdersense.MurderSenseAbility;
import dev.caecorthus.sparkdlc.role.killer.sackghost.GhostArt;
import dev.caecorthus.sparkdlc.role.killer.sackghost.GhostArtItem;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostComponent;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostComponent.TargetMood;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostFormComponent;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostForms;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostMood;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostRules;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostService;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostShopService;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostTargets;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostThreat;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostVictimComponent;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.api.event.RoleAssigned;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheItems;
import dev.doctor4t.wathe.util.ShopEntry;
import dev.doctor4t.wathe.util.ShopUtils;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.PacketCallbacks;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.SyncedClientOptions;
import net.minecraft.network.packet.s2c.play.GameMessageS2CPacket;
import net.minecraft.registry.Registries;
import net.minecraft.server.PlayerManager;
import net.minecraft.server.network.ConnectedClientData;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.text.TranslatableTextContent;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

/**
 * 布袋鬼 the Sack Ghost, the core of the role ({@code SackGhostService} and its helpers): the one ticker and what
 * starts and clears the role, the fear erosion and the stages, the draw, the soul devour, the gun warning, the target
 * line, the shop and the starting kit. Every test fakes an ACTIVE round with fake connected players and drives the
 * ticker by hand ({@code SackGhostService.tick}, the method the server's tick calls for each player), so nothing waits
 * for a real tick.
 *
 * <p>Where the realm matters (world-wide erosion, the warning around the body) the test opens the realm on the
 * component and calls the one method under test, never the whole tick: the realm's own upkeep is the realm stream's
 * and has its own tests.</p>
 *
 * 布袋鬼职业的核心（{@code SackGhostService} 及其辅助类）：唯一的计时器与职业的开始、清理，恐惧侵蚀与阶段，抽取，魂噬，枪械警示，
 * 目标行，商店与开局物资。每个测试都伪造一场 ACTIVE 对局与在线玩家，并手动驱动计时器（{@code SackGhostService.tick}，即服务端每刻对
 * 每名玩家调用的方法），因此不等待真实的刻。
 *
 * <p>涉及里世界之处（遍及世界的侵蚀、围绕本体的警示），测试在组件上开启里世界并只调用被测方法，而不是整个 tick：里世界自身的维护属于
 * 里世界部分，另有测试。</p>
 */
public class SackGhostCoreGameTest implements FabricGameTest {
    private static final float EPSILON = 1.0e-4F;
    private static final Map<UUID, Identifier> DEATHS = Collections.synchronizedMap(new HashMap<>());
    private static boolean listening;

    // ---- The ticker / 计时器 ----

    /**
     * The ticker begins a living Sack Ghost of an ACTIVE round (without the kit), counts its counters down, stands
     * still outside ACTIVE, and clears a ghost that lost the role, died, or has no round.
     * 计时器会启动 ACTIVE 回合中存活的布袋鬼（不发开局物资）、让各项倒数减一、在 ACTIVE 之外停走，并清理失去身份、死亡或没有对局的
     * 布袋鬼。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theTickerBeginsCountsAndCleansUp(TestContext context) {
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity ghost = stage.join("core_ticker", SparkDlcRoles.sackGhost(), 0.0, 0.0);
            ServerPlayerEntity civilian = stage.join("core_bystander", WatheRoles.CIVILIAN, 2.0, 0.0);
            SackGhostComponent state = SackGhostComponent.KEY.get(ghost);
            PlayerShopComponent.KEY.get(ghost).setBalance(123);
            check(!state.started(), "nothing is begun before the first tick");

            SackGhostService.tick(civilian);
            check(!SackGhostComponent.KEY.get(civilian).started(), "a civilian is never begun");

            SackGhostService.tick(ghost);
            int population = SackGhostRules.clampPopulation(stage.game.getAllPlayers().size());
            int full = SackGhostRules.drawCooldownTicks(population);
            check(state.started() && state.stage() == 1 && state.population() == population,
                    "the first tick begins the role at stage 1 with the round's player count: " + state.population());
            check(state.drawCooldown() == full - 1, "the draw cooldown starts full and counts: " + state.drawCooldown());
            check(arts(ghost) == 0 && PlayerShopComponent.KEY.get(ghost).getBalance() == 123,
                    "a ghost the ticker begins gets no kit and keeps its coins");
            check(!state.clockPaused(), "the clock runs in an ACTIVE round");

            state.setHitCooldown(5);
            state.setRealmCooldown(7);
            SackGhostService.tick(ghost);
            check(state.hitCooldown() == 4 && state.realmCooldown() == 6 && state.drawCooldown() == full - 2,
                    "one tick takes one tick off the role's counters");

            stage.game.setGameStatus(GameWorldComponent.GameStatus.STOPPING);
            SackGhostService.tick(ghost);
            check(state.started() && state.clockPaused() && state.hitCooldown() == 4
                    && state.drawCooldown() == full - 2, "outside ACTIVE the clock stands and nothing is cleared");
            stage.game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            SackGhostService.tick(ghost);
            check(!state.clockPaused() && state.hitCooldown() == 3, "and runs again in ACTIVE");

            // Role lost without the assignment event. / 未经分配事件就失去了身份。
            SackGhostForms.set(ghost, SackGhostFormComponent.SHADE);
            stage.game.addRole(ghost, WatheRoles.CIVILIAN);
            SackGhostService.tick(ghost);
            check(!state.started() && state.hitCooldown() == 0
                    && !SackGhostForms.has(ghost, SackGhostFormComponent.SHADE), "a former Sack Ghost is cleared");

            stage.game.addRole(ghost, SparkDlcRoles.sackGhost());
            SackGhostService.tick(ghost);
            check(state.started(), "the role again: begun again");
            ((GameWorldComponentAccessor) stage.game).sparkdlc$getDeadPlayers().add(ghost.getUuid());
            SackGhostService.tick(ghost);
            check(!state.started(), "a dead Sack Ghost is cleared");
            SackGhostService.tick(ghost);
            check(!state.started(), "and is not begun again while dead");
            ((GameWorldComponentAccessor) stage.game).sparkdlc$getDeadPlayers().remove(ghost.getUuid());

            SackGhostService.tick(ghost);
            check(state.started(), "alive again: begun again");
            stage.game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
            SackGhostService.tick(ghost);
            check(!state.started(), "no round: cleared");
            stage.game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
        } finally {
            stage.restore();
        }
        context.complete();
    }

    // ---- The kit / 开局物资 ----

    /**
     * The round start and a mid-round assignment begin the role and hand out the kit: the balance set to 50, one Veil
     * and one Push, never a second one.
     * 回合开始与对局中途的身份分配会启动职业并发放开局物资：余额设为 50，一件鬼遮眼与一件推走，绝不多给。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theRoundStartAndAMidRoundAssignmentHandOutTheKit(TestContext context) {
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity ghost = stage.join("core_starter", SparkDlcRoles.sackGhost(), 0.0, 0.0);
            ServerPlayerEntity civilian = stage.join("core_other", WatheRoles.CIVILIAN, 2.0, 0.0);
            PlayerShopComponent.KEY.get(ghost).setBalance(300);
            PlayerShopComponent.KEY.get(civilian).setBalance(17);

            // The round-start listener's body; firing Wathe's whole ON_FINISH_INITIALIZE would run every other
            // round-start listener on this faked round. / 开局监听器的主体；触发 Wathe 全部的 ON_FINISH_INITIALIZE 会让其他所有
            // 开局监听器在这场伪造对局上运行。
            invoke(SackGhostService.class, "onRoundStart", new Class<?>[]{World.class, GameWorldComponent.class},
                    stage.world, stage.game);
            SackGhostComponent state = SackGhostComponent.KEY.get(ghost);
            int population = SackGhostRules.clampPopulation(stage.game.getAllPlayers().size());
            check(state.started() && state.stage() == 1 && state.population() == population
                            && state.drawCooldown() == SackGhostRules.drawCooldownTicks(population),
                    "the round start begins the role with a full draw cooldown");
            check(PlayerShopComponent.KEY.get(ghost).getBalance() == SackGhostRules.START_BALANCE,
                    "the balance is set to 50, whatever it was: " + PlayerShopComponent.KEY.get(ghost).getBalance());
            check(count(ghost, GhostArt.VEIL) == 1 && count(ghost, GhostArt.PUSH) == 1 && arts(ghost) == 2,
                    "one Veil and one Push");
            check(!SackGhostComponent.KEY.get(civilian).started() && arts(civilian) == 0
                    && PlayerShopComponent.KEY.get(civilian).getBalance() == 17, "a civilian gets nothing");

            invoke(SackGhostService.class, "onRoundStart", new Class<?>[]{World.class, GameWorldComponent.class},
                    stage.world, stage.game);
            check(count(ghost, GhostArt.VEIL) == 1 && count(ghost, GhostArt.PUSH) == 1, "never a second one");

            ServerPlayerEntity late = stage.join("core_late", WatheRoles.CIVILIAN, 0.0, 2.0);
            PlayerShopComponent.KEY.get(late).setBalance(5);
            stage.game.addRole(late, SparkDlcRoles.sackGhost());
            RoleAssigned.EVENT.invoker().assignRole(late, SparkDlcRoles.sackGhost());
            SackGhostComponent lateState = SackGhostComponent.KEY.get(late);
            check(lateState.started() && lateState.stage() == 1
                            && PlayerShopComponent.KEY.get(late).getBalance() == SackGhostRules.START_BALANCE
                            && count(late, GhostArt.VEIL) == 1 && count(late, GhostArt.PUSH) == 1,
                    "a mid-round Sack Ghost starts at once with the kit: started " + lateState.started() + " stage "
                            + lateState.stage() + " balance " + PlayerShopComponent.KEY.get(late).getBalance()
                            + " veil " + count(late, GhostArt.VEIL) + " push " + count(late, GhostArt.PUSH));
            lateState.addFear(50.0F);
            RoleAssigned.EVENT.invoker().assignRole(late, SparkDlcRoles.sackGhost());
            check(lateState.started() && lateState.fear() == 0.0F && count(late, GhostArt.VEIL) == 1
                    && count(late, GhostArt.PUSH) == 1 && arts(late) == 2, "assigned again: begun anew, no second kit");

            // A full hotbar: the kit still arrives. / 快捷栏已满：开局物资仍然到手。
            ServerPlayerEntity packed = stage.join("core_packed", WatheRoles.CIVILIAN, -2.0, 0.0);
            for (int slot = 0; slot < 9; slot++) {
                packed.getInventory().setStack(slot, new ItemStack(Items.DIRT));
            }
            stage.game.addRole(packed, SparkDlcRoles.sackGhost());
            RoleAssigned.EVENT.invoker().assignRole(packed, SparkDlcRoles.sackGhost());
            check(count(packed, GhostArt.VEIL) == 1 && count(packed, GhostArt.PUSH) == 1,
                    "the kit is never lost to a full hotbar");

            // The role changes: the arts stay with their holder (items are never bound to a role).
            // 身份变更：诡物留在持有者手里（物品永远不绑定角色）。
            stage.game.addRole(late, WatheRoles.CIVILIAN);
            RoleAssigned.EVENT.invoker().assignRole(late, WatheRoles.CIVILIAN);
            SackGhostService.tick(late);
            check(!lateState.started() && arts(late) == 2, "a holder whose role changes keeps the arts");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    // ---- Erosion and stages / 侵蚀与阶段 ----

    /**
     * Erosion drains a real-mood enemy in range by the spec's formula and counts what it really removed as fear; it
     * spares a killer teammate, a target without real mood and anybody out of range, and never goes below 0. With the
     * realm open it reaches the whole world.
     * 侵蚀按规格公式削减范围内拥有真实心情值的敌人，并把实际削掉的部分计入恐惧；杀手队友、没有真实心情值的目标与范围外的人不受影响，
     * 也绝不低于 0。里世界开启时遍及整个世界。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void erosionDrainsRealMoodInRangeAndCountsFear(TestContext context) {
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity ghost = stage.join("core_eroder", SparkDlcRoles.sackGhost(), 0.0, 0.0);
            ServerPlayerEntity civilian = stage.join("core_near", WatheRoles.CIVILIAN, 2.0, 0.0);
            ServerPlayerEntity killer = stage.join("core_mate", WatheRoles.KILLER, 0.0, 2.0);
            ServerPlayerEntity savior = stage.join("core_savior", SparkDlcRoles.savior(), 2.0, 2.0);
            ServerPlayerEntity far = stage.join("core_far", WatheRoles.CIVILIAN, -2.0, 0.0);
            far.setPosition(stage.centre.add(31.0, 0.0, 0.0));
            SackGhostComponent state = SackGhostComponent.KEY.get(ghost);
            check(SackGhostTargets.roleEnemy(ghost, savior, stage.game) && !SackGhostMood.hasRealMood(savior)
                    && !SackGhostTargets.roleEnemy(ghost, killer, stage.game), "the cast is what the test needs");

            PlayerMoodComponent mood = PlayerMoodComponent.KEY.get(civilian);
            PlayerMoodComponent farMood = PlayerMoodComponent.KEY.get(far);
            mood.setMood(1.0F);
            farMood.setMood(1.0F);
            float killerMood = PlayerMoodComponent.KEY.get(killer).getMood();
            float saviorMood = PlayerMoodComponent.KEY.get(savior).getMood();

            float points = SackGhostRules.erosionSanPoints(1, ghost.distanceTo(civilian), civilian.canSee(ghost), false);
            float expectedMood = SackGhostRules.moodAfterDrain(1.0F, points, false);
            float expectedFear = SackGhostRules.actualSanLoss(1.0F, expectedMood);
            check(points > 0.0F && expectedFear > 0.0F, "the formula drains at 2 blocks: " + points);
            SackGhostService.tick(ghost);
            check(near(mood.getMood(), expectedMood), "one tick drains the civilian: " + mood.getMood()
                    + " expected " + expectedMood);
            check(near(state.fear(), expectedFear), "and what it removed is fear: " + state.fear()
                    + " expected " + expectedFear);
            check(farMood.getMood() == 1.0F, "31 blocks away is out of stage 1's range");
            check(PlayerMoodComponent.KEY.get(killer).getMood() == killerMood
                            && PlayerMoodComponent.KEY.get(savior).getMood() == saviorMood,
                    "a killer teammate and a target without real mood lose nothing");

            // Stage 2 reaches 40 blocks. / 阶段 2 的范围为 40 格。
            state.setStage(2);
            state.setAnnouncedStage(2);
            SackGhostService.tick(ghost);
            check(farMood.getMood() < 1.0F, "stage 2 reaches 31 blocks: " + farMood.getMood());

            // Never below 0, and an empty mood adds no fear. / 绝不低于 0，心情值已空者不再增加恐惧。
            far.setPosition(stage.centre.add(60.0, 0.0, 0.0));
            mood.setMood(0.0001F);
            float fearBefore = state.fear();
            SackGhostService.tick(ghost);
            check(mood.getMood() == 0.0F && near(state.fear(), fearBefore + 0.01F),
                    "the mood stops at 0 and only the real loss is fear: " + mood.getMood() + ", " + state.fear());
            fearBefore = state.fear();
            SackGhostService.tick(ghost);
            check(mood.getMood() == 0.0F && state.fear() == fearBefore, "nothing is left to take");

            // The realm: world-wide, floored at half strength, with the realm's own multiplier.
            // 里世界：遍及整个世界，强度不低于一半，并带里世界自身的倍率。
            farMood.setMood(1.0F);
            float before = farMood.getMood();
            invoke(SackGhostService.class, "erode",
                    new Class<?>[]{ServerPlayerEntity.class, SackGhostComponent.class, GameWorldComponent.class},
                    ghost, state, stage.game);
            check(farMood.getMood() == before, "60 blocks away is out of range outside the realm");
            state.openRealm(SackGhostRules.realmDurationTicks(3));
            float realmPoints = SackGhostRules.erosionSanPoints(2, ghost.distanceTo(far), far.canSee(ghost), true);
            float realmMood = SackGhostRules.moodAfterDrain(before, realmPoints, true);
            fearBefore = state.fear();
            invoke(SackGhostService.class, "erode",
                    new Class<?>[]{ServerPlayerEntity.class, SackGhostComponent.class, GameWorldComponent.class},
                    ghost, state, stage.game);
            check(realmPoints > 0.0F && near(farMood.getMood(), realmMood)
                            && near(state.fear(), fearBefore + SackGhostRules.actualSanLoss(before, realmMood)),
                    "the realm erodes the whole world: " + farMood.getMood() + " expected " + realmMood);
            state.closeRealm();

            // The shade does not stop the erosion (StarRailExpress has no exception).
            // 鬼影不会中止侵蚀（StarRailExpress 没有例外）。
            mood.setMood(1.0F);
            SackGhostForms.set(ghost, SackGhostFormComponent.SHADE);
            invoke(SackGhostService.class, "erode",
                    new Class<?>[]{ServerPlayerEntity.class, SackGhostComponent.class, GameWorldComponent.class},
                    ghost, state, stage.game);
            check(mood.getMood() < 1.0F, "a ghost in the shade still erodes");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /**
     * A stage reached is announced once, by the ticker, whoever added the fear: the stage line, one line per new art,
     * the realm line on reaching stage 3.
     * 达到的阶段由计时器播报一次，无论恐惧由谁计入：阶段提示、每件新诡物一行、到达阶段 3 时的里世界提示。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aStageReachedIsAnnouncedOnce(TestContext context) {
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity ghost = stage.join("core_stager", SparkDlcRoles.sackGhost(), 0.0, 0.0);
            SackGhostComponent state = SackGhostComponent.KEY.get(ghost);
            SackGhostService.tick(ghost);
            int population = state.population();
            int second = SackGhostRules.stageThreshold(2, population);
            state.addFear(second - 1.0F);
            sent(ghost).clear();
            SackGhostService.tick(ghost);
            check(state.stage() == 1 && state.announcedStage() == 1 && chat(ghost).isEmpty(),
                    "one SAN short of the threshold nothing happens");

            state.addFear(1.0F);
            check(state.stage() == 2 && state.announcedStage() == 1, "the threshold raises the stage at once");
            SackGhostService.tick(ghost);
            check(state.announcedStage() == 2, "the next tick announces it");
            check(chat(ghost).equals(List.of(SackGhostService.STAGE_ADVANCED_KEY, SackGhostService.ART_UNLOCKED_KEY,
                    SackGhostService.ART_UNLOCKED_KEY)), "stage 2: the stage line and two arts: " + chat(ghost));
            sent(ghost).clear();
            SackGhostService.tick(ghost);
            check(chat(ghost).isEmpty(), "announced once");

            // Two stages in one step: every art in between is named, the realm line comes once.
            // 一步跨两个阶段：中间解锁的每件诡物都被点名，里世界提示只出现一次。
            state.addFear(SackGhostRules.stageThreshold(4, population));
            check(state.stage() == 4, "stage 4 by fear");
            SackGhostService.tick(ghost);
            check(state.announcedStage() == 4 && chat(ghost).equals(List.of(SackGhostService.STAGE_ADVANCED_KEY,
                            SackGhostService.ART_UNLOCKED_KEY, SackGhostService.ART_UNLOCKED_KEY,
                            SackGhostService.ART_UNLOCKED_KEY, SackGhostService.REALM_UNLOCKED_KEY)),
                    "stage 4 from 2: three arts and the realm: " + chat(ghost));
        } finally {
            stage.restore();
        }
        context.complete();
    }

    // ---- The draw / 抽取 ----

    /**
     * The draw: refused on cooldown, at the cap of four arts and with a full inventory, none of which costs anything;
     * a success hands one art of the stage's pool and restarts the cooldown; a Shroud comes once per round.
     * 抽取：冷却中、已有四件诡物或物品栏已满时被拒绝，且都不产生代价；成功时发放当前阶段抽取池中的一件诡物并重新开始冷却；隐身每局
     * 只出一次。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theDrawHasItsGatesItsPoolAndOneShroud(TestContext context) {
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity ghost = stage.join("core_drawer", SparkDlcRoles.sackGhost(), 0.0, 0.0);
            ServerPlayerEntity civilian = stage.join("core_nodraw", WatheRoles.CIVILIAN, 2.0, 0.0);
            RoleAssigned.EVENT.invoker().assignRole(ghost, SparkDlcRoles.sackGhost());
            SackGhostComponent state = SackGhostComponent.KEY.get(ghost);
            int full = SackGhostRules.drawCooldownTicks(state.population());
            check(state.started() && arts(ghost) == 2 && state.drawCooldown() == full, "the ghost starts with its kit");

            // Cooldown. / 冷却。
            sent(ghost).clear();
            SackGhostService.tryDraw(ghost);
            check(arts(ghost) == 2 && state.drawCooldown() == full
                            && overlay(ghost).equals(List.of(SackGhostService.DRAW_COOLDOWN_KEY)),
                    "on cooldown: a message, nothing drawn: " + overlay(ghost));

            // A success. / 成功。
            state.setDrawCooldown(0);
            sent(ghost).clear();
            SackGhostService.tryDraw(ghost);
            check(arts(ghost) == 3 && state.drawCooldown() == full
                            && overlay(ghost).equals(List.of(SackGhostService.DRAWN_KEY)),
                    "a draw hands one art and restarts the cooldown: " + arts(ghost) + " " + overlay(ghost));

            // Somebody else's key does nothing. / 别人按键无效。
            sent(civilian).clear();
            SackGhostService.tryDraw(civilian);
            check(arts(civilian) == 0 && sent(civilian).isEmpty(), "only a Sack Ghost draws");

            // The pool of stage 1, and the Shroud once. / 阶段 1 的抽取池，以及只出一次的隐身。
            // The draw above may have been the Shroud already. / 上面那次抽取可能已经抽到了隐身。
            state.setShroudDrawn(false);
            Set<GhostArt> drawn = new TreeSet<>();
            int shrouds = 0;
            for (int attempt = 0; attempt < 300; attempt++) {
                ghost.getInventory().clear();
                state.setDrawCooldown(0);
                boolean before = state.shroudDrawn();
                SackGhostService.tryDraw(ghost);
                check(arts(ghost) == 1, "one art per draw");
                GhostArt art = onlyArt(ghost);
                drawn.add(art);
                if (art == GhostArt.SHROUD) {
                    shrouds++;
                    check(!before && state.shroudDrawn(), "the Shroud is recorded when it is drawn");
                }
            }
            check(shrouds == 1 && state.shroudDrawn(), "exactly one Shroud in 300 draws: " + shrouds);
            check(drawn.equals(new TreeSet<>(List.of(GhostArt.VEIL, GhostArt.PUSH, GhostArt.SHROUD))),
                    "stage 1 draws Veil, Push and Shroud only: " + drawn);

            state.setStage(4);
            state.setAnnouncedStage(4);
            drawn.clear();
            for (int attempt = 0; attempt < 300; attempt++) {
                ghost.getInventory().clear();
                state.setDrawCooldown(0);
                SackGhostService.tryDraw(ghost);
                drawn.add(onlyArt(ghost));
            }
            Set<GhostArt> stageFour = new TreeSet<>(List.of(GhostArt.values()));
            stageFour.remove(GhostArt.SHROUD);
            check(drawn.equals(stageFour), "stage 4 draws every art but the Shroud already drawn: " + drawn);

            // The cap: four arts wherever they are held. / 上限：四件诡物，无论放在哪里。
            ghost.getInventory().clear();
            for (int slot = 0; slot < 3; slot++) {
                ghost.getInventory().setStack(slot, new ItemStack(SparkDlcItems.ghostArt(GhostArt.VEIL)));
            }
            ghost.getInventory().offHand.set(0, new ItemStack(SparkDlcItems.ghostArt(GhostArt.PUSH)));
            state.setDrawCooldown(0);
            sent(ghost).clear();
            SackGhostService.tryDraw(ghost);
            check(arts(ghost) == 4 && state.drawCooldown() == 0
                            && overlay(ghost).equals(List.of(SackGhostService.DRAW_FULL_KEY)),
                    "four arts: refused, no cooldown: " + overlay(ghost));
            ghost.getInventory().offHand.set(0, ItemStack.EMPTY);
            ghost.currentScreenHandler.setCursorStack(new ItemStack(SparkDlcItems.ghostArt(GhostArt.PUSH)));
            sent(ghost).clear();
            SackGhostService.tryDraw(ghost);
            check(state.drawCooldown() == 0 && overlay(ghost).equals(List.of(SackGhostService.DRAW_FULL_KEY)),
                    "an art on the cursor counts");
            ghost.currentScreenHandler.setCursorStack(ItemStack.EMPTY);

            // A full inventory. / 物品栏已满。
            ghost.getInventory().clear();
            for (int slot = 0; slot < ghost.getInventory().main.size(); slot++) {
                ghost.getInventory().setStack(slot, new ItemStack(Items.DIRT));
            }
            state.setShroudDrawn(false);
            state.setStage(1);
            for (int attempt = 0; attempt < 20; attempt++) {
                sent(ghost).clear();
                SackGhostService.tryDraw(ghost);
                check(arts(ghost) == 0 && state.drawCooldown() == 0 && !state.shroudDrawn()
                                && overlay(ghost).equals(List.of(SackGhostService.DRAW_INVENTORY_FULL_KEY)),
                        "no free slot: refused, no cooldown, no Shroud recorded: " + overlay(ghost));
            }
            ghost.getInventory().clear();

            // The shade and a round that is not ACTIVE. / 鬼影与非 ACTIVE 的回合。
            SackGhostForms.set(ghost, SackGhostFormComponent.SHADE);
            sent(ghost).clear();
            SackGhostService.tryDraw(ghost);
            check(arts(ghost) == 0 && sent(ghost).isEmpty(), "no draw in the shade");
            SackGhostForms.clear(ghost, SackGhostFormComponent.SHADE);
            stage.game.setGameStatus(GameWorldComponent.GameStatus.STOPPING);
            SackGhostService.tryDraw(ghost);
            check(arts(ghost) == 0, "no draw outside an ACTIVE round");
            stage.game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            SackGhostService.tryDraw(ghost);
            check(arts(ghost) == 1, "and one again in it");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    // ---- Soul devour / 魂噬 ----

    /**
     * Soul devour: a left click kills a role enemy at 15 SAN or less and pays 50 coins; at 16 SAN, in the realm, in
     * the shade, out of reach, inside the melee interval, on a teammate or on a target without real mood the click is
     * no devour.
     * 魂噬：左键击杀 SAN 不高于 15 的敌人并获得 50 金币；SAN 为 16、里世界中、鬼影中、够不着、近战间隔内、对队友或对没有真实心情值
     * 的目标，这次点击都不是魂噬。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void soulDevourKillsAtFifteenSanAndPaysFiftyCoins(TestContext context) {
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity ghost = stage.join("core_devourer", SparkDlcRoles.sackGhost(), 0.0, 0.0);
            ServerPlayerEntity victim = stage.join("core_victim", WatheRoles.CIVILIAN, 2.0, 0.0);
            ServerPlayerEntity killer = stage.join("core_ally", WatheRoles.KILLER, 0.0, 2.0);
            ServerPlayerEntity savior = stage.join("core_nomood", SparkDlcRoles.savior(), 0.0, -2.0);
            SackGhostService.tick(ghost);
            SackGhostComponent state = SackGhostComponent.KEY.get(ghost);
            PlayerMoodComponent mood = PlayerMoodComponent.KEY.get(victim);
            PlayerShopComponent shop = PlayerShopComponent.KEY.get(ghost);

            // What Wathe itself pays a killer for a kill, measured on an ordinary one: the devour pays 50 INSTEAD
            // (owner, 2026-12-09: "严格 +50"), so the control must show there is kill money to replace.
            // Wathe 自身为一次击杀付给杀手的金额，用一次普通击杀测得：魂噬以 50 取而代之（所有者 2026-12-09：“严格 +50”），
            // 因此对照击杀必须证明确有击杀奖金可被取代。
            ServerPlayerEntity control = stage.join("core_control", WatheRoles.CIVILIAN, -2.0, 0.0);
            shop.setBalance(10);
            GameFunctions.killPlayer(control, true, ghost, GameConstants.DeathReasons.KNIFE);
            int killIncome = shop.getBalance() - 10;
            check(!GameFunctions.isPlayerPlayingAndAlive(control) && killIncome > 0, "the control kill: " + killIncome);
            shop.setBalance(10);

            mood.setMood(0.16F);
            check(!canDevour(ghost, victim), "16 SAN is too much");
            check(swing(stage, ghost, victim) != ActionResult.SUCCESS && GameFunctions.isPlayerPlayingAndAlive(victim)
                    && state.hitCooldown() == 0 && shop.getBalance() == 10, "a click at 16 SAN is no devour");

            mood.setMood(0.15F);
            check(canDevour(ghost, victim), "15 SAN is enough");
            check(!canDevour(ghost, killer) && !canDevour(ghost, savior) && !canDevour(victim, ghost),
                    "never a teammate, never a target without real mood, never by another role");

            state.openRealm(SackGhostRules.realmDurationTicks(3));
            check(!canDevour(ghost, victim), "not while the realm is open");
            state.closeRealm();
            SackGhostForms.set(ghost, SackGhostFormComponent.SHADE);
            check(!canDevour(ghost, victim), "not in the shade");
            SackGhostForms.clear(ghost, SackGhostFormComponent.SHADE);
            state.setHitCooldown(3);
            check(!canDevour(ghost, victim), "not inside the melee interval");
            state.setHitCooldown(0);
            victim.setPosition(stage.centre.add(3.4, 0.0, 0.0));
            check(!canDevour(ghost, victim), "not beyond 3.3 blocks");
            victim.setPosition(stage.centre.add(3.2, 0.0, 0.0));
            check(canDevour(ghost, victim), "3.2 blocks is in reach");
            stage.game.setGameStatus(GameWorldComponent.GameStatus.STOPPING);
            check(!canDevour(ghost, victim), "not outside an ACTIVE round");
            stage.game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);

            // An uncharged swing is no devour. / 未蓄满的挥击不是魂噬。
            uncharge(ghost);
            ActionResult weak = AttackEntityCallback.EVENT.invoker().interact(ghost, stage.world, Hand.MAIN_HAND,
                    victim, null);
            check(weak != ActionResult.SUCCESS && GameFunctions.isPlayerPlayingAndAlive(victim)
                    && state.hitCooldown() == 0 && shop.getBalance() == 10, "an uncharged swing kills nobody: " + weak);

            // The devour. / 魂噬。
            SackGhostForms.set(ghost, SackGhostFormComponent.SHROUD);
            victim.getInventory().setStack(3, new ItemStack(Items.DIRT, 7));
            ActionResult devour = swing(stage, ghost, victim);
            check(devour == ActionResult.SUCCESS, "the devour takes the click: " + devour);
            check(!GameFunctions.isPlayerPlayingAndAlive(victim) && stage.game.isPlayerDead(victim.getUuid()),
                    "the victim is dead");
            check(SparkDlcDeathReasons.SOUL_DEVOUR.equals(DEATHS.get(victim.getUuid())),
                    "of a soul devour: " + DEATHS.get(victim.getUuid()));
            check(shop.getBalance() == 10 + SackGhostRules.DEVOUR_REWARD && SackGhostRules.DEVOUR_REWARD == 50,
                    "the ghost earns exactly 50 coins, not the kill's own " + killIncome + " as well: "
                            + shop.getBalance());
            check(state.hitCooldown() == SackGhostRules.HIT_INTERVAL_TICKS, "the melee interval starts");
            check(!SackGhostForms.has(ghost, SackGhostFormComponent.SHROUD), "the Shroud breaks");
            check(GameFunctions.isPlayerPlayingAndAlive(killer) && GameFunctions.isPlayerPlayingAndAlive(savior)
                    && GameFunctions.isPlayerPlayingAndAlive(ghost), "nobody else dies");

            // The other damage mode: the same outright kill, no wound on the pool instead.
            // 另一种伤害模式：同样是直接击杀，而不是落在血量池上的伤势。
            stage.mode.setEnabled(!stage.modeBefore);
            ServerPlayerEntity second = stage.join("core_victim_two", WatheRoles.CIVILIAN, 2.0, 0.0);
            PlayerMoodComponent.KEY.get(second).setMood(0.05F);
            state.setHitCooldown(0);
            shop.setBalance(10);
            check(swing(stage, ghost, second) == ActionResult.SUCCESS && !GameFunctions.isPlayerPlayingAndAlive(second)
                            && SparkDlcDeathReasons.SOUL_DEVOUR.equals(DEATHS.get(second.getUuid()))
                            && shop.getBalance() == 10 + SackGhostRules.DEVOUR_REWARD,
                    "the devour is the same kill in the other damage mode: alive "
                            + GameFunctions.isPlayerPlayingAndAlive(second) + ", coins " + shop.getBalance());
        } finally {
            stage.restore();
        }
        context.complete();
    }

    // ---- The gun warning / 枪械警示 ----

    /**
     * What counts as a gun: the two gun tags and the firearms of the Murder Sense list, never its blades, thrown
     * things and poisons. The whole list is sorted here, so a new entry is classified deliberately.
     * 什么算枪：两个枪械标签，以及杀意感知清单中的枪，绝不包括其中的刀剑、投掷物与毒物。整份清单在此归类，因此新条目必须被有意归类。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theGunListIsSortedDeliberately(TestContext context) {
        Set<Identifier> guns = Set.of(
                Identifier.of("wathe", "revolver"),
                Identifier.of("wathe", "derringer"),
                Identifier.of("noellesroles", "demon_hunter_pistol"),
                SparkDLC.id("axmc"),
                SparkDLC.id("sphinx_hao_hand_gun"),
                SparkDLC.id("m1903a4"),
                SparkDLC.id("m16a4"));
        Set<Identifier> noGuns = Set.of(
                Identifier.of("wathe", "knife"),
                Identifier.of("wathe", "bat"),
                Identifier.of("wathe", "grenade"),
                Identifier.of("wathe", "poison_vial"),
                Identifier.of("wathe", "scorpion"),
                Identifier.of("noellesroles", "poison_needle"),
                Identifier.of("noellesroles", "poison_gas_bomb"),
                Identifier.of("noellesroles", "throwing_axe"),
                SparkDLC.id("ceremonial_sword"),
                SparkDLC.id("fire_poker"));
        for (Identifier id : MurderSenseAbility.DANGEROUS_ITEM_IDS) {
            check(guns.contains(id) != noGuns.contains(id), id + " of the Murder Sense list is sorted in this test");
            check(Registries.ITEM.containsId(id), id + " is a registered item");
            check(SackGhostThreat.isGun(new ItemStack(Registries.ITEM.get(id))) == guns.contains(id),
                    id + (guns.contains(id) ? " is a gun" : " is no gun"));
        }
        check(guns.size() + noGuns.size() == MurderSenseAbility.DANGEROUS_ITEM_IDS.size(), "nothing listed twice");
        for (String pistol : List.of("serial_pistol", "serial_left_pistol", "bandit_revolver", "savior_pistol",
                "gun_of_benevolence", "outlaw_gun")) {
            check(SackGhostThreat.isGun(new ItemStack(Registries.ITEM.get(SparkDLC.id(pistol)))),
                    pistol + " of sparkdlc:pistols is a gun");
        }
        check(!SackGhostThreat.isGun(ItemStack.EMPTY) && !SackGhostThreat.isGun(null)
                && !SackGhostThreat.isGun(new ItemStack(Items.DIRT))
                && !SackGhostThreat.isGun(new ItemStack(SparkDlcItems.ghostArt(GhostArt.VEIL))),
                "nothing, dirt and a ghost art are no guns");
        context.complete();
    }

    /**
     * The warning: 1 for a gun an enemy within 15 blocks carries, 2 for one it holds, 0 for a teammate's or beyond
     * the range; measured around the body while the realm is open.
     * 警示：15 格内的敌人携带枪为 1，手持枪为 2，队友的枪或超出范围为 0；里世界开启时以本体为中心测量。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theGunWarningSeesCarriedAndHeldGuns(TestContext context) {
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity ghost = stage.join("core_wary", SparkDlcRoles.sackGhost(), 0.0, 0.0);
            ServerPlayerEntity gunner = stage.join("core_gunner", WatheRoles.CIVILIAN, 3.0, 0.0);
            ServerPlayerEntity killer = stage.join("core_armed_ally", WatheRoles.KILLER, 0.0, 2.0);
            SackGhostComponent state = SackGhostComponent.KEY.get(ghost);
            SackGhostService.tick(ghost);
            killer.setStackInHand(Hand.MAIN_HAND, new ItemStack(WatheItems.REVOLVER));
            gunner.getInventory().setStack(4, new ItemStack(WatheItems.KNIFE));

            ticks(ghost, SackGhostRules.THREAT_INTERVAL_TICKS);
            check(state.threat() == SackGhostRules.THREAT_NONE && !state.bodyThreat(),
                    "a teammate's gun and an enemy's knife are no threat: " + state.threat());

            gunner.getInventory().setStack(20, new ItemStack(WatheItems.REVOLVER));
            check(SackGhostThreat.carriesGun(gunner) && !SackGhostThreat.holdsGun(gunner), "a gun in the backpack");
            ticks(ghost, SackGhostRules.THREAT_INTERVAL_TICKS);
            check(state.threat() == SackGhostRules.THREAT_CARRIED && !state.bodyThreat(),
                    "a carried gun warns at level 1: " + state.threat());

            gunner.getInventory().setStack(20, ItemStack.EMPTY);
            gunner.currentScreenHandler.setCursorStack(new ItemStack(WatheItems.REVOLVER));
            ticks(ghost, SackGhostRules.THREAT_INTERVAL_TICKS);
            check(state.threat() == SackGhostRules.THREAT_CARRIED, "a gun on the cursor is carried: " + state.threat());
            gunner.currentScreenHandler.setCursorStack(ItemStack.EMPTY);

            gunner.setStackInHand(Hand.OFF_HAND, new ItemStack(WatheItems.REVOLVER));
            ticks(ghost, SackGhostRules.THREAT_INTERVAL_TICKS);
            check(state.threat() == SackGhostRules.THREAT_HELD, "a gun in the offhand is held: " + state.threat());
            gunner.setStackInHand(Hand.OFF_HAND, ItemStack.EMPTY);
            gunner.setStackInHand(Hand.MAIN_HAND, new ItemStack(WatheItems.REVOLVER));
            ticks(ghost, SackGhostRules.THREAT_INTERVAL_TICKS);
            check(state.threat() == SackGhostRules.THREAT_HELD && !state.bodyThreat(),
                    "a gun in the main hand warns at level 2: " + state.threat());

            gunner.setPosition(stage.centre.add(15.5, 0.0, 0.0));
            ticks(ghost, SackGhostRules.THREAT_INTERVAL_TICKS);
            check(state.threat() == SackGhostRules.THREAT_NONE, "beyond 15 blocks there is no warning");

            // The realm: the warning watches over the body. / 里世界：警示守着本体。
            Vec3d body = stage.centre.add(20.0, 0.0, 0.0);
            state.openRealm(SackGhostRules.realmDurationTicks(3));
            state.setBody(4242, body, 0.0F);
            Class<?>[] update = {ServerPlayerEntity.class, SackGhostComponent.class, GameWorldComponent.class};
            invoke(SackGhostThreat.class, "update", update, ghost, state, stage.game);
            check(state.threat() == SackGhostRules.THREAT_HELD && state.bodyThreat(),
                    "a gun held near the body warns around the body: " + state.threat() + " " + state.bodyThreat());
            gunner.setPosition(stage.centre.add(3.0, 0.0, 0.0));
            invoke(SackGhostThreat.class, "update", update, ghost, state, stage.game);
            check(state.threat() == SackGhostRules.THREAT_NONE && state.bodyThreat(),
                    "next to the ghost but far from the body: nothing");
            state.closeRealm();
            state.clearBody();
            invoke(SackGhostThreat.class, "update", update, ghost, state, stage.game);
            check(state.threat() == SackGhostRules.THREAT_HELD && !state.bodyThreat(),
                    "the realm closed: around the ghost again");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    // ---- The target line / 目标行 ----

    /**
     * Once a second the ghost learns its enemies' SAN within 64 blocks, nearest first; an enemy without real mood
     * comes with its virtual health; teammates never.
     * 布袋鬼每秒得知 64 格内敌人的 SAN，由近到远；没有真实心情值的敌人附带其虚拟血量；队友从不出现。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theTargetLineListsEnemiesNearestFirst(TestContext context) {
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity ghost = stage.join("core_reader", SparkDlcRoles.sackGhost(), 0.0, 0.0);
            ServerPlayerEntity nearby = stage.join("core_read_near", WatheRoles.CIVILIAN, 2.0, 0.0);
            ServerPlayerEntity savior = stage.join("core_read_savior", SparkDlcRoles.savior(), 0.0, 3.0);
            ServerPlayerEntity killer = stage.join("core_read_ally", WatheRoles.KILLER, 1.0, 0.0);
            ServerPlayerEntity distant = stage.join("core_read_far", WatheRoles.CIVILIAN, -2.0, 0.0);
            distant.setPosition(stage.centre.add(0.0, 0.0, 65.0));
            SackGhostComponent state = SackGhostComponent.KEY.get(ghost);
            PlayerMoodComponent.KEY.get(nearby).setMood(0.5F);

            ticks(ghost, 20);
            Map<Integer, TargetMood> moods = state.targetMoods();
            check(new ArrayList<>(moods.keySet()).equals(List.of(nearby.getId(), savior.getId())),
                    "the enemies within 64 blocks, nearest first, no teammate: " + moods);
            TargetMood near = moods.get(nearby.getId());
            check(near.hasRealMood() && near.san() == SackGhostRules.sanOf(SackGhostMood.mood(nearby))
                    && near.san() < 50 && near.san() > 40, "the civilian's SAN as the erosion left it: " + near);
            TargetMood noMood = moods.get(savior.getId());
            check(!noMood.hasRealMood() && noMood.san() == TargetMood.NO_REAL_MOOD
                            && noMood.virtualHealth() == state.virtualHealth(savior.getUuid())
                            && noMood.virtualHealth() == SackGhostRules.VIRTUAL_HEALTH,
                    "an enemy without real mood comes with its virtual health: " + noMood);
            check(!near.marked() && !noMood.marked(), "nobody is marked yet");

            // A mark travels with the target line, so the ghost's client can say 已标记 for that enemy.
            // 标记随目标行同步，布袋鬼的客户端才能对该敌人显示“已标记”。
            state.mark(savior.getUuid());
            ticks(ghost, 20);
            check(state.targetMood(savior.getId()).marked() && !state.targetMood(nearby.getId()).marked(),
                    "a second later the marked enemy is listed as marked: " + state.targetMoods());
            state.unmark(savior.getUuid());

            distant.setPosition(stage.centre.add(0.0, 0.0, 10.0));
            ((GameWorldComponentAccessor) stage.game).sparkdlc$getDeadPlayers().add(nearby.getUuid());
            ticks(ghost, 20);
            check(new ArrayList<>(state.targetMoods().keySet()).equals(List.of(savior.getId(), distant.getId())),
                    "a second later: the dead one is gone, the newcomer is listed: " + state.targetMoods());
        } finally {
            stage.restore();
        }
        context.complete();
    }

    // ---- The shop / 商店 ----

    /**
     * The Sack Ghost's shop sells the lockpick alone, StarRailExpress's 75 coins less the 【联动-残月】 killers' 30%,
     * so 53, and no static rope; a Wathe killer keeps its shop.
     * 布袋鬼的商店只卖撬锁器，售价为 StarRailExpress 的 75 金币再减去【联动-残月】杀手的 30%，即 53，没有静力绳；Wathe 杀手的
     * 商店不变。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theShopSellsTheLockpickAlone(TestContext context) {
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity killer = stage.join("core_shop_killer", WatheRoles.KILLER, 0.0, 2.0);
            List<ShopEntry> killerShop = ShopUtils.getShopEntriesForPlayer(killer);
            ShopEntry watheLockpick = killerShop.stream().filter(entry -> "lockpick".equals(entry.id())).findFirst()
                    .orElseThrow(() -> new GameTestException("Wathe's killer shop has its lockpick"));
            check(killerShop.size() > 2 && killerShop.stream().anyMatch(entry -> "knife".equals(entry.id()))
                            && killerShop.stream().anyMatch(entry -> StaticRopeRules.SHOP_ENTRY_ID.equals(entry.id())),
                    "Wathe's killer keeps its whole shop: " + killerShop.stream().map(ShopEntry::id).toList());

            ServerPlayerEntity ghost = stage.join("core_shopper", SparkDlcRoles.sackGhost(), 0.0, 0.0);
            List<ShopEntry> entries = ShopUtils.getShopEntriesForPlayer(ghost);
            check(entries.size() == 1, "one row only: " + entries.stream().map(ShopEntry::id).toList());
            ShopEntry row = entries.get(0);
            check(SackGhostShopService.LOCKPICK_ENTRY_ID.equals(row.id()) && SackGhostRules.LOCKPICK_PRICE == 75
                            && row.price() == CrossoverKillerShopDiscount.discountedPrice(SackGhostRules.LOCKPICK_PRICE)
                            && row.price() == 53 && row.stack().isOf(WatheItems.LOCKPICK)
                            && row.maxStock() == watheLockpick.maxStock(),
                    "the lockpick for 53 coins: " + row.id() + " " + row.price());

            PlayerShopComponent shop = PlayerShopComponent.KEY.get(ghost);
            shop.initializeShop(entries);
            shop.setBalance(100);
            shop.tryBuy(0);
            check(shop.getBalance() == 47 && countItem(ghost, WatheItems.LOCKPICK) == 1,
                    "a lockpick for its price: " + shop.getBalance());
        } finally {
            stage.restore();
        }
        context.complete();
    }

    // ---- Drivers / 驱动 ----

    private static void ticks(ServerPlayerEntity ghost, int count) {
        for (int tick = 0; tick < count; tick++) {
            SackGhostService.tick(ghost);
        }
    }

    /** {@code SackGhostService.canDevour}, package-private in production. / 生产代码中为包私有。 */
    private static boolean canDevour(ServerPlayerEntity ghost, ServerPlayerEntity target) {
        return (Boolean) invoke(SackGhostService.class, "canDevour",
                new Class<?>[]{ServerPlayerEntity.class, ServerPlayerEntity.class}, ghost, target);
    }

    /**
     * A fully charged left click, as the server's attack packet handler raises it: the whole
     * {@code AttackEntityCallback} event. / 一次满蓄力左键，与服务端攻击数据包处理器触发的一致：完整的 {@code AttackEntityCallback} 事件。
     */
    private static ActionResult swing(Stage stage, ServerPlayerEntity attacker, ServerPlayerEntity victim) {
        setAttackTicks(attacker, 100);
        check(attacker.getAttackCooldownProgress(0.0F) >= 1.0F, "the attack is fully charged");
        return AttackEntityCallback.EVENT.invoker().interact(attacker, stage.world, Hand.MAIN_HAND, victim, null);
    }

    private static void uncharge(ServerPlayerEntity attacker) {
        setAttackTicks(attacker, 0);
        check(attacker.getAttackCooldownProgress(0.5F) < 1.0F, "the attack is not charged");
    }

    private static void setAttackTicks(ServerPlayerEntity player, int value) {
        try {
            Field ticks = LivingEntity.class.getDeclaredField("lastAttackedTicks");
            ticks.setAccessible(true);
            ticks.setInt(player, value);
        } catch (ReflectiveOperationException failure) {
            throw new GameTestException("cannot set the attack charge of the test player: " + failure);
        }
    }

    /**
     * Calls a package-private or private static method of production code; the rules forbid a test-only accessor.
     * 调用生产代码中包私有或私有的静态方法；规则禁止只为测试添加访问器。
     */
    private static Object invoke(Class<?> owner, String name, Class<?>[] types, Object... args) {
        try {
            Method method = owner.getDeclaredMethod(name, types);
            method.setAccessible(true);
            return method.invoke(null, args);
        } catch (InvocationTargetException e) {
            throw new GameTestException(owner.getSimpleName() + "." + name + " threw " + e.getCause());
        } catch (ReflectiveOperationException e) {
            throw new GameTestException(owner.getSimpleName() + "." + name + " is gone; update this test: " + e);
        }
    }

    // ---- Helpers / 辅助 ----

    private static int arts(ServerPlayerEntity player) {
        int held = artCount(player.currentScreenHandler.getCursorStack());
        for (int slot = 0; slot < player.getInventory().size(); slot++) {
            held += artCount(player.getInventory().getStack(slot));
        }
        return held;
    }

    private static int artCount(ItemStack stack) {
        return stack.getItem() instanceof GhostArtItem ? stack.getCount() : 0;
    }

    private static int count(ServerPlayerEntity player, GhostArt art) {
        return countItem(player, SparkDlcItems.ghostArt(art));
    }

    private static int countItem(ServerPlayerEntity player, Item item) {
        int held = 0;
        for (int slot = 0; slot < player.getInventory().size(); slot++) {
            ItemStack stack = player.getInventory().getStack(slot);
            if (stack.isOf(item)) {
                held += stack.getCount();
            }
        }
        return held;
    }

    private static GhostArt onlyArt(ServerPlayerEntity player) {
        GhostArt found = null;
        for (int slot = 0; slot < player.getInventory().size(); slot++) {
            if (player.getInventory().getStack(slot).getItem() instanceof GhostArtItem item) {
                check(found == null, "one art only");
                found = item.art();
            }
        }
        check(found != null, "an art was drawn");
        return found;
    }

    private static boolean near(float actual, float expected) {
        return Math.abs(actual - expected) <= EPSILON;
    }

    /** Every message the server sent to {@code player}: "chat:key" or "overlay:key". / 服务端发给 {@code player} 的每条消息。 */
    private static List<String> sent(ServerPlayerEntity player) {
        return ((RecordingNetworkHandler) player.networkHandler).messages;
    }

    private static List<String> chat(ServerPlayerEntity player) {
        return sent(player).stream().filter(line -> line.startsWith("chat:")).map(line -> line.substring(5)).toList();
    }

    private static List<String> overlay(ServerPlayerEntity player) {
        return sent(player).stream().filter(line -> line.startsWith("overlay:")).map(line -> line.substring(8))
                .toList();
    }

    /**
     * A faked ACTIVE round with fake connected players, as {@code SackGhostGameTest}'s: everything it changed is put
     * back by {@link #restore}. Deaths Wathe commits while a stage is open are recorded with their reason.
     * 伪造的 ACTIVE 回合与伪造的在线玩家，与 {@code SackGhostGameTest} 的相同：它改动的一切都由 {@link #restore} 还原。舞台打开期间
     * Wathe 落定的死亡连同原因一并记录。
     */
    private static final class Stage {
        final ServerWorld world;
        final GameWorldComponent game;
        final Vec3d centre;
        private final Map<UUID, ServerPlayerEntity> online;
        private final List<ServerPlayerEntity> playerList;
        private final List<ServerPlayerEntity> cast = new ArrayList<>();
        private final GameWorldComponent.GameStatus statusBefore;
        final HealthModeComponent mode;
        final boolean modeBefore;

        Stage(TestContext context) {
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
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            listenForDeaths();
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

        void restore() {
            for (ServerPlayerEntity player : cast) {
                UUID uuid = player.getUuid();
                SackGhostComponent.KEY.get(player).clear();
                SackGhostFormComponent.KEY.get(player).clear();
                SackGhostVictimComponent.KEY.get(player).clear();
                online.remove(uuid, player);
                playerList.remove(player);
                world.getEntitiesByClass(PlayerBodyEntity.class, new Box(centre, centre).expand(96.0),
                        corpse -> !corpse.isRemoved() && uuid.equals(corpse.getPlayerUuid())).forEach(Entity::discard);
                game.getRoles().remove(uuid);
                game.getGameProfiles().remove(uuid);
                ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().remove(uuid);
                DEATHS.remove(uuid);
                player.remove(Entity.RemovalReason.DISCARDED);
            }
            if (game.getGameStatus() != statusBefore) {
                game.setGameStatus(statusBefore);
            }
            if (mode.isEnabled() != modeBefore) {
                mode.setEnabled(modeBefore);
            }
        }
    }

    /**
     * Records the reason of every death of a test player of this class. Registered once; it only ever stores players
     * whose name marks them as this class's. / 记录本类测试玩家每次死亡的原因。只注册一次；只会记录名字表明属于本类的玩家。
     */
    private static synchronized void listenForDeaths() {
        if (listening) {
            return;
        }
        listening = true;
        KillPlayer.AFTER.register((victim, killer, reason) -> {
            if (victim != null && victim.getGameProfile().getName().startsWith("core_")) {
                DEATHS.put(victim.getUuid(), reason);
            }
        });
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
        UUID uuid = UUID.nameUUIDFromBytes(("sparkdlc-gametest-sack-ghost-core-" + name)
                .getBytes(StandardCharsets.UTF_8));
        ServerPlayerEntity player = new ServerPlayerEntity(world.getServer(), world, new GameProfile(uuid, name),
                SyncedClientOptions.createDefault());
        new RecordingNetworkHandler(player);
        check(player.networkHandler != null && !player.isSpectator() && !player.isCreative(),
                "a new server player is connected and in survival");
        return player;
    }

    /**
     * Sends nothing, and keeps the translation key of every chat and action-bar message it was asked to send.
     * 不发送任何数据包，并记下被要求发送的每条聊天与动作栏消息的翻译键。
     */
    private static final class RecordingNetworkHandler extends ServerPlayNetworkHandler {
        final List<String> messages = new ArrayList<>();

        RecordingNetworkHandler(ServerPlayerEntity player) {
            super(player.getServer(), new ClientConnection(NetworkSide.CLIENTBOUND), player,
                    ConnectedClientData.createDefault(player.getGameProfile(), false));
        }

        @Override
        public void send(Packet<?> packet, @Nullable PacketCallbacks callbacks) {
            if (packet instanceof GameMessageS2CPacket message) {
                String key = message.content().getContent() instanceof TranslatableTextContent translatable
                        ? translatable.getKey() : message.content().getString();
                messages.add((message.overlay() ? "overlay:" : "chat:") + key);
            }
        }
    }

    private static void check(boolean condition, String what) {
        if (!condition) {
            throw new GameTestException(what);
        }
    }
}
