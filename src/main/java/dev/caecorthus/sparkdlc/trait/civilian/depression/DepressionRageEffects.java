package dev.caecorthus.sparkdlc.trait.civilian.depression;

import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionEffects;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.network.ServerPlayerEntity;
import org.jetbrains.annotations.Nullable;

/**
 * Health mode (owner 2026-12-01): while a depressed player's blind rage runs, the depressed player has the body
 * conditions' {@code bloodlust} effect and the killer it hunts (its counter target) has {@code fear}, which brings
 * Tremor through the body conditions. Both are infinite while the rage is maintained (given only when missing) and
 * taken off explicitly when it ends; with health mode off they are taken off as well, so nothing is shown.
 * {@link DepressionTraitService} calls this from the rage's tick and from its end.
 * 血量模式（所有者 2026-12-01）：抑郁玩家的盲目暴怒期间，抑郁玩家拥有伤病状态的 {@code bloodlust} 效果，其追杀的杀手（反制目标）
 * 拥有 {@code fear}，后者经由伤病状态带来战栗。两者在暴怒维持期间时长无限（只在缺失时给予），并在暴怒结束时显式移除；血量模式关闭时
 * 同样移除，因此不会显示。由 {@link DepressionTraitService} 在暴怒的每刻与结束时调用。
 */
public final class DepressionRageEffects {
    private DepressionRageEffects() {
    }

    /**
     * One tick of a running rage of {@code player} hunting {@code attacker} (null when offline).
     * {@code player} 追杀 {@code attacker}（离线时为 null）的暴怒走过一刻。
     */
    public static void hold(ServerPlayerEntity player, @Nullable ServerPlayerEntity attacker) {
        if (!HealthModeComponent.isEnabled(player.getWorld())) {
            release(player, attacker, false);
            return;
        }
        give(player, BodyConditionEffects.bloodlust());
        if (attacker != null) {
            give(attacker, BodyConditionEffects.fear());
        }
    }

    /**
     * The end of the rage: {@code player} (null when offline) loses {@code bloodlust}, {@code attacker} (null when
     * offline) loses {@code fear} unless {@code attackerStillHunted} by another running rage.
     * 暴怒结束：{@code player}（离线时为 null）失去 {@code bloodlust}，{@code attacker}（离线时为 null）失去 {@code fear}，除非
     * 它仍被另一场进行中的暴怒追杀（{@code attackerStillHunted}）。
     */
    public static void release(@Nullable ServerPlayerEntity player, @Nullable ServerPlayerEntity attacker,
                               boolean attackerStillHunted) {
        if (player != null) {
            take(player, BodyConditionEffects.bloodlust());
        }
        if (attacker != null && !attackerStillHunted) {
            take(attacker, BodyConditionEffects.fear());
        }
    }

    private static void give(ServerPlayerEntity player, RegistryEntry<StatusEffect> effect) {
        StatusEffectInstance current = player.getStatusEffect(effect);
        if (current == null || !current.isInfinite()) {
            player.addStatusEffect(new StatusEffectInstance(effect, StatusEffectInstance.INFINITE, 0, false, false,
                    true));
        }
    }

    private static void take(ServerPlayerEntity player, RegistryEntry<StatusEffect> effect) {
        if (player.hasStatusEffect(effect)) {
            player.removeStatusEffect(effect);
        }
    }
}
