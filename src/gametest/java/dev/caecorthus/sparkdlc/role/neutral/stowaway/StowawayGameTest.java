package dev.caecorthus.sparkdlc.role.neutral.stowaway;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.component.WitchPlayerComponent;
import dev.caecorthus.sparkdlc.component.WraithPlayerComponent;
import dev.caecorthus.sparkdlc.role.special.wraith.WraithState;
import dev.caecorthus.sparkdlc.role.civilian.engineer.EngineerStunnedPlayerComponent;
import dev.caecorthus.sparkdlc.skill.api.DirectSkillTargeting;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.health.hitbox.BodyHitboxes;
import dev.caecorthus.sparkdlc.trait.component.TraitPlayerComponent;
import dev.caecorthus.sparkdlc.trait.killer.KillerTraits;
import dev.caecorthus.sparkdlc.trait.api.TraitAssignmentReason;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.cca.GameRoundEndComponent;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerPsychoComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheItems;
import dev.doctor4t.wathe.util.ShopUtils;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;

public final class StowawayGameTest implements FabricGameTest {
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void openingCamouflageAndHeartbeat(TestContext test) {
        try (Round round = new Round(test)) {
            var player = round.join(SparkDlcRoles.stowaway(), "stowaway");
            var other = round.join(WatheRoles.CIVILIAN, "witness");
            other.setPosition(player.getPos().add(9, 0, 0));
            var state = StowawayPlayerComponent.KEY.get(player);
            var shop = PlayerShopComponent.KEY.get(player);
            player.getInventory().offerOrDrop(WatheItems.KEY.getDefaultStack());
            player.getInventory().offerOrDrop(WatheItems.LETTER.getDefaultStack());
            StowawayLoadoutService.grantRoundStart(round.world, round.game);
            test.assertFalse(player.getInventory().contains(stack -> stack.isOf(WatheItems.LOCKPICK)
                    || stack.isOf(WatheItems.KEY) || stack.isOf(WatheItems.LETTER)), "opening inventory");
            var shopEntries = ShopUtils.getShopEntriesForPlayer(player);
            var lockpick = shopEntries.stream().filter(entry -> entry.id().equals("lockpick")).findFirst().orElseThrow();
            test.assertEquals(200, lockpick.price(), "lockpick price");
            shop.initializeShop(shopEntries);
            shop.setBalance(200);
            shop.tryBuy(shopEntries.indexOf(lockpick));
            test.assertTrue(player.getInventory().contains(stack -> stack.isOf(WatheItems.LOCKPICK)), "shop grants lockpick");
            test.assertEquals(0, shop.getBalance(), "purchase charges the full cost");

            long opening = round.start + StowawayRules.OPENING_TICKS;
            round.time(opening - 1);
            test.assertFalse(StowawaySkills.use(player, true), "whistle waits for its full opening cooldown");
            test.assertFalse(StowawaySkills.use(player, false), "camouflage waits for its full opening cooldown");
            round.time(opening);
            test.assertTrue(StowawaySkills.use(player, true), "manual whistle");
            test.assertEquals(50, shop.getBalance(), "manual whistle earns 50");

            var wall = BlockPos.ofFloored(player.getEyePos()).south(2);
            round.world.setBlockState(wall, Blocks.AIR.getDefaultState());
            test.assertFalse(StowawaySkills.use(player, false), "no full block under cursor");
            test.assertEquals(opening, state.camouflageReadyAt(), "failed aim uses no cooldown");
            round.world.setBlockState(wall, Blocks.GLASS.getDefaultState());
            var originalBox = player.getBoundingBox();
            test.assertTrue(StowawaySkills.use(player, false), "valid glass face enables camouflage");
            test.assertEquals(Blocks.GLASS.getDefaultState(), state.camouflage().block(), "copy block state");
            var thinBox = player.getBoundingBox();
            test.assertTrue(Math.abs(thinBox.getLengthX() - originalBox.getLengthX() / 2) < 1.0E-4
                    && Math.abs(thinBox.getLengthZ() - originalBox.getLengthZ() / 2) < 1.0E-4,
                    "camouflage halves the box on both horizontal axes");
            test.assertTrue(Math.abs(thinBox.getLengthY() - originalBox.getLengthY()) < 1.0E-4
                    && thinBox.getCenter().distanceTo(originalBox.getCenter()) < 1.0E-4,
                    "the thin box keeps its height and centre");
            test.assertFalse(DirectSkillTargeting.allows(other, player), "individual skills cannot select camouflage");
            test.assertFalse(DirectSkillTargeting.allows(other, player, DirectSkillTargeting.Selection.VERDICT),
                    "guesses and judgments cannot select camouflage");
            var newSkill = SparkFactionApi.directPlayerSkill(dev.caecorthus.sparkdlc.SparkDLC.id("test_direct_player_skill"));
            test.assertFalse(SparkFactionApi.canAffectPlayer(other, player, newSkill, round.game),
                    "a newly classified skill is blocked through the shared policy");
            test.assertTrue(DirectSkillTargeting.allows(player, player), "self selection remains allowed");
            var unclassified = dev.caecorthus.sparkdlc.SparkDLC.id("test_unclassified_skill");
            test.assertFalse(DirectSkillTargeting.canAffect(other, player, unclassified, round.game),
                    "canAffect adds the selection veto");
            test.assertFalse(SparkFactionApi.isDirectPlayerSkill(unclassified),
                    "canAffect does not re-classify the action for later kill checks");
            test.assertTrue(dev.caecorthus.sparkdlc.faction.api.SparkFactionApi.canAffectPlayer(
                    other, player, GameConstants.DeathReasons.KNIFE, round.game), "ordinary knife still affects camouflage");

            round.ticks(state, opening, 20);
            test.assertEquals(0, state.heartbeat(), "nine blocks are outside the heartbeat radius");
            other.setPosition(player.getPos().add(8, 0, 0));
            round.ticks(state, opening, 200);
            test.assertEquals(10, state.heartbeat(), "eight blocks are in range; ten seconds produce ten points");
            test.assertEquals(50, shop.getBalance(), "heartbeat cannot skip the whistle cooldown");
            round.time(opening + StowawayRules.WHISTLE_TICKS);
            EngineerStunnedPlayerComponent.KEY.get(player).freeze(40);
            test.assertFalse(StowawaySkills.use(player, true), "manual whistle is blocked by stun");
            state.serverTick();
            test.assertEquals(100, shop.getBalance(), "the automatic whistle still pays during stun");
            test.assertEquals(10, state.heartbeat(), "whistling does not spend heartbeat");
            EngineerStunnedPlayerComponent.KEY.get(player).clear();

            long repaint = opening + StowawayRules.CAMOUFLAGE_TICKS;
            round.time(repaint - 1);
            test.assertFalse(StowawaySkills.use(player, false), "camouflage lasts through its recast cooldown");
            round.time(repaint);
            round.world.setBlockState(wall, Blocks.STONE.getDefaultState());
            test.assertTrue(StowawaySkills.use(player, false), "recast copies another material");
            test.assertEquals(Blocks.STONE.getDefaultState(), state.camouflage().block(), "new material replaces old");
            round.ticks(state, repaint, 2_000);
            test.assertEquals(100, state.heartbeat(), "heartbeat stops at 100");
            test.assertTrue(state.exposed(), "full heartbeat enables exposure");
            other.setPosition(player.getPos().add(9, 0, 0));
            round.ticks(state, repaint + 2_000, 2);
            test.assertEquals(99, state.heartbeat(), "one point lost in two ticks outside range");
            test.assertFalse(state.exposed(), "exposure clears below 100");
        }
        test.complete();
    }

