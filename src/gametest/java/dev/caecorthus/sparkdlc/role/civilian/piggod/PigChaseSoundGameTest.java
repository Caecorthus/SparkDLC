package dev.caecorthus.sparkdlc.role.civilian.piggod;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.SparkDlcSounds;
import dev.caecorthus.sparkdlc.component.WitchPlayerComponent;
import dev.caecorthus.sparkdlc.skill.api.WitchSkillRegistry;
import dev.caecorthus.sparkdlc.skill.api.WitchSkillUseContext;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.Entity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.PacketCallbacks;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.SyncedClientOptions;
import net.minecraft.network.packet.s2c.play.PlaySoundS2CPacket;
import net.minecraft.network.packet.s2c.play.StopSoundS2CPacket;
import net.minecraft.server.PlayerManager;
import net.minecraft.server.network.ConnectedClientData;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Track the actual play/stop sequence at a distant listener. / 记录远处听众实际收到的播放与停止包顺序。 */
public final class PigChaseSoundGameTest implements FabricGameTest {
    @GameTest(templateName = EMPTY_STRUCTURE)
    @SuppressWarnings("unchecked")
    public void overlappingChasesShareOneTrack(TestContext test) throws ReflectiveOperationException {
        ServerWorld world = test.getWorld();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        NbtCompound saved = new NbtCompound();
        game.writeToNbt(saved, world.getRegistryManager());
        // These connections skip login. Populate the UUID lookup used to stop the music.
        // 测试连接没有登录过程，手动填充停播时使用的在线 UUID 索引。
        var field = PlayerManager.class.getDeclaredField("playerMap");
        field.setAccessible(true);
        var online = (Map<UUID, ServerPlayerEntity>) field.get(world.getServer().getPlayerManager());
        Ear first = new Ear(world, "first");
        Ear second = new Ear(world, "second");
        Ear far = new Ear(world, "far");
        List<Ear> players = List.of(first, second, far);
        try {
            for (Ear ear : players) {
                var player = ear.getPlayer();
                player.setPosition(test.getAbsolutePos(new BlockPos(ear == far ? 64 : 1, 4, 1)).toCenterPos());
                world.onPlayerConnected(player);
                online.put(player.getUuid(), player);
            }
            game.addRole(first.getPlayer(), SparkDlcRoles.pigGod());
            game.addRole(second.getPlayer(), SparkDlcRoles.pigGod());
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            first.cast(test, world, game);
            test.assertEquals("P", far.track, "the first cast reaches a bystander beyond 16 blocks");
            second.cast(test, world, game);
            test.assertEquals("PSP", far.track, "restart without layering the two clips");
            PigGodChaseRuntime.clear(first.getPlayer(), WitchPlayerComponent.KEY.get(first.getPlayer()));
            test.assertEquals("PSP", far.track, "the first chase cannot silence the second");
            PigGodSkillService.disconnect(second.getPlayer());
            test.assertEquals("PSPS", far.track, "disconnecting the last caster stops the track");
        } finally {
            for (Ear ear : players) {
                var player = ear.getPlayer();
                PigGodChaseRuntime.clear(player, WitchPlayerComponent.KEY.get(player));
                online.remove(player.getUuid());
                world.removePlayer(player, Entity.RemovalReason.DISCARDED);
            }
            game.readFromNbt(saved, world.getRegistryManager());
        }
        test.complete();
    }

    private static final class Ear extends ServerPlayNetworkHandler {
        String track = "";

        Ear(ServerWorld world, String name) {
            this(new ServerPlayerEntity(world.getServer(), world, new GameProfile(UUID.randomUUID(), name),
                    SyncedClientOptions.createDefault()));
        }

        private Ear(ServerPlayerEntity player) {
            super(player.getServer(), new ClientConnection(NetworkSide.CLIENTBOUND), player,
                    ConnectedClientData.createDefault(player.getGameProfile(), false));
        }

        void cast(TestContext test, ServerWorld world, GameWorldComponent game) {
            PlayerShopComponent.KEY.get(getPlayer()).setBalance(PigGodRules.COIN_COST);
            var result = PigGodSkillService.use(new WitchSkillUseContext(world, game, getPlayer(),
                    SparkDlcRoles.pigGod(), WitchSkillRegistry.get(PigGodRules.PIG_CHASE_ID), null));
            test.assertTrue(result.accepted(), "the chase starts");
        }

        @Override
        public void send(Packet<?> packet, @Nullable PacketCallbacks callbacks) {
            if (packet instanceof PlaySoundS2CPacket play && play.getCategory() == SoundCategory.PLAYERS
                    && play.getSound().value() == SparkDlcSounds.PIG_CHASE) {
                track += "P";
            } else if (packet instanceof StopSoundS2CPacket stop && stop.getCategory() == SoundCategory.PLAYERS
                    && SparkDlcSounds.PIG_CHASE_ID.equals(stop.getSoundId())) {
                track += "S";
            }
        }
    }
}
