package dev.caecorthus.sparkdlc.role;

import dev.caecorthus.sparkdlc.cooldown.api.RoleSkillCooldownStore;
import dev.caecorthus.sparkdlc.role.witch.grandwitch.GrandWitchFearService;
import dev.caecorthus.sparkdlc.timestop.api.TimeStops;
import dev.caecorthus.sparkdlc.util.TickTime;
import dev.doctor4t.wathe.api.Role;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import org.jetbrains.annotations.Nullable;

import java.util.function.LongConsumer;
import java.util.function.LongSupplier;
import java.util.function.Predicate;

/**
 * Jotaro and Maid Sakuya spend only a cooldown. Dio checks for a running stop first and also spends a charge.
 * 承太郎与女仆长咲夜只消耗冷却。迪奥会先检查已有时停，且另需消耗次数。
 */
public record TimeStopSkill(Predicate<@Nullable Role> matches, int durationTicks, int cooldownTicks,
                            String titleKey, String cooldownKey, String busyKey) {
    public enum Verdict { REFUSE, COOLING_DOWN, FEARED, TRY_START }

    public static Verdict verdict(ActiveSkillGate gate) {
        if (!gate.eligible()) {
            return Verdict.REFUSE;
        }
        if (!gate.ready()) {
            return Verdict.COOLING_DOWN;
        }
        return gate.feared() ? Verdict.FEARED : Verdict.TRY_START;
    }

    public void tryUse(ServerPlayerEntity player, LongSupplier readyTick, LongConsumer setReadyTick) {
        long now = player.getServerWorld().getTime();
        int remaining = RoleSkillCooldownStore.remainingUntil(readyTick.getAsLong(), now);
        switch (verdict(ActiveSkillGate.check(player, matches, remaining <= 0))) {
            case REFUSE -> {
            }
            case COOLING_DOWN -> player.sendMessage(Text.translatable(cooldownKey, TickTime.ceilSeconds(remaining)), true);
            case FEARED -> GrandWitchFearService.sendSkillBlocked(player);
            case TRY_START -> {
                // Re-read the forced deadline at acceptance, before the freeze and announcement.
                // 核准时重读强制冷却的就绪刻，在冻结和播报之前结算。
                Text title = Text.translatable(titleKey).formatted(Formatting.GOLD, Formatting.BOLD);
                if (!TimeStops.start(player, durationTicks, title,
                        () -> setReadyTick.accept(readyTickAfterStart(true, now, readyTick.getAsLong())))) {
                    player.sendMessage(Text.translatable(busyKey), true);
                }
            }
        }
    }

    public long readyTickAfterStart(boolean started, long now, long currentReadyTick) {
        return started ? Math.max(currentReadyTick, now + cooldownTicks) : currentReadyTick;
    }
}
