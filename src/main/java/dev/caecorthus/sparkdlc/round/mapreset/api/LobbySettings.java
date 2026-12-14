package dev.caecorthus.sparkdlc.round.mapreset.api;

import dev.caecorthus.sparkdlc.round.mapreset.slime.NativeSlimeWorld;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiConsumer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;

/**
 * A server-wide setting that is kept in a world component (the tablet's meeting chances, vote time and chat interval,
 * the Detective's suspect limit, which traits can be rolled and how likely a trait slot is). Since rounds run in match
 * copies, a world is no longer the server: every round has a copy of its own, built from the map's published template,
 * and the map editor mounts editing copies whose components are saved into the map. So such a setting has one home,
 * the shared lobby (the overworld):
 * <ul>
 *     <li>a command that changes it writes the lobby and, with it, where a round is ({@link #written every loaded
 *     world} for a setting that applies at once; for the trait pool only the world the command is run in), never an
 *     editing copy: written there it would be saved into the map without the editor showing an edit, and it is not
 *     the map's to keep;</li>
 *     <li>a command that reports it {@link #read reads} the world it is run in, or the lobby when that world is an
 *     editing copy;</li>
 *     <li>when a round starts, every setting {@link #carriedIntoMatch registered here} is copied from the lobby into
 *     the match copy, so a value in a template (older maps have one) never decides a round. Trait and role bans are
 *     carried by {@code mapedit.MapSelectionSettings}, which also applies the map's own choices.</li>
 * </ul>
 * A setting that is meant to belong to one world (the Witch faction's wraith settings, a map's set-up) is not one of
 * these.
 * <p>
 * 保存在世界组件里的全服设置（平板的会议次数、投票时间与聊天间隔，侦探的嫌疑人上限，可抽取的词条与词条槽概率）。对局改在对局副本里
 * 进行之后，一个世界不再等于整个服务器：每一局都有自己的副本，由地图已发布的模板建成；地图编辑器挂载的编辑副本，其组件会存进地图。
 * 因此这类设置只有一个归属——共享大厅（主世界）：
 * <ul>
 *     <li>修改它的命令写入大厅，并一并写入对局所在之处（立即生效的设置写入{@link #written 每个已加载的世界}；词条池只写入命令执行处
 *     所在的世界），绝不写入编辑副本：写在那里会在编辑器不显示任何改动的情况下
 *     存进地图，而它并不属于地图；</li>
 *     <li>查询它的命令{@link #read 读取}执行处所在的世界，该世界是编辑副本时读取大厅；</li>
 *     <li>开局时，{@link #carriedIntoMatch 在此注册}的每项设置都从大厅复制进对局副本，因此模板里的值（较早的地图里有）永远不会
 *     决定一局。词条与职业的禁用由 {@code mapedit.MapSelectionSettings} 带入，它还会套用地图自己的选择。</li>
 * </ul>
 * 本意就属于某一个世界的设置（魔女阵营的怨灵设置、地图的配置）不在此列。
 */
public final class LobbySettings {
    private static final List<BiConsumer<ServerWorld, ServerWorld>> CARRIED = new CopyOnWriteArrayList<>();

    private LobbySettings() {
    }

    /**
     * Registers the copy of one feature's server-wide settings from the lobby (first argument) into a match copy
     * (second), run on the server thread when a round is dispatched, before any player enters.
     * 注册某项功能的全服设置从大厅（第一个参数）到对局副本（第二个参数）的复制；在服务端线程上于对局派发时、玩家进入之前运行。
     */
    public static void carriedIntoMatch(BiConsumer<ServerWorld, ServerWorld> copy) {
        CARRIED.add(copy);
    }

    /** Called by the round start only. / 仅由开局流程调用。 */
    public static void carryIntoMatch(ServerWorld lobby, ServerWorld match) {
        for (BiConsumer<ServerWorld, ServerWorld> copy : CARRIED) {
            copy.accept(lobby, match);
        }
    }

    /**
     * The worlds a change of a server-wide setting is written to: the lobby and every other loaded world except the
     * map editor's editing copies, so a round that is running or about to start has the new value at once.
     * 全服设置的改动要写入的世界：大厅以及除地图编辑器的编辑副本之外的每个已加载世界，因此进行中或即将开始的对局立即得到新值。
     */
    public static List<ServerWorld> written(MinecraftServer server) {
        List<ServerWorld> worlds = new ArrayList<>();
        for (ServerWorld world : server.getWorlds()) {
            if (!editingCopy(world)) {
                worlds.add(world);
            }
        }
        return worlds;
    }

    /**
     * The world whose value a command run in {@code source} reports or changes on the spot: {@code source} itself,
     * or the lobby when {@code source} is an editing copy.
     * 在 {@code source} 中执行的命令所查询或就地修改的世界：{@code source} 本身；{@code source} 是编辑副本时为大厅。
     */
    public static ServerWorld read(ServerWorld source) {
        return editingCopy(source) ? source.getServer().getOverworld() : source;
    }

    /**
     * Every world the map editor made, not only the copy a session holds right now ({@code SlimeMapEdits.isEditingCopy}):
     * during a reset to the published map the replacement copy is in the server's world list for several ticks
     * before it becomes the session's, and the copy it replaces stays there until it is retired. Either would be
     * saved into the map.
     * 地图编辑器建立的每一个世界，而不只是某个会话此刻持有的副本（{@code SlimeMapEdits.isEditingCopy}）：重置到已发布内容期间，
     * 替换用的副本在成为会话的副本之前已在服务器的世界列表里存在若干 tick，被它替换的副本在退役之前也仍在其中。两者都会被存进地图。
     */
    private static boolean editingCopy(ServerWorld world) {
        NativeSlimeWorld copy = NativeSlimeWorld.find(world);
        return copy != null && copy.editor();
    }
}
