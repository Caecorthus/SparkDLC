package dev.caecorthus.sparkdlc.round.mapreset;

import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeLegacyCompatibility;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeNbt;
import dev.caecorthus.sparkdlc.round.mapreset.slime.storage.SlimeTemplateStore;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.block.Blocks;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.server.MinecraftServer;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;

/**
 * Isolated acceptance of the legacy TMM → Wathe compatibility adaptation against the real
 * server registries — real alias canonicalization, the confirmed legacy door/platter property
 * rules, extension-owned skull/cauldron properties surviving untouched, nested container item
 * migration, unknown content preservation, idempotency and byte fidelity of the original
 * archive. Everything runs against minimal synthetic NBT archives in isolated scratch stores;
 * the source archive must be provably byte-identical afterwards.
 * 旧 TMM→Wathe 兼容适配在真实服务端注册表下的隔离验收：真实别名规范化、已确认的旧门/餐盘属性
 * 规则、扩展头颅/炼药锅属性零改动、嵌套容器物品迁移、未知内容保留、幂等性与原档案逐字节不变。
 */
public final class SlimeLegacyCompatibilityGameTest implements FabricGameTest {

    // ---------------------------------------------------------------------------------------------
    // Synthetic archive builders
    // ---------------------------------------------------------------------------------------------

    private static NbtCompound paletteEntry(String name, String... propertyPairs) {
        NbtCompound entry = new NbtCompound();
        entry.putString("Name", name);
        if (propertyPairs.length > 0) {
            NbtCompound properties = new NbtCompound();
            for (int i = 0; i + 1 < propertyPairs.length; i += 2) {
                properties.putString(propertyPairs[i], propertyPairs[i + 1]);
            }
            entry.put("Properties", properties);
        }
        return entry;
    }

    /**
     * A single-section chunk whose palette indices are laid out so cell {@code x} of the first
     * row carries palette entry {@code x} (vanilla packed layout, y=z=0 row, entries never
     * straddling longs); every remaining cell falls back to palette entry 0. A single-entry
     * palette omits the data array entirely, exactly as vanilla serializes it.
     */
    private static NbtCompound regionChunk(List<NbtCompound> palette, NbtList blockEntities) {
        NbtCompound states = new NbtCompound();
        NbtList paletteTag = new NbtList();
        for (NbtCompound entry : palette) paletteTag.add(entry);
        states.put("palette", paletteTag);
        if (palette.size() > 1) {
            int bits = Math.max(4, 32 - Integer.numberOfLeadingZeros(palette.size() - 1));
            int perLong = Math.max(1, 64 / bits);
            long[] data = new long[(4096 + perLong - 1) / perLong];
            for (int cell = 0; cell < palette.size(); cell++) {
                int longIndex = cell / perLong;
                int offset = (cell % perLong) * bits;
                data[longIndex] |= ((long) cell) << offset;
            }
            states.putLongArray("data", data);
        }
        NbtCompound section = new NbtCompound();
        section.putByte("Y", (byte) 0);
        section.put("block_states", states);
        NbtList sections = new NbtList();
        sections.add(section);
        NbtCompound chunk = new NbtCompound();
        chunk.putInt("xPos", 0);
        chunk.putInt("zPos", 0);
        chunk.put("sections", sections);
        chunk.put("block_entities", blockEntities);
        return chunk;
    }

    private static NbtCompound blockEntity(String id, int x, int y, int z) {
        NbtCompound tag = new NbtCompound();
        tag.putString("id", id);
        tag.putInt("x", x);
        tag.putInt("y", y);
        tag.putInt("z", z);
        return tag;
    }

    private static NbtCompound stack(String id, int slot) {
        NbtCompound stack = new NbtCompound();
        stack.putString("id", id);
        stack.putInt("count", 1);
        if (slot >= 0) stack.putByte("Slot", (byte) slot);
        return stack;
    }

    private static NbtCompound metadata(String mapId) {
        NbtCompound metadata = new NbtCompound();
        metadata.putString("MapId", mapId);
        metadata.putInt("DataVersion", 3955);
        metadata.put("Properties", new NbtCompound());
        metadata.put("MapVariables", new NbtCompound());
        return metadata;
    }

