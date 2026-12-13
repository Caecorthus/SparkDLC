package dev.caecorthus.sparkdlc.item.noose;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.SparkDlcEntities;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.role.civilian.controlexpert.ControlExpertStun;
import dev.caecorthus.sparkdlc.role.civilian.seeker.SeekerBreakSource;
import dev.caecorthus.sparkdlc.role.civilian.seeker.SeekerTargeting;
import dev.caecorthus.sparkdlc.role.civilian.seeker.device.SeekerDeviceService;
import dev.caecorthus.sparkdlc.role.civilian.seeker.hit.SeekerDeviceHits;
import dev.caecorthus.sparkdlc.role.civilian.undercover.UndercoverRoleRules;
import dev.caecorthus.sparkdlc.item.rope.RopeRules;
import dev.caecorthus.sparkdlc.role.killer.hiro.shop.HiroShopRules;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.cca.GameRoundEndComponent;
import dev.doctor4t.wathe.cca.GameTimeComponent;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.MapVariablesWorldComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.record.GameRecordManager;
import net.fabricmc.fabric.impl.event.interaction.FakePlayerNetworkHandler;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.Blocks;
import net.minecraft.block.SlabBlock;
import net.minecraft.block.enums.SlabType;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.packet.c2s.common.SyncedClientOptions;
import net.minecraft.server.PlayerManager;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The Noose on a real server, end to end: placement, catch, strangle, rescue, break and lifecycle, in a faked ACTIVE
 * round (Fabric fake players in the online map, a Wathe match record for the noose's match binding, a play area, a round
 * clock) under a stone ceiling built at relative y 5 of the empty structure. Each test has its own batch: a noose runs
 * for hundreds of ticks on the shared round state, which the default batch's tests rewrite while running beside it.
 * 套绳在真实服务器上的端到端测试：放置、套住、勒杀、解救、破坏与生命周期，均在伪造的 ACTIVE 对局中进行（Fabric 假玩家登记在在线
 * 索引中，Wathe 对局记录提供套绳的对局绑定，另设游戏区域与回合时钟），场景是在空结构相对 y 5 处搭建的石头天花板。每个测试单独成批：
 * 套绳要在共享的对局状态上运行数百刻，默认批次中同时运行的测试会改写这些状态。
 */
public final class NooseGameTest implements FabricGameTest {
    /** Relative y of the ceiling the nooses hang from. / 套绳所挂天花板的相对 y。 */
    private static final int CEILING_Y = 5;
    /** Relative feet height of every actor. / 所有角色的相对脚底高度。 */
    private static final int FEET_Y = 1;
    private static final Identifier UNDERCOVER = UndercoverRoleRules.UNDERCOVER_ID;

    /** Victim uuid -> killer and reason of its last Wathe death. / 受害者 uuid -> 最近一次 Wathe 死亡的凶手与原因。 */
    private static final Map<UUID, Kill> KILLS = new ConcurrentHashMap<>();
    private static boolean listening;

    private record Kill(@Nullable UUID killer, Identifier reason) {
    }