    /**
     * The thin body (owner 2026-12-12): a camouflaged Stowaway's box is half as wide, so it stands flush against a wall;
     * when the camouflage stops applying in a live round (here a role change) the full box returns and is settled out
     * of the wall instead of overlapping it.
     * 窄身体（所有者 2026-12-12）：已变色偷渡客的碰撞箱宽度减半，因此可以贴紧墙壁；变色在进行中的对局里不再生效时（此处为职业
     * 变化），完整碰撞箱恢复，并被安置到墙外而不是与墙重叠。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void camouflageThinsTheBoxAndRestoresItOutsideWalls(TestContext test) {
        try (Round round = new Round(test)) {
            var player = round.join(SparkDlcRoles.stowaway(), "thin");
            var state = StowawayPlayerComponent.KEY.get(player);
            float fullWidth = player.getWidth();
            float fullHeight = player.getHeight();
            state.applyCamouflage(new StowawayPlayerComponent.Camouflage(Blocks.STONE.getDefaultState(),
                    net.minecraft.util.math.Direction.NORTH), round.world.getTime());
            test.assertTrue(Math.abs(player.getWidth() - fullWidth * StowawayRules.CAMOUFLAGE_WIDTH_SCALE) < 1.0E-4,
                    "the camouflaged box is half as wide");
            test.assertTrue(Math.abs(player.getHeight() - fullHeight) < 1.0E-4, "the camouflaged box keeps its height");
            test.assertTrue(Math.abs(BodyHitboxes.poseOf(player, 0.0F).depth() - StowawayRules.CAMOUFLAGE_WIDTH_SCALE)
                    < 1.0E-6, "health mode's part boxes are half as deep, as the model is drawn");

            BlockPos wall = player.getBlockPos().east();
            List<BlockPos> wallBlocks = List.of(wall, wall.up(), wall.up(2));
            try {
                wallBlocks.forEach(pos -> round.world.setBlockState(pos, Blocks.STONE.getDefaultState()));
                player.setPosition(wall.getX() - player.getWidth() / 2.0 - 1.0E-3, player.getY(), player.getZ());
                test.assertTrue(round.world.isBlockSpaceEmpty(player, player.getBoundingBox()),
                        "the thin box stands flush against the wall");
                state.serverTick();
                test.assertTrue(Math.abs(player.getWidth() - fullWidth * StowawayRules.CAMOUFLAGE_WIDTH_SCALE) < 1.0E-4,
                        "the box stays thin while the camouflage holds");

                round.game.addRole(player.getUuid(), WatheRoles.CIVILIAN);
                state.serverTick();
                test.assertTrue(Math.abs(player.getWidth() - fullWidth) < 1.0E-4, "the full box returns");
                test.assertTrue(BodyHitboxes.poseOf(player, 0.0F).depth() == 1.0, "the part boxes regain full depth");
                test.assertTrue(round.world.isBlockSpaceEmpty(player, player.getBoundingBox()),
                        "the restored box is moved out of the wall");
                test.assertTrue(player.getBoundingBox().maxX <= wall.getX() + 1.0E-4,
                        "the player stays on its own side of the wall");
            } finally {
                wallBlocks.forEach(pos -> round.world.setBlockState(pos, Blocks.AIR.getDefaultState()));
            }
        }
        test.complete();
    }

    /**
     * A gap narrower than the full box (two skulls 0.5 apart): the thin body fits, but when the camouflage stops
     * applying there no spot within the settle search fits the full box, so the player goes back to the last grounded
     * spot where the full box fitted during the camouflage instead of being left inside the skulls.
     * 比完整碰撞箱更窄的缝隙（相距 0.5 的两个头颅）：窄身体容得下，但变色在那里失效时，安置搜索范围内没有能容下完整碰撞箱的
     * 位置，因此玩家回到变色期间完整碰撞箱最后一次能容下的着地位置，而不是被留在头颅里。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void camouflageEndingInANarrowGapReturnsToTheLastFullFit(TestContext test) {
        try (Round round = new Round(test)) {
            var player = round.join(SparkDlcRoles.stowaway(), "gap");
            var state = StowawayPlayerComponent.KEY.get(player);
            float fullWidth = player.getWidth();
            player.setOnGround(true);
            Vec3d open = player.getPos();
            state.applyCamouflage(new StowawayPlayerComponent.Camouflage(Blocks.STONE.getDefaultState(),
                    net.minecraft.util.math.Direction.NORTH), round.world.getTime());
            test.assertTrue(Math.abs(player.getWidth() - fullWidth * StowawayRules.CAMOUFLAGE_WIDTH_SCALE) < 1.0E-4,
                    "the camouflaged box is half as wide");

            // Skulls are 4..12 px: the one west of the boundary ends 0.25 before it, the east one starts 0.25 after.
            // 头颅占 4..12 像素：边界西侧的头颅在边界前 0.25 处结束，东侧的在边界后 0.25 处开始。
            BlockPos east = test.getAbsolutePos(new BlockPos(4, 12, 1));
            List<BlockPos> skulls = List.of(east.west(), east);
            try {
                skulls.forEach(pos -> round.world.setBlockState(pos, Blocks.SKELETON_SKULL.getDefaultState()));
                player.setPosition(east.getX(), east.getY(), east.getZ() + 0.5);
                double grow = (fullWidth - player.getWidth()) / 2.0;
                test.assertTrue(round.world.isBlockSpaceEmpty(player, player.getBoundingBox()),
                        "the thin box fits between the skulls");
                test.assertFalse(round.world.isBlockSpaceEmpty(player, player.getBoundingBox().expand(grow, 0.0, grow)),
                        "the full box does not");
                state.serverTick();

                round.game.addRole(player.getUuid(), WatheRoles.CIVILIAN);
                state.serverTick();
                test.assertTrue(Math.abs(player.getWidth() - fullWidth) < 1.0E-4, "the full box returns");
                test.assertTrue(player.getPos().squaredDistanceTo(open) < 1.0E-6,
                        "the player goes back to the last spot where the full box fitted, not " + player.getPos());
                test.assertTrue(round.world.isBlockSpaceEmpty(player, player.getBoundingBox()),
                        "the restored box meets no block");
            } finally {
                skulls.forEach(pos -> round.world.setBlockState(pos, Blocks.AIR.getDefaultState()));
            }
        }
        test.complete();
    }

    /**
     * The selection check asks only the selection vetoes, not every player-affect policy: an active Wraith (the
     * Guardian Angel's caster), which the Wraith isolation policy refuses for every action, still selects others.
     * 选择检查只询问选择否决，不询问全部玩家影响策略：冤魂隔离策略对所有行为都拒绝的激活冤魂（守护天使的施法者）仍能选中他人。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void selectionVetoLeavesOtherTargetsAlone(TestContext test) {
        try (Round round = new Round(test)) {
            var wraith = round.join(WatheRoles.CIVILIAN, "wraith");
            var target = round.join(WatheRoles.CIVILIAN, "target");
            var wraithState = WraithPlayerComponent.KEY.get(wraith);
            wraithState.activate(WraithState.Alignment.GOOD);
            try {
                var action = dev.caecorthus.sparkdlc.SparkDLC.id("test_unclassified_skill");
                test.assertFalse(SparkFactionApi.canAffectPlayer(wraith, target, action, round.game),
                        "the Wraith isolation still refuses the policy check");
                test.assertTrue(DirectSkillTargeting.allows(wraith, target),
                        "an unrelated policy does not leak into the selection check");
            } finally {
                wraithState.clear();
            }
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void confirmedDeathRewardsTheKillersEffectiveFaction(TestContext test) {
        try (Round round = new Round(test)) {
            var civilian = round.join(WatheRoles.CIVILIAN, "civilian");
            var killer = round.join(WatheRoles.KILLER, "killer");
            var jiahao = round.join(SparkDlcRoles.insider(), "jiahao");
            var witch = round.join(SparkDlcRoles.grandWitch(), "witch");
            var civilianState = StowawayPlayerComponent.KEY.get(civilian);
            kill(round, civilian, false);
            test.assertEquals(0, civilianState.shieldLayers(), "an undisguised death gives no extra shield");
            kill(round, civilian, true);
            test.assertEquals(1, civilianState.shieldLayers(), "civilian reward grants one lasting shield");
            test.assertEquals(0, PlayerPsychoComponent.KEY.get(civilian).getPsychoTicks(), "reward does not trigger mania");

            GameFunctions.killPlayer(civilian, false, killer, GameConstants.DeathReasons.KNIFE);
            test.assertFalse(round.game.isPlayerDead(civilian.getUuid()), "earned shield blocks an ordinary knife kill");
            test.assertEquals(0, civilianState.shieldLayers(), "one hit spends one layer");

            assertGoldBonus(test, round, killer);
            assertGoldBonus(test, round, jiahao);
            var mana = WitchPlayerComponent.KEY.get(witch);
            var witchShop = PlayerShopComponent.KEY.get(witch);
            int before = mana.getMana();
            int startingGold = witchShop.getBalance();
            kill(round, witch, false);
            int baseMana = mana.getMana() - before;
            int baseGold = witchShop.getBalance() - startingGold;
            int goldBefore = witchShop.getBalance();
            int manaBefore = mana.getMana();
            kill(round, witch, true);
            test.assertEquals(baseGold + 50, witchShop.getBalance() - goldBefore, "witch gains 50 bonus gold");
            test.assertEquals(baseMana + 50, mana.getMana() - manaBefore, "witch gains 50 extra mana");

            kill(round, civilian, true);
            TraitPlayerComponent.KEY.get(killer).setActiveTraits(List.of(KillerTraits.SECOND_STRIKE),
                    TraitAssignmentReason.COMMAND);
            GameFunctions.killPlayer(civilian, false, killer, GameConstants.DeathReasons.KNIFE);
            test.assertTrue(round.game.isPlayerDead(civilian.getUuid()), "Second Strike retries after the earned shield blocks");
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void livingStowawayStillSharesNeutralAndTimeWins(TestContext test) {
        var rows = new ArrayList<GameRoundEndComponent.RoundEndData>();
        var living = new GameProfile(UUID.randomUUID(), "living-stowaway");
        rows.add(new GameRoundEndComponent.RoundEndData(living, StowawayRules.ROLE_ID,
                GameRoundEndComponent.PlayerEndStatus.ALIVE, false));
        rows.add(new GameRoundEndComponent.RoundEndData(new GameProfile(UUID.randomUUID(), "dead-stowaway"), StowawayRules.ROLE_ID,
                GameRoundEndComponent.PlayerEndStatus.DEAD, false));
        StowawaySettlement.completeRoundEndRows(rows, GameFunctions.WinStatus.TIME);
        test.assertTrue(rows.stream().anyMatch(row -> row.player().equals(living) && row.isWinner()),
                "a living Stowaway shares the time result");
        test.assertEquals(1L, rows.stream().filter(GameRoundEndComponent.RoundEndData::isWinner).count(),
                "a dead Stowaway does not share the time result");

        rows.clear();
        var otherWinner = new GameRoundEndComponent.RoundEndData(new GameProfile(UUID.randomUUID(), "neutral-winner"),
                SparkDlcRoles.blackRaven().identifier(), GameRoundEndComponent.PlayerEndStatus.ALIVE, true);
        rows.add(new GameRoundEndComponent.RoundEndData(living, StowawayRules.ROLE_ID,
                GameRoundEndComponent.PlayerEndStatus.ALIVE, false));
        rows.add(otherWinner);
        StowawaySettlement.completeRoundEndRows(rows, GameFunctions.WinStatus.NEUTRAL);
        test.assertEquals(otherWinner, rows.getFirst(), "the real winner still owns the title");
        test.assertTrue(rows.getLast().isWinner(), "the living Stowaway shares another neutral result");
        test.complete();
    }

    private static void assertGoldBonus(TestContext test, Round round, ServerPlayerEntity killer) {
        var shop = PlayerShopComponent.KEY.get(killer);
        int initial = shop.getBalance();
        kill(round, killer, false);
        int usual = shop.getBalance() - initial;
        int before = shop.getBalance();
        kill(round, killer, true);
        test.assertEquals(usual + 50, shop.getBalance() - before, "effective faction earns 50 extra gold");
    }

    private static void kill(Round round, ServerPlayerEntity killer, boolean camouflage) {
        var victim = round.join(SparkDlcRoles.stowaway(), "victim");
        if (camouflage) {
            StowawayPlayerComponent.KEY.get(victim).applyCamouflage(new StowawayPlayerComponent.Camouflage(
                    Blocks.STONE.getDefaultState(), net.minecraft.util.math.Direction.NORTH), round.world.getTime());
        }
        GameFunctions.killPlayer(victim, false, killer, GameConstants.DeathReasons.KNIFE);
        round.test.assertTrue(round.game.isPlayerDead(victim.getUuid()), "real kill commits while camouflaged");
        round.test.assertTrue(StowawayPlayerComponent.KEY.get(victim).camouflage() == null,
                "death removes the disguise so it cannot return after a revival");
    }

    private static final class Round implements AutoCloseable {
        final TestContext test;
        final ServerWorld world;
        final GameWorldComponent game;
        final long start;
        final NbtCompound saved = new NbtCompound();
        final List<ServerPlayerEntity> players = new ArrayList<>();

        Round(TestContext test) {
            this.test = test;
            this.world = test.getWorld();
            this.game = GameWorldComponent.KEY.get(world);
            this.start = world.getTime();
            game.writeToNbt(saved, world.getRegistryManager());
            game.clearRoleMap();
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
        }

        ServerPlayerEntity join(Role role, String name) {
            var player = FakePlayer.get(world, new GameProfile(UUID.randomUUID(), name + "-" + players.size()));
            Vec3d position = test.getAbsolutePos(new BlockPos(1, 12, 1)).toCenterPos();
            player.refreshPositionAndAngles(position.x, position.y, position.z, 0, 0);
            player.changeGameMode(GameMode.SURVIVAL);
            world.onPlayerConnected(player);
            game.addRole(player.getUuid(), role);
            players.add(player);
            return player;
        }

        void time(long tick) {
            world.getServer().getSaveProperties().getMainWorldProperties().setTime(tick);
        }

        void ticks(StowawayPlayerComponent state, long from, int ticks) {
            for (int i = 0; i < ticks; i++) {
                time(from + i);
                state.serverTick();
            }
        }

        @Override
        public void close() {
            time(start);
            for (var player : players) {
                ResetPlayer.EVENT.invoker().onReset(player);
                world.removePlayer(player, Entity.RemovalReason.DISCARDED);
            }
            game.clearRoleMap();
            game.readFromNbt(saved, world.getRegistryManager());
        }
    }
}
