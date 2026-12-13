package dev.caecorthus.sparkdlc.client.codex.roles;

import dev.caecorthus.sparkdlc.SparkDLC;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.minecraft.client.MinecraftClient;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 词条目录，支持「按身份」精确过滤。
 *
 * <p>过滤方式优先走 sparktraits/sparkdlc 自己的判定：
 * 反射构造 {@code TraitSelectionContext(null, GameWorldComponent, null, role, Set.of())}，
 * 逐个调用 {@code Trait#canApply(context)} —— 绝大部分词条的 predicate 只看 role / gameComponent，
 * 这样得到的就是这个身份**真正能选到的词条**，而不是整个阵营的集合。</p>
 *
 * <p>拿不到上下文（没装模组/结构变化/抛异常）时退回阵营过滤。</p>
 */
public final class TraitCatalog {

    public record Entry(String name, String id, String ns, String audience, Object handle) {
        public boolean matchesFaction(String faction) {
            if (audience == null || audience.isEmpty() || audience.equals("UNIVERSAL")) {
                return true;
            }
            String f = faction == null ? "" : faction.toUpperCase(Locale.ROOT);
            return switch (audience) {
                case "KILLER_ONLY" -> f.contains("KILLER");
                case "NEUTRAL_ONLY" -> f.contains("NEUTRAL");
                case "INNOCENT_ONLY" -> f.contains("INNOCENT") || f.contains("VIGILANTE")
                        || f.contains("CIVILIAN") || f.isEmpty();
                default -> true;
            };
        }
    }

    private static List<Entry> cached;
    private static long cachedAt;

    private static Method canApplyMethod;
    private static Constructor<?> contextConstructor;
    private static boolean probed;

    private TraitCatalog() {
    }

    public static synchronized void reload() {
        cached = null;
    }

    public static synchronized List<Entry> all() {
        if (cached != null && System.currentTimeMillis() - cachedAt < 30_000L) {
            return cached;
        }
        Map<String, Entry> map = new LinkedHashMap<>();
        readRuntime(map);
        if (map.isEmpty()) {
            readLang(map);
        }
        List<Entry> list = new ArrayList<>(map.values());
        list.sort(Comparator.comparing(Entry::ns).thenComparing(Entry::id));
        cached = list;
        cachedAt = System.currentTimeMillis();
        SparkDLC.LOGGER.info("词条目录：{} 个", list.size());
        return list;
    }

    /** 某个身份能用的词条（精确判定，失败才退回阵营）。 */
    public static List<Entry> forRole(RoleCatalog.Entry role) {
        List<Entry> out = new ArrayList<>();
        Object context = buildContext(role.role());
        for (Entry entry : all()) {
            Boolean applicable = canApply(entry.handle(), context);
            if (applicable == null) {
                if (entry.matchesFaction(role.faction())) {
                    out.add(entry);
                }
            } else if (applicable && !excluded(role.role(), entry)) {
                out.add(entry);
            }
        }
        out.sort(Comparator
                .comparing((Entry e) -> "UNIVERSAL".equals(e.audience()) ? 1 : 0)
                .thenComparing(Entry::name));
        SparkDLC.LOGGER.info("身份 {}（{}）→ {} 条可用词条，判定={}", role.name(), role.faction(), out.size(),
                context == null ? "阵营兜底" : "逐条 canApply");
        return out;
    }

    /** sparkdlc 的 RoleExcludedTraits：某些身份额外禁用某些词条。 */
    private static Method excludeMethod;
    private static boolean excludeProbed;

    private static boolean excluded(Object role, Entry entry) {
        if (role == null) {
            return false;
        }
        if (!excludeProbed) {
            excludeProbed = true;
            try {
                Class<?> clazz = Class.forName("dev.caecorthus.sparkdlc.trait.selection.RoleExcludedTraits");
                excludeMethod = clazz.getMethod("excludes",
                        Class.forName("dev.doctor4t.wathe.api.Role"), Identifier.class);
            } catch (Throwable ignored) {
                excludeMethod = null;
            }
        }
        if (excludeMethod == null) {
            return false;
        }
        try {
            Object result = excludeMethod.invoke(null, role, Identifier.of(entry.ns(), entry.id()));
            return result instanceof Boolean b && b;
        } catch (Throwable t) {
            return false;
        }
    }

    private static Object buildContext(Object role) {
        if (role == null) {
            return null;
        }
        if (!probe()) {
            return null;
        }
        try {
            MinecraftClient client = MinecraftClient.getInstance();
            Object gameComponent = null;
            if (client.world != null) {
                Class<?> clazz = Class.forName("dev.doctor4t.wathe.cca.GameWorldComponent");
                Object key = clazz.getField("KEY").get(null);
                for (Method m : key.getClass().getMethods()) {
                    if (m.getName().equals("get") && m.getParameterCount() == 1
                            && m.getParameterTypes()[0].isAssignableFrom(client.world.getClass())) {
                        gameComponent = m.invoke(key, client.world);
                        break;
                    }
                }
            }
            return contextConstructor.newInstance(null, gameComponent, null, role, Collections.emptySet());
        } catch (Throwable t) {
            return null;
        }
    }

    private static Boolean canApply(Object trait, Object context) {
        if (trait == null || context == null) {
            return null;
        }
        try {
            Object result = canApplyMethod.invoke(trait, context);
            return result instanceof Boolean b ? b : null;
        } catch (Throwable t) {
            return null;
        }
    }

    private static synchronized boolean probe() {
        if (probed) {
            return canApplyMethod != null && contextConstructor != null;
        }
        probed = true;
        for (String pkg : new String[]{
                "dev.caecorthus.sparkdlc.trait.api.",
                "dev.caecorthus.sparktraits.api."}) {
            try {
                Class<?> trait = Class.forName(pkg + "Trait");
                Class<?> context = Class.forName(pkg + "TraitSelectionContext");
                canApplyMethod = trait.getMethod("canApply", context);
                contextConstructor = context.getConstructor(
                        net.minecraft.server.world.ServerWorld.class,
                        Class.forName("dev.doctor4t.wathe.cca.GameWorldComponent"),
                        net.minecraft.server.network.ServerPlayerEntity.class,
                        Class.forName("dev.doctor4t.wathe.api.Role"),
                        Set.class);
                SparkDLC.LOGGER.info("词条按身份判定已启用：{}", pkg);
                return true;
            } catch (Throwable ignored) {
                canApplyMethod = null;
                contextConstructor = null;
            }
        }
        SparkDLC.LOGGER.info("词条精确判定不可用，退回阵营过滤");
        return false;
    }

    private static void readRuntime(Map<String, Entry> map) {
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
                    if (id == null) {
                        continue;
                    }
                    String audience = "";
                    try {
                        Object aud = trait.getClass().getMethod("audience").invoke(trait);
                        audience = aud == null ? "" : aud.toString();
                    } catch (Throwable ignored) {
                        // 无受众信息
                    }
                    String path = id.getPath();
                    String ns = id.getNamespace();
                    map.putIfAbsent(ns + ":" + path,
                            new Entry(nameOf(ns, path), path, ns, audience, trait));
                }
            } catch (ClassNotFoundException ignored) {
                // 下一个
            } catch (Throwable t) {
                SparkDLC.LOGGER.warn("读取词条注册表失败 {}：{}", className, t.toString());
            }
        }
    }

    /** 兜底：扫语言文件里的 {@code trait.<ns>.<id>.name}，此时无法按身份判定。 */
    private static void readLang(Map<String, Entry> map) {
        try {
            FabricLoader loader = FabricLoader.getInstance();
            List<Path> roots = new ArrayList<>();
            Set<String> modIds = new LinkedHashSet<>();
            for (ModContainer mod : loader.getAllMods()) {
                modIds.add(mod.getMetadata().getId().toLowerCase(Locale.ROOT));
                roots.addAll(mod.getRootPaths());
            }
            for (RoleScanner.Entry entry : RoleScanner.scanKeys(roots, modIds, "trait.", ".name")) {
                map.putIfAbsent(entry.ns() + ":" + entry.id(),
                        new Entry(entry.name(), entry.id(), entry.ns(), "", null));
            }
        } catch (Throwable t) {
            SparkDLC.LOGGER.warn("扫描词条语言文件失败：{}", t.toString());
        }
    }

    private static String nameOf(String ns, String path) {
        String key = "trait." + ns + "." + path + ".name";
        String translated = Text.translatable(key).getString();
        if (!translated.equals(key)) {
            return translated;
        }
        String shortKey = "trait." + path + ".name";
        String shortTranslated = Text.translatable(shortKey).getString();
        return shortTranslated.equals(shortKey) ? path : shortTranslated;
    }
}
