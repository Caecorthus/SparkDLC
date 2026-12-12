package dev.caecorthus.sparkdlc.round.mapreset;

import dev.caecorthus.sparkdlc.round.mapreset.slime.NativeSlimeWorld;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapRepair;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeNbt;
import dev.caecorthus.sparkdlc.round.mapreset.slime.storage.SlimeTemplateStore;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.SharedConstants;
import net.minecraft.block.Blocks;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtOps;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.entry.RegistryEntryList;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.state.property.Properties;
import net.minecraft.structure.StructureSet;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;
import net.minecraft.world.biome.BiomeKeys;
import net.minecraft.world.dimension.DimensionOptions;
import net.minecraft.world.dimension.DimensionTypes;
import net.minecraft.world.gen.chunk.FlatChunkGenerator;
import net.minecraft.world.gen.chunk.FlatChunkGeneratorConfig;

/**
 * Minimal public-boundary regression of the standalone placeholder repair:
 * <ul>
 *   <li>an unloadable palette entry (missing block / invalid property) is replaced by the loud
 *   placeholder exactly at its stored cells — packed non-asymmetric cell coordinates included —
 *   while valid states of the same id survive untouched and unledgered;
 *   <li>the original chunk record survives byte for byte under {@code repair/originals/} and
 *   the source archive is never modified; doomed block entities disappear from the operative
 *   copy with their positions ledgered, kept-or-casualty semantics applied honestly;
 *   <li>manually replacing one placeholder position inside the effective archive lowers the
 *   summarize count and an all-resolved archive passes {@link SlimeMapRepair#requireResolved},
 *   with the ledger positions immutable throughout;
 *   <li>metadata identity moves to the repaired id while user configuration, private keys and
 *   provenance survive, and the repaired copy boots natively with legal placeholder blocks.
 * </ul>
 * 独立占位修复的最小公共边界回归：未注册/非法属性方块精确落紫色 marker、packed 非对称坐标、
 * 原始 chunk 逐字节保留、BE 移除与保留语义、手工替换驱动 summarize/requireResolved、
 * 元数据身份与私有 NBT 保留、修复副本可原生加载。
 */
public final class SlimeMapRepairGameTest implements FabricGameTest {

    private static final String RUN = Long.toUnsignedString(System.nanoTime(), 36);
    private static final String SOURCE_LEAF = "repsrc_" + RUN;
    private static final String REPAIRED_LEAF = "repout_" + RUN;
    private static final int SECTION_CELLS = 4096;

    /** The world-space fixture layout inside the test's own chunk, section-aligned at y&15=0.
     *  {@code missingBlocks} carries three positions in cell-scan order so the sparse-sample
     *  indexing contract (sampleIndexes keeping original ledger indexes) is testable. */
    /** The world-space fixture layout inside one far-away chunk, section-aligned at y&15=0.
     *  {@code missingBlocks} carries three positions in cell-scan order so the sparse-sample
     *  indexing contract (sampleIndexes keeping original ledger indexes) is testable;
     *  {@code keptChest} is a legal block entity the repair must preserve untouched. */
    private record Fixture(int chunkX, int chunkZ, String entry,
            List<BlockPos> missingBlocks, BlockPos invalidProperty, BlockPos validSameId,
            BlockPos validChest, BlockPos chestOnStone, BlockPos validStone, BlockPos keptChest,
            NbtCompound chunk, byte[] chunkBytes) {
    }

