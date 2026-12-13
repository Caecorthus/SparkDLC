package dev.caecorthus.sparkdlc.client.codex.roles;

import dev.caecorthus.sparkdlc.SparkDLC;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

/**
 * 从各模组的攻略书资源里读「词条 → 归属身份」的对应关系：
 * {@code assets/<ns>/guidebook/traits/**.json} 里的 {@code entries[].ownerRoleIds}。
 *
 * <p>这是模组作者自己写的数据，比按阵营猜要准：例如
 * {@code sparkdlc:herculean_strength} 的 ownerRoleIds 就是 {@code ["wathe:killer"]}。</p>
 *
 * <p>{@code ownerRoleIds} 为空的词条视为「通用词条」，任何身份都可能拿到，排在后面。</p>
 */
public final class RoleTraits {

    public record Trait(String id, String name, List<String> owners, boolean universal) {
    }

    private static List<Trait> cached;
    private static long cachedAt;

    private RoleTraits() {
    }

    public static synchronized void reload() {
        cached = null;
    }

    public static synchronized List<Trait> all() {
        if (cached != null && System.currentTimeMillis() - cachedAt < 30_000L) {
            return cached;
        }
        List<Trait> list = scan();
        list.sort(Comparator.comparing(Trait::id));
        cached = list;
        cachedAt = System.currentTimeMillis();
        SparkDLC.LOGGER.info("攻略书词条：{} 个（其中通用 {}）", list.size(),
                list.stream().filter(Trait::universal).count());
        return list;
    }

    /** 攻略书里的四个词条分组（全局 / 好人 / 警类 / 杀手），与游戏内指南一致。 */
    public enum Group { GLOBAL, CIVILIAN, POLICE, KILLER, SPECIFIC }

    public static Group groupOf(Trait trait) {
        if (trait.universal()) {
            return Group.GLOBAL;
        }
        for (String owner : trait.owners()) {
            if (owner.endsWith(":civilian")) {
                return Group.CIVILIAN;
            }
            if (owner.endsWith(":killer")) {
                return Group.KILLER;
            }
            if (owner.endsWith(":vigilante") || owner.endsWith(":veteran")) {
                return Group.POLICE;
            }
        }
        return Group.SPECIFIC;
    }

    /**
     * 按阵营规则挑词条：
     * <ul>
     *   <li>普通好人：通用 + 小丑/内鬼/背水一战</li>
     *   <li>义警：通用 + 义警专属 + 小丑/内鬼/背水一战</li>
     *   <li>中立：通用</li>
     *   <li>杀手：通用 + 杀手专属</li>
     * </ul>
     * 另外任何身份自己名下的词条永远显示。
     */
    /** 警职身份（来自 sparkdlc 的 PoliceRoles 注册表），这些身份能拿警类词条。 */
    private static java.util.Set<String> policeRoles;

    /** 警类里需要枪械的那几条；老兵拿不到（PoliceRoleCategory#canReceiveGunPoliceTraits）。 */
    private static final java.util.Set<String> GUN_POLICE = java.util.Set.of(
            "sparkdlc:marksman", "sparkdlc:fast_reload", "sparkdlc:heavy_artillery", "sparkdlc:niko");

    /** 只有老兵能拿的两条。 */
    private static final java.util.Set<String> VETERAN_ONLY = java.util.Set.of(
            "sparkdlc:well_trained", "sparkdlc:going_dark");

    /** 这两个身份拿不到 Niko（PoliceRoleCategory#canReceiveNikoTrait）。 */
    private static final java.util.Set<String> NO_NIKO = java.util.Set.of("sparkdlc:usec", "sparkdlc:savior");

