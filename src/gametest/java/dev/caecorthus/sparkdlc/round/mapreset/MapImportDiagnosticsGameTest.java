package dev.caecorthus.sparkdlc.round.mapreset;

import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeImportDiagnostics;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeNbt;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeSourceWorldIO;
import dev.caecorthus.sparkdlc.round.mapreset.slime.storage.SlimeTemplateStore;
import java.nio.file.Path;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;
import net.minecraft.util.WorldSavePath;
import net.minecraft.world.dimension.DimensionOptions;
import net.minecraft.world.dimension.DimensionType;

/**
 * Live-registry import diagnostics: captured dimension options must carry the dimension type
 * itself (self-contained against a foreign server), dangling references must surface their exact
 * dependency, and the DUMMY/palette scan verdicts hold against real registries.
 */
public final class MapImportDiagnosticsGameTest implements FabricGameTest {

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "import_diagnostics", tickLimit = 400)
    public void capturedDimensionOptionsInlineTheDimensionTypeItself(TestContext context) throws Exception {
        var world = context.getWorld();
        DimensionOptions options = new DimensionOptions(world.getDimensionEntry(),
                world.getChunkManager().getChunkGenerator());
        NbtCompound encoded = SlimeSourceWorldIO.encodeDimensionOptions(world.getRegistryManager(), options);

        // Self-containment: the type must be the dimension type's own definition, so an archive
        // captured here can resolve on a server whose registry never heard of it — the exact
        // wathe:fake_end failure mode of the space-station generation.
        context.assertTrue(encoded.contains("type", NbtElement.COMPOUND_TYPE),
                "captured DimensionOptions must inline the dimension type definition, got: " + encoded.get("type"));
        NbtCompound type = encoded.getCompound("type");
        DimensionType actual = world.getDimension();
        context.assertTrue(type.getInt("min_y") == actual.minY() && type.getInt("height") == actual.height(),
                "the inlined definition must be the actual values of the registered type, got: " + type);

        // The decisive self-containment proof: the inlined definition decodes through the plain
        // dimension-type codec with NO registry operations at all — exactly what a foreign server
        // without the type's registration can still do.
        com.mojang.serialization.DataResult<DimensionType> standalone = DimensionType.CODEC.parse(
                net.minecraft.nbt.NbtOps.INSTANCE, type);
        context.assertTrue(standalone.result().isPresent(),
                "the inlined type must decode with zero registry context: " + standalone.error().map(Object::toString).orElse(""));
        DimensionType rebuilt = standalone.result().orElseThrow();
        context.assertTrue(rebuilt.minY() == actual.minY() && rebuilt.height() == actual.height(),
                "the standalone-decoded type carries the same values as the registered original");

        // The payload must still resolve against the live server, bit for bit.
        SlimeSourceWorldIO.Resolution resolved = SlimeSourceWorldIO.decodeDimensionOptions(
                world.getRegistryManager(), encoded);
        context.assertTrue(resolved.status() == SlimeSourceWorldIO.Status.RESOLVED,
                "an inlined capture must still decode on the capturing server: " + resolved.detail());
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "import_diagnostics", tickLimit = 400)
    public void decodedImportOptionsSerializeThroughTheClientSpawnProtocol(TestContext context) throws Exception {
        // The network red line: CommonPlayerSpawnInfo.write uses the single-argument
        // registry-entry packet codec, which can only encode registered holders. Options decoded
        // from an inlined capture must therefore come back as the registry's own reference —
        // a direct holder here breaks every player spawn into the imported map.
        var world = context.getWorld();
        DimensionOptions options = new DimensionOptions(world.getDimensionEntry(),
                world.getChunkManager().getChunkGenerator());
        NbtCompound encoded = SlimeSourceWorldIO.encodeDimensionOptions(world.getRegistryManager(), options);
        SlimeSourceWorldIO.Resolution resolution = SlimeSourceWorldIO.decodeDimensionOptions(
                world.getRegistryManager(), encoded);
        context.assertTrue(resolution.status() == SlimeSourceWorldIO.Status.RESOLVED,
                "the capture must resolve on the capturing server: " + resolution.detail());
        var entry = resolution.options().dimensionTypeEntry();
        context.assertTrue(entry.getKeyOrValue().left().isPresent(),
                "the decoded dimension type must be a registered holder, never the inline direct entry");
        net.minecraft.network.RegistryByteBuf buf = new net.minecraft.network.RegistryByteBuf(
                io.netty.buffer.Unpooled.buffer(), world.getRegistryManager());
        try {
            new net.minecraft.network.packet.s2c.play.CommonPlayerSpawnInfo(
                    entry, world.getRegistryKey(), 42L, net.minecraft.world.GameMode.SPECTATOR,
                    net.minecraft.world.GameMode.SPECTATOR, false, false, java.util.Optional.empty(), 0)
                    .write(buf);
            var received = new net.minecraft.network.packet.s2c.play.CommonPlayerSpawnInfo(buf);
            context.assertTrue(received.dimensionType().getKeyOrValue().left().equals(entry.getKeyOrValue().left()),
                    "the receiving client must recover the exact registered dimension type");
        } finally {
            buf.release();
        }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "import_diagnostics", tickLimit = 400)
    public void directHolderCannotSerializeThroughTheClientSpawnProtocol(TestContext context) {
        // Reproduce an inline decode: a detached value, not the registry's original value
        // wrapped in another holder. Exercise the receiving codec as well as the write.
        var world = context.getWorld();
        var encodedType = DimensionType.CODEC.encodeStart(net.minecraft.nbt.NbtOps.INSTANCE,
                world.getDimension()).getOrThrow();
        var detached = DimensionType.CODEC.parse(net.minecraft.nbt.NbtOps.INSTANCE, encodedType).getOrThrow();
        var direct = net.minecraft.registry.entry.RegistryEntry.of(detached);
        net.minecraft.network.RegistryByteBuf buf = new net.minecraft.network.RegistryByteBuf(
                io.netty.buffer.Unpooled.buffer(), world.getRegistryManager());
        boolean failed = false;
        try {
            new net.minecraft.network.packet.s2c.play.CommonPlayerSpawnInfo(
                    direct, world.getRegistryKey(), 42L, net.minecraft.world.GameMode.SPECTATOR,
                    net.minecraft.world.GameMode.SPECTATOR, false, false, java.util.Optional.empty(), 0)
                    .write(buf);
            new net.minecraft.network.packet.s2c.play.CommonPlayerSpawnInfo(buf);
        } catch (RuntimeException expected) {
            failed = true;
        } finally {
            buf.release();
        }
        context.assertTrue(failed,
                "the control case must fail: a direct dimension-type holder cannot reach the client");
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "import_diagnostics", tickLimit = 400)
    public void unmatchedInlineDefinitionIsBrokenWithItsDefinitionNotSilentlyDefaulted(TestContext context) throws Exception {
        // A foreign type nothing on this server matches: resolution must be honestly BROKEN —
        // never normalized onto some default type, which would spawn players into dimension
        // semantics the map was never authored for.
        var world = context.getWorld();
        DimensionType base = world.getDimension();
        DimensionType foreign = new DimensionType(
                base.fixedTime(), base.hasSkyLight(), base.hasCeiling(), base.ultrawarm(), base.natural(),
                base.coordinateScale(), base.bedWorks(), base.respawnAnchorWorks(),
                base.minY(), base.height() + 16, base.logicalHeight() + 16,
                base.infiniburn(), net.minecraft.util.Identifier.of("minecraft", "the_end"), base.ambientLight(),
                base.monsterSettings());
        DimensionOptions foreignOptions = new DimensionOptions(
                net.minecraft.registry.entry.RegistryEntry.of(foreign),
                world.getChunkManager().getChunkGenerator());
        NbtCompound encoded = SlimeSourceWorldIO.encodeDimensionOptions(world.getRegistryManager(), foreignOptions);
        SlimeSourceWorldIO.Resolution resolution = SlimeSourceWorldIO.decodeDimensionOptions(
                world.getRegistryManager(), encoded);
        context.assertTrue(resolution.status() == SlimeSourceWorldIO.Status.BROKEN,
                "an unmatched inline type must surface as broken, got: " + resolution.status());
        context.assertTrue(resolution.detail() != null && resolution.detail().contains("matches no dimension type"),
                "the detail must say exactly why, got: " + resolution.detail());
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "import_diagnostics", tickLimit = 400)
    public void danglingDimensionTypeNamesTheExactDependencyOnLiveRegistries(TestContext context) {
        var world = context.getWorld();
        NbtCompound metadata = new NbtCompound();
        NbtCompound options = new NbtCompound();
        options.putString("type", "wathe:fake_end");
        NbtCompound noise = new NbtCompound();
        noise.putString("type", "minecraft:noise");
        options.put("generator", noise);
        metadata.put("DimensionOptions", options);
        SlimeSourceWorldIO.Resolution resolution = SlimeSourceWorldIO.resolveDimensionOptions(
                world.getRegistryManager(), Identifier.of("wathe", "kongjianzhan"), metadata, null);
        context.assertTrue(resolution.status() == SlimeSourceWorldIO.Status.BROKEN,
                "a dangling dimension-type reference is broken, never silently absent");
        context.assertTrue(resolution.detail() != null && resolution.detail().contains("wathe:fake_end"),
                "the detail must name the exact missing dependency, got: " + resolution.detail());
        context.complete();
    }

    // ---------------------------------------------------------------------------------------------
    // Block-state and block-entity scan verdicts. These need the live block registry — plain JVM
    // unit tests physically cannot bootstrap it (vanilla registration needs Fabric access
    // transformers), so every registry-touching assertion of this suite lives here.
    // ---------------------------------------------------------------------------------------------

    private static NbtCompound paletteEntry(String name) {
        NbtCompound entry = new NbtCompound();
        entry.putString("Name", name);
        return entry;
    }

    private static NbtCompound blockStates(java.util.List<NbtCompound> palette, long[] data) {
        NbtCompound states = new NbtCompound();
        NbtList paletteList = new NbtList();
        for (NbtCompound entry : palette) {
            paletteList.add(entry);
        }
        states.put("palette", paletteList);
        if (data != null) {
            states.putLongArray("data", data);
        }
        return states;
    }

    private static NbtCompound section(int y, NbtCompound blockStates) {
        NbtCompound section = new NbtCompound();
        section.putByte("Y", (byte) y);
        if (blockStates != null) {
            section.put("block_states", blockStates);
        }
        return section;
    }

    private static NbtCompound blockEntity(String id, int x, int y, int z) {
        NbtCompound tag = new NbtCompound();
        tag.putString("id", id);
        tag.putInt("x", x);
        tag.putInt("y", y);
        tag.putInt("z", z);
        return tag;
    }

    private static NbtCompound chunk(java.util.List<NbtCompound> sections, java.util.List<NbtCompound> blockEntities) {
        NbtCompound chunk = new NbtCompound();
        NbtList sectionList = new NbtList();
        for (NbtCompound s : sections) {
            sectionList.add(s);
        }
        chunk.put("sections", sectionList);
        NbtList entities = new NbtList();
        for (NbtCompound be : blockEntities) {
            entities.add(be);
        }
        chunk.put("block_entities", entities);
        return chunk;
    }

    /** Per-run suffix: the GameTest save directory persists across runs, and fixtures must never collide. */
    private static final String RUN = Long.toUnsignedString(System.nanoTime(), 36);

    private static String fixtureId(String base) {
        return "wathe:" + base + "_" + RUN;
    }

    private static SlimeTemplateStore.Archive publishFixture(TestContext context, String mapId,
            NbtCompound chunkTag) throws Exception {
        Path staging = context.getWorld().getServer().getSavePath(WorldSavePath.ROOT)
                .resolve("sparkdlc/test-diag-fixtures");
        var store = new SlimeTemplateStore(staging);
        try (SlimeTemplateStore.Writer writer = store.beginNew(mapId)) {
            writer.put("region/0.0.nbt", SlimeNbt.encode(chunkTag));
            writer.publish();
        }
        return store.open(mapId);
    }

    private static NbtCompound issue(NbtCompound report, String kind, String id) {
        NbtList issues = report.getList("issues", NbtElement.COMPOUND_TYPE);
        for (int i = 0; i < issues.size(); i++) {
            NbtCompound issue = issues.getCompound(i);
            if (kind.equals(issue.getString("kind")) && id.equals(issue.getString("id"))) {
                return issue;
            }
        }
        return null;
    }

    private static java.util.List<NbtCompound> anomalies(NbtCompound report) {
        java.util.List<NbtCompound> out = new java.util.ArrayList<>();
        NbtList list = report.getList("anomalies", NbtElement.COMPOUND_TYPE);
        for (int i = 0; i < list.size(); i++) {
            out.add(list.getCompound(i));
        }
        return out;
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "import_diagnostics", tickLimit = 400)
    public void gameplaySupportIsReportedAlongsideRegistryIssues(TestContext context) throws Exception {
        var display = paletteEntry("starrailexpress:block_display_block");
        var quest = blockEntity("trainmurdermystery:minigame_quest", 0, 16, 0);
        quest.putString("MinigameId", "cooking");
        var fixture = chunk(java.util.List.of(
                section(0, blockStates(java.util.List.of(display), null)),
                section(1, blockStates(java.util.List.of(paletteEntry("starrailexpress:minigame_quest_block")), null)),
                section(2, blockStates(java.util.List.of(display.copy()), null)),
                section(3, blockStates(java.util.List.of(paletteEntry("missing_fixture:unregistered")), null))),
                java.util.List.of(quest));
        try (var archive = publishFixture(context, fixtureId("diaggameplay"), fixture)) {
            var report = SlimeImportDiagnostics.inspect(archive, context.getWorld().getRegistryManager());
            var support = report.getList("gameplaySupport", NbtElement.COMPOUND_TYPE);
            context.assertTrue(support.size() == 2
                    && support.getCompound(0).getString("feature").equals("display_rendering")
                    && support.getCompound(0).getString("state").equals("partial")
                    && support.getCompound(1).getString("feature").equals("minigame:cooking")
                    && support.getCompound(1).getString("state").equals("integrated"),
                    "gameplay facts must retain their order and report repeated blocks once: " + support);
            context.assertTrue(report.getBoolean("blocking")
                    && issue(report, SlimeImportDiagnostics.KIND_MISSING_BLOCK, "missing_fixture:unregistered") != null,
                    "gameplay support must not hide registry issues");
        }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "import_diagnostics", tickLimit = 400)
    public void dummyRecordsFollowVanillaPendingSemanticsOnLiveRegistries(TestContext context) throws Exception {
        // The deep-sea production record shape: DUMMY(-588,-65,323) outside every stored section.
        // Vanilla's pending semantics (javap-verified 1.21.1 WorldChunk.loadBlockEntity): a bare
        // DUMMY either materializes a fresh block entity or is dropped with one log line — never
        // an error, never a missing mod. The stored position is quoted exactly once as an anomaly
        // and the input bytes survive untouched.
        var world = context.getWorld();
        NbtCompound chunkTag = chunk(
                java.util.List.of(section(4, blockStates(java.util.List.of(paletteEntry("minecraft:stone")), null))),
                java.util.List.of(blockEntity("DUMMY", -588, -65, 323)));
        byte[] original;
        NbtCompound report;
        try (SlimeTemplateStore.Archive archive = publishFixture(context, fixtureId("diagdummyout"), chunkTag)) {
            original = archive.read("region/0.0.nbt");
            report = SlimeImportDiagnostics.inspect(archive, world.getRegistryManager());
        }
        context.assertTrue(issue(report, SlimeImportDiagnostics.KIND_MISSING_BLOCK_ENTITY, "minecraft:DUMMY") == null,
                "a bare DUMMY id is vanilla's own pending marker, never a missing mod registration");
        context.assertTrue(!report.getBoolean("blocking"),
                "a DUMMY record vanilla drops with one log line must never block the import");
        java.util.List<NbtCompound> found = anomalies(report);
        context.assertTrue(found.size() == 1, "the out-of-world DUMMY record must surface as exactly one anomaly");
        NbtList samples = found.get(0).getList("samples", NbtElement.STRING_TYPE);
        context.assertTrue(samples.size() > 0 && "-588,-65,323".equals(samples.getString(0)),
                "the anomaly must quote the stored position, got: " + samples);

        // The original record bytes survive untouched: inspection is strictly read-only.
        Path staging = world.getServer().getSavePath(WorldSavePath.ROOT).resolve("sparkdlc/test-diag-fixtures");
        var store = new SlimeTemplateStore(staging);
        try (SlimeTemplateStore.Archive again = store.open(fixtureId("diagdummyout"))) {
            context.assertTrue(java.util.Arrays.equals(original, again.read("region/0.0.nbt")),
                    "inspection is read-only: the original record bytes survive untouched");
        }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "import_diagnostics", tickLimit = 400)
    public void inWorldDummyOnARealBlockEntityBlockIsAnAnomalyNeverBlocking(TestContext context) throws Exception {
        // A bare DUMMY record sitting on a real block-entity block: vanilla materializes a fresh
        // block entity and discards the payload — the map stays importable, the anomaly honest.
        var world = context.getWorld();
        NbtCompound chunkTag = chunk(
                java.util.List.of(section(4, blockStates(java.util.List.of(paletteEntry("minecraft:chest")), null))),
                java.util.List.of(blockEntity("DUMMY", 3, 64, 5)));
        try (SlimeTemplateStore.Archive archive = publishFixture(context, fixtureId("diagdummyin"), chunkTag)) {
            NbtCompound report = SlimeImportDiagnostics.inspect(archive, world.getRegistryManager());
            context.assertTrue(issue(report, SlimeImportDiagnostics.KIND_MISSING_BLOCK_ENTITY, "minecraft:DUMMY") == null,
                    "vanilla never looks up DUMMY in the block entity registry");
            context.assertTrue(!report.getBoolean("blocking"),
                    "a DUMMY record on a block-entity block loads fine in vanilla; the map stays importable");
            context.assertTrue(anomalies(report).size() == 1,
                    "the record is still an anomaly worth surfacing: vanilla discards its stored data");
        }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "import_diagnostics", tickLimit = 400)
    public void unknownModdedAndNamespacedDummyIdsStayBlocking(TestContext context) throws Exception {
        // The relaxation can never generalize into ignoring unknown content: a genuinely unknown
        // modded id blocks, and the namespaced spelling "minecraft:DUMMY" never matches vanilla's
        // bare-string comparison — no fake minecraft:DUMMY is ever registered or assumed.
        var world = context.getWorld();
        NbtCompound chunkTag = chunk(
                java.util.List.of(section(4, blockStates(java.util.List.of(paletteEntry("minecraft:stone")), null))),
                java.util.List.of(blockEntity("somemod:mystery_machine", 1, 64, 1),
                        blockEntity("minecraft:DUMMY", 2, 64, 2),
                        blockEntity("DUMMY", -588, -65, 323)));
        try (SlimeTemplateStore.Archive archive = publishFixture(context, fixtureId("diagdummymix"), chunkTag)) {
            NbtCompound report = SlimeImportDiagnostics.inspect(archive, world.getRegistryManager());
            context.assertTrue(issue(report, SlimeImportDiagnostics.KIND_MISSING_BLOCK_ENTITY, "somemod:mystery_machine") != null,
                    "unknown modded block entities still report as blocking missing content");
            context.assertTrue(issue(report, SlimeImportDiagnostics.KIND_MISSING_BLOCK_ENTITY, "minecraft:DUMMY") != null,
                    "the namespaced spelling never matches vanilla's bare-string DUMMY check");
            context.assertTrue(report.getBoolean("blocking"), "the genuine missing content keeps the import blocked");
            // Exactly one anomaly: the single bare DUMMY record. The namespaced one is an issue.
            context.assertTrue(anomalies(report).size() == 1,
                    "only the bare DUMMY record classifies as a pending anomaly");
        }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "import_diagnostics", tickLimit = 400)
    public void singlePaletteSectionsSkipTheCellWalkWithExactCounts(TestContext context) throws Exception {
        // The performance contract, observable: sections whose palette alone decides every cell
        // never pay the 4096-step walk, the identical palette entry resolves once across the scan,
        // and the count of a missing block covering the whole section is still exactly 4096.
        var world = context.getWorld();
        NbtCompound uniform = blockStates(java.util.List.of(paletteEntry("minecraft:stone")), null);
        NbtCompound missing = blockStates(java.util.List.of(paletteEntry("somemod:gone")), null);
        NbtCompound chunkTag = chunk(
                java.util.List.of(section(0, uniform), section(1, uniform), section(2, uniform), section(3, missing)),
                java.util.List.of());
        try (SlimeTemplateStore.Archive archive = publishFixture(context, fixtureId("diagwalk"), chunkTag)) {
            NbtCompound report = SlimeImportDiagnostics.inspect(archive, world.getRegistryManager());
            NbtCompound stats = report.getCompound("scanStats");
            context.assertTrue(stats.getInt("sectionsScanned") == 4, "all four sections are scanned");
            context.assertTrue(stats.getInt("singlePaletteSections") == 4,
                    "all four sections are single-palette without data");
            context.assertTrue(stats.getLong("cellsDecoded") == 0L,
                    "not one cell was walked: the palette alone answered every count");
            context.assertTrue(stats.getInt("paletteResolutions") == 2,
                    "the identical stone entry resolves once; the missing entry once more");
            context.assertTrue(stats.getInt("paletteCacheHits") >= 2,
                    "repeated sections reuse the cached resolution");
            NbtCompound missingIssue = issue(report, SlimeImportDiagnostics.KIND_MISSING_BLOCK, "somemod:gone");
            context.assertTrue(missingIssue != null && missingIssue.getLong("count") == 4096L,
                    "a single palette without data covers every cell of the section");
        }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "import_diagnostics", tickLimit = 400)
    public void packedSectionsPayTheCellWalkAndCorruptDataInvalidatesTheSection(TestContext context) throws Exception {
        // Multi-entry palettes cannot shortcut: the walk stays and per-index counts stay exact —
        // and a structurally wrong packed array (255 longs where 256 are required at 4 bits per
        // cell) invalidates the whole section exactly as vanilla's strict length check does.
        var world = context.getWorld();
        long[] allOnes = new long[256];
        java.util.Arrays.fill(allOnes, 0x1111111111111111L);
        NbtCompound validPacked = blockStates(
                java.util.List.of(paletteEntry("minecraft:stone"), paletteEntry("somemod:gone")), allOnes);
        long[] truncated = new long[255];
        NbtChunkPair pair = new NbtChunkPair(validPacked, truncated);
        NbtCompound chunkTag = chunk(
                java.util.List.of(section(4, pair.valid), section(5, blockStates(
                        java.util.List.of(paletteEntry("minecraft:stone"), paletteEntry("minecraft:dirt")), pair.truncated))),
                java.util.List.of());
        try (SlimeTemplateStore.Archive archive = publishFixture(context, fixtureId("diagpacked"), chunkTag)) {
            NbtCompound report = SlimeImportDiagnostics.inspect(archive, world.getRegistryManager());
            NbtCompound stats = report.getCompound("scanStats");
            context.assertTrue(stats.getInt("singlePaletteSections") == 0, "packed sections never shortcut");
            context.assertTrue(stats.getLong("cellsDecoded") == 8192L,
                    "both packed sections are decoded cell by cell");
            NbtCompound missingIssue = issue(report, SlimeImportDiagnostics.KIND_MISSING_BLOCK, "somemod:gone");
            context.assertTrue(missingIssue != null && missingIssue.getLong("count") == 4096L,
                    "every cell of the valid packed section holds palette index 1");
            NbtCompound broken = issue(report, SlimeImportDiagnostics.KIND_INVALID_BLOCK_DATA, "region/0.0.nbt");
            context.assertTrue(broken != null && broken.getLong("count") == 4096L,
                    "a wrong-length data array invalidates the whole section");
        }
        context.complete();
    }

    /** Tiny struct so one fixture builds both packed sections without duplicating list plumbing. */
    private record NbtChunkPair(NbtCompound valid, long[] truncated) {
    }
}
