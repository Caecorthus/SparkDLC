package dev.caecorthus.sparkdlc.client.hud.moodle;

import dev.caecorthus.sparkdlc.client.instinct.InstinctMoodles;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionEffects;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.registry.Registries;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.screen.ScreenTexts;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.StringHelper;

/**
 * One badge shared by the HUD and inventory. The registered icon supplies artwork, name and category, not an active
 * effect. A wound's severity and number of affected parts are independent; no clock is different from infinite time.
 * HUD 与背包共用的徽章。注册项只提供图标、名称与类别，不代表玩家身上有效果。伤势档位与受伤部位数独立；无计时不等于无限时长。
 */
public record Moodle(RegistryEntry<StatusEffect> icon, int tier, int level, int parts, int ticks) {
    private static final int NO_TIMER = -2;

    static Moodle effect(StatusEffectInstance effect) {
        return new Moodle(effect.getEffectType(), MoodleRules.tier(effect.getAmplifier()), effect.getAmplifier() + 1,
                0, effect.getDuration());
    }

    public static Moodle state(RegistryEntry<StatusEffect> icon) {
        return new Moodle(icon, 1, 0, 0, NO_TIMER);
    }

    public static Moodle injury(RegistryEntry<StatusEffect> icon, int tier, int parts) {
        return new Moodle(icon, tier, 0, parts, NO_TIMER);
    }

    boolean bleeding() {
        return parts > 0 && icon.value() != BodyConditionEffects.brokenBone().value();
    }

    boolean pinned() {
        return InstinctMoodles.isPinned(icon);
    }

    MoodleRules.Family family() {
        return MoodleRules.family(icon.value().getCategory());
    }

    MoodleRules.Shape shape() {
        return icon.value() == BodyConditionEffects.lastStand().value() ? MoodleRules.Shape.ROUND
                : MoodleRules.shape(icon.value().getCategory());
    }

    private int rawId() {
        return Registries.STATUS_EFFECT.getRawId(icon.value());
    }

    static int compare(Moodle left, Moodle right) {
        return MoodleRules.compare(left.pinned(), left.family(), left.tier, left.rawId(), right.pinned(), right.family(),
                right.tier, right.rawId());
    }

    Text name() {
        MutableText name = icon.value().getName().copy();
        if (parts > 1) {
            name.append(" ×" + parts);
        } else if (level >= 2 && level <= 10) {
            name.append(ScreenTexts.SPACE).append(Text.translatable("enchantment.level." + level));
        }
        return name;
    }

    String descriptionKey() {
        return icon.value().getTranslationKey() + ".description";
    }

    Text duration(float tickRate) {
        if (ticks == NO_TIMER) {
            return Text.empty();
        }
        return ticks == StatusEffectInstance.INFINITE ? Text.translatable("effect.duration.infinite")
                : Text.literal(StringHelper.formatTicks(ticks, tickRate));
    }

    float iconAlpha() {
        return MoodleRules.expiringAlpha(ticks < 0, ticks);
    }
}
