package dev.caecorthus.sparkdlc.mapedit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.nbt.NbtCompound;
import org.junit.jupiter.api.Test;

class MapPlayerSettingsTest {
    @Test
    void absentSettingsReadAsOne() {
        NbtCompound root = new NbtCompound();
        assertEquals(1.0, MapPlayerSettings.get(root, MapPlayerSettings.Field.MOVE_SPEED));
        assertEquals(1.0, MapPlayerSettings.get(root, MapPlayerSettings.Field.MAX_STAMINA));
        assertTrue(MapPlayerSettings.validate(root).isEmpty());
    }

    @Test
    void writingOneRemovesTheLeafAndSubtree() {
        NbtCompound root = new NbtCompound();
        MapPlayerSettings.set(root, MapPlayerSettings.Field.MAX_STAMINA, 3.0);
        assertEquals(3.0, MapPlayerSettings.get(root, MapPlayerSettings.Field.MAX_STAMINA));
        MapPlayerSettings.set(root, MapPlayerSettings.Field.MAX_STAMINA, 1.0);
        assertFalse(root.getCompound("MapConfiguration").contains(MapPlayerSettings.KEY));
    }

    @Test
    void writesOutsideTheRangeAreRefusedAndCorruptLeavesFailValidation() {
        NbtCompound root = new NbtCompound();
        assertThrows(IllegalArgumentException.class, () -> MapPlayerSettings.set(root, MapPlayerSettings.Field.MOVE_SPEED, 0.0));
        assertThrows(IllegalArgumentException.class, () -> MapPlayerSettings.set(root, MapPlayerSettings.Field.MOVE_SPEED, Double.NaN));
        MapPlayerSettings.set(root, MapPlayerSettings.Field.MOVE_SPEED, 1.5);
        root.getCompound("MapConfiguration").getCompound(MapPlayerSettings.KEY).putDouble("max_stamina", 50.0);
        assertEquals(1, MapPlayerSettings.validate(root).size());
        assertEquals(MapPlayerSettings.Field.MAX_STAMINA.max, MapPlayerSettings.get(root, MapPlayerSettings.Field.MAX_STAMINA));
        root.getCompound("MapConfiguration").getCompound(MapPlayerSettings.KEY).putString("move_speed", "fast");
        assertEquals(1.0, MapPlayerSettings.get(root, MapPlayerSettings.Field.MOVE_SPEED));
        assertEquals(2, MapPlayerSettings.validate(root).size());
    }

    @Test
    void mergeKeepsTheUsersChangedLeafAndTheServersOtherLeaf() {
        NbtCompound base = new NbtCompound();
        NbtCompound theirs = base.copy();
        MapPlayerSettings.set(theirs, MapPlayerSettings.Field.MOVE_SPEED, 2.0);
        NbtCompound mine = base.copy();
        MapPlayerSettings.set(mine, MapPlayerSettings.Field.MAX_STAMINA, 0.5);
        NbtCompound merged = MapPlayerSettings.mergeFields(base, theirs, mine);
        assertEquals(2.0, MapPlayerSettings.get(merged, MapPlayerSettings.Field.MOVE_SPEED));
        assertEquals(0.5, MapPlayerSettings.get(merged, MapPlayerSettings.Field.MAX_STAMINA));

        NbtCompound reset = merged.copy();
        MapPlayerSettings.set(reset, MapPlayerSettings.Field.MAX_STAMINA, 1.0);
        NbtCompound mergedReset = MapPlayerSettings.mergeFields(merged, merged, reset);
        assertEquals(1.0, MapPlayerSettings.get(mergedReset, MapPlayerSettings.Field.MAX_STAMINA));
        assertEquals(2.0, MapPlayerSettings.get(mergedReset, MapPlayerSettings.Field.MOVE_SPEED));
    }
}
