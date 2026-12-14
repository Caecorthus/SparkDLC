package dev.caecorthus.sparkdlc.client.codex.roles;

import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.trait.api.Trait;
import dev.caecorthus.sparkdlc.trait.api.TraitAudience;
import dev.caecorthus.sparkdlc.trait.api.TraitRegistry;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * The trait catalogue of the codex, read from the trait registry itself, so a trait an addon registers is listed
 * whether or not it ships a guidebook page. For a registered role the offer is exactly what an operator lock can hold
 * ({@link SparkTraitsApi#canLockTraitForRole}: the server's addTrait / forceRole check plus the police gates round start
 * applies), so the codex never builds a lock the server rejects or drops. A fallback row without a role is offered by
 * audience alone.
 * 图鉴的词条目录，直接读取词条注册表，因此附属注册的词条无论是否附带指南页都会列出。对已注册身份，提供的正是管理员锁定能持有的
 * 词条（{@link SparkTraitsApi#canLockTraitForRole}：服务端 addTrait / forceRole 的检查，加上开局施加的警类门槛），因此图鉴不会
 * 拼出服务端会拒绝或丢弃的锁定。没有身份的兜底条目只按受众提供。
 */
public final class TraitCatalog {

    /** One trait row; {@code handle} is null only in the offline demo. / 一条词条；只有离线演示数据的 {@code handle} 为 null。 */
    public record Entry(String name, String id, String ns, String audience, @Nullable Trait handle) {
        public boolean matchesFaction(String faction) {
            if (audience == null || audience.isEmpty() || audience.equals(TraitAudience.UNIVERSAL.name())) {
                return true;
            }
            String f = faction == null ? "" : faction.toUpperCase(Locale.ROOT);
            return switch (audience) {
                case "KILLER_ONLY" -> f.contains("KILLER");
                case "NEUTRAL_ONLY" -> f.contains("NEUTRAL");
                case "INNOCENT_ONLY" -> f.contains("CIVILIAN") || f.isEmpty();
                default -> true;
            };
        }

        /** Whether the trait takes one of the three slots (free traits do not). / 是否占用三个槽位之一（免费词条不占）。 */
        public boolean occupiesSlot() {
            return handle == null || handle.occupiesTraitSlot();
        }

        public String fullId() {
            return ns + ":" + id;
        }
    }

    private TraitCatalog() {
    }

    /** Every registered trait. / 全部已注册词条。 */
    public static List<Entry> all() {
        List<Entry> list = new ArrayList<>();
        for (Trait trait : TraitRegistry.values()) {
            Identifier id = trait.id();
            list.add(new Entry(trait.name().getString(), id.getPath(), id.getNamespace(), trait.audience().name(), trait));
        }
        list.sort(Comparator.comparing(Entry::ns).thenComparing(Entry::id));
        return list;
    }

    /**
     * The traits an operator may lock on {@code role}: faction and role-specific traits first, then universal ones.
     * 可为 {@code role} 锁定的词条：阵营与身份专属词条在前，通用词条在后。
     */
    public static List<Entry> forRole(RoleCatalog.Entry role) {
        List<Entry> out = new ArrayList<>();
        for (Entry entry : all()) {
            boolean offered = role.role() != null
                    ? SparkTraitsApi.canLockTraitForRole(entry.handle(), role.role())
                    : entry.matchesFaction(role.faction());
            if (offered) {
                out.add(entry);
            }
        }
        out.sort(Comparator
                .comparing((Entry e) -> TraitAudience.UNIVERSAL.name().equals(e.audience()) ? 1 : 0)
                .thenComparing(Entry::name));
        return out;
    }

    /** The registered trait with this full id, or null. / 该完整 id 的已注册词条，没有则为 null。 */
    public static @Nullable Trait find(String fullId) {
        Identifier id = Identifier.tryParse(fullId);
        return id == null ? null : TraitRegistry.get(id);
    }
}
