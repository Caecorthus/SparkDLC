package dev.caecorthus.sparkdlc.trait.component;

import net.minecraft.util.Identifier;

import java.util.Collection;
import java.util.List;

/** Filters exact retired trait ids at every component-state ingress.
 *  在组件状态入口过滤精确匹配的已退役天赋 id。 */
final class RetiredTraitIds {
    // The ids as old saves hold them: the literal legacy namespace on purpose, not the mod's id helper.
    // 旧存档中保存的 id：有意写死旧命名空间，而不使用本模组的 id 辅助方法。
    static final Identifier ARROGANT_ASF = Identifier.of("sparktraits", "arrogant_asf");
    static final Identifier WRAITH = Identifier.of("sparktraits", "wraith");
    static final Identifier CHAMELEON = Identifier.of("sparktraits", "chameleon");
    // Minimalism was retired after the five mods became one (owner 2026-12-16), so saves hold it under either name.
    // 极简主义在五个模组合并之后才退役（所有者 2026-12-16），存档里两种名字都可能出现。
    static final Identifier MINIMALISM = Identifier.of("sparkdlc", "minimalism");
    static final Identifier LEGACY_MINIMALISM = Identifier.of("sparktraits", "minimalism");

    private RetiredTraitIds() {
    }

    static boolean isRetired(Identifier id) {
        return ARROGANT_ASF.equals(id) || WRAITH.equals(id) || CHAMELEON.equals(id)
                || MINIMALISM.equals(id) || LEGACY_MINIMALISM.equals(id);
    }

    static List<Identifier> filter(Collection<Identifier> ids) {
        return List.copyOf(ids.stream().filter(id -> !isRetired(id)).toList());
    }
}
