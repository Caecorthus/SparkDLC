package dev.caecorthus.sparkdlc.command.settings;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Extra sections of {@code /wathe gameSettings listRoles}: a role assigned to a category is listed in that category's
 * own toggleable section instead of under its base faction. Roles assign themselves from their own feature service at
 * start-up, so this list names no role. Sections appear in the order their category first received a role, after the
 * faction sections and before the special roles. A role without a category is listed exactly as before.
 * {@code /wathe gameSettings listRoles} 的额外分区：分配到某个分类的职业列在该分类自己的可切换分区中，而不是其基础阵营下。
 * 职业在启动时从自己的功能服务中自行分配，因此本列表不点名任何职业。分区按分类首次获得职业的顺序排列，位于阵营分区之后、
 * 特殊职业之前。没有分类的职业照旧列出。
 */
public final class RoleListCategories {
    /**
     * Roles adapted from StarRailExpress (残月), listed as 【联动-残月】 (owner 2026-12-08).
     * 改编自 StarRailExpress（残月）的职业，列为【联动-残月】（所有者 2026-12-08）。
     */
    public static final Category CROSSOVER_STARRAIL = new Category(SparkDLC.id("crossover/starrail"),
            "commands.sparkdlc.listroles.crossover.starrail", 0x8FA8E0);

    /** Role id → category. / 职业 id → 分类。 */
    private static final Map<Identifier, Category> ROLE_CATEGORIES = new HashMap<>();
    /** Categories in the order they first received a role. / 按首次获得职业的顺序排列的分类。 */
    private static final List<Category> ORDER = new ArrayList<>();

    private RoleListCategories() {
    }

    /**
     * Lists {@code roleId} in {@code category}; assigning the same pair again changes nothing, a second category for
     * one role is a programming error. Start-up only.
     * 把 {@code roleId} 列入 {@code category}；重复分配同一组合不产生变化，同一职业分配第二个分类属于编程错误。仅在启动时调用。
     */
    public static synchronized void assign(Identifier roleId, Category category) {
        Objects.requireNonNull(roleId, "roleId");
        Objects.requireNonNull(category, "category");
        Category existing = ROLE_CATEGORIES.putIfAbsent(roleId, category);
        if (existing != null && !existing.equals(category)) {
            throw new IllegalStateException("Role " + roleId + " is already listed in " + existing.id());
        }
        if (!ORDER.contains(category)) {
            ORDER.add(category);
        }
    }

    /** The category of {@code roleId}, or null when it is listed under its faction. / 职业的分类；列在阵营下时为 null。 */
    static synchronized @Nullable Category categoryOf(@Nullable Identifier roleId) {
        return roleId == null ? null : ROLE_CATEGORIES.get(roleId);
    }

    /**
     * Whether {@code roleId} is listed in {@code category}. Also asked by a rule that covers "the roles of a section"
     * ({@code role.CrossoverKillerShopDiscount}), so the section and that rule always name the same roles.
     * {@code roleId} 是否列在 {@code category} 中。针对“某个分区的职业”的规则（{@code role.CrossoverKillerShopDiscount}）
     * 也通过它查询，因此分区与该规则涵盖的职业始终一致。
     */
    public static synchronized boolean isListedIn(@Nullable Identifier roleId, Category category) {
        return roleId != null && category != null && category.equals(ROLE_CATEGORIES.get(roleId));
    }

    /** Categories in section order. / 按分区顺序排列的分类。 */
    static synchronized List<Category> categories() {
        return List.copyOf(ORDER);
    }

    /**
     * One list section: its id, header translation key and header colour.
     * 一个列表分区：id、标题翻译键与标题颜色。
     */
    public record Category(Identifier id, String headerTranslationKey, int headerColor) {
        public Category {
            Objects.requireNonNull(id, "id");
            Objects.requireNonNull(headerTranslationKey, "headerTranslationKey");
        }
    }
}
