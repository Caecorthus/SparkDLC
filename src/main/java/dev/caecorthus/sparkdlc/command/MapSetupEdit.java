package dev.caecorthus.sparkdlc.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import dev.caecorthus.sparkdlc.round.mapreset.api.MapEditScreenEdits;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapEdits;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.world.ServerWorld;

/**
 * A command branch that changes the set-up a map keeps in a world component of the world it is run in (the team
 * fight's spawn points, team limit and zone centre, the demolition mode's spawn points and attacking team, the
 * Rain-Prayer Village mode's soul count, spawn points, altar and keepsake places: {@link TeamFightCommand},
 * {@link DemolitionCommand}, {@link RainVillageCommand}). A Wathe map is a dimension, and the map editor's mounted
 * editing copy of a map is a world of its own whose components are saved with the copy's draft, so there such a
 * branch is an edit of the map exactly as a block write is:
 * <ul>
 *     <li>after it ran, the copy counts as changed ({@link SlimeMapEdits#markWorldChanged}). The editor knows of
 *     unsaved work only through that counter: without it a command that was the only edit left the copy looking
 *     saved, and closing or unloading the copy dropped the change without a word;</li>
 *     <li>while the copy is frozen for a reset to the published map ({@link SlimeMapEdits#resetFrozen}) it is
 *     refused, as block writes and interactions are: the world it would write is about to be replaced.</li>
 * </ul>
 * In every other world (the lobby, a legacy map dimension, a match copy) both calls answer "not an editing copy"
 * and the branch is the bare command. A branch that fails throws before it changes anything, so nothing is
 * marked. Read-only branches (the bare command, {@code list}) are not wrapped.
 * Binding and unbinding a merchant ({@link MerchantCommand}) writes a mob of that world instead, and is wrapped alike.
 * <p>
 * 会改动地图保存在所在世界的世界组件中的设置的命令分支（团队战的出生点、队伍上限与缩圈圆心，爆破模式的出生点与进攻队伍、祈雨村模式的
 * 怨魂数、出生点、祭坛与信物位置：{@link TeamFightCommand}、{@link DemolitionCommand}、{@link RainVillageCommand}）。Wathe 的一张地图就是一个维度，而地图编辑器挂载的编辑副本是一个独立的
 * 世界，它的组件随副本的草稿一起保存，因此在副本里这样的分支与方块写入一样是对地图的一次编辑：
 * <ul>
 *     <li>执行之后副本记为已改动（{@link SlimeMapEdits#markWorldChanged}）。编辑器只通过这个计数得知有未保存的内容：缺了它，
 *     只执行过一条命令的副本看上去是已保存的，关闭或卸载副本时改动会被悄悄丢弃；</li>
 *     <li>副本为重置到已发布内容而冻结期间（{@link SlimeMapEdits#resetFrozen}）拒绝执行，与方块写入和交互一致：它要写入的世界
 *     即将被替换。</li>
 * </ul>
 * 在其他任何世界（大厅、旧版地图维度、对局副本）这两个调用的答案都是“不是编辑副本”，分支就是原本的命令。失败的分支在改动任何
 * 内容之前就已抛出，因此不会被记为已改动。只读分支（无参数、{@code list}）不包装。
 * 绑定与解除绑定商人（{@link MerchantCommand}）写入的是该世界中的生物，同样如此包装。
 */
final class MapSetupEdit {
    static final SimpleCommandExceptionType RESET_FROZEN =
            new SimpleCommandExceptionType(MapEditScreenEdits.RESET_FROZEN);

    private MapSetupEdit() {
    }

    /** {@code edit} as an edit of the map it is run in. / 把 {@code edit} 作为对其所在地图的一次编辑来执行。 */
    static Command<ServerCommandSource> of(Command<ServerCommandSource> edit) {
        return context -> {
            ServerWorld world = context.getSource().getWorld();
            requireNotFrozen(world);
            int result = edit.run(context);
            SlimeMapEdits.markWorldChanged(world);
            return result;
        };
    }

    /** Refuses the command while {@code world} is frozen for a reset. / {@code world} 为重置而冻结期间拒绝命令。 */
    static void requireNotFrozen(ServerWorld world) throws CommandSyntaxException {
        if (SlimeMapEdits.resetFrozen(world)) {
            throw RESET_FROZEN.create();
        }
    }
}
