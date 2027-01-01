package dev.caecorthus.sparkdlc.mapedit;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.random.Random;

/** Fixed destinations draw from editable volumes outside the arena. Geometry belongs to the archive, not the client.
 * 固定位置从场外可编辑区域抽取模板。范围由地图存档指定，不接受客户端传入的坐标。
 */
public final class MapStructures {
    private static final String KEY = "sparkdlc_structures";
    private static final int MAX_SLOTS = 32, MAX_VARIANTS = 8, MAX_WEIGHT = 10_000;
    // Vanilla structure-block side limit and default /clone volume, across one whole draw.
    // 单边沿用原版结构方块限制，一次抽取的总体积不超过原版 /clone 默认上限。
    private static final int MAX_SIDE = 48, MAX_BLOCKS = 32_768;

    private MapStructures() {
    }

    public record Variant(String name, BlockPos source, int weight) { }

    public record Slot(String name, BlockPos target, BlockPos size, List<Variant> variants) {
        public Box bounds(BlockPos origin) {
            return Box.enclosing(origin, origin.add(size).add(-1, -1, -1));
        }

        public Variant draw(Random random) {
            int ticket = random.nextInt(variants.stream().mapToInt(Variant::weight).sum());
            for (Variant variant : variants) {
                ticket -= variant.weight();
                if (ticket < 0) {
                    return variant;
                }
            }
            throw new IllegalStateException("Empty structure pool: " + name);
        }
    }

    public static boolean configured(NbtCompound config) {
        return config.getCompound(MapEditConfig.KEY_MAP_CONFIGURATION).contains(KEY);
    }

    private static NbtList entries(NbtCompound config) {
        return config.getCompound(MapEditConfig.KEY_MAP_CONFIGURATION).getCompound(KEY).getList("slots", NbtElement.COMPOUND_TYPE);
    }

    public static List<Slot> slots(NbtCompound config) {
        NbtList entries = entries(config);
        if (entries.isEmpty() || entries.size() > MAX_SLOTS) {
            return List.of();
        }
        List<Slot> slots = new ArrayList<>();
        int volume = 0;
        for (int i = 0; i < entries.size(); i++) {
            NbtCompound tag = entries.getCompound(i);
            if (!hasPosition(tag) || !side(tag, "sx") || !side(tag, "sy") || !side(tag, "sz")) {
                return List.of();
            }
            BlockPos size = new BlockPos(tag.getInt("sx"), tag.getInt("sy"), tag.getInt("sz"));
            volume += size.getX() * size.getY() * size.getZ();
            NbtList pool = tag.getList("variants", NbtElement.COMPOUND_TYPE);
            if (volume > MAX_BLOCKS || pool.isEmpty() || pool.size() > MAX_VARIANTS) {
                return List.of();
            }
            List<Variant> variants = new ArrayList<>();
            for (int j = 0; j < pool.size(); j++) {
                NbtCompound row = pool.getCompound(j);
                int weight = row.getInt("weight");
                if (!hasPosition(row) || !row.contains("weight", NbtElement.INT_TYPE) || weight < 0 || weight > MAX_WEIGHT) {
                    return List.of();
                }
                variants.add(new Variant(row.getString("name"), position(row), weight));
            }
            if (variants.stream().noneMatch(variant -> variant.weight() > 0)) {
                return List.of();
            }
            slots.add(new Slot(tag.getString("name"), position(tag), size, List.copyOf(variants)));
        }
        return List.copyOf(slots);
    }

    private static boolean side(NbtCompound tag, String key) {
        return tag.contains(key, NbtElement.INT_TYPE) && tag.getInt(key) > 0 && tag.getInt(key) <= MAX_SIDE;
    }

    private static boolean hasPosition(NbtCompound row) {
        return row.contains("x", NbtElement.INT_TYPE) && row.contains("y", NbtElement.INT_TYPE)
                && row.contains("z", NbtElement.INT_TYPE) && !row.getString("name").isBlank() && row.getString("name").length() <= 64
                && Math.abs((long) row.getInt("x")) <= 30_000_000 - MAX_SIDE && Math.abs((long) row.getInt("z")) <= 30_000_000 - MAX_SIDE
                && row.getInt("y") >= -2048 && row.getInt("y") < 2048;
    }

    private static BlockPos position(NbtCompound row) {
        return new BlockPos(row.getInt("x"), row.getInt("y"), row.getInt("z"));
    }

