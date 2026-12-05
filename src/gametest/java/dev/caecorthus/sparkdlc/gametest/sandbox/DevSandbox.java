package dev.caecorthus.sparkdlc.gametest.sandbox;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.role.civilian.usec.UsecRules;
import dev.doctor4t.wathe.api.GameMode;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheGameModes;
import dev.doctor4t.wathe.api.WatheMapEffects;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.GameTimeComponent;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.MapVariablesWorldComponent;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Box;

import java.util.List;

/**
 * Dev-only interactive sandbox, loaded only by {@code ./gradlew runSandbox} ({@code -Dsparkdlc.sandbox=true}); the game
 * tests and the audits never register it. {@code /sandbox round [role]} fakes a running murder round on the integrated
 * server for the caller alone, as the HUD snapshot harness does: Wathe's murder mode needs several players and a map,
 * so a stand-in mode with the same id and an empty loop runs instead (no win check, no time-out). Health mode is
 * switched on, so the body conditions tick. The default role is USEC, with its rifle and magazines.
 * {@code /sandbox stop} ends it.
 * 仅供开发的交互式沙盒，只由 {@code ./gradlew runSandbox}（{@code -Dsparkdlc.sandbox=true}）加载；游戏测试与启动检查从不注册它。
 * {@code /sandbox round [role]} 像 HUD 截图工具那样，在内置服务器上只为执行者伪造一局进行中的谋杀对局：Wathe 的谋杀模式需要多名
 * 玩家与地图，因此改用 id 相同、循环为空的替身模式（不判胜负、不超时）。会开启血量模式，使伤病状态生效。默认身份为 USEC，附带
 * 步枪与弹匣。{@code /sandbox stop} 结束对局。
 */
public final class DevSandbox implements ModInitializer {
    private static final DynamicCommandExceptionType UNKNOWN_ROLE = new DynamicCommandExceptionType(
            id -> Text.literal("Unknown role: " + id));

    /** Wathe's murder mode on the server only, same id, nothing in the loop. / 仅服务端的谋杀模式替身。 */
    private static final GameMode MAPLESS_MURDER = new GameMode(WatheGameModes.MURDER_ID,
            WatheGameModes.MURDER.defaultStartTime, 1) {
        @Override
        public void tickServerGameLoop(ServerWorld world, GameWorldComponent game) {
        }

        @Override
        public void initializeGame(ServerWorld world, GameWorldComponent game, List<ServerPlayerEntity> players) {
        }
    };

    @Override
    public void onInitialize() {
        if (!Boolean.getBoolean("sparkdlc.sandbox")) {
            return;
        }
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                dispatcher.register(CommandManager.literal("sandbox")
                        .requires(source -> source.hasPermissionLevel(2))
                        .then(CommandManager.literal("round")
                                .executes(context -> round(context.getSource(), UsecRules.ROLE_ID))
                                .then(CommandManager.argument("role", StringArgumentType.greedyString())
                                        .executes(context -> round(context.getSource(),
                                                Identifier.of(StringArgumentType.getString(context, "role"))))))
                        .then(CommandManager.literal("stop")
                                .executes(context -> stop(context.getSource())))));
    }

    private static int round(ServerCommandSource source, Identifier roleId) throws CommandSyntaxException {
        ServerPlayerEntity player = source.getPlayerOrThrow();
        Role role = WatheRoles.getRole(roleId);
        if (role == null) {
            throw UNKNOWN_ROLE.create(roleId);
        }
        startRound(player, role, roleId);
        source.sendFeedback(() -> Text.literal("Sandbox round running as " + roleId
                + ", health mode on. Tremor: /effect give @s sparkdlc:fear infinite"), false);
        return 1;
    }

    /**
     * Fakes the round for {@code player} alone as {@code role}; server thread. Also used by {@code DevSandboxClient}
     * when it opens the sandbox world. / 为 {@code player} 单独以 {@code role} 伪造对局；服务器线程。
     * {@code DevSandboxClient} 打开沙盒世界时也会调用。
     */
    static void startRound(ServerPlayerEntity player, Role role, Identifier roleId) {
        ServerWorld world = player.getServerWorld();
        HealthModeComponent.KEY.get(world.getServer().getScoreboard()).setEnabled(true);
        MapVariablesWorldComponent.KEY.get(world).setPlayArea(new Box(
                player.getX() - 512.0, world.getBottomY() - 256.0, player.getZ() - 512.0,
                player.getX() + 512.0, world.getTopY() + 256.0, player.getZ() + 512.0));
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        game.clearRoleMap();
        game.setMapEffect(WatheMapEffects.GENERIC);
        game.setGameMode(MAPLESS_MURDER);
        game.setFade(0);
        game.getRoles().clear();
        game.addRole(player, role);
        GameTimeComponent.KEY.get(world).setTime(20 * 60 * 60);
        player.changeGameMode(net.minecraft.world.GameMode.ADVENTURE);
        game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
        game.sync();
        if (roleId.equals(UsecRules.ROLE_ID)) {
            player.giveItemStack(new ItemStack(Registries.ITEM.get(SparkDlcItems.USEC_RIFLE_ID)));
            player.giveItemStack(new ItemStack(Registries.ITEM.get(SparkDlcItems.USEC_MAGAZINE_ID), 4));
        }
    }

    private static int stop(ServerCommandSource source) {
        ServerWorld world = source.getWorld();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
        game.clearRoleMap();
        game.sync();
        source.sendFeedback(() -> Text.literal("Sandbox round stopped."), false);
        return 1;
    }
}
