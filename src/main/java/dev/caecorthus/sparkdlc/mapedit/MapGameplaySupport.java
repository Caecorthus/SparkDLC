package dev.caecorthus.sparkdlc.mapedit;

import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtList;

/** Functional support is reported independently from registry/content compatibility. */
public final class MapGameplaySupport {
    private final Map<String, String> facts = new LinkedHashMap<>();

    public void inspectBlock(String id) {
        switch (id) {
            case "noellesroles:transport_point", "noellesroles:scene_statue" -> facts.put("scene_tasks", "integrated");
            case "noellesroles:water_pump" -> facts.put("water_progress", "integrated");
            case "noellesroles:custom_player_plush" -> facts.put("player_plush_skin", "partial");
            case "trainmurdermystery:camera", "trainmurdermystery:security_monitor" -> facts.put("camera_modules", "partial");
            case "noellesroles:laser_strike_center" -> facts.put("laser_sequence", "partial");
            case "starrailexpress:block_display_block", "starrailexpress:text_display_block" -> facts.put("display_rendering", "partial");
            default -> { }
        }
    }

    public void inspectBlockEntity(String id, NbtCompound entity) {
        if (!id.equals("starrailexpress:minigame_quest")) return;
        String type = entity.getString("MinigameId");
        facts.put("minigame:" + type, MapTaskConfiguration.MINIGAMES.contains(type) ? "integrated" : "unsupported");
        if (entity.getBoolean("IsSabotageTrigger")) facts.put("sabotage_quests", "memory_match".equals(type) ? "partial" : "unsupported");
    }

    public NbtList report() {
        var result = new NbtList();
        facts.forEach((feature, state) -> {
            var tag = new NbtCompound();
            tag.putString("feature", feature);
            tag.putString("state", state);
            result.add(tag);
        });
        return result;
    }
}
