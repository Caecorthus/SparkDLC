package dev.caecorthus.sparkdlc.client.gamemode.teamfight.refit;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.GunChoice;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.GunSlot;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * The player's refit presets (改枪方案, owner 2026-12-09): named guns with their attachments, kept on this computer in
 * {@code config/sparkdlc/refit_presets.json}, so they follow the player from server to server and the server stores
 * nothing for them. A preset is ids only; whether a server offers its gun and attachments is decided when it is
 * applied (the client reads it against the catalog, the server sanitizes it again). Loaded on first use; every change
 * is written at once, through a temporary file. Client thread.
 * 玩家的改枪方案（所有者 2026-12-09）：带名称的枪及其配件，保存在本机的 {@code config/sparkdlc/refit_presets.json} 中，因此跟随玩家
 * 进入任何服务器，服务端不为它们保存任何东西。方案只记 id；某个服务器是否提供其中的枪与配件，在应用时才决定（客户端依据目录解读，
 * 服务端再次校正）。首次使用时加载；每次修改立即经由临时文件写入。客户端线程。
 */
public final class RefitPresetStore {
    /** At most this many presets. / 方案数量上限。 */
    public static final int MAX_PRESETS = 64;
    /** The longest name. / 名称最大长度。 */
    public static final int MAX_NAME_LENGTH = 24;

    private static final int FORMAT = 1;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private static @Nullable List<Preset> presets;

    private RefitPresetStore() {
    }

    /** One preset. / 一个方案。 */
    public record Preset(String name, GunChoice choice) {
    }

    /** Every preset, in the order they were made. / 全部方案，按创建顺序。 */
    public static List<Preset> all() {
        return Collections.unmodifiableList(loaded());
    }

    /**
     * Saves {@code choice} as {@code name}: a preset of that name for the same gun is replaced in place, otherwise a
     * new one is added at the end. Answers what happened.
     * 把 {@code choice} 保存为 {@code name}：同一把枪已有同名方案时原位替换，否则在末尾新增。返回发生了什么。
     */
    public static SaveResult save(String name, GunChoice choice) {
        List<Preset> list = loaded();
        String trimmed = clampName(name);
        for (int i = 0; i < list.size(); i++) {
            Preset preset = list.get(i);
            if (preset.name().equals(trimmed) && preset.choice().gunId().equals(choice.gunId())) {
                list.set(i, new Preset(trimmed, choice));
                write(list);
                return SaveResult.REPLACED;
            }
        }
        if (list.size() >= MAX_PRESETS) {
            return SaveResult.FULL;
        }
        list.add(new Preset(trimmed, choice));
        write(list);
        return SaveResult.ADDED;
    }

    /** What {@link #save} did. / {@link #save} 的结果。 */
    public enum SaveResult {
        ADDED,
        REPLACED,
        FULL
    }

    /** Removes {@code preset}, compared by value. / 删除 {@code preset}，按值比较。 */
    public static void remove(Preset preset) {
        List<Preset> list = loaded();
        if (list.remove(preset)) {
            write(list);
        }
    }

    /** The name cut to {@link #MAX_NAME_LENGTH}, without surrounding spaces. / 去掉首尾空白并截到 {@link #MAX_NAME_LENGTH}。 */
    public static String clampName(String name) {
        String trimmed = name.strip();
        return trimmed.length() > MAX_NAME_LENGTH ? trimmed.substring(0, MAX_NAME_LENGTH).strip() : trimmed;
    }

    private static List<Preset> loaded() {
        if (presets == null) {
            presets = read();
        }
        return presets;
    }

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve(SparkDLC.MOD_ID).resolve("refit_presets.json");
    }

    private static List<Preset> read() {
        List<Preset> list = new ArrayList<>();
        Path file = file();
        if (!Files.isRegularFile(file)) {
            return list;
        }
        try {
            JsonElement root = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8));
            JsonArray entries = root.isJsonObject() && root.getAsJsonObject().get("presets") instanceof JsonArray array
                    ? array : new JsonArray();
            for (JsonElement element : entries) {
                Preset preset = element.isJsonObject() ? parse(element.getAsJsonObject()) : null;
                if (preset != null && list.size() < MAX_PRESETS) {
                    list.add(preset);
                }
            }
        } catch (IOException | RuntimeException failure) {
            // Kept beside as .bak before the next change writes over it, so nothing is lost for good.
            // 在下一次修改覆盖之前，先在旁边另存为 .bak，因此不会永久丢失。
            SparkDLC.LOGGER.warn("Could not read refit presets from {}; kept as .bak", file, failure);
            try {
                Files.copy(file, file.resolveSibling(file.getFileName() + ".bak"),
                        StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException backupFailure) {
                SparkDLC.LOGGER.warn("Could not back up {}", file, backupFailure);
            }
        }
        return list;
    }

    private static @Nullable Preset parse(JsonObject entry) {
        if (!(entry.get("name") instanceof JsonElement name) || !name.isJsonPrimitive()
                || !(entry.get("gun") instanceof JsonElement gun) || !gun.isJsonPrimitive()) {
            return null;
        }
        Identifier gunId = Identifier.tryParse(gun.getAsString());
        if (gunId == null) {
            return null;
        }
        Map<GunSlot, Identifier> attachments = new EnumMap<>(GunSlot.class);
        if (entry.get("attachments") instanceof JsonObject slots) {
            for (Map.Entry<String, JsonElement> slotEntry : slots.entrySet()) {
                GunSlot slot = GunSlot.byName(slotEntry.getKey());
                Identifier id = slotEntry.getValue().isJsonPrimitive()
                        ? Identifier.tryParse(slotEntry.getValue().getAsString()) : null;
                if (slot != null && id != null) {
                    attachments.put(slot, id);
                }
            }
        }
        String clamped = clampName(name.getAsString());
        return clamped.isEmpty() ? null : new Preset(clamped, new GunChoice(gunId, attachments));
    }

    private static void write(List<Preset> list) {
        JsonObject root = new JsonObject();
        root.addProperty("format", FORMAT);
        JsonArray entries = new JsonArray();
        for (Preset preset : list) {
            JsonObject entry = new JsonObject();
            entry.addProperty("name", preset.name());
            entry.addProperty("gun", preset.choice().gunId().toString());
            JsonObject slots = new JsonObject();
            preset.choice().attachments().forEach((slot, id) -> slots.addProperty(slot.name(), id.toString()));
            entry.add("attachments", slots);
            entries.add(entry);
        }
        root.add("presets", entries);
        Path file = file();
        try {
            Files.createDirectories(file.getParent());
            Path temp = file.resolveSibling(file.getFileName() + ".tmp");
            Files.writeString(temp, GSON.toJson(root), StandardCharsets.UTF_8);
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException failure) {
            SparkDLC.LOGGER.warn("Could not write refit presets to {}", file, failure);
        }
    }
}
