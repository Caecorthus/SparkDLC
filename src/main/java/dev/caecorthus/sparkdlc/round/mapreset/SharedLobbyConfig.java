package dev.caecorthus.sparkdlc.round.mapreset;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.mapedit.MapEditConfig;
import dev.caecorthus.sparkdlc.mapedit.MapEditValidation;
import dev.caecorthus.sparkdlc.mapedit.MapSelectionSettings;
import dev.doctor4t.wathe.cca.MapVariablesWorldComponent;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtSizeTracker;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.WorldSavePath;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

/**
 * Explicit public-lobby configuration, independent of every match template.
 *
 * <p>{@code sparkdlc/lobby.nbt} is the lobby's ready area and spawn. A world that has never had the file may come
 * from before the shared lobby: its overworld component then still holds the ready area and spawn the server has
 * been using. They are adopted once and written to the file, so the lobby keeps working across the update without
 * anyone opening the editor. What is adopted is a ready area somebody set, or Wathe's untouched default geometry
 * when the overworld is itself a registered map (the stock map really stands at those coordinates there). Untouched
 * defaults in an overworld that is no map describe nothing: there, and wherever the ready area is invalid, the lobby
 * starts as "not configured" and Wathe's default train geometry cannot start a round on a fresh server.
 * 显式的公共大厅配置，独立于每一张比赛模板。
 * {@code sparkdlc/lobby.nbt} 即大厅的准备区与出生点。从未有过这个文件的世界可能来自共享大厅之前：它的主世界组件此时仍保存着
 * 服务器一直在用的准备区与出生点。它们会被采用一次并写入文件，这样更新之后大厅无需任何人打开编辑器就能继续工作。
 * 被采用的是有人设置过的准备区，或者主世界本身是已注册地图时 Wathe 未改动的默认几何（原版地图在那里确实位于这些坐标）。
 * 主世界不是地图时，未改动的默认值不描述任何东西：这种情况以及准备区无效的情况下，大厅以“未配置”开始，
 * Wathe 默认的列车几何也就无法在新服务器上开局。
 */
public final class SharedLobbyConfig {
    public static final String FILE = "sparkdlc/lobby.nbt";

    private static final long READ_LIMIT = 1024 * 1024;
    private SharedLobbyConfig() { }

    public static void load(MinecraftServer server) {
        var world = server.getOverworld();
        var component = MapVariablesWorldComponent.KEY.get(world);
        var spawn = world.getSpawnPos();
        Path path = server.getSavePath(WorldSavePath.ROOT).resolve(FILE);
        LobbyRules.adopt(server, new NbtCompound());
        if (!Files.exists(path) && adoptLegacyLobby(server, component)) return;
        component.setReadyArea(new Box(0, 0, 0, 0, 0, 0));
        component.setSpawnPos(new MapVariablesWorldComponent.PosWithOrientation(
                new Vec3d(spawn.getX() + 0.5, spawn.getY() + 1, spawn.getZ() + 0.5), world.getSpawnAngle(), 0));
        if (!Files.isRegularFile(path)) return;
        try {
            NbtCompound root = NbtIo.readCompressed(path, NbtSizeTracker.of(READ_LIMIT));
            if (root == null || root.getInt("Version") != 1) throw new IOException("Unsupported lobby configuration version");
            if (!MapSelectionSettings.valid(root)) throw new IOException("Invalid lobby role or trait settings");
            NbtCompound variables = root.getCompound("MapVariables");
            Box area = MapEditConfig.readLobbyReadyArea(variables);
            if (variables.contains("readyAreaMinX")) {
                if (!MapEditValidation.isValidLobbyReadyArea(area)) throw new IOException("Invalid lobby ready area");
                component.setReadyArea(area);
            }
            MapSelectionSettings.applyLobby(world, root);
            if (dev.caecorthus.sparkdlc.mapedit.MapRules.validate(root).isEmpty()) LobbyRules.adopt(server, root);
            else SparkDLC.LOGGER.error("Ignoring invalid lobby round rules in {}: {}", path,
                    dev.caecorthus.sparkdlc.mapedit.MapRules.validate(root));
            NbtCompound config = new NbtCompound();
            config.put("MapVariables", variables);
            var point = MapEditConfig.spawnPos(config);
            if (point != null && Double.isFinite(point.x()) && Double.isFinite(point.y()) && Double.isFinite(point.z())
                    && Float.isFinite(point.yaw()) && Float.isFinite(point.pitch())) {
                component.setSpawnPos(new MapVariablesWorldComponent.PosWithOrientation(point.pos(), point.yaw(), point.pitch()));
            }
        } catch (IOException | RuntimeException error) {
            SparkDLC.LOGGER.error("Could not read shared lobby configuration {}; automatic starts remain disabled", path, error);
        }
    }

