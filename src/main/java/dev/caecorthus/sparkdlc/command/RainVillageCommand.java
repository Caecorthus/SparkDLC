package dev.caecorthus.sparkdlc.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.tree.LiteralCommandNode;
import dev.caecorthus.sparkdlc.gamemode.rainvillage.RainVillageMapComponent;
import dev.caecorthus.sparkdlc.gamemode.rainvillage.RainVillageRules;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.text.Text;

/**
 * {@code /sparkdlc rainVillage} (administrators; owner 2026-12-13): the set-up of the Rain-Prayer Village mode
 * ({@code gamemode.rainvillage}) on the map the command is run in (a Wathe map is a dimension).
 * <ul>
 *     <li>no argument: what is set up here.</li>
 *     <li>{@code souls <count>}: how many Vengeful Souls a round here has, from the next round on; a round with too
 *     few players for it keeps at least one Operator ({@link RainVillageRules#soulCount}).</li>
 *     <li>{@code souls auto}: back to the default, one player in {@link RainVillageRules#SOUL_DIVISOR}.</li>
 * </ul>
 * Both branches that change the set-up ({@code souls <count>}, {@code souls auto}) are a {@link MapSetupEdit}: run in
 * the map editor's editing copy they are an edit of the map (the copy counts as changed, and they are refused while
 * the copy is frozen for a reset), as the set-up commands of the team fight and the demolition mode are.
 * A new command: it never had another spelling, so the legacy layer knows nothing of it.
 * <p>
 * {@code /sparkdlc rainVillage}（管理员；所有者 2026-12-13）：祈雨村模式（{@code gamemode.rainvillage}）在执行命令时所在地图上的
 * 设置（一张 Wathe 地图就是一个维度）。
 * <ul>
 *     <li>无参数：显示此处的设置。</li>
 *     <li>{@code souls <count>}：此地图一局有多少名怨魂，自下一局起生效；玩家不足时对局至少保留一名干员
 *     （{@link RainVillageRules#soulCount}）。</li>
 *     <li>{@code souls auto}：恢复默认，每 {@link RainVillageRules#SOUL_DIVISOR} 名玩家一名怨魂。</li>
 * </ul>
 * 改动设置的两个分支（{@code souls <count>}、{@code souls auto}）都是 {@link MapSetupEdit}：在地图编辑器的编辑副本里执行时，
 * 它是对地图的一次编辑（副本记为已改动，副本为重置而冻结时拒绝执行），与团队战和爆破模式的设置指令一致。
 * 这是一条新命令：它从未有过别的写法，因此兼容层对它一无所知。
 */
public final class RainVillageCommand {
    private static final String KEY_PREFIX = "commands.sparkdlc.rain_village.";

    private RainVillageCommand() {
    }

    public static void register(LiteralCommandNode<ServerCommandSource> sparkdlc) {
        sparkdlc.addChild(CommandManager.literal("rainVillage")
                .requires(SparkDlcPermissions.admin())
                .executes(context -> info(context.getSource()))
                .then(CommandManager.literal("souls")
                        .then(CommandManager.argument("count", IntegerArgumentType.integer(1))
                                .executes(MapSetupEdit.of(RainVillageCommand::setSouls)))
                        .then(CommandManager.literal("auto")
                                .executes(MapSetupEdit.of(context -> clearSouls(context.getSource()))))).build());
    }

    private static int info(ServerCommandSource source) {
        int souls = map(source).souls();
        if (souls == RainVillageRules.AUTO_SOULS) {
            source.sendFeedback(() -> Text.translatableWithFallback(KEY_PREFIX + "info.souls.auto",
                    "Rain-Prayer Village on this map: one player in %s is a Vengeful Soul, at least one",
                    RainVillageRules.SOUL_DIVISOR), false);
        } else {
            source.sendFeedback(() -> Text.translatableWithFallback(KEY_PREFIX + "info.souls",
                    "Rain-Prayer Village on this map: %s Vengeful Souls a round (at least one Operator is kept)",
                    souls), false);
        }
        return Command.SINGLE_SUCCESS;
    }

    private static int setSouls(CommandContext<ServerCommandSource> context) {
        ServerCommandSource source = context.getSource();
        int count = IntegerArgumentType.getInteger(context, "count");
        map(source).setSouls(count);
        source.sendFeedback(() -> Text.translatableWithFallback(KEY_PREFIX + "souls.set",
                "A Rain-Prayer Village round on this map has %s Vengeful Souls (from the next round on)", count),
                true);
        return count;
    }

    private static int clearSouls(ServerCommandSource source) {
        map(source).setSouls(RainVillageRules.AUTO_SOULS);
        source.sendFeedback(() -> Text.translatableWithFallback(KEY_PREFIX + "souls.auto",
                "A Rain-Prayer Village round on this map has one Vengeful Soul in %s players again, at least one",
                RainVillageRules.SOUL_DIVISOR), true);
        return Command.SINGLE_SUCCESS;
    }

    private static RainVillageMapComponent map(ServerCommandSource source) {
        return RainVillageMapComponent.KEY.get(source.getWorld());
    }
}
