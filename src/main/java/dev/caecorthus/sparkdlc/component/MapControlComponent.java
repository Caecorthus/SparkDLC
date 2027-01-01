package dev.caecorthus.sparkdlc.component;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtString;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;
import org.ladysnake.cca.api.v3.component.Component;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;

import java.util.Collections;
import java.util.Set;
import java.util.TreeSet;

/**
 * Maps disabled by an administrator, saved with the world and visible in the administrator's map list.
 * 管理员停用的地图随存档保存，仅在管理列表中展示。
 */
public final class MapControlComponent implements Component {
    public static final ComponentKey<MapControlComponent> KEY = ComponentRegistry.getOrCreate(
            SparkDLC.id("map_control"),
            MapControlComponent.class
    );

    private static final String DISABLED_KEY = "Disabled";
    private static final String LEGACY_MAPS_KEY = "LegacyMaps";
    private static final String OPENING_ANIMATION_KEY = "OpeningAnimation";

    // Sorted so the status listing and the saved list keep a stable order.
    // 有序集合，使状态列表与保存的列表顺序稳定。
    private final Set<Identifier> disabled = new TreeSet<>();
    /** Old-style rounds in the current world (no shared lobby, no Slime arenas). / 旧版开局模式（不用公共大厅与 Slime 副本）。 */
    private boolean legacyMaps;
    /** The round-start faction preview (boarding animation) is played. / 是否播放开局阵容展示过场（登车动画）。 */
    private boolean openingAnimation = true;

    public MapControlComponent(Scoreboard scoreboard) {
    }

    public MapControlComponent(Scoreboard scoreboard, @Nullable MinecraftServer server) {
        this(scoreboard);
    }

    public boolean isDisabled(Identifier map) {
        return disabled.contains(map);
    }

    /** Returns whether the state changed. / 返回状态是否发生变化。 */
    public boolean setDisabled(Identifier map, boolean closed) {
        return closed ? disabled.add(map) : disabled.remove(map);
    }

    public Set<Identifier> disabledMaps() {
        return Collections.unmodifiableSet(disabled);
    }

    /** Whether the old round flow (start in the current world) is in force. / 是否启用旧版开局流程（在当前世界直接开局）。 */
    public boolean legacyMaps() {
        return legacyMaps;
    }

    public void setLegacyMaps(boolean legacyMaps) {
        this.legacyMaps = legacyMaps;
    }

    /** Whether the round-start faction preview (boarding animation) is played. / 是否播放开局阵容展示过场（登车动画）。 */
    public boolean openingAnimation() {
        return openingAnimation;
    }

    public void setOpeningAnimation(boolean openingAnimation) {
        this.openingAnimation = openingAnimation;
    }

    @Override
    public void readFromNbt(NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        disabled.clear();
        NbtList list = tag.getList(DISABLED_KEY, NbtElement.STRING_TYPE);
        for (int i = 0; i < list.size(); i++) {
            Identifier map = Identifier.tryParse(list.getString(i));
            if (map != null) {
                disabled.add(map);
            }
        }
        legacyMaps = tag.getBoolean(LEGACY_MAPS_KEY);
        openingAnimation = !tag.contains(OPENING_ANIMATION_KEY) || tag.getBoolean(OPENING_ANIMATION_KEY);
    }

    @Override
    public void writeToNbt(NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        NbtList list = new NbtList();
        for (Identifier map : disabled) {
            list.add(NbtString.of(map.toString()));
        }
        tag.put(DISABLED_KEY, list);
        tag.putBoolean(LEGACY_MAPS_KEY, legacyMaps);
        tag.putBoolean(OPENING_ANIMATION_KEY, openingAnimation);
    }
}
