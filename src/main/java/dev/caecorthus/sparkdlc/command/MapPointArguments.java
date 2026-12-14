package dev.caecorthus.sparkdlc.command;

import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import dev.caecorthus.sparkdlc.gamemode.teamfight.TeamFightMapComponent;
import dev.caecorthus.sparkdlc.gamemode.teamfight.TeamFightMapPoints;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.text.Text;
import net.minecraft.util.math.Vec3d;

import java.util.Locale;

/**
 * What the set-up commands of the team modes share when an administrator names a point of a map
 * ({@link TeamFightCommand}, {@link DemolitionCommand}): the optional {@code [x] [y] [z]} arguments, the move of the
 * point into the play area ({@link TeamFightMapPoints}), and how a point is written in feedback. Each command keeps
 * its own tree, storage and messages.
 * 各团队模式的设置命令（{@link TeamFightCommand}、{@link DemolitionCommand}）在管理员指定地图上的点时共用的部分：可省略的
 * {@code [x] [y] [z]} 参数、把点换算进游玩区域（{@link TeamFightMapPoints}），以及反馈中点的写法。命令树、存储与提示文本仍各归各的命令。
 */
final class MapPointArguments {
    // The key keeps the name it was published under; the message is the same for every team mode.
    // 语言键沿用发布时的名字；各团队模式的这条提示相同。
    static final DynamicCommandExceptionType OUTSIDE_PLAY_AREA = new DynamicCommandExceptionType(
            point -> Text.translatableWithFallback("commands.sparkdlc.teamfight.outside",
                    "%s is not in this map's play area, reset template or ready area, so it would be outside the "
                            + "round; stand where the point should be, or name coordinates inside one of them", point));

    private MapPointArguments() {
    }

    /**
     * The spawn point an administrator gave, in play-area coordinates, facing as they face. {@code given}: how many
     * of the arguments {@code x}, {@code y}, {@code z} were typed; the rest is where the source stands. A point
     * given in the reset template or the ready area is moved to where it is during a round, and one that is in none
     * of them is refused.
     * 管理员给出的出生点，以游玩区域坐标表示，朝向取其朝向。{@code given}：输入了 {@code x}、{@code y}、{@code z} 中的前几个；
     * 其余取命令源所在位置。在重置模板或准备区域中给出的点被换算到对局时的位置，不在任何区域内的点被拒绝。
     */
    static Resolved spawnPoint(CommandContext<ServerCommandSource> context, int given) throws CommandSyntaxException {
        ServerCommandSource source = context.getSource();
        Vec3d at = source.getPosition();
        double x = given >= 1 ? DoubleArgumentType.getDouble(context, "x") : at.x;
        double y = given >= 2 ? DoubleArgumentType.getDouble(context, "y") : at.y;
        double z = given >= 3 ? DoubleArgumentType.getDouble(context, "z") : at.z;
        TeamFightMapPoints.Resolved resolved = TeamFightMapPoints.resolve(source.getWorld(), new Vec3d(x, y, z),
                false);
        if (resolved == null) {
            throw OUTSIDE_PLAY_AREA.create(number(x) + ", " + number(y) + ", " + number(z));
        }
        Vec3d point = resolved.point();
        // Vec2f rotation of a command source: x is the pitch, y the yaw. / 命令源的 Vec2f 朝向：x 为俯仰，y 为偏航。
        return new Resolved(new TeamFightMapComponent.SpawnPoint(point.x, point.y, point.z,
                source.getRotation().y, source.getRotation().x), resolved.origin());
    }

    /** A spawn point in play-area coordinates, and where the administrator gave it. / 游玩区域坐标下的出生点及管理员给出它时所在的区域。 */
    record Resolved(TeamFightMapComponent.SpawnPoint point, TeamFightMapPoints.Origin origin) {
    }

    // The lang key suffix and English tail that say a point was moved into the play area.
    // 说明某个点已被换算进游玩区域的语言键后缀与英文尾句。
    static String suffix(TeamFightMapPoints.Origin origin) {
        return switch (origin) {
            case PLAY_AREA -> "";
            case TEMPLATE -> ".from_template";
            case READY_AREA -> ".from_ready";
        };
    }

    static String fallbackSuffix(TeamFightMapPoints.Origin origin) {
        return switch (origin) {
            case PLAY_AREA -> "";
            case TEMPLATE -> " (given in the reset template, moved to the play area)";
            case READY_AREA -> " (given in the ready area, moved to the play area)";
        };
    }

    static String number(double value) {
        return String.format(Locale.ROOT, "%.1f", value);
    }
}
