package dev.caecorthus.sparkdlc.round.mapreset;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.mapedit.MapRepairService;
import dev.caecorthus.sparkdlc.mapedit.net.MapEditRepairC2SPacket;
import dev.caecorthus.sparkdlc.round.mapcontrol.MapControl;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapEdits;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapImports;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeNbt;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeImportLayout;
import dev.caecorthus.sparkdlc.round.mapreset.slime.storage.SlimeTemplateStore;
import io.netty.buffer.Unpooled;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.BooleanSupplier;
import me.lucko.fabric.api.permissions.v0.PermissionCheckEvent;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.fabric.api.util.TriState;
import net.minecraft.SharedConstants;
import net.minecraft.block.Blocks;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.entry.RegistryEntryList;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.structure.StructureSet;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;
import net.minecraft.util.WorldSavePath;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.world.ChunkSerializer;
import net.minecraft.world.GameMode;
import net.minecraft.world.biome.BiomeKeys;
import net.minecraft.world.dimension.DimensionOptions;
import net.minecraft.world.dimension.DimensionTypes;
import net.minecraft.world.gen.chunk.FlatChunkGenerator;
import net.minecraft.world.gen.chunk.FlatChunkGeneratorConfig;

/** Public repair protocol and saved publication barrier on the actual server and native editor world. */
public final class MapRepairServiceGameTest implements FabricGameTest {
    private static final String RUN = Long.toUnsignedString(System.nanoTime(), 36);
    private static final String ADMIN = "RepairAdmin";
    private static boolean permissions;
    private static final BlockPos CRATE = new BlockPos(161, 65, 168);