    /**
     * 二阶堂希罗's two ropes (owner 2026-12-12: "二阶堂希罗的两个绳子都应该有开局的45s cd"): the Rope and the Noose rows of her shop
     * both carry Wathe's 45 s opening cooldown, and no other row does.
     * 二阶堂希罗的两种绳子（所有者 2026-12-12：“二阶堂希罗的两个绳子都应该有开局的45s cd”）：她商店中的绳索与套绳条目都带有 Wathe 的
     * 45 秒开局冷却，其他条目都没有。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "noose_hiro_shop")
    public void hirosRopeAndNooseRowsOpenAfterFortyFiveSeconds(TestContext test) {
        check(HiroShopRules.ROPE_OPENING_COOLDOWN_TICKS == 900 && HiroShopRules.NOOSE_OPENING_COOLDOWN_TICKS == 900,
                "45 s each");
        for (HiroShopRules.PlannedEntry entry : HiroShopRules.plannedEntries()) {
            boolean rope = entry.item().equals(RopeRules.ITEM_ID) || entry.item().equals(NooseRules.ITEM_ID);
            check(entry.openingCooldownTicks() == (rope ? 900 : 0),
                    entry.id() + ": opening cooldown " + entry.openingCooldownTicks());
        }
        check(HiroShopRules.plannedEntries().stream().filter(entry -> entry.openingCooldownTicks() > 0).count() == 2,
                "exactly the two rope rows");
        test.complete();
    }

    /**
     * Placement through {@code NooseItem.useOnBlock}: valid under a stone ceiling with three blocks of air; refused on a
     * side face, over one block of clearance ({@code no_room}), within 1.5 of another noose, for a third noose of the same placer and
     * outside an ACTIVE round. Each refused spot is then shown to be valid for the reason under test alone.
     * 经由 {@code NooseItem.useOnBlock} 放置：石头天花板下有三格空气时可放；在侧面、净空只有一格（{@code no_room}）、距另一套绳不足 1.5、同一放置者的
     * 第三个套绳以及不在 ACTIVE 回合时均被拒绝。随后证明每个被拒绝的位置只因所测原因而被拒绝。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "noose_placement")
    public void placementFollowsTheSpotTheRoundAndTheCap(TestContext test) {
        Round round = new Round(test);
        round.guard(() -> {
            ServerPlayerEntity killer = round.add(WatheRoles.KILLER, 7.5, 0.5);
            ServerPlayerEntity second = round.add(WatheRoles.KILLER, 7.5, 2.5);
            round.add(WatheRoles.CIVILIAN, 0.5, 7.5);
            round.startMatch();
            killer.getInventory().setStack(0, new ItemStack(SparkDlcItems.noose(), 16));
            second.getInventory().setStack(0, new ItemStack(SparkDlcItems.noose(), 16));
            killer.getInventory().selectedSlot = 0;
            second.getInventory().selectedSlot = 0;
            test.getWorld().setBlockState(round.abs(4, 3, 4), Blocks.STONE.getDefaultState());

            check(round.place(killer, 1, 1, Direction.DOWN) == ActionResult.CONSUME, "a valid spot takes the noose");
            NooseEntity first = round.nooseAt(1, 1);
            check(first != null && first.isOwnedBy(killer.getUuid())
                            && Math.abs(first.getY() - NooseRules.entityY(round.abs(1, CEILING_Y, 1).getY())) < 1.0E-6
                            && first.matchId() != null && first.matchId().equals(SeekerTargeting.currentMatchId(test.getWorld())),
                    "the noose hangs under the block, owned by the placer and bound to the match");
            check(killer.getMainHandStack().getCount() == 15, "one noose is consumed");

            check(round.place(killer, 4, 1, Direction.NORTH) == ActionResult.FAIL, "a side face is refused");
            check(round.place(killer, 4, 4, Direction.DOWN) == ActionResult.FAIL, "one block of clearance is refused");
            BlockPos low = round.abs(4, CEILING_Y, 4);
            check(NoosePlacement.NO_ROOM_KEY.equals(NoosePlacement.hangSpotProblem(test.getWorld(), low,
                    NoosePlacement.hangPosition(round.face(4, 4, 0.0D)))), "and the refusal names the missing room");
            check(round.place(killer, 2, 1, Direction.DOWN) == ActionResult.FAIL, "a spot 1 block from a noose is refused");
            check(round.nooseAt(4, 1) == null && round.nooseAt(4, 4) == null && round.nooseAt(2, 1) == null,
                    "refused spots hang nothing");
            check(round.place(killer, 1, 4, Direction.DOWN) == ActionResult.CONSUME, "the second noose is accepted");
            check(NoosePlacement.activeCount(test.getWorld().getServer(), killer.getUuid()) == 2, "two nooses hang");
            check(round.place(killer, 6, 6, Direction.DOWN) == ActionResult.FAIL, "a third noose of one placer is refused");
            check(killer.getMainHandStack().getCount() == 14 && round.nooseAt(6, 6) == null,
                    "refusals cost nothing");

            round.game.setGameStatus(GameWorldComponent.GameStatus.STOPPING);
            ActionResult stopping = round.place(second, 6, 6, Direction.DOWN);
            round.game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            check(stopping == ActionResult.FAIL && round.nooseAt(6, 6) == null, "a stopping round refuses placement");
            check(round.place(second, 6, 6, Direction.DOWN) == ActionResult.CONSUME,
                    "the capped spot was valid: another placer hangs one there");
            test.getWorld().setBlockState(round.abs(4, 3, 4), Blocks.AIR.getDefaultState());
            check(round.place(second, 4, 4, Direction.DOWN) == ActionResult.CONSUME,
                    "with the clearance restored the spot is accepted");
        });
        round.finish(5, () -> check(round.nooseAt(1, 1) != null && round.nooseAt(6, 6) != null,
                "placed nooses survive their self-check"));
    }

    /**
     * Train ceilings (owner fixes 2026-12-04 and 2026-12-05: on a real map every ceiling was refused, then Wathe's
     * ceilings still were under the lantern rule): a right-click hangs a noose under a stone ceiling with only two
     * blocks of air below, under a fence and under a top slab's underside (off the block's bottom; tied at the struck
     * point, like the static rope), all three stay up past the support upkeep, and a civilian walking into the
     * two-block room is caught and held where the room allows, never pushed into the floor. Only an invisible map wall
     * (a barrier) names {@code no_support}.
     * 列车天花板（所有者修正 2026-12-04 与 2026-12-05：正式地图上每处天花板都被拒绝，之后在灯笼规则下 Wathe 的天花板仍被拒绝）：右键
     * 可以把套绳挂在下方只有两格空气的石头天花板下、栅栏下以及上半砖的底面（不在方块底边上；与包芯静力绳一样系在撞击点上）；三者在
     * 支撑检查之后仍然挂着；走进两格高空间的平民会被套住，并在空间允许的高度被吊住，绝不会被压进地面。只有地图隐形墙（屏障）给出
     * {@code no_support}。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "noose_train_ceilings", tickLimit = 80)
    public void trainCeilingsHoldANoose(TestContext test) {
        Round round = new Round(test);
        Holder<ServerPlayerEntity> killer = new Holder<>();
        Holder<ServerPlayerEntity> victim = new Holder<>();
        Holder<NooseEntity> underSlab = new Holder<>();
        round.guard(() -> {
            killer.value = round.add(WatheRoles.KILLER, 7.5, 7.5);
            ServerPlayerEntity second = round.add(WatheRoles.KILLER, 0.5, 7.5);
            victim.value = round.add(WatheRoles.CIVILIAN, 6.5, 6.5);
            round.startMatch();
            round.arm(killer.value);
            round.arm(second);
            // A two-block room under (1, 1): a raised floor block. / (1, 1) 下方两格高的空间：垫高一格的地面。
            test.getWorld().setBlockState(round.abs(1, 2, 1), Blocks.STONE.getDefaultState());
            test.getWorld().setBlockState(round.abs(4, CEILING_Y, 1), Blocks.OAK_FENCE.getDefaultState());
            check(round.place(killer.value, 1, 1, Direction.DOWN) == ActionResult.CONSUME,
                    "a stone ceiling two blocks above the floor takes the noose");
            check(round.place(killer.value, 4, 1, Direction.DOWN) == ActionResult.CONSUME, "a fence takes the noose");
            check(round.nooseAt(1, 1) != null && round.nooseAt(4, 1) != null, "both hang");

            BlockPos slab = round.abs(6, CEILING_Y, 3);
            test.getWorld().setBlockState(slab, Blocks.SMOOTH_STONE_SLAB.getDefaultState()
                    .with(SlabBlock.TYPE, SlabType.TOP));
            check(round.place(second, 6, 3, Direction.DOWN, 0.5D) == ActionResult.CONSUME,
                    "a top slab's underside takes the noose");
            List<NooseEntity> slabNooses = round.nooses().stream()
                    .filter(noose -> noose.isOwnedBy(second.getUuid())).toList();
            check(slabNooses.size() == 1 && round.hangsUnder(slabNooses.getFirst(), slab, 0.5D),
                    "tied where the ray struck the slab, half a block above the block's bottom");
            underSlab.value = slabNooses.getFirst();

            BlockPos barrier = round.abs(3, CEILING_Y, 6);
            test.getWorld().setBlockState(barrier, Blocks.BARRIER.getDefaultState());
            check(NoosePlacement.NO_SUPPORT_KEY.equals(NoosePlacement.hangSpotProblem(test.getWorld(), barrier,
                    NoosePlacement.hangPosition(round.face(3, 6, 0.0D)))),
                    "an invisible map wall names the missing support");

            BlockPos floor = round.abs(1, 2, 1);
            victim.value.refreshPositionAndAngles(floor.getX() + 0.5D, floor.getY() + 1.0D, floor.getZ() + 0.5D,
                    0.0F, 0.0F);
        });
        round.finish(30, () -> {
            NooseEntity low = round.nooseAt(1, 1);
            check(low != null && !low.isRemoved() && round.nooseAt(4, 1) != null && !round.nooseAt(4, 1).isRemoved()
                    && !underSlab.value.isRemoved(), "all three nooses survive the support upkeep");
            ServerPlayerEntity caught = victim.value;
            check(caught.getVehicle() == low && NooseService.isHanged(caught), "the civilian in the low room is caught");
            double standing = round.abs(1, 3, 1).getY();
            double expected = NooseRules.hangFeetY(standing, low.ropeTopY());
            check(expected >= standing && Math.abs(caught.getY() - expected) < 1.0E-3,
                    "held at " + expected + " (at " + caught.getY() + "), never below the floor at " + standing);
            check(caught.getBoundingBox().maxY <= low.ropeTopY() + 1.0E-6, "the head stays under the ceiling");
        });
    }

    /**
     * Catch: a civilian under a noose is caught, rides it lifted to {@link NooseRules#hangFeetY}, is held, stunned and
     * hanged. A killer and the Undercover in a column, the placer in its own column, a civilian beside a column and a
     * civilian whom the knot cannot see stay free; moving the last two in (or the obstacle away) catches them.
     * 套住：站在套绳下的平民被套住，骑乘套绳并被提到 {@link NooseRules#hangFeetY}，处于定身、眩晕与被吊状态。站在触发柱内的杀手与
     * 卧底、站在自己套绳下的放置者、站在柱旁的平民以及绳结看不见的平民都不会被套住；把后两者移入柱内（或移走障碍）后才会被套住。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "noose_catch", tickLimit = 100)
    public void catchSparesKillersTheUndercoverThePlacerAndTheUnseen(TestContext test) {
        Round round = new Round(test);
        Holder<ServerPlayerEntity> victim = new Holder<>();
        Holder<ServerPlayerEntity> beside = new Holder<>();
        Holder<ServerPlayerEntity> hidden = new Holder<>();
        Holder<List<ServerPlayerEntity>> spared = new Holder<>();
        round.guard(() -> {
            ServerPlayerEntity killer = round.add(WatheRoles.KILLER, 7.5, 0.5);
            victim.value = round.add(WatheRoles.CIVILIAN, 1.5, 1.5);
            ServerPlayerEntity otherKiller = round.add(WatheRoles.KILLER, 1.5, 4.5);
            ServerPlayerEntity undercover = round.add(WatheRoles.getRole(UNDERCOVER), 1.6, 4.4);
            ServerPlayerEntity civilianPlacer = round.add(WatheRoles.CIVILIAN, 4.5, 1.5);
            beside.value = round.add(WatheRoles.CIVILIAN, 5.4, 4.5);
            hidden.value = round.add(WatheRoles.CIVILIAN, 6.5, 6.5);
            spared.value = List.of(otherKiller, undercover, civilianPlacer);
            check(WatheRoles.getRole(UNDERCOVER) != null, "the Undercover role is registered");
            // The Undercover is spared as such, not through a killer faction. / 卧底因其身份而豁免，而不是因为杀手阵营。
            check(!NooseRules.isSpared(SparkFactionApi.resolveEffectiveFaction(undercover, round.game), false),
                    "the Undercover's own faction would not spare it");
            round.startMatch();
            test.getWorld().setBlockState(round.abs(6, 3, 6), Blocks.STONE.getDefaultState());
            round.noose(killer, 1, 1);
            round.noose(killer, 1, 4);
            round.noose(civilianPlacer, 4, 1);
            round.noose(killer, 4, 4);
            round.noose(killer, 6, 6);
        });
        round.at(20, () -> {
            ServerPlayerEntity caught = victim.value;
            NooseEntity noose = round.nooseAt(1, 1);
            check(noose != null && caught.getVehicle() == noose && noose.victim() == caught && noose.isOccupied(),
                    "the civilian rides the noose");
            check(NooseHold.isHeld(caught) && ControlExpertStun.isStunned(caught) && NooseService.isHanged(caught),
                    "the victim is held, stunned and hanged");
            double expected = NooseRules.hangFeetY(round.feetY(), noose.ropeTopY());
            check(expected > round.feetY() && Math.abs(caught.getY() - expected) < 1.0E-3,
                    "the victim is lifted to " + expected + " (at " + caught.getY() + ")");
            for (ServerPlayerEntity free : spared.value) {
                check(!free.hasVehicle() && !NooseService.isHanged(free), free.getGameProfile().getName() + " stays free");
            }
            check(!round.nooseAt(1, 4).isOccupied(), "a killer and the Undercover leave the noose empty");
            check(!round.nooseAt(4, 1).isOccupied(), "the placer walks under its own noose");
            check(!beside.value.hasVehicle() && !round.nooseAt(4, 4).isOccupied(), "a civilian beside the column stays free");
            check(!hidden.value.hasVehicle() && !round.nooseAt(6, 6).isOccupied(), "a civilian the knot cannot see stays free");
            // Positive controls: only the column and the sight line kept them free. / 对照：只有触发柱与视线让他们保持自由。
            beside.value.refreshPositionAndAngles(round.abs(0, 0, 0).getX() + 4.5, round.feetY(),
                    round.abs(0, 0, 0).getZ() + 4.5, 0.0F, 0.0F);
            test.getWorld().setBlockState(round.abs(6, 3, 6), Blocks.AIR.getDefaultState());
        });
        round.finish(40, () -> {
            check(beside.value.getVehicle() == round.nooseAt(4, 4), "the civilian moved into the column is caught");
            check(hidden.value.getVehicle() == round.nooseAt(6, 6), "with the obstacle gone the civilian is caught");
            check(victim.value.getVehicle() == round.nooseAt(1, 1), "a noose catches once and keeps its victim");
        });
    }

    /**
     * Strangle with the health mode on: the head takes 3 every second from 5 s (10 hits, 30 in all), then at 15 s the
     * victim dies of {@code sparkdlc:strangled} credited to the placer and its corpse is left hanging in the noose
     * (owner 2026-12-05), which no longer counts toward the cap; one hit breaks that noose and the corpse falls.
     * 开启血量模式的勒杀：从 5 秒起头部每秒受到 3 点伤害（共 10 次、30 点），15 秒时受害者以 {@code sparkdlc:strangled} 死亡并记在
     * 放置者名下，其尸体留在套绳上吊着（所有者 2026-12-05），该套绳不再计入上限；一次攻击即可打坏它，尸体随之掉落。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "noose_strangle_health", tickLimit = 400)
    public void strangleKillsAfterFifteenSecondsAndHurtsTheHeadInHealthMode(TestContext test) {
        strangle(test, true);
    }

    /**
     * Strangle with the health mode off: the same death, the head untouched.
     * 关闭血量模式的勒杀：同样的死亡，头部不受伤害。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "noose_strangle_plain", tickLimit = 400)
    public void strangleKillsAfterFifteenSecondsWithoutHealthMode(TestContext test) {
        strangle(test, false);
    }

    private static void strangle(TestContext test, boolean healthMode) {
        listenToKills();
        Round round = new Round(test);
        Holder<ServerPlayerEntity> killer = new Holder<>();
        Holder<ServerPlayerEntity> victim = new Holder<>();
        Holder<ServerPlayerEntity> witness = new Holder<>();
        Holder<NooseEntity> noose = new Holder<>();
        int[] lastHead = {-1};
        int[] hits = {0};
        round.guard(() -> {
            killer.value = round.add(WatheRoles.KILLER, 7.5, 0.5);
            victim.value = round.add(WatheRoles.CIVILIAN, 1.5, 1.5);
            witness.value = round.add(WatheRoles.CIVILIAN, 4.5, 6.5);
            round.startMatch();
            round.healthMode(healthMode);
            BodyHealthComponent.KEY.get(victim.value).restoreAll();
            KILLS.remove(victim.value.getUuid());
            noose.value = round.noose(killer.value, 1, 1);
        });
        test.runAtEveryTick(() -> {
            if (victim.value == null || round.game.isPlayerDead(victim.value.getUuid())) {
                return;
            }
            int head = BodyHealthComponent.KEY.get(victim.value).health(BodyPart.HEAD);
            if (lastHead[0] >= 0 && head < lastHead[0]) {
                hits[0]++;
            }
            lastHead[0] = head;
        });
        round.at(90, () -> check(noose.value.isOccupied() && lastHead[0] == BodyPart.HEAD.maxHealth(),
                "no head damage before 5 s (head " + lastHead[0] + ")"));
        round.at(150, () -> {
            int expected = healthMode ? BodyPart.HEAD.maxHealth() - 3 * NooseRules.HEALTH_DAMAGE_POINTS
                    : BodyPart.HEAD.maxHealth();
            check(lastHead[0] == expected, "head at 7.5 s: " + lastHead[0] + ", expected " + expected);
            check(!round.game.isPlayerDead(victim.value.getUuid()) && NooseService.isHanged(victim.value),
                    "the victim still hangs at 7.5 s");
        });
        round.finish(330, () -> {
            ServerPlayerEntity dead = victim.value;
            check(round.game.isPlayerDead(dead.getUuid()), "the victim is dead after 15 s");
            Kill kill = KILLS.get(dead.getUuid());
            check(kill != null && SparkDlcDeathReasons.STRANGLED.equals(kill.reason())
                    && killer.value.getUuid().equals(kill.killer()), "strangled, credited to the placer: " + kill);
            check(!dead.hasVehicle() && !NooseService.isHanged(dead), "the dead player is let down");
            NooseEntity spent = noose.value;
            PlayerBodyEntity corpse = spent.corpse();
            check(!spent.isRemoved() && corpse != null && dead.getUuid().equals(corpse.getPlayerUuid())
                    && corpse.getVehicle() == spent && !corpse.isRemoved(), "the corpse hangs in the noose");
            check(Math.abs(corpse.getY() - spent.victimFeetY(1.0F)) < 1.0E-3
                            && Math.abs(corpse.getX() - spent.getX()) < 1.0E-6
                            && Math.abs(corpse.getZ() - spent.getZ()) < 1.0E-6,
                    "where the victim hung: " + corpse.getPos());
            check(NoosePlacement.activeCount(test.getWorld().getServer(), killer.value.getUuid()) == 0,
                    "a noose holding a corpse is spent");
            check(spent.canHit(), "a corpse noose can be hit");
            round.moveTo(witness.value, 2.5, 1.5);
            check(SeekerDeviceHits.onMelee(witness.value, spent) == ActionResult.SUCCESS && spent.isRemoved(),
                    "one hit breaks it");
            check(!corpse.hasVehicle() && !corpse.isRemoved(), "the corpse falls and stays");
            int lost = BodyPart.HEAD.maxHealth() - lastHead[0];
            if (healthMode) {
                check(lost == NooseRules.HEALTH_DAMAGE_POINTS * 10 && hits[0] == 10,
                        "the head lost " + lost + " in " + hits[0] + " hits");
            } else {
                check(lost == 0 && hits[0] == 0, "the head is untouched without health mode: lost " + lost);
            }
        });
    }

    /**
     * Rescue: a rescuer holding right-click (a press every 4 ticks) for 7 s frees the victim alive and the noose is
     * gone, while the strangle clock stands still. A second rescuer, pressing on the occupied knot, stops halfway: the
     * progress is lost after the press timeout and the clock runs again.
     * 解救：解救者持续右键（每 4 刻一次按压）7 秒后受害者被活着放下、套绳消失，期间勒杀计时停止。第二名解救者对吊着人的绳结按压，
     * 中途停手：按压超时后进度清零，计时恢复。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "noose_rescue", tickLimit = 220)
    public void holdingUseFreesTheVictimAndLettingGoResets(TestContext test) {
        Round round = new Round(test);
        Holder<ServerPlayerEntity> victim = new Holder<>();
        Holder<ServerPlayerEntity> rescuer = new Holder<>();
        Holder<ServerPlayerEntity> secondVictim = new Holder<>();
        Holder<ServerPlayerEntity> quitter = new Holder<>();
        Holder<NooseEntity> noose = new Holder<>();
        Holder<NooseEntity> secondNoose = new Holder<>();
        int[] clock = new int[4];
        round.guard(() -> {
            ServerPlayerEntity killer = round.add(WatheRoles.KILLER, 7.5, 0.5);
            victim.value = round.add(WatheRoles.CIVILIAN, 1.5, 1.5);
            rescuer.value = round.add(WatheRoles.CIVILIAN, 2.5, 1.5);
            secondVictim.value = round.add(WatheRoles.CIVILIAN, 4.5, 4.5);
            quitter.value = round.add(WatheRoles.CIVILIAN, 5.5, 4.5);
            round.startMatch();
            noose.value = round.noose(killer, 1, 1);
            secondNoose.value = round.noose(killer, 4, 4);
        });
        round.at(15, () -> {
            check(noose.value.isOccupied() && secondNoose.value.isOccupied(), "both victims are caught");
            clock[0] = noose.value.hangTicks();
            clock[1] = secondNoose.value.hangTicks();
        });
        for (int tick = 16; tick <= 152; tick += 4) {
            round.at(tick, () -> check(press(rescuer.value, victim.value) == ActionResult.SUCCESS,
                    "a press on a hanged victim is taken"));
        }
        for (int tick = 16; tick <= 76; tick += 4) {
            round.at(tick, () -> check(press(quitter.value, secondNoose.value) == ActionResult.SUCCESS,
                    "a press on the occupied knot is taken"));
        }
        round.at(60, () -> {
            check(noose.value.rescuerId() == rescuer.value.getId() && noose.value.rescueTicks() > 30,
                    "the rescue channel runs: " + noose.value.rescueTicks());
            check(noose.value.hangTicks() <= clock[0] + 1, "the strangle clock stands still during the rescue: "
                    + clock[0] + " -> " + noose.value.hangTicks());
        });
        round.at(80, () -> {
            check(secondNoose.value.rescueTicks() > 50 && secondNoose.value.hangTicks() <= clock[1] + 1,
                    "the second channel ran and held the clock");
            clock[2] = secondNoose.value.hangTicks();
        });
        round.at(100, () -> {
            check(secondNoose.value.rescuerId() == -1 && secondNoose.value.rescueTicks() == 0,
                    "letting go for more than the press timeout ends the channel and its progress");
            check(secondNoose.value.isOccupied() && secondVictim.value.getVehicle() == secondNoose.value,
                    "the abandoned victim still hangs");
            check(secondNoose.value.hangTicks() > clock[2], "the clock runs again");
            clock[3] = secondNoose.value.hangTicks();
        });
        round.at(120, () -> check(secondNoose.value.hangTicks() == clock[3] + 20,
                "without a rescue the clock runs one tick per tick: " + clock[3] + " -> " + secondNoose.value.hangTicks()));
        round.at(150, () -> check(noose.value.isOccupied() && victim.value.getVehicle() == noose.value
                        && noose.value.hangTicks() <= clock[0] + 1, "the victim still hangs before 7 s of rescue"));
        round.finish(170, () -> {
            ServerPlayerEntity freed = victim.value;
            check(noose.value.isRemoved(), "the noose is gone after the rescue");
            check(!round.game.isPlayerDead(freed.getUuid()) && !freed.hasVehicle() && !NooseService.isHanged(freed)
                    && !ControlExpertStun.isStunned(freed), "the victim is free and alive");
            check(Math.abs(freed.getY() - round.feetY()) < 1.0E-3, "the victim lands where it was caught: " + freed.getY());
            check(press(rescuer.value, freed) == ActionResult.PASS, "a free player is no rescue target");
        });
    }

    /**
     * Break: one melee hit of another player breaks an empty noose; the placer cannot break its own; an occupied noose
     * cannot be hit, and the break sink refuses it too, so the victim keeps hanging.
     * 破坏：其他玩家的一次近战命中即可打坏空套绳；放置者打不坏自己的套绳；吊着人的套绳不可被命中，损坏收口也拒绝它，受害者继续被吊着。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "noose_break", tickLimit = 60)
    public void anEmptyNooseBreaksFromOneHitButAnOccupiedOneCannotBeHit(TestContext test) {
        Round round = new Round(test);
        Holder<ServerPlayerEntity> killer = new Holder<>();
        Holder<ServerPlayerEntity> attacker = new Holder<>();
        Holder<ServerPlayerEntity> secondAttacker = new Holder<>();
        Holder<ServerPlayerEntity> victim = new Holder<>();
        round.guard(() -> {
            killer.value = round.add(WatheRoles.KILLER, 5.5, 1.5);
            attacker.value = round.add(WatheRoles.CIVILIAN, 2.5, 1.5);
            secondAttacker.value = round.add(WatheRoles.CIVILIAN, 5.5, 4.5);
            victim.value = round.add(WatheRoles.CIVILIAN, 4.5, 4.5);
            round.startMatch();
            round.noose(killer.value, 1, 1);
            round.noose(killer.value, 4, 1);
            round.noose(killer.value, 4, 4);
        });
        round.finish(15, () -> {
            NooseEntity empty = round.nooseAt(1, 1);
            NooseEntity own = round.nooseAt(4, 1);
            NooseEntity occupied = round.nooseAt(4, 4);
            check(empty != null && own != null && occupied != null && occupied.isOccupied(), "the scene is set");
            check(SeekerDeviceHits.onMelee(attacker.value, empty) == ActionResult.SUCCESS && empty.isRemoved(),
                    "one hit breaks an empty noose");
            check(SeekerDeviceHits.onMelee(killer.value, own) == ActionResult.FAIL && !own.isRemoved(),
                    "the placer cannot break its own noose");
            check(!occupied.canHit(), "an occupied knot is not hittable");
            check(SeekerDeviceHits.onMelee(secondAttacker.value, occupied) == ActionResult.FAIL && !occupied.isRemoved(),
                    "a hit on an occupied noose is refused");
            SeekerDeviceService.breakDevice(occupied, SeekerBreakSource.MELEE, secondAttacker.value);
            check(!occupied.isRemoved() && victim.value.getVehicle() == occupied && NooseService.isHanged(victim.value),
                    "the break sink leaves an occupied noose and its victim be");
        });
    }

    /**
     * Lifecycle, deaths: a hanged victim killed by something else takes its noose with it; the placer's death takes
     * down every noose it placed and lets their victim down alive.
     * 生命周期（死亡）：被吊者因其他原因死亡时其套绳随之消失；放置者死亡时其所有套绳都被撤下，受害者被活着放下。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "noose_lifecycle_deaths", tickLimit = 60)
    public void deathsOfTheVictimOrThePlacerEndTheNoose(TestContext test) {
        Round round = new Round(test);
        Holder<ServerPlayerEntity> killer = new Holder<>();
        Holder<ServerPlayerEntity> placer = new Holder<>();
        Holder<ServerPlayerEntity> first = new Holder<>();
        Holder<ServerPlayerEntity> second = new Holder<>();
        round.guard(() -> {
            killer.value = round.add(WatheRoles.KILLER, 7.5, 0.5);
            placer.value = round.add(WatheRoles.KILLER, 7.5, 7.5);
            first.value = round.add(WatheRoles.CIVILIAN, 1.5, 1.5);
            second.value = round.add(WatheRoles.CIVILIAN, 4.5, 1.5);
            round.add(WatheRoles.CIVILIAN, 0.5, 7.5);
            round.startMatch();
            round.noose(killer.value, 1, 1);
            round.noose(placer.value, 4, 1);
            round.noose(placer.value, 4, 4);
        });
        round.finish(15, () -> {
            NooseEntity firstNoose = round.nooseAt(1, 1);
            NooseEntity placerNoose = round.nooseAt(4, 1);
            NooseEntity spare = round.nooseAt(4, 4);
            check(firstNoose.isOccupied() && placerNoose.isOccupied() && !spare.isOccupied(), "both victims hang");
            GameFunctions.killPlayer(first.value, true, killer.value, GameConstants.DeathReasons.KNIFE);
            check(round.game.isPlayerDead(first.value.getUuid()), "the first victim dies of a knife");
            check(firstNoose.isRemoved() && !first.value.hasVehicle() && !NooseService.isHanged(first.value),
                    "its noose is gone");
            GameFunctions.killPlayer(placer.value, true, null, GameConstants.DeathReasons.GUN);
            check(round.game.isPlayerDead(placer.value.getUuid()), "the placer dies");
            check(placerNoose.isRemoved() && spare.isRemoved(), "every noose of the dead placer is gone");
            check(!round.game.isPlayerDead(second.value.getUuid()) && !second.value.hasVehicle()
                    && !NooseService.isHanged(second.value), "its victim is let down alive");
        });
    }

    /**
     * Lifecycle, round edges and support: a noose whose block is gone lets its victim down alive within its support
     * check; {@code ResetPlayer} on a hanged victim ends its noose; the round's finish sweeps every noose and forgets
     * every hanged player.
     * 生命周期（回合边界与支撑）：所挂方块消失的套绳在支撑检查内把受害者活着放下；对被吊者触发 {@code ResetPlayer} 会结束其套绳；
     * 回合结束清扫所有套绳并遗忘所有被吊者。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "noose_lifecycle_reset", tickLimit = 60)
    public void resetAndFinishClearEveryNoose(TestContext test) {
        Round round = new Round(test);
        Holder<ServerPlayerEntity> first = new Holder<>();
        Holder<ServerPlayerEntity> second = new Holder<>();
        Holder<ServerPlayerEntity> unsupported = new Holder<>();
        Holder<NooseEntity> falling = new Holder<>();
        round.guard(() -> {
            ServerPlayerEntity killer = round.add(WatheRoles.KILLER, 7.5, 0.5);
            first.value = round.add(WatheRoles.CIVILIAN, 1.5, 1.5);
            second.value = round.add(WatheRoles.CIVILIAN, 4.5, 4.5);
            unsupported.value = round.add(WatheRoles.CIVILIAN, 6.5, 2.5);
            round.add(WatheRoles.CIVILIAN, 0.5, 7.5);
            round.startMatch();
            round.noose(killer, 1, 1);
            round.noose(killer, 4, 4);
            falling.value = round.noose(killer, 6, 2);
        });
        round.at(15, () -> {
            check(falling.value.isOccupied(), "the third victim hangs");
            test.getWorld().setBlockState(round.abs(6, CEILING_Y, 2), Blocks.AIR.getDefaultState());
        });
        round.finish(30, () -> {
            check(falling.value.isRemoved() && !unsupported.value.hasVehicle()
                    && !NooseService.isHanged(unsupported.value)
                    && !round.game.isPlayerDead(unsupported.value.getUuid()),
                    "a noose without its block lets its victim down alive");
            NooseEntity firstNoose = round.nooseAt(1, 1);
            NooseEntity secondNoose = round.nooseAt(4, 4);
            check(firstNoose.isOccupied() && secondNoose.isOccupied(), "both victims hang");
            ResetPlayer.EVENT.invoker().onReset(first.value);
            check(firstNoose.isRemoved() && !first.value.hasVehicle() && !NooseService.isHanged(first.value),
                    "a reset victim is let down and its noose is gone");
            check(!secondNoose.isRemoved() && NooseService.isHanged(second.value), "another victim is untouched");
            GameEvents.ON_FINISH_FINALIZE.invoker().onFinishFinalize(test.getWorld(), round.game);
            check(secondNoose.isRemoved() && !second.value.hasVehicle() && !NooseService.isHanged(second.value),
                    "the round's finish sweeps every noose");
        });
    }

    // ---- Throw (owner 2026-12-04) / 投掷 ----

    /**
     * A throw straight up under the stone ceiling, through vanilla's item interaction: one noose consumed, the item
     * cooling down, the projectile in flight; a few ticks later a noose hangs under the struck block, tied at the point
     * it struck (anywhere under the block, the throw diverges a little), owned by the thrower, bound to the match.
     * 经由原版物品交互在石头天花板下垂直向上投掷：消耗一个套绳、物品进入冷却、投掷物在飞行中；几刻后被撞方块下方挂上套绳，系在撞击点上
     * （投掷略有偏差，可在该方块底面任意处），归属投掷者、绑定当前对局。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "noose_throw_hang", tickLimit = 60)
    public void throwUpHangsUnderTheCeiling(TestContext test) {
        Round round = new Round(test);
        Holder<ServerPlayerEntity> thrower = new Holder<>();
        round.guard(() -> {
            thrower.value = round.add(WatheRoles.KILLER, 1.5, 1.5);
            round.add(WatheRoles.CIVILIAN, 0.5, 7.5);
            round.startMatch();
            round.arm(thrower.value);
            check(round.toss(thrower.value, 0.0F, -90.0F) == ActionResult.CONSUME, "a throw at nothing is accepted");
            check(thrower.value.getMainHandStack().getCount() == 15, "one noose is consumed");
            check(thrower.value.getItemCooldownManager().isCoolingDown(SparkDlcItems.noose()), "the item cools down");
            check(NooseThrow.inFlightCount(test.getWorld().getServer(), thrower.value.getUuid()) == 1,
                    "the noose is in flight");
            check(round.toss(thrower.value, 0.0F, -90.0F) == ActionResult.PASS
                            && thrower.value.getMainHandStack().getCount() == 15,
                    "a second throw during the cooldown does nothing");
        });
        round.finish(15, () -> {
            NooseEntity noose = round.nooseAt(1, 1);
            check(noose != null && noose.isOwnedBy(thrower.value.getUuid())
                            && round.hangsUnder(noose, round.abs(1, CEILING_Y, 1), 0.0D)
                            && noose.matchId() != null
                            && noose.matchId().equals(SeekerTargeting.currentMatchId(test.getWorld())),
                    "the thrown noose hangs under the struck block, owned by the thrower and bound to the match");
            check(round.projectiles().isEmpty(), "the projectile is gone");
            check(round.droppedNear(1.5, 1.5).isEmpty(), "nothing drops");
        });
    }

    /**
     * A throw that strikes a wall, and one that strikes the floor, drop one noose item each just outside the struck
     * face and hang nothing.
     * 撞到墙与撞到地面的投掷各在被撞面外侧掉落一个套绳物品，不会挂上任何套绳。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "noose_throw_drop", tickLimit = 60)
    public void throwIntoAWallOrTheFloorDropsTheNoose(TestContext test) {
        Round round = new Round(test);
        Holder<ServerPlayerEntity> thrower = new Holder<>();
        round.guard(() -> {
            thrower.value = round.add(WatheRoles.KILLER, 1.5, 1.5);
            round.add(WatheRoles.CIVILIAN, 0.5, 7.5);
            round.startMatch();
            round.arm(thrower.value);
            for (int y = FEET_Y; y < CEILING_Y; y++) {
                test.getWorld().setBlockState(round.abs(5, y, 1), Blocks.STONE.getDefaultState());
            }
            test.getWorld().setBlockState(round.abs(1, 0, 4), Blocks.STONE.getDefaultState());
            // East, level, at the wall. / 向东水平扔向墙。
            check(round.toss(thrower.value, -90.0F, 0.0F) == ActionResult.CONSUME, "the wall throw leaves the hand");
            thrower.value.getItemCooldownManager().remove(SparkDlcItems.noose());
            round.moveTo(thrower.value, 1.5, 4.5);
            // Straight down at the floor. / 垂直向下扔向地面。
            check(round.toss(thrower.value, 0.0F, 90.0F) == ActionResult.CONSUME, "the floor throw leaves the hand");
            check(thrower.value.getMainHandStack().getCount() == 14, "two nooses are consumed");
        });
        round.finish(20, () -> {
            check(round.nooses().isEmpty(), "neither throw hangs a noose");
            check(round.projectiles().isEmpty(), "both projectiles are gone");
            List<ItemEntity> wall = round.droppedNear(5.0 - NooseRules.DROP_FACE_OFFSET, 1.5);
            check(wall.size() == 1 && wall.getFirst().getStack().getCount() == 1,
                    "the wall throw drops one noose against the wall");
            List<ItemEntity> floor = round.droppedNear(1.5, 4.5);
            check(floor.size() == 1 && floor.getFirst().getStack().getCount() == 1
                            && Math.abs(floor.getFirst().getY() - round.feetY()) < 0.3,
                    "the floor throw drops one noose on the floor");
        });
    }

    /**
     * A throw that strikes the underside of a block with less than a standing player's room under it drops the noose;
     * with the block in the way gone the same throw hangs there, so the clearance alone refused it.
     * 撞到下方容不下一名站立玩家的方块底面的投掷会掉落；移走挡路的方块后同样的投掷就能挂上，证明只因净空不足而被拒绝。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "noose_throw_clearance", tickLimit = 80)
    public void throwWithoutClearanceDropsTheNoose(TestContext test) {
        Round round = new Round(test);
        Holder<ServerPlayerEntity> thrower = new Holder<>();
        round.guard(() -> {
            thrower.value = round.add(WatheRoles.KILLER, 3.5, 3.5);
            round.add(WatheRoles.CIVILIAN, 0.5, 7.5);
            round.startMatch();
            round.arm(thrower.value);
            test.getWorld().setBlockState(round.abs(3, 3, 3), Blocks.STONE.getDefaultState());
            // Under the throw's path (it leaves at eye height), inside the 1.8 under the low block.
            // 位于投掷路径下方（投掷物从眼睛高度出发），在低矮方块下方 1.8 格之内。
            test.getWorld().setBlockState(round.abs(3, 1, 3), Blocks.STONE.getDefaultState());
            check(round.toss(thrower.value, 0.0F, -90.0F) == ActionResult.CONSUME, "the throw leaves the hand");
        });
        round.at(15, () -> {
            check(round.nooses().isEmpty() && round.projectiles().isEmpty(), "a spot without clearance hangs nothing");
            check(round.droppedNear(3.5, 3.5).size() == 1, "the noose drops instead");
            round.droppedNear(3.5, 3.5).forEach(Entity::discard);
            test.getWorld().setBlockState(round.abs(3, 1, 3), Blocks.AIR.getDefaultState());
            thrower.value.getItemCooldownManager().remove(SparkDlcItems.noose());
            check(round.toss(thrower.value, 0.0F, -90.0F) == ActionResult.CONSUME, "the second throw leaves the hand");
        });
        round.finish(30, () -> {
            List<NooseEntity> hung = round.nooses();
            check(hung.size() == 1 && hung.getFirst().isOwnedBy(thrower.value.getUuid())
                            && round.hangsUnder(hung.getFirst(), round.abs(3, 3, 3), 0.0D),
                    "with the clearance restored the same throw hangs under the low block");
            check(round.droppedNear(3.5, 3.5).isEmpty(), "and drops nothing");
        });
    }

    /**
     * The cap counts throws in flight: with one noose hanging and one flying a third is refused at the throw (after the
     * cooldown) and costs nothing. A throw whose thrower reached the cap while it flew drops on landing.
     * 上限计入飞行中的投掷：一个挂着、一个在飞时，第三次投掷（冷却结束后）被拒绝且没有代价。飞行途中投掷者已达上限的投掷，落地时掉落。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "noose_throw_cap", tickLimit = 60)
    public void throwCapCountsNoosesInFlight(TestContext test) {
        Round round = new Round(test);
        Holder<ServerPlayerEntity> thrower = new Holder<>();
        Holder<ServerPlayerEntity> late = new Holder<>();
        round.guard(() -> {
            thrower.value = round.add(WatheRoles.KILLER, 1.5, 1.5);
            late.value = round.add(WatheRoles.KILLER, 4.5, 1.5);
            round.add(WatheRoles.CIVILIAN, 0.5, 7.5);
            round.startMatch();
            round.arm(thrower.value);
            round.arm(late.value);
            round.noose(thrower.value, 6, 6);
            check(round.toss(thrower.value, 0.0F, -90.0F) == ActionResult.CONSUME, "one hanging, one more may fly");
            thrower.value.getItemCooldownManager().remove(SparkDlcItems.noose());
            check(round.toss(thrower.value, 0.0F, -90.0F) == ActionResult.FAIL,
                    "one hanging and one flying: a third is refused");
            check(thrower.value.getMainHandStack().getCount() == 15
                            && NooseThrow.inFlightCount(test.getWorld().getServer(), thrower.value.getUuid()) == 1,
                    "the refusal costs nothing and throws nothing");

            check(round.toss(late.value, 0.0F, -90.0F) == ActionResult.CONSUME, "the second thrower throws");
            // Reaches the cap while its throw is in the air. / 投掷在空中时达到上限。
            round.noose(late.value, 6, 1);
            round.noose(late.value, 6, 3);
        });
        round.finish(15, () -> {
            NooseEntity thrown = round.nooseAt(1, 1);
            check(thrown != null && thrown.isOwnedBy(thrower.value.getUuid()), "the flying noose hung");
            check(NoosePlacement.activeCount(test.getWorld().getServer(), thrower.value.getUuid()) == 2,
                    "the thrower has its two nooses");
            check(round.nooseAt(4, 1) == null && round.droppedNear(4.5, 1.5).size() == 1,
                    "a throw landing over the cap drops its noose");
            check(NoosePlacement.activeCount(test.getWorld().getServer(), late.value.getUuid()) == 2,
                    "the late thrower keeps exactly two");
            check(round.projectiles().isEmpty(), "nothing is left in flight");
        });
    }

    /**
     * A thrown noose flies through a player standing in its path and drops at the wall behind it.
     * 投掷的套绳会穿过挡在路径上的玩家，落在其身后的墙边。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "noose_throw_pass", tickLimit = 60)
    public void thrownNoosePassesThroughPlayers(TestContext test) {
        Round round = new Round(test);
        Holder<ServerPlayerEntity> standing = new Holder<>();
        round.guard(() -> {
            ServerPlayerEntity thrower = round.add(WatheRoles.KILLER, 1.5, 1.5);
            standing.value = round.add(WatheRoles.CIVILIAN, 3.5, 1.5);
            round.add(WatheRoles.CIVILIAN, 0.5, 7.5);
            round.startMatch();
            round.arm(thrower);
            for (int y = FEET_Y; y < CEILING_Y; y++) {
                test.getWorld().setBlockState(round.abs(6, y, 1), Blocks.STONE.getDefaultState());
            }
            check(standing.value.getBoundingBox().contains(
                            new Vec3d(standing.value.getX(), thrower.getEyeY() - 0.1D, standing.value.getZ())),
                    "the player stands in the line of the throw");
            check(round.toss(thrower, -90.0F, 0.0F) == ActionResult.CONSUME, "the throw leaves the hand");
        });
        round.finish(20, () -> {
            check(round.projectiles().isEmpty(), "the projectile is gone");
            check(round.droppedNear(6.0 - NooseRules.DROP_FACE_OFFSET, 1.5).size() == 1,
                    "it reached the wall behind the player and dropped there");
            check(round.droppedNear(3.5, 1.5).isEmpty() && !standing.value.hasVehicle(),
                    "the player in the way stopped nothing");
        });
    }

    /**
     * Throws in flight vanish without a drop: the thrower's reset takes its own out of the air (another thrower's flies
     * on), the round's finish takes every one.
     * 飞行中的投掷会直接消失、不掉落：投掷者重置时撤走自己的（其他投掷者的照常飞行），对局结束时撤走全部。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "noose_throw_lifecycle", tickLimit = 40)
    public void resetAndFinishDiscardThrowsInFlight(TestContext test) {
        Round round = new Round(test);
        round.guard(() -> {
            ServerPlayerEntity first = round.add(WatheRoles.KILLER, 1.5, 1.5);
            ServerPlayerEntity second = round.add(WatheRoles.KILLER, 1.5, 4.5);
            round.add(WatheRoles.CIVILIAN, 0.5, 7.5);
            round.startMatch();
            round.arm(first);
            round.arm(second);
            check(round.toss(first, -90.0F, 0.0F) == ActionResult.CONSUME
                    && round.toss(second, -90.0F, 0.0F) == ActionResult.CONSUME, "both throws leave the hand");
            ResetPlayer.EVENT.invoker().onReset(first);
            check(NooseThrow.inFlightCount(test.getWorld().getServer(), first.getUuid()) == 0
                            && NooseThrow.inFlightCount(test.getWorld().getServer(), second.getUuid()) == 1,
                    "a reset takes only the thrower's own throw out of the air");
            GameEvents.ON_FINISH_FINALIZE.invoker().onFinishFinalize(test.getWorld(), round.game);
            check(round.projectiles().isEmpty(), "the round's finish takes every throw out of the air");
        });
        round.finish(10, () -> check(round.dropped().isEmpty() && round.nooses().isEmpty(),
                "discarded throws drop and hang nothing"));
    }

    // ---- Helpers ----

    private static ActionResult press(ServerPlayerEntity rescuer, Entity target) {
        return UseEntityCallback.EVENT.invoker().interact(rescuer, rescuer.getWorld(), Hand.MAIN_HAND, target, null);
    }

    private static synchronized void listenToKills() {
        if (listening) {
            return;
        }
        listening = true;
        KillPlayer.AFTER.register((victim, killer, reason) ->
                KILLS.put(victim.getUuid(), new Kill(killer == null ? null : killer.getUuid(), reason)));
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new GameTestException(message);
        }
    }

    /**
     * A connectionless server player that can ride: Fabric's {@code FakePlayer} refuses every {@code startRiding}, and a
     * hanged victim rides its noose. It borrows the fake player's network handler and, like it, never ticks itself.
     * 可以骑乘的无连接服务端玩家：Fabric 的 {@code FakePlayer} 拒绝所有 {@code startRiding}，而被吊者要骑乘套绳。它借用假玩家的网络
     * 处理器，并与假玩家一样自身不执行 tick。
     */
    private static final class Actor extends ServerPlayerEntity {
        Actor(ServerWorld world, GameProfile profile) {
            super(world.getServer(), world, profile, SyncedClientOptions.createDefault());
            this.networkHandler = new FakePlayerNetworkHandler(this);
        }