    /**
     * Serializes a real chunk far east of the test structure — the GameTest framework's own
     * structure blocks, beacons and command blocks must never enter the fixture, because every
     * legal block entity is exactly what the repair has to keep. Corrupts exactly the fixture
     * cells afterwards: one missing-block entry at three cells, one invalid-property oak_log
     * entry, plus the doomed/kept block entity scenarios and scheduled ticks both inside and
     * outside the damage.
     */
    private static Fixture buildFixture(TestContext context, int chunkEastOffset) throws Exception {
        ServerWorld world = context.getWorld();
        BlockPos base = context.getAbsolutePos(BlockPos.ORIGIN);
        int chunkX = (base.getX() >> 4) + chunkEastOffset;
        int chunkZ = base.getZ() >> 4;
        int x0 = chunkX * 16;
        int z0 = chunkZ * 16;
        int sectionY = base.getY() >> 4;
        int y = sectionY * 16; // local y 0 keeps the cell math readable

        // Three missing-block cells in scan order (cells 0, 34, 41), so one mid-list manual
        // replacement leaves a sparse pending set whose samples must keep their original indexes.
        List<BlockPos> missingBlocks = List.of(
                new BlockPos(x0, y, z0),                                 // cell 0
                new BlockPos(x0 + 8, y, z0 + 2),                         // cell 34
                new BlockPos(x0 + 9, y, z0 + 2));                        // cell 41
        BlockPos missingBlock = missingBlocks.get(0);
        BlockPos validChest = new BlockPos(x0 + 1, y, z0 + 1);
        BlockPos validSameId = new BlockPos(x0 + 2, y, z0 + 1);
        BlockPos chestOnStone = new BlockPos(x0 + 4, y, z0 + 1);
        BlockPos invalidProperty = new BlockPos(x0 + 5, y, z0 + 1);      // cell 21
        BlockPos validStone = new BlockPos(x0 + 6, y, z0 + 1);
        BlockPos keptChest = new BlockPos(x0 + 12, y, z0 + 4);

        world.setBlockState(validChest, Blocks.CHEST.getDefaultState(), 2);
        world.setBlockState(validSameId, Blocks.OAK_LOG.getDefaultState()
                .with(Properties.AXIS, Direction.Axis.X), 2);
        world.setBlockState(chestOnStone, Blocks.STONE.getDefaultState(), 2);
        world.setBlockState(validStone, Blocks.STONE.getDefaultState(), 2);
        world.setBlockState(keptChest, Blocks.CHEST.getDefaultState(), 2);

        NbtCompound chunk = net.minecraft.world.ChunkSerializer.serialize(world,
                world.getWorldChunk(missingBlock));
        chunk.putString("private_sentinel", "keep-me-私有字段");

        // Corrupt exactly two cells through the real packed layout: a missing block at cell 0
        // and an invalid-property state of an otherwise valid id at cell 21.
        NbtCompound section = sectionOf(chunk, sectionY);
        context.assertTrue(section != null, "the fixture chunk never serialized section " + sectionY);
        NbtCompound blockStates = section.getCompound("block_states");
        NbtList palette = blockStates.getList("palette", NbtElement.COMPOUND_TYPE);
        int[] indices = decodeIndices(blockStates, palette.size());
        NbtCompound missingEntry = new NbtCompound();
        missingEntry.putString("Name", "somemod:missing_block");
        int missingIndex = palette.size();
        palette.add(missingEntry);
        NbtCompound badLog = new NbtCompound();
        badLog.putString("Name", "minecraft:oak_log");
        NbtCompound badProperties = new NbtCompound();
        badProperties.putString("axis", "diagonal");
        badLog.put("Properties", badProperties);
        int badLogIndex = palette.size();
        palette.add(badLog);
        for (BlockPos missingPos : missingBlocks) {
            indices[cellOf(missingPos)] = missingIndex;
        }
        indices[cellOf(invalidProperty)] = badLogIndex;
        repack(blockStates, palette, indices);

        // Block entities: the two real chest ones exist already — the casualty at the freezer
        // position and the kept witness far from all damage. A missing type overlaps the first
        // chest (kept-BE casualty semantics), an invalid chest sits on plain stone, and an evil
        // type sits on the missing block position (broken-block silent coverage). The fixture
        // may contain exactly these two legal chest entities and nothing else.
        NbtList blockEntities = chunk.getList("block_entities", NbtElement.COMPOUND_TYPE);
        context.assertTrue(blockEntities.size() == 2,
                "the far-away fixture chunk is polluted by foreign block entities: " + blockEntities);
        blockEntities.add(blockEntity("somemod:freezer", validChest, "freezer-private-nbt"));
        blockEntities.add(blockEntity("minecraft:chest", chestOnStone, "chest-on-stone-contents"));
        blockEntities.add(blockEntity("somemod:evil_be", missingBlock, "evil-be-data"));
        chunk.put("block_entities", blockEntities);

        // Scheduled ticks: one aimed at the missing-block position must die with the repair,
        // one aimed at the valid stone must survive; same for the fluid channel.
        NbtList blockTicks = new NbtList();
        blockTicks.add(tick("somemod:missing_block", missingBlock));
        blockTicks.add(tick("minecraft:stone", validStone));
        chunk.put("block_ticks", blockTicks);
        NbtList fluidTicks = new NbtList();
        fluidTicks.add(tick("minecraft:water", missingBlock));
        chunk.put("fluid_ticks", fluidTicks);

        String entry = "region/" + chunkX + "." + chunkZ + ".nbt";
        byte[] bytes = SlimeNbt.encode(chunk);
        return new Fixture(chunkX, chunkZ, entry, missingBlocks, invalidProperty, validSameId,
                validChest, chestOnStone, validStone, keptChest, chunk, bytes);
    }

    private static NbtCompound blockEntity(String id, BlockPos pos, String privateData) {
        NbtCompound tag = new NbtCompound();
        tag.putString("id", id);
        tag.putInt("x", pos.getX());
        tag.putInt("y", pos.getY());
        tag.putInt("z", pos.getZ());
        tag.putString("privateData", privateData);
        return tag;
    }

    private static NbtCompound tick(String id, BlockPos pos) {
        NbtCompound tag = new NbtCompound();
        tag.putString("i", id);
        tag.putInt("x", pos.getX());
        tag.putInt("y", pos.getY());
        tag.putInt("z", pos.getZ());
        tag.putInt("t", 1);
        tag.putInt("p", 0);
        return tag;
    }

    /** Minimal valid template metadata: flat generator, configured definition, private keys. */
    private static NbtCompound metadata(MinecraftServer server, String mapId) {
        NbtCompound metadata = new NbtCompound();
        metadata.putString("MapId", mapId);
        metadata.putInt("DataVersion", SharedConstants.getGameVersion().getSaveVersion().getId());
        metadata.putLong("Seed", server.getSaveProperties().getGeneratorOptions().getSeed());
        var biome = server.getRegistryManager().get(RegistryKeys.BIOME).getEntry(BiomeKeys.PLAINS).orElseThrow();
        var flat = new FlatChunkGeneratorConfig(Optional.of(RegistryEntryList.<StructureSet>of()), biome, List.of());
        flat.getLayers().clear();
        flat.updateLayerBlocks();
        var type = server.getRegistryManager().get(RegistryKeys.DIMENSION_TYPE).getEntry(DimensionTypes.OVERWORLD).orElseThrow();
        DimensionOptions options = new DimensionOptions(type, new FlatChunkGenerator(flat));
        metadata.put("DimensionOptions", DimensionOptions.CODEC.encodeStart(
                server.getRegistryManager().getOps(NbtOps.INSTANCE), options).getOrThrow());
        metadata.put("Properties", new NbtCompound());
        NbtCompound variables = new NbtCompound();
        variables.putDouble("spawnPosX", 8.5);
        variables.putDouble("spawnPosY", 4.0);
        variables.putDouble("spawnPosZ", 8.5);
        variables.putDouble("spectatorSpawnPosX", 8.5);
        variables.putDouble("spectatorSpawnPosY", 8.0);
        variables.putDouble("spectatorSpawnPosZ", 8.5);
        variables.putString("privateVar", "var-私有");
        for (String axis : List.of("X", "Y", "Z")) {
            variables.putDouble("playAreaMin" + axis, 0);
            variables.putDouble("playAreaMax" + axis, 16);
        }
        metadata.put("MapVariables", variables);
        NbtCompound definition = new NbtCompound();
        definition.putString("MapId", mapId);
        definition.putString("DimensionId", mapId);
        definition.putString("DisplayName", "测试修复图");
        definition.putString("Description", "repair fixture");
        definition.putInt("MinPlayers", 2);
        definition.putInt("MaxPlayers", 8);
        metadata.put("MapDefinition", definition);
        metadata.putString("PrivateTopLevel", "top-私有");
        NbtCompound provenance = new NbtCompound();
        provenance.putString("profile", "legacy_tmm_wathe_v1");
        provenance.putString("sourceRevision", "provenance-probe");
        metadata.put("LegacyCompatibility", provenance);
        return metadata;
    }