    /**
     * One-time migration of a world without {@code lobby.nbt}: keeps the overworld's ready area when it is valid,
     * keeps its spawn when one is set (the world spawn otherwise), and writes both to the file. Returns false, having
     * changed nothing, when there is nothing to adopt: an invalid ready area, or Wathe's untouched defaults in an
     * overworld that is not a registered map. A failed write keeps the adopted values for this session and tries
     * again at the next start.
     * 没有 {@code lobby.nbt} 的世界的一次性迁移：主世界的准备区有效时保留它，出生点已设置时保留它（否则用世界出生点），
     * 并把两者写入文件。没有可采用的内容时返回 false 且不做任何改动：准备区无效，或主世界不是已注册地图而其中只是 Wathe
     * 未改动的默认值。写入失败时本次运行仍使用采用的值，下次启动再试。
     */
    private static boolean adoptLegacyLobby(MinecraftServer server, MapVariablesWorldComponent component) {
        Box area = component.getReadyArea();
        if (!MapEditValidation.isValidLobbyReadyArea(area)) return false;
        var world = server.getOverworld();
        var legacy = component.getSpawnPos();
        MapVariablesWorldComponent defaults = new MapVariablesWorldComponent(world);
        boolean untouched = area.equals(defaults.getReadyArea())
                && legacy != null && legacy.pos.equals(defaults.getSpawnPos().pos);
        if (untouched && !overworldIsMap()) return false;
        if (legacy == null || !Double.isFinite(legacy.pos.x) || !Double.isFinite(legacy.pos.y) || !Double.isFinite(legacy.pos.z)
                || !Float.isFinite(legacy.yaw) || !Float.isFinite(legacy.pitch)
                || legacy.pos.x == 0 && legacy.pos.y == 0 && legacy.pos.z == 0) {
            var spawn = world.getSpawnPos();
            component.setSpawnPos(new MapVariablesWorldComponent.PosWithOrientation(
                    new Vec3d(spawn.getX() + 0.5, spawn.getY() + 1, spawn.getZ() + 0.5), world.getSpawnAngle(), 0));
        }
        try {
            save(server, area);
            SparkDLC.LOGGER.info("Adopted the overworld's existing ready area and spawn as the shared lobby ({})", FILE);
        } catch (IOException | RuntimeException error) {
            SparkDLC.LOGGER.error("Could not write the adopted shared lobby configuration {}; it is adopted again at the next start",
                    FILE, error);
        }
        return true;
    }

    private static boolean overworldIsMap() {
        for (var entry : dev.doctor4t.wathe.config.datapack.MapRegistry.getInstance().getAllMaps()) {
            if (net.minecraft.world.World.OVERWORLD.getValue().equals(entry.dimensionId())) return true;
        }
        return false;
    }