        @Override
        public void tick() {
        }
    }

    private static final class Holder<T> {
        T value;
    }

    /**
     * A faked ACTIVE round on the test's ceiling, restored by {@link #close}, which every failing step runs before
     * rethrowing.
     * 在测试天花板下伪造的 ACTIVE 对局，由 {@link #close} 复原；任一步骤失败时都会先执行它再重新抛出。
     */
    private static final class Round {
        final TestContext test;
        final ServerWorld world;
        final GameWorldComponent game;
        final Map<UUID, ServerPlayerEntity> online;
        final BlockPos origin;
        final NbtCompound previousGame = new NbtCompound();
        final NbtCompound previousResults = new NbtCompound();
        final NbtCompound previousMap = new NbtCompound();
        final NbtCompound previousTime = new NbtCompound();
        final boolean previousHealthMode;
        final List<ServerPlayerEntity> actors = new ArrayList<>();
        boolean matchStarted;
        boolean closed;

        Round(TestContext test) {
            this.test = test;
            this.world = test.getWorld();
            this.game = GameWorldComponent.KEY.get(world);
            this.origin = test.getAbsolutePos(BlockPos.ORIGIN);
            PlayerManager manager = world.getServer().getPlayerManager();
            try {
                // Fabric's connectionless actors in the online lookup (LoneDancerGameTest's way): the noose's
                // self-check and the Seeker break gate find the placer through it.
                // 把 Fabric 无连接测试玩家登记到在线索引（与 LoneDancerGameTest 相同）：套绳自检与搜寻者损坏门槛经由它找到放置者。
                var field = PlayerManager.class.getDeclaredField("playerMap");
                field.setAccessible(true);
                @SuppressWarnings("unchecked")
                Map<UUID, ServerPlayerEntity> map = (Map<UUID, ServerPlayerEntity>) field.get(manager);
                this.online = map;
            } catch (ReflectiveOperationException exception) {
                throw new AssertionError("no online player map", exception);
            }
            game.writeToNbt(previousGame, world.getRegistryManager());
            GameRoundEndComponent.KEY.get(world.getScoreboard()).writeToNbt(previousResults, world.getRegistryManager());
            MapVariablesWorldComponent.KEY.get(world).writeToNbt(previousMap, world.getRegistryManager());
            GameTimeComponent.KEY.get(world).writeToNbt(previousTime, world.getRegistryManager());
            previousHealthMode = HealthModeComponent.KEY.get(world.getServer().getScoreboard()).isEnabled();
            game.clearRoleMap();
            for (int x = 0; x < 8; x++) {
                for (int z = 0; z < 8; z++) {
                    world.setBlockState(abs(x, CEILING_Y, z), Blocks.STONE.getDefaultState());
                }
            }
            // Wathe kills living players under the play area's floor; the murder loop ends a round without time.
            // Wathe 会杀死低于游戏区域底部的存活玩家；谋杀模式在回合时间耗尽时结束对局。
            MapVariablesWorldComponent.KEY.get(world).setPlayArea(new Box(origin).expand(32.0D));
            GameTimeComponent.KEY.get(world).setTime(20 * 60 * 10);
            // A dimension still finishing a round at start-up (the first batch can meet the other dimensions in
            // STOPPING) would finalize a few ticks later, ending Wathe's one global match record and with it every
            // noose's match binding; settle it now, as its own fade would.
            // 启动时仍在结束回合的其他维度（第一个批次可能遇到处于 STOPPING 的其他维度）会在几刻后完成结算，从而结束 Wathe 唯一的全局
            // 对局记录，连带结束所有套绳的对局绑定；这里提前完成结算，与它自身的淡出结束时所做的一样。
            for (ServerWorld other : world.getServer().getWorlds()) {
                if (other != world && GameWorldComponent.KEY.get(other).getGameStatus()
                        == GameWorldComponent.GameStatus.STOPPING) {
                    GameFunctions.finalizeGame(other);
                }
            }
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
        }

