package dev.caecorthus.sparkdlc.mapedit;

import dev.caecorthus.sparkdlc.round.mapreset.slime.storage.SlimeTemplateStore;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;

/**
 * Real stored-map statistics of one editing baseline: every terrain chunk entry the archive carries
 * (not the whole global server), counted from its palette and block-state storage, plus the task minigames its quest
 * points run. Pure and IO-thread safe; chunk counting includes air, which is what the "stored block slots" figure
 * means.
 * 一个编辑基线的真实存储地图统计：按调色板与方块状态存储计数归档中的每个地形区块条目（而非整个服务器），另记其任务点运行的小游戏。
 */
public final class MapEditStats {
    private MapEditStats() { }

    public static NbtCompound scan(SlimeTemplateStore.Archive archive, long revision) throws IOException {
        Map<String, Long> types = new HashMap<>();
        long total = 0;
        long nonAir = 0;
        long entities = 0;
        int chunks = 0;
        java.util.Set<String> minigames = new java.util.HashSet<>();
        for (String entry : archive.entries()) {
            if (!entry.startsWith("region/") || !entry.endsWith(".nbt")) continue;
            NbtCompound chunk = dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeNbt.decode(archive.read(entry));
            chunks++;
            NbtList sections = chunk.getList("sections", NbtElement.COMPOUND_TYPE);
            long sectionsCounted = 0;
            for (int section = 0; section < sectionCount(chunk); section++) {
                NbtCompound sectionTag = section(chunk, section);
                if (!sectionTag.contains("block_states", NbtElement.COMPOUND_TYPE)) continue;
                sectionsCounted++;
                NbtList sectionPalette = sectionTag.getCompound("block_states").getList("palette", NbtElement.COMPOUND_TYPE);
                long[] counts = sectionCounts(sectionTag, sectionPalette.size());
                for (int i = 0; i < sectionPalette.size() && i < counts.length; i++) {
                    String id = sectionPalette.getCompound(i).getString("Name");
                    if (counts[i] == 0 || id.isEmpty() || id.equals("minecraft:air")
                            || id.equals("minecraft:cave_air") || id.equals("minecraft:void_air")) continue;
                    types.merge(id, counts[i], Long::sum);
                    nonAir += counts[i];
                }
            }
            total += 4096L * sectionsCounted;
            NbtList blockEntities = chunk.getList("block_entities", NbtElement.COMPOUND_TYPE);
            entities += blockEntities.size();
            for (int i = 0; i < blockEntities.size(); i++) {
                NbtCompound entity = blockEntities.getCompound(i);
                if (entity.getString("id").endsWith(":minigame_quest") && !entity.getBoolean("IsSabotageTrigger")) {
                    minigames.add(entity.contains("MinigameId", NbtElement.STRING_TYPE) ? entity.getString("MinigameId") : "math");
                }
            }
        }
        List<Map.Entry<String, Long>> ordered = new ArrayList<>(types.entrySet());
        ordered.sort(Map.Entry.<String, Long>comparingByValue(Comparator.reverseOrder())
                .thenComparing(Map.Entry.comparingByKey()));
        NbtList counts = new NbtList();
        for (Map.Entry<String, Long> entry : ordered) {
            NbtCompound type = new NbtCompound();
            type.putString("id", entry.getKey());
            type.putLong("count", entry.getValue());
            counts.add(type);
        }
        NbtCompound stats = new NbtCompound();
        stats.putLong("total", total);
        stats.putLong("nonAir", nonAir);
        stats.putInt("types", ordered.size());
        stats.putLong("blockEntities", entities);
        stats.putLong("chunks", chunks);
        stats.putLong("revision", revision);
        stats.putString("scope", "workspace");
        stats.put("counts", counts);
        // The task minigames the map has points for, so the task page can list only those.
        // 地图上有点位的任务小游戏，让任务页只列出这些。
        NbtList games = new NbtList();
        for (String game : new java.util.TreeSet<>(minigames)) games.add(net.minecraft.nbt.NbtString.of(game));
        stats.put("minigames", games);
        return stats;
    }

    private static int sectionCount(NbtCompound chunk) {
        return chunk.getList("sections", NbtElement.COMPOUND_TYPE).size();
    }

    private static NbtCompound section(NbtCompound chunk, int index) {
        return chunk.getList("sections", NbtElement.COMPOUND_TYPE).getCompound(index);
    }

    private static long[] sectionCounts(NbtCompound section, int paletteSize) throws IOException {
        if (paletteSize < 1 || paletteSize > 4096) throw new IOException("Invalid stored block palette");
        long[] counts = new long[paletteSize];
        NbtCompound states = section.getCompound("block_states");
        if (paletteSize == 1) { counts[0] = 4096; return counts; }
        if (!states.contains("data", NbtElement.LONG_ARRAY_TYPE)) {
            throw new IOException("Missing packed block states for multi-value palette");
        }
        long[] data = states.getLongArray("data");
        int bits = bitsFor(paletteSize);
        int perLong = Math.max(1, 64 / bits);
        long mask = (1L << bits) - 1;
        int cells = 4096;
        for (int cell = 0; cell < cells; cell++) {
            int longIndex = cell / perLong;
            if (longIndex >= data.length) throw new IOException("Truncated packed block states");
            int offset = (cell % perLong) * bits;
            int index = (int) ((data[longIndex] >>> offset) & mask);
            if (index >= counts.length) throw new IOException("Packed palette index out of range");
            counts[index]++;
        }
        return counts;
    }

    private static int bitsFor(int paletteSize) {
        if (paletteSize <= 1) return 1;
        return Math.max(4, 32 - Integer.numberOfLeadingZeros(Math.max(1, paletteSize - 1)));
    }
}
