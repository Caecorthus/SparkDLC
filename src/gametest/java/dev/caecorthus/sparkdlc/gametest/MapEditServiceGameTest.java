package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.mapedit.MapEditConfig;
import dev.caecorthus.sparkdlc.mapedit.MapEditService;
import dev.caecorthus.sparkdlc.mapedit.MapEditValidation;
import dev.caecorthus.sparkdlc.mapedit.net.MapEditApplyC2SPacket;
import dev.caecorthus.sparkdlc.mapedit.MapSelectionSettings;
import dev.caecorthus.sparkdlc.round.mapreset.SharedLobbyConfig;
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
    private static final String EDITOR_NAME = "MapEditTestBuild";
    private static final String USER_NAME = "MapEditTestUser";
    private static final String ADMIN_NODE = "sparkdlc.command.admin";
    private static boolean providerRegistered;
    /** While set, the stand-in answers the administrator node with an explicit no: the test administrator was demoted. / 置位时替身对管理员节点明确答否：测试管理员已被降权。 */
    private static volatile boolean adminRevoked;

    /** Sane lobby box the tests write into the overworld component. / 测试写入主世界组件的合理大厅盒子。 */
    private static Box saneBox() {
        return new Box(1.0, 64.0, 1.0, 9.0, 70.0, 9.0);
    }

    /**
     * The administrator and editor each have one grant. All test players have OP level zero.
     * 管理员和编辑者各自只获授一个节点，所有测试玩家都是 0 级 OP。
     */
    private static void registerProvider() {
        if (!providerRegistered) {
            providerRegistered = true;
            PermissionCheckEvent.EVENT.register((source, permission) -> {
                if (source instanceof net.minecraft.server.command.ServerCommandSource serverSource
                        && serverSource.getEntity() instanceof ServerPlayerEntity player) {
                    String name = player.getGameProfile().getName();
                    if (ADMIN_NAME.equals(name) && ADMIN_NODE.equals(permission)) {
                        return adminRevoked ? TriState.FALSE : TriState.TRUE;
                    }
                    if (EDITOR_NAME.equals(name) && "sparkdlc.command.map.edit".equals(permission)) {
                        return TriState.TRUE;
                    }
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
     * Writes a lobby spawn into the flat variables tree exactly as the client side does — raw keys on purpose,
     * so this test compiles and runs against a product tree that does not know the feature yet.
     * 按客户端的做法把大厅出生点写进扁平变量树——刻意用原始键，这样本测试在尚不认识该功能的产品树上也能编译运行。
     */
    private static NbtCompound lobbyTree(Box area, double x, double y, double z, float yaw, float pitch) {
        NbtCompound variables = new NbtCompound();
        MapEditConfig.writeLobbyReadyArea(variables, area);
        variables.putDouble("spawnPosX", x);
        variables.putDouble("spawnPosY", y);
        variables.putDouble("spawnPosZ", z);
        variables.putFloat("spawnPosYaw", yaw);
        variables.putFloat("spawnPosPitch", pitch);
        return variables;
    }

    /**
     * The oriented lobby spawn is the shared lobby's own configuration, saved in the same packet as the
     * ready area: an administrator's save lands both in the overworld component in one go, exactly finite
     * and exactly oriented, and the packet's values are what {@code SlimeMaps.lobbySpawn} hands to a player
     * moved to the lobby.
     * 带朝向的大厅出生点是共享大厅自己的配置，与准备区同一个包保存：管理员的保存一次性把两者落进主世界组件，
     * 坐标有限、朝向精确，且 {@code SlimeMaps.lobbySpawn} 交给回大厅玩家的正是包里的值。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void lobbySpawnSaveAppliesForAdmin(TestContext context) {
        registerProvider();
        net.minecraft.server.MinecraftServer server = context.getWorld().getServer();
        ServerWorld overworld = server.getOverworld();
        MapVariablesWorldComponent component = MapVariablesWorldComponent.KEY.get(overworld);
        Box before = copyBox(component.getReadyArea());
        MapVariablesWorldComponent.PosWithOrientation spawnBefore = component.getSpawnPos();
        TestPlayer admin = TestPlayer.create(overworld, ADMIN_NAME, GameMode.CREATIVE);
        try {
            MapEditService.handleApply(admin, MapEditApplyC2SPacket.lobbyOnly(lobbyTree(saneBox(), 3.5, 66.0, 4.5, 90.0f, 15.0f)));
            var spawn = component.getSpawnPos();
            check(spawn != null && spawn.pos.x == 3.5 && spawn.pos.y == 66.0 && spawn.pos.z == 4.5
                            && spawn.yaw == 90.0f && spawn.pitch == 15.0f,
                    "the lobby spawn never reached the overworld component: " + (spawn == null ? "null" : spawn.pos + "/" + spawn.yaw + "/" + spawn.pitch));
            var lobby = dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMaps.lobbySpawn(overworld);
            check(lobby.pos.x == 3.5 && lobby.pos.y == 66.0 && lobby.pos.z == 4.5
                            && lobby.yaw == 90.0f && lobby.pitch == 15.0f,
                    "players moved to the lobby would not receive the saved spawn: " + lobby.pos + "/" + lobby.yaw + "/" + lobby.pitch);
        } finally {
            restore(component, before, spawnBefore);
        }
        context.complete();
    }

    /**
     * What the editor saves is what the restart restores: the spawn keys travel into {@code lobby.nbt} in
     * the same atomic write as the ready area, and {@code SharedLobbyConfig.load} hands exactly them back.
     * A lobby save whose tree names no spawn keeps the file's and the component's existing spawn — the
     * behaviour of every packet shape before this feature.
     * 编辑器保存什么，重启就恢复什么：出生点键与准备区在同一次原子写入进入 {@code lobby.nbt}，
     * {@code SharedLobbyConfig.load} 原样交还。未携带出生点的保存保持文件与组件既有出生点——这正是此功能之前
     * 每种包形态的行为。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void lobbySpawnPersistsThroughFileAndAbsentSpawnStays(TestContext context) throws Exception {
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
            MapEditService.handleApply(admin, MapEditApplyC2SPacket.lobbyOnly(lobbyTree(saneBox(), 7.5, 68.0, 8.5, -45.0f, -10.0f)));
            check(Files.isRegularFile(file), "the lobby save never persisted " + file);
            NbtCompound stored = net.minecraft.nbt.NbtIo.readCompressed(file, net.minecraft.nbt.NbtSizeTracker.of(64 * 1024));
            check(stored != null, "the lobby file is unreadable");
            NbtCompound variables = stored.getCompound("MapVariables");
            check(variables.getDouble("spawnPosX") == 7.5 && variables.getDouble("spawnPosY") == 68.0
                            && variables.getDouble("spawnPosZ") == 8.5
                            && variables.getFloat("spawnPosYaw") == -45.0f && variables.getFloat("spawnPosPitch") == -10.0f,
                    "the spawn keys never reached the lobby file: " + variables);

            // Forget the in-memory values and reload: the file alone brings both halves back.
            // 忘掉内存中的值再加载：仅凭文件必须同时恢复两半。
            component.setReadyArea(new Box(0, 0, 0, 0, 0, 0));
            component.setSpawnPos(new MapVariablesWorldComponent.PosWithOrientation(
                    new net.minecraft.util.math.Vec3d(-99.5, 40.0, -99.5), 7.0f, 3.0f));
            dev.caecorthus.sparkdlc.round.mapreset.SharedLobbyConfig.load(server);
            var reloaded = component.getSpawnPos();
            check(reloaded != null && reloaded.pos.x == 7.5 && reloaded.pos.y == 68.0 && reloaded.pos.z == 8.5
                            && reloaded.yaw == -45.0f && reloaded.pitch == -10.0f,
                    "the reload did not restore the saved spawn: " + (reloaded == null ? "null" : reloaded.pos));

            // The legacy shape — no spawn keys in the tree at all — must leave the existing spawn standing.
            // 旧形态——树中完全没有出生点键——必须保持既有出生点不动。
            NbtCompound legacy = new NbtCompound();
            Box wider = new Box(0.0, 64.0, 0.0, 12.0, 72.0, 12.0);
            MapEditConfig.writeLobbyReadyArea(legacy, wider);
            MapEditService.handleApply(admin, MapEditApplyC2SPacket.lobbyOnly(legacy));
            var kept = component.getSpawnPos();
            check(kept != null && kept.pos.x == 7.5 && kept.pos.y == 68.0 && kept.pos.z == 8.5,
                    "a spawn-less save must not touch the existing spawn: " + (kept == null ? "null" : kept.pos));
            NbtCompound rest = net.minecraft.nbt.NbtIo.readCompressed(file, net.minecraft.nbt.NbtSizeTracker.of(64 * 1024))
                    .getCompound("MapVariables");
            check(rest.getDouble("spawnPosX") == 7.5, "a spawn-less save rewrote the file's spawn: " + rest);
        } finally {
            Files.deleteIfExists(file);
            restore(component, before, spawnBefore);
        }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "lobby_selection")
    public void wraithAvailabilityFollowsLobbyAndPortableMapOverrides(TestContext context) {
        var world = context.getWorld();
        var game = dev.doctor4t.wathe.cca.GameWorldComponent.KEY.get(world);
        var wraith = dev.caecorthus.sparkdlc.role.special.wraith.WraithRole.ROLE;
        var kind = MapSelectionSettings.Kind.ROLE;
        boolean enabled = game.isRoleEnabled(wraith);
        try {
            var lobby = new NbtCompound();
            MapSelectionSettings.set(lobby, kind, wraith.identifier(), MapSelectionSettings.Choice.DISABLED);
            MapSelectionSettings.applyLobby(world, lobby);
            check(!game.isRoleEnabled(wraith), "lobby did not disable Wraith");
            var defaults = MapSelectionSettings.lobbyDefaults(world, new NbtCompound());
            check(MapSelectionSettings.choice(defaults, kind, wraith.identifier()) == MapSelectionSettings.Choice.DISABLED,
                    "lobby snapshot lost Wraith");
            for (var role : dev.doctor4t.wathe.api.WatheRoles.ROLES) {
                boolean listed = MapSelectionSettings.choice(defaults, kind, role.identifier()) != MapSelectionSettings.Choice.INHERIT;
                check(listed == MapSelectionSettings.configurable(role), "role catalog mismatch " + role.identifier());
            }
            var map = new NbtCompound();
            var settings = new NbtCompound();
            MapSelectionSettings.applyToComponent(lobby, kind, settings);
            MapSelectionSettings.set(map, kind, wraith.identifier(), MapSelectionSettings.Choice.ENABLED);
            MapSelectionSettings.applyToComponent(map, kind, settings);
            check(settings.getList("DisabledRoles", 8).isEmpty() && !game.isRoleEnabled(wraith), "map changed lobby state");
            MapSelectionSettings.set(map, kind, wraith.identifier(), MapSelectionSettings.Choice.DISABLED);
            MapSelectionSettings.exportOverrides(map);
            check(map.getCompound("GameSettings").getList("DisabledRoles", 8).getString(0).equals("sparkdlc:wraith"),
                    "Wraith override missing from template");
        } finally {
            game.setRoleEnabled(wraith, enabled);
        }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "lobby_selection")
    public void lobbyDefaultsAndGeometrySurviveIndependentEdits(TestContext context) throws Exception {
        registerProvider();
        var server = context.getWorld().getServer();
        var lobby = server.getOverworld();
        var vars = MapVariablesWorldComponent.KEY.get(lobby);
        var area = copyBox(vars.getReadyArea());
        var spawn = vars.getSpawnPos();
        var game = dev.doctor4t.wathe.cca.GameWorldComponent.KEY.get(lobby);
        var traits = dev.caecorthus.sparkdlc.trait.component.TraitWorldComponent.KEY.get(lobby);
        var role = dev.doctor4t.wathe.api.WatheRoles.ROLES.stream()
                .filter(r -> !dev.doctor4t.wathe.api.WatheRoles.SPECIAL_ROLES.contains(r)).findFirst().orElseThrow();
        var trait = net.minecraft.util.Identifier.of("sparkdlc", "introverted");
        boolean oldRole = game.isRoleEnabled(role), oldTrait = traits.isTraitEnabled(trait);
        var file = lobbyFile(context);
        byte[] original = Files.exists(file) ? Files.readAllBytes(file) : null;
        TestPlayer admin = TestPlayer.create(lobby, ADMIN_NAME, GameMode.CREATIVE);
        try {
            MapEditService.handleApply(admin, MapEditApplyC2SPacket.lobbyOnly(lobbyTree(saneBox(), 4.5, 65, 7.5, 72, 12)));
            var patch = new NbtCompound();
            MapSelectionSettings.set(patch, MapSelectionSettings.Kind.ROLE, role.identifier(), MapSelectionSettings.Choice.DISABLED);
            MapSelectionSettings.set(patch, MapSelectionSettings.Kind.TRAIT, trait, MapSelectionSettings.Choice.DISABLED);
            MapEditService.handleApply(admin, MapEditApplyC2SPacket.lobbyOnly(patch));
            check(!game.isRoleEnabled(role) && !traits.isTraitEnabled(trait), "lobby-only switches were ignored");
            game.setRoleEnabled(role, true);
            traits.setTraitEnabled(trait, true);
            SharedLobbyConfig.load(server);
            check(!game.isRoleEnabled(role) && !traits.isTraitEnabled(trait), "lobby file lost disabled entries");
            check(vars.getSpawnPos().yaw == 72 && vars.getSpawnPos().pitch == 12 && saneBox().equals(vars.getReadyArea()),
                    "selection-only save changed lobby geometry");
            var enable = new NbtCompound();
            MapSelectionSettings.set(enable, MapSelectionSettings.Kind.ROLE, role.identifier(), MapSelectionSettings.Choice.ENABLED);
            MapEditService.handleApply(admin, MapEditApplyC2SPacket.lobbyOnly(enable));
            SharedLobbyConfig.save(server, saneBox());
            game.setRoleEnabled(role, false);
            traits.setTraitEnabled(trait, true);
            SharedLobbyConfig.load(server);
            check(game.isRoleEnabled(role) && !traits.isTraitEnabled(trait), "an independent save reverted an enabled or disabled ID");
        } finally {
            game.setRoleEnabled(role, oldRole);
            traits.setTraitEnabled(trait, oldTrait);
            restore(vars, area, spawn);
            if (original == null) Files.deleteIfExists(file); else Files.write(file, original);
        }
        context.complete();
    }

    /**
     * Broken spawn coordinates refuse atomically: a non-finite axis, an out-of-world-height y, a pitch beyond
     * ninety degrees and a missing part of the spawn group each leave both the ready area and the spawn
     * untouched — the half-applied lobby is the failure this rule exists against.
     * 损坏的出生点坐标原子拒绝：非有限轴、超出世界高度的 y、超过九十度的俯仰角以及残缺的出生点组，各自让准备区与
     * 出生点都不动——半应用的大厅正是这条规则要防的失败。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void lobbySpawnSaveRejectsBrokenCoordinates(TestContext context) {
        registerProvider();
        net.minecraft.server.MinecraftServer server = context.getWorld().getServer();
        ServerWorld overworld = server.getOverworld();
        MapVariablesWorldComponent component = MapVariablesWorldComponent.KEY.get(overworld);
        Box before = copyBox(component.getReadyArea());
        MapVariablesWorldComponent.PosWithOrientation spawnBefore = component.getSpawnPos();
        TestPlayer admin = TestPlayer.create(overworld, ADMIN_NAME, GameMode.CREATIVE);
        try {
            double bottom = overworld.getBottomY(), top = overworld.getTopY();
            NbtCompound[] broken = {
                    lobbyTree(saneBox(), Double.NaN, 66.0, 4.5, 90.0f, 15.0f),
                    lobbyTree(saneBox(), 3.5, top + 8.0, 4.5, 90.0f, 15.0f),
                    lobbyTree(saneBox(), 3.5, bottom - 8.0, 4.5, 90.0f, 15.0f),
                    lobbyTree(saneBox(), 3.5, 66.0, 4.5, 90.0f, 120.0f),
                    lobbyTree(saneBox(), 3.5, 66.0, 4.5, Float.POSITIVE_INFINITY, 15.0f),
                    lobbyTree(saneBox(), 3.5, 66.0, 30_000_000.0, 90.0f, 15.0f)
            };
            for (NbtCompound tree : broken) {
                MapEditService.handleApply(admin, MapEditApplyC2SPacket.lobbyOnly(tree));
                check(sameBox(before, component.getReadyArea()),
                        "broken spawn coordinates moved the ready area: " + tree);
                var spawn = component.getSpawnPos();
                boolean unchanged = spawnBefore == null ? spawn == null
                        : spawn != null && spawn.pos.equals(spawnBefore.pos) && spawn.yaw == spawnBefore.yaw && spawn.pitch == spawnBefore.pitch;
                check(unchanged, "broken spawn coordinates moved the spawn: " + tree);
            }
            // A partial spawn group is the hand-crafted shape of a corrupt input field: present in part means
            // invalid in full. / 残缺的出生点组是输入框损坏的手工形态：残缺出现即整体非法。
            NbtCompound partial = new NbtCompound();
            MapEditConfig.writeLobbyReadyArea(partial, saneBox());
            partial.putDouble("spawnPosX", 3.5);
            MapEditService.handleApply(admin, MapEditApplyC2SPacket.lobbyOnly(partial));
            check(sameBox(before, component.getReadyArea()), "a partial spawn group moved the ready area");
        } finally {
            restore(component, before, spawnBefore);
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

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void toolCommandsArePermissionGatedAndTheirActionsRoundTrip(TestContext context) {
        registerProvider();
        var dispatcher = new com.mojang.brigadier.CommandDispatcher<net.minecraft.server.command.ServerCommandSource>();
        dev.caecorthus.sparkdlc.mapedit.MapEditCommand.register(dispatcher);
        TestPlayer admin = TestPlayer.create(context.getWorld(), ADMIN_NAME, GameMode.CREATIVE);
        TestPlayer user = TestPlayer.create(context.getWorld(), USER_NAME, GameMode.SURVIVAL);
        for (String command : new String[]{"sparkdlc map edit", "sparkdlc map edit on", "sparkdlc map edit off"}) {
            var allowed = dispatcher.parse(command, admin.getCommandSource());
            check(!allowed.getReader().canRead() && allowed.getContext().getCommand() != null,
                    "the administrator cannot use " + command);
            var refused = dispatcher.parse(command, user.getCommandSource());
            check(refused.getContext().getCommand() == null, "the administrator gate allowed a normal player: " + command);
        }
        RegistryByteBuf buf = new RegistryByteBuf(Unpooled.buffer(), context.getWorld().getRegistryManager());
        try {
            for (int action = 0; action <= 2; action++) {
                var packet = new dev.caecorthus.sparkdlc.mapedit.net.OpenMapEditorS2CPacket(action);
                dev.caecorthus.sparkdlc.mapedit.net.OpenMapEditorS2CPacket.CODEC.encode(buf, packet);
                check(dev.caecorthus.sparkdlc.mapedit.net.OpenMapEditorS2CPacket.CODEC.decode(buf).action() == action,
                        "the authorized tool action did not survive its wire codec: " + action);
            }
            check(dev.caecorthus.sparkdlc.mapedit.MapMaintenanceService.mayMaintain(admin)
                            && !dev.caecorthus.sparkdlc.mapedit.MapMaintenanceService.mayMaintain(user),
                    "legacy adaptation lost the maintenance administrator gate");
            for (int action = 0; action <= dev.caecorthus.sparkdlc.mapedit.net.MapEditMaintenanceC2SPacket.IMPORT_SOURCE; action++) {
                var packet = new dev.caecorthus.sparkdlc.mapedit.net.MapEditMaintenanceC2SPacket(
                        Identifier.of("wathe", "legacy_codec"), action, "wathe:legacy_codec", 7123L);
                dev.caecorthus.sparkdlc.mapedit.net.MapEditMaintenanceC2SPacket.CODEC.encode(buf, packet);
                check(packet.equals(dev.caecorthus.sparkdlc.mapedit.net.MapEditMaintenanceC2SPacket.CODEC.decode(buf)),
                        "maintenance/adaptation action lost identity or confirmation across the wire: " + action);
            }
        } finally { buf.release(); }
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
            // A reused test world can carry a valid legacy lobby; this case is the fresh, unconfigured state.
            component.setReadyArea(new Box(0, 0, 0, 0, 0, 0));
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
        Path storeDir = dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeImportLayout.templatesRoot(
                server.getSavePath(net.minecraft.util.WorldSavePath.ROOT));
        for (String suffix : java.util.List.of(".sdraft", ".srecovery", ".sresetdraft")) {
            Files.deleteIfExists(storeDir.resolve("_drafts/minecraft=3aoverworld" + suffix));
        }
        var store = new dev.caecorthus.sparkdlc.round.mapreset.slime.storage.SlimeTemplateStore(storeDir);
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
        TestPlayer editor = TestPlayer.create(overworld, EDITOR_NAME, GameMode.ADVENTURE);
        registerPlayer(server, editor);
        boolean[] authoredDaylight = new boolean[1];
        java.util.List<TimedStep> steps = new java.util.ArrayList<>();

        steps.add(new TimedStep("fixture", ctx -> {
            registerOverworldAsMap();
            writeOverworldTemplate(server);
            authoredDaylight[0] = overworld.getGameRules().getBoolean(net.minecraft.world.GameRules.DO_DAYLIGHT_CYCLE);
            MapEditService.clearSessions();
            MapEditService.handleOpen(editor, mapId);
            return true;
        }, 20));

        steps.add(new TimedStep("inside-copy", ctx -> {
            var session = dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapEdits.current(editor);
            if (session == null || session.world() == null) return false;
            return editor.getServerWorld() == session.world();
        }, 2000));

        steps.add(new TimedStep("editor-map-control-permission", ctx -> {
            var control = dev.caecorthus.sparkdlc.round.mapcontrol.MapControl.state(server);
            var before = new java.util.HashSet<>(control.disabledMaps());
            try {
                dev.caecorthus.sparkdlc.round.mapcontrol.MapControl.open(server, mapId);
                TestPlayer admin = TestPlayer.create(overworld, ADMIN_NAME, GameMode.ADVENTURE);
                var disable = new dev.caecorthus.sparkdlc.mapedit.net.MapEditMaintenanceC2SPacket(mapId,
                        dev.caecorthus.sparkdlc.mapedit.net.MapEditMaintenanceC2SPacket.DISABLE_VOTING, "");
                dev.caecorthus.sparkdlc.mapedit.MapMaintenanceService.handle(editor, disable);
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
            var session = dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapEdits.current(editor);
            ServerWorld copy = session.world();
            ctx.assertTrue(editor.interactionManager.getGameMode() == GameMode.CREATIVE,
                    "the editor was not switched to creative inside the copy");
            ctx.assertTrue(!copy.getGameRules().getBoolean(net.minecraft.world.GameRules.DO_DAYLIGHT_CYCLE),
                    "default edit mode must hold the daylight cycle");
            MapEditService.handleSimulation(editor, true);
            ctx.assertTrue(dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapEdits.simulating(mapId),
                    "the simulation switch did not engage inside the copy");
            ctx.assertTrue(copy.getGameRules().getBoolean(net.minecraft.world.GameRules.DO_DAYLIGHT_CYCLE) == authoredDaylight[0],
                    "the authored daylight rule was not restored under full simulation");
            MapEditService.handleSimulation(editor, false);
            ctx.assertTrue(!copy.getGameRules().getBoolean(net.minecraft.world.GameRules.DO_DAYLIGHT_CYCLE),
                    "the edit-mode suppression was not re-applied");
            return true;
        }, 10));

        steps.add(new TimedStep("personal-block-discard", ctx -> {
            ctx.assertTrue(dev.caecorthus.sparkdlc.compat.mapcontent.task.MapTaskPointEditor.authorized(editor),
                    "the editor cannot configure task points in the editing copy");
            verifyPersonalBlockDiscard(ctx, editor, mapId);
            verifyAuthoritativeNavigation(ctx, editor, mapId);
            return true;
        }, 20));

        steps.add(new TimedStep("close-request", ctx -> {
            MapEditService.handleClose(editor);
            return true;
        }, 10));

        steps.add(new TimedStep("close-settled", ctx -> {
            var session = dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapEdits.current(editor);
            // The storage future removes membership before the service's queued completion
            // restores the lobby state; wait for the whole close contract, not just its first phase.
            if (session != null || editor.getServerWorld() != overworld
                    || editor.interactionManager.getGameMode() != GameMode.ADVENTURE) {
                if (server.getTicks() % 200 == 0) dev.caecorthus.sparkdlc.SparkDLC.LOGGER.info(
                        "[mapedit-service-audit] close pending membership={} world={} mode={}",
                        session != null, editor.getServerWorld().getRegistryKey().getValue(), editor.interactionManager.getGameMode());
                return false;
            }
            ctx.assertTrue(editor.getServerWorld() == overworld,
                    "the editor was not returned to the lobby after the durable save");
            ctx.assertTrue(editor.interactionManager.getGameMode() == GameMode.ADVENTURE,
                    "the editor's game mode was not restored after the close");
            return true;
        }, 2000));

        steps.add(new TimedStep("reopen", ctx -> {
            MapEditService.handleOpen(editor, mapId);
            return true;
        }, 20));

        steps.add(new TimedStep("inside-copy-again", ctx -> {
            var session = dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapEdits.current(editor);
            if (session == null || session.world() == null) return false;
            return editor.getServerWorld() == session.world();
        }, 2000));

        steps.add(new TimedStep("teleport-out", ctx -> {
            // The external teleport: not the exit flow, not a disconnect — an outside force. The
            // request one tick later is deterministic stale input — the member physically stands
            // outside the copy, so the switch must stay off — and it arrives before the sweep has
            // had its first chance to end the membership.
            // 外部传送：不是退出流程，不是断线——外部力量。一刻之后的请求是确定性的过期输入——
            // 成员身体上站在副本外，开关必须保持关闭——且它赶在清扫第一次有机会结束成员资格之前到达。
            var spawn = overworld.getSpawnPos();
            editor.teleport(overworld, spawn.getX() + 0.5, spawn.getY() + 2, spawn.getZ() + 0.5, 0, 0);
            MapEditService.handleSimulation(editor, true);
            ctx.assertTrue(!dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapEdits.simulating(mapId),
                    "a simulation request from outside the copy was accepted");
            return true;
        }, 10));

        steps.add(new TimedStep("sweep-membership-ended", ctx -> {
            return dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapEdits.current(editor) == null;
        }, 1000));

        steps.add(new TimedStep("sweep-check", ctx -> {
            ctx.assertTrue(dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapEdits.current(editor) == null,
                    "the membership survived the external departure");
            ctx.assertTrue(editor.getServerWorld() == overworld,
                    "the sweep moved the player away from where the external teleport put them");
            ctx.assertTrue(editor.interactionManager.getGameMode() == GameMode.ADVENTURE,
                    "the editor kept creative mode outside the editing copy");
            MapEditService.handleOpen(editor, mapId);
            return true;
        }, 10));

        steps.add(new TimedStep("disconnect-in-copy", ctx -> {
            if (editor.getServerWorld() == overworld) return false;
            MapEditService.handleDisconnect(editor);
            ctx.assertTrue(editor.interactionManager.getGameMode() == GameMode.ADVENTURE,
                    "the editor disconnected with the copy's creative mode");
            unregisterPlayer(server, editor);
            return true;
        }, 2000));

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

        private static void verifyAuthoritativeNavigation(TestContext ctx, TestPlayer editor, Identifier mapId) {
            var before = dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapEdits.draftConfig(mapId);
            var configured = before.copy();
            MapEditConfig.writeOrientedPos(configured, "spawnPos", new MapEditConfig.OrientedPos(2.5, 80, 3.5, 95, 15));
            MapEditConfig.writeOrientedPos(configured, "spectatorSpawnPos", new MapEditConfig.OrientedPos(4.5, 82, 6.5, -30, 10));
            MapEditConfig.writeRooms(configured, List.of(new MapEditConfig.Room(List.of(
                    MapEditConfig.spawnFrom(new net.minecraft.util.math.Vec3d(3.25, 81, 5.75), 120, -10)), 1, "test")));
            var lobby = MapVariablesWorldComponent.KEY.get(ctx.getWorld().getServer().getOverworld());
            Box readyArea = copyBox(lobby.getReadyArea());
            NbtCompound variables = new NbtCompound();
            MapEditConfig.writeLobbyReadyArea(variables, saneBox().offset(20, 0, 20));
            MapEditService.handleApply(editor, new MapEditApplyC2SPacket(mapId, before, configured, variables, false));
            check(sameBox(readyArea, lobby.getReadyArea()), "an editor changed the lobby through a map edit");
            long revision = dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapEdits.configRevision(mapId);
            var roomRequest = new dev.caecorthus.sparkdlc.mapedit.net.MapEditNavigateC2SPacket(mapId, revision, 2, 0, 0);
            var buf = new RegistryByteBuf(Unpooled.buffer(), editor.getServerWorld().getRegistryManager());
            try {
                dev.caecorthus.sparkdlc.mapedit.net.MapEditNavigateC2SPacket.CODEC.encode(buf, roomRequest);
                check(roomRequest.equals(dev.caecorthus.sparkdlc.mapedit.net.MapEditNavigateC2SPacket.CODEC.decode(buf)),
                        "navigation payload did not round-trip");
            } finally { buf.release(); }
            editor.fallDistance = 100;
            MapEditService.handleNavigate(editor, roomRequest);
            check(editor.getPos().equals(new net.minecraft.util.math.Vec3d(3.25, 81, 5.75))
                    && editor.getYaw() == 120 && editor.getPitch() == -10 && editor.fallDistance == 0,
                    "room navigation did not use authoritative position and orientation");
            var atRoom = editor.getPos();
            MapEditService.handleNavigate(editor, new dev.caecorthus.sparkdlc.mapedit.net.MapEditNavigateC2SPacket(mapId, revision, 2, 99, 0));
            MapEditService.handleNavigate(editor, new dev.caecorthus.sparkdlc.mapedit.net.MapEditNavigateC2SPacket(mapId, revision - 1, 0, -1, -1));
            check(editor.getPos().equals(atRoom), "invalid room index or stale revision moved the editor");
            TestPlayer outsider = TestPlayer.create(editor.getServerWorld(), USER_NAME, GameMode.SURVIVAL);
            var outsiderPosition = outsider.getPos();
            MapEditService.handleNavigate(outsider, roomRequest);
            check(outsider.getPos().equals(outsiderPosition), "navigation granted an unauthorized player a teleport");
            MapEditService.handleNavigate(editor, new dev.caecorthus.sparkdlc.mapedit.net.MapEditNavigateC2SPacket(mapId, revision, 0, -1, -1));
            check(editor.getPos().equals(new net.minecraft.util.math.Vec3d(2.5, 80, 3.5)), "map spawn navigation failed");
            MapEditService.handleNavigate(editor, new dev.caecorthus.sparkdlc.mapedit.net.MapEditNavigateC2SPacket(mapId, revision, 1, -1, -1));
            check(editor.getPos().equals(new net.minecraft.util.math.Vec3d(4.5, 82, 6.5)), "spectator navigation failed");
            check(dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapEdits.writeConfig(mapId, before, revision),
                    "navigation fixture did not restore config");
        }

    // ---------------------------------------------------------------------------------------------
    // Merge rules: the echo of a staged write, rooms by identity / 合并规则：暂存写入的回显、按身份合并房间
    // ---------------------------------------------------------------------------------------------

    private static dev.caecorthus.sparkdlc.mapedit.MapEditSpawnPoint point(double x) {
        return new dev.caecorthus.sparkdlc.mapedit.MapEditSpawnPoint(x, 64.0, x, 0.0F, 0.0F);
    }

    private static MapEditConfig.Room room(String name, double... xs) {
        List<dev.caecorthus.sparkdlc.mapedit.MapEditSpawnPoint> points = new java.util.ArrayList<>();
        for (double x : xs) points.add(point(x));
        return new MapEditConfig.Room(points, points.size(), name);
    }

    private static NbtCompound configWith(Box playArea, List<MapEditConfig.Room> rooms) {
        NbtCompound config = new NbtCompound();
        MapEditConfig.writeBox(config, "playArea", playArea);
        MapEditConfig.writeRooms(config, rooms);
        return config;
    }

    /**
     * The quick undo. The working copy is staged to the server about every 350 ms with the last pushed draft as
     * its base; the user changes the play area (v0 to v1), the staged write leaves, and before its echo returns
     * the user undoes the change. The echo carries v1 while the working copy is v0 again — equal to the base — so
     * the plain three-way merge read the field as untouched and put v1 back. Merged against the copy that was
     * actually sent, the undo stays, still counts as a local change, and the next staged write takes v1 back out
     * of the shared draft.
     * 快速撤销。工作副本大约每 350 ms 以上次推送的草稿为基础暂存到服务端；用户改了游玩区域（v0 到 v1），暂存写入发出，
     * 回显返回之前用户撤销了修改。回显带着 v1，而工作副本又是 v0——与基础相等——于是普通三路合并把该字段读成没动过并把 v1
     * 放了回来。以实际发送的副本为准合并时，撤销得以保留、仍算本地修改，下一次暂存写入便把 v1 从共享草稿中撤回。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void stagedEchoKeepsAQuickUndo(TestContext context) {
        Box before = new Box(0, 60, 0, 10, 70, 10);
        Box after = new Box(0, 60, 0, 20, 70, 20);
        List<MapEditConfig.Room> rooms = List.of(room("a", 1, 2));
        NbtCompound v0 = configWith(before, rooms);
        NbtCompound v1 = configWith(after, rooms);

        // The server's own merge of the staged write: base v0, draft v0, mine v1.
        NbtCompound draft = MapEditConfig.mergeFields(v0, v0, v1);
        check(after.equals(MapEditConfig.playArea(draft)), "the staged write did not reach the draft: " + draft);

        // The echo arrives after the undo: base v0, sent v1, theirs v1, working v0 again.
        NbtCompound working = v0.copy();
        NbtCompound merged = MapEditConfig.mergeEcho(v0, v1, draft, working);
        check(before.equals(MapEditConfig.playArea(merged)),
                "the echo of the user's own staged write put the undone play area back: " + MapEditConfig.playArea(merged));
        NbtCompound sent = MapEditConfig.advanceSent(v1, working, merged);
        check(after.equals(MapEditConfig.playArea(sent)),
                "the undone field stopped counting against the copy that was sent");
        check(!merged.equals(draft), "the undo no longer differs from the draft, so nothing would be staged again");

        // The next staged write (base = the pushed draft, mine = the undone copy) takes v1 back out of the draft.
        NbtCompound corrected = MapEditConfig.mergeFields(draft, draft, merged);
        check(before.equals(MapEditConfig.playArea(corrected)), "the next staged write did not undo the draft");
        NbtCompound settled = MapEditConfig.mergeEcho(draft, merged, corrected, merged);
        check(settled.equals(corrected), "the second echo did not settle on the shared draft");

        // Without an undo the echo is simply taken, and a later change by somebody else follows the server.
        NbtCompound kept = MapEditConfig.mergeEcho(v0, v1, draft, v1.copy());
        check(kept.equals(draft), "an unchanged working copy did not follow its own echo");
        NbtCompound keptSent = MapEditConfig.advanceSent(v1, v1, kept);
        NbtCompound theirs = draft.copy();
        MapEditConfig.writeOrientedPos(theirs, "spawnPos", new MapEditConfig.OrientedPos(3.5, 65, 3.5, 90, 0));
        NbtCompound followed = MapEditConfig.mergeEcho(draft, keptSent, theirs, kept);
        check(followed.equals(theirs), "a collaborator's later change was not adopted: " + followed);

        // A change made after the send and before the echo is the user's too.
        Box again = new Box(0, 60, 0, 30, 70, 30);
        NbtCompound changedAgain = configWith(again, rooms);
        NbtCompound stillMine = MapEditConfig.mergeEcho(v0, v1, draft, changedAgain);
        check(again.equals(MapEditConfig.playArea(stillMine)), "a change made while the echo was on its way was lost");

        // On a slow connection the undone copy is staged a second time before the first echo returns. That second
        // write carries the play area unchanged against its base, so the server leaves v1 standing — and so must
        // the record of what was sent, or the late echo would count as confirmed and put v1 back.
        // 网络慢时，已撤销的副本会在首个回显返回之前被第二次暂存。第二次写入相对其基础原样携带游玩区域，服务端因此保留 v1
        // ——已发送内容的记录也必须如此，否则迟到的回显会被当作已确认并把 v1 放回来。
        NbtCompound sentOnce = MapEditConfig.accumulateSent(null, v0, v1);
        NbtCompound sentTwice = MapEditConfig.accumulateSent(sentOnce, v0, v0);
        check(after.equals(MapEditConfig.playArea(sentTwice)),
                "re-sending the undone value forgot the write that is still on its way");
        NbtCompound serverAfterBoth = MapEditConfig.mergeFields(v0, MapEditConfig.mergeFields(v0, v0, v1), v0);
        check(after.equals(MapEditConfig.playArea(serverAfterBoth)), "the server model of the two writes is wrong");
        NbtCompound lateEcho = MapEditConfig.mergeEcho(v0, sentTwice, serverAfterBoth, v0.copy());
        check(before.equals(MapEditConfig.playArea(lateEcho)), "a late echo put the undone play area back");
        // A write that does change the field replaces what was sent before it.
        check(again.equals(MapEditConfig.playArea(MapEditConfig.accumulateSent(sentOnce, v0, changedAgain))),
                "a newer write did not replace the sent value");
        context.complete();
    }

    /**
     * Rooms merge by what they are, not by where they stand in the list. Wathe stores a plain list and the index is
     * the room number, so the old per-index merge moved one editor's change onto the wrong room as soon as the
     * other deleted an earlier room, and of two rooms appended at the same index only one survived.
     * 房间按它们是什么合并，而不是按在列表中的位置。Wathe 存的是普通列表、下标即房间号，旧的按下标合并在一名编辑者删除了
     * 靠前的房间时，会把另一名编辑者的修改挪到错误的房间上；在同一下标追加的两个房间也只有一个留下。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void roomsMergeByIdentity(TestContext context) {
        MapEditConfig.Room a = room("a", 1), b = room("b", 2), c = room("c", 3);
        MapEditConfig.Room cGrown = room("c", 3, 30);
        List<MapEditConfig.Room> base = List.of(a, b, c);

        // One deletes the first room, the other adds a spawn point to the last: both happen, on the right rooms.
        check(MapEditConfig.mergeRooms(base, List.of(b, c), List.of(a, b, cGrown)).equals(List.of(b, cGrown)),
                "their delete and my edit: " + MapEditConfig.mergeRooms(base, List.of(b, c), List.of(a, b, cGrown)));
        check(MapEditConfig.mergeRooms(base, List.of(a, b, cGrown), List.of(b, c)).equals(List.of(b, cGrown)),
                "my delete and their edit: " + MapEditConfig.mergeRooms(base, List.of(a, b, cGrown), List.of(b, c)));

        // Two rooms appended at the same index are two rooms; theirs first, then mine.
        MapEditConfig.Room theirsNew = room("t", 7), mineNew = room("m", 8);
        check(MapEditConfig.mergeRooms(List.of(a), List.of(a, theirsNew), List.of(a, mineNew))
                        .equals(List.of(a, theirsNew, mineNew)),
                "two appended rooms: " + MapEditConfig.mergeRooms(List.of(a), List.of(a, theirsNew), List.of(a, mineNew)));

        // The echo of my own append is the same room, not a second one; a further append of mine still counts.
        check(MapEditConfig.mergeRooms(List.of(a), List.of(a, mineNew), List.of(a, mineNew)).equals(List.of(a, mineNew)),
                "the echo of my own append duplicated the room");
        check(MapEditConfig.mergeRooms(List.of(a), List.of(a, mineNew, theirsNew), List.of(a, mineNew, c))
                        .equals(List.of(a, mineNew, theirsNew, c)),
                "an append on top of the echo: "
                        + MapEditConfig.mergeRooms(List.of(a), List.of(a, mineNew, theirsNew), List.of(a, mineNew, c)));

        // Both change the same room in different ways: their new name and my new spawn point both hold.
        MapEditConfig.Room renamed = room("lounge", 2);
        MapEditConfig.Room grown = room("b", 2, 20);
        List<MapEditConfig.Room> both = MapEditConfig.mergeRooms(base, List.of(a, renamed, c), List.of(a, grown, c));
        check(both.equals(List.of(a, room("lounge", 2, 20), c)), "a rename and a new spawn point in one room: " + both);

        // A room they deleted while I was changing it stays, with my change; one I deleted stays deleted.
        check(MapEditConfig.mergeRooms(base, List.of(a, c), List.of(a, grown, c)).equals(List.of(a, grown, c)),
                "their delete of a room I changed");
        check(MapEditConfig.mergeRooms(base, List.of(a, renamed, c), List.of(a, c)).equals(List.of(a, c)),
                "my delete of a room they changed");

        // An explicit capacity is a field of its own: their capacity survives my new spawn point.
        MapEditConfig.Room capped = new MapEditConfig.Room(b.spawnPoints(), 5, "b");
        List<MapEditConfig.Room> capacity = MapEditConfig.mergeRooms(base, List.of(a, capped, c), List.of(a, grown, c));
        check(capacity.get(1).maxPlayers() == 5 && capacity.get(1).spawnPoints().size() == 2,
                "their capacity and my spawn point: " + capacity.get(1));

        // The whole tree: the merge writes rooms exactly as Wathe stores them, and an untouched side is taken as is.
        NbtCompound baseConfig = configWith(saneBox(), base);
        NbtCompound theirConfig = configWith(saneBox(), List.of(b, c));
        NbtCompound myConfig = configWith(saneBox(), List.of(a, b, cGrown));
        check(MapEditConfig.rooms(MapEditConfig.mergeFields(baseConfig, theirConfig, myConfig)).equals(List.of(b, cGrown)),
                "the tree merge did not go through the room merge");
        check(MapEditConfig.mergeFields(baseConfig, theirConfig, baseConfig).equals(theirConfig),
                "an untouched working copy did not follow the draft verbatim");
        check(!roomsList(MapEditConfig.mergeFields(baseConfig, theirConfig, myConfig)).getCompound(0)
                        .contains(MapEditConfig.KEY_MAX_PLAYERS, NbtElement.INT_TYPE),
                "the merge wrote a capacity Wathe leaves absent");
        context.complete();
    }

    /**
     * The map list goes to every online administrator, so the writer must stay inside the limits its own reader
     * enforces: more maps than one packet carries, names longer than the reader accepts and more editors than it
     * allows all encode, decode, and tell the client how many maps were left out.
     * 地图列表发给每名在线管理员，因此写入端必须守在自己读取端执行的上限之内：超过单包容量的地图数、超过读取端接受长度的名字、
     * 超过其允许数量的编辑者，全部都能编码、解码，并告诉客户端省略了多少张地图。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void mapListStaysInsideItsReaderLimits(TestContext context) {
        int limit = dev.caecorthus.sparkdlc.mapedit.net.MapEditMapListS2CPacket.MAX_MAPS;
        int nameLimit = dev.caecorthus.sparkdlc.mapedit.net.MapEditMapListS2CPacket.MAX_NAME_LENGTH;
        int editorLimit = dev.caecorthus.sparkdlc.mapedit.net.MapEditMapListS2CPacket.MAX_EDITORS;
        List<dev.caecorthus.sparkdlc.mapedit.net.MapEditMapListS2CPacket.Entry> entries = new java.util.ArrayList<>();
        List<String> crowd = new java.util.ArrayList<>();
        for (int i = 0; i < editorLimit + 6; i++) crowd.add("editor" + i);
        // An astral character straddling the cut must not be split into a lone surrogate.
        String longName = "x".repeat(nameLimit - 2) + "🚀" + "y".repeat(40);
        for (int i = 0; i < limit + 44; i++) {
            NbtCompound info = new NbtCompound();
            info.putInt("index", i);
            entries.add(new dev.caecorthus.sparkdlc.mapedit.net.MapEditMapListS2CPacket.Entry(
                    Identifier.of("sparkdlc", "list_test_" + i), i == 0 ? longName : "Map " + i,
                    i == 0 ? crowd : List.of(), info));
        }
        RegistryByteBuf buf = new RegistryByteBuf(Unpooled.buffer(), context.getWorld().getRegistryManager());
        try {
            dev.caecorthus.sparkdlc.mapedit.net.MapEditMapListS2CPacket.CODEC.encode(buf,
                    new dev.caecorthus.sparkdlc.mapedit.net.MapEditMapListS2CPacket(entries));
            var decoded = dev.caecorthus.sparkdlc.mapedit.net.MapEditMapListS2CPacket.CODEC.decode(buf);
            check(buf.readableBytes() == 0, "the map list left " + buf.readableBytes() + " unread bytes");
            check(decoded.maps().size() == limit, "expected " + limit + " maps, decoded " + decoded.maps().size());
            check(decoded.omitted() == 44, "expected 44 omitted maps, decoded " + decoded.omitted());
            var first = decoded.maps().get(0);
            check(first.displayName().length() <= nameLimit && first.displayName().startsWith("x".repeat(nameLimit - 2))
                            && !Character.isSurrogate(first.displayName().charAt(first.displayName().length() - 2)),
                    "the long name was not clamped cleanly: length " + first.displayName().length());
            check(first.editors().size() == editorLimit, "expected " + editorLimit + " editors, decoded " + first.editors().size());
            check(decoded.maps().get(limit - 1).info().getInt("index") == limit - 1, "the entries lost their order");

            // A list whose entries are heavy stops at the byte budget instead of the map count.
            List<dev.caecorthus.sparkdlc.mapedit.net.MapEditMapListS2CPacket.Entry> heavy = new java.util.ArrayList<>();
            for (int i = 0; i < 200; i++) {
                NbtCompound info = new NbtCompound();
                info.putByteArray("payload", new byte[8 * 1024]);
                heavy.add(new dev.caecorthus.sparkdlc.mapedit.net.MapEditMapListS2CPacket.Entry(
                        Identifier.of("sparkdlc", "heavy_" + i), "Heavy " + i, List.of(), info));
            }
            buf.clear();
            dev.caecorthus.sparkdlc.mapedit.net.MapEditMapListS2CPacket.CODEC.encode(buf,
                    new dev.caecorthus.sparkdlc.mapedit.net.MapEditMapListS2CPacket(heavy));
            check(buf.readableBytes() <= dev.caecorthus.sparkdlc.mapedit.net.MapEditMapListS2CPacket.MAX_BYTES + 16,
                    "the heavy list encoded to " + buf.readableBytes() + " bytes");
            var decodedHeavy = dev.caecorthus.sparkdlc.mapedit.net.MapEditMapListS2CPacket.CODEC.decode(buf);
            check(decodedHeavy.maps().size() > 0 && decodedHeavy.maps().size() < 200
                            && decodedHeavy.maps().size() + decodedHeavy.omitted() == 200,
                    "the heavy list decoded " + decodedHeavy.maps().size() + " maps and " + decodedHeavy.omitted() + " omitted");
        } finally {
            buf.release();
        }
        context.complete();
    }

    /**
     * A personal discard that cannot be written leaves the undo list alone: working out what the discard would
     * restore changes nothing, and only the commit after a successful write consumes the entries. The old single
     * step consumed them first, so a discard refused by a running reset lost the list without reverting anything.
     * 写不进去的个人丢弃不动撤销列表：算出丢弃会恢复成什么并不改动任何东西，只有写入成功后的提交才消耗条目。旧的一步式做法
     * 先消耗条目，于是被进行中的重置拒绝的丢弃什么都没回退却丢了列表。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void refusedDiscardKeepsThePersonalUndoList(TestContext context) {
        Identifier mapId = Identifier.of("sparkdlc", "ledger_atomic_test");
        UUID editor = UUID.randomUUID();
        NbtCompound before = configWith(new Box(0, 60, 0, 10, 70, 10), List.of());
        NbtCompound after = configWith(new Box(0, 60, 0, 20, 70, 20), List.of());
        dev.caecorthus.sparkdlc.mapedit.MapEditChangeLedger.clear(mapId);
        try {
            dev.caecorthus.sparkdlc.mapedit.MapEditChangeLedger.recordConfig(mapId, editor, before, after);
            int recorded = dev.caecorthus.sparkdlc.mapedit.MapEditChangeLedger.counts(mapId, editor).mine();
            check(recorded > 0, "the fixture recorded no configuration change");
            var plan = dev.caecorthus.sparkdlc.mapedit.MapEditChangeLedger.planDiscardMine(mapId, editor, after);
            check(plan.result().reverted() > 0 && plan.result().restored().equals(before),
                    "the plan does not restore the configuration: " + plan.result());
            check(dev.caecorthus.sparkdlc.mapedit.MapEditChangeLedger.counts(mapId, editor).mine() == recorded,
                    "planning a discard already consumed the undo list");
            // The write was refused: nothing is committed, and the same discard can be asked again later.
            var again = dev.caecorthus.sparkdlc.mapedit.MapEditChangeLedger.planDiscardMine(mapId, editor, after);
            check(again.result().reverted() == plan.result().reverted(), "the second plan differs from the first");
            dev.caecorthus.sparkdlc.mapedit.MapEditChangeLedger.commitDiscardMine(mapId, again);
            check(dev.caecorthus.sparkdlc.mapedit.MapEditChangeLedger.counts(mapId, editor).mine() == 0,
                    "the committed discard left entries behind");
        } finally {
            dev.caecorthus.sparkdlc.mapedit.MapEditChangeLedger.clear(mapId);
        }
        context.complete();
    }

    // ---------------------------------------------------------------------------------------------
    // Session gates: a running round, a failed load, a lost permission / 会话关卡：进行中的对局、加载失败、失去权限
    // ---------------------------------------------------------------------------------------------

    private static boolean near(ServerPlayerEntity player, net.minecraft.util.math.Vec3d pos) {
        return player.getPos().squaredDistanceTo(pos) < 0.0001;
    }

    /**
     * A living participant of a running round cannot open an editing session — it would take them out of the
     * round world into creative while the round still counts them alive. The dead, spectators without a role and
     * everybody once the round is over may open.
     * 进行中对局的存活参与者不能打开编辑会话——那会把他们带出对局世界并切到创造模式，而对局仍把他们算作存活。死者、没有职业的
     * 旁观者，以及对局结束后的所有人都可以打开。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "mapedit_service_round_gate", tickLimit = 400)
    public void openIsRefusedForALivingRoundParticipant(TestContext context) throws Exception {
        registerProvider();
        net.minecraft.server.MinecraftServer server = context.getWorld().getServer();
        ServerWorld overworld = server.getOverworld();
        Identifier mapId = net.minecraft.world.World.OVERWORLD.getValue();
        TestPlayer admin = TestPlayer.create(overworld, ADMIN_NAME, GameMode.ADVENTURE);
        TestPlayer dead = TestPlayer.create(overworld, ADMIN_NAME, GameMode.ADVENTURE);
        TestPlayer watcher = TestPlayer.create(overworld, ADMIN_NAME, GameMode.SPECTATOR);
        registerPlayer(server, admin);
        var spawn = overworld.getSpawnPos();
        var stand = new net.minecraft.util.math.Vec3d(spawn.getX() + 11.5, spawn.getY() + 3, spawn.getZ() - 9.5);
        admin.refreshPositionAndAngles(stand.x, stand.y, stand.z, 40, 10);
        var game = dev.doctor4t.wathe.cca.GameWorldComponent.KEY.get(overworld);
        var statusBefore = game.getGameStatus();
        try {
            registerOverworldAsMap();
            writeOverworldTemplate(server);
            MapEditService.clearSessions();
            game.setGameStatus(dev.doctor4t.wathe.cca.GameWorldComponent.GameStatus.ACTIVE);
            game.addRole(admin.getUuid(), dev.doctor4t.wathe.api.WatheRoles.CIVILIAN);
            game.addRole(dead.getUuid(), dev.doctor4t.wathe.api.WatheRoles.CIVILIAN);
            game.markPlayerDead(dead.getUuid());
            check(MapEditService.isLivingRoundParticipant(admin), "a living player with a role is a round participant");
            check(!MapEditService.isLivingRoundParticipant(dead), "a dead player is no longer a living participant");
            check(!MapEditService.isLivingRoundParticipant(watcher), "a spectator without a role is no participant");

            MapEditService.handleOpen(admin, mapId);
            check(dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapEdits.current(admin) == null,
                    "a living round participant was given an editing session");
            check(admin.getServerWorld() == overworld && near(admin, stand)
                            && admin.interactionManager.getGameMode() == GameMode.ADVENTURE,
                    "the refused open moved the player or changed their game mode");

            // The same request once the round is over is an ordinary open.
            game.setGameStatus(dev.doctor4t.wathe.cca.GameWorldComponent.GameStatus.INACTIVE);
            check(!MapEditService.isLivingRoundParticipant(admin), "nobody is a round participant between rounds");
            MapEditService.handleOpen(admin, mapId);
            check(dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapEdits.current(admin) != null,
                    "the open was refused although no round is running");
        } finally {
            game.setGameStatus(statusBefore);
            game.getRoles().remove(admin.getUuid());
            game.getRoles().remove(dead.getUuid());
            MapEditService.handleDisconnect(admin);
            unregisterPlayer(server, admin);
        }
        context.complete();
    }

    /**
     * A session whose copy fails to load ends where the player stands. The copy loads over several ticks and the
     * player is moved into it only when it is ready, so on a failed load they were never moved: they keep their
     * position, their game mode and their spawn point, instead of being sent to the lobby spawn with a new spawn
     * point as the old return did.
     * 副本加载失败的会话在玩家原地结束。副本要加载若干 tick，准备好之后才把玩家送进去，因此加载失败时他们从未被移动过：位置、
     * 游戏模式与重生点都保持不变，而不是像旧的返回逻辑那样被送到大厅落点并改写重生点。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "mapedit_service_failed_load", tickLimit = 1200)
    public void failedLoadLeavesThePlayerWhereTheyStand(TestContext context) throws Exception {
        registerProvider();
        net.minecraft.server.MinecraftServer server = context.getWorld().getServer();
        ServerWorld overworld = server.getOverworld();
        // A registered map that was never published: its load can only fail. / 已注册但从未发布的地图：加载只会失败。
        Identifier mapId = Identifier.of("sparkdlc", "mapedit_no_template");
        TestPlayer admin = TestPlayer.create(overworld, ADMIN_NAME, GameMode.ADVENTURE);
        registerPlayer(server, admin);
        var spawn = overworld.getSpawnPos();
        var stand = new net.minecraft.util.math.Vec3d(spawn.getX() + 23.5, spawn.getY() + 6, spawn.getZ() - 17.5);
        java.util.List<TimedStep> steps = new java.util.ArrayList<>();

        steps.add(new TimedStep("open", ctx -> {
            if (dev.doctor4t.wathe.config.datapack.MapRegistry.getInstance().getMap(mapId) == null) {
                dev.doctor4t.wathe.config.datapack.MapRegistry.getInstance().register(mapId,
                        new dev.doctor4t.wathe.config.datapack.MapRegistryEntry(mapId, "No Template",
                                java.util.Optional.empty(),
                                new dev.doctor4t.wathe.config.datapack.MapEnhancementsConfiguration(java.util.List.of(),
                                        java.util.Optional.empty(), java.util.Optional.empty(), java.util.Optional.empty(),
                                        java.util.Optional.empty(), java.util.Optional.empty(), java.util.Optional.empty(),
                                        java.util.Optional.empty(), java.util.Optional.empty(), java.util.Optional.empty(),
                                        java.util.Optional.empty()),
                                1, 16));
            }
            MapEditService.clearSessions();
            admin.refreshPositionAndAngles(stand.x, stand.y, stand.z, 40, 10);
            MapEditService.handleOpen(admin, mapId);
            var session = dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapEdits.current(admin);
            check(session != null, "the open of a known map was refused outright; the load never ran");
            return true;
        }, 20));

        steps.add(new TimedStep("load-failed-and-session-ended", ctx ->
                dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapEdits.current(admin) == null, 800));

        steps.add(new TimedStep("untouched", ctx -> {
            ctx.assertTrue(admin.getServerWorld() == overworld && near(admin, stand),
                    "the failed load moved the player to " + admin.getServerWorld().getRegistryKey().getValue()
                            + " " + admin.getPos());
            ctx.assertTrue(admin.getYaw() == 40 && admin.getPitch() == 10, "the failed load turned the player");
            ctx.assertTrue(admin.interactionManager.getGameMode() == GameMode.ADVENTURE,
                    "the failed load changed the player's game mode");
            ctx.assertTrue(admin.getSpawnPointPosition() == null, "the failed load set the player's spawn point");
            MapEditService.handleDisconnect(admin);
            unregisterPlayer(server, admin);
            return true;
        }, 10));

        flow(context, steps, 0, 0);
    }

    /**
     * Losing the administrator node ends the session without waiting for the next packet: within a second the
     * membership is gone, the editor is out of creative and back where they opened the editor from — not at the
     * lobby spawn — their spawn point is untouched, and a new open is refused.
     * 失去管理员节点会结束会话，不必等到下一个数据包：一秒之内成员资格撤销，编辑者退出创造模式并回到打开编辑器时所在的位置
     * ——而不是大厅落点——重生点不受影响，再次打开会被拒绝。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "mapedit_service_revoked", tickLimit = 4000)
    public void losingPermissionEndsTheSession(TestContext context) throws Exception {
        registerProvider();
        net.minecraft.server.MinecraftServer server = context.getWorld().getServer();
        ServerWorld overworld = server.getOverworld();
        Identifier mapId = net.minecraft.world.World.OVERWORLD.getValue();
        TestPlayer admin = TestPlayer.create(overworld, ADMIN_NAME, GameMode.ADVENTURE);
        registerPlayer(server, admin);
        var spawn = overworld.getSpawnPos();
        var stand = new net.minecraft.util.math.Vec3d(spawn.getX() - 14.5, spawn.getY() + 4, spawn.getZ() + 12.5);
        java.util.List<TimedStep> steps = new java.util.ArrayList<>();

        steps.add(new TimedStep("open", ctx -> {
            adminRevoked = false;
            registerOverworldAsMap();
            writeOverworldTemplate(server);
            MapEditService.clearSessions();
            admin.refreshPositionAndAngles(stand.x, stand.y, stand.z, -70, 5);
            MapEditService.handleOpen(admin, mapId);
            return true;
        }, 20));

        steps.add(new TimedStep("inside-copy", ctx -> {
            var session = dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapEdits.current(admin);
            if (session == null || session.world() == null) return false;
            return admin.getServerWorld() == session.world();
        }, 2000));

        steps.add(new TimedStep("revoke", ctx -> {
            ctx.assertTrue(admin.interactionManager.getGameMode() == GameMode.CREATIVE,
                    "the editor was not switched to creative inside the copy");
            ctx.assertTrue(dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapEdits.isEditingCopy(admin.getServerWorld())
                            && !dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapEdits.isEditingCopy(overworld),
                    "the editing copy is not told apart from the lobby");
            adminRevoked = true;
            return true;
        }, 10));

        steps.add(new TimedStep("session-ended", ctx ->
                dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapEdits.current(admin) == null, 100));

        steps.add(new TimedStep("returned", ctx -> {
            try {
                ctx.assertTrue(admin.getServerWorld() == overworld && near(admin, stand),
                        "the demoted editor was not returned to where they came from: "
                                + admin.getServerWorld().getRegistryKey().getValue() + " " + admin.getPos());
                ctx.assertTrue(admin.interactionManager.getGameMode() == GameMode.ADVENTURE,
                        "the demoted editor kept the editing game mode");
                ctx.assertTrue(admin.getSpawnPointPosition() == null, "ending the session set the player's spawn point");
                MapEditService.handleOpen(admin, mapId);
                ctx.assertTrue(dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapEdits.current(admin) == null,
                        "a demoted player opened a new editing session");
            } finally {
                adminRevoked = false;
                MapEditService.handleDisconnect(admin);
                unregisterPlayer(server, admin);
            }
            return true;
        }, 10));

        flow(context, steps, 0, 0);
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