        BlockPos abs(int x, int y, int z) {
            return origin.add(x, y, z);
        }

        double feetY() {
            return origin.getY() + FEET_Y;
        }

        ServerPlayerEntity add(Role role, double x, double z) {
            UUID id = UUID.randomUUID();
            Actor player = new Actor(world, new GameProfile(id, "noose-" + id.toString().substring(0, 8)));
            actors.add(player);
            online.put(player.getUuid(), player);
            world.getServer().getPlayerManager().getPlayerList().add(player);
            player.refreshPositionAndAngles(origin.getX() + x, feetY(), origin.getZ() + z, 0.0F, 0.0F);
            world.onPlayerConnected(player);
            player.changeGameMode(GameMode.ADVENTURE);
            game.addRole(player, role);
            return player;
        }

        void startMatch() {
            GameRecordManager.startMatch(world, game);
            matchStarted = true;
        }

        void healthMode(boolean enabled) {
            HealthModeComponent.KEY.get(world.getServer().getScoreboard()).setEnabled(enabled);
        }

        /** Spawns a noose the way {@code NoosePlacement} does. / 按 {@code NoosePlacement} 的方式生成套绳。 */
        NooseEntity noose(ServerPlayerEntity owner, int x, int z) {
            BlockPos support = abs(x, CEILING_Y, z);
            NooseEntity noose = SparkDlcEntities.noose().create(world);
            check(noose != null, "the noose entity is created");
            noose.refreshPositionAndAngles(support.getX() + 0.5D, NooseRules.entityY(support.getY()),
                    support.getZ() + 0.5D, 0.0F, 0.0F);
            noose.setOwner(owner.getUuid(), SeekerTargeting.currentMatchId(world));
            check(world.spawnEntity(noose), "the noose spawns");
            return noose;
        }