    private static void allowAdmin() {
        if (permissions) return;
        permissions = true;
        PermissionCheckEvent.EVENT.register((source, node) -> source instanceof net.minecraft.server.command.ServerCommandSource command
                && command.getEntity() instanceof ServerPlayerEntity player && ADMIN.equals(player.getGameProfile().getName())
                && node.equals("sparkdlc.command.admin") ? TriState.TRUE : TriState.DEFAULT);
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void repairWireAndPermissionAreBounded(TestContext context) {
        allowAdmin();
        var buffer = new RegistryByteBuf(Unpooled.buffer(), context.getWorld().getRegistryManager());
        try {
            for (int action = 0; action <= MapEditRepairC2SPacket.IGNORE_ALL; action++) {
                var request = new MapEditRepairC2SPacket(Identifier.of("repairtest", "codec"), "zfixture", action,
                        2, 17, "minecraft:stone", true, 776L);
                MapEditRepairC2SPacket.CODEC.encode(buffer, request);
                context.assertTrue(request.equals(MapEditRepairC2SPacket.CODEC.decode(buffer)), "repair request fields were lost across the wire");
            }
        } finally { buffer.release(); }
        var user = FakePlayer.get(context.getWorld(), new GameProfile(UUID.randomUUID(), "RepairUser"));
        var result = MapRepairService.request(user, new MapEditRepairC2SPacket(Identifier.of("repairtest", "codec"),
                "zfixture", MapEditRepairC2SPacket.IGNORE_ALL, 0, -1, "minecraft:air", true, 777L)).join();
        context.assertTrue(result.getString("error").equals("unauthorized"), "a normal player reached destructive repair work");
        try {
            new MapEditRepairC2SPacket(Identifier.of("repairtest", "codec"), "x", 6, 0, 0, "minecraft:stone", true, 1L);
            throw new GameTestException("unknown repair action was accepted");
        } catch (IllegalArgumentException expected) { }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, tickLimit = 10000)
    public void nativeRepairLocatesReplacesSkipsCollaboratorAndPublishesOnlyAfterResolution(TestContext context) throws Exception {
        allowAdmin();
        MinecraftServer server = context.getWorld().getServer();
        Identifier source = Identifier.of("repairtest", "source_" + RUN);
        SlimeTemplateStore templates = new SlimeTemplateStore(SlimeImportLayout.templatesRoot(server.getSavePath(WorldSavePath.ROOT)));
        writeSource(context.getWorld(), templates, source);
        Path original = templates.templatePath(source.toString());
        byte[] sourceBytes = Files.readAllBytes(original);
        var refused = SlimeMapImports.requestRepairCopy(server, source, "wrong");
        context.assertTrue(refused.isCompletedExceptionally(), "repair-copy generation ignored its confirmation");
        var copy = SlimeMapImports.requestRepairCopy(server, source, source.toString());
        await(context, server, 0, copy::isDone, () -> {
            Identifier repairMap = Identifier.of(copy.join().getString("repairMap"));
            await(context, server, 0, () -> dev.doctor4t.wathe.config.datapack.MapRegistry.getInstance().getMap(repairMap) != null, () -> {
                context.assertTrue(MapControl.isClosed(server, repairMap)
                                && SlimeMapImports.validateOpen(server, repairMap).contains(SlimeMapImports.OpenProblem.REPAIR_PENDING),
                        "a map with placeholders was offered for voting");
                var actor = FakePlayer.get(context.getWorld(), new GameProfile(UUID.randomUUID(), ADMIN));
                actor.changeGameMode(GameMode.CREATIVE);
                try { SlimeMapEdits.open(server, repairMap, actor); }
                catch (java.io.IOException failure) { throw new GameTestException(failure.toString()); }
                await(context, server, 0, () -> SlimeMapEdits.current(actor).ready(), () -> {
                    var session = SlimeMapEdits.current(actor);
                    actor.teleport(session.world(), 168.5, 71, 168.5, 42, 17);
                    var query = request(actor, MapEditRepairC2SPacket.QUERY, -1, -1, "", false, 1L);
                    await(context, server, 0, query::isDone, () -> {
                        NbtCompound summary = query.join().getCompound("repair");
                        context.assertTrue(summary.getLong("remaining") == 99, "repair summary lost authored positions: " + summary);
                        int crate = group(summary, "missing_fixture:crate");
                        int panel = group(summary, "missing_fixture:panel");
                        var publish = SlimeMapEdits.publish(repairMap, actor);
                        await(context, server, 0, publish::isDone, () -> {
                            context.assertTrue(publish.isCompletedExceptionally(), "unresolved markers crossed the publication barrier");
                            var stale = new MapEditRepairC2SPacket(repairMap, "old-revision", MapEditRepairC2SPacket.IGNORE_ALL,
                                    crate, -1, "minecraft:air", true, 2L);
                            context.assertTrue(MapRepairService.request(actor, stale).join().getString("error").equals("stale"),
                                    "a stale report was allowed to mutate the world");
                            context.assertTrue(request(actor, MapEditRepairC2SPacket.IGNORE_ALL, crate, -1, "minecraft:air", false, 3L)
                                    .join().getString("error").equals("confirmation"), "ignore proceeded without explicit confirmation");
                            var locate = request(actor, MapEditRepairC2SPacket.LOCATE, crate, 0, "", false, 4L);
                            await(context, server, 0, locate::isDone, () -> {
                                NbtCompound focus = locate.join().getCompound("focus");
                                context.assertTrue(focus.getInt("x") == CRATE.getX() && focus.getInt("y") == CRATE.getY()
                                                && focus.getInt("z") == CRATE.getZ(), "location was not resolved from the server ledger");
                                context.assertTrue(actor.getYaw() == 42 && actor.getPitch() == 17 && actor.getAbilities().flying
                                        && session.world().isSpaceEmpty(actor, actor.getBoundingBox()), "safe location changed pose or intersected terrain");
                                var one = request(actor, MapEditRepairC2SPacket.REPLACE_ONE, crate, 0, "minecraft:stone", true, 5L);
                                await(context, server, 0, one::isDone, () -> {
                                    context.assertTrue(one.join().getInt("changed") == 1 && session.world().getBlockState(CRATE).isOf(Blocks.STONE),
                                            "single replacement did not change exactly its selected marker");
                                    session.world().setBlockState(CRATE.east(), Blocks.DIAMOND_BLOCK.getDefaultState(), 2);
                                    var ignore = request(actor, MapEditRepairC2SPacket.IGNORE_ALL, crate, -1, "minecraft:air", true, 6L);
                                    await(context, server, 0, ignore::isDone, () -> {
                                        context.assertTrue(ignore.join().getInt("changed") == 1 && ignore.join().getInt("skipped") == 2
                                                && session.world().getBlockState(CRATE.east()).isOf(Blocks.DIAMOND_BLOCK)
                                                && session.world().getBlockState(CRATE.east(2)).isAir(),
                                                "bulk ignore overwrote a collaborator or failed to remove only unresolved markers");
                                        saveThen(context, actor, () -> {
                                            var refreshed = request(actor, MapEditRepairC2SPacket.QUERY, -1, -1, "", false, 7L);
                                            await(context, server, 0, refreshed::isDone, () -> {
                                                context.assertTrue(refreshed.join().getCompound("repair").getLong("remaining") == 96,
                                                        "saved recheck did not see the resolved crate group");
                                                var bulk = request(actor, MapEditRepairC2SPacket.REPLACE_ALL, panel, -1, "minecraft:oak_planks", true, 8L);
                                                MapRepairService.tick(server);
                                                context.assertTrue(!bulk.isDone(), "a 96-position replacement was completed in one tick");
                                                var busyPublish = SlimeMapEdits.publish(repairMap, actor);
                                                context.assertTrue(busyPublish.isCompletedExceptionally(), "publication ran inside an active repair mutation");
                                                await(context, server, 0, bulk::isDone, () -> {
                                                    context.assertTrue(bulk.join().getInt("changed") == 96, "tick-budgeted replacement missed positions");
                                                    saveThen(context, actor, () -> verifyPublication(context, actor, sourceBytes, original));
                                                });
                                            });
                                        });
                                    });
                                });
                            });
                        });
                    });
                });
            });
        });
    }

    private static CompletableFuture<NbtCompound> request(ServerPlayerEntity actor, int action, int group, int index,
                                                           String block, boolean confirmed, long id) {
        var session = SlimeMapEdits.current(actor);
        return MapRepairService.request(actor, new MapEditRepairC2SPacket(session.mapId(), session.baseRevision(),
                action, group, index, block, confirmed, id));
    }

    private static void saveThen(TestContext context, ServerPlayerEntity actor, Runnable next) {
        var saved = SlimeMapEdits.save(SlimeMapEdits.current(actor).mapId(), actor);
        await(context, actor.getServer(), 0, saved::isDone, () -> { saved.join(); next.run(); });
    }

    private static void verifyPublication(TestContext context, ServerPlayerEntity actor, byte[] before, Path original) {
        var server = actor.getServer();
        var map = SlimeMapEdits.current(actor).mapId();
        var query = request(actor, MapEditRepairC2SPacket.QUERY, -1, -1, "", false, 9L);
        await(context, server, 0, query::isDone, () -> {
            context.assertTrue(query.join().getCompound("repair").getLong("remaining") == 0, "saved resolved map still carries unresolved markers");
            var published = SlimeMapEdits.publish(map, actor);
            await(context, server, 0, published::isDone, () -> {
                published.join();
                context.assertTrue(!SlimeMapImports.validateOpen(server, map).contains(SlimeMapImports.OpenProblem.REPAIR_PENDING),
                        "successful validated publication retained a stale repair vote block");
                try { context.assertTrue(java.util.Arrays.equals(before, Files.readAllBytes(original)), "repair or publication changed the source archive"); }
                catch (java.io.IOException failure) { throw new GameTestException(failure.toString()); }
                actor.teleport(context.getWorld(), 168.5, 72, 168.5, 0, 0);
                context.assertTrue(request(actor, MapEditRepairC2SPacket.IGNORE_ALL, 0, -1, "minecraft:air", true, 10L)
                        .join().getString("error").equals("no_session"), "repair mutated a world after external departure");
                SlimeMapEdits.close(actor);
                context.complete();
            });
        });
    }

    private static int group(NbtCompound summary, String id) {
        NbtList groups = summary.getList("groups", NbtElement.COMPOUND_TYPE);
        for (int i = 0; i < groups.size(); i++) if (groups.getCompound(i).getString("id").equals(id)) return groups.getCompound(i).getInt("index");
        throw new GameTestException("missing server repair group " + id);
    }

    private static void await(TestContext context, MinecraftServer server, int ticks, BooleanSupplier done, Runnable next) {
        SlimeMapImports.tick(server); SlimeMapEdits.onTick(server); MapRepairService.tick(server);
        java.util.concurrent.locks.LockSupport.parkNanos(2_000_000);
        context.assertTrue(ticks < 4000, "repair operation never settled");
        if (done.getAsBoolean()) next.run();
        else context.waitAndRun(1, () -> await(context, server, ticks + 1, done, next));
    }

    private static void writeSource(ServerWorld world, SlimeTemplateStore templates, Identifier id) throws Exception {
        for (int i = 0; i < 3; i++) world.setBlockState(CRATE.east(i), Blocks.GOLD_BLOCK.getDefaultState(), 2);
        for (int z = 160; z < 166; z++) for (int x = 160; x < 176; x++)
            world.setBlockState(new BlockPos(x, 65, z), Blocks.IRON_BLOCK.getDefaultState(), 2);
        NbtCompound chunk = ChunkSerializer.serialize(world, world.getWorldChunk(CRATE));
        for (NbtElement element : chunk.getList("sections", NbtElement.COMPOUND_TYPE)) {
            NbtList palette = ((NbtCompound) element).getCompound("block_states").getList("palette", NbtElement.COMPOUND_TYPE);
            for (int i = 0; i < palette.size(); i++) {
                var state = palette.getCompound(i);
                if (state.getString("Name").equals("minecraft:gold_block")) state.putString("Name", "missing_fixture:crate");
                if (state.getString("Name").equals("minecraft:iron_block")) state.putString("Name", "missing_fixture:panel");
            }
        }
        NbtCompound metadata = new NbtCompound();
        metadata.putString("MapId", id.toString()); metadata.putInt("DataVersion", SharedConstants.getGameVersion().getSaveVersion().getId());
        var biome = world.getRegistryManager().get(RegistryKeys.BIOME).getEntry(BiomeKeys.PLAINS).orElseThrow();
        var flat = new FlatChunkGeneratorConfig(Optional.of(RegistryEntryList.<StructureSet>of()), biome, List.of());
        flat.getLayers().clear(); flat.updateLayerBlocks();
        var type = world.getRegistryManager().get(RegistryKeys.DIMENSION_TYPE).getEntry(DimensionTypes.OVERWORLD).orElseThrow();
        metadata.put("DimensionOptions", DimensionOptions.CODEC.encodeStart(world.getRegistryManager().getOps(NbtOps.INSTANCE),
                new DimensionOptions(type, new FlatChunkGenerator(flat))).getOrThrow());
        NbtCompound properties = new NbtCompound(); properties.putLong("Time", world.getTime()); metadata.put("Properties", properties);
        NbtCompound variables = new NbtCompound();
        for (String key : new String[]{"spawnPos", "spectatorSpawnPos"}) {
            variables.putDouble(key + "X", 168.5); variables.putDouble(key + "Y", 71); variables.putDouble(key + "Z", 168.5);
        }
        for (String axis : new String[]{"X", "Y", "Z"}) { variables.putDouble("playAreaMin" + axis, 0); variables.putDouble("playAreaMax" + axis, 512); }
        metadata.put("MapVariables", variables); metadata.put("MapConfiguration", new NbtCompound());
        try (var writer = templates.beginNew(id.toString())) {
            writer.put("metadata.nbt", SlimeNbt.encode(metadata)); writer.put("region/10.10.nbt", SlimeNbt.encode(chunk)); writer.publish();
        }
    }
}
