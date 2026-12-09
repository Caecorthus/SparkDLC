package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.mapedit.MapEditConfig;
import dev.caecorthus.sparkdlc.mapedit.MapEditService;
import dev.caecorthus.sparkdlc.mapedit.MapEditValidation;
import dev.caecorthus.sparkdlc.mapedit.net.MapEditApplyC2SPacket;
import dev.doctor4t.wathe.cca.MapVariablesWorldComponent;
import io.netty.buffer.Unpooled;
import me.lucko.fabric.api.permissions.v0.PermissionCheckEvent;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.fabric.api.util.TriState;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Box;
import net.minecraft.world.GameMode;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

/**
 * The server-side protocol entries of the map editor, without a single map on the server: the lobby-only save is a
 * complete feature of its own — an administrator's ready area lands in the overworld component, a player without
 * the administrator node changes nothing, a degenerate, non-finite or out-of-bounds box is refused before the
 * component ever moves, and the nullable session fields of the apply packet round-trip through the wire codec. The
 * administrator is granted through a permission provider stand-in (fabric-permissions-api's own event), so no real
 * op is involved, exactly like production setups that run a permission mod.
 * 地图编辑器的服务端协议入口，服务器上一张地图也没有：纯大厅保存自身就是一个完整功能——管理员的准备区落进主世界组件；
 * 没有管理员节点的玩家什么也改变不了；退化、非有限或超界的盒子在组件移动之前就被拒绝；应用包的可空会话字段经线格式
 * 编解码往返。管理员通过权限提供者替身授予（fabric-permissions-api 自己的事件），不涉及真实 OP，与运行权限模组的
 * 生产环境完全一致。
 */
public final class MapEditServiceGameTest implements FabricGameTest {
    private static final String ADMIN_NAME = "MapEditTestAdmin";
    private static final String USER_NAME = "MapEditTestUser";
    private static final String ADMIN_NODE = "sparkdlc.command.admin";
    private static boolean providerRegistered;

    /** Sane lobby box the tests write into the overworld component. / 测试写入主世界组件的合理大厅盒子。 */
    private static Box saneBox() {
        return new Box(1.0, 64.0, 1.0, 9.0, 70.0, 9.0);
    }

    /**
     * Registers the permission provider stand-in once: it grants the administrator node to the test administrator
     * alone and answers nothing for anyone else, so the vanilla op level (zero for both test players) decides the
     * rest. Only explicit answers are ever given — a mistaken grant to the wrong player fails the refusal tests
     * instead of passing silently.
     * 一次性注册权限提供者替身：只把管理员节点授予测试管理员，对其他人一概不作答，其余由原版 OP 等级（两个测试玩家都是 0 级）
     * 决定。只给出明确答复——一旦错误地授予了别人，拒绝测试会失败而不是悄悄通过。
     */
    private static void registerProvider() {
        if (!providerRegistered) {
            providerRegistered = true;
            PermissionCheckEvent.EVENT.register((source, permission) -> {
                if (source instanceof net.minecraft.server.command.ServerCommandSource serverSource
                        && serverSource.getEntity() instanceof ServerPlayerEntity player
                        && ADMIN_NAME.equals(player.getGameProfile().getName())
                        && ADMIN_NODE.equals(permission)) {
                    return TriState.TRUE;
                }
                return TriState.DEFAULT;
            });
        }
    }

