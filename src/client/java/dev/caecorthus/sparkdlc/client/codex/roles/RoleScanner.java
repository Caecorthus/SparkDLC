package dev.caecorthus.sparkdlc.client.codex.roles;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

/**
 * 扫描「任何提供 Wathe 身份的模组」的语言文件，动态生成名单。
 *
 * <p>识别规则：任意模组资源里的 {@code assets/<ns>/lang/{zh_cn,en_us}.json} 中
 * 形如 {@code announcement.role.<id>} 或 {@code announcement.role.<otherNs>.<id>} 的键，
 * 都是一个身份。命名空间归属：</p>
 * <ul>
 *   <li>{@code announcement.role.sparkdlc.control_expert} → {@code sparkdlc:control_expert}</li>
 *   <li>{@code announcement.role.control_expert} → 归属当前模组，即 {@code <modid>:control_expert}</li>
 * </ul>
 * <p>纯 JDK + Gson，可在游戏外单测。</p>
 */
public final class RoleScanner {

    private static final String PREFIX = "announcement.role.";

    public record Entry(String name, String id, String ns) {
    }

    private RoleScanner() {
    }

    /**
     * @param roots     资源根目录（可以是普通目录，也可以是 jar 的 zipfs 路径）
     * @param knownMods 已知模组 id，用于判断 {@code announcement.role.a.b} 里的 a 是不是命名空间
     */
    public static List<Entry> scan(List<Path> roots, Set<String> knownMods) {
        Map<String, Entry> found = new LinkedHashMap<>();
        for (Path root : roots) {
            Path assets = root.resolve("assets");
            if (!Files.isDirectory(assets)) {
                continue;
            }
            try (Stream<Path> namespaces = Files.list(assets)) {
                for (Path nsDir : namespaces.toList()) {
                    if (!Files.isDirectory(nsDir)) {
                        continue;
                    }
                    String owner = nsDir.getFileName().toString().toLowerCase(Locale.ROOT);
                    Map<String, String> zh = readLang(nsDir.resolve("lang").resolve("zh_cn.json"));
                    Map<String, String> en = readLang(nsDir.resolve("lang").resolve("en_us.json"));
                    Set<String> keys = new LinkedHashSet<>(zh.keySet());
                    keys.addAll(en.keySet());
                    for (String key : keys) {
                        if (!key.startsWith(PREFIX)) {
                            continue;
                        }
                        String suffix = key.substring(PREFIX.length());
                        String ns = owner;
                        String id = suffix;
                        for (String candidate : knownMods) {
                            if (suffix.startsWith(candidate + ".")) {
                                ns = candidate;
                                id = suffix.substring(candidate.length() + 1);
                                break;
                            }
                        }
                        String name = zh.get(key);
                        if (name == null || name.isBlank()) {
                            name = en.get(key);
                        }
                        if (name == null || name.isBlank()) {
                            continue;
                        }
                        found.putIfAbsent(ns + ":" + id, new Entry(name, id, ns));
                    }
                }
            } catch (Throwable ignored) {
                // 单个模组读不了就跳过
            }
        }
        return new ArrayList<>(found.values());
    }

    /**
     * 通用扫描：把 {@code <keyPrefix><...><keySuffix>} 形式的键收集成条目。
     * 例：prefix="trait." suffix=".name" → {@code trait.sparkdlc.herculean_strength.name}。
     */
    public static List<Entry> scanKeys(List<Path> roots, Set<String> knownMods, String keyPrefix, String keySuffix) {
        Map<String, Entry> found = new LinkedHashMap<>();
        for (Path root : roots) {
            Path assets = root.resolve("assets");
            if (!Files.isDirectory(assets)) {
                continue;
            }
            try (Stream<Path> namespaces = Files.list(assets)) {
                for (Path nsDir : namespaces.toList()) {
                    if (!Files.isDirectory(nsDir)) {
                        continue;
                    }
                    String owner = nsDir.getFileName().toString().toLowerCase(Locale.ROOT);
                    Map<String, String> zh = readLang(nsDir.resolve("lang").resolve("zh_cn.json"));
                    Map<String, String> en = readLang(nsDir.resolve("lang").resolve("en_us.json"));
                    Set<String> keys = new LinkedHashSet<>(zh.keySet());
                    keys.addAll(en.keySet());
                    for (String key : keys) {
                        if (!key.startsWith(keyPrefix) || !key.endsWith(keySuffix)) {
                            continue;
                        }
                        String suffix = key.substring(keyPrefix.length(), key.length() - keySuffix.length());
                        String ns = owner;
                        String id = suffix;
                        for (String candidate : knownMods) {
                            if (suffix.startsWith(candidate + ".")) {
                                ns = candidate;
                                id = suffix.substring(candidate.length() + 1);
                                break;
                            }
                        }
                        String name = zh.get(key);
                        if (name == null || name.isBlank()) {
                            name = en.get(key);
                        }
                        if (name == null || name.isBlank()) {
                            continue;
                        }
                        found.putIfAbsent(ns + ":" + id, new Entry(name, id, ns));
                    }
                }
            } catch (Throwable ignored) {
                // 跳过
            }
        }
        return new ArrayList<>(found.values());
    }

    private static Map<String, String> readLang(Path file) {
        Map<String, String> map = new LinkedHashMap<>();
        if (!Files.isRegularFile(file)) {
            return map;
        }
        try (InputStream in = Files.newInputStream(file);
             Reader reader = new java.io.InputStreamReader(in, StandardCharsets.UTF_8)) {
            JsonElement element = JsonParser.parseReader(reader);
            if (!element.isJsonObject()) {
                return map;
            }
            JsonObject object = element.getAsJsonObject();
            for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
                if (entry.getValue().isJsonPrimitive()) {
                    map.put(entry.getKey(), entry.getValue().getAsString());
                }
            }
        } catch (IOException | RuntimeException ignored) {
            // 坏 json 忽略
        }
        return map;
    }
}