    private static synchronized boolean isPoliceRole(String roleKey) {
        if (policeRoles == null) {
            policeRoles = new java.util.LinkedHashSet<>();
            try (var in = RoleTraits.class.getResourceAsStream("/assets/sparkdlc/codex/police_roles.json")) {
                if (in != null) {
                    var reader = new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8);
                    var arr = com.google.gson.JsonParser.parseReader(reader).getAsJsonArray();
                    for (var element : arr) {
                        policeRoles.add(element.getAsString());
                    }
                }
            } catch (Throwable ignored) {
                // 读不到就没有警职加成
            }
        }
        return policeRoles.contains(roleKey);
    }
    /**
     * 按攻略书分组挑词条（与游戏内「Spark DLC 指南」的分类一一对应）：
     * <ul>
     *   <li>好人阵营：全局词条 14 + 好人词条 12；义警额外加警类词条 6</li>
     *   <li>杀手阵营：全局词条 14 + 杀手词条 18</li>
     *   <li>中立 / 魔女 / 嘉豪 / 其他：只有全局词条 14</li>
     * </ul>
     * 身份自己名下的词条永远显示（排在前面）。
     */
    public static List<Trait> forRules(String roleKey, String faction, boolean policeHint) {
        String f = faction == null ? "" : faction.toUpperCase(java.util.Locale.ROOT);
        boolean killer = f.contains("KILLER");
        boolean civilian = f.contains("CIVILIAN") || f.contains("INNOCENT");
        boolean veteran = roleKey.endsWith(":veteran");
        boolean police = civilian && (policeHint || isPoliceRole(roleKey));
        boolean noNiko = NO_NIKO.contains(roleKey);

        List<Trait> own = new ArrayList<>();
        List<Trait> group = new ArrayList<>();
        List<Trait> global = new ArrayList<>();
        for (Trait trait : all()) {
            String id = trait.id();
            if (trait.owners().contains(roleKey)) {
                own.add(trait);
                continue;
            }
            Group g = groupOf(trait);
            switch (g) {
                case GLOBAL -> global.add(trait);
                case KILLER -> {
                    if (killer) {
                        group.add(trait);
                    }
                }
                case CIVILIAN -> {
                    if (civilian) {
                        group.add(trait);
                    }
                }
                case POLICE -> {
                    // 警职：枪械类警词条（老兵拿不到）；老兵：只有那两条老兵词条
                    if (veteran) {
                        if (VETERAN_ONLY.contains(id)) {
                            group.add(trait);
                        }
                    } else if (police && GUN_POLICE.contains(id)) {
                        if (!(noNiko && id.endsWith(":niko"))) {
                            group.add(trait);
                        }
                    }
                }
                default -> {
                    // 具体身份专属，只有那个身份才显示
                }
            }
        }
        own.addAll(group);
        own.addAll(global);
        return own;
    }
    /**
     * 该身份可用的词条：身份专属 → 所属阵营的若干基础身份（平民含义警/老兵，杀手，中立）→ 通用。
     */
    public static List<Trait> forRole(String roleKey, java.util.Collection<String> baseRoles) {
        List<Trait> own = new ArrayList<>();
        List<Trait> faction = new ArrayList<>();
        List<Trait> universal = new ArrayList<>();
        for (Trait trait : all()) {
            if (trait.universal()) {
                universal.add(trait);
            } else if (trait.owners().contains(roleKey)) {
                own.add(trait);
            } else if (baseRoles != null && trait.owners().stream().anyMatch(baseRoles::contains)) {
                faction.add(trait);
            }
        }
        own.addAll(faction);
        own.addAll(universal);
        return own;
    }

    public static List<Trait> forRole(String roleKey, String baseRoleKey) {
        return forRole(roleKey, baseRoleKey == null ? null : List.of(baseRoleKey));
    }

    /** 阵营未知时的兜底：把各阵营基础身份的词条都列出来（前端加 [平]/[杀] 之类的标签）。 */
    public static List<Trait> forUnknownFaction(String roleKey) {
        java.util.Set<String> bases = java.util.Set.of(
                "wathe:civilian", "wathe:killer", "wathe:vigilante", "wathe:veteran", "wathe:loose_end");
        List<Trait> own = new ArrayList<>();
        List<Trait> faction = new ArrayList<>();
        List<Trait> universal = new ArrayList<>();
        for (Trait trait : all()) {
            if (trait.universal()) {
                universal.add(trait);
            } else if (trait.owners().contains(roleKey)) {
                own.add(trait);
            } else if (trait.owners().stream().anyMatch(bases::contains)) {
                faction.add(trait);
            }
        }
        own.addAll(faction);
        own.addAll(universal);
        return own;
    }

    /** 词条所属阵营的短标签：平 / 杀 / 义 / 老 / 通。 */
    public static String groupTag(Trait trait) {
        if (trait.universal()) {
            return "通";
        }
        for (String owner : trait.owners()) {
            if (owner.endsWith(":civilian")) {
                return "平";
            }
            if (owner.endsWith(":killer")) {
                return "杀";
            }
            if (owner.endsWith(":vigilante")) {
                return "义";
            }
            if (owner.endsWith(":veteran")) {
                return "老";
            }
            if (owner.endsWith(":loose_end")) {
                return "中";
            }
        }
        return "专";
    }

    public static List<Trait> forRole(String roleKey) {
        return forRole(roleKey, (java.util.Collection<String>) null);
    }

    private static List<Trait> scan() {
        Map<String, Trait> found = new LinkedHashMap<>();
        try {
            FabricLoader loader = FabricLoader.getInstance();
            List<Path> roots = new ArrayList<>();
            for (ModContainer mod : loader.getAllMods()) {
                roots.addAll(mod.getRootPaths());
            }
            for (Path root : roots) {
                Path assets = root.resolve("assets");
                if (!Files.isDirectory(assets)) {
                    continue;
                }
                try (Stream<Path> namespaces = Files.list(assets)) {
                    for (Path nsDir : namespaces.toList()) {
                        Path guidebook = nsDir.resolve("guidebook").resolve("traits");
                        if (!Files.isDirectory(guidebook)) {
                            continue;
                        }
                        try (Stream<Path> files = Files.walk(guidebook, 6)) {
                            for (Path file : files.toList()) {
                                if (!file.toString().endsWith(".json")) {
                                    continue;
                                }
                                readFile(file, found);
                            }
                        }
                    }
                }
            }
        } catch (Throwable t) {
            SparkDLC.LOGGER.warn("读取攻略书词条失败：{}", t.toString());
        }
        return new ArrayList<>(found.values());
    }

    private static void readFile(Path file, Map<String, Trait> out) {
        try (Reader reader = new InputStreamReader(Files.newInputStream(file), StandardCharsets.UTF_8)) {
            JsonElement root = JsonParser.parseReader(reader);
            if (!root.isJsonObject()) {
                return;
            }
            JsonElement entries = root.getAsJsonObject().get("entries");
            if (entries == null || !entries.isJsonArray()) {
                return;
            }
            JsonArray array = entries.getAsJsonArray();
            for (JsonElement element : array) {
                if (!element.isJsonObject()) {
                    continue;
                }
                JsonObject entry = element.getAsJsonObject();
                String id = str(entry, "id");
                if (id == null || !id.contains(":")) {
                    continue;
                }
                List<String> owners = new ArrayList<>();
                JsonElement ownerIds = entry.get("ownerRoleIds");
                if (ownerIds != null && ownerIds.isJsonArray()) {
                    for (JsonElement owner : ownerIds.getAsJsonArray()) {
                        owners.add(owner.getAsString());
                    }
                }
                String name = nameOf(id, str(entry, "nameKey"));
                out.putIfAbsent(id, new Trait(id, name, owners, owners.isEmpty()));
            }
        } catch (Throwable ignored) {
            // 坏 json 跳过
        }
    }

    private static String str(JsonObject object, String key) {
        JsonElement element = object.get(key);
        return element != null && element.isJsonPrimitive() ? element.getAsString() : null;
    }

    private static String nameOf(String id, String nameKey) {
        Identifier identifier = Identifier.tryParse(id);
        String ns = identifier == null ? "" : identifier.getNamespace();
        String path = identifier == null ? id : identifier.getPath();
        String[] keys = new String[]{
                nameKey,
                "trait." + ns + "." + path + ".name",
                "trait." + path + ".name"
        };
        for (String key : keys) {
            if (key == null) {
                continue;
            }
            String translated = Text.translatable(key).getString();
            if (!translated.equals(key)) {
                return translated;
            }
        }
        return path.toLowerCase(Locale.ROOT);
    }
}
