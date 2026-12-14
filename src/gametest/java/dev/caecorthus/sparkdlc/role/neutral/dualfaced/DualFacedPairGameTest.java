package dev.caecorthus.sparkdlc.role.neutral.dualfaced;

import dev.caecorthus.sparkdlc.moodtask.ExtraMoodTasks;
import dev.caecorthus.sparkdlc.moodtask.ExtraMoodTaskKind;
import com.mojang.authlib.GameProfile;
import dev.doctor4t.wathe.api.Faction;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.RoleSelectionContext;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.world.GameMode;
import java.util.List;
import java.util.UUID;

public final class DualFacedPairGameTest implements FabricGameTest {
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void onlyThePairCanBeDrawnAtEighteen(TestContext context) {
        var world = context.getWorld();
        var game = GameWorldComponent.KEY.get(world);
        var seventeen = new RoleSelectionContext(world, game, List.of(), 17, 2, 1, 1);
        var eighteen = new RoleSelectionContext(world, game, List.of(), 18, 2, 1, 1);
        Role initial = DualFacedRoles.resolve(DualFacedRoles.INITIAL);
        require(WatheRoles.ROLES.contains(initial) && initial.getFaction() == Faction.NEUTRAL, "initial role registration");
        require(!initial.shouldAppear(seventeen) && initial.shouldAppear(eighteen), "eighteen-player threshold");
        require(initial.getSpawnGroupSize() == 2 && initial.getSlotCost() == 1, "two players for one neutral slot");
        for (var id : List.of(DualFacedRoles.GUN, DualFacedRoles.BLADE, DualFacedRoles.AVENGER, DualFacedRoles.DANCER)) {
            Role transformed = DualFacedRoles.resolve(id);
            require(WatheRoles.ROLES.contains(transformed) && !transformed.shouldAppear(eighteen), "transformation only: " + id);
        }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void firstDealReplacesAnAppendedTaskWithABuiltIn(TestContext context) {
        var world = context.getWorld();
        var game = GameWorldComponent.KEY.get(world);
        PlayerEntity player = context.createMockPlayer(GameMode.SURVIVAL);
        var participant = player.getUuid();
        Role previous = game.getRole(participant);
        try {
            game.addRole(participant, DualFacedRoles.resolve(DualFacedRoles.INITIAL));
            DualFacedPair.KEY.get(player).reset(UUID.randomUUID());
            var mood = PlayerMoodComponent.KEY.get(player);
            var appended = ExtraMoodTasks.task(ExtraMoodTaskKind.READ_BOOK);
            var inserted = DualFacedPairing.firstDeal(player, mood, ExtraMoodTasks.create(appended));
            require(inserted != null && !ExtraMoodTasks.isExtra(inserted.getType()), "an appended first task was kept");
            mood.tasks.put(inserted.getType(), inserted); // Wathe inserts the returned task.
            require(mood.tasks.size() == 4 && !mood.tasks.containsKey(appended), "the first deal is not Wathe's four");
        } finally {
            PlayerMoodComponent.KEY.get(player).tasks.clear();
            if (previous == null) game.getRoles().remove(participant);
            else game.addRole(participant, previous);
        }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void firstSuccessfulDealAndDistinctTaskProgressSurviveARead(TestContext context) {
        var world = context.getWorld();
        var game = GameWorldComponent.KEY.get(world);
        PlayerEntity player = context.createMockPlayer(GameMode.SURVIVAL);
        var participant = player.getUuid();
        Role previous = game.getRole(participant);
        try {
            game.addRole(participant, DualFacedRoles.resolve(DualFacedRoles.INITIAL));
            var pair = DualFacedPair.KEY.get(player);
            UUID partner = UUID.randomUUID();
            pair.reset(partner);
            var mood = PlayerMoodComponent.KEY.get(player);
            DualFacedPairing.firstDeal(player, mood, null);
            require(mood.tasks.isEmpty() && !pair.recordCompletion(PlayerMoodComponent.Task.SLEEP), "no deal on suppressed refresh");
            var generated = new PlayerMoodComponent.EatTask();
            DualFacedPairing.firstDeal(player, mood, generated);
            mood.tasks.put(generated.getType(), generated); // Wathe inserts the returned task.
            require(mood.tasks.size() == 4, "first successful refresh contains four types");
            require(!pair.recordCompletion(PlayerMoodComponent.Task.EAT), "first task");
            require(!pair.recordCompletion(PlayerMoodComponent.Task.EAT) && pair.completed() == 1, "duplicate task");
            NbtCompound save = new NbtCompound();
            pair.writeToNbt(save, world.getRegistryManager());
            pair.reset(null);
            pair.readFromNbt(save, world.getRegistryManager());
            require(partner.equals(pair.partner()) && !pair.beginFirstDeal(), "saved partner and one-time deal");
            require(!pair.recordCompletion(PlayerMoodComponent.Task.SLEEP), "second task");
            require(!pair.recordCompletion(PlayerMoodComponent.Task.DRINK), "third task");
            require(pair.recordCompletion(PlayerMoodComponent.Task.OUTSIDE), "fourth unlocks once");
            require(!pair.recordCompletion(PlayerMoodComponent.Task.OUTSIDE) && pair.completed() == 4, "reward not repeated");
        } finally {
            if (previous == null) game.getRoles().remove(participant);
            else game.addRole(participant, previous);
        }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void oathNeedsBothTaskSetsAndAReciprocalPress(TestContext context) {
        var world = context.getWorld();
        var game = GameWorldComponent.KEY.get(world);
        var round = DualFacedRound.KEY.get(world);
        var previousStatus = game.getGameStatus();
        NbtCompound snapshot = new NbtCompound();
        round.writeToNbt(snapshot, world.getRegistryManager());
        FakePlayer first = FakePlayer.get(world, new GameProfile(UUID.randomUUID(), "OathProposer"));
        FakePlayer second = FakePlayer.get(world, new GameProfile(UUID.randomUUID(), "OathAccepter"));
        try {
            var at = Vec3d.ofCenter(context.getAbsolutePos(new BlockPos(1, 12, 1)));
            first.refreshPositionAndAngles(at.x, at.y, at.z, 0, 0);
            second.refreshPositionAndAngles(at.x, at.y, at.z + 2, 180, 0);
            // The server ray reads head yaw, which a real player updates through movement packets.
            // 服务端准星取头部朝向，真人通过移动数据包更新。
            first.setHeadYaw(0);
            second.setHeadYaw(180);
            round.reset(18);
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            for (FakePlayer player : List.of(first, second)) {
                player.changeGameMode(GameMode.SURVIVAL);
                world.onPlayerConnected(player);
                game.addRole(player.getUuid(), DualFacedRoles.resolve(DualFacedRoles.INITIAL));
            }
            var proposer = DualFacedPair.KEY.get(first);
            var accepter = DualFacedPair.KEY.get(second);
            proposer.reset(second.getUuid());
            accepter.reset(first.getUuid());
            proposer.beginFirstDeal();
            accepter.beginFirstDeal();
            for (var type : PlayerMoodComponent.Task.values()) proposer.recordCompletion(type);
            DualFacedPairing.use(first);
            require(!proposer.proposed(), "partner's four tasks are also required");
            for (var type : PlayerMoodComponent.Task.values()) accepter.recordCompletion(type);
            DualFacedPairing.use(first);
            require(proposer.proposed() && round.phase == DualFacedRound.Phase.UNBOUND, "one proposal waits for acceptance");
            DualFacedPairing.use(first);
            require(round.phase == DualFacedRound.Phase.UNBOUND, "sender cannot accept their own proposal");
            DualFacedPairing.use(second);
            require(DualFacedRoles.is(game.getRole(first), DualFacedRoles.GUN)
                    && DualFacedRoles.is(game.getRole(second), DualFacedRoles.BLADE), "first proposer gets gun, accepter gets blade");
        } finally {
            for (FakePlayer player : List.of(first, second)) {
                world.removePlayer(player, Entity.RemovalReason.DISCARDED);
                game.getRoles().remove(player.getUuid());
                game.getGameProfiles().remove(player.getUuid());
            }
            round.readFromNbt(snapshot, world.getRegistryManager());
            game.setGameStatus(previousStatus);
        }
        context.complete();
    }

    private static void require(boolean value, String description) {
        if (!value) throw new GameTestException(description);
    }
}