    /**
     * Puts a saved shared lobby ({@code sparkdlc/lobby.nbt}) back onto the overworld's map variables: the ready area
     * and the spawn. The new lobby pipeline clears the overworld component (its geometry lives in the file instead),
     * so a world that was opened under it and is then switched to the old rounds needs this to make boarding work
     * again. Without a lobby file, a world whose component was cleared before it was ever a registered map keeps no
     * copy of what it had; when its play area is Wathe's stock train layout, Wathe's default ready area and spawn are
     * put back instead — the geometry such a world necessarily stood at. The same repair follows a lobby file that
     * carries no ready area. Does nothing when a configured ready area is still in place.
     * 把保存的共享大厅（{@code sparkdlc/lobby.nbt}）写回主世界的地图变量：准备区与出生点。新版大厅流程会清空主世界组件
     * （其几何改存于文件），因此曾在它下面打开过、随后切回旧版开局的世界需要这一步才能恢复上车判定。没有大厅文件时，
     * 若组件在它还不是已注册地图时就被清空，世界里也没有留下副本；只要它的游玩区是 Wathe 原版列车布局，就写回 Wathe 默认的
     * 准备区与出生点——这类世界本来就站在这套几何上。大厅文件不带准备区时同样做这项修复。准备区仍然有效时什么也不做。
     */
    public static boolean restoreOverworldLobby(MinecraftServer server) {
        var world = server.getOverworld();
        var component = MapVariablesWorldComponent.KEY.get(world);
        Path path = server.getSavePath(WorldSavePath.ROOT).resolve(FILE);
        if (Files.isRegularFile(path)) {
            try {
                NbtCompound root = NbtIo.readCompressed(path, NbtSizeTracker.of(READ_LIMIT));
                if (root != null && root.getInt("Version") == 1) {
                    NbtCompound variables = root.getCompound("MapVariables");
                    Box area = MapEditConfig.readLobbyReadyArea(variables);
                    if (variables.contains("readyAreaMinX") && MapEditValidation.isValidLobbyReadyArea(area)) {
                        component.setReadyArea(area);
                    }
                    NbtCompound config = new NbtCompound();
                    config.put("MapVariables", variables);
                    var point = MapEditConfig.spawnPos(config);
                    if (point != null && Double.isFinite(point.x()) && Double.isFinite(point.y()) && Double.isFinite(point.z())
                            && Float.isFinite(point.yaw()) && Float.isFinite(point.pitch())) {
                        component.setSpawnPos(new MapVariablesWorldComponent.PosWithOrientation(point.pos(), point.yaw(), point.pitch()));
                    }
                    // A file saved for the lobby's role settings alone carries no ready area: boarding is then
                    // still broken, and the stock repair below gets its turn.
                    // 只为大厅职业设置而保存的文件不带准备区：这时上车判定仍然失效，交给下方的原版几何修复。
                    if (MapEditValidation.isValidLobbyReadyArea(component.getReadyArea())) return true;
                }
            } catch (IOException | RuntimeException error) {
                SparkDLC.LOGGER.error("Could not read shared lobby configuration {}", path, error);
            }
        }
        return restoreStockGeometry(world, component);
    }

    /**
     * Repairs the overworld map variables of a stock train world whose ready area the shared lobby cleared: only
     * when the ready area is no longer valid and the play area still equals Wathe's default, so a custom map is never
     * given coordinates that are not its own.
     * 修复被共享大厅清掉准备区的原版列车主世界：仅当准备区已无效且游玩区仍是 Wathe 默认值时，绝不给自定义地图写入不属于它的坐标。
     */
    private static boolean restoreStockGeometry(ServerWorld world, MapVariablesWorldComponent component) {
        if (MapEditValidation.isValidLobbyReadyArea(component.getReadyArea())) return false;
        MapVariablesWorldComponent defaults = new MapVariablesWorldComponent(world);
        if (component.getPlayArea() == null || !defaults.getPlayArea().equals(component.getPlayArea())) return false;
        component.setReadyArea(defaults.getReadyArea());
        if (defaults.getSpawnPos() != null) component.setSpawnPos(defaults.getSpawnPos());
        SparkDLC.LOGGER.info("Restored the stock ready area and spawn the shared lobby had cleared in {}",
                world.getRegistryKey().getValue());
        return true;
    }

    /** Publish the explicit configuration first; callers apply and sync the world component after success. */
    public static void save(MinecraftServer server, Box readyArea) throws IOException {
        save(server, readyArea, null);
    }

