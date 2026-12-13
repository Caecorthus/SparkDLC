package dev.caecorthus.sparkdlc.client.codex.roles;

import dev.caecorthus.sparkdlc.SparkDLC;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.minecraft.text.Text;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 身份目录（全动态，不依赖打包好的静态表）：
 * <ol>
 *   <li><b>运行时</b>：反射 {@code WatheRoles.ROLES}，拿到所有已注册身份（wathe 本体 + 任何 DLC/附属注册的）；</li>
 *   <li><b>资源扫描</b>：扫所有已加载模组的 {@code assets/<ns>/lang/*.json}，补齐语言文件里存在、
 *       但运行时表里没有的身份。</li>
 * </ol>
 * 30 秒自动重建一次，打开界面时也会重建。
 */
public final class RoleCatalog {

    /** faction / role 只有运行时读到的身份才有；扫描兜底时为空（只能按阵营粗过滤）。 */
    public record Entry(String name, String id, String ns, String faction, Object role) {
        public Entry(String name, String id, String ns) {
            this(name, id, ns, "", null);
        }

        public Entry(String name, String id, String ns, String faction) {
            this(name, id, ns, faction, null);
        }
    }

    private static Map<String, Entry> scanned;
    private static List<Entry> cached;
    private static long cachedAt;
    private static int runtimeSize;

    public static String lastError = "";

    public static int runtimeCount() {
        return runtimeSize;
    }

    private static java.util.Map<String, String> factionTable;

    /** 静态阵营表（离线从各模组 role 包名 + 角色类提取），用于运行时注册表还没填充时。 */
    private static synchronized String staticFaction(String ns, String id) {
        if (factionTable == null) {
            factionTable = new java.util.HashMap<>();
            try (var in = RoleCatalog.class.getResourceAsStream("/assets/sparkdlc/codex/role_factions.json")) {
                if (in != null) {
                    var reader = new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8);
                    com.google.gson.JsonObject obj = com.google.gson.JsonParser.parseReader(reader).getAsJsonObject();
                    for (var entry : obj.entrySet()) {
                        factionTable.put(entry.getKey(), entry.getValue().getAsString());
                    }
                }
            } catch (Throwable t) {
                SparkDLC.LOGGER.warn("读取阵营表失败：{}", t.toString());
            }
        }
        String exact = factionTable.get(ns + ":" + id);
        if (exact != null && !exact.isEmpty()) {
            return exact;
        }
        // 同名不同命名空间：只要全表里该 path 的阵营唯一，就采信
        String found = "";
        for (var entry : factionTable.entrySet()) {
            String key = entry.getKey();
            if (key.endsWith(":" + id)) {
                if (found.isEmpty()) {
                    found = entry.getValue();
                } else if (!found.equals(entry.getValue())) {
                    found = "";
                    break;
                }
            }
        }
        if (!found.isEmpty()) {
            return found;
        }
        // 最后按 id 名称兜底
        String lower = id == null ? "" : id.toLowerCase(java.util.Locale.ROOT);
        if (lower.contains("killer")) {
            return "KILLER";
        }
        if (lower.contains("neutral") || lower.contains("loose_end")) {
            return "NEUTRAL";
        }
        if (lower.contains("civilian") || lower.contains("civil") || lower.contains("vigilante")
                || lower.contains("veteran")) {
            return "CIVILIAN";
        }
        return "";
    }
    private RoleCatalog() {
    }

    public static synchronized List<Entry> all() {
        if (cached == null || System.currentTimeMillis() - cachedAt > 30_000L) {
            rebuild();
        }
        return cached;
    }

    /** 打开界面时强制重建。 */
    public static synchronized void reload() {
        cached = null;
    }

    private static void rebuild() {
        Map<String, Entry> map = new LinkedHashMap<>();
        List<Entry> runtime = new ArrayList<>();
        readRuntime(runtime);
        runtimeSize = runtime.size();
        for (Entry entry : runtime) {
            map.put(entry.ns() + ":" + entry.id(), entry);
        }
        if (scanned == null) {
            scanned = scanResources();
        }
        for (Map.Entry<String, Entry> entry : scanned.entrySet()) {
            map.putIfAbsent(entry.getKey(), entry.getValue());
        }
        List<Entry> list = new ArrayList<>(map.values());
        list.sort(Comparator.comparing(Entry::ns).thenComparing(Entry::id));
        cached = list;
        cachedAt = System.currentTimeMillis();
        SparkDLC.LOGGER.info("身份目录重建：{} 个（运行时 {}，资源扫描 {}）", list.size(), runtimeSize, scanned.size());
    }

    private static void readRuntime(List<Entry> into) {
        try {
            Class<?> rolesClass = Class.forName("dev.doctor4t.wathe.api.WatheRoles");
            Object value = rolesClass.getField("ROLES").get(null);
            if (!(value instanceof List<?> roles) || roles.isEmpty()) {
                return;
            }
            Method identifier = null;
            for (Class<?> c = roles.get(0).getClass(); c != null; c = c.getSuperclass()) {
                try {
                    identifier = c.getMethod("identifier");
                    break;
                } catch (NoSuchMethodException ignored) {
                    // 往上找
                }
            }
            if (identifier == null) {
                return;
            }
            identifier.setAccessible(true);
            for (Object role : roles) {
                Object id = identifier.invoke(role);
                if (id == null) {
                    continue;
                }
                String path = (String) id.getClass().getMethod("getPath").invoke(id);
                String ns = (String) id.getClass().getMethod("getNamespace").invoke(id);
                String faction = "";
                try {
                    Object f = role.getClass().getMethod("getFaction").invoke(role);
                    faction = f == null ? "" : f.toString();
                } catch (Throwable ignored) {
                    // 没有阵营信息
                }
                into.add(new Entry(zhName(path, ns), path, ns, faction, role));
            }
        } catch (ClassNotFoundException ignored) {
            // 没装 Wathe
        } catch (Throwable t) {
            SparkDLC.LOGGER.warn("读取 Wathe 角色表失败: {}", t.toString());
        }
    }

    private static Map<String, Entry> scanResources() {
        try {
            FabricLoader loader = FabricLoader.getInstance();
            List<Path> roots = new ArrayList<>();
            Set<String> modIds = new LinkedHashSet<>();
            for (ModContainer mod : loader.getAllMods()) {
                modIds.add(mod.getMetadata().getId().toLowerCase(java.util.Locale.ROOT));
                roots.addAll(mod.getRootPaths());
            }
            List<RoleScanner.Entry> entries = RoleScanner.scan(roots, modIds);
            Map<String, Entry> map = new LinkedHashMap<>();
            for (RoleScanner.Entry entry : entries) {
                map.put(entry.ns() + ":" + entry.id(), new Entry(entry.name(), entry.id(), entry.ns(), staticFaction(entry.ns(), entry.id()), null));
            }
            SparkDLC.LOGGER.info("资源扫描完成：{} 个身份（{} 个模组根目录）", map.size(), roots.size());
            return map;
        } catch (Throwable t) {
            SparkDLC.LOGGER.warn("扫描模组语言文件失败: {}", t.toString());
            return Map.of();
        }
    }

    private static String zhName(String path, String ns) {
        String key = "announcement.role." + path;
        String translated = Text.translatable(key).getString();
        if (!translated.equals(key)) {
            return translated;
        }
        String nsKey = "announcement.role." + ns + "." + path;
        String namespaced = Text.translatable(nsKey).getString();
        return namespaced.equals(nsKey) ? path : namespaced;
    }
}