    /** Publishes the broken source archive into a fresh scratch store. */
    private static SlimeTemplateStore writeSource(MinecraftServer server, Fixture fixture,
            String sourceId) throws Exception {
        SlimeTemplateStore store = new SlimeTemplateStore(Files.createTempDirectory("sparkdlc-repair-src-"));
        NbtCompound entities = new NbtCompound();
        entities.putIntArray("Position", new int[]{fixture.chunkX(), fixture.chunkZ()});
        NbtCompound zombie = new NbtCompound();
        zombie.putString("id", "minecraft:zombie");
        NbtList list = new NbtList();
        list.add(zombie);
        entities.put("Entities", list);
        try (SlimeTemplateStore.Writer writer = store.beginNew(sourceId)) {
            writer.put("metadata.nbt", SlimeNbt.encode(metadata(server, sourceId)));
            writer.put(fixture.entry(), fixture.chunkBytes());
            writer.put("entities/" + fixture.chunkX() + "." + fixture.chunkZ() + ".nbt",
                    SlimeNbt.encode(entities));
            writer.publish();
        }
        return store;
    }

    @GameTest(templateName = EMPTY_STRUCTURE, tickLimit = 1000)
    public void repairProducesBootablePlaceholderCopyWithFullLedger(TestContext context) throws Exception {
        MinecraftServer server = context.getWorld().getServer();
        Fixture fixture = buildFixture(context, 128);
        String sourceId = "wathe:" + SOURCE_LEAF;
        String repairedId = "wathe:" + REPAIRED_LEAF;
        SlimeTemplateStore sourceStore = writeSource(server, fixture, sourceId);
        byte[] sourceFileBefore = Files.readAllBytes(sourceStore.templatePath(sourceId));
        byte[] originalEntitiesBytes;
        try (SlimeTemplateStore.Archive source = sourceStore.open(sourceId)) {
            originalEntitiesBytes = source.read("entities/" + fixture.chunkX() + "." + fixture.chunkZ() + ".nbt");
        }
        SlimeTemplateStore targetStore = new SlimeTemplateStore(Files.createTempDirectory("sparkdlc-repair-out-"));

        context.waitAndRun(1, () -> {
            try {
                SlimeMapRepair.Result result;
                try (SlimeTemplateStore.Archive source = sourceStore.open(sourceId)) {
                    result = SlimeMapRepair.create(source, targetStore, repairedId,
                            server.getRegistryManager());
                }
                verifyRepairResult(context, fixture, sourceStore, sourceFileBefore,
                        originalEntitiesBytes, targetStore, sourceId, repairedId, result);
                verifyBootableCopy(context, server, targetStore, repairedId, fixture);
            } catch (Exception failure) {
                throw new net.minecraft.test.GameTestException("repair verification crashed: " + failure);
            }
            context.complete();
        });
    }

