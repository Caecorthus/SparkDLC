package dev.caecorthus.sparkdlc.client.role.killer.specter;

import dev.caecorthus.sparkdlc.role.killer.specter.SpecterEffects;
import dev.caecorthus.sparkdlc.role.killer.specter.SpecterFearComponent;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.registry.entry.RegistryEntry;

import java.util.List;

/**
 * The status-effect row's badge for the Specter's fear, read from the local player's own synced
 * {@link SpecterFearComponent}: the fear level is the effect's level, the time is until the last level is gone.
 * Display only.
 * 状态效果行中幽魂恐惧的徽章，读取本地玩家自己同步到的 {@link SpecterFearComponent}：恐惧层数即效果等级，时间为最后一层消失前的
 * 剩余时间。仅用于展示。
 */
public final class SpecterFearMoodle {
    private SpecterFearMoodle() {
    }

    public static List<StatusEffectInstance> shown(ClientPlayerEntity player) {
        SpecterFearComponent fear = SpecterFearComponent.KEY.get(player);
        if (fear.level() <= 0) {
            return List.of();
        }
        return List.of(new StatusEffectInstance(SpecterEffects.fear(), fear.ticksLeftOnClient(), fear.level() - 1,
                false, false, true));
    }

    public static boolean is(RegistryEntry<StatusEffect> type) {
        return type.value() == SpecterEffects.fear().value();
    }
}