    /**
     * The lobby-only save of an administrator lands in the overworld component verbatim. There is no session, no
     * map and no draft anywhere in this test — the whole point is that none is needed.
     * 管理员的纯大厅保存原样落进主世界组件。这个测试里没有会话、没有地图、没有草稿——重点正在于一个也不需要。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void lobbyOnlySaveAppliesForAdmin(TestContext context) throws Exception {
        registerProvider();
        ServerWorld overworld = context.getWorld().getServer().getOverworld();
        MapVariablesWorldComponent component = MapVariablesWorldComponent.KEY.get(overworld);
        Box before = copyBox(component.getReadyArea());
        TestPlayer admin = TestPlayer.create(overworld, ADMIN_NAME, GameMode.CREATIVE);
        try {
            NbtCompound variables = new NbtCompound();
            MapEditConfig.writeLobbyReadyArea(variables, saneBox());
            MapEditService.handleApply(admin, MapEditApplyC2SPacket.lobbyOnly(variables));
            Box applied = component.getReadyArea();
            check(applied != null && applied.equals(saneBox()),
                    "the lobby save did not reach the overworld component: " + applied);
        } finally {
            Files.deleteIfExists(lobbyFile(context));
            restore(component, before);
        }
        context.complete();
    }

    /**
     * The same packet from a player the provider never answers for — op level zero — is refused entirely: the
     * component keeps whatever it held. The permission is re-checked per packet, so this is the check that protects
     * the overworld.
     * 同一个包来自权限提供者从未作答的玩家——OP 等级 0——被完全拒绝：组件保持原样。权限逐包重验，因此这正是保护主世界的那道检查。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void lobbySaveIsRefusedWithoutPermission(TestContext context) {
        registerProvider();
        ServerWorld overworld = context.getWorld().getServer().getOverworld();
        MapVariablesWorldComponent component = MapVariablesWorldComponent.KEY.get(overworld);
        Box before = copyBox(component.getReadyArea());
        TestPlayer user = TestPlayer.create(overworld, USER_NAME, GameMode.CREATIVE);
        try {
            check(!MapEditService.mayEdit(user), "the plain player must not pass mayEdit");
            check(MapEditService.mayEdit(TestPlayer.create(overworld, ADMIN_NAME, GameMode.CREATIVE)),
                    "the provider-granted administrator must pass mayEdit");
            NbtCompound variables = new NbtCompound();
            MapEditConfig.writeLobbyReadyArea(variables, saneBox());
            MapEditService.handleApply(user, MapEditApplyC2SPacket.lobbyOnly(variables));
            Box after = component.getReadyArea();
            check(sameBox(before, after), "the refused save moved the ready area: " + before + " -> " + after);
        } finally {
            restore(component, before);
        }
        context.complete();
    }

    /**
     * Geometry is the server's own validation: a zero-volume box, a box with a non-finite edge and a box beyond the
     * sane axis bound are each refused even from the administrator, and the component never moves. The pick can
     * produce none of these honestly — they arrive only through hand-crafted packets or corrupted input fields.
     * 几何是服务端自己的校验：零体积盒、带非有限边界的盒、超出合理边长上限的盒，即使来自管理员也各自被拒绝，组件绝不移动。
     * 诚实的取点产生不了它们——它们只能经手工构造的包或损坏的输入框到来。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void lobbySaveRejectsBrokenGeometry(TestContext context) {
        registerProvider();
        ServerWorld overworld = context.getWorld().getServer().getOverworld();
        MapVariablesWorldComponent component = MapVariablesWorldComponent.KEY.get(overworld);
        Box before = copyBox(component.getReadyArea());
        TestPlayer admin = TestPlayer.create(overworld, ADMIN_NAME, GameMode.CREATIVE);
        Box[] broken = {
                new Box(5.0, 64.0, 5.0, 5.0, 70.0, 9.0),
                new Box(1.0, 64.0, 1.0, Double.NaN, 70.0, 9.0),
                new Box(0.0, 64.0, 0.0, 600.0, 70.0, 9.0),
                new Box(0.0, 64.0, 0.0, 9.0, 5000.0, 9.0)
        };
        try {
            for (Box box : broken) {
                NbtCompound variables = new NbtCompound();
                MapEditConfig.writeLobbyReadyArea(variables, box);
                MapEditService.handleApply(admin, MapEditApplyC2SPacket.lobbyOnly(variables));
                Box after = component.getReadyArea();
                check(sameBox(before, after), "broken geometry was applied: " + box + " moved the ready area");
            }
        } finally {
            restore(component, before);
        }
        context.complete();
    }

    /**
     * A lobby save that names no session keeps the overworld component for the administrator even while the packet
     * carries session-shaped nulls; a packet whose session fields are null but which is not even a lobby save is
     * simply dropped. The wire codec round-trips both shapes: the nullable session fields and the present or absent
     * lobby tree.
     * 不指名会话的大厅保存即使会话字段为空也为主管理员写入主世界组件；会话字段为空却连大厅保存都不是的包则被直接丢弃。
     * 线格式编解码对两种形态往返一致：可空的会话字段与或存或缺的大厅树。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void applyPacketRoundTripsNullableFields(TestContext context) {
        ServerWorld world = context.getWorld();
        RegistryByteBuf buf = new RegistryByteBuf(Unpooled.buffer(), world.getRegistryManager());

        NbtCompound lobby = new NbtCompound();
        MapEditConfig.writeLobbyReadyArea(lobby, saneBox());
        MapEditApplyC2SPacket lobbyOnly = MapEditApplyC2SPacket.lobbyOnly(lobby);
        MapEditApplyC2SPacket.CODEC.encode(buf, lobbyOnly);
        MapEditApplyC2SPacket decodedLobby = MapEditApplyC2SPacket.CODEC.decode(buf);
        check(decodedLobby.mapId() == null && decodedLobby.baseTag() == null && decodedLobby.config() == null,
                "the lobby-only decode gained session fields");
        check(decodedLobby.lobbyVariables() != null && decodedLobby.lobbyVariables().equals(lobby),
                "the lobby tree did not round-trip: " + decodedLobby.lobbyVariables());

        NbtCompound base = new NbtCompound();
        base.putString("marker", "base");
        NbtCompound config = new NbtCompound();
        config.putString("marker", "config");
        Identifier mapId = Identifier.of("sparkdlc", "test_map");
        MapEditApplyC2SPacket full = new MapEditApplyC2SPacket(mapId, base, config, null);
        MapEditApplyC2SPacket.CODEC.encode(buf, full);
        MapEditApplyC2SPacket decodedFull = MapEditApplyC2SPacket.CODEC.decode(buf);
        check(mapId.equals(decodedFull.mapId()) && base.equals(decodedFull.baseTag())
                        && config.equals(decodedFull.config()) && decodedFull.lobbyVariables() == null,
                "the session-shaped packet did not round-trip");
        var failed = dev.caecorthus.sparkdlc.mapedit.net.MapEditStateS2CPacket.failed(mapId, "Template could not load");
        dev.caecorthus.sparkdlc.mapedit.net.MapEditStateS2CPacket.CODEC.encode(buf, failed);
        var decodedFailure = dev.caecorthus.sparkdlc.mapedit.net.MapEditStateS2CPacket.CODEC.decode(buf);
        check(mapId.equals(decodedFailure.mapId()) && "Template could not load".equals(decodedFailure.error()),
                "a failed open lost its terminal error and would leave the client waiting");
        context.complete();
    }

    /**
     * The wire shape of the three close/simulation contracts: the simulation request round-trips
     * its boolean, the terminal close packet round-trips every combination of its nullable fields,
     * and the state packet keeps its new trailing flags across the wire — the client reads its own
     * closing state and the shared simulation switch from exactly these bits.
     * 三个关闭/模拟契约的线格式：模拟请求往返其布尔值；终态关闭包往返其可空字段的每种组合；状态包
     * 的新尾标志跨线保留——客户端正是从这些位读取自己的关闭状态与共享模拟开关。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void simulationAndClosedPacketsRoundTrip(TestContext context) {
        ServerWorld world = context.getWorld();
        RegistryByteBuf buf = new RegistryByteBuf(Unpooled.buffer(), world.getRegistryManager());

        var simOn = new dev.caecorthus.sparkdlc.mapedit.net.MapEditSimulationC2SPacket(true);
        dev.caecorthus.sparkdlc.mapedit.net.MapEditSimulationC2SPacket.CODEC.encode(buf, simOn);
        check(dev.caecorthus.sparkdlc.mapedit.net.MapEditSimulationC2SPacket.CODEC.decode(buf).simulating(),
                "the simulation request lost its boolean");
        var simOff = new dev.caecorthus.sparkdlc.mapedit.net.MapEditSimulationC2SPacket(false);
        dev.caecorthus.sparkdlc.mapedit.net.MapEditSimulationC2SPacket.CODEC.encode(buf, simOff);
        check(!dev.caecorthus.sparkdlc.mapedit.net.MapEditSimulationC2SPacket.CODEC.decode(buf).simulating(),
                "the simulation off-request decoded as on");

        Identifier mapId = Identifier.of("sparkdlc", "test_map");
        var success = new dev.caecorthus.sparkdlc.mapedit.net.MapEditClosedS2CPacket(mapId, true, null);
        dev.caecorthus.sparkdlc.mapedit.net.MapEditClosedS2CPacket.CODEC.encode(buf, success);
        var decodedSuccess = dev.caecorthus.sparkdlc.mapedit.net.MapEditClosedS2CPacket.CODEC.decode(buf);
        check(mapId.equals(decodedSuccess.mapId()) && decodedSuccess.success() && decodedSuccess.message() == null,
                "the success close did not round-trip");
        var failure = new dev.caecorthus.sparkdlc.mapedit.net.MapEditClosedS2CPacket(mapId, false, "disk full");
        dev.caecorthus.sparkdlc.mapedit.net.MapEditClosedS2CPacket.CODEC.encode(buf, failure);
        var decodedFailure = dev.caecorthus.sparkdlc.mapedit.net.MapEditClosedS2CPacket.CODEC.decode(buf);
        check(!decodedFailure.success() && "disk full".equals(decodedFailure.message()),
                "the failure close lost its message");
        var noSession = new dev.caecorthus.sparkdlc.mapedit.net.MapEditClosedS2CPacket(null, true, null);
        dev.caecorthus.sparkdlc.mapedit.net.MapEditClosedS2CPacket.CODEC.encode(buf, noSession);
        check(dev.caecorthus.sparkdlc.mapedit.net.MapEditClosedS2CPacket.CODEC.decode(buf).mapId() == null,
                "the null-map close gained a map id");

        NbtCompound empty = new NbtCompound();
        var state = new dev.caecorthus.sparkdlc.mapedit.net.MapEditStateS2CPacket(
                mapId, "Test", empty, empty, 7L, java.util.List.of("one"), empty, true, null, true, true);
        dev.caecorthus.sparkdlc.mapedit.net.MapEditStateS2CPacket.CODEC.encode(buf, state);
        var decodedState = dev.caecorthus.sparkdlc.mapedit.net.MapEditStateS2CPacket.CODEC.decode(buf);
        check(decodedState.simulating() && decodedState.closing() && decodedState.publishing()
                        && decodedState.error() == null && decodedState.revision() == 7L,
                "the state packet lost its trailing flags");
        var quiet = new dev.caecorthus.sparkdlc.mapedit.net.MapEditStateS2CPacket(
                mapId, "Test", empty, empty, 0L, java.util.List.of(), empty, false, null, false, false);
        dev.caecorthus.sparkdlc.mapedit.net.MapEditStateS2CPacket.CODEC.encode(buf, quiet);
        var decodedQuiet = dev.caecorthus.sparkdlc.mapedit.net.MapEditStateS2CPacket.CODEC.decode(buf);
        check(!decodedQuiet.simulating() && !decodedQuiet.closing() && !decodedQuiet.publishing(),
                "the quiet state decoded with flags set");
        context.complete();
    }

    /**
     * Wathe's {@code RoomConfig} treats an absent {@code max_players} as "as many as there are spawn points"
     * ({@code getMaxPlayers} falls back to {@code spawnPoints.size()}), so the editor's typed view must read the
     * same default and write it back absent — a capacity written into the file only because a room passed through
     * the editor would both diverge from the runtime semantics and look like a local edit to every three-way merge.
     * Wathe 的 {@code RoomConfig} 把缺失的 {@code max_players} 视为"与落点数相等"（{@code getMaxPlayers} 回退到
     * {@code spawnPoints.size()}），因此编辑器的类型化视图必须读出同样的缺省并把它写回缺失——仅因房间路过编辑器而
     * 写进文件的容量既偏离运行时语义，又会在每次三路合并里看起来像一处本地修改。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void roomCapacityDefaultsToSpawnCount(TestContext context) {
        NbtCompound config = new NbtCompound();
        MapEditConfig.Room derived = new MapEditConfig.Room(List.of(
                new dev.caecorthus.sparkdlc.mapedit.MapEditSpawnPoint(1.0, 64.0, 1.0, 0.0F, 0.0F),
                new dev.caecorthus.sparkdlc.mapedit.MapEditSpawnPoint(2.0, 64.0, 2.0, 90.0F, 0.0F)), 2, null);
        MapEditConfig.writeRooms(config, List.of(derived));
        NbtCompound written = roomsList(config).getCompound(0);
        check(!written.contains(MapEditConfig.KEY_MAX_PLAYERS, NbtElement.INT_TYPE),
                "a capacity equal to the spawn count must stay absent, found " + written);

        List<MapEditConfig.Room> rooms = MapEditConfig.rooms(config);
        check(rooms.size() == 1 && rooms.get(0).maxPlayers() == 2,
                "an absent max_players must read as the spawn count, got " + rooms);

        MapEditConfig.Room explicit = new MapEditConfig.Room(derived.spawnPoints(), 3, null);
        MapEditConfig.writeRooms(config, List.of(explicit));
        check(roomsList(config).getCompound(0).getInt(MapEditConfig.KEY_MAX_PLAYERS) == 3,
                "an explicit capacity must survive the round-trip");
        check(MapEditConfig.rooms(config).get(0).maxPlayers() == 3,
                "an explicit capacity must read back unchanged");

        MapEditConfig.Room broken = new MapEditConfig.Room(derived.spawnPoints(), 0, null);
        MapEditConfig.writeRooms(config, List.of(broken));
        check(roomsList(config).getCompound(0).contains(MapEditConfig.KEY_MAX_PLAYERS, NbtElement.INT_TYPE),
                "an explicit zero capacity is a deliberate edit and must be written");
        context.complete();
    }

    /**
     * With no lobby file the load leaves the shared ready area volumeless — the deliberate off state that keeps
     * Wathe's default train geometry from starting rounds on a fresh server. The load is repeatable: nothing
     * appears on disk because of it.
     * 没有大厅文件时加载让共享准备区保持无体积——这是有意为之的关闭状态，使 Wathe 默认的列车几何不会在新服务器上
     * 触发自动开局。加载可重复：它本身不会在磁盘上留下任何东西。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void loadWithoutFileKeepsReadyAreaEmpty(TestContext context) throws Exception {
        ServerWorld overworld = context.getWorld().getServer().getOverworld();
        MapVariablesWorldComponent component = MapVariablesWorldComponent.KEY.get(overworld);
        Box before = copyBox(component.getReadyArea());
        MapVariablesWorldComponent.PosWithOrientation spawnBefore = component.getSpawnPos();
        Path file = lobbyFile(context);
        try {
            Files.deleteIfExists(file);
            dev.caecorthus.sparkdlc.round.mapreset.SharedLobbyConfig.load(context.getWorld().getServer());
            check(!MapEditValidation.isValidLobbyReadyArea(component.getReadyArea()),
                    "the ready area must stay volumeless without a lobby file: " + component.getReadyArea());
            check(!Files.isRegularFile(file), "loading must not create the lobby file");
        } finally {
            restore(component, before, spawnBefore);
        }
        context.complete();
    }

    /**
     * A successful lobby save persists before it applies: the file exists after the apply and carries the ready
     * area, so a later load restores exactly it — the restart path of the zero-map server.
     * 成功的大厅保存先落盘再生效：应用之后文件存在并携带准备区，因此随后的加载原样恢复——零地图服务器的重启路径。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void applyPersistsAndLoadRestores(TestContext context) throws Exception {
        registerProvider();
        net.minecraft.server.MinecraftServer server = context.getWorld().getServer();
        ServerWorld overworld = server.getOverworld();
        MapVariablesWorldComponent component = MapVariablesWorldComponent.KEY.get(overworld);
        Box before = copyBox(component.getReadyArea());
        MapVariablesWorldComponent.PosWithOrientation spawnBefore = component.getSpawnPos();
        Path file = lobbyFile(context);
        TestPlayer admin = TestPlayer.create(overworld, ADMIN_NAME, GameMode.CREATIVE);
        try {
            Files.deleteIfExists(file);
            NbtCompound variables = new NbtCompound();
            MapEditConfig.writeLobbyReadyArea(variables, saneBox());
            MapEditService.handleApply(admin, MapEditApplyC2SPacket.lobbyOnly(variables));
            check(Files.isRegularFile(file), "a successful lobby save must persist " + file);

            // Forget the in-memory value, then load: the file alone must bring the saved box back.
            // 忘掉内存中的值再加载：仅凭文件必须恢复保存的盒子。
            component.setReadyArea(new Box(0, 0, 0, 0, 0, 0));
            dev.caecorthus.sparkdlc.round.mapreset.SharedLobbyConfig.load(server);
            check(saneBox().equals(component.getReadyArea()),
                    "the load did not restore the saved ready area: " + component.getReadyArea());
        } finally {
            Files.deleteIfExists(file);
            restore(component, before, spawnBefore);
        }
        context.complete();
    }

    private static Path lobbyFile(TestContext context) {
        return context.getWorld().getServer().getSavePath(net.minecraft.util.WorldSavePath.ROOT)
                .resolve(dev.caecorthus.sparkdlc.round.mapreset.SharedLobbyConfig.FILE);
    }

    // ---------------------------------------------------------------------------------------------
    // Editing-session protocol flows: open, close durability, external-departure sweep, simulation
    // ---------------------------------------------------------------------------------------------

    @FunctionalInterface
    private interface FlowStep {
        boolean run(TestContext context) throws Exception;
    }

    private record TimedStep(String name, FlowStep body, int timeoutTicks) { }

    private static void flow(TestContext context, java.util.List<TimedStep> steps, int index, int attempt) {
        TimedStep step = steps.get(index);
        context.assertTrue(attempt <= step.timeoutTicks(), "map edit service step timed out: " + step.name());
        context.waitAndRun(1, () -> {
            boolean finished;
            try {
                finished = step.body().run(context);
            } catch (RuntimeException failure) {
                throw failure;
            } catch (Exception failure) {
                throw new GameTestException("map edit service step crashed: " + step.name() + ": " + failure);
            }
            if (finished) {
                if (index + 1 == steps.size()) {
                    context.complete();
                } else {
                    flow(context, steps, index + 1, 0);
                }
            } else {
                flow(context, steps, index, attempt + 1);
            }
        });
    }

    /** One chest chunk of the overworld as the editing baseline, exactly like the storage fixtures. */
    private static void writeOverworldTemplate(net.minecraft.server.MinecraftServer server) throws Exception {
        ServerWorld overworld = server.getOverworld();
        String mapId = overworld.getRegistryKey().getValue().toString();
        java.nio.file.Path storeDir = server.getSavePath(net.minecraft.util.WorldSavePath.ROOT)
                .resolve("sparkdlc/slime-templates/minecraft");
        deleteRecursively(storeDir.resolve("_drafts"));
        java.nio.file.Files.deleteIfExists(storeDir.resolve("overworld.sparkmap"));
        var store = new dev.caecorthus.sparkdlc.round.mapreset.slime.storage.SlimeTemplateStore(
                server.getSavePath(net.minecraft.util.WorldSavePath.ROOT).resolve("sparkdlc/slime-templates"));
        var pos = overworld.getSpawnPos();
        var chunk = overworld.getChunk(pos.getX() >> 4, pos.getZ() >> 4);
        NbtCompound chunkTag = net.minecraft.world.ChunkSerializer.serialize(overworld, chunk);
        NbtCompound properties = server.getSaveProperties().cloneWorldNbt(overworld.getRegistryManager(), null);
        properties.put("GameRules", overworld.getGameRules().toNbt());
        NbtCompound metadata = new NbtCompound();
        metadata.putString("MapId", mapId);
        metadata.putInt("DataVersion", net.minecraft.SharedConstants.getGameVersion().getSaveVersion().getId());
        metadata.put("Properties", properties);
        NbtCompound variables = new NbtCompound();
        MapVariablesWorldComponent.KEY.get(overworld).writeToNbt(variables, overworld.getRegistryManager());
        metadata.put("MapVariables", variables);
        try (var writer = store.begin(mapId)) {
            writer.put("metadata.nbt", dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeNbt.encode(metadata));
            writer.put(dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeChunkIo.entry("region", chunk.getPos()),
                    dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeNbt.encode(chunkTag));
            writer.publish();
        }
    }