    private void verifyRepairResult(TestContext context, Fixture fixture, SlimeTemplateStore sourceStore,
            byte[] sourceFileBefore, byte[] originalEntitiesBytes, SlimeTemplateStore targetStore,
            String sourceId, String repairedId, SlimeMapRepair.Result result) throws Exception {
        // The source is read-only: bytes, entries and the live file are all untouched.
        context.assertTrue(Arrays.equals(sourceFileBefore,
                        Files.readAllBytes(sourceStore.templatePath(sourceId))),
                "the repair modified the source template file");
        try (SlimeTemplateStore.Archive source = sourceStore.open(sourceId)) {
            context.assertTrue(!source.has(SlimeMapRepair.LEDGER_ENTRY),
                    "the source archive gained repair entries");
        }

        NbtCompound report = result.report();
        context.assertTrue(report.getBoolean("repair"), "the report never declared itself");
        context.assertTrue(report.getLong("positions") == 6,
                "expected exactly 6 ledgered positions, got " + report.getLong("positions"));
        context.assertTrue(!report.getCompound("diagnostics").getBoolean("blocking"),
                "the repaired copy is still diagnostically blocking: "
                        + report.getCompound("diagnostics"));

        try (SlimeTemplateStore.Archive repaired = targetStore.open(repairedId)) {
            context.assertTrue(repairedId.equals(repaired.mapId()),
                    "the container identity did not move to the repaired id");
            // Byte fidelity: the original chunk record survives verbatim, untouched entries too.
            context.assertTrue(repaired.has("repair/originals/" + fixture.entry()),
                    "the original chunk backup is missing");
            context.assertTrue(Arrays.equals(fixture.chunkBytes(),
                            repaired.read("repair/originals/" + fixture.entry())),
                    "the original chunk backup is not byte-identical");
            context.assertTrue(Arrays.equals(originalEntitiesBytes,
                            repaired.read("entities/" + fixture.chunkX() + "." + fixture.chunkZ() + ".nbt")),
                    "an untouched entities entry was re-encoded");

            NbtCompound ledger = SlimeMapRepair.ledger(repaired);
            context.assertTrue("sparkdlc:map_repair".equals(ledger.getString("Format"))
                            && ledger.getInt("Version") == 1
                            && SlimeMapRepair.PLACEHOLDER_ID.equals(ledger.getString("placeholder"))
                            && sourceId.equals(ledger.getString("sourceMap")),
                    "the ledger header is wrong: " + ledger);
            NbtList groups = ledger.getList("groups", NbtElement.COMPOUND_TYPE);
            context.assertTrue(groups.size() == 4, "expected exactly 4 ledger groups, got " + groups.size());
            int missingIndex = groupIndex(groups, "block|somemod:missing_block");
            context.assertTrue(missingIndex >= 0, "the missing-block ledger group is missing");
            long[] missingPositions = SlimeMapRepair.positions(ledger, missingIndex);
            context.assertTrue(missingPositions.length == 3,
                    "the missing-block group must hold all three positions: "
                            + java.util.Arrays.toString(missingPositions));
            for (int i = 0; i < 3; i++) {
                BlockPos expectedPos = fixture.missingBlocks().get(i);
                context.assertTrue(missingPositions[i] == BlockPos.asLong(
                                expectedPos.getX(), expectedPos.getY(), expectedPos.getZ()),
                        "the missing-block group position " + i + " broke the stable scan order");
            }
            assertGroup(context, ledger, groups, "block|minecraft:oak_log", fixture.invalidProperty());
            assertGroup(context, ledger, groups, "block_entity|somemod:freezer", fixture.validChest());
            assertGroup(context, ledger, groups, "block_entity|minecraft:chest", fixture.chestOnStone());

            // The positions API is an independent copy and rejects out-of-range indexes.
            int oakIndex = groupIndex(groups, "block|minecraft:oak_log");
            long[] positions = SlimeMapRepair.positions(ledger, oakIndex);
            context.assertTrue(positions.length == 1
                            && positions[0] == BlockPos.asLong(fixture.invalidProperty().getX(),
                            fixture.invalidProperty().getY(), fixture.invalidProperty().getZ()),
                    "the positions API returned the wrong array");
            positions[0] = 0L;
            context.assertTrue(SlimeMapRepair.positions(ledger, oakIndex)[0] != 0L,
                    "the positions API leaked the ledger's internal array");
            boolean outOfRange = false;
            try {
                SlimeMapRepair.positions(ledger, 99);
            } catch (IndexOutOfBoundsException expected) {
                outOfRange = true;
            }
            context.assertTrue(outOfRange, "the positions API accepted an out-of-range group");

            // The operative chunk: exact marker placement, valid neighbours untouched.
            NbtCompound operative = SlimeNbt.decode(repaired.read(fixture.entry()));
            for (BlockPos missing : fixture.missingBlocks()) {
                assertState(context, operative, missing, SlimeMapRepair.PLACEHOLDER_ID);
            }
            assertState(context, operative, fixture.invalidProperty(), SlimeMapRepair.PLACEHOLDER_ID);
            assertState(context, operative, fixture.validChest(), SlimeMapRepair.PLACEHOLDER_ID);
            assertState(context, operative, fixture.chestOnStone(), SlimeMapRepair.PLACEHOLDER_ID);
            assertState(context, operative, fixture.validSameId(), "minecraft:oak_log");
            assertStateProperty(context, operative, fixture.validSameId(), "axis", "x");
            assertState(context, operative, fixture.validStone(), "minecraft:stone");
            assertPaletteClean(context, operative);
            // Packed non-asymmetric coordinates: cell 21 is (x=5, z=1, y=0) local, not any
            // other permutation — the assertions above already pin the exact positions.

            // Block entities: the four doomed positions lost theirs exactly — the freezer on
            // the casualty chest, the invalid chest on stone, the evil one on the missing block
            // and the real chest BE at the casualty position — while the legal untouched chest
            // survives verbatim. Nothing is swept away wholesale.
            NbtList survivingEntities = operative.getList("block_entities", NbtElement.COMPOUND_TYPE);
            for (int i = 0; i < survivingEntities.size(); i++) {
                NbtCompound survivor = survivingEntities.getCompound(i);
                long survivorPacked = BlockPos.asLong(survivor.getInt("x"), survivor.getInt("y"), survivor.getInt("z"));
                for (BlockPos doomed : List.of(fixture.validChest(), fixture.chestOnStone(), fixture.missingBlocks().get(0))) {
                    context.assertTrue(survivorPacked != BlockPos.asLong(doomed.getX(), doomed.getY(), doomed.getZ()),
                            "a doomed block entity survived at " + doomed.toShortString() + ": " + survivor);
                }
            }
            context.assertTrue(survivingEntities.size() == 1,
                    "exactly the one legal untouched block entity may survive: " + survivingEntities);
            NbtCompound kept = survivingEntities.getCompound(0);
            context.assertTrue("minecraft:chest".equals(kept.getString("id"))
                            && kept.getInt("x") == fixture.keptChest().getX()
                            && kept.getInt("y") == fixture.keptChest().getY()
                            && kept.getInt("z") == fixture.keptChest().getZ(),
                    "the surviving legal block entity is not the untouched chest: " + kept);
            // Ticks at marker positions die, the valid stone tick survives.
            NbtList blockTicks = operative.getList("block_ticks", NbtElement.COMPOUND_TYPE);
            context.assertTrue(blockTicks.size() == 1
                            && blockTicks.getCompound(0).getInt("x") == fixture.validStone().getX(),
                    "scheduled ticks were not filtered by placeholder position: " + blockTicks);
            context.assertTrue(operative.getList("fluid_ticks", NbtElement.COMPOUND_TYPE).isEmpty(),
                    "fluid ticks at placeholder positions survived");
            // Light and heightmaps reset for the native recomputation; private keys survive.
            context.assertTrue(!operative.contains("Heightmaps") && !operative.contains("isLightOn"),
                    "stale heightmaps/lighting survived the repair");
            NbtList sections = operative.getList("sections", NbtElement.COMPOUND_TYPE);
            for (int i = 0; i < sections.size(); i++) {
                context.assertTrue(!sections.getCompound(i).contains("block_light")
                                && !sections.getCompound(i).contains("sky_light"),
                        "stale section light arrays survived the repair");
            }
            context.assertTrue("keep-me-私有字段".equals(operative.getString("private_sentinel")),
                    "private chunk keys were dropped");

            // Metadata: identity moves, display name flagged, user content preserved verbatim.
            NbtCompound metadata = SlimeNbt.decode(repaired.read("metadata.nbt"));
            context.assertTrue(repairedId.equals(metadata.getString("MapId")),
                    "the metadata identity did not move");
            NbtCompound definition = metadata.getCompound("MapDefinition");
            context.assertTrue(repairedId.equals(definition.getString("MapId"))
                            && repairedId.equals(definition.getString("DimensionId"))
                            && "测试修复图[修复]".equals(definition.getString("DisplayName")),
                    "the map definition identity/display rewrite is wrong: " + definition);
            context.assertTrue("var-私有".equals(metadata.getCompound("MapVariables").getString("privateVar")),
                    "user configuration inside MapVariables was rewritten");
            context.assertTrue("top-私有".equals(metadata.getString("PrivateTopLevel")),
                    "private top-level metadata keys were dropped");
            context.assertTrue("provenance-probe".equals(metadata.getCompound("LegacyCompatibility")
                            .getString("sourceRevision")),
                    "the legacy provenance was dropped");
            NbtCompound repair = metadata.getCompound("Repair");
            context.assertTrue(sourceId.equals(repair.getString("sourceMap"))
                            && repair.getLong("Pending") == 6
                            && SlimeMapRepair.LEDGER_ENTRY.equals(repair.getString("ledgerEntry"))
                            && SlimeMapRepair.PLACEHOLDER_ID.equals(repair.getString("placeholder")),
                    "the Repair audit compound is wrong: " + repair);
        }
    }