        /**
         * Places from one block east of the spot through vanilla's block interaction, as a right-click packet would
         * (an adventure-mode player, so {@code AdventureUsable} is exercised too).
         * 从目标东侧一格经由原版方块交互放置，与右键数据包的路径相同（冒险模式玩家，因此也覆盖 {@code AdventureUsable}）。
         */
        ActionResult place(ServerPlayerEntity placer, int x, int z, Direction side) {
            return place(placer, x, z, side, 0.0D);
        }

        /**
         * {@link #place(ServerPlayerEntity, int, int, Direction)} reporting the hit {@code rise} above the block's
         * bottom, where a shape's underside is (a top slab: 0.5).
         * 同 {@link #place(ServerPlayerEntity, int, int, Direction)}，但上报的命中点高出方块底边 {@code rise}，即形状底面所在处（上半砖为 0.5）。
         */
        ActionResult place(ServerPlayerEntity placer, int x, int z, Direction side, double rise) {
            BlockPos support = abs(x, CEILING_Y, z);
            placer.refreshPositionAndAngles(support.getX() + 1.5D, feetY(), support.getZ() + 0.5D, 0.0F, 0.0F);
            return placer.interactionManager.interactBlock(placer, world, placer.getMainHandStack(), Hand.MAIN_HAND,
                    new BlockHitResult(face(x, z, rise), side, support, false));
        }

