package dev.caecorthus.sparkdlc.mapedit;

import java.util.Locale;
import java.util.Set;

/**
 * The typed commands that cannot change a map. Every other command an editor runs inside an editing copy counts as
 * unsaved work: a command may change blocks, entities, block entity data, containers or the spawn point, and nothing
 * but the command itself knows which. The answer is read from the command's root literal, so a command wrapped in
 * {@code /execute} always counts.
 * <p>
 * The one entry under the {@code /sparkdlc} root is the editor's own tool toggle ({@code /sparkdlc map edit},
 * {@link MapEditCommand}), which only hands out or takes back the editing tools. The {@code map} subcommand was added
 * after 2.0.1 and never had a colon root, so there is no older spelling of it.
 * <p>
 * 不可能改动地图的输入命令。编辑者在编辑副本内执行的其他任何命令都计为未保存工作：命令可能改动方块、实体、方块实体数据、容器或
 * 出生点，而只有命令自己知道改了哪一样。判断依据是命令的根字面量，因此包在 {@code /execute} 里的命令一律计入。
 * <p>
 * {@code /sparkdlc} 根下唯一的条目是编辑器自己的工具开关（{@code /sparkdlc map edit}，{@link MapEditCommand}），它只发放或
 * 收回编辑工具。{@code map} 子命令是 2.0.1 之后才加入的，从未有过冒号根写法，因此不存在更早的拼写。
 */
public final class MapNeutralCommands {
    /** Vanilla roots that move, message or inform a player. / 只移动玩家、发消息或给出信息的原版根命令。 */
    private static final Set<String> ROOTS = Set.of(
            "tp", "teleport", "gamemode", "spectate",
            "msg", "tell", "w", "me", "say", "teammsg", "tm",
            "help", "list", "seed", "locate");
    /** The roots among them that can also move a non-player entity. / 其中也能移动非玩家实体的根命令。 */
    private static final Set<String> MOVERS = Set.of("tp", "teleport");
    private static final String SPARKDLC_ROOT = "sparkdlc";
    private static final String MAP = "map";
    private static final String EDIT = "edit";
    private static final Set<String> EDIT_MODES = Set.of("on", "off");

    private MapNeutralCommands() {
    }

    /**
     * Whether the command, as typed (with or without the leading slash), may change the map it runs in.
     * 输入的命令（带或不带开头的斜杠）是否可能改动其所在的地图。
     */
    public static boolean mayChangeMap(String command) {
        String text = command.strip();
        if (text.startsWith("/")) text = text.substring(1).stripLeading();
        if (text.isEmpty()) return false;
        String[] tokens = text.split("\\s+");
        String root = tokens[0].toLowerCase(Locale.ROOT);
        if (ROOTS.contains(root)) {
            // Teleporting entities (an armor stand set in place with @e or @n) is a map edit; moving players is not.
            // 传送实体（用 @e 或 @n 把盔甲架摆到位）是地图编辑；移动玩家不是。
            return MOVERS.contains(root) && (text.contains("@e") || text.contains("@n"));
        }
        return !isToolToggle(root, tokens);
    }

    /** {@code sparkdlc map edit}, alone or followed by {@code on} / {@code off}. / {@code sparkdlc map edit}，单独或后接 {@code on}／{@code off}。 */
    private static boolean isToolToggle(String root, String[] tokens) {
        if (!SPARKDLC_ROOT.equals(root) || tokens.length < 3 || tokens.length > 4) return false;
        if (!MAP.equals(tokens[1]) || !EDIT.equals(tokens[2])) return false;
        return tokens.length == 3 || EDIT_MODES.contains(tokens[3]);
    }
}
