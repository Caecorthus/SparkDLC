package dev.caecorthus.sparkdlc.role.killer.specter;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectCategory;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * Brave ({@code sparkdlc:brave}, owner 2026-12-15), given by the kind Ghost Trigger. The effect is the state itself: it
 * does nothing on its own and is read by the kind Otherworld (shield layers, sanity, speed, outline). It has no end of
 * its own; death, a role change, a reset and the round's end take it, like cowardice ({@code RoleEvents}).
 * 勇敢（{@code sparkdlc:brave}，所有者 2026-12-15），由善良鬼魂触发器给予。效果本身就是状态：它自己什么也不做，由善良里世界读取
 * （护盾层数、理智、速度、描边）。它没有自身的时限；与怯懦一样，死亡、职业变更、重置与回合结束时移除（{@code RoleEvents}）。
 */
public final class SpecterEffects {
    private static final int BRAVE_COLOR = 0xFFD27A;
    private static RegistryEntry<StatusEffect> brave;

    private SpecterEffects() {
    }

    public static synchronized void register() {
        if (brave == null) {
            brave = Registry.registerReference(Registries.STATUS_EFFECT, SparkDLC.id("brave"), new BraveEffect());
        }
    }

    /** Side-neutral: effects are synced to the player who has them. / 两端通用：状态效果会同步给拥有者本人。 */
    public static boolean isBrave(PlayerEntity player) {
        return player.hasStatusEffect(brave);
    }

    static void grantBrave(ServerPlayerEntity player) {
        player.addStatusEffect(new StatusEffectInstance(brave, StatusEffectInstance.INFINITE, 0, false, false, true));
    }

    public static void clearBrave(ServerPlayerEntity player) {
        player.removeStatusEffect(brave);
    }

    private static final class BraveEffect extends StatusEffect {
        BraveEffect() {
            super(StatusEffectCategory.BENEFICIAL, BRAVE_COLOR);
        }
    }
}