    private static void writeArchive(SlimeTemplateStore store, String mapId,
            List<String> names, List<byte[]> payloads) throws Exception {
        try (SlimeTemplateStore.Writer writer = store.beginNew(mapId)) {
            for (int i = 0; i < names.size(); i++) {
                writer.put(names.get(i), payloads.get(i));
            }
            writer.publish();
        }
    }

    private static SlimeTemplateStore scratchStore() throws Exception {
        return new SlimeTemplateStore(Files.createTempDirectory("sparkdlc-compat-scratch-"));
    }

    private static NbtCompound findChange(NbtCompound report, String kind, String from) {
        NbtList changes = report.getList("changes", NbtElement.COMPOUND_TYPE);
        for (int i = 0; i < changes.size(); i++) {
            NbtCompound change = changes.getCompound(i);
            if (change.getString("kind").equals(kind) && change.getString("from").equals(from)) {
                return change;
            }
        }
        return null;
    }

    private static NbtCompound findIssue(NbtCompound remaining, String kind, String idFragment) {
        NbtList issues = remaining.getList("issues", NbtElement.COMPOUND_TYPE);
        for (int i = 0; i < issues.size(); i++) {
            NbtCompound issue = issues.getCompound(i);
            if (issue.getString("kind").equals(kind) && issue.getString("id").contains(idFragment)) {
                return issue;
            }
        }
        return null;
    }