    private static void deleteRecursively(java.nio.file.Path path) throws java.io.IOException {
        if (!Files.exists(path)) return;
        try (var stream = Files.walk(path)) {
            for (java.nio.file.Path entry : stream.sorted(java.util.Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(entry);
            }
        }
    }

    private static void registerOverworldAsMap() {
        Identifier id = net.minecraft.world.World.OVERWORLD.getValue();
        if (dev.doctor4t.wathe.config.datapack.MapRegistry.getInstance().getMap(id) == null) {
            dev.doctor4t.wathe.config.datapack.MapRegistry.getInstance().register(id,
                    new dev.doctor4t.wathe.config.datapack.MapRegistryEntry(id, "Test Lobby",
                            java.util.Optional.empty(),
                            new dev.doctor4t.wathe.config.datapack.MapEnhancementsConfiguration(java.util.List.of(),
                                    java.util.Optional.empty(), java.util.Optional.empty(), java.util.Optional.empty(),
                                    java.util.Optional.empty(), java.util.Optional.empty(), java.util.Optional.empty(),
                                    java.util.Optional.empty(), java.util.Optional.empty(), java.util.Optional.empty(),
                                    java.util.Optional.empty()),
                            1, 16));
        }
    }

    /**
     * The editing-session protocol flows end to end, sequenced inside one test because every phase
     * shares the single editable map and the player-global service state: the explicit exit returns
     * the editor to the lobby with their game mode restored exactly once the draft is durable; an
     * external teleport out of the copy ends the membership on the next ticks without moving the
     * player again; and the simulation switch engages only while the editor physically stands in
     * the copy, restoring the authored rules verbatim. Fake players drop outgoing packets silently,
     * so assertions target exactly what the client ack mirrors: position, game mode, membership and
     * the live rule values.
     * 编辑会话协议流程端到端：各阶段共享唯一可编辑地图与玩家级服务状态，因此在一个测试内顺序执行——
     * 显式退出恰在草稿落盘后将编辑者送回大厅并恢复游戏模式；外部传出副本在接下来几刻内结束成员资格
     * 且不再次移动玩家；模拟开关只在编辑者实际身处副本内时生效并原样恢复作者规则。假玩家静默丢弃
     * 外发数据包，因此断言瞄准客户端确认所镜像的内容：位置、游戏模式、成员资格与现场规则值。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "mapedit_service_flows", tickLimit = 8000)
    public void closeDurabilityExternalSweepAndSimulationSwitch(TestContext context) throws Exception {
        registerProvider();
        System.setProperty("sparkdlc.editorIdleTicks", "10");
        net.minecraft.server.MinecraftServer server = context.getWorld().getServer();
        ServerWorld overworld = server.getOverworld();
        Identifier mapId = net.minecraft.world.World.OVERWORLD.getValue();
        TestPlayer admin = TestPlayer.create(overworld, ADMIN_NAME, GameMode.ADVENTURE);
        registerPlayer(server, admin);
        boolean[] authoredDaylight = new boolean[1];
        java.util.List<TimedStep> steps = new java.util.ArrayList<>();

        steps.add(new TimedStep("fixture", ctx -> {
            registerOverworldAsMap();
            writeOverworldTemplate(server);
            authoredDaylight[0] = overworld.getGameRules().getBoolean(net.minecraft.world.GameRules.DO_DAYLIGHT_CYCLE);
            MapEditService.clearSessions();
            MapEditService.handleOpen(admin, mapId);
            return true;
        }, 20));

        steps.add(new TimedStep("inside-copy", ctx -> {
            var session = dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapEdits.current(admin);
            if (session == null || session.world() == null) return false;
            return admin.getServerWorld() == session.world();
        }, 2000));

        steps.add(new TimedStep("editor-map-control-permission", ctx -> {
            var control = dev.caecorthus.sparkdlc.round.mapcontrol.MapControl.state(server);
            var before = new java.util.HashSet<>(control.disabledMaps());
            try {
                dev.caecorthus.sparkdlc.round.mapcontrol.MapControl.open(server, mapId);
                TestPlayer user = TestPlayer.create(overworld, USER_NAME, GameMode.ADVENTURE);
                var disable = new dev.caecorthus.sparkdlc.mapedit.net.MapEditMaintenanceC2SPacket(mapId,
                        dev.caecorthus.sparkdlc.mapedit.net.MapEditMaintenanceC2SPacket.DISABLE_VOTING, "");
                dev.caecorthus.sparkdlc.mapedit.MapMaintenanceService.handle(user, disable);
                check(!dev.caecorthus.sparkdlc.round.mapcontrol.MapControl.isClosed(server, mapId),
                        "the map editor accepted an unauthorized voting change");
                dev.caecorthus.sparkdlc.mapedit.MapMaintenanceService.handle(admin, disable);
                check(dev.caecorthus.sparkdlc.round.mapcontrol.MapControl.isClosed(server, mapId),
                        "the administrator's editor voting change never reached persistent map control");
            } finally {
                for (var id : new java.util.HashSet<>(control.disabledMaps())) control.setDisabled(id, false);
                for (var id : before) control.setDisabled(id, true);
            }
            return true;
        }, 20));

        steps.add(new TimedStep("sim-default-suppressed", ctx -> {
            var session = dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapEdits.current(admin);
            ServerWorld copy = session.world();
            ctx.assertTrue(admin.interactionManager.getGameMode() == GameMode.CREATIVE,
                    "the editor was not switched to creative inside the copy");
            ctx.assertTrue(!copy.getGameRules().getBoolean(net.minecraft.world.GameRules.DO_DAYLIGHT_CYCLE),
                    "default edit mode must hold the daylight cycle");
            MapEditService.handleSimulation(admin, true);
            ctx.assertTrue(dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapEdits.simulating(mapId),
                    "the simulation switch did not engage inside the copy");
            ctx.assertTrue(copy.getGameRules().getBoolean(net.minecraft.world.GameRules.DO_DAYLIGHT_CYCLE) == authoredDaylight[0],
                    "the authored daylight rule was not restored under full simulation");
            MapEditService.handleSimulation(admin, false);
            ctx.assertTrue(!copy.getGameRules().getBoolean(net.minecraft.world.GameRules.DO_DAYLIGHT_CYCLE),
                    "the edit-mode suppression was not re-applied");
            return true;
        }, 10));

        steps.add(new TimedStep("personal-block-discard", ctx -> {
            verifyPersonalBlockDiscard(ctx, admin, mapId);
            verifyAuthoritativeNavigation(ctx, admin, mapId);
            return true;
        }, 20));

        steps.add(new TimedStep("close-request", ctx -> {
            MapEditService.handleClose(admin);
            return true;
        }, 10));

        steps.add(new TimedStep("close-settled", ctx -> {
            var session = dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapEdits.current(admin);
            // The storage future removes membership before the service's queued completion
            // restores the lobby state; wait for the whole close contract, not just its first phase.
            if (session != null || admin.getServerWorld() != overworld
                    || admin.interactionManager.getGameMode() != GameMode.ADVENTURE) {
                if (server.getTicks() % 200 == 0) dev.caecorthus.sparkdlc.SparkDLC.LOGGER.info(
                        "[mapedit-service-audit] close pending membership={} world={} mode={}",
                        session != null, admin.getServerWorld().getRegistryKey().getValue(), admin.interactionManager.getGameMode());
                return false;
            }
            ctx.assertTrue(admin.getServerWorld() == overworld,
                    "the editor was not returned to the lobby after the durable save");
            ctx.assertTrue(admin.interactionManager.getGameMode() == GameMode.ADVENTURE,
                    "the editor's game mode was not restored after the close");
            return true;
        }, 2000));

        steps.add(new TimedStep("reopen", ctx -> {
            MapEditService.handleOpen(admin, mapId);
            return true;
        }, 20));

        steps.add(new TimedStep("inside-copy-again", ctx -> {
            var session = dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapEdits.current(admin);
            if (session == null || session.world() == null) return false;
            return admin.getServerWorld() == session.world();
        }, 2000));

        steps.add(new TimedStep("teleport-out", ctx -> {
            // The external teleport: not the exit flow, not a disconnect — an outside force. The
            // request one tick later is deterministic stale input — the member physically stands
            // outside the copy, so the switch must stay off — and it arrives before the sweep has
            // had its first chance to end the membership.
            // 外部传送：不是退出流程，不是断线——外部力量。一刻之后的请求是确定性的过期输入——
            // 成员身体上站在副本外，开关必须保持关闭——且它赶在清扫第一次有机会结束成员资格之前到达。
            var spawn = overworld.getSpawnPos();
            admin.teleport(overworld, spawn.getX() + 0.5, spawn.getY() + 2, spawn.getZ() + 0.5, 0, 0);
            MapEditService.handleSimulation(admin, true);
            ctx.assertTrue(!dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapEdits.simulating(mapId),
                    "a simulation request from outside the copy was accepted");
            return true;
        }, 10));

        steps.add(new TimedStep("sweep-membership-ended", ctx -> {
            return dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapEdits.current(admin) == null;
        }, 1000));

        steps.add(new TimedStep("sweep-check", ctx -> {
            ctx.assertTrue(dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapEdits.current(admin) == null,
                    "the membership survived the external departure");
            ctx.assertTrue(admin.getServerWorld() == overworld,
                    "the sweep moved the player away from where the external teleport put them");
            MapEditService.handleDisconnect(admin);
            unregisterPlayer(server, admin);
            return true;
        }, 10));

        flow(context, steps, 0, 0);
    }

    private static void verifyPersonalBlockDiscard(TestContext ctx, TestPlayer alice, Identifier mapId) throws Exception {
        var world = alice.getServerWorld();
        var server = world.getServer();
        var bob = TestPlayer.create(world, "MapEditBob", GameMode.CREATIVE);
        dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapEdits.open(server, mapId, bob);
        bob.changeGameMode(GameMode.CREATIVE);
        var pos = net.minecraft.util.math.BlockPos.ofFloored(alice.getPos()).add(2, 0, 0);
        var other = pos.add(2, 0, 0);
        var chest = pos.add(4, 0, 0);
        world.setBlockState(pos.down(), net.minecraft.block.Blocks.STONE.getDefaultState());
        world.setBlockState(other, net.minecraft.block.Blocks.IRON_BLOCK.getDefaultState());
        world.setBlockState(chest, net.minecraft.block.Blocks.CHEST.getDefaultState());
        ((net.minecraft.block.entity.ChestBlockEntity) world.getBlockEntity(chest)).setStack(0,
                new net.minecraft.item.ItemStack(net.minecraft.item.Items.EMERALD, 7));
        var ledger = dev.caecorthus.sparkdlc.mapedit.MapEditChangeLedger.class;
        dev.caecorthus.sparkdlc.mapedit.MapEditChangeLedger.clear(mapId);
        // The actual interaction-manager path must account a placed block and a broken block.
        alice.setStackInHand(net.minecraft.util.Hand.MAIN_HAND,
                new net.minecraft.item.ItemStack(net.minecraft.item.Items.GOLD_BLOCK));
        var hit = new net.minecraft.util.hit.BlockHitResult(net.minecraft.util.math.Vec3d.ofCenter(pos.down()),
                net.minecraft.util.math.Direction.UP, pos.down(), false);
        alice.interactionManager.interactBlock(alice, world, alice.getMainHandStack(), net.minecraft.util.Hand.MAIN_HAND, hit);
        ctx.assertTrue(world.getBlockState(pos).isOf(net.minecraft.block.Blocks.GOLD_BLOCK), "actual block placement failed");
        alice.interactionManager.tryBreakBlock(chest);
        var a = dev.caecorthus.sparkdlc.mapedit.MapEditChangeLedger.discardBlocks(mapId, alice.getUuid(), world);
        ctx.assertTrue(a.reverted() >= 2, "real placement and chest break were not attributed");
        ctx.assertTrue(world.getBlockState(pos).isAir(), "personal discard did not undo placement");
        ctx.assertTrue(world.getBlockState(chest).isOf(net.minecraft.block.Blocks.CHEST), "personal discard lost chest state");
        ctx.assertTrue(((net.minecraft.block.entity.ChestBlockEntity) world.getBlockEntity(chest))
                .getStack(0).getCount() == 7, "personal discard lost chest inventory NBT");
        // Independent positions and same-position ABA write: equal after-values still belong to the later writer.
        try (var ignored = dev.caecorthus.sparkdlc.mapedit.MapEditChangeLedger.begin(alice)) {
            world.setBlockState(pos, net.minecraft.block.Blocks.GOLD_BLOCK.getDefaultState());
        }
        try (var ignored = dev.caecorthus.sparkdlc.mapedit.MapEditChangeLedger.begin(bob)) {
            world.setBlockState(pos, net.minecraft.block.Blocks.DIAMOND_BLOCK.getDefaultState());
            world.setBlockState(pos, net.minecraft.block.Blocks.GOLD_BLOCK.getDefaultState());
            world.setBlockState(other, net.minecraft.block.Blocks.DIAMOND_BLOCK.getDefaultState());
        }
        a = dev.caecorthus.sparkdlc.mapedit.MapEditChangeLedger.discardBlocks(mapId, alice.getUuid(), world);
        ctx.assertTrue(a.reverted() == 0 && a.skipped() == 1, "later writer protection failed on same-value ABA");
        ctx.assertTrue(world.getBlockState(pos).isOf(net.minecraft.block.Blocks.GOLD_BLOCK), "discard overwrote Bob's position");
        var b = dev.caecorthus.sparkdlc.mapedit.MapEditChangeLedger.discardBlocks(mapId, bob.getUuid(), world);
        ctx.assertTrue(b.reverted() >= 2 && world.getBlockState(other).isOf(net.minecraft.block.Blocks.IRON_BLOCK),
                "Bob's independent position failed to restore");
        ctx.assertTrue(dev.caecorthus.sparkdlc.mapedit.MapEditChangeLedger.counts(mapId, alice.getUuid()).mine() == 0,
                "discard generated a new attributed operation");
        dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapEdits.close(bob);
    }

        private static void verifyAuthoritativeNavigation(TestContext ctx, TestPlayer admin, Identifier mapId) {
            var before = dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapEdits.draftConfig(mapId);
            var configured = before.copy();
            MapEditConfig.writeOrientedPos(configured, "spawnPos", new MapEditConfig.OrientedPos(2.5, 80, 3.5, 95, 15));
            MapEditConfig.writeOrientedPos(configured, "spectatorSpawnPos", new MapEditConfig.OrientedPos(4.5, 82, 6.5, -30, 10));
            MapEditConfig.writeRooms(configured, List.of(new MapEditConfig.Room(List.of(
                    MapEditConfig.spawnFrom(new net.minecraft.util.math.Vec3d(3.25, 81, 5.75), 120, -10)), 1, "test")));
            long revision = dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapEdits.configRevision(mapId);
            check(dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapEdits.writeConfig(mapId, configured, revision),
                    "navigation fixture config CAS failed");
            revision = dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapEdits.configRevision(mapId);
            var roomRequest = new dev.caecorthus.sparkdlc.mapedit.net.MapEditNavigateC2SPacket(mapId, revision, 2, 0, 0);
            var buf = new RegistryByteBuf(Unpooled.buffer(), admin.getServerWorld().getRegistryManager());
            try {
                dev.caecorthus.sparkdlc.mapedit.net.MapEditNavigateC2SPacket.CODEC.encode(buf, roomRequest);
                check(roomRequest.equals(dev.caecorthus.sparkdlc.mapedit.net.MapEditNavigateC2SPacket.CODEC.decode(buf)),
                        "navigation payload did not round-trip");
            } finally { buf.release(); }
            admin.fallDistance = 100;
            MapEditService.handleNavigate(admin, roomRequest);
            check(admin.getPos().equals(new net.minecraft.util.math.Vec3d(3.25, 81, 5.75))
                    && admin.getYaw() == 120 && admin.getPitch() == -10 && admin.fallDistance == 0,
                    "room navigation did not use authoritative position and orientation");
            var atRoom = admin.getPos();
            MapEditService.handleNavigate(admin, new dev.caecorthus.sparkdlc.mapedit.net.MapEditNavigateC2SPacket(mapId, revision, 2, 99, 0));
            MapEditService.handleNavigate(admin, new dev.caecorthus.sparkdlc.mapedit.net.MapEditNavigateC2SPacket(mapId, revision - 1, 0, -1, -1));
            check(admin.getPos().equals(atRoom), "invalid room index or stale revision moved the editor");
            TestPlayer outsider = TestPlayer.create(admin.getServerWorld(), USER_NAME, GameMode.SURVIVAL);
            var outsiderPosition = outsider.getPos();
            MapEditService.handleNavigate(outsider, roomRequest);
            check(outsider.getPos().equals(outsiderPosition), "navigation granted an unauthorized player a teleport");
            MapEditService.handleNavigate(admin, new dev.caecorthus.sparkdlc.mapedit.net.MapEditNavigateC2SPacket(mapId, revision, 0, -1, -1));
            check(admin.getPos().equals(new net.minecraft.util.math.Vec3d(2.5, 80, 3.5)), "map spawn navigation failed");
            MapEditService.handleNavigate(admin, new dev.caecorthus.sparkdlc.mapedit.net.MapEditNavigateC2SPacket(mapId, revision, 1, -1, -1));
            check(admin.getPos().equals(new net.minecraft.util.math.Vec3d(4.5, 82, 6.5)), "spectator navigation failed");
            check(dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapEdits.writeConfig(mapId, before, revision),
                    "navigation fixture did not restore config");
        }

    private static net.minecraft.nbt.NbtList roomsList(NbtCompound config) {
        return config.getCompound(MapEditConfig.KEY_MAP_CONFIGURATION)
                .getList(MapEditConfig.KEY_ROOMS, NbtElement.COMPOUND_TYPE);
    }

    private static @org.jetbrains.annotations.Nullable Box copyBox(@org.jetbrains.annotations.Nullable Box box) {
        return box == null ? null : new Box(box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ);
    }

    private static boolean sameBox(@org.jetbrains.annotations.Nullable Box a,
                                   @org.jetbrains.annotations.Nullable Box b) {
        return a == null ? b == null : a.equals(b);
    }

    private static void restore(MapVariablesWorldComponent component, @org.jetbrains.annotations.Nullable Box box) {
        restore(component, box, null);
    }

    /**
     * Puts the component back as the test found it. The lobby load also resets the spawn position to the vanilla
     * world spawn, so both values travel together; a null spawn means the test never captured one and it is left
     * alone.
     * 把组件恢复到测试开始时的样子。大厅加载也会把出生点重置为原版世界出生点，因此两个值一起往返；出生点为 null 表示
     * 测试从未捕获它，保持不动。
     */
    private static void restore(MapVariablesWorldComponent component, @org.jetbrains.annotations.Nullable Box box,
                                @org.jetbrains.annotations.Nullable MapVariablesWorldComponent.PosWithOrientation spawn) {
        component.setReadyArea(box);
        if (spawn != null) {
            component.setSpawnPos(spawn);
        }
        component.sync();
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new GameTestException(message);
        }
    }