    public static boolean setWeight(NbtCompound config, int slotIndex, int variantIndex, int weight) {
        List<Slot> slots = slots(config);
        if (slotIndex < 0 || slotIndex >= slots.size() || weight < 0 || weight > MAX_WEIGHT) {
            return false;
        }
        List<Variant> pool = slots.get(slotIndex).variants();
        if (variantIndex < 0 || variantIndex >= pool.size() || weight == 0
                && pool.stream().noneMatch(v -> v != pool.get(variantIndex) && v.weight() > 0)) {
            return false;
        }
        entries(config).getCompound(slotIndex).getList("variants", NbtElement.COMPOUND_TYPE)
                .getCompound(variantIndex).putInt("weight", weight);
        return true;
    }

    /** Only weights merge. Reject stale or forged geometry and concurrent edits that would empty a pool.
     * 只合并权重。旧版或伪造的结构坐标、并发合并后全为零的权重均不采纳。
     */
    static void mergeWeights(NbtCompound base, NbtCompound merged, NbtCompound mine) {
        if (!configured(merged) || entries(base).equals(entries(mine))) {
            return;
        }
        List<Slot> before = slots(base), changes = slots(mine), current = slots(merged);
        if (current.isEmpty() || before.size() != current.size() || changes.size() != current.size()) {
            return;
        }
        for (int i = 0; i < current.size(); i++) {
            Slot slot = current.get(i);
            if (!sameGeometry(slot, changes.get(i)) || !sameGeometry(slot, before.get(i))) {
                continue;
            }
            NbtList pool = entries(merged).getCompound(i).getList("variants", NbtElement.COMPOUND_TYPE);
            int[] weights = new int[pool.size()];
            int total = 0;
            for (int j = 0; j < pool.size(); j++) {
                int value = changes.get(i).variants().get(j).weight();
                weights[j] = value != before.get(i).variants().get(j).weight() ? value : slot.variants().get(j).weight();
                total += weights[j];
            }
            if (total > 0) {
                for (int j = 0; j < weights.length; j++) {
                    pool.getCompound(j).putInt("weight", weights[j]);
                }
            }
        }
    }

    private static boolean sameGeometry(Slot a, Slot b) {
        if (!a.target().equals(b.target()) || !a.size().equals(b.size()) || a.variants().size() != b.variants().size()) {
            return false;
        }
        for (int i = 0; i < a.variants().size(); i++) {
            if (!a.variants().get(i).source().equals(b.variants().get(i).source())) {
                return false;
            }
        }
        return true;
    }

    static boolean validLayout(List<Slot> slots, Box area) {
        List<Box> targets = new ArrayList<>();
        for (Slot slot : slots) {
            Box box = slot.bounds(slot.target());
            if (box.minX < area.minX || box.minY < area.minY || box.minZ < area.minZ
                    || box.maxX > area.maxX || box.maxY > area.maxY || box.maxZ > area.maxZ
                    || targets.stream().anyMatch(box::intersects)) {
                return false;
            }
            targets.add(box);
            for (Variant variant : slot.variants()) {
                if (area.intersects(slot.bounds(variant.source()))) {
                    return false;
                }
            }
        }
        return !slots.isEmpty();
    }

    /** One room belongs to one slot. Every possible draw needs its own landing, not just the preview.
     * 同一房间只归一个槽位，每个可抽中的模板都要有落点，不能只配置当前预览。
     */
    static boolean coversRoom(List<Slot> slots, MapEditConfig.Room room) {
        Slot owner = null;
        for (Slot slot : slots) {
            boolean missing = false;
            boolean used = false;
            for (Variant variant : slot.variants()) {
                Box box = slot.bounds(variant.source());
                if (room.spawnPoints().stream().anyMatch(p -> box.contains(p.pos()))) {
                    used = true;
                } else if (variant.weight() > 0) {
                    missing = true;
                }
            }
            if (used) {
                if (owner != null || missing) {
                    return false;
                }
                owner = slot;
            }
        }
        return true;
    }

    static boolean inWorkshop(List<Slot> slots, MapEditSpawnPoint point) {
        for (Slot slot : slots) {
            for (Variant variant : slot.variants()) {
                if (slot.bounds(variant.source()).contains(point.pos())) {
                    return true;
                }
            }
        }
        return false;
    }
}
