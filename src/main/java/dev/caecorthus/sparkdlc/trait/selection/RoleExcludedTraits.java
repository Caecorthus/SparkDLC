package dev.caecorthus.sparkdlc.trait.selection;

import dev.doctor4t.wathe.api.Role;
import net.minecraft.util.Identifier;

import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;

/**
 * Role → excluded-trait rules registered through {@code SparkTraitsApi.registerRoleExcludedTraits}. A trait a rule
 * excludes for a role is never offered to it: candidate filtering ({@link TraitRoleEligibility}), admin lock validation,
 * and the per-trait gates (Conscience's eligibility in {@code EffectiveTraitEligibility}, Paranoid's pool predicate
 * in {@code KillerTraitService}) all ask it. The trait feature names no role here; a role feature registers its
 * own rule at start-up.
 * 通过 {@code SparkTraitsApi.registerRoleExcludedTraits} 登记的“职业 → 排除天赋”规则。规则为某职业排除的天赋绝不会给到
 * 该职业：候选过滤（{@link TraitRoleEligibility}）、管理员锁定校验，以及单个天赋的判定（{@code EffectiveTraitEligibility}
 * 中善良的资格校验、{@code KillerTraitService} 中偏执的抽取谓词）都会询问它。
 * 天赋功能在此不点名任何职业；由职业功能在启动时自行登记。
 */
public final class RoleExcludedTraits {
    private static final List<Rule> RULES = new CopyOnWriteArrayList<>();

    private RoleExcludedTraits() {
    }

    public static void register(Predicate<Role> role, Set<Identifier> traitIds) {
        RULES.add(new Rule(Objects.requireNonNull(role), Set.copyOf(traitIds)));
    }

    /** Whether a registered rule excludes {@code traitId} for {@code role}; a null role or id is never excluded.
     *  是否有已登记的规则为 {@code role} 排除 {@code traitId}；职业或 id 为空时从不排除。 */
    public static boolean excludes(Role role, Identifier traitId) {
        if (role == null || traitId == null) return false;
        for (Rule rule : RULES) {
            if (rule.traitIds().contains(traitId) && rule.role().test(role)) return true;
        }
        return false;
    }

    private record Rule(Predicate<Role> role, Set<Identifier> traitIds) {
    }
}