        /**
         * Centre of the ceiling block's underside at (x, z), {@code rise} above its bottom.
         * (x, z) 处天花板方块底面的中心，高出其底边 {@code rise}。
         */
        Vec3d face(int x, int z, double rise) {
            BlockPos support = abs(x, CEILING_Y, z);
            return new Vec3d(support.getX() + 0.5D, support.getY() + rise, support.getZ() + 0.5D);
        }

        /**
         * Whether {@code noose} is tied somewhere on the underside of {@code support} lying {@code rise} above its
         * bottom: the knot's top on that face, inside the block's footprint.
         * {@code noose} 是否系在 {@code support} 高出底边 {@code rise} 的底面某处：绳结顶面贴着该面，且位于方块占地范围内。
         */
        boolean hangsUnder(NooseEntity noose, BlockPos support, double rise) {
            return Math.abs(noose.getY() - (NooseRules.entityY(support.getY()) + rise)) < 1.0E-6
                    && noose.getX() >= support.getX() && noose.getX() <= support.getX() + 1.0D
                    && noose.getZ() >= support.getZ() && noose.getZ() <= support.getZ() + 1.0D;
        }

        /** Fills slot 0 with 16 nooses and selects it. / 在 0 号槽放入 16 个套绳并选中。 */
        void arm(ServerPlayerEntity player) {
            player.getInventory().setStack(0, new ItemStack(SparkDlcItems.noose(), 16));
            player.getInventory().selectedSlot = 0;
        }

