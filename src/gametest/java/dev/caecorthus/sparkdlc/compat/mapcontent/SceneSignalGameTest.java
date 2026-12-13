package dev.caecorthus.sparkdlc.compat.mapcontent;

import com.mojang.authlib.GameProfile;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtList;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.PacketCallbacks;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.SyncedClientOptions;
import net.minecraft.server.network.ConnectedClientData;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;

public final class SceneSignalGameTest implements FabricGameTest {
    private static NbtCompound marker(String condition, String action, int value) {
        var tag = new NbtCompound();
        var state = new NbtCompound();
        state.putString("Name", "starrailexpress:entity_interaction_block");
        tag.put("state", state);
        var e = new NbtCompound();
        tag.put("originalEntity", e);
        var rule = new NbtCompound();
        rule.putString("Type", condition);
        var when = new NbtList();
        when.add(rule);
        e.put("Conditions", when);
        var effect = new NbtCompound();
        effect.putString("Type", action);
        effect.putDouble("Value", value);
        var actions = new NbtList();
        actions.add(effect);
        e.put("Actions", actions);
        e.putInt("CooldownTicks", 40);
        return tag;
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "scene_signal")
    public void teleportAndBlackoutOnlyAffectMarkedBlocks(TestContext ctx) {
        var world = ctx.getWorld();
        var game = GameWorldComponent.KEY.get(world);
        var previous = game.getGameStatus();
        var player = new ServerPlayerEntity(world.getServer(), world, new GameProfile(UUID.randomUUID(), "scene-check"),
                SyncedClientOptions.createDefault());
        new ServerPlayNetworkHandler(world.getServer(), new ClientConnection(NetworkSide.CLIENTBOUND), player,
                ConnectedClientData.createDefault(player.getGameProfile(), false)) {
            @Override public void send(Packet<?> packet, PacketCallbacks cb) { }
        };
        world.onPlayerConnected(player);
        BlockPos from = ctx.getAbsolutePos(new BlockPos(1, 2, 1));
        BlockPos to = from.east(3), lamp = from.south(2);
        var exit = marker("", "", 0);
        exit.getCompound("originalEntity").putBoolean("IsTeleportPoint", true);
        exit.getCompound("originalEntity").putInt("TeleportPointId", 1);
        var interaction = net.minecraft.registry.Registries.BLOCK.get(net.minecraft.util.Identifier.of("starrailexpress:entity_interaction_block"));
        var powered = net.minecraft.state.property.Properties.POWERED;
        var signals = new SceneSignals(world, Map.of(from, marker("PASS_THROUGH", "TELEPORT", 1),
                to, exit, lamp, marker("IS_BLACKOUT", "OUTPUT_REDSTONE", 15)));
        try {
            for (var pos : List.of(from, to, lamp)) {
                world.setBlockState(pos.down(), Blocks.STONE.getDefaultState());
                world.setBlockState(pos, interaction.getDefaultState());
            }
            game.addRole(player.getUuid(), WatheRoles.CIVILIAN);
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            player.setPosition(from.toBottomCenterPos());
            world.setBlockState(to.up(), Blocks.STONE.getDefaultState());
            signals.tick(List.of(player));
            ctx.assertTrue(player.getBlockPos().equals(from), "teleported into a blocked exit");
            world.setBlockState(to.up(), Blocks.AIR.getDefaultState());
            signals.tick(List.of(player));
            ctx.assertTrue(player.getBlockPos().equals(to), "numbered exit was ignored");
            player.setPosition(from.toBottomCenterPos());
            signals.tick(List.of(player));
            ctx.assertTrue(player.getBlockPos().equals(from), "cooldown was ignored");
            signals.updatePower(true);
            ctx.assertTrue(world.getBlockState(lamp).isOf(interaction) && world.getBlockState(lamp).get(powered), "original block did not output blackout signal");
            signals.updatePower(false);
            ctx.assertTrue(world.getBlockState(lamp).isOf(interaction) && !world.getBlockState(lamp).get(powered), "original signal remained on or block changed");
            signals.updatePower(true);
        } finally {
            signals.close();
            game.getRoles().remove(player.getUuid());
            game.setGameStatus(previous);
            world.removePlayer(player, Entity.RemovalReason.DISCARDED);
        }
        ctx.assertTrue(world.getBlockState(lamp).isOf(interaction) && !world.getBlockState(lamp).get(powered), "round leaked output or replaced the original block");
        ctx.complete();
    }
}