    /**
     * One atomic write of the whole shared lobby: the ready area plus, when {@code spawnPos} is given, the
     * oriented spawn that travels in the same packet. A null spawn keeps exactly the legacy behaviour —
     * the spawn keys the overworld component already carries survive the write untouched. Both halves are
     * validated by the caller before this point; the write is all-or-nothing through the same temporary
     * file either way.
     * 共享大厅整体的一次原子写入：准备区加上（当 {@code spawnPos} 给出时）同一数据包携带的带朝向出生点。
     * 出生点为 null 时严格保持旧行为——主世界组件已携带的出生点键原样保留。两半都在调用前由调用方校验；
     * 无论哪种形态，写入都经同一临时文件保证全有或全无。
     */
    public static void save(MinecraftServer server, Box readyArea, @Nullable MapEditConfig.OrientedPos spawnPos) throws IOException {
        save(server, readyArea, spawnPos, new NbtCompound());
    }

    public static void save(MinecraftServer server, @Nullable Box readyArea, @Nullable MapEditConfig.OrientedPos spawnPos,
                            NbtCompound patch) throws IOException {
        if (readyArea != null && !MapEditValidation.isValidLobbyReadyArea(readyArea)) throw new IOException("Invalid lobby ready area");
        if (!MapSelectionSettings.valid(patch)) throw new IOException("Invalid lobby role or trait settings");
        NbtCompound root = MapSelectionSettings.lobbyDefaults(server.getOverworld(), patch);
        if (!MapSelectionSettings.valid(root)) throw new IOException("Lobby selection exceeds the supported limits");
        // The round rules ride in the same file: the current ones, with the patch's leaves on top. / 对局规则同文件保存：
        // 当前规则叠加补丁中的叶子。
        NbtCompound rules = LobbyRules.root();
        dev.caecorthus.sparkdlc.mapedit.MapRules.apply(rules, patch);
        var ruleProblems = dev.caecorthus.sparkdlc.mapedit.MapRules.validate(rules);
        if (!ruleProblems.isEmpty()) throw new IOException("Invalid lobby round rules: " + ruleProblems);
        var effects = dev.caecorthus.sparkdlc.mapedit.MapRules.lobbyEffects(rules);
        var previous = dev.caecorthus.sparkdlc.mapedit.MapRules.lobbyEffects(LobbyRules.root());
        for (var effect : effects) {
            if (!effect.available() && !previous.contains(effect)) {
                throw new IOException("Unknown lobby effect: " + effect.id());
            }
        }
        withRules(root, rules);
        root.putInt("Version", 1);
        NbtCompound variables = new NbtCompound();
        var component = MapVariablesWorldComponent.KEY.get(server.getOverworld());
        component.writeToNbt(variables, server.getRegistryManager());
        NbtCompound minimal = new NbtCompound();
        for (String key : variables.getKeys()) {
            if (key.startsWith("spawnPos")) minimal.put(key, variables.get(key).copy());
        }
        if (spawnPos != null) {
            minimal.putDouble("spawnPosX", spawnPos.x());
            minimal.putDouble("spawnPosY", spawnPos.y());
            minimal.putDouble("spawnPosZ", spawnPos.z());
            minimal.putFloat("spawnPosYaw", spawnPos.yaw());
            minimal.putFloat("spawnPosPitch", spawnPos.pitch());
        }
        if (readyArea == null) readyArea = component.getReadyArea();
        if (MapEditValidation.isValidLobbyReadyArea(readyArea)) MapEditConfig.writeLobbyReadyArea(minimal, readyArea);
        root.put("MapVariables", minimal);
        write(server, root);
        LobbyRules.adopt(server, root);
    }

    /** Puts the rules subtree of {@code rules} into {@code root}'s configuration, replacing any there. / 写入规则子树。 */
    private static void withRules(NbtCompound root, NbtCompound rules) {
        NbtCompound configuration = MapEditConfig.configuration(root);
        configuration.remove(dev.caecorthus.sparkdlc.mapedit.MapRules.KEY);
        NbtCompound subtree = rules.getCompound(MapEditConfig.KEY_MAP_CONFIGURATION).getCompound(dev.caecorthus.sparkdlc.mapedit.MapRules.KEY);
        if (!subtree.isEmpty()) configuration.put(dev.caecorthus.sparkdlc.mapedit.MapRules.KEY, subtree.copy());
    }