    // ---------------------------------------------------------------------------------------------
    // The full legacy fixture: canonicalization, door rules, container items, entity passengers
    // ---------------------------------------------------------------------------------------------

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "sre_compat_wall_lantern", tickLimit = 400)
    public void sreAmendmentsWallLanternAutomaticallyReusesExistingWallLantern(TestContext context) throws Exception {
        String id = "compat:sre_wall_lantern";
        SlimeTemplateStore source = scratchStore();
        NbtCompound chunk = regionChunk(List.of(paletteEntry("amendments:starrailexpress/wall_train_lantern",
                "attachment", "block", "facing", "north", "light_level", "15", "lit", "true", "waterlogged", "true")), new NbtList());
        byte[] original = SlimeNbt.encode(chunk);
        writeArchive(source, id, List.of("metadata.nbt", "region/0.0.nbt"),
                List.of(SlimeNbt.encode(metadata(id)), original));
        try (var archive = source.open(id)) {
            NbtCompound report = dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeImportDiagnostics.inspect(archive, context.getWorld().getRegistryManager());
            context.assertTrue(!report.getBoolean("blocking"), "SRE-derived wall lantern still requires manual repair: " + report);
        }
        Path runtime = Files.createTempDirectory("sparkdlc-sre-wall-lantern-");
        try (var mount = dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeChunkIo.attach(runtime, source.open(id))) {
            NbtCompound loaded = dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeChunkIo.find(runtime.resolve("region"))
                    .read(new net.minecraft.util.math.ChunkPos(0, 0));
            NbtCompound state = loaded.getList("sections", NbtElement.COMPOUND_TYPE).getCompound(0).getCompound("block_states")
                    .getList("palette", NbtElement.COMPOUND_TYPE).getCompound(0);
            context.assertTrue("amendments:wall_lantern".equals(state.getString("Name"))
                            && state.getCompound("Properties").equals(chunk.getList("sections", NbtElement.COMPOUND_TYPE)
                            .getCompound(0).getCompound("block_states").getList("palette", NbtElement.COMPOUND_TYPE).getCompound(0).getCompound("Properties")),
                    "derived wall lantern mapping changed its stored water, facing or light: " + state);
        }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "sre_compat_registration", tickLimit = 400)
    public void sreMapIdsKeepStoredStatesAndOpaqueBlockEntityData(TestContext context) {
        for (String path : List.of("block_display_block", "text_display_block", "minigame_quest_block",
                "plane_wood_door", "up_glass_door", "up_wood_door", "scp_reinforced_glass", "train_lantern",
                "train_light", "train_sea_lantern", "train_torch", "wall_train_torch")) {
            var id = net.minecraft.util.Identifier.of("starrailexpress", path);
            context.assertTrue(net.minecraft.registry.Registries.BLOCK.containsId(id), "missing SRE map block: " + id);
            context.assertTrue(net.minecraft.registry.Registries.ITEM.get(id) instanceof net.minecraft.item.BlockItem
                            || path.equals("wall_train_torch"), "missing SRE map block item: " + id);
        }
        for (var entry : java.util.Map.of(
                "train_lantern", List.of("active", "lit", "hanging", "waterlogged"),
                "train_light", List.of("active", "lit", "level", "powered", "waterlogged"),
                "train_sea_lantern", List.of("active", "lit"),
                "train_torch", List.of("active", "lit", "waterlogged"),
                "wall_train_torch", List.of("active", "lit", "waterlogged", "facing"),
                "plane_wood_door", List.of("facing", "half", "open", "powered"),
                "up_glass_door", List.of("facing", "half", "open", "powered"),
                "up_wood_door", List.of("facing", "half", "open", "powered"),
                "minigame_quest_block", List.of("waterlogged")).entrySet()) {
            var block = net.minecraft.registry.Registries.BLOCK.get(net.minecraft.util.Identifier.of("starrailexpress", entry.getKey()));
            for (String property : entry.getValue()) context.assertTrue(block.getStateManager().getProperty(property) != null,
                    "SRE map block " + entry.getKey() + " lost property " + property);
        }
        for (var entry : java.util.Map.of("block_display_block", "block_display_block", "text_display_block", "text_display_block",
                "minigame_quest", "minigame_quest_block", "plane_wood_door", "plane_wood_door",
                "up_glass_door", "up_glass_door", "up_wood_door", "up_wood_door").entrySet()) {
            var id = net.minecraft.util.Identifier.of("starrailexpress", entry.getKey());
            var state = net.minecraft.registry.Registries.BLOCK.get(net.minecraft.util.Identifier.of("starrailexpress", entry.getValue())).getDefaultState();
            NbtCompound input = blockEntity(id.toString(), 0, 0, 0);
            NbtCompound privateData = new NbtCompound(); privateData.putLongArray("Opaque", new long[]{Long.MIN_VALUE, 42L});
            input.put("SrePrivate", privateData);
            var entity = net.minecraft.block.entity.BlockEntity.createFromNbt(net.minecraft.util.math.BlockPos.ORIGIN,
                    state, input, context.getWorld().getRegistryManager());
            context.assertTrue(entity != null && entity.supports(state), "SRE block entity cannot load: " + id);
            input.getCompound("SrePrivate").putString("callerChanged", "after load");
            context.assertTrue(privateData.getLongArray("Opaque")[1] == 42L
                            && !entity.createNbt(context.getWorld().getRegistryManager()).getCompound("SrePrivate").contains("callerChanged"),
                    "opaque SRE block entity data retained caller aliases: " + id);
            context.assertTrue(entity.createNbt(context.getWorld().getRegistryManager()).getCompound("SrePrivate")
                    .getLongArray("Opaque")[1] == 42L, "opaque SRE block entity fields were discarded: " + id);
        }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "slime_compat_automatic", tickLimit = 400)
    public void legacyTemplateLoadsAndPassesPreflightWithoutManualAdaptation(TestContext context) throws Exception {
        SlimeTemplateStore source = scratchStore();
        String id = "compat:automatic";
        NbtCompound chunk = regionChunk(List.of(paletteEntry("trainmurdermystery:navy_steel_door",
                "powered", "false", "facing", "north", "half", "lower", "open", "false")), new NbtList());
        byte[] original = SlimeNbt.encode(chunk);
        writeArchive(source, id, List.of("metadata.nbt", "region/0.0.nbt"),
                List.of(SlimeNbt.encode(metadata(id)), original));
        byte[] before = Files.readAllBytes(source.templatePath(id));
        try (var archive = source.open(id)) {
            var report = dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeImportDiagnostics.inspect(archive, context.getWorld().getRegistryManager());
            context.assertTrue(!report.getBoolean("blocking"), "automatic import preflight still asks for manual adaptation: " + report);
            context.assertTrue(report.getCompound("adaptation").getBoolean("automatic"), "automatic migration was not reported");
            context.assertTrue(java.util.Arrays.equals(original, archive.read("region/0.0.nbt")), "preflight rewrote the source entry");
        }
        Path runtime = Files.createTempDirectory("sparkdlc-auto-compat-runtime-");
        try (var mount = dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeChunkIo.attach(runtime, source.open(id))) {
            var storage = dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeChunkIo.find(runtime.resolve("region"));
            NbtCompound loaded = storage.read(new net.minecraft.util.math.ChunkPos(0, 0));
            NbtCompound state = loaded.getList("sections", NbtElement.COMPOUND_TYPE).getCompound(0)
                    .getCompound("block_states").getList("palette", NbtElement.COMPOUND_TYPE).getCompound(0);
            context.assertTrue("wathe:navy_steel_door".equals(state.getString("Name"))
                            && !state.getCompound("Properties").contains("powered"),
                    "the native chunk read did not automatically apply the existing TMM converter: " + state);
            var scan = new net.minecraft.nbt.scanner.NbtCollector();
            storage.scan(new net.minecraft.util.math.ChunkPos(0, 0), scan);
            context.assertTrue(loaded.equals(scan.getRoot()), "native read and scan disagree about converted data");
        }
        context.assertTrue(java.util.Arrays.equals(before, Files.readAllBytes(source.templatePath(id))),
                "automatic compatibility changed the original template bytes");
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "slime_compat_missing_state")
    public void unresolvedBlockIsReportedByItsIdWithoutInventingAnAirMismatch(TestContext context) throws Exception {
        SlimeTemplateStore store = scratchStore();
        String id = "compat:unresolved_state";
        NbtList entities = new NbtList();
        entities.add(blockEntity("minecraft:chest", 0, 0, 0));
        NbtCompound chunk = regionChunk(List.of(paletteEntry("missing_fixture:legacy_lantern")), entities);
        writeArchive(store, id, List.of("metadata.nbt", "region/0.0.nbt"),
                List.of(SlimeNbt.encode(metadata(id)), SlimeNbt.encode(chunk)));
        try (var archive = store.open(id)) {
            NbtCompound report = dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeImportDiagnostics.inspect(archive, context.getWorld().getRegistryManager());
            context.assertTrue(findIssue(report, "missing_block", "missing_fixture:legacy_lantern") != null,
                    "the original missing block identifier was lost");
            context.assertTrue(findIssue(report, "invalid_block_entity", "minecraft:chest") == null,
                    "an unresolved block was incorrectly described as a stored air block");
        }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "slime_compat_full", tickLimit = 400)
    public void legacyArchiveIsAdaptedPreciselyAndSourceSurvives(TestContext context) throws Exception {
        MinecraftServer server = context.getWorld().getServer();
        String mapId = "wathe:compatfull";
        SlimeTemplateStore source = scratchStore();

        NbtList blockEntities = new NbtList();
        // The glass door block entity under its legacy id — canonicalizes like the palette.
        blockEntities.add(blockEntity("trainmurdermystery:small_glass_door", 1, 0, 0));
        // A chest carrying legacy items plus a private mod key that must survive verbatim.
        NbtCompound chest = blockEntity("minecraft:chest", 0, 0, 0);
        NbtList items = new NbtList();
        items.add(stack("trainmurdermystery:knife", 0));
        items.add(stack("trainmurdermystery:navy_steel_door", 1));
        items.add(stack("totally_unknown:contraption", 2));
        chest.put("Items", items);
        chest.putString("custom_mod_field", "keep-me-未解析");
        blockEntities.add(chest);
        // The skull on the waterlogged player head: profile and custom keys are untouchable.
        NbtCompound skull = blockEntity("minecraft:skull", 4, 0, 0);
        skull.putString("custom_data", "skull-keep");
        NbtCompound profile = new NbtCompound();
        profile.putString("name", "LegacyChef");
        skull.put("profile", profile);
        blockEntities.add(skull);

        List<NbtCompound> palette = List.of(
                paletteEntry("minecraft:chest"),
                paletteEntry("trainmurdermystery:small_glass_door",
                        "facing", "east", "open", "false", "half", "lower", "powered", "false"),
                paletteEntry("trainmurdermystery:small_train_door",
                        "facing", "north", "open", "true", "half", "upper", "powered", "false"),
                paletteEntry("trainmurdermystery:food_platter", "facing", "south"),
                paletteEntry("minecraft:player_head", "waterlogged", "true"),
                paletteEntry("minecraft:water_cauldron", "level", "2", "boiling", "false"),
                paletteEntry("trainmurdermystery:totally_unknown_machine", "mystery", "1"));
        NbtCompound chunk = regionChunk(palette, blockEntities);
        chunk.putString("opaque_chunk_field", "chunk-keep");

        // Entities: a zombie with a legacy knife whose passenger carries a legacy revolver,
        // plus an entity type nothing can resolve — it must survive untouched.
        NbtCompound passenger = new NbtCompound();
        passenger.putString("id", "minecraft:zombie");
        NbtList passengerHands = new NbtList();
        passengerHands.add(stack("trainmurdermystery:revolver", -1));
        passengerHands.add(new NbtCompound());
        passenger.put("HandItems", passengerHands);
        NbtList passengers = new NbtList();
        passengers.add(passenger);
        NbtCompound zombie = new NbtCompound();
        zombie.putString("id", "minecraft:zombie");
        NbtList pos = new NbtList();
        pos.add(net.minecraft.nbt.NbtDouble.of(0.5));
        pos.add(net.minecraft.nbt.NbtDouble.of(1.0));
        pos.add(net.minecraft.nbt.NbtDouble.of(0.5));
        zombie.put("Pos", pos);
        NbtList hands = new NbtList();
        hands.add(stack("trainmurdermystery:knife", -1));
        hands.add(new NbtCompound());
        zombie.put("HandItems", hands);
        zombie.put("Passengers", passengers);
        zombie.putString("private_protocol_key", "untouched");
        NbtCompound unknown = new NbtCompound();
        unknown.putString("id", "trainmurdermystery:removed_creature");
        unknown.putString("custom_tag", "keep");
        NbtList entities = new NbtList();
        entities.add(zombie);
        entities.add(unknown);
        NbtCompound entityChunk = new NbtCompound();
        entityChunk.put("Entities", entities);

        byte[] dataAsset = new byte[]{42, 43, 44, 45};
        writeArchive(source, mapId,
                List.of("metadata.nbt", "region/0.0.nbt", "entities/0.0.nbt", "assets/data/custom_mod.dat"),
                List.of(SlimeNbt.encode(metadata(mapId)), SlimeNbt.encode(chunk),
                        SlimeNbt.encode(entityChunk), dataAsset));
        byte[] sourceBytes = Files.readAllBytes(source.templatePath(mapId));

        SlimeTemplateStore scratch = scratchStore();
        SlimeLegacyCompatibility.Result result;
        try (SlimeTemplateStore.Archive archive = source.open(mapId)) {
            result = SlimeLegacyCompatibility.adapt(archive, scratch, server.getRegistryManager());
        }

        context.assertTrue(result.changed(), "a legacy archive full of TMM content produced no adaptation");
        context.assertTrue(java.util.Arrays.equals(sourceBytes, Files.readAllBytes(source.templatePath(mapId))),
                "the adaptation rewrote the original archive");
        context.assertTrue(Files.isRegularFile(scratch.templatePath(mapId)),
                "the adapted copy never materialized in the scratch store");

        NbtCompound report = result.report();
        context.assertTrue(SlimeLegacyCompatibility.PROFILE.equals(report.getString("profile")),
                "the report carries a foreign profile: " + report.getString("profile"));
        context.assertTrue(findChange(report, SlimeLegacyCompatibility.KIND_CANONICALIZE_BLOCK,
                "trainmurdermystery:small_glass_door") != null, "the door canonicalization is missing from the report");
        context.assertTrue(findChange(report, SlimeLegacyCompatibility.KIND_DROP_REDUNDANT_PROPERTY,
                "wathe:small_glass_door") != null, "the redundant powered=false drop is missing from the report");
        NbtCompound behavioral = findChange(report, SlimeLegacyCompatibility.KIND_DROP_BEHAVIORAL_PROPERTY,
                "wathe:food_platter");
        context.assertTrue(behavioral != null && "facing".equals(behavioral.getString("property")),
                "the platter facing removal was not audited as a behavioral change");
        context.assertTrue(findChange(report, SlimeLegacyCompatibility.KIND_CANONICALIZE_ITEM,
                "trainmurdermystery:knife") != null, "the nested container item migration is missing");
        context.assertTrue(findChange(report, SlimeLegacyCompatibility.KIND_CANONICALIZE_ENTITY,
                "trainmurdermystery:removed_creature") == null,
                "an unresolvable entity was silently rewritten");

        try (SlimeTemplateStore.Archive adapted = scratch.open(mapId)) {
            // Region channel: canonical names, powered gone, orientation kept, unknowns verbatim.
            NbtCompound outChunk = SlimeNbt.decode(adapted.read("region/0.0.nbt"));
            context.assertTrue("chunk-keep".equals(outChunk.getString("opaque_chunk_field")),
                    "unknown chunk-level keys were not preserved");
            NbtList outPalette = outChunk.getList("sections", NbtElement.COMPOUND_TYPE)
                    .getCompound(0).getCompound("block_states").getList("palette", NbtElement.COMPOUND_TYPE);
            NbtCompound glassDoor = outPalette.getCompound(1);
            context.assertTrue("wathe:small_glass_door".equals(glassDoor.getString("Name")),
                    "the legacy glass door id was not canonicalized: " + glassDoor.getString("Name"));
            NbtCompound glassProps = glassDoor.getCompound("Properties");
            context.assertTrue(!glassProps.contains("powered"), "redundant powered=false survived the adaptation");
            context.assertTrue("east".equals(glassProps.getString("facing"))
                            && "false".equals(glassProps.getString("open"))
                            && "lower".equals(glassProps.getString("half")),
                    "the live door properties were not preserved");
            NbtCompound navyDoor = outPalette.getCompound(2);
            context.assertTrue("wathe:navy_steel_door".equals(navyDoor.getString("Name")),
                    "the small_train_door rename was not honored: " + navyDoor.getString("Name"));
            context.assertTrue("true".equals(navyDoor.getCompound("Properties").getString("open"))
                            && "upper".equals(navyDoor.getCompound("Properties").getString("half")),
                    "the navy door live properties were not preserved");
            NbtCompound platter = outPalette.getCompound(3);
            context.assertTrue("wathe:food_platter".equals(platter.getString("Name")),
                    "the platter was not canonicalized: " + platter.getString("Name"));
            context.assertTrue(!platter.getCompound("Properties").contains("facing"),
                    "the platter facing survived despite the current block having no orientation");
            NbtCompound skullState = outPalette.getCompound(4);
            context.assertTrue("true".equals(skullState.getCompound("Properties").getString("waterlogged")),
                    "the Amendments skull waterlogged property was rewritten");
            NbtCompound cauldron = outPalette.getCompound(5);
            context.assertTrue("false".equals(cauldron.getCompound("Properties").getString("boiling"))
                            && "2".equals(cauldron.getCompound("Properties").getString("level")),
                    "the Amendments cauldron properties were rewritten");
            NbtCompound unknownBlock = outPalette.getCompound(6);
            context.assertTrue("trainmurdermystery:totally_unknown_machine".equals(unknownBlock.getString("Name"))
                            && "1".equals(unknownBlock.getCompound("Properties").getString("mystery")),
                    "unresolvable content was rewritten instead of preserved");

            NbtList outEntities = outChunk.getList("block_entities", NbtElement.COMPOUND_TYPE);
            NbtCompound outChest = null;
            NbtCompound outDoor = null;
            NbtCompound outSkull = null;
            for (int i = 0; i < outEntities.size(); i++) {
                NbtCompound be = outEntities.getCompound(i);
                if (be.getInt("x") == 0) outChest = be;
                if (be.getInt("x") == 1) outDoor = be;
                if (be.getInt("x") == 4) outSkull = be;
            }
            context.assertTrue(outDoor != null && "wathe:small_glass_door".equals(outDoor.getString("id")),
                    "the legacy door block entity id was not canonicalized");
            context.assertTrue(outChest != null && "keep-me-未解析".equals(outChest.getString("custom_mod_field")),
                    "private container keys were not preserved");
            NbtList outItems = outChest.getList("Items", NbtElement.COMPOUND_TYPE);
            context.assertTrue("wathe:knife".equals(outItems.getCompound(0).getString("id")),
                    "the nested legacy knife was not canonicalized");
            context.assertTrue("wathe:navy_steel_door".equals(outItems.getCompound(1).getString("id")),
                    "the nested legacy door item was not canonicalized");
            context.assertTrue("totally_unknown:contraption".equals(outItems.getCompound(2).getString("id")),
                    "the unknown container item was rewritten");
            context.assertTrue(outSkull != null
                            && "LegacyChef".equals(outSkull.getCompound("profile").getString("name"))
                            && "skull-keep".equals(outSkull.getString("custom_data")),
                    "skull profile or custom keys were not preserved");

            // Entities channel: nested hand items canonicalize through the passenger tree,
            // unknown entities and private keys survive.
            NbtCompound outEntityChunk = SlimeNbt.decode(adapted.read("entities/0.0.nbt"));
            NbtList outEntityList = outEntityChunk.getList("Entities", NbtElement.COMPOUND_TYPE);
            NbtCompound outZombie = outEntityList.getCompound(0);
            context.assertTrue("untouched".equals(outZombie.getString("private_protocol_key")),
                    "private entity keys were not preserved");
            context.assertTrue("wathe:knife".equals(outZombie.getList("HandItems", NbtElement.COMPOUND_TYPE)
                    .getCompound(0).getString("id")), "the zombie hand item was not canonicalized");
            NbtCompound outPassenger = outZombie.getList("Passengers", NbtElement.COMPOUND_TYPE).getCompound(0);
            context.assertTrue("wathe:revolver".equals(outPassenger.getList("HandItems", NbtElement.COMPOUND_TYPE)
                    .getCompound(0).getString("id")), "the passenger hand item was not canonicalized");
            context.assertTrue("trainmurdermystery:removed_creature".equals(outEntityList.getCompound(1).getString("id"))
                            && "keep".equals(outEntityList.getCompound(1).getString("custom_tag")),
                    "the unresolvable entity was rewritten");

            // Byte-identical passthrough of opaque assets; audit tag on preserved metadata.
            context.assertTrue(java.util.Arrays.equals(dataAsset, adapted.read("assets/data/custom_mod.dat")),
                    "opaque asset bytes were rewritten");
            NbtCompound outMetadata = SlimeNbt.decode(adapted.read("metadata.nbt"));
            context.assertTrue(mapId.equals(outMetadata.getString("MapId")),
                    "the adaptation tampered with the metadata identity");
            NbtCompound audit = outMetadata.getCompound("LegacyCompatibility");
            context.assertTrue(!audit.isEmpty()
                            && SlimeLegacyCompatibility.PROFILE.equals(audit.getString("profile")),
                    "the LegacyCompatibility audit tag is missing from the adapted copy");

            // Remaining diagnostics: the only surviving incompatibilities are the genuinely
            // unresolvable ones — no false positives on canonicalized or extension content.
            NbtCompound remaining = report.getCompound("remaining");
            context.assertTrue(findIssue(remaining, "missing_block", "totally_unknown_machine") != null,
                    "the unknown block must stay visible in the remaining diagnostics");
            context.assertTrue(findIssue(remaining, "invalid_block_property", "player_head") == null
                            && findIssue(remaining, "invalid_block_property", "water_cauldron") == null,
                    "extension-owned skull/cauldron properties were misreported");
            context.assertTrue(findIssue(remaining, "missing_block_entity", "small_glass_door") == null,
                    "the canonicalized door block entity was misreported");

            // Idempotency: adapting the adapted copy again must produce nothing.
            SlimeTemplateStore secondScratch = scratchStore();
            SlimeLegacyCompatibility.Result second = SlimeLegacyCompatibility.adapt(
                    adapted, secondScratch, server.getRegistryManager());
            context.assertTrue(!second.changed(), "the second adaptation pass was not idempotent");
            context.assertTrue(!Files.exists(secondScratch.templatePath(mapId)),
                    "an idempotent pass left an artifact in the scratch store");
        }
        context.complete();
    }

    // ---------------------------------------------------------------------------------------------
    // powered=true: real behavioral data the current door cannot express — kept and blocking
    // ---------------------------------------------------------------------------------------------

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "slime_compat_powered", tickLimit = 400)
    public void poweredTrueDoorIsKeptAndStaysBlocking(TestContext context) throws Exception {
        MinecraftServer server = context.getWorld().getServer();
        String mapId = "wathe:compatpowered";
        SlimeTemplateStore source = scratchStore();
        // A canonical id carrying only the impossible legacy fact: nothing may be rewritten,
        // so the adaptation produces no copy and the report keeps the door honestly blocking.
        List<NbtCompound> palette = List.of(paletteEntry("wathe:navy_steel_door",
                "facing", "east", "open", "false", "half", "lower", "powered", "true"));
        NbtCompound chunk = regionChunk(palette, new NbtList());
        writeArchive(source, mapId,
                List.of("metadata.nbt", "region/0.0.nbt"),
                List.of(SlimeNbt.encode(metadata(mapId)), SlimeNbt.encode(chunk)));
        byte[] sourceBytes = Files.readAllBytes(source.templatePath(mapId));

        SlimeTemplateStore scratch = scratchStore();
        SlimeLegacyCompatibility.Result result;
        try (SlimeTemplateStore.Archive archive = source.open(mapId)) {
            result = SlimeLegacyCompatibility.adapt(archive, scratch, server.getRegistryManager());
        }
        context.assertTrue(!result.changed(), "powered=true was rewritten instead of kept for a human decision");
        context.assertTrue(!Files.exists(scratch.templatePath(mapId)),
                "a no-change adaptation left an artifact behind");
        context.assertTrue(java.util.Arrays.equals(sourceBytes, Files.readAllBytes(source.templatePath(mapId))),
                "the original archive was modified");
        NbtCompound kept = findChange(result.report(), SlimeLegacyCompatibility.KIND_KEPT_BLOCKING_PROPERTY,
                "wathe:navy_steel_door");
        context.assertTrue(kept != null && "powered".equals(kept.getString("property"))
                        && "true".equals(kept.getString("value")),
                "the kept powered=true fact was not audited");
        NbtCompound remaining = result.report().getCompound("remaining");
        context.assertTrue(remaining.getBoolean("blocking"),
                "a powered=true door must keep the archive blocking");
        context.assertTrue(findIssue(remaining, "invalid_block_property", "navy_steel_door") != null,
                "the remaining diagnostics lost the powered=true problem");
        context.complete();
    }

    // ---------------------------------------------------------------------------------------------
    // Production extension reality: Amendments is loaded, skulls and cauldrons are extension-shaped
    // ---------------------------------------------------------------------------------------------

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "slime_compat_amendments", tickLimit = 400)
    public void amendmentsExtendedStatesPassThroughWithoutFalsePositives(TestContext context) throws Exception {
        MinecraftServer server = context.getWorld().getServer();
        context.assertTrue(FabricLoader.getInstance().isModLoaded("amendments"),
                "the compatibility suite requires the production Amendments extension at runtime");
        context.assertTrue(Blocks.PLAYER_HEAD.getStateManager().getProperty("waterlogged") != null,
                "Amendments did not extend the player head state with waterlogged");
        context.assertTrue(Blocks.PLAYER_WALL_HEAD.getStateManager().getProperty("waterlogged") != null,
                "Amendments did not extend the wall head state with waterlogged");
        context.assertTrue(Blocks.WATER_CAULDRON.getStateManager().getProperty("boiling") != null,
                "Amendments did not extend the water cauldron state with boiling");

        // Canonical ids, extension-owned properties, one waterlogged skull with a real profile:
        // nothing here is legacy, so nothing may change and no diagnostic may fire.
        String mapId = "wathe:compatamend";
        SlimeTemplateStore source = scratchStore();
        NbtList blockEntities = new NbtList();
        NbtCompound skull = blockEntity("minecraft:skull", 0, 0, 0);
        NbtCompound profile = new NbtCompound();
        profile.putString("name", "WaterloggedCook");
        skull.put("profile", profile);
        blockEntities.add(skull);
        List<NbtCompound> palette = List.of(
                paletteEntry("minecraft:player_head", "waterlogged", "true"),
                paletteEntry("minecraft:player_wall_head", "waterlogged", "true", "facing", "north"),
                paletteEntry("minecraft:water_cauldron", "level", "2", "boiling", "false"));
        NbtCompound chunk = regionChunk(palette, blockEntities);
        writeArchive(source, mapId,
                List.of("metadata.nbt", "region/0.0.nbt"),
                List.of(SlimeNbt.encode(metadata(mapId)), SlimeNbt.encode(chunk)));

        SlimeTemplateStore scratch = scratchStore();
        SlimeLegacyCompatibility.Result result;
        try (SlimeTemplateStore.Archive archive = source.open(mapId)) {
            result = SlimeLegacyCompatibility.adapt(archive, scratch, server.getRegistryManager());
        }
        context.assertTrue(!result.changed(), "extension-owned content triggered a phantom adaptation");
        context.assertTrue(!Files.exists(scratch.templatePath(mapId)),
                "a clean archive produced a scratch artifact");
        NbtCompound remaining = result.report().getCompound("remaining");
        context.assertTrue(!remaining.getBoolean("blocking"),
                "extension-owned states were misreported as incompatibilities: " + remaining);
        context.assertTrue(result.report().getList("changes", NbtElement.COMPOUND_TYPE).isEmpty(),
                "a clean archive produced phantom change records");
        context.complete();
    }
}