    /** The repaired copy boots as a native editor world with legal placeholder blocks. */
    private void verifyBootableCopy(TestContext context, MinecraftServer server,
            SlimeTemplateStore targetStore, String repairedId, Fixture fixture) throws Exception {
        NativeSlimeWorld copy = null;
        try {
            copy = NativeSlimeWorld.createEditor(server,
                    RegistryKey.of(RegistryKeys.WORLD, Identifier.of(repairedId)),
                    targetStore.open(repairedId));
            ServerWorld world = copy.world();
            world.getChunk(fixture.chunkX(), fixture.chunkZ());
            for (BlockPos missing : fixture.missingBlocks()) {
                context.assertTrue(world.getBlockState(missing).isOf(Blocks.MAGENTA_STAINED_GLASS),
                        "the native load lost the placeholder at " + missing.toShortString() + ": "
                                + world.getBlockState(missing));
            }
            context.assertTrue(world.getBlockState(fixture.invalidProperty()).isOf(Blocks.MAGENTA_STAINED_GLASS),
                    "the native load lost the placeholder at the invalid property");
            context.assertTrue(world.getBlockState(fixture.validStone()).isOf(Blocks.STONE),
                    "the native load corrupted a valid neighbour");
            context.assertTrue(world.getBlockState(fixture.validSameId()).isOf(Blocks.OAK_LOG)
                            && world.getBlockState(fixture.validSameId()).get(Properties.AXIS) == Direction.Axis.X,
                    "the native load corrupted the valid same-id state");
            context.assertTrue(world.getBlockEntity(fixture.keptChest())
                            instanceof net.minecraft.block.entity.ChestBlockEntity,
                    "the legal untouched chest lost its block entity in the native load");
        } finally {
            if (copy != null) {
                copy.close();
            }
        }
    }