    /**
     * The lobby rules after Wathe's own auto-start command: a countdown changed by command since the last save is
     * mirrored into the rules, so the panel and the file show what actually runs. / Wathe 自身自动开始指令之后的大厅规则：
     * 上次保存后被指令改动的倒计时镜像进规则，使面板与文件显示实际运行的值。
     */
    private static NbtCompound rulesAfterCommands(MinecraftServer server) {
        NbtCompound rules = LobbyRules.root();
        var auto = dev.doctor4t.wathe.cca.AutoStartComponent.KEY.get(server.getOverworld());
        var switchField = dev.caecorthus.sparkdlc.mapedit.MapRules.Field.AUTO_START;
        var secondsField = dev.caecorthus.sparkdlc.mapedit.MapRules.Field.AUTO_START_SECONDS;
        boolean switchSet = dev.caecorthus.sparkdlc.mapedit.MapRules.get(rules, switchField).isPresent();
        if (switchSet) dev.caecorthus.sparkdlc.mapedit.MapRules.set(rules, switchField, auto.startTime > 0 ? 1 : 0);
        // Seconds set without the switch retime a running countdown (LobbyRules.apply), so they follow a command too.
        // 未设开关而只设的秒数会改动运行中的倒计时（LobbyRules.apply），因此同样跟随指令。
        int seconds = auto.startTime / 20;
        if ((switchSet || dev.caecorthus.sparkdlc.mapedit.MapRules.get(rules, secondsField).isPresent())
                && auto.startTime > 0 && secondsField.accepts(seconds)) {
            dev.caecorthus.sparkdlc.mapedit.MapRules.set(rules, secondsField, seconds);
        }
        return rules;
    }

    /** Mirror command changes on world save, preserving the explicit lobby geometry. */
    static void beforeSave(MinecraftServer server, boolean flush, boolean force) {
        Path path = server.getSavePath(WorldSavePath.ROOT).resolve(FILE);
        if (!Files.isRegularFile(path) || server.getOverworld() == null) return;
        try {
            NbtCompound root = NbtIo.readCompressed(path, NbtSizeTracker.of(READ_LIMIT));
            if (root == null || root.getInt("Version") != 1 || !MapSelectionSettings.valid(root)) return;
            NbtCompound current = MapSelectionSettings.lobbyDefaults(server.getOverworld(), new NbtCompound());
            if (!MapSelectionSettings.valid(current)) return;
            NbtCompound rules = rulesAfterCommands(server);
            withRules(current, rules);
            NbtCompound next = root.copy();
            next.copyFrom(current);
            if (!next.equals(root)) {
                write(server, next);
                // Under the old rounds the file keeps its rules and they stay out of force (SlimeMaps.retire).
                // 旧版开局下文件保留其规则，但规则不生效（SlimeMaps.retire）。
                if (!dev.caecorthus.sparkdlc.round.mapcontrol.LegacyMapMode.enabled(server)) LobbyRules.adopt(server, next);
            }
        } catch (IOException | RuntimeException error) {
            SparkDLC.LOGGER.error("Could not save lobby defaults in {}", path, error);
        }
    }

    private static void write(MinecraftServer server, NbtCompound root) throws IOException {
        Path target = server.getSavePath(WorldSavePath.ROOT).resolve(FILE);
        Files.createDirectories(target.getParent());
        Path temporary = Files.createTempFile(target.getParent(), "lobby-", ".tmp");
        try {
            NbtIo.writeCompressed(root, temporary);
            try (var channel = java.nio.channels.FileChannel.open(temporary, java.nio.file.StandardOpenOption.WRITE)) {
                channel.force(true);
            }
            try {
                Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException unsupported) {
                Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }
}
