package dev.caecorthus.sparkdlc.round.mapreset;

import dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment;
import dev.caecorthus.sparkdlc.mixin.round.mapreset.SlimeRegionStorageInvoker;
import dev.caecorthus.sparkdlc.round.mapreset.slime.MapBundleImports;
import dev.caecorthus.sparkdlc.round.mapreset.slime.NativeSlimeWorld;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeNbt;
import dev.caecorthus.sparkdlc.round.mapreset.slime.storage.SlimeTemplateStore;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtHelper;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtIo;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.MinecraftServer;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;
import net.minecraft.util.WorldSavePath;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.World;
import net.minecraft.world.storage.RegionBasedStorage;
import net.minecraft.world.storage.StorageKey;

/**
 * Bundle conversion on the real server: a synthetic {@code world2-sparkdlc}-shaped zip converts
 * one selected map into a self-contained template whose copy boots off its shipped fake_end
 * dimension type alone, serves its referenced map art through the per-instance data bridge, and
 * honors the create-new and cancellation contracts. Terrain is produced with the native region
 * writer, so the archive faces exactly the binary shape a shipped bundle carries.
 * 真实服务器上的合集转换：合成的 world2 形状 ZIP 把一张选中图转成自包含模板，副本仅凭随附的
 * fake_end 维度类型定义独立启动，引用地图画经实例数据桥命中；create-new 与取消契约逐项验证。
 * 地形由原生区域写入器生成，归档面对的就是发布包携带的二进制形态。
 */
public final class MapBundleImportGameTest implements FabricGameTest {

    private static final String RUN = Long.toUnsignedString(System.nanoTime(), 36);
    private static final String MAP = "bndmap_" + RUN;
    private static final String OUT = "bndout_" + RUN;
    private static final int MAP_ART_ID = 9042;
    private static final String FURNITURE_HASH =
            "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";
    private static final String RECOVERED_HASH =
            "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa";
    private static final String CONFLICTING_HASH =
            "bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb";

    /** Builds the two-map bundle: {@code MAP} complete (fake_end, map art, furniture), beta empty. */
    private static Path writeBundle(MinecraftServer server) throws Exception {
        return writeBundle(server, frameRecord(), "current");
    }

    private static Path writeBundle(MinecraftServer server, NbtCompound entities, String scenario) throws Exception {
        return writeBundle(server, entities, scenario, Map.of(new ChunkPos(0, 0), terrainRecord()),
                null, new byte[]{1,9,4,2}, null, true);
    }

    private static Path writeBundle(MinecraftServer server, NbtCompound entities, String scenario,
            NbtCompound terrain, NbtCompound poi, byte[] mapData) throws Exception {
        return writeBundle(server, entities, scenario, Map.of(new ChunkPos(0, 0), terrain),
                poi, mapData, null, true);
    }

    private static Path writeBundle(MinecraftServer server, NbtCompound entities, String scenario,
            NbtCompound terrain, NbtCompound poi, byte[] mapData, NbtCompound counters) throws Exception {
        return writeBundle(server, entities, scenario, Map.of(new ChunkPos(0, 0), terrain),
                poi, mapData, counters, true);
    }