        void moveTo(ServerPlayerEntity player, double x, double z) {
            player.refreshPositionAndAngles(origin.getX() + x, feetY(), origin.getZ() + z, player.getYaw(),
                    player.getPitch());
        }

        /**
         * Right-clicks at nothing with the given look, through vanilla's item interaction (its cooldown gate included),
         * as the use-item packet would.
         * 以给定朝向对空右键，经由原版物品交互（含其冷却判定），与使用物品数据包的路径相同。
         */
        ActionResult toss(ServerPlayerEntity thrower, float yaw, float pitch) {
            thrower.refreshPositionAndAngles(thrower.getX(), thrower.getY(), thrower.getZ(), yaw, pitch);
            return thrower.interactionManager.interactItem(thrower, world, thrower.getMainHandStack(), Hand.MAIN_HAND);
        }

        Box area() {
            return new Box(origin).expand(16.0D);
        }

        List<NooseProjectileEntity> projectiles() {
            return world.getEntitiesByClass(NooseProjectileEntity.class, area(), projectile -> !projectile.isRemoved());
        }

        List<NooseEntity> nooses() {
            return world.getEntitiesByClass(NooseEntity.class, area(), noose -> !noose.isRemoved());
        }

        List<ItemEntity> dropped() {
            return world.getEntitiesByClass(ItemEntity.class, area(),
                    item -> !item.isRemoved() && item.getStack().isOf(SparkDlcItems.noose()));
        }