    @GameTest(templateName = EMPTY_STRUCTURE, tickLimit = 1000)
    public void manualResolutionDrivesSummarizeAndRequireResolved(TestContext context) throws Exception {
        MinecraftServer server = context.getWorld().getServer();
        Fixture fixture = buildFixture(context, 192);
        String sourceId = "wathe:" + SOURCE_LEAF + "m";
        String repairedId = "wathe:" + REPAIRED_LEAF + "m";
        SlimeTemplateStore sourceStore = writeSource(server, fixture, sourceId);
        SlimeTemplateStore targetStore = new SlimeTemplateStore(Files.createTempDirectory("sparkdlc-repair-outm-"));

        context.waitAndRun(1, () -> {
            try {
                try (SlimeTemplateStore.Archive source = sourceStore.open(sourceId)) {
                    SlimeMapRepair.create(source, targetStore, repairedId, server.getRegistryManager());
                }
                // Initially everything is pending; the gate must fail with concrete blockers.
                try (SlimeTemplateStore.Archive repaired = targetStore.open(repairedId)) {
                    NbtCompound summary = SlimeMapRepair.summarize(repaired, server.getRegistryManager());
                    context.assertTrue(summary.getBoolean("repair"), "the summary never declared the repair");
                    context.assertTrue(summary.getLong("total") == 6 && summary.getLong("remaining") == 6,
                            "initial pending count is wrong: " + summary);
                    NbtList groups = summary.getList("groups", NbtElement.COMPOUND_TYPE);
                    int missingIdx = groupIndex(groups, "block|somemod:missing_block");
                    NbtCompound missingGroup = groups.getCompound(missingIdx);
                    context.assertTrue(missingGroup.getLong("remaining") == 3
                                    && missingGroup.getInt("firstIndex") == 0,
                            "the initial missing-block group state is wrong: " + missingGroup);
                    // A dense pending set samples positions 0,1,2 with their original indexes.
                    context.assertTrue(java.util.Arrays.equals(new int[]{0, 1, 2},
                                    missingGroup.getIntArray("sampleIndexes")),
                            "the dense sample indexes must mirror the scan order: " + missingGroup);
                    NbtList samples = missingGroup.getList("samples", NbtElement.STRING_TYPE);
                    context.assertTrue(samples.size() == 3
                                    && samples.getString(0).equals(fixture.missingBlocks().get(0).getX() + ","
                                    + fixture.missingBlocks().get(0).getY() + "," + fixture.missingBlocks().get(0).getZ()),
                            "the first sample never named the first ledger position: " + samples);
                    for (String key : List.of("block|minecraft:oak_log", "block_entity|somemod:freezer",
                            "block_entity|minecraft:chest")) {
                        int index = groupIndex(groups, key);
                        NbtCompound group = groups.getCompound(index);
                        context.assertTrue(group.getLong("remaining") == 1 && group.getInt("firstIndex") == 0
                                        && java.util.Arrays.equals(new int[]{0}, group.getIntArray("sampleIndexes")),
                                "the initial single-position group state is wrong: " + group);
                    }
                    boolean refused = false;
                    try {
                        SlimeMapRepair.requireResolved(repaired, server.getRegistryManager());
                    } catch (java.io.IOException expected) {
                        refused = true;
                        context.assertTrue(expected.getMessage().contains("pending"),
                                "the refusal never named the pending positions: " + expected.getMessage());
                    }
                    context.assertTrue(refused, "requireResolved passed with pending placeholders");
                }

                // A manual mid-list replacement inside the effective archive: the second
                // missing-block position becomes plain stone, exactly what the editor write path
                // produces. The remaining samples at positions 0 and 2 form the sparse set.
                rewriteEffective(context, targetStore, repairedId, fixture,
                        fixture.missingBlocks().get(1), "minecraft:stone");
                try (SlimeTemplateStore.Archive edited = targetStore.open(repairedId)) {
                    NbtCompound summary = SlimeMapRepair.summarize(edited, server.getRegistryManager());
                    context.assertTrue(summary.getLong("remaining") == 5,
                            "one manual replacement must lower the count by exactly one: " + summary);
                    NbtList groups = summary.getList("groups", NbtElement.COMPOUND_TYPE);
                    int missing = groupIndex(groups, "block|somemod:missing_block");
                    NbtCompound missingGroup = groups.getCompound(missing);
                    context.assertTrue(missingGroup.getLong("remaining") == 2
                                    && missingGroup.getInt("firstIndex") == 0,
                            "the sparse missing-block group state is wrong: " + missingGroup);
                    // The sparse-sample contract: removing the middle position must not rebase
                    // the surviving samples — they keep their original ledger indexes 0 and 2.
                    context.assertTrue(java.util.Arrays.equals(new int[]{0, 2},
                                    missingGroup.getIntArray("sampleIndexes")),
                            "sparse samples lost their original ledger indexes: " + missingGroup);
                    NbtList samples = missingGroup.getList("samples", NbtElement.STRING_TYPE);
                    context.assertTrue(samples.size() == 2
                                    && samples.getString(1).equals(fixture.missingBlocks().get(2).getX() + ","
                                    + fixture.missingBlocks().get(2).getY() + "," + fixture.missingBlocks().get(2).getZ()),
                            "the sparse samples never kept the third position second: " + samples);
                    int freezer = groupIndex(groups, "block_entity|somemod:freezer");
                    context.assertTrue(groups.getCompound(freezer).getLong("remaining") == 1,
                            "the untouched freezer group lost its pending position");
                    boolean stillRefused = false;
                    try {
                        SlimeMapRepair.requireResolved(edited, server.getRegistryManager());
                    } catch (java.io.IOException expected) {
                        stillRefused = true;
                    }
                    context.assertTrue(stillRefused, "requireResolved passed with 5 positions pending");
                }

                // Replacing every remaining placeholder with air — the explicit "ignoring this"
                // decision — resolves the archive completely; the ledger positions never move.
                replaceAllPlaceholdersWithAir(context, targetStore, repairedId, fixture);
                try (SlimeTemplateStore.Archive edited = targetStore.open(repairedId)) {
                    NbtCompound summary = SlimeMapRepair.summarize(edited, server.getRegistryManager());
                    context.assertTrue(summary.getLong("remaining") == 0,
                            "air replacements must resolve everything: " + summary);
                    SlimeMapRepair.requireResolved(edited, server.getRegistryManager());
                    context.assertTrue(!summary.getCompound("diagnostics").getBoolean("blocking"),
                            "the fully resolved archive is still diagnostically blocking");
                    NbtList resolvedGroups = summary.getList("groups", NbtElement.COMPOUND_TYPE);
                    int freezerIdx = groupIndex(resolvedGroups, "block_entity|somemod:freezer");
                    NbtCompound freezerGroup = resolvedGroups.getCompound(freezerIdx);
                    context.assertTrue(freezerGroup.getLong("remaining") == 0
                                    && freezerGroup.getInt("firstIndex") == -1
                                    && freezerGroup.getIntArray("sampleIndexes").length == 0,
                            "a fully resolved group zeroes out completely: " + freezerGroup);
                    NbtCompound ledger = SlimeMapRepair.ledger(edited);
                    int oakIndex = groupIndex(ledger.getList("groups", NbtElement.COMPOUND_TYPE),
                            "block|minecraft:oak_log");
                    context.assertTrue(SlimeMapRepair.positions(ledger, oakIndex)[0]
                                    == BlockPos.asLong(fixture.invalidProperty().getX(),
                                    fixture.invalidProperty().getY(), fixture.invalidProperty().getZ()),
                            "manual resolution rewrote the immutable ledger positions");
                }
            } catch (Exception failure) {
                throw new net.minecraft.test.GameTestException("resolution verification crashed: " + failure);
            }
            context.complete();
        });
    }