    private static Path writeBundle(MinecraftServer server, NbtCompound entities, String scenario,
            Map<ChunkPos, NbtCompound> terrain, NbtCompound poi, byte[] mapData,
            NbtCompound counters, boolean shipFurnitureFile) throws Exception {
        Path scratch = server.getSavePath(WorldSavePath.ROOT).resolve("sparkdlc/bundle-gametest-" + RUN + "-" + scenario);
        Files.createDirectories(scratch);
        Path world = scratch.resolve("world-src");
        for (Map.Entry<ChunkPos, NbtCompound> chunk : terrain.entrySet()) {
            writeChannelRecord(server, world, "region", chunk.getKey(), chunk.getValue());
        }
        writeChannelRecord(server, world, "entities", new ChunkPos(0, 0), entities);
        if (poi != null) writeChannelRecord(server, world, "poi", new ChunkPos(0, 0), poi);
        Path data = Files.createDirectories(world.resolve("data"));
        if (counters != null) NbtIo.writeCompressed(counters, data.resolve("idcounts.dat"));
        Files.write(data.resolve("cardinal_world_components.dat"), cardinalDat());
        Path bundle = scratch.resolve("bundle.zip");
        try (OutputStream output = Files.newOutputStream(bundle);
                ZipOutputStream zip = new ZipOutputStream(output)) {
            Map<String, byte[]> entries = new TreeMap<>();
            entries.put("pack/INSTALL.md", "gametest".getBytes(StandardCharsets.UTF_8));
            entries.put("pack/_shared/data/map_" + MAP_ART_ID + ".dat", mapData);
            if (shipFurnitureFile) {
                entries.put("pack/_shared/immersive_furniture/hash/" + FURNITURE_HASH + ".nbt",
                        furnitureDesignNbt());
            }
            entries.put("pack/" + MAP + "/wathe_map_" + MAP + ".zip",
                    datapackZip(fakeEndTypeJson()));
            entries.put("pack/" + MAP + "/stage2/data/wathe/maps/" + MAP + ".json",
                    votingJson().getBytes(StandardCharsets.UTF_8));
            entries.put("pack/" + MAP + "/report.json",
                    ("{\"id\":\"" + MAP + "\",\"furniture\":1,\"map_ids\":[" + MAP_ART_ID + "]}")
                            .getBytes(StandardCharsets.UTF_8));
            entries.put("pack/" + MAP + "/furniture-hashes.txt",
                    (FURNITURE_HASH + "\n").getBytes(StandardCharsets.UTF_8));
            addTree(entries, "pack/" + MAP + "/dimensions/wathe/" + MAP + "/", world);
            for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
                zip.putNextEntry(new ZipEntry(entry.getKey()));
                zip.write(entry.getValue());
                zip.closeEntry();
            }
        }
        return bundle;
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "slime_bundle_counter_version", tickLimit = 6000)
    public void futureCounterIsRejectedBeforeRaisingTheMapId(TestContext context) throws Exception {
        var server = context.getWorld().getServer();
        var counters = new NbtCompound();
        int future = net.minecraft.SharedConstants.getGameVersion().getSaveVersion().getId() + 1;
        counters.putInt("DataVersion", future);
        counters.put("data", new NbtCompound());
        var zip = writeBundle(server, frameRecord(), "counter", terrainRecord(), null, new byte[]{1,9,4,2}, counters);
        var store = testStore(server, "counter");
        var out = Identifier.of("wathe", OUT);
        try {
            MapBundleImports.convert(zip, Identifier.of("wathe", MAP), out, store, server.getRegistryManager(), scratchRoot(server), () -> false);
            throw new net.minecraft.test.GameTestException("raising the map counter hid a future data version");
        } catch (java.io.IOException expected) {
            context.assertTrue(expected.getMessage().contains("idcounts.dat") && expected.getMessage().contains(Integer.toString(future)),
                    "missing file or version in refusal: " + expected);
            context.assertTrue(!Files.exists(store.templatePath(out.toString())), "published a partially upgraded template");
        }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "slime_bundle_upgrade", tickLimit = 6000)
    public void oldEntityItemsUpgradeToCurrentComponentsWithoutChangingTheSource(TestContext context) throws Exception {
        MinecraftServer server = context.getWorld().getServer();
        NbtCompound entities = frameRecord();
        entities.putInt("DataVersion", 3465);
        entities.putString("AuditPrivateRoot", "preserve-root");
        NbtCompound frame = entities.getList("Entities", net.minecraft.nbt.NbtElement.COMPOUND_TYPE).getCompound(0);
        frame.putString("AuditPrivateEntity", "preserve-entity");
        NbtCompound item = new NbtCompound();
        item.putString("id", "minecraft:filled_map");
        item.putByte("Count", (byte) 3);
        NbtCompound oldTag = new NbtCompound();
        oldTag.putInt("map", MAP_ART_ID);
        oldTag.putString("AuditPrivateItem", "preserve-item");
        item.put("tag", oldTag);
        frame.put("Item", item);
        Path zip = writeBundle(server, entities, "upgrade");
        byte[] original = Files.readAllBytes(zip);
        var store = testStore(server, "upgrade");
        MapBundleImports.convert(zip, Identifier.of("wathe", MAP), Identifier.of("wathe", OUT),
                store, server.getRegistryManager(), scratchRoot(server), () -> false);
        try (var archive = store.open("wathe:" + OUT)) {
            NbtCompound upgraded = SlimeNbt.decode(archive.read("entities/0.0.nbt"));
            context.assertTrue(upgraded.getInt("DataVersion") == net.minecraft.SharedConstants.getGameVersion().getSaveVersion().getId(),
                    "the upgraded entity channel must name this runtime's target data version");
            NbtCompound upgradedFrame = upgraded.getList("Entities", net.minecraft.nbt.NbtElement.COMPOUND_TYPE).getCompound(0);
            NbtCompound upgradedItem = upgradedFrame.getCompound("Item");
            context.assertTrue(upgradedItem.getInt("count") == 3 && !upgradedItem.contains("Count"),
                    "real DFU must migrate the legacy Count to the current item format: " + upgradedItem);
            NbtCompound components = upgradedItem.getCompound("components");
            context.assertTrue(components.getInt("minecraft:map_id") == MAP_ART_ID,
                    "the old map tag must become the current map-id component");
            context.assertTrue("preserve-item".equals(components.getCompound("minecraft:custom_data").getString("AuditPrivateItem"))
                            && "preserve-root".equals(upgraded.getString("AuditPrivateRoot"))
                            && "preserve-entity".equals(upgradedFrame.getString("AuditPrivateEntity")),
                    "version migration must preserve opaque map, entity and item data");
        }
        context.assertTrue(java.util.Arrays.equals(original, Files.readAllBytes(zip)),
                "the version-upgrade pipeline modified its source bundle");
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "slime_upgrade_generations", tickLimit = 8000)
    public void multipleSourceGenerationsUpgradeTerrainEntitiesPoiAndMapData(TestContext context) throws Exception {
        var server = context.getWorld().getServer();
        for (int version : new int[]{2730, 3465}) {
            var terrain = terrainRecord();terrain.putInt("DataVersion", version);terrain.putString("UpgradePrivateTerrain", "terrain");
            if (version == 2730) {
                var level = new NbtCompound();level.putInt("xPos",0);level.putInt("zPos",0);level.putString("Status","full");
                int[] biomes = new int[1024];java.util.Arrays.fill(biomes,1);level.putIntArray("Biomes",biomes);
                var palette = new NbtList();var stone = new NbtCompound();stone.putString("Name","minecraft:stone");palette.add(stone);
                var section = new NbtCompound();section.putByte("Y",(byte)0);section.put("Palette",palette);
                var sections = new NbtList();sections.add(section);level.put("Sections",sections);level.put("TileEntities",new NbtList());
                terrain.remove("xPos");terrain.remove("zPos");terrain.remove("Status");terrain.remove("block_entities");terrain.put("Level",level);
            }
            var entities = frameRecord();entities.putInt("DataVersion",version);
            var frame = entities.getList("Entities",10).getCompound(0);var oldItem = new NbtCompound();
            oldItem.putString("id","minecraft:filled_map");oldItem.putByte("Count",(byte)2);var tag = new NbtCompound();tag.putInt("map",MAP_ART_ID);oldItem.put("tag",tag);frame.put("Item",oldItem);
            var poi = new NbtCompound();poi.putInt("DataVersion",version);poi.putString("UpgradePrivatePoi","poi");
            var poiSections = new NbtCompound();var poiSection = new NbtCompound();poiSection.putBoolean("Valid",true);poiSection.put("Records",new NbtList());poiSections.put("4",poiSection);poi.put("Sections",poiSections);
            var mapRoot = new NbtCompound();mapRoot.putInt("DataVersion",version);var map = new NbtCompound();map.putString("dimension","minecraft:overworld");map.putByte("scale",(byte)1);
            byte[] pixels = new byte[128*128];java.util.Arrays.fill(pixels,(byte)7);map.putByteArray("colors",pixels);map.putString("UpgradePrivateMap","map");mapRoot.put("data",map);
            var compressed = new java.io.ByteArrayOutputStream();NbtIo.writeCompressed(mapRoot,compressed);
            Path zip = writeBundle(server,entities,"generation-"+version,terrain,poi,compressed.toByteArray());byte[] original = Files.readAllBytes(zip);
            var store = testStore(server,"generation-"+version);MapBundleImports.convert(zip,Identifier.of("wathe",MAP),Identifier.of("wathe",OUT),store,server.getRegistryManager(),scratchRoot(server),()->false);
            try(var archive=store.open("wathe:"+OUT)){
                int target=net.minecraft.SharedConstants.getGameVersion().getSaveVersion().getId();
                for(String channel:java.util.List.of("region","entities","poi"))context.assertTrue(SlimeNbt.decode(archive.read(channel+"/0.0.nbt")).getInt("DataVersion")==target,channel+" failed source generation "+version);
                var upgradedTerrain=SlimeNbt.decode(archive.read("region/0.0.nbt"));context.assertTrue(!upgradedTerrain.contains("Level")&&"terrain".equals(upgradedTerrain.getString("UpgradePrivateTerrain")),"chunk layout/private data did not migrate from "+version);
                if(version==2730)context.assertTrue(!upgradedTerrain.getList("sections",10).isEmpty(),"the old terrain section was lost");
                context.assertTrue("poi".equals(SlimeNbt.decode(archive.read("poi/0.0.nbt")).getString("UpgradePrivatePoi")),"POI private data was lost");
                var upgradedMap=NbtIo.readCompressed(new java.io.ByteArrayInputStream(archive.read("assets/data/map_"+MAP_ART_ID+".dat")),net.minecraft.nbt.NbtSizeTracker.ofUnlimitedBytes());
                context.assertTrue(upgradedMap.getInt("DataVersion")==target&&java.util.Arrays.equals(pixels,upgradedMap.getCompound("data").getByteArray("colors"))&&"map".equals(upgradedMap.getCompound("data").getString("UpgradePrivateMap")),"map data/private pixels did not survive generation "+version);
                var metadata=SlimeNbt.decode(archive.read("metadata.nbt"));context.assertTrue(metadata.getCompound("DataUpgrades").getInt("UpgradedRecords")>=4,"the upgrade summary must record every data family");
                dev.caecorthus.sparkdlc.round.mapreset.slime.MapBundleAssets.validate(archive,metadata);
            }
            context.assertTrue(java.util.Arrays.equals(original,Files.readAllBytes(zip)),"general upgrade rewrote source generation "+version);
        }
        context.complete();
    }

    private static void addTree(Map<String, byte[]> entries, String prefix, Path dir) throws Exception {
        if (!Files.isDirectory(dir)) {
            return;
        }
        try (var stream = Files.list(dir)) {
            for (Path child : stream.toList()) {
                String name = child.getFileName().toString();
                if (Files.isDirectory(child)) {
                    addTree(entries, prefix + name + "/", child);
                } else if (Files.isRegularFile(child)) {
                    entries.put(prefix + name, Files.readAllBytes(child));
                }
            }
        }
    }

    private static void writeChannelRecord(MinecraftServer server, Path worldDir, String channel,
            ChunkPos pos, NbtCompound tag) throws Exception {
        Path channelDir = worldDir.resolve(channel);
        Files.createDirectories(channelDir);
        String levelName = ((dev.caecorthus.sparkdlc.mixin.round.mapreset.SlimeServerAccessor) server)
                .sparkdlc$getSession().getDirectoryName();
        RegistryKey<World> key = RegistryKey.of(RegistryKeys.WORLD, Identifier.of("wathe", "bundle_fixture"));
        try (RegionBasedStorage storage = SlimeRegionStorageInvoker.sparkdlc$open(
                new StorageKey(levelName, key, channel), channelDir, false)) {
            java.lang.reflect.Method write = RegionBasedStorage.class
                    .getDeclaredMethod("write", ChunkPos.class, NbtCompound.class);
            write.setAccessible(true);
            write.invoke(storage, pos, tag);
        }
    }

    private static NbtCompound terrainRecord() {
        NbtList blockEntities = new NbtList();
        blockEntities.add(furnitureEntity(FURNITURE_HASH));
        return terrainRecord(blockEntities);
    }

    private static NbtCompound terrainRecord(NbtList blockEntities) {
        NbtCompound tag = new NbtCompound();
        tag.putInt("xPos", 0);
        tag.putInt("zPos", 0);
        tag.putString("Status", "minecraft:full");
        tag.putString("sentinel", "bundle-terrain-未解析");
        tag.put("block_entities", blockEntities);
        NbtHelper.putDataVersion(tag);
        return tag;
    }

    private static NbtCompound furnitureEntity(String hash) {
        NbtCompound furniture = new NbtCompound();
        furniture.putString("id", "immersive_furniture:furniture");
        furniture.putString("FurnitureHash", hash);
        furniture.putInt("x", 3);
        furniture.putInt("y", 64);
        furniture.putInt("z", 3);
        return furniture;
    }

    /** A furniture block entity carrying the complete design in its components, as in world. */
    private static NbtCompound furnitureEntity(String hash, NbtCompound design) {
        NbtCompound furniture = furnitureEntity(hash);
        NbtCompound components = new NbtCompound();
        components.put("immersive_furniture:furniture", design);
        furniture.put("components", components);
        return furniture;
    }

    private static NbtCompound frameRecord() {
        NbtCompound frame = new NbtCompound();
        frame.putString("id", "minecraft:glow_item_frame");
        NbtCompound item = new NbtCompound();
        item.putString("id", "minecraft:filled_map");
        item.putInt("count", 1);
        NbtCompound components = new NbtCompound();
        components.putInt("minecraft:map_id", MAP_ART_ID);
        item.put("components", components);
        frame.put("Item", item);
        NbtCompound tag = new NbtCompound();
        tag.putIntArray("Position", new int[]{0, 0});
        NbtList entities = new NbtList();
        entities.add(frame);
        tag.put("Entities", entities);
        NbtHelper.putDataVersion(tag);
        return tag;
    }

    private static byte[] cardinalDat() throws Exception {
        NbtCompound variables = new NbtCompound();
        variables.putDouble("spawnPosX", 12.5);
        variables.putDouble("spawnPosY", 66.0);
        variables.putDouble("spawnPosZ", -8.5);
        NbtCompound game = new NbtCompound();
        game.putString("GameMode", "wathe:murder");
        game.putString("MapEffect", "wathe:generic");
        NbtCompound components = new NbtCompound();
        components.put("wathe:mapvariables", variables);
        components.put("wathe:game", game);
        NbtCompound data = new NbtCompound();
        data.put("cardinal_components", components);
        NbtCompound root = new NbtCompound();
        root.put("data", data);
        java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
        NbtIo.writeCompressed(root, bytes);
        return bytes.toByteArray();
    }

    private static NbtCompound furnitureDesign() {
        NbtCompound design = new NbtCompound();
        design.putString("Name", "Gametest Hanging Vine");
        design.putString("Author", "bundle-gametest");
        NbtList elements = new NbtList();
        NbtCompound element = new NbtCompound();
        element.putString("Name", "minecraft:vine");
        elements.add(element);
        design.put("Elements", elements);
        design.putInt("SizeX", 1);
        design.putInt("SizeY", 1);
        design.putInt("SizeZ", 1);
        return design;
    }

    private static byte[] furnitureDesignNbt() throws Exception {
        java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
        NbtIo.writeCompressed(furnitureDesign(), bytes);
        return bytes.toByteArray();
    }

    private static String votingJson() {
        return "{\"dimension\":\"wathe:" + MAP + "\",\"display_name\":\"合集测试图\","
                + "\"description\":\"bundle gametest\",\"min_players\":2,\"max_players\":8,"
                + "\"enhancements\":{\"jump\":{\"allowed\":true,\"stamina_cost\":20},"
                + "\"rooms\":[{\"_comment\":\"房间 1\",\"name\":\"大厅\",\"max_players\":4,"
                + "\"spawn_points\":[{\"x\":1.5,\"y\":64.0,\"z\":-2.5,\"yaw\":90.0,\"pitch\":0.0}]}]}}";
    }

    private static String fakeEndTypeJson() {
        return "{\"ultrawarm\":false,\"natural\":true,\"coordinate_scale\":1.0,\"has_skylight\":true,"
                + "\"has_ceiling\":false,\"ambient_light\":0.0,\"monster_spawn_light_level\":0,"
                + "\"monster_spawn_block_light_limit\":0,\"piglin_safe\":false,\"bed_works\":true,"
                + "\"respawn_anchor_works\":false,\"has_raids\":true,\"logical_height\":384,"
                + "\"min_y\":-64,\"height\":384,\"infiniburn\":\"#minecraft:infiniburn_overworld\","
                + "\"effects\":\"minecraft:the_end\"}";
    }

    private static byte[] datapackZip(String typeJson) throws Exception {
        java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            zip.putNextEntry(new ZipEntry("pack.mcmeta"));
            zip.write("{\"pack\":{\"pack_format\":48,\"description\":\"gametest\"}}"
                    .getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
            zip.putNextEntry(new ZipEntry("data/wathe/dimension/" + MAP + ".json"));
            zip.write(("{\"type\":\"wathe:fake_end\",\"generator\":{\"type\":\"minecraft:flat\","
                    + "\"settings\":{\"layers\":[{\"block\":\"minecraft:air\",\"height\":1}]}}}")
                    .getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
            zip.putNextEntry(new ZipEntry("data/wathe/dimension_type/fake_end.json"));
            zip.write(typeJson.getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        return bytes.toByteArray();
    }

    private static SlimeTemplateStore testStore(MinecraftServer server, String scenario) {
        return new SlimeTemplateStore(
                server.getSavePath(WorldSavePath.ROOT).resolve("sparkdlc/bundle-gametest-templates-" + RUN + "-" + scenario));
    }

    private static Path scratchRoot(MinecraftServer server) {
        return server.getSavePath(WorldSavePath.ROOT).resolve("sparkdlc/bundle-gametest-scratch-" + RUN);
    }

    /**
     * The complete pipeline: probe catalogs the map, convert publishes a self-contained archive,
     * and a copy booted straight from it runs the shipped fake_end type — no datapack involved —
     * while the referenced map art resolves through the instance data bridge.
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "slime_bundle_convert", tickLimit = 6000)
    public void bundleConversionPublishesSelfContainedBootableTemplate(TestContext context) throws Exception {
        MinecraftServer server = context.getWorld().getServer();
        Path bundle = writeBundle(server);

        context.waitAndRun(1, () -> {
            try {
                List<MapBundleImports.Entry> probed = MapBundleImports.probe(bundle);
                context.assertTrue(probed.size() == 1, "probe must find exactly the one map: " + probed);
                context.assertTrue(probed.get(0).sourceId().equals(Identifier.of("wathe", MAP)),
                        "probe returned the wrong source id: " + probed.get(0).sourceId());
                context.assertTrue(probed.get(0).dimensionTypeInlined(),
                        "probe must report the shipped fake_end type as inlineable");
                context.assertTrue("合集测试图".equals(probed.get(0).displayName()),
                        "probe lost the authored display name");

                SlimeTemplateStore store = testStore(server, "convert");
                NbtCompound report = MapBundleImports.convert(bundle,
                        Identifier.of("wathe", MAP), Identifier.of("wathe", OUT),
                        store, server.getRegistryManager(), scratchRoot(server), () -> false);
                context.assertTrue(("wathe:" + OUT).equals(report.getString("MapId")),
                        "the report targets the wrong map: " + report.getString("MapId"));
                context.assertTrue(report.getInt("CarriedMapData") == 1
                                && report.getInt("CarriedFurniture") == 1
                                && report.getInt("RecoveredFurniture") == 0,
                        "shared assets were not carried as shipped: " + report);
                context.assertTrue(report.getIntArray("ReferencedMapIds").length == 1
                                && report.getIntArray("ReferencedMapIds")[0] == MAP_ART_ID,
                        "the map art reference was not found: " + report);
                context.assertTrue(report.getList("MissingMapData", net.minecraft.nbt.NbtElement.STRING_TYPE)
                                .isEmpty() && report.getList("MissingFurniture",
                                net.minecraft.nbt.NbtElement.STRING_TYPE).isEmpty(),
                        "referenced assets were reported missing: " + report);
                context.assertTrue(report.getList("Dependencies", net.minecraft.nbt.NbtElement.STRING_TYPE)
                                .isEmpty(), "a complete bundle must not report dependencies: " + report);

                // The archive is self-contained: every channel, the CCA data, the inline type,
                // the authored configuration, and the shared assets all ride inside.
                try (SlimeTemplateStore.Archive archive = store.open("wathe:" + OUT)) {
                    context.assertTrue(archive.has("region/0.0.nbt"), "terrain missing");
                    context.assertTrue(terrainRecord().equals(SlimeNbt.decode(archive.read("region/0.0.nbt"))),
                            "terrain bytes were rewritten");
                    context.assertTrue(archive.has("entities/0.0.nbt"), "entities missing");
                    context.assertTrue(archive.has("assets/data/cardinal_world_components.dat"),
                            "the CCA data file did not travel");
                    context.assertTrue(archive.has("assets/data/map_" + MAP_ART_ID + ".dat"),
                            "the referenced map art is not carried");
                    context.assertTrue(archive.has("shared/immersive_furniture/hash/" + FURNITURE_HASH + ".nbt"),
                            "the furniture design is not carried");
                    context.assertTrue(archive.has("assets/data/idcounts.dat"),
                            "the instance id counter was not raised");
                    NbtCompound idcounts = NbtIo.readCompressed(
                            new java.io.ByteArrayInputStream(archive.read("assets/data/idcounts.dat")),
                            net.minecraft.nbt.NbtSizeTracker.ofUnlimitedBytes());
                    context.assertTrue(idcounts.getCompound("data").getInt("map") == MAP_ART_ID,
                            "the id counter must start at the referenced maximum: " + idcounts);

                    NbtCompound metadata = SlimeNbt.decode(archive.read("metadata.nbt"));
                    context.assertTrue(metadata.getBoolean("BundleImport"), "provenance flag missing");
                    context.assertTrue(metadata.get("DimensionOptions") instanceof NbtCompound options
                                    && options.get("type") instanceof NbtCompound,
                            "the shipped dimension type must be embedded inline");
                    NbtCompound type = metadata.getCompound("DimensionOptions").getCompound("type");
                    context.assertTrue(type.getInt("height") == 384 && type.getInt("min_y") == -64
                                    && "minecraft:the_end".equals(type.getString("effects")),
                            "the inline type lost its authored parameters: " + type);
                    context.assertTrue(metadata.getCompound("MapVariables")
                                    .getDouble("spawnPosX") == 12.5,
                            "CCA map variables were not carried verbatim");
                    context.assertTrue("合集测试图".equals(metadata.getCompound("MapDefinition")
                                    .getString("DisplayName")),
                            "the authored display name did not reach the definition");
                    NbtCompound configuration = metadata.getCompound("MapConfiguration");
                    context.assertTrue("房间 1".equals(configuration.getList("rooms",
                                            net.minecraft.nbt.NbtElement.COMPOUND_TYPE)
                                    .getCompound(0).getString("_comment")),
                            "authored enhancement fields must survive verbatim");
                    context.assertTrue(metadata.getList("SharedAssets",
                                    net.minecraft.nbt.NbtElement.COMPOUND_TYPE).size() == 2,
                            "both shared assets must carry provenance rows");
                    context.assertTrue(("data/map_" + MAP_ART_ID + ".dat").equals(
                                    metadata.getCompound("AssetPaths").getString("assets/data/map_" + MAP_ART_ID + ".dat")),
                            "map art must ride the instance data bridge");
                }

                // A copy boots straight off the shipped type: fake_end is registered nowhere, so
                // only the inline definition can hold the world together.
                SlimeTemplateStore.Archive copyArchive = store.open("wathe:" + OUT);
                NativeSlimeWorld copy = null;
                try {
                    copy = NativeSlimeWorld.create(server,
                            RegistryKey.of(RegistryKeys.WORLD, Identifier.of("wathe", OUT)), copyArchive);
                    context.assertTrue(copy.world().getDimension().minY() == -64
                                    && copy.world().getDimension().height() == 384,
                            "the copy did not boot on the shipped fake_end parameters");
                    // The map art resolves through the instance data bridge exactly where a round
                    // reads it: the instance-relative data/map_<id>.dat name.
                    byte[] art = copy.savedData().read("map_" + MAP_ART_ID + ".dat");
                    context.assertTrue(java.util.Arrays.equals(new byte[]{1, 9, 4, 2}, art),
                            "the instance data bridge did not serve the carried map art");
                } finally {
                    if (copy != null) {
                        copy.close();
                    } else {
                        copyArchive.close();
                    }
                }
                context.complete();
            } catch (Exception failure) {
                throw new net.minecraft.test.GameTestException("bundle conversion crashed: " + failure);
            }
        });
    }

    /**
     * Semantic recovery: a referenced furniture hash the bundle forgot to ship a library file for
     * is rebuilt from the complete design its own block entity embeds, lands under the same
     * content-addressed path with a recovered provenance row, and a hash the map's entities
     * disagree on is reported missing instead of guessed.
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "slime_bundle_furniture_recovery", tickLimit = 6000)
    public void bundleConversionRecoversEmbeddedFurnitureDesigns(TestContext context) throws Exception {
        MinecraftServer server = context.getWorld().getServer();
        NbtCompound recoveredDesign = furnitureDesign();
        recoveredDesign.putString("Name", "Recovered Wardrobe");
        NbtCompound conflictingDesign = furnitureDesign();
        conflictingDesign.putString("Name", "Conflicting Variant");
        conflictingDesign.putInt("SizeX", 2);
        NbtList recoveredEntities = new NbtList();
        recoveredEntities.add(furnitureEntity(FURNITURE_HASH));
        recoveredEntities.add(furnitureEntity(RECOVERED_HASH, recoveredDesign));
        NbtList conflictingEntities = new NbtList();
        conflictingEntities.add(furnitureEntity(CONFLICTING_HASH, furnitureDesign()));
        conflictingEntities.add(furnitureEntity(CONFLICTING_HASH, conflictingDesign));
        Path bundle = writeBundle(server, frameRecord(), "recovery",
                Map.of(new ChunkPos(0, 0), terrainRecord(recoveredEntities),
                        new ChunkPos(0, 1), terrainRecord(conflictingEntities)),
                null, new byte[]{1, 9, 4, 2}, null, false);

        context.waitAndRun(1, () -> {
            try {
                SlimeTemplateStore store = testStore(server, "recovery");
                NbtCompound report = MapBundleImports.convert(bundle,
                        Identifier.of("wathe", MAP), Identifier.of("wathe", OUT),
                        store, server.getRegistryManager(), scratchRoot(server), () -> false);
                context.assertTrue(report.getInt("CarriedFurniture") == 1
                                && report.getInt("RecoveredFurniture") == 1,
                        "recovery did not pick up the embedded design: " + report);
                NbtList missing = report.getList("MissingFurniture",
                        net.minecraft.nbt.NbtElement.STRING_TYPE);
                context.assertTrue(missing.size() == 2
                                && missing.getString(0).startsWith(FURNITURE_HASH)
                                && missing.getString(1).startsWith(CONFLICTING_HASH),
                        "the bare and conflicting hashes must stay missing: " + missing);

                try (SlimeTemplateStore.Archive archive = store.open("wathe:" + OUT)) {
                    byte[] carried = archive.read("shared/immersive_furniture/hash/"
                            + RECOVERED_HASH + ".nbt");
                    context.assertTrue(recoveredDesign.equals(NbtIo.readCompressed(
                                    new java.io.ByteArrayInputStream(carried),
                                    net.minecraft.nbt.NbtSizeTracker.ofUnlimitedBytes())),
                            "the recovered library file must round-trip the embedded design");
                    context.assertTrue(!archive.has("shared/immersive_furniture/hash/"
                                    + CONFLICTING_HASH + ".nbt"),
                            "a conflicting hash must never be recovered");
                    context.assertTrue(!archive.has("shared/immersive_furniture/hash/"
                                    + FURNITURE_HASH + ".nbt"),
                            "a hash without any valid design must stay missing");

                    NbtCompound metadata = SlimeNbt.decode(archive.read("metadata.nbt"));
                    NbtList rows = metadata.getList("SharedAssets",
                            net.minecraft.nbt.NbtElement.COMPOUND_TYPE);
                    context.assertTrue(rows.size() == 2, "expected map art + recovered row: " + rows);
                    for (int i = 0; i < rows.size(); i++) {
                        NbtCompound row = rows.getCompound(i);
                        if (!row.getString("kind").equals("furniture_design")) {
                            continue;
                        }
                        context.assertTrue(row.getBoolean("recovered")
                                        && row.getString("sourceEntry").contains(
                                                "components['immersive_furniture:furniture']"),
                                "the recovered row must name its embedded source: " + row);
                    }
                    dev.caecorthus.sparkdlc.round.mapreset.slime.MapBundleAssets
                            .validate(archive, metadata);
                }
                context.complete();
            } catch (Exception failure) {
                throw new net.minecraft.test.GameTestException("furniture recovery crashed: " + failure);
            }
        });
    }

    /** Create-new is unconditional: a second conversion of the same output id refuses. */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "slime_bundle_nooverwrite", tickLimit = 6000)
    public void bundleConversionNeverOverwritesAnExistingTemplate(TestContext context) throws Exception {
        MinecraftServer server = context.getWorld().getServer();
        Path bundle = writeBundle(server);
        context.waitAndRun(1, () -> {
            try {
                SlimeTemplateStore store = testStore(server, "nooverwrite");
                MapBundleImports.convert(bundle, Identifier.of("wathe", MAP),
                        Identifier.of("wathe", OUT), store, server.getRegistryManager(),
                        scratchRoot(server), () -> false);
                try {
                    MapBundleImports.convert(bundle, Identifier.of("wathe", MAP),
                            Identifier.of("wathe", OUT), store, server.getRegistryManager(),
                            scratchRoot(server), () -> false);
                    throw new net.minecraft.test.GameTestException(
                            "a second conversion overwrote the existing template");
                } catch (FileAlreadyExistsException expected) {
                    // The published template stays untouched.
                }
                context.complete();
            } catch (net.minecraft.test.GameTestException failure) {
                throw failure;
            } catch (Exception failure) {
                throw new net.minecraft.test.GameTestException("no-overwrite verification crashed: " + failure);
            }
        });
    }

    /**
     * Opt-in audit of the shipped multi-map bundle. Setting {@code -Dsparkdlc.realBundleSource}
     * to the real zip makes this read it directly (never copied, never modified): probe must
     * catalog every shipped map, and each is converted into an isolated audit store where the
     * report, the archive metadata and a copy boot — including the registered dimension holder
     * the client spawn packet serializes — are checked per map. Referenced-but-missing shared
     * assets stay recorded as missing instead of blocking, and the source zip's SHA-256 is
     * compared before and after to prove the importer is strictly read-only. The compressed
     * .sparkmap products stay in the audit store for inspection; the source tree is never
     * materialized on disk. Without the property the test completes immediately, keeping the
     * ordinary suite synthetic-only.
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "slime_bundle_realaudit", tickLimit = 180000)
    public void realBundleAuditConvertsEveryShippedMap(TestContext context) throws Exception {
        String source = System.getProperty("sparkdlc.realBundleSource");
        if (source == null || source.isBlank()) {
            context.complete();
            return;
        }
        // Decompression of a multi-hundred-megabyte bundle must never sit inside one server
        // tick: conversions run on a single background audit thread while every registry or
        // world touch (probe decisions are pure reads of zip bytes and configuration entries;
        // NativeSlimeWorld creation, the dimension holder check, the spawn packet write and
        // copy teardown) stays on the server thread. One map fully completes — product written,
        // verdict recorded — before the next conversion starts, so the watchdog never sees a
        // blocked tick and every per-map verdict lands in the audit log even when a later map
        // or the JVM itself dies mid-run.
        context.waitAndRun(1, () -> {
            try {
                Path zip = Path.of(source);
                context.assertTrue(Files.isRegularFile(zip), "the real bundle source is missing: " + zip);
                AuditState audit = new AuditState();
                audit.zip = zip;
                audit.server = context.getWorld().getServer();
                audit.shaBefore = sha256(zip);
                audit.catalog = MapBundleImports.probe(zip);
                context.assertTrue(audit.catalog.size() == 15,
                        "the shipped bundle catalogs " + audit.catalog.size() + " maps instead of 15: "
                                + audit.catalog.stream().map(MapBundleImports.Entry::folder).toList());
                audit.store = new SlimeTemplateStore(audit.server.getSavePath(WorldSavePath.ROOT)
                        .resolve("sparkdlc/bundle-audit-templates-" + RUN));
                audit.scratchRoot = audit.server.getSavePath(WorldSavePath.ROOT)
                        .resolve("sparkdlc/bundle-audit-scratch-" + RUN);
                audit.log.append("real bundle audit  source=").append(zip).append('\n');
                audit.log.append("sha256-before=").append(audit.shaBefore).append('\n');
                audit.executor = java.util.concurrent.Executors.newSingleThreadExecutor(worker -> {
                    Thread thread = new Thread(worker, "sparkdlc-bundle-audit");
                    thread.setDaemon(true);
                    return thread;
                });
                startAuditConversion(context, audit, 0);
                context.waitAndRun(2, () -> awaitAuditStep(context, audit, 0));
            } catch (net.minecraft.test.GameTestException failure) {
                throw failure;
            } catch (Exception failure) {
                throw new net.minecraft.test.GameTestException("real bundle audit crashed: " + failure);
            }
        });
    }

    private static final class AuditState {
        Path zip;
        MinecraftServer server;
        String shaBefore;
        List<MapBundleImports.Entry> catalog;
        SlimeTemplateStore store;
        Path scratchRoot;
        java.util.concurrent.ExecutorService executor;
        final StringBuilder log = new StringBuilder();
        final java.util.concurrent.atomic.AtomicReference<java.util.concurrent.Future<NbtCompound>> conversion =
                new java.util.concurrent.atomic.AtomicReference<>();
        int booted;
        int missingMaps;
        int missingFurniture;
        final List<String> bootFailures = new ArrayList<>();
        boolean finished;

        String outputId(MapBundleImports.Entry entry) {
            return Boolean.getBoolean("sparkdlc.realBundleCanonicalIds") ? entry.folder() : "bndaudit_" + entry.folder();
        }
    }

    /** Schedules map {@code index} for background conversion. Pure zip/region IO only. */
    private static void startAuditConversion(TestContext context, AuditState audit, int index) {
        MapBundleImports.Entry entry = audit.catalog.get(index);
        String outId = audit.outputId(entry);
        Path mapScratch = audit.scratchRoot.resolve(entry.folder());
        audit.conversion.set(audit.executor.submit(() -> MapBundleImports.convert(audit.zip,
                Identifier.of("wathe", entry.folder()), Identifier.of("wathe", outId),
                audit.store, audit.server.getRegistryManager(), mapScratch, () -> false)));
    }

    /**
     * Server-thread polling step: when the background conversion of map {@code index} is done,
     * the boot verification runs right here and the next conversion starts. A finished
     * conversion that failed is recorded as its own verdict and the audit continues with the
     * next map — one broken map must never hide the remaining verdicts.
     */
    private static void awaitAuditStep(TestContext context, AuditState audit, int index) {
        java.util.concurrent.Future<NbtCompound> future = audit.conversion.get();
        if (future == null || !future.isDone()) {
            // Headless GameTest advances ticks without wall-clock pacing; let the IO worker run.
            java.util.concurrent.locks.LockSupport.parkNanos(5_000_000L);
            context.waitAndRun(2, () -> awaitAuditStep(context, audit, index));
            return;
        }
        try {
            MapBundleImports.Entry entry = audit.catalog.get(index);
            String outId = audit.outputId(entry);
            Path mapScratch = audit.scratchRoot.resolve(entry.folder());
            String verdict = "CONVERT-PENDING";
            int entriesWritten = -1;
            int carriedMapArt = 0;
            int carriedFurniture = 0;
            int missingMapData = 0;
            int missingFurnitureRows = 0;
            int dependencies = 0;
            NbtCompound report = null;
            try {
                report = future.get();
            } catch (java.util.concurrent.ExecutionException failure) {
                verdict = "CONVERT-FAILED:" + failure.getCause().getClass().getSimpleName()
                        + " " + failure.getCause().getMessage();
                audit.bootFailures.add(entry.folder() + " convert: " + verdict);
            }
            if (report != null) {
                context.assertTrue(("wathe:" + outId).equals(report.getString("MapId")),
                        entry.folder() + " published under the wrong id: " + report.getString("MapId"));
                context.assertTrue(report.getInt("EntriesWritten") > 0,
                        entry.folder() + " converted zero chunk records");
                entriesWritten = report.getInt("EntriesWritten");
                carriedMapArt = report.getInt("CarriedMapData");
                carriedFurniture = report.getInt("CarriedFurniture");
                missingMapData = report.getList("MissingMapData",
                        net.minecraft.nbt.NbtElement.STRING_TYPE).size();
                missingFurnitureRows = report.getList("MissingFurniture",
                        net.minecraft.nbt.NbtElement.STRING_TYPE).size();
                dependencies = report.getList("Dependencies",
                        net.minecraft.nbt.NbtElement.STRING_TYPE).size();
                audit.missingMaps += missingMapData;
                audit.missingFurniture += missingFurnitureRows;

                try (SlimeTemplateStore.Archive archive = audit.store.open("wathe:" + outId)) {
                    NbtCompound metadata = SlimeNbt.decode(archive.read("metadata.nbt"));
                    context.assertTrue(metadata.getCompound("DataUpgrades").equals(report.getCompound("DataUpgrades")),
                            entry.folder() + " migration report differs from the installed metadata");
                    dev.caecorthus.sparkdlc.round.mapreset.slime.MapBundleAssets.validate(archive, metadata);
                    context.assertTrue(metadata.getBoolean("BundleImport"),
                            entry.folder() + " lost its provenance flag");
                    context.assertTrue(metadata.contains("DimensionOptions"),
                            entry.folder() + " lost its authored dimension options");
                    context.assertTrue(("wathe:" + outId).equals(metadata.getString("MapId")),
                            entry.folder() + " metadata bound the wrong map id");
                }

                verdict = verifyAuditBoot(context, audit, entry, outId);
            }
            String line = "map=" + entry.folder()
                    + " chunks=" + entriesWritten
                    + " mapArt=" + carriedMapArt
                    + " furniture=" + carriedFurniture
                    + " recoveredFurniture=" + (report == null ? 0 : report.getInt("RecoveredFurniture"))
                    + " missingMapData=" + missingMapData
                    + " missingFurniture=" + missingFurnitureRows
                    + " upgrades=" + (report == null ? "-" : report.getCompound("DataUpgrades"))
                    + " dependencies=" + dependencies
                    + " boot=" + verdict;
            audit.log.append(line).append('\n');
            System.out.println("[bundle-audit] " + line);
            if (Files.isDirectory(mapScratch)) {
                try (var leftover = Files.list(mapScratch)) {
                    if (leftover.findFirst().isEmpty()) {
                        Files.deleteIfExists(mapScratch);
                    } else {
                        audit.log.append("  note: spool not empty after conversion of ").append(entry.folder())
                                .append('\n');
                    }
                }
            }
        } catch (net.minecraft.test.GameTestException failure) {
            throw failure;
        } catch (Exception failure) {
            throw new net.minecraft.test.GameTestException(
                    "audit step crashed for map " + audit.catalog.get(index).folder() + ": " + failure);
        }
        if (index + 1 < audit.catalog.size()) {
            startAuditConversion(context, audit, index + 1);
            context.waitAndRun(1, () -> awaitAuditStep(context, audit, index + 1));
        } else {
            finishAudit(context, audit);
        }
    }

    /**
     * Boots one converted copy on the server thread: the dimension entry must resolve to a
     * registered holder — the shape the client spawn packet codec can serialize — and the
     * packet itself is written once to prove it. The copy is closed before returning.
     */
    private static String verifyAuditBoot(TestContext context, AuditState audit,
            MapBundleImports.Entry entry, String outId) throws Exception {
        SlimeTemplateStore.Archive copyArchive = audit.store.open("wathe:" + outId);
        NativeSlimeWorld copy = null;
        try {
            copy = NativeSlimeWorld.create(audit.server,
                    RegistryKey.of(RegistryKeys.WORLD, Identifier.of("wathe", outId)),
                    copyArchive);
            copyArchive = null;
            net.minecraft.registry.entry.RegistryEntry<net.minecraft.world.dimension.DimensionType> holder =
                    copy.world().getDimensionEntry();
            if (holder.getKeyOrValue().left().isEmpty()) {
                String detail = entry.folder() + " booted on a direct dimension entry; the client"
                        + " spawn packet codec cannot serialize that holder";
                audit.bootFailures.add(entry.folder() + " direct-holder: " + detail);
                return "BOOT-DIRECT-ENTRY";
            }
            net.minecraft.network.packet.s2c.play.CommonPlayerSpawnInfo spawnInfo =
                    new net.minecraft.network.packet.s2c.play.CommonPlayerSpawnInfo(
                            holder, copy.world().getRegistryKey(), copy.world().getSeed(),
                            net.minecraft.world.GameMode.ADVENTURE,
                            net.minecraft.world.GameMode.ADVENTURE, false, false,
                            java.util.Optional.empty(), 0);
            net.minecraft.network.RegistryByteBuf buffer = net.minecraft.network.RegistryByteBuf
                    .makeFactory(audit.server.getRegistryManager())
                    .apply(io.netty.buffer.Unpooled.buffer());
            try {
                spawnInfo.write(buffer);
                context.assertTrue(buffer.readableBytes() > 0,
                        entry.folder() + " produced an unserializable spawn info");
            } finally {
                buffer.release();
            }
            audit.booted++;
            return "booted:" + holder.getKeyOrValue().left()
                    .map(key -> key.getValue().toString()).orElse("direct");
        } catch (net.minecraft.test.GameTestException failure) {
            throw failure;
        } catch (Exception failure) {
            audit.bootFailures.add(entry.folder() + " boot: " + failure.getClass().getSimpleName()
                    + " " + failure.getMessage());
            return "BOOT-FAILED:" + failure.getClass().getSimpleName() + " " + failure.getMessage();
        } finally {
            if (copy != null) {
                copy.close();
            } else if (copyArchive != null) {
                copyArchive.close();
            }
        }
    }

    private static void finishAudit(TestContext context, AuditState audit) {
        try {
            audit.executor.shutdown();
            context.assertTrue(audit.store.exists("wathe:" + audit.outputId(audit.catalog.getFirst())),
                    "the audit store lost its first product");
            String shaAfter = sha256(audit.zip);
            context.assertTrue(audit.shaBefore.equals(shaAfter),
                    "the source zip changed during import");
            audit.log.append("sha256-after=").append(shaAfter).append('\n');
            audit.log.append("conversions=").append(audit.catalog.size())
                    .append(" booted=").append(audit.booted).append('/').append(audit.catalog.size())
                    .append(" missingMapData-total=").append(audit.missingMaps)
                    .append(" missingFurniture-total=").append(audit.missingFurniture).append('\n');
            for (String failure : audit.bootFailures) {
                audit.log.append("failure: ").append(failure).append('\n');
            }
            context.assertTrue(audit.missingMaps > 0 || audit.missingFurniture > 0,
                    "the shipped bundle must surface its known missing-asset lists");
            Files.writeString(audit.server.getSavePath(WorldSavePath.ROOT)
                    .resolve("sparkdlc/bundle-audit-" + RUN + ".log"), audit.log.toString());
            System.out.println(audit.log);
            context.assertTrue(audit.booted == audit.catalog.size(), "real bundle conversion or boot failed: " + audit.bootFailures);
            audit.finished = true;
            context.complete();
        } catch (net.minecraft.test.GameTestException failure) {
            throw failure;
        } catch (Exception failure) {
            throw new net.minecraft.test.GameTestException("audit finalization crashed: " + failure);
        }
    }

    private static String sha256(Path file) throws Exception {
        java.security.MessageDigest digest = java.security.MessageDigest.getInstance("SHA-256");
        try (java.io.InputStream input = Files.newInputStream(file)) {
            byte[] buffer = new byte[1 << 20];
            for (int read = input.read(buffer); read >= 0; read = input.read(buffer)) {
                digest.update(buffer, 0, read);
            }
        }
        StringBuilder hex = new StringBuilder();
        for (byte b : digest.digest()) {
            hex.append(Character.forDigit((b >> 4) & 0xF, 16)).append(Character.forDigit(b & 0xF, 16));
        }
        return hex.toString();
    }

    /** A cancelled conversion publishes nothing and leaves no spool behind. */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "slime_bundle_cancel", tickLimit = 6000)
    public void cancelledConversionPublishesNothingAndReclaimsItsSpool(TestContext context) throws Exception {
        MinecraftServer server = context.getWorld().getServer();
        Path bundle = writeBundle(server);
        context.waitAndRun(1, () -> {
            try {
                SlimeTemplateStore store = testStore(server, "cancelled");
                Path scratch = scratchRoot(server);
                try {
                    MapBundleImports.convert(bundle, Identifier.of("wathe", MAP),
                            Identifier.of("wathe", OUT), store, server.getRegistryManager(),
                            scratch, () -> true);
                    throw new net.minecraft.test.GameTestException("a cancelled conversion published");
                } catch (java.io.IOException expected) {
                    // cancellation is an ordinary refusal path
                }
                context.assertTrue(!store.exists("wathe:" + OUT),
                        "a cancelled conversion left a template behind");
                if (Files.isDirectory(scratch)) {
                    try (var stream = Files.list(scratch)) {
                        context.assertTrue(stream.findFirst().isEmpty(),
                                "the conversion spool was not reclaimed: " + scratch);
                    }
                }
                context.complete();
            } catch (net.minecraft.test.GameTestException failure) {
                throw failure;
            } catch (Exception failure) {
                throw new net.minecraft.test.GameTestException("cancellation verification crashed: " + failure);
            }
        });
    }

    // ---------------------------------------------------------------------------------------------
    // Ordinary Anvil world zips
    // ---------------------------------------------------------------------------------------------

    private static String worldAreasJson() {
        return "{\"rooms\":["
                + "{\"_comment\":\"房间 1\",\"name\":\"大厅\",\"max_players\":3,"
                + "\"spawn_points\":[{\"x\":1.5,\"y\":64.0,\"z\":-2.5,\"yaw\":90.0,\"pitch\":0.0}]},"
                + "{\"name\":\"甲板\",\"spawn_points\":[{\"x\":86.5,\"y\":267.0,\"z\":-8.5,"
                + "\"yaw\":-90.0,\"pitch\":0.0}]}],"
                + "\"fog\":{\"start\":0,\"end_moving\":130,\"end_stationary\":200,"
                + "\"night_color\":\"E406060B\"}}";
    }

    /** An entity chunk mixing an item frame with a saved player, as an ordinary world stores them. */
    private static NbtCompound worldEntitiesRecord() {
        NbtCompound record = frameRecord();
        NbtCompound player = new NbtCompound();
        player.putString("id", "minecraft:player");
        NbtCompound inventory = new NbtCompound();
        inventory.putString("id", "minecraft:filled_map");
        inventory.putInt("count", 1);
        player.put("Inventory", new NbtList());
        player.getList("Inventory", net.minecraft.nbt.NbtElement.COMPOUND_TYPE).add(inventory);
        record.getList("Entities", net.minecraft.nbt.NbtElement.COMPOUND_TYPE).add(player);
        return record;
    }

    /** A level.dat in the plain save shape: name, version id, seed and overworld options. */
    private static byte[] levelDatBytes(String levelName) throws Exception {
        NbtCompound layers = new NbtCompound();
        NbtCompound layer = new NbtCompound();
        layer.putString("block", "minecraft:air");
        layer.putInt("height", 1);
        NbtList layerList = new NbtList();
        layerList.add(layer);
        layers.put("layers", layerList);
        NbtCompound generator = new NbtCompound();
        generator.putString("type", "minecraft:flat");
        generator.put("settings", layers);
        NbtCompound overworld = new NbtCompound();
        overworld.putString("type", "minecraft:overworld");
        overworld.put("generator", generator);
        NbtCompound dimensions = new NbtCompound();
        dimensions.put("minecraft:overworld", overworld);
        NbtCompound settings = new NbtCompound();
        settings.put("dimensions", dimensions);
        settings.putLong("seed", 42424242L);
        NbtCompound version = new NbtCompound();
        version.putInt("Id", 3955);
        version.putString("Name", "1.20.5");
        NbtCompound data = new NbtCompound();
        data.putString("LevelName", levelName);
        data.put("Version", version);
        data.put("WorldGenSettings", settings);
        data.putInt("SpawnX", 86);
        data.putInt("SpawnY", 267);
        data.putInt("SpawnZ", -8);
        NbtHelper.putDataVersion(data);
        NbtCompound root = new NbtCompound();
        root.put("Data", data);
        java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
        NbtIo.writeCompressed(root, bytes);
        return bytes.toByteArray();
    }

    /**
     * One ordinary world zip: region/entities/poi/data/level.dat plus the furniture library, an
     * authored areas datapack, extra dimensions and the player roots that must never convert.
     * {@code root} is "" for the zip-root layout or one wrapper folder like {@code "pack/"}.
     */
    private static Path writeWorldZip(MinecraftServer server, String scenario, String root,
            String zipName) throws Exception {
        return writeWorldZip(server, scenario, root, zipName, "幽灵船(Berry)");
    }

    private static Path writeWorldZip(MinecraftServer server, String scenario, String root,
            String zipName, String levelName) throws Exception {
        return writeWorldZip(server, scenario, root, zipName, levelName, true);
    }

    static Path writeWorldZip(MinecraftServer server, String scenario, String root,
            String zipName, String levelName, boolean furniture) throws Exception {
        Path scratch = server.getSavePath(WorldSavePath.ROOT)
                .resolve("sparkdlc/world-gametest-" + RUN + "-" + scenario);
        Files.createDirectories(scratch);
        Path world = scratch.resolve("world-src");
        writeChannelRecord(server, world, "region", new ChunkPos(0, 0), furniture ? terrainRecord() : terrainRecord(new NbtList()));
        writeChannelRecord(server, world, "entities", new ChunkPos(0, 0), worldEntitiesRecord());
        Path data = Files.createDirectories(world.resolve("data"));
        Files.write(data.resolve("cardinal_world_components.dat"), cardinalDat());
        Files.write(data.resolve("map_" + MAP_ART_ID + ".dat"), new byte[]{1, 9, 4, 2});
        Map<String, byte[]> entries = new TreeMap<>();
        entries.put(root + "level.dat", levelDatBytes(levelName));
        entries.put(root + "session.lock", new byte[]{0});
        entries.put(root + "icon.png", new byte[]{1});
        entries.put(root + "level.dat_old", new byte[]{2});
        entries.put(root + "playerdata/7e6bcff7-55e0-4b46-b35e-c9de5f8f7e2c.dat", new byte[]{3});
        entries.put(root + "stats/7e6bcff7-55e0-4b46-b35e-c9de5f8f7e2c.json",
                "{\"stats\":{}}".getBytes(StandardCharsets.UTF_8));
        entries.put(root + "advancements/7e6bcff7-55e0-4b46-b35e-c9de5f8f7e2c.json",
                "{}".getBytes(StandardCharsets.UTF_8));
        entries.put(root + "DIM1/data/raids_end.dat", new byte[]{4});
        entries.put(root + "dimensions/minecraft/server_test_level/data/extra.dat", new byte[]{5});
        entries.put(root + "datapacks/default/pack.mcmeta",
                "{\"pack\":{\"pack_format\":48,\"description\":\"gametest\"}}"
                        .getBytes(StandardCharsets.UTF_8));
        entries.put(root + "datapacks/default/data/wathe/areas/default.json",
                worldAreasJson().getBytes(StandardCharsets.UTF_8));
        if (furniture) entries.put(root + "immersive_furniture/hash/" + FURNITURE_HASH + ".nbt", furnitureDesignNbt());
        addTree(entries, root, world);
        Path zip = scratch.resolve(zipName);
        try (OutputStream output = Files.newOutputStream(zip);
                ZipOutputStream archive = new ZipOutputStream(output)) {
            for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
                archive.putNextEntry(new ZipEntry(entry.getKey()));
                archive.write(entry.getValue());
                archive.closeEntry();
            }
        }
        return zip;
    }

    private static void verifyWorldProduct(TestContext context, MinecraftServer server,
            SlimeTemplateStore store, String out) throws Exception {
        try (SlimeTemplateStore.Archive archive = store.open("wathe:" + out)) {
            context.assertTrue(archive.has("region/0.0.nbt"), "terrain missing");
            context.assertTrue(archive.has("entities/0.0.nbt"), "entities missing");
            context.assertTrue(archive.has("assets/data/cardinal_world_components.dat"),
                    "the CCA data file did not travel");
            context.assertTrue(archive.has("assets/data/map_" + MAP_ART_ID + ".dat"),
                    "the referenced map art is not carried");
            context.assertTrue(archive.has("shared/immersive_furniture/hash/" + FURNITURE_HASH + ".nbt"),
                    "the furniture design is not carried");
            context.assertTrue(archive.has("assets/data/idcounts.dat"),
                    "the instance id counter was not raised");
            for (String entry : archive.entries()) {
                context.assertTrue(!entry.contains("playerdata") && !entry.contains("stats")
                                && !entry.contains("advancements") && !entry.contains("level.dat"),
                        "world-only state leaked into the archive: " + entry);
            }
            NbtCompound entities = SlimeNbt.decode(archive.read("entities/0.0.nbt"));
            for (int i = 0; i < entities.getList("Entities", net.minecraft.nbt.NbtElement.COMPOUND_TYPE)
                    .size(); i++) {
                context.assertTrue(!"minecraft:player".equals(entities.getList("Entities",
                                net.minecraft.nbt.NbtElement.COMPOUND_TYPE).getCompound(i).getString("id")),
                        "a saved player entity reached the archive");
            }
            NbtCompound metadata = SlimeNbt.decode(archive.read("metadata.nbt"));
            context.assertTrue(metadata.getBoolean("BundleImport"), "provenance flag missing");
            context.assertTrue("anvil-world".equals(metadata.getCompound("BundleProvenance")
                            .getString("ArchiveLayout")),
                    "the provenance must name the anvil-world layout: "
                            + metadata.getCompound("BundleProvenance"));
            context.assertTrue("minecraft:overworld".equals(metadata.getCompound("DimensionOptions")
                            .getString("type")),
                    "level.dat's overworld reference was not kept verbatim: "
                            + metadata.getCompound("DimensionOptions"));
            context.assertTrue("minecraft:flat".equals(metadata.getCompound("DimensionOptions")
                            .getCompound("generator").getString("type")),
                    "the authored generator did not survive: "
                            + metadata.getCompound("DimensionOptions"));
            context.assertTrue(metadata.getLong("Seed") == 42424242L,
                    "the world seed did not reach the template: " + metadata.getLong("Seed"));
            context.assertTrue("幽灵船(Berry)".equals(metadata.getCompound("MapDefinition")
                            .getString("DisplayName")),
                    "the level name did not reach the definition: "
                            + metadata.getCompound("MapDefinition"));
            context.assertTrue("minecraft:overworld".equals(metadata.getCompound("MapDefinition")
                            .getString("SourceDimension")),
                    "an ordinary world must name its real source dimension");
            NbtCompound configuration = metadata.getCompound("MapConfiguration");
            context.assertTrue(configuration.getList("rooms",
                            net.minecraft.nbt.NbtElement.COMPOUND_TYPE).size() == 2,
                    "the areas document lost its rooms: " + configuration);
            context.assertTrue(configuration.getCompound("fog").getInt("end_moving") == 130,
                    "the areas document lost its fog section: " + configuration);
            var color = MapEditEnvironment.NumberField.FOG_NIGHT_COLOR;
            context.assertTrue(MapEditEnvironment.getNumber(MapEditEnvironment.snapshot(metadata), color) == 0xE406060BL,
                    "the editor snapshot lost Berry's night fog color");
            var problems = MapEditEnvironment.validate(metadata);
            context.assertTrue(problems.isEmpty(), "the imported environment blocks draft saving: " + problems);
            dev.caecorthus.sparkdlc.round.mapreset.slime.MapBundleAssets.validate(archive, metadata);
        }
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "slime_world_fog_color")
    public void storedNightFogColorsRemainEditable(TestContext context) throws Exception {
        NbtCompound document = new NbtCompound();
        NbtCompound configuration = new NbtCompound();
        NbtCompound fog = new NbtCompound();
        document.put("MapConfiguration", configuration);
        configuration.put("fog", fog);
        var color = MapEditEnvironment.NumberField.FOG_NIGHT_COLOR;
        for (String text : List.of("E406060B", "#e406060b", "0xE406060B", " 0XE406060B ")) {
            fog.putString("night_color", text);
            context.assertTrue(MapEditEnvironment.getNumber(document, color) == 0xE406060BL
                            && MapEditEnvironment.validate(document).isEmpty(),
                    "stored night fog color failed to load: " + text);
        }
        MapEditEnvironment.setNumber(document, color, 0xFF336699L);
        NbtCompound saved = SlimeNbt.decode(SlimeNbt.encode(document));
        context.assertTrue(MapEditEnvironment.getNumber(saved, color) == 0xFF336699L
                        && MapEditEnvironment.validate(saved).isEmpty(),
                "the edited night fog color did not survive saving");
        for (String text : List.of("", "#", "0x", "E406060G", "1E406060B", "+1234", "-1")) {
            fog.putString("night_color", text);
            context.assertTrue(MapEditEnvironment.validate(document).contains("fog.night_color:wrong_type"),
                    "invalid night fog color was accepted: " + text);
        }
        context.complete();
    }

    /**
     * The ordinary world shape at the zip root: probe derives the bracketed alias id, convert
     * carries terrain, CCA data, furniture, map art and the areas configuration while player
     * roots and saved player entities stay out, and the copy boots like a bundle product.
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "slime_world_convert", tickLimit = 6000)
    public void ordinaryWorldZipConvertsBootableTemplate(TestContext context) throws Exception {
        MinecraftServer server = context.getWorld().getServer();
        Path zip = writeWorldZip(server, "root", "", "幽灵船(Berry).zip");
        context.waitAndRun(1, () -> {
            try {
                List<MapBundleImports.Entry> probed = MapBundleImports.probe(zip);
                context.assertTrue(probed.size() == 1, "a world zip must catalog exactly one map: " + probed);
                context.assertTrue(probed.get(0).sourceId().equals(Identifier.of("wathe", "berry")),
                        "the bracketed alias must drive the suggested id: " + probed.get(0).sourceId());
                context.assertTrue("幽灵船(Berry)".equals(probed.get(0).displayName()),
                        "probe lost the level name");
                SlimeTemplateStore store = testStore(server, "worldroot");
                NbtCompound report = MapBundleImports.convert(zip,
                        Identifier.of("wathe", "berry"), Identifier.of("wathe", OUT),
                        store, server.getRegistryManager(), scratchRoot(server), () -> false);
                context.assertTrue(report.getInt("SkippedPlayerFiles") == 3,
                        "the player roots must be counted as skipped: " + report);
                context.assertTrue(report.getInt("StrippedPlayerEntities") == 1,
                        "the saved player entity must be stripped: " + report);
                context.assertTrue(report.getInt("CarriedFurniture") == 1
                                && report.getInt("CarriedMapData") == 1,
                        "furniture and map art did not travel: " + report);
                verifyWorldProduct(context, server, store, OUT);
                context.complete();
            } catch (Exception failure) {
                throw new net.minecraft.test.GameTestException("world zip conversion crashed: " + failure);
            }
        });
    }

    /** The same world inside a single wrapper folder resolves identically. */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "slime_world_wrapped", tickLimit = 6000)
    public void wrappedWorldZipConvertsIdentically(TestContext context) throws Exception {
        MinecraftServer server = context.getWorld().getServer();
        Path zip = writeWorldZip(server, "wrapped", "pack/", "幽灵船(Berry).zip");
        context.waitAndRun(1, () -> {
            try {
                List<MapBundleImports.Entry> probed = MapBundleImports.probe(zip);
                context.assertTrue(probed.size() == 1
                                && probed.get(0).sourceId().equals(Identifier.of("wathe", "berry")),
                        "a wrapped world must resolve the same single map: " + probed);
                SlimeTemplateStore store = testStore(server, "worldwrap");
                MapBundleImports.convert(zip, Identifier.of("wathe", "berry"),
                        Identifier.of("wathe", OUT), store, server.getRegistryManager(),
                        scratchRoot(server), () -> false);
                verifyWorldProduct(context, server, store, OUT);
                context.complete();
            } catch (Exception failure) {
                throw new net.minecraft.test.GameTestException("wrapped world conversion crashed: " + failure);
            }
        });
    }

    /** A title without any usable ASCII collapses to a stable fingerprinted id. */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "slime_world_fingerprint", tickLimit = 6000)
    public void untitledWorldZipGetsAStableFingerprintId(TestContext context) throws Exception {
        MinecraftServer server = context.getWorld().getServer();
        Path zip = writeWorldZip(server, "fingerprint", "", "海底世界.zip", "深海遗迹");
        context.waitAndRun(1, () -> {
            try {
                List<MapBundleImports.Entry> probed = MapBundleImports.probe(zip);
                context.assertTrue(probed.size() == 1, "a world zip must catalog exactly one map");
                String path = probed.get(0).sourceId().getPath();
                context.assertTrue(path.matches("map_[0-9a-f]{12}"),
                        "a name without usable ASCII needs the stable fingerprint id: " + path);
                SlimeTemplateStore store = testStore(server, "worldfinger");
                MapBundleImports.convert(zip, probed.get(0).sourceId(),
                        Identifier.of("wathe", OUT), store, server.getRegistryManager(),
                        scratchRoot(server), () -> false);
                context.assertTrue(store.exists("wathe:" + OUT), "the fingerprinted world did not publish");
                context.complete();
            } catch (Exception failure) {
                throw new net.minecraft.test.GameTestException("fingerprint world conversion crashed: " + failure);
            }
        });
    }
}
