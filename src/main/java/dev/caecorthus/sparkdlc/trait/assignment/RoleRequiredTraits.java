package dev.caecorthus.sparkdlc.trait.assignment;

import dev.doctor4t.wathe.api.Role;
import net.minecraft.util.Identifier;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;

/**
 * Role → trait rules registered through {@code SparkTraitsApi.registerRoleRequiredTrait}: the round's trait planning
 * gives every player whose final role matches a rule that rule's trait, after every role-changing step has settled.
 * The trait feature itself names no role here; a role feature registers its own rule at start-up.
 * 通过 {@code SparkTraitsApi.registerRoleRequiredTrait} 登记的“职业 → 天赋”规则：本局天赋规划在所有改写身份的步骤
 * 完成后，为最终职业匹配规则的每名玩家补上该规则的天赋。天赋功能本身在此不点名任何职业；由职业功能在启动时自行登记。
 */
public final class RoleRequiredTraits {
    private static final List<Rule> RULES = new CopyOnWriteArrayList<>();

    private RoleRequiredTraits() {
    }

    /** Appends a rule; registration order is the order the rules are applied in. / 追加一条规则；登记顺序即应用顺序。 */
    public static void register(Predicate<Role> role, Identifier traitId) {
        RULES.add(new Rule(Objects.requireNonNull(role), Objects.requireNonNull(traitId)));
    }

    static List<Rule> rules() {
        return List.copyOf(RULES);
    }

    /** Whether any rule names this role; null-safe. / 是否有规则指向该职业；可传入 null。 */
    public static boolean appliesToAny(Role role) {
        for (Rule rule : RULES) {
            if (rule.appliesTo(role)) {
                return true;
            }
        }
        return false;
    }

    record Rule(Predicate<Role> role, Identifier traitId) {
        boolean appliesTo(Role candidate) {
            return candidate != null && role.test(candidate);
        }
    }
}