    // =============================================================================================
    // Effective-archive editing, mirroring exactly what a manual editor save writes
    // =============================================================================================

    /** Rewrites one marker cell of the operative chunk to a legal block, as a new revision. */
    private static void rewriteEffective(TestContext context, SlimeTemplateStore store, String mapId,
            Fixture fixture, BlockPos position, String targetName) throws Exception {
        try (SlimeTemplateStore.Archive archive = store.open(mapId);
                SlimeTemplateStore.Writer writer = store.begin(mapId)) {
            for (String entry : sortedEntries(archive)) {
                byte[] bytes = archive.read(entry);
                if (entry.equals(fixture.entry())) {
                    NbtCompound chunk = SlimeNbt.decode(bytes);
                    writeCell(chunk, position, targetName);
                    bytes = SlimeNbt.encode(chunk);
                }
                writer.put(entry, bytes);
            }
            writer.publish();
        }
    }

    /** Replaces every placeholder cell of the operative chunk with air, as a new revision. */
    private static void replaceAllPlaceholdersWithAir(TestContext context, SlimeTemplateStore store,
            String mapId, Fixture fixture) throws Exception {
        try (SlimeTemplateStore.Archive archive = store.open(mapId);
                SlimeTemplateStore.Writer writer = store.begin(mapId)) {
            for (String entry : sortedEntries(archive)) {
                byte[] bytes = archive.read(entry);
                if (entry.equals(fixture.entry())) {
                    NbtCompound chunk = SlimeNbt.decode(bytes);
                    NbtList sections = chunk.getList("sections", NbtElement.COMPOUND_TYPE);
                    for (int s = 0; s < sections.size(); s++) {
                        NbtCompound blockStates = sections.getCompound(s).getCompound("block_states");
                        if (blockStates.isEmpty()) continue;
                        NbtList palette = blockStates.getList("palette", NbtElement.COMPOUND_TYPE);
                        int airIndex = paletteIndexOf(palette, "minecraft:air");
                        int[] indices = decodeIndices(blockStates, palette.size());
                        boolean changed = false;
                        for (int cell = 0; cell < SECTION_CELLS; cell++) {
                            int index = indices[cell];
                            if (index < 0 || index >= palette.size()) continue;
                            if (SlimeMapRepair.PLACEHOLDER_ID.equals(
                                    palette.getCompound(index).getString("Name"))) {
                                if (airIndex < 0) {
                                    NbtCompound air = new NbtCompound();
                                    air.putString("Name", "minecraft:air");
                                    airIndex = palette.size();
                                    palette.add(air);
                                }
                                indices[cell] = airIndex;
                                changed = true;
                            }
                        }
                        if (changed) repack(blockStates, palette, indices);
                    }
                    bytes = SlimeNbt.encode(chunk);
                }
                writer.put(entry, bytes);
            }
            writer.publish();
        }
    }

    private static List<String> sortedEntries(SlimeTemplateStore.Archive archive) {
        List<String> entries = new java.util.ArrayList<>(archive.entries());
        entries.sort(null);
        return entries;
    }

    // =============================================================================================
    // Lenient packed-storage helpers, mirroring the vanilla (y<<8)|(z<<4)|x layout exactly
    // =============================================================================================

    private static int cellOf(BlockPos pos) {
        return (pos.getX() & 15) | ((pos.getZ() & 15) << 4) | ((pos.getY() & 15) << 8);
    }

    private static NbtCompound sectionOf(NbtCompound chunk, int sectionY) {
        NbtList sections = chunk.getList("sections", NbtElement.COMPOUND_TYPE);
        for (int i = 0; i < sections.size(); i++) {
            NbtCompound section = sections.getCompound(i);
            if (section.getByte("Y") == (byte) sectionY) return section;
        }
        return null;
    }

    private static int[] decodeIndices(NbtCompound blockStates, int paletteSize) {
        boolean singleWithoutData = paletteSize == 1
                && !blockStates.contains("data", NbtElement.LONG_ARRAY_TYPE);
        long[] data = blockStates.contains("data", NbtElement.LONG_ARRAY_TYPE)
                ? blockStates.getLongArray("data") : null;
        int bits = bitsFor(Math.max(paletteSize, 1));
        int perLong = Math.max(1, 64 / bits);
        int[] out = new int[SECTION_CELLS];
        for (int cell = 0; cell < SECTION_CELLS; cell++) {
            if (singleWithoutData) {
                out[cell] = 0;
                continue;
            }
            if (data == null || cell / perLong >= data.length) {
                out[cell] = -1;
                continue;
            }
            long mask = (1L << bits) - 1;
            out[cell] = (int) ((data[cell / perLong] >>> ((cell % perLong) * bits)) & mask);
        }
        return out;
    }

