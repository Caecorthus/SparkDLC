package dev.caecorthus.sparkdlc.round.mapreset.slime;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.entity.Entity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtHelper;
import net.minecraft.nbt.NbtList;
import net.minecraft.registry.Registries;
import org.jetbrains.annotations.Nullable;

/**
 * Entity NBT capture and merge helpers for the Slime map snapshot.
 *
 * <p>Vanilla's save pipeline silently drops non-persistent entities through
 * {@link Entity#saveSelfNbt}; the snapshot instead uses {@link Entity#writeNbt} directly so
 * every loaded non-player entity survives. Two gaps of the raw {@code writeNbt} output are
 * repaired here: the entity type {@code id} is forced in (plain {@code writeNbt} omits it),
 * and the {@code Passengers} list is rewritten recursively to skip players — the stock
 * recursion would embed full player payloads into the template, which must never happen.
 *
 * <p>Everything the entity already wrote (custom mod fields, UUID, leashes, vehicles'
 * remaining data) is left byte-identical; players are the only thing ever removed.
 */
final class SlimeEntityCapture {

    static final String ENTITIES_KEY = "Entities";
    static final String POSITION_KEY = "Position";
    static final String PASSENGERS_KEY = "Passengers";
    static final String UUID_KEY = "UUID";
    static final String ID_KEY = "id";

    private SlimeEntityCapture() {
    }

    /** An entity is a capture root when it is not a player and no non-player vehicle will carry it. */
    static boolean isCaptureRoot(Entity entity) {
        if (entity.isPlayer()) {
            return false;
        }
        Entity vehicle = entity.getVehicle();
        return vehicle == null || vehicle.isPlayer();
    }

    /**
     * Writes one entity exactly as {@link Entity#writeNbt} does, then forces the type id and
     * replaces the passenger list with a player-free recursive version.
     */
    static NbtCompound writeEntity(Entity entity) {
        NbtCompound nbt = entity.writeNbt(new NbtCompound());
        nbt.putString(ID_KEY, Registries.ENTITY_TYPE.getId(entity.getType()).toString());
        rewritePassengers(nbt, entity);
        return nbt;
    }

    /** Rewrites the {@code Passengers} key of {@code nbt} recursively, skipping players entirely. */
    private static void rewritePassengers(NbtCompound nbt, Entity entity) {
        List<Entity> passengers = entity.getPassengerList();
        if (passengers.isEmpty()) {
            nbt.remove(PASSENGERS_KEY);
            return;
        }
        NbtList list = new NbtList();
        for (Entity passenger : passengers) {
            if (passenger.isPlayer()) {
                continue;
            }
            list.add(writeEntity(passenger));
        }
        if (list.isEmpty()) {
            nbt.remove(PASSENGERS_KEY);
        } else {
            nbt.put(PASSENGERS_KEY, list);
        }
    }

    /**
     * Merges captured live entities into the on-disk entity chunk record.
     *
     * <p>The disk record is the authoritative native NBT and is preserved as-is except that
     * entries whose UUID matches a captured entity are replaced by the captured version —
     * those chunks were loaded at capture time and their live state is newer than the flush.
     * Disk entries for entities that are not currently loaded stay untouched. When no disk
     * record exists, a minimal native entity-chunk record is synthesized using the same schema
     * vanilla's EntityChunkDataAccess writes: {@code Position} int array {@code [x, z]},
     * {@code Entities} list and {@code DataVersion}.
     *
     * @param disk        the native entity chunk NBT, or null when the chunk has no record
     * @param captured    entity NBTs captured live, already shaped by {@link #writeEntity}
     * @param dataVersion the save version to stamp on synthesized records
     * @return the merged compound; the input disk compound is never mutated
     */
    static NbtCompound mergeEntitiesChunk(@Nullable NbtCompound disk, List<NbtCompound> captured,
            int dataVersion, int chunkX, int chunkZ) {
        NbtCompound result = disk != null ? disk.copy() : synthesizeEntityChunk(dataVersion, chunkX, chunkZ);
        NbtList entities;
        if (result.contains(ENTITIES_KEY, NbtElement.LIST_TYPE)) {
            entities = result.getList(ENTITIES_KEY, NbtElement.COMPOUND_TYPE).copy();
        } else {
            entities = new NbtList();
        }

        List<int[]> capturedUuids = new ArrayList<>();
        for (NbtCompound entity : captured) {
            int[] uuid = uuidOf(entity);
            if (uuid != null) {
                capturedUuids.add(uuid);
            }
        }
        NbtList merged = new NbtList();
        for (int i = 0; i < entities.size(); i++) {
            NbtElement element = entities.get(i);
            if (element instanceof NbtCompound compound) {
                int[] uuid = uuidOf(compound);
                if (uuid != null && capturedUuids.stream().anyMatch(candidate -> Arrays.equals(candidate, uuid))) {
                    continue; // replaced by the captured live version below
                }
            }
            merged.add(element);
        }
        for (NbtCompound entity : captured) {
            merged.add(entity.copy());
        }
        result.put(ENTITIES_KEY, merged);
        return result;
    }

    /** Minimal native entity-chunk schema, matching what vanilla writes for loaded entity chunks. */
    private static NbtCompound synthesizeEntityChunk(int dataVersion, int chunkX, int chunkZ) {
        NbtCompound tag = new NbtCompound();
        tag.putIntArray(POSITION_KEY, new int[]{chunkX, chunkZ});
        NbtHelper.putDataVersion(tag, dataVersion);
        return tag;
    }

    /** Entity UUIDs are stored as a four-int array; anything else means the record cannot be deduped. */
    private static int @Nullable [] uuidOf(NbtCompound entity) {
        if (!entity.contains(UUID_KEY, NbtElement.INT_ARRAY_TYPE)) {
            return null;
        }
        int[] uuid = entity.getIntArray(UUID_KEY);
        return uuid.length == 4 ? uuid : null;
    }
}
