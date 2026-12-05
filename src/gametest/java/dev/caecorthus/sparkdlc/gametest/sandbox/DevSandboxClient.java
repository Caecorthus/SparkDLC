package dev.caecorthus.sparkdlc.gametest.sandbox;

import dev.caecorthus.sparkdlc.health.condition.BodyConditionEffects;
import dev.caecorthus.sparkdlc.role.civilian.usec.UsecRules;
import dev.doctor4t.wathe.api.WatheRoles;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.registry.DynamicRegistryManager;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.resource.DataConfiguration;
import net.minecraft.server.integrated.IntegratedServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.Difficulty;
import net.minecraft.world.GameMode;
import net.minecraft.world.GameRules;
import net.minecraft.world.dimension.DimensionOptionsRegistryHolder;
import net.minecraft.world.gen.FlatLevelGeneratorPresets;
import net.minecraft.world.gen.GeneratorOptions;
import net.minecraft.world.gen.WorldPresets;
import net.minecraft.world.gen.chunk.FlatChunkGenerator;
import net.minecraft.world.gen.chunk.FlatChunkGeneratorConfig;
import net.minecraft.world.level.LevelInfo;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.stream.Stream;

/**
 * Client half of the dev sandbox ({@code ./gradlew runSandbox} only): at the first title screen it deletes the
 * previous sandbox save, creates a fresh superflat world (cheats on, noon, no mobs) through the same call the snapshot
 * harness uses, and once joined builds a shooting range to the north (a wool target wall at 40 blocks and coloured
 * posts at 20, 60 and 100), fakes the round as USEC with the rifle ({@link DevSandbox#startRound}) and gives Fear, so
 * Tremor is on from the start.
 * 开发沙盒的客户端部分（仅 {@code ./gradlew runSandbox}）：在第一次出现标题界面时删除上一次的沙盒存档，用与截图工具相同的调用创建
 * 一个全新的超平坦世界（开启作弊、正午、无生物）；进入后在北面搭一个靶场（40 格处的羊毛靶墙，以及 20、60、100 格处的彩色标柱），
 * 以 USEC 身份并带步枪伪造对局（{@link DevSandbox#startRound}），再给予恐惧，使战栗从一开始就生效。
 */
public final class DevSandboxClient implements ClientModInitializer {
    private static final String WORLD_NAME = "sandbox";

    private enum Phase { TITLE, JOINING, DONE }

    private Phase phase = Phase.TITLE;
    /** Only with {@code -PsandboxTaczCheck}. / 仅在 {@code -PsandboxTaczCheck} 时存在。 */
    private TaczSandboxCheck taczCheck;

    @Override
    public void onInitializeClient() {
        if (!Boolean.getBoolean("sparkdlc.sandbox")) {
            return;
        }
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
    }

    private void tick(MinecraftClient client) {
        switch (phase) {
            case TITLE -> {
                if (client.getOverlay() != null || !(client.currentScreen instanceof TitleScreen)) {
                    return;
                }
                phase = Phase.JOINING;
                deleteOldSave(client);
                createWorld(client);
            }
            case JOINING -> {
                IntegratedServer server = client.getServer();
                if (client.player == null || client.world == null || server == null
                        || server.getPlayerManager().getPlayerList().isEmpty() || client.currentScreen != null) {
                    return;
                }
                phase = Phase.DONE;
                server.execute(() -> setUp(server.getPlayerManager().getPlayerList().get(0)));
                taczCheck = TaczSandboxCheck.createIfRequested(client);
            }
            case DONE -> {
                if (taczCheck != null) {
                    taczCheck.tick();
                }
            }
        }
    }

    private static void deleteOldSave(MinecraftClient client) {
        Path save = client.runDirectory.toPath().resolve("saves").resolve(WORLD_NAME);
        if (!Files.isDirectory(save)) {
            return;
        }
        try (Stream<Path> paths = Files.walk(save)) {
            paths.sorted(Comparator.reverseOrder()).forEach(path -> path.toFile().delete());
        } catch (IOException ignored) {
            // A leftover save only means the world gets a suffixed folder name. / 残留存档只会让新世界的文件夹名带后缀。
        }
    }

