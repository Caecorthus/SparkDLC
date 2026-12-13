package dev.caecorthus.sparkdlc.client.codex.roles;

import dev.caecorthus.sparkdlc.SparkDLC;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.util.Identifier;

import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 词条互斥表。
 *
 * <p>数据两路合并：</p>
 * <ol>
 *   <li>打包的 {@code assets/sparkdlc/codex/trait_conflicts.json} —— 从
 *       {@code Trait#incompatibleTraits()} 的字节码里提取（双向对称）；</li>
 *   <li>运行时反射补全：读已注册 trait 的 {@code incompatibleTraits()}。</li>
 * </ol>
 */
public final class TraitConflicts {

    private static final Map<String, Set<String>> MAP = new LinkedHashMap<>();
    private static boolean loaded;

    private TraitConflicts() {
    }

    public static synchronized void load() {
        if (loaded) {
            return;
        }
        loaded = true;
        readResource();
        readRuntime();
        SparkDLC.LOGGER.info("互斥表：{} 条词条有互斥关系", MAP.size());
    }

    public static Set<String> of(String traitId) {
        load();
        return MAP.getOrDefault(traitId, Set.of());
    }

    /** 选中的词条集合里，和 {@code traitId} 冲突的那些（返回可读 id）。 */
    public static List<String> conflictsWith(Set<String> selectedFullIds, String traitId) {
        Set<String> conflicts = of(traitId);
        List<String> out = new ArrayList<>();
        for (String selected : selectedFullIds) {
            if (selected.equals(traitId)) {
                continue;
            }
            if (conflicts.contains(selected) || of(selected).contains(traitId)) {
                out.add(selected);
            }
        }
        return out;
    }

    private static void add(String a, String b) {
        MAP.computeIfAbsent(a, k -> new LinkedHashSet<>()).add(b);
        MAP.computeIfAbsent(b, k -> new LinkedHashSet<>()).add(a);
    }

    private static void readResource() {
        try (var in = TraitConflicts.class.getResourceAsStream("/assets/sparkdlc/codex/trait_conflicts.json")) {
            if (in == null) {
                return;
            }
            Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8);
            JsonElement root = JsonParser.parseReader(reader);
            if (!root.isJsonObject()) {
                return;
            }
            JsonObject object = root.getAsJsonObject();
            for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
                if (entry.getKey().startsWith("_") || !entry.getValue().isJsonArray()) {
                    continue;
                }
                for (JsonElement other : entry.getValue().getAsJsonArray()) {
                    add(entry.getKey(), other.getAsString());
                }
            }
        } catch (Throwable t) {
            SparkDLC.LOGGER.warn("读取互斥表失败：{}", t.toString());
        }
    }

    private static void readRuntime() {
        for (String className : new String[]{
                "dev.caecorthus.sparkdlc.trait.api.TraitRegistry",
                "dev.caecorthus.sparktraits.api.TraitRegistry"}) {
            try {
                Class<?> registry = Class.forName(className);
                Object values = registry.getMethod("values").invoke(null);
                if (!(values instanceof Iterable<?> iterable)) {
                    continue;
                }
                for (Object trait : iterable) {
                    Identifier id = (Identifier) trait.getClass().getMethod("id").invoke(trait);
                    Object incompatible = trait.getClass().getMethod("incompatibleTraits").invoke(trait);
                    if (id == null || !(incompatible instanceof Iterable<?> others)) {
                        continue;
                    }
                    for (Object other : others) {
                        String otherId = other.toString();
                        add(id.toString(), otherId);
                    }
                }
            } catch (ClassNotFoundException ignored) {
                // 下一个
            } catch (Throwable ignored) {
                // 部分 trait 不实现该方法
            }
        }
    }
}