        /** Dropped nooses within 0.4 of the relative column (x, z), at any height. / 相对柱 (x, z) 0.4 内任意高度的掉落套绳。 */
        List<ItemEntity> droppedNear(double x, double z) {
            return dropped().stream()
                    .filter(item -> Math.abs(item.getX() - (origin.getX() + x)) < 0.4D
                            && Math.abs(item.getZ() - (origin.getZ() + z)) < 0.4D)
                    .toList();
        }

        @Nullable
        NooseEntity nooseAt(int x, int z) {
            BlockPos support = abs(x, CEILING_Y, z);
            List<NooseEntity> found = world.getEntitiesByClass(NooseEntity.class,
                    new Box(support.down()).expand(0.1D), noose -> !noose.isRemoved());
            return found.isEmpty() ? null : found.getFirst();
        }

        void guard(Runnable body) {
            try {
                body.run();
            } catch (RuntimeException | Error failure) {
                close();
                throw failure;
            }
        }

        void at(long tick, Runnable body) {
            test.runAtTick(tick, () -> guard(body));
        }

        void finish(long tick, Runnable body) {
            test.runAtTick(tick, () -> {
                try {
                    body.run();
                } finally {
                    close();
                }
                test.complete();
            });
        }

        void close() {
            if (closed) {
                return;
            }
            closed = true;
            Box area = new Box(origin).expand(16.0D);
            world.getEntitiesByClass(NooseEntity.class, area, noose -> !noose.isRemoved()).forEach(Entity::discard);
            world.getEntitiesByClass(Entity.class, area,
                    entity -> entity instanceof ItemEntity || entity instanceof PlayerBodyEntity
                            || entity instanceof NooseProjectileEntity).forEach(Entity::discard);
            if (matchStarted) {
                GameRecordManager.endMatch(world);
            }
            for (ServerPlayerEntity actor : actors) {
                online.remove(actor.getUuid());
                world.getServer().getPlayerManager().getPlayerList().remove(actor);
                world.removePlayer(actor, Entity.RemovalReason.DISCARDED);
            }
            for (int x = 0; x < 8; x++) {
                for (int y = 0; y < 8; y++) {
                    for (int z = 0; z < 8; z++) {
                        world.setBlockState(abs(x, y, z), Blocks.AIR.getDefaultState());
                    }
                }
            }
            game.clearRoleMap();
            game.readFromNbt(previousGame, world.getRegistryManager());
            GameRoundEndComponent.KEY.get(world.getScoreboard()).readFromNbt(previousResults, world.getRegistryManager());
            MapVariablesWorldComponent.KEY.get(world).readFromNbt(previousMap, world.getRegistryManager());
            GameTimeComponent.KEY.get(world).readFromNbt(previousTime, world.getRegistryManager());
            healthMode(previousHealthMode);
        }
    }
}