    private static void createWorld(MinecraftClient client) {
        GameRules rules = new GameRules();
        rules.get(GameRules.DO_DAYLIGHT_CYCLE).set(false, null);
        rules.get(GameRules.DO_WEATHER_CYCLE).set(false, null);
        rules.get(GameRules.DO_MOB_SPAWNING).set(false, null);
        LevelInfo level = new LevelInfo(WORLD_NAME, GameMode.CREATIVE, false, Difficulty.PEACEFUL, true, rules,
                DataConfiguration.SAFE_MODE);
        client.createIntegratedServerLoader().createAndStart(WORLD_NAME, level,
                new GeneratorOptions(0L, false, false), DevSandboxClient::flatDimensions, client.currentScreen);
    }

    private static DimensionOptionsRegistryHolder flatDimensions(DynamicRegistryManager registries) {
        FlatChunkGeneratorConfig flat = registries.get(RegistryKeys.FLAT_LEVEL_GENERATOR_PRESET)
                .entryOf(FlatLevelGeneratorPresets.CLASSIC_FLAT).value().settings();
        return registries.get(RegistryKeys.WORLD_PRESET).entryOf(WorldPresets.FLAT).value()
                .createDimensionsRegistryHolder().with(registries, new FlatChunkGenerator(flat));
    }

    /** Server thread: range, round, Fear. / 服务器线程：靶场、对局、恐惧。 */
    private static void setUp(ServerPlayerEntity player) {
        ServerWorld world = player.getServerWorld();
        world.setTimeOfDay(6000L);
        BlockPos origin = player.getBlockPos();
        int floor = origin.getY();
        buildRange(world, origin.getX(), floor, origin.getZ());
        player.teleport(world, origin.getX() + 0.5, floor, origin.getZ() + 0.5, 180.0F, 0.0F);
        DevSandbox.startRound(player, WatheRoles.getRole(UsecRules.ROLE_ID), UsecRules.ROLE_ID);
        player.addStatusEffect(new StatusEffectInstance(BodyConditionEffects.fear(),
                StatusEffectInstance.INFINITE, 0, false, false, true));
        player.sendMessage(Text.literal("Sandbox ready: USEC with the AXMC, health mode on, Fear given (Tremor "
                + "follows). Targets to the north at 20 / 40 / 60 / 100 blocks. Raise the rifle to scope. "
                + "/effect clear @s sparkdlc:fear to compare, /sandbox round to reset."), false);
    }

    /** North is -Z; the player faces it (yaw 180). / 北为 -Z；玩家面朝北（偏航 180）。 */
    private static void buildRange(ServerWorld world, int x, int floor, int z) {
        // Target wall at 40 blocks: a 15 x 11 checkerboard with a red centre cross. / 40 格处的靶墙：15 x 11 棋盘格，中心红十字。
        for (int dx = -7; dx <= 7; dx++) {
            for (int dy = 0; dy <= 10; dy++) {
                Block block = (dx + dy) % 2 == 0 ? Blocks.WHITE_WOOL : Blocks.BLACK_WOOL;
                if (dx == 0 || dy == 5) {
                    block = Blocks.RED_WOOL;
                }
                world.setBlockState(new BlockPos(x + dx, floor + dy, z - 40), block.getDefaultState());
            }
        }
        post(world, x, floor, z - 20, Blocks.LIME_WOOL, 3);
        post(world, x + 4, floor, z - 60, Blocks.YELLOW_WOOL, 4);
        post(world, x - 4, floor, z - 100, Blocks.LIGHT_BLUE_WOOL, 6);
    }

    private static void post(ServerWorld world, int x, int floor, int z, Block block, int height) {
        for (int dy = 0; dy < height; dy++) {
            world.setBlockState(new BlockPos(x, floor + dy, z), block.getDefaultState());
        }
    }
}
