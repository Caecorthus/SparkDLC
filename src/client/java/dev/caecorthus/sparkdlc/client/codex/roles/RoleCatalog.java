package dev.caecorthus.sparkdlc.client.codex.roles;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * The role catalogue of the codex: every role in Wathe's live registry ({@link WatheRoles#ROLES}: Wathe, this mod and
 * any addon that registers one), so a new role shows up without a rebuild. Only when that registry is empty does the
 * catalogue fall back to the {@code announcement.role.*} keys of the loaded language files, and such rows carry no role
 * and cannot be locked. Rebuilt every 30 s and whenever the screen opens.
 * 图鉴的身份目录：Wathe 运行时注册表（{@link WatheRoles#ROLES}：Wathe 本体、本模组及任何注册身份的附属）里的全部身份，因此新身份
 * 无需重编即可出现。只有该注册表为空时才退回已加载语言文件里的 {@code announcement.role.*} 键，这类条目不携带身份、无法锁定。
 * 每 30 秒以及打开界面时重建。
 */
public final class RoleCatalog {

    /**
     * One role row; {@code role} is null for a language-file fallback row.
     * 一条身份；语言文件兜底条目的 {@code role} 为 null。
     */
    public record Entry(String name, String id, String ns, String faction, @Nullable Role role) {
        public Entry(String name, String id, String ns) {
            this(name, id, ns, "", null);
        }

        public Entry(String name, String id, String ns, String faction) {
            this(name, id, ns, faction, null);
        }

        /**
         * Whether {@code /wathe:forceRole <player> <id>} locks exactly this role: a registered role that is not one of
         * Wathe's special roles (its ForceRoleCommand skips those, the Wraith among them) and the first role with this
         * path, since the command resolves by path alone.
         * {@code /wathe:forceRole <玩家> <id>} 是否恰好锁定这个身份：已注册且不是 Wathe 的特殊身份（其 ForceRoleCommand 会跳过，
         * 冤魂即在其中），并且是同一路径下的第一个身份，因为该命令只按路径解析。
         */
        public boolean forceable() {
            if (role == null || WatheRoles.SPECIAL_ROLES.contains(role)) {
                return false;
            }
            for (Role candidate : WatheRoles.ROLES) {
                if (!WatheRoles.SPECIAL_ROLES.contains(candidate) && candidate.identifier().getPath().equals(id)) {
                    return candidate == role;
                }
            }
            return false;
        }
    }

    private static Map<String, Entry> scanned;
    private static List<Entry> cached;
    private static long cachedAt;
    private static int runtimeSize;

    private static Map<String, String> factionTable;

    private RoleCatalog() {
    }

    public static int runtimeCount() {
        return runtimeSize;
    }

    public static synchronized List<Entry> all() {
        if (cached == null || System.currentTimeMillis() - cachedAt > 30_000L) {
            rebuild();
        }
        return cached;
    }

    /** Forces a rebuild on the next read (the screen opening). / 下次读取时强制重建（打开界面时）。 */
    public static synchronized void reload() {
        cached = null;
    }

    private static void rebuild() {
        Map<String, Entry> map = new LinkedHashMap<>();
        for (Role role : WatheRoles.ROLES) {
            Identifier id = role.identifier();
            String faction = role.getFaction() == null ? "" : role.getFaction().name();
            map.putIfAbsent(id.toString(), new Entry(displayName(id), id.getPath(), id.getNamespace(), faction, role));
        }
        runtimeSize = map.size();
        if (map.isEmpty()) {
            if (scanned == null) {
                scanned = scanResources();
            }
            map.putAll(scanned);
        }
        List<Entry> list = new ArrayList<>(map.values());
        list.sort(Comparator.comparing(Entry::ns).thenComparing(Entry::id));
        cached = list;
        cachedAt = System.currentTimeMillis();
        SparkDLC.LOGGER.debug("Role codex: {} roles ({} registered)", list.size(), runtimeSize);
    }

    private static Map<String, Entry> scanResources() {
        try {
            FabricLoader loader = FabricLoader.getInstance();
            List<Path> roots = new ArrayList<>();
            Set<String> modIds = new LinkedHashSet<>();
            for (ModContainer mod : loader.getAllMods()) {
                modIds.add(mod.getMetadata().getId().toLowerCase(Locale.ROOT));
                roots.addAll(mod.getRootPaths());
            }
            Map<String, Entry> map = new LinkedHashMap<>();
            for (RoleScanner.Entry entry : RoleScanner.scan(roots, modIds)) {
                map.put(entry.ns() + ":" + entry.id(),
                        new Entry(entry.name(), entry.id(), entry.ns(), staticFaction(entry.ns(), entry.id()), null));
            }
            return map;
        } catch (RuntimeException e) {
            SparkDLC.LOGGER.warn("Role codex: scanning the language files failed: {}", e.toString());
            return Map.of();
        }
    }

    /**
     * The packaged faction table, for fallback rows only (registered roles carry their own faction).
     * 打包的阵营表，仅用于兜底条目（已注册身份自带阵营）。
     */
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
            } catch (java.io.IOException | RuntimeException e) {
                SparkDLC.LOGGER.warn("Role codex: reading the faction table failed: {}", e.toString());
            }
        }
        return factionTable.getOrDefault(ns + ":" + id, "");
    }

    /**
     * The role's announcement name: the namespaced key first, then the bare one Wathe's own roles use, else the path.
     * 身份的公告名：先找带命名空间的键，再找 Wathe 自带身份使用的不带命名空间的键，都没有则用路径。
     */
    private static String displayName(Identifier id) {
        String nsKey = "announcement.role." + id.getNamespace() + "." + id.getPath();
        String namespaced = Text.translatable(nsKey).getString();
        if (!namespaced.equals(nsKey)) {
            return namespaced;
        }
        String key = "announcement.role." + id.getPath();
        String translated = Text.translatable(key).getString();
        return translated.equals(key) ? id.getPath() : translated;
    }
}
