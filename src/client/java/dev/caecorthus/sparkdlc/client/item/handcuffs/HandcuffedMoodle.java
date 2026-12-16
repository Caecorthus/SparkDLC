package dev.caecorthus.sparkdlc.client.item.handcuffs;

import dev.caecorthus.sparkdlc.item.handcuffs.Handcuffs;
import dev.caecorthus.sparkdlc.item.handcuffs.HandcuffsEffects;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.registry.entry.RegistryEntry;

import java.util.List;

/**
 * The status-effect row's badge for a cuffed local player (被铐住), read from their own synced
 * {@code sparkdlc:handcuffed} state. It has no level and no time: it stays until the cuffs come off. Display only.
 * 状态效果行中被铐本地玩家的徽章（“被铐住”），读取其自己同步到的 {@code sparkdlc:handcuffed} 状态。没有等级也没有时间：一直显示到
 * 手铐取下。仅用于展示。
 */
public final class HandcuffedMoodle {
    private HandcuffedMoodle() {
    }

    public static List<StatusEffectInstance> shown(ClientPlayerEntity player) {
        if (!Handcuffs.isCuffed(player)) {
            return List.of();
        }
        return List.of(new StatusEffectInstance(HandcuffsEffects.handcuffed(), StatusEffectInstance.INFINITE, 0,
                false, false, true));
    }

    public static boolean is(RegistryEntry<StatusEffect> type) {
        return type.value() == HandcuffsEffects.handcuffed().value();
    }
}
