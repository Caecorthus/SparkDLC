package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor;
import dev.caecorthus.sparkdlc.role.civilian.jotaro.JotaroRules;
import dev.caecorthus.sparkdlc.role.civilian.jotaro.JotaroTimeStopService;
import dev.caecorthus.sparkdlc.timestop.TimeStopService;
import dev.caecorthus.sparkdlc.timestop.api.TimeStops;
import dev.caecorthus.sparkdlc.trait.component.TraitWorldComponent;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.GameTimeComponent;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.Entity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.PacketCallbacks;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.SyncedClientOptions;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.network.packet.s2c.play.TitleS2CPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.PlayerManager;
import net.minecraft.server.ServerTickManager;
import net.minecraft.server.network.ConnectedClientData;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The time stop core ({@code timestop}, {@link TimeStops}): one stop at a time and only in an active round; the owner
 * and whoever a mover rule admits move, every other living participant is frozen (no movement, no item use, no
 * attack, no drop or hand swap) while the dead stay untouched; a revoked mover freezes where it stands; the stop
 * freezes the server tick manager, holds Wathe's round clock still, and lets go at the end of its length, when the
 * round stops, and when its owner dies, putting back an admin's earlier {@code /tick freeze}.
 *
 * <p>The harness is that of {@code ApprenticeWandGameTest}: real server players that never join, put into the world
 * and listed as online for the test's span, in a faked ACTIVE round. Each test runs in one server task, drives the
 * stop's ticks itself ({@link TimeStopService#tick}, the end-of-tick listener body) and ends any stop and restores
 * every global in a {@code finally}, so the frozen tick manager never outlives the task.</p>
 *
 * 时停核心（{@code timestop}，{@link TimeStops}）：同一时间只有一次，且只在进行中的对局里；发起者与可行动规则放行的人可以行动，
 * 其余每名存活参与者都被冻结（不能移动、使用物品、攻击、丢弃或换手），死者不受影响；被收回行动能力的可行动者原地冻结；时停冻结
 * 服务器 tick 管理器、让 Wathe 的对局时钟停住，并在时长用完、对局停止、发起者死亡时解除，同时恢复管理员此前的
 * {@code /tick freeze}。
 *
 * <p>测试支架沿用 {@code ApprenticeWandGameTest}：从未加入的真实服务端玩家，被放入世界并在测试期间列为在线，处于伪造的 ACTIVE
 * 对局中。每个测试在一个服务器任务中运行，自行推进时停的刻（{@link TimeStopService#tick}，即刻末监听器的主体），并在
 * {@code finally} 中结束时停、恢复所有全局状态，冻结的 tick 管理器绝不会延续到任务之外。</p>
 */
public final class TimeStopGameTest implements FabricGameTest {
    private static final Text TITLE = Text.literal("The World");
    /** Players the test mover rule admits; empty outside a test. / 测试可行动规则放行的玩家；测试之外为空。 */
    private static final Set<UUID> ADMITTED = ConcurrentHashMap.newKeySet();
    private static boolean ruleRegistered;

    // ---- Start / 开始 ----

    /**
     * A stop starts in an active round, freezes the tick manager and refuses a second one; with no active round, or
     * a dead owner, nothing starts. / 进行中的对局里时停可以开始并冻结 tick 管理器，第二次被拒绝；没有进行中的对局或发起者已死时
     * 什么都不会开始。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aStopStartsOnceAndOnlyInAnActiveRound(TestContext context) {
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity owner = stage.join("start_owner", WatheRoles.CIVILIAN, -2.0, 0.0);
            ServerPlayerEntity other = stage.join("start_other", WatheRoles.KILLER, 2.0, 0.0);
            check(!TimeStops.isActive(owner) && !TimeStops.isFrozen(other), "no stop before the start");

            stage.game.setGameStatus(GameWorldComponent.GameStatus.STARTING);
            check(!TimeStops.start(owner, 100, TITLE), "no stop while the round is only starting");
            stage.game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);

            stage.kill(owner);
            check(!TimeStops.start(owner, 100, TITLE), "a dead owner stops no time");
            stage.alive(owner);

            check(TimeStops.start(owner, 100, TITLE), "the stop starts in an active round");
            check(TimeStops.isActive(other) && stage.server.getTickManager().isFrozen(),
                    "the stop runs and freezes the tick manager");
            check(TimeStops.remainingTicks(owner) == 100, "100 ticks left: " + TimeStops.remainingTicks(owner));
            check(!TimeStops.start(other, 100, TITLE) && !TimeStops.start(owner, 100, TITLE),
                    "a second stop is refused while one runs");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /** A failed announcement cannot make a running stop free. / 播报失败也不能让已发动的时停免掉冷却。 */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aFailedTitleDoesNotAllowAnImmediateSecondStop(TestContext context) {
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity owner = stage.join("cast_owner", SparkDlcRoles.jotaro(), -2.0, 0.0);
            ServerPlayerEntity other = stage.join("cast_other", WatheRoles.KILLER, 2.0, 0.0);
            SilentNetworkHandler recipient = (SilentNetworkHandler) other.networkHandler;
            recipient.titleFailure = new IllegalStateException("failed to send the time stop title");
            try {
                JotaroTimeStopService.tryUse(owner);
                throw new GameTestException("the simulated title failure did not fire");
            } catch (IllegalStateException failure) {
                if (failure != recipient.titleFailure) {
                    throw failure;
                }
            }
            recipient.titleFailure = null;
            check(TimeStops.isActive(owner) && stage.server.getTickManager().isFrozen(), "the first stop started");
            for (int tick = 0; tick < JotaroRules.TIME_STOP_TICKS; tick++) {
                TimeStopService.tick(stage.server);
            }
            check(!TimeStops.isActive(owner), "the first stop ended");
            JotaroTimeStopService.tryUse(owner);
            check(!TimeStops.isActive(owner), "the caster could stop time again immediately after the failed title");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    // ---- The frozen / 被冻结者 ----

    /**
     * The owner moves and uses items; a frozen player's moves are ignored, its drop and swap refused, and its
     * item use and attacks fail before every other listener. A dead player is not frozen.
     * 发起者可以移动与使用物品；被冻结者的移动包被忽略，丢弃与换手被拒绝，使用物品与攻击先于其他监听器失败。死者不被冻结。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theFrozenCannotActWhileTheOwnerCan(TestContext context) {
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity owner = stage.join("act_owner", WatheRoles.CIVILIAN, -2.0, -2.0);
            ServerPlayerEntity frozen = stage.join("act_frozen", WatheRoles.KILLER, 2.0, -2.0);
            ServerPlayerEntity dead = stage.join("act_dead", WatheRoles.CIVILIAN, 2.0, 2.0);
            stage.kill(dead);
            hold(owner, new ItemStack(Items.SNOWBALL, 4));
            hold(frozen, new ItemStack(Items.SNOWBALL, 4));
            owner.getInventory().setStack(PlayerInventoryOffhand.SLOT, new ItemStack(Items.STICK));
            frozen.getInventory().setStack(PlayerInventoryOffhand.SLOT, new ItemStack(Items.STICK));

            check(TimeStops.start(owner, 100, TITLE), "the stop starts");
            check(!TimeStops.isFrozen(owner) && TimeStops.isFrozen(frozen) && !TimeStops.isFrozen(dead),
                    "the owner moves, the other living participant is frozen, the dead one is not");

            // Movement: the owner's move lands, the frozen one's is ignored. / 移动：发起者的移动生效，被冻结者的被忽略。
            Vec3d ownerBefore = owner.getPos();
            Vec3d frozenBefore = frozen.getPos();
            move(owner, ownerBefore.add(0.3, 0.0, 0.0));
            move(frozen, frozenBefore.add(0.3, 0.0, 0.0));
            check(owner.getPos().distanceTo(ownerBefore) > 0.2, "the owner's move lands: " + owner.getPos());
            check(frozen.getPos().distanceTo(frozenBefore) < 1.0E-6, "the frozen move is ignored: " + frozen.getPos());

            // Item use and attacks. / 使用物品与攻击。
            check(UseItemCallback.EVENT.invoker().interact(frozen, stage.world, Hand.MAIN_HAND).getResult()
                    == ActionResult.FAIL, "a frozen player's item use fails");
            check(UseItemCallback.EVENT.invoker().interact(owner, stage.world, Hand.MAIN_HAND).getResult()
                    != ActionResult.FAIL, "the owner's item use is not refused");
            check(AttackEntityCallback.EVENT.invoker().interact(frozen, stage.world, Hand.MAIN_HAND, owner, null)
                    == ActionResult.FAIL, "a frozen player's attack fails");

            // Drop and hand swap. / 丢弃与换手。
            act(frozen, PlayerActionC2SPacket.Action.DROP_ITEM);
            act(frozen, PlayerActionC2SPacket.Action.SWAP_ITEM_WITH_OFFHAND);
            check(frozen.getMainHandStack().isOf(Items.SNOWBALL) && frozen.getMainHandStack().getCount() == 4
                    && frozen.getOffHandStack().isOf(Items.STICK), "the frozen player keeps both hands as they were");
            // Wathe itself restricts drops and swaps in a round, so the owner's are not asserted here; the stop's own
            // refusal stands even where Wathe would let them through.
            // Wathe 自身在对局中限制丢弃与换手，因此这里不断言发起者的结果；时停自己的拒绝在 Wathe 放行之处同样有效。
        } finally {
            stage.restore();
        }
        context.complete();
    }

    // ---- Movers / 可行动者 ----

    /**
     * A mover rule admits a player at the start; revoking a mover (the owner included) freezes it for the rest of the
     * stop. / 可行动规则在开始时放行玩家；收回可行动者（包括发起者）的行动能力后，它在时停剩余时间内被冻结。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aMoverRuleAdmitsAndARevokeFreezes(TestContext context) {
        Stage stage = new Stage(context);
        try {
            ensureRule();
            ServerPlayerEntity owner = stage.join("mv_owner", WatheRoles.CIVILIAN, -2.0, 0.0);
            ServerPlayerEntity admitted = stage.join("mv_admitted", WatheRoles.CIVILIAN, 0.0, 2.0);
            ServerPlayerEntity other = stage.join("mv_other", WatheRoles.KILLER, 2.0, 0.0);
            ADMITTED.add(admitted.getUuid());

            check(TimeStops.start(owner, 100, TITLE), "the stop starts");
            check(!TimeStops.isFrozen(admitted) && TimeStops.isFrozen(other),
                    "the rule admits its player and no one else");

            Vec3d before = admitted.getPos();
            TimeStops.revokeMovement(admitted);
            check(TimeStops.isFrozen(admitted), "a revoked mover is frozen");
            move(admitted, before.add(0.3, 0.0, 0.0));
            check(admitted.getPos().distanceTo(before) < 1.0E-6, "where it stands: " + admitted.getPos());

            TimeStops.revokeMovement(owner);
            check(TimeStops.isFrozen(owner) && TimeStops.isActive(owner),
                    "the owner can lose its freedom too, and the stop goes on");
            TimeStops.revokeMovement(other);
            check(TimeStops.isFrozen(other), "revoking a frozen player changes nothing");
        } finally {
            ADMITTED.clear();
            stage.restore();
        }
        context.complete();
    }

    /**
     * Who moves in a stop somebody else started (owner 2026-12-09), each through its own feature's mover rule: Jotaro,
     * the Grand Witch, the Savior, the Final Moment Loose End and the Maid Sakuya. A Loose End outside a Final
     * Moment, a Dio in another player's stop and an ordinary killer are frozen. In Dio's own stop he moves as its
     * owner, and the same five still move.
     * 别人发起的时停中谁能行动（所有者 2026-12-09），各自经由所属功能的可行动规则：承太郎、大魔女、救世主、终局亡命徒与女仆长咲夜。
     * 不在终局时刻中的亡命徒、别人时停中的迪奥与普通杀手都被冻结。迪奥自己发起的时停中，他作为发起者行动，上述五者照样能行动。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theExemptRolesMoveInAnyonesStop(TestContext context) {
        Stage stage = new Stage(context);
        TraitWorldComponent traits = TraitWorldComponent.KEY.get(stage.world);
        try {
            check(!traits.isFinalMomentActive(), "no Final Moment is left from another round");
            ServerPlayerEntity owner = stage.join("ex_owner", WatheRoles.CIVILIAN, -2.0, -2.0);
            ServerPlayerEntity jotaro = stage.join("ex_jotaro", SparkDlcRoles.jotaro(), 0.0, -2.0);
            ServerPlayerEntity grandWitch = stage.join("ex_witch", SparkDlcRoles.grandWitch(), 2.0, -2.0);
            ServerPlayerEntity savior = stage.join("ex_savior", SparkDlcRoles.savior(), -2.0, 0.0);
            ServerPlayerEntity finalLooseEnd = stage.join("ex_final", WatheRoles.LOOSE_END, 0.0, 0.0);
            ServerPlayerEntity sakuya = stage.join("ex_sakuya", SparkDlcRoles.maidSakuya(), 2.0, 0.0);
            ServerPlayerEntity plainLooseEnd = stage.join("ex_loose", WatheRoles.LOOSE_END, -2.0, 2.0);
            ServerPlayerEntity dio = stage.join("ex_dio", SparkDlcRoles.dio(), 0.0, 2.0);
            ServerPlayerEntity killer = stage.join("ex_killer", WatheRoles.KILLER, 2.0, 2.0);
            // The Final Moment's own record: the moment runs and this Loose End is one of its own.
            // 终局时刻自身的记录：终局时刻进行中，且这名亡命徒属于它。
            traits.setFinalMomentActive(true);
            traits.markFinalMomentLooseEnd(finalLooseEnd.getUuid());
            List<ServerPlayerEntity> movers = List.of(jotaro, grandWitch, savior, finalLooseEnd, sakuya);

            check(TimeStops.start(owner, 100, TITLE), "a civilian's stop starts");
            for (ServerPlayerEntity mover : movers) {
                check(!TimeStops.isFrozen(mover), mover.getNameForScoreboard() + " moves in another player's stop");
                Vec3d before = mover.getPos();
                move(mover, before.add(0.3, 0.0, 0.0));
                check(mover.getPos().distanceTo(before) > 0.2,
                        mover.getNameForScoreboard() + "'s move lands: " + mover.getPos());
            }
            check(TimeStops.isFrozen(plainLooseEnd), "a Loose End who is not the Final Moment's is frozen");
            check(TimeStops.isFrozen(dio), "Dio is frozen by another player's stop");
            check(TimeStops.isFrozen(killer), "an ordinary killer is frozen");
            Vec3d dioBefore = dio.getPos();
            move(dio, dioBefore.add(0.3, 0.0, 0.0));
            check(dio.getPos().distanceTo(dioBefore) < 1.0E-6, "the frozen Dio's move is ignored: " + dio.getPos());

            TimeStopService.endOn(stage.server);
            check(TimeStops.start(dio, 100, TITLE), "Dio's own stop starts");
            check(!TimeStops.isFrozen(dio), "Dio moves in his own stop, as its owner");
            for (ServerPlayerEntity mover : movers) {
                check(!TimeStops.isFrozen(mover), mover.getNameForScoreboard() + " moves in Dio's stop too");
            }
            check(TimeStops.isFrozen(owner) && TimeStops.isFrozen(plainLooseEnd) && TimeStops.isFrozen(killer),
                    "everyone else is frozen by Dio's stop");

            TimeStopService.endOn(stage.server);
            check(TimeStops.start(jotaro, 100, TITLE), "Jotaro's own stop starts");
            check(!TimeStops.isFrozen(jotaro) && TimeStops.isFrozen(dio) && !TimeStops.isFrozen(sakuya)
                            && !TimeStops.isFrozen(savior),
                    "Jotaro's stop freezes Dio and lets the other exempt roles move");
        } finally {
            // As the next round's start does for a world without a running round (LastStandFinalMomentShieldGameTest).
            // 与下一局开始时对没有进行中对局的世界所做的一样（见 LastStandFinalMomentShieldGameTest）。
            traits.clearRoundState();
            stage.restore();
        }
        context.complete();
    }

    /**
     * {@link TimeStops#grantMovement}: a frozen player becomes a mover for the rest of the stop, and can be revoked
     * again; granting a mover, or granting with no stop running, changes nothing and does not leak into the next stop.
     * {@link TimeStops#grantMovement}：被冻结的玩家在时停剩余时间里成为可行动者，之后仍可被收回；对可行动者授予、或在没有时停时
     * 授予都不产生变化，也不会带入下一次时停。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void grantedMovementFreesAFrozenPlayerMidStop(TestContext context) {
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity owner = stage.join("gr_owner", WatheRoles.CIVILIAN, -2.0, 0.0);
            ServerPlayerEntity late = stage.join("gr_late", WatheRoles.CIVILIAN, 0.0, 2.0);
            ServerPlayerEntity other = stage.join("gr_other", WatheRoles.KILLER, 2.0, 0.0);

            TimeStops.grantMovement(late);
            check(!TimeStops.isActive(owner), "granting with no stop running starts nothing");
            check(TimeStops.start(owner, 100, TITLE), "the stop starts");
            check(TimeStops.isFrozen(late) && TimeStops.isFrozen(other),
                    "a grant made before the stop is not carried into it");

            Vec3d before = late.getPos();
            move(late, before.add(0.3, 0.0, 0.0));
            check(late.getPos().distanceTo(before) < 1.0E-6, "frozen: the move is ignored");
            TimeStops.grantMovement(late);
            check(!TimeStops.isFrozen(late) && TimeStops.isFrozen(other) && TimeStops.isActive(owner),
                    "the granted player moves, nobody else does, and the stop goes on");
            check(TimeStops.remainingTicks(owner) == 100, "a grant costs the stop no time");
            move(late, before.add(0.3, 0.0, 0.0));
            check(late.getPos().distanceTo(before) > 0.2, "its move lands now: " + late.getPos());
            check(UseItemCallback.EVENT.invoker().interact(late, stage.world, Hand.MAIN_HAND).getResult()
                    != ActionResult.FAIL, "and its item use is no longer refused");

            TimeStops.grantMovement(late);
            TimeStops.grantMovement(owner);
            check(!TimeStops.isFrozen(late) && !TimeStops.isFrozen(owner), "granting a mover changes nothing");
            TimeStops.revokeMovement(late);
            check(TimeStops.isFrozen(late), "a granted mover can be revoked again");
            TimeStops.grantMovement(late);
            check(!TimeStops.isFrozen(late), "and granted once more");

            TimeStopService.endOn(stage.server);
            check(TimeStops.start(owner, 100, TITLE), "a new stop starts");
            check(TimeStops.isFrozen(late), "a grant lasts only for the stop it was made in");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    // ---- Ends / 结束 ----

    /**
     * The stop lasts its length, holds the round clock still meanwhile, and unfreezes the tick manager at the end;
     * a round that stops, or an owner who dies, ends it at once. / 时停持续其时长，期间让对局时钟停住，结束时解冻 tick 管理器；
     * 对局停止或发起者死亡会立即结束时停。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theStopEndsOnTimeAtRoundStopAndWithItsOwner(TestContext context) {
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity owner = stage.join("end_owner", WatheRoles.CIVILIAN, -2.0, 0.0);
            ServerPlayerEntity other = stage.join("end_other", WatheRoles.KILLER, 2.0, 0.0);
            GameTimeComponent clock = GameTimeComponent.KEY.get(stage.world);
            clock.time = 1200;

            // Length. / 时长。
            check(TimeStops.start(owner, 3, TITLE), "a 3-tick stop starts");
            for (int tick = 0; tick < 2; tick++) {
                // The order of a server tick: hold the clock, the world ticks its components, then the stop's tick.
                // 服务端一刻的顺序：先停住时钟，世界 tick 其组件，再执行时停的刻。
                TimeStopService.holdRoundClock(stage.server);
                clock.tick();
                TimeStopService.tick(stage.server);
                check(TimeStops.isActive(owner) && TimeStops.isFrozen(other), "still running after tick " + tick);
            }
            check(clock.time == 1200, "the round clock stood still: " + clock.time);
            TimeStopService.tick(stage.server);
            check(!TimeStops.isActive(owner) && !TimeStops.isFrozen(other)
                    && !stage.server.getTickManager().isFrozen(), "after 3 ticks time moves again");
            clock.tick();
            check(clock.time == 1199, "and so does the round clock: " + clock.time);

            // Round stop. / 对局停止。
            check(TimeStops.start(owner, 100, TITLE), "a new stop starts");
            stage.game.setGameStatus(GameWorldComponent.GameStatus.STOPPING);
            TimeStopService.tick(stage.server);
            check(!TimeStops.isActive(owner) && !stage.server.getTickManager().isFrozen(),
                    "a round that stops ends the time stop");
            stage.game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);

            // Round finalize. / 对局收尾。
            check(TimeStops.start(owner, 100, TITLE), "another stop starts");
            TimeStopService.endOn(stage.server);
            check(!TimeStops.isActive(owner) && !stage.server.getTickManager().isFrozen(),
                    "the round-finalize end lets go");

            // The owner dies. / 发起者死亡。
            check(TimeStops.start(owner, 100, TITLE), "a last stop starts");
            stage.kill(owner);
            TimeStopService.tick(stage.server);
            check(!TimeStops.isActive(other) && !stage.server.getTickManager().isFrozen(),
                    "the stop ends with its owner");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /**
     * A tick manager an admin froze before the stop stays frozen after it. / 管理员在时停前冻结的 tick 管理器在时停后仍保持冻结。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void anEarlierTickFreezeSurvivesTheStop(TestContext context) {
        Stage stage = new Stage(context);
        ServerTickManager tickManager = stage.server.getTickManager();
        try {
            ServerPlayerEntity owner = stage.join("tf_owner", WatheRoles.CIVILIAN, -2.0, 0.0);
            tickManager.setFrozen(true);
            check(TimeStops.start(owner, 1, TITLE), "the stop starts on a frozen server");
            TimeStopService.tick(stage.server);
            check(!TimeStops.isActive(owner) && tickManager.isFrozen(), "the admin's freeze is still there");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    // ---- Harness / 测试支架 ----

    private static synchronized void ensureRule() {
        if (!ruleRegistered) {
            ruleRegistered = true;
            TimeStops.registerMoverRule((player, owner) -> ADMITTED.contains(player.getUuid()));
        }
    }

    private static void hold(ServerPlayerEntity player, ItemStack stack) {
        player.getInventory().selectedSlot = 0;
        player.getInventory().setStack(0, stack);
    }

    private static void move(ServerPlayerEntity player, Vec3d to) {
        // Start the anti-cheat's last-tick position where the player stands, as the handler's tick does.
        // 让反作弊的上一刻位置从玩家所在处开始，与处理器每刻所做的相同。
        player.networkHandler.syncWithPlayerPosition();
        player.networkHandler.onPlayerMove(new PlayerMoveC2SPacket.PositionAndOnGround(to.x, to.y, to.z, true));
    }

    private static void act(ServerPlayerEntity player, PlayerActionC2SPacket.Action action) {
        player.networkHandler.onPlayerAction(new PlayerActionC2SPacket(action, BlockPos.ORIGIN, Direction.DOWN));
    }

    /** Vanilla's off-hand slot index in the player inventory. / 原版玩家物品栏中副手的槽位编号。 */
    private static final class PlayerInventoryOffhand {
        static final int SLOT = 40;
    }

    private static final class Stage {
        final ServerWorld world;
        final MinecraftServer server;
        final GameWorldComponent game;
        final Vec3d centre;
        private final Map<UUID, ServerPlayerEntity> online;
        private final List<ServerPlayerEntity> playerList;
        private final List<ServerPlayerEntity> cast = new ArrayList<>();
        private final GameWorldComponent.GameStatus statusBefore;
        private final boolean tickFrozenBefore;
        private final int clockBefore;

        Stage(TestContext context) {
            world = context.getWorld();
            server = world.getServer();
            game = GameWorldComponent.KEY.get(world);
            online = onlinePlayers(world);
            playerList = playerList(world);
            statusBefore = game.getGameStatus();
            tickFrozenBefore = server.getTickManager().isFrozen();
            clockBefore = GameTimeComponent.KEY.get(world).time;
            centre = Vec3d.ofBottomCenter(context.getAbsolutePos(new BlockPos(4, 2, 4)));
            // See BodyDamageGameTest.Round: a test may start inside the fade of Wathe's own stop at server start.
            // 见 BodyDamageGameTest.Round：测试可能在服务器启动时 Wathe 自身停止流程的淡出期间开始。
            if (statusBefore == GameWorldComponent.GameStatus.STOPPING && game.getRoles().isEmpty()) {
                game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
            }
            check(!game.isRunning(), "no round runs when a test starts: " + statusBefore);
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

        void kill(ServerPlayerEntity player) {
            ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().add(player.getUuid());
            check(!GameFunctions.isPlayerPlayingAndAlive(player), "the player is dead");
        }

        void alive(ServerPlayerEntity player) {
            ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().remove(player.getUuid());
            check(GameFunctions.isPlayerPlayingAndAlive(player), "the player is alive again");
        }

        void restore() {
            TimeStopService.endOn(server);
            server.getTickManager().setFrozen(tickFrozenBefore);
            GameTimeComponent.KEY.get(world).time = clockBefore;
            for (ServerPlayerEntity player : cast) {
                UUID uuid = player.getUuid();
                online.remove(uuid, player);
                playerList.remove(player);
                game.getRoles().remove(uuid);
                game.getGameProfiles().remove(uuid);
                ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().remove(uuid);
                player.remove(Entity.RemovalReason.DISCARDED);
            }
            if (game.getGameStatus() != statusBefore) {
                game.setGameStatus(statusBefore);
            }
        }
    }

    /** Vanilla's map of online players by UUID; see {@code AnyHolderFiveItemsGameTest#onlinePlayers}. / 原版在线玩家表。 */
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
     * Vanilla's list of online players ({@code PlayerManager#getPlayerList}), which the stop walks to find movers and
     * the frozen. / 原版在线玩家列表（{@code PlayerManager#getPlayerList}），时停遍历它来找出可行动者与被冻结者。
     */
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

    private static ServerPlayerEntity newPlayer(ServerWorld world, String name) {
        UUID uuid = UUID.nameUUIDFromBytes(("sparkdlc-gametest-time-stop-" + name).getBytes(StandardCharsets.UTF_8));
        ServerPlayerEntity player = new ServerPlayerEntity(world.getServer(), world, new GameProfile(uuid, name),
                SyncedClientOptions.createDefault());
        new SilentNetworkHandler(player);
        check(player.networkHandler != null && !player.isSpectator() && !player.isCreative(),
                "a new server player is connected and in survival");
        return player;
    }

    /** Sends nothing; its superclass makes it the player's handler. / 不发送任何数据；其父类会把它设为该玩家的处理器。 */
    private static final class SilentNetworkHandler extends ServerPlayNetworkHandler {
        private @Nullable IllegalStateException titleFailure;

        SilentNetworkHandler(ServerPlayerEntity player) {
            super(player.getServer(), new ClientConnection(NetworkSide.CLIENTBOUND), player,
                    ConnectedClientData.createDefault(player.getGameProfile(), false));
        }

        @Override
        public void send(Packet<?> packet, @Nullable PacketCallbacks callbacks) {
            if (packet instanceof TitleS2CPacket && titleFailure != null) {
                throw titleFailure;
            }
        }
    }

    private static void check(boolean condition, String what) {
        if (!condition) {
            throw new GameTestException(what);
        }
    }
}