    private static void repack(NbtCompound blockStates, NbtList palette, int[] indices) {
        blockStates.remove("data");
        if (palette.size() <= 1) return;
        int bits = bitsFor(palette.size());
        int perLong = Math.max(1, 64 / bits);
        long[] data = new long[(SECTION_CELLS + perLong - 1) / perLong];
        long mask = (1L << bits) - 1;
        for (int cell = 0; cell < SECTION_CELLS; cell++) {
            data[cell / perLong] |= ((long) indices[cell] & mask) << ((cell % perLong) * bits);
        }
        blockStates.putLongArray("data", data);
    }

    private static int bitsFor(int paletteSize) {
        if (paletteSize <= 1) return 1;
        return Math.max(4, 32 - Integer.numberOfLeadingZeros(Math.max(1, paletteSize - 1)));
    }

    private static int paletteIndexOf(NbtList palette, String name) {
        for (int i = 0; i < palette.size(); i++) {
            if (name.equals(palette.getCompound(i).getString("Name"))) return i;
        }
        return -1;
    }

    /** Writes one cell to a palette state, appending the entry when the palette lacks it. */
    private static void writeCell(NbtCompound chunk, BlockPos pos, String targetName) {
        NbtCompound section = sectionOf(chunk, pos.getY() >> 4);
        NbtCompound blockStates = section.getCompound("block_states");
        NbtList palette = blockStates.getList("palette", NbtElement.COMPOUND_TYPE);
        int[] indices = decodeIndices(blockStates, palette.size());
        int target = paletteIndexOf(palette, targetName);
        if (target < 0) {
            NbtCompound entryTag = new NbtCompound();
            entryTag.putString("Name", targetName);
            target = palette.size();
            palette.add(entryTag);
        }
        indices[cellOf(pos)] = target;
        repack(blockStates, palette, indices);
    }

    private static String stateNameAt(NbtCompound chunk, BlockPos pos) {
        NbtCompound section = sectionOf(chunk, pos.getY() >> 4);
        if (section == null || !section.contains("block_states", NbtElement.COMPOUND_TYPE)) {
            return "minecraft:air";
        }
        NbtCompound blockStates = section.getCompound("block_states");
        NbtList palette = blockStates.getList("palette", NbtElement.COMPOUND_TYPE);
        int[] indices = decodeIndices(blockStates, palette.size());
        int index = indices[cellOf(pos)];
        if (index < 0 || index >= palette.size()) return null;
        return palette.getCompound(index).getString("Name");
    }

    private static void assertState(TestContext context, NbtCompound chunk, BlockPos pos, String expected) {
        String actual = stateNameAt(chunk, pos);
        context.assertTrue(expected.equals(actual), "the state at " + pos.toShortString()
                + " is " + actual + " instead of " + expected);
    }

    private static void assertStateProperty(TestContext context, NbtCompound chunk, BlockPos pos,
            String key, String expected) {
        NbtCompound section = sectionOf(chunk, pos.getY() >> 4);
        NbtCompound blockStates = section.getCompound("block_states");
        NbtList palette = blockStates.getList("palette", NbtElement.COMPOUND_TYPE);
        int[] indices = decodeIndices(blockStates, palette.size());
        NbtCompound entryTag = palette.getCompound(indices[cellOf(pos)]);
        context.assertTrue(expected.equals(entryTag.getCompound("Properties").getString(key)),
                "the surviving valid state lost its property " + key + ": " + entryTag);
    }

    private static void assertPaletteClean(TestContext context, NbtCompound chunk) {
        NbtList sections = chunk.getList("sections", NbtElement.COMPOUND_TYPE);
        for (int i = 0; i < sections.size(); i++) {
            NbtCompound blockStates = sections.getCompound(i).getCompound("block_states");
            if (blockStates.isEmpty()) continue;
            NbtList palette = blockStates.getList("palette", NbtElement.COMPOUND_TYPE);
            for (int p = 0; p < palette.size(); p++) {
                NbtCompound entryTag = palette.getCompound(p);
                context.assertTrue(!entryTag.getString("Name").startsWith("somemod:"),
                        "an unloadable palette entry survived the rewrite: " + entryTag);
                if ("minecraft:oak_log".equals(entryTag.getString("Name"))) {
                    context.assertTrue(!"diagonal".equals(entryTag.getCompound("Properties").getString("axis")),
                            "the invalid-property state survived the rewrite");
                }
            }
        }
    }

    private static void assertGroup(TestContext context, NbtCompound ledger, NbtList groups,
            String key, BlockPos expected) {
        int index = groupIndex(groups, key);
        context.assertTrue(index >= 0, "ledger group " + key + " is missing");
        long expectedLong = BlockPos.asLong(expected.getX(), expected.getY(), expected.getZ());
        long[] positions = SlimeMapRepair.positions(ledger, index);
        context.assertTrue(positions.length == 1 && positions[0] == expectedLong,
                "ledger group " + key + " positions are wrong: " + java.util.Arrays.toString(positions)
                        + " expected [" + expectedLong + "]");
    }

    private static int groupIndex(NbtList groups, String key) {
        for (int i = 0; i < groups.size(); i++) {
            if (key.equals(groups.getCompound(i).getString("key"))) return i;
        }
        return -1;
    }
}