    /**
     * A fake server player with a chosen permission level, the same stand-in the vending machine tests use:
     * Fabric's {@link FakePlayer#get} consults the server's op list, which the game test server cannot grant level
     * 2 through — and these tests deliberately stay at level zero so only the provider answer separates the
     * administrator from the plain player.
     * 具有指定权限等级的假服务端玩家，与售货机测试使用的替身相同：Fabric 自带的 {@link FakePlayer#get} 查询服务器的 OP 列表，
     * 而游戏测试服务器无法借此授予 2 级——这些测试有意停在 0 级，因此区分管理员与普通玩家的只有权限提供者的答复。
     */
    private static final class TestPlayer extends FakePlayer {
        private final int permissionLevel;

        private TestPlayer(ServerWorld world, GameProfile profile, int permissionLevel) {
            super(world, profile);
            this.permissionLevel = permissionLevel;
        }

        static TestPlayer create(ServerWorld world, String name, GameMode mode) {
            TestPlayer player = new TestPlayer(world, new GameProfile(UUID.randomUUID(), name), 0);
            player.changeGameMode(mode);
            return player;
        }

        @Override
        protected int getPermissionLevel() {
            return permissionLevel;
        }
    }

    /**
     * The service layer tracks live editors through {@code PlayerManager.getPlayer(uuid)}: the
     * asynchronous first-state retry and the stale-member sweep both resolve the player's presence
     * that way. A bare fake player never joins that registry — and {@code getPlayer(UUID)} reads
     * the uuid-keyed map rather than scanning the list — so the editing-flow test registers its
     * stand-ins in both structures exactly where a connected client would appear; the production
     * logic itself stays untouched. Unregistration mirrors both inserts.
     * 服务层通过 {@code PlayerManager.getPlayer(uuid)} 追踪活跃编辑者：异步首次状态重试与残留成员清扫都以这种方式
     * 解析玩家在场与否。裸假玩家从不加入该注册表——且 {@code getPlayer(UUID)} 读取按 uuid 键控的映射而非扫描列表
     * ——因此编辑流程测试把替身注册进两个结构、正是真实客户端会出现的位置；生产逻辑本身保持原样。注销镜像两处插入。
     */
    private static Object playerManagerField(net.minecraft.server.MinecraftServer server, String name) {
        try {
            java.lang.reflect.Field field = net.minecraft.server.PlayerManager.class.getDeclaredField(name);
            field.setAccessible(true);
            return field.get(server.getPlayerManager());
        } catch (NoSuchFieldException | IllegalAccessException failure) {
            throw new GameTestException("the player registry is not reachable for the test fixture: " + failure);
        }
    }

    @SuppressWarnings("unchecked")
    private static void registerPlayer(net.minecraft.server.MinecraftServer server, ServerPlayerEntity player) {
        java.util.List<ServerPlayerEntity> players =
                (java.util.List<ServerPlayerEntity>) playerManagerField(server, "players");
        if (!players.contains(player)) players.add(player);
        ((java.util.Map<UUID, ServerPlayerEntity>) playerManagerField(server, "playerMap"))
                .put(player.getUuid(), player);
    }

    @SuppressWarnings("unchecked")
    private static void unregisterPlayer(net.minecraft.server.MinecraftServer server, ServerPlayerEntity player) {
        ((java.util.List<ServerPlayerEntity>) playerManagerField(server, "players")).remove(player);
        ((java.util.Map<UUID, ServerPlayerEntity>) playerManagerField(server, "playerMap"))
                .remove(player.getUuid(), player);
    }
}
