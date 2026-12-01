package dev.caecorthus.sparkdlc.health.medical;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.doctor4t.wathe.cca.PlayerStaminaComponent;
import dev.doctor4t.wathe.index.WatheAttributes;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;

/**
 * The stamina side of {@code sparkdlc:vigor} and {@code sparkdlc:regen_fatigue} (owner revision 2026-12-01).
 * <ul>
 *     <li>Max: one temporary {@code ADD_MULTIPLIED_TOTAL} modifier {@link #MAX_STAMINA_MODIFIER_ID} on Wathe's
 *     {@code MAX_SPRINT_TIME}, the sum of vigor's {@code +0.5 × (amplifier + 1)} and regeneration fatigue's −0.5
 *     ({@link MedicalRules#maxStaminaModifier}), so Vigor I and the fatigue together add up to nothing and either
 *     multiplies with the other features' modifiers (a destroyed stomach, Depression). Kept from the end of each server
 *     tick for every online player, written only on a difference, absent with infinite stamina; Wathe's stamina state
 *     is synced on a change so the bar shows the new maximum at once (the pattern of
 *     {@code BodyConditionPenalties}).</li>
 *     <li>Regeneration: vigor's {@code ×(1 + 0.5 × (amplifier + 1))} times the fatigue's ×0.5
 *     ({@link MedicalRules#staminaRegenMultiplier}), through {@code mixin.health.medical.PlayerEntityMedicalStaminaMixin}:
 *     the stamina is captured at {@code tickMovement} HEAD before Wathe's sprint tick and this tick's gain is scaled at
 *     TAIL ({@code order = 1100}, with the destroyed stomach's), so the factors of every feature on this seam multiply.
 *     Server for every player and, on a client, for the local player only, so the HUD bar predicts the server's rate
 *     instead of jumping at each resync (the USEC split: the client never sends stamina, the next sync overwrites a
 *     wrong prediction; a client knows its own effects and their amplifiers, the hidden fatigue included). Skipped with
 *     infinite stamina.</li>
 * </ul>
 * Neither depends on health mode: they act wherever the effects are (the items give them only in a round, as they
 * refuse outside it; {@code /effect} can give vigor anywhere).
 *
 * {@code sparkdlc:vigor} 与 {@code sparkdlc:regen_fatigue} 的体力部分（所有者修订 2026-12-01）。
 * <ul>
 *     <li>上限：Wathe {@code MAX_SPRINT_TIME} 上一个临时的 {@code ADD_MULTIPLIED_TOTAL} 修饰符 {@link #MAX_STAMINA_MODIFIER_ID}，
 *     取活力的 {@code +0.5 × (等级 + 1)} 与再生疲劳的 −0.5 之和（{@link MedicalRules#maxStaminaModifier}），因此活力 I 与再生疲劳
 *     同时存在时相互抵消，且任一者都与其他功能的修饰符（胃部损毁、抑郁）相乘。每个服务端刻结束时为每名在线玩家维护，只在有差异时
 *     写入，体力无限时不存在；有变化时同步 Wathe 的体力状态，使体力条立即显示新上限（沿用 {@code BodyConditionPenalties} 的写法）。</li>
 *     <li>恢复：活力的 {@code ×(1 + 0.5 × (等级 + 1))} 乘以再生疲劳的 ×0.5（{@link MedicalRules#staminaRegenMultiplier}），经由
 *     {@code mixin.health.medical.PlayerEntityMedicalStaminaMixin}：在 {@code tickMovement} HEAD、Wathe 疾跑刻之前捕获体力，在 TAIL
 *     （{@code order = 1100}，与胃部损毁相同）缩放本刻的增量，因此该接缝上各功能的系数相乘。服务端对所有玩家执行，客户端只对本地
 *     玩家执行，使 HUD 体力条按服务端速率预测，而不是每次重新同步时跳变（与 USEC 的划分相同：客户端从不发送体力，错误预测由下次同步
 *     覆盖；客户端知道自己的效果及其等级，包括隐藏的再生疲劳）。体力无限时跳过。</li>
 * </ul>
 * 两者都不取决于血量模式：效果在哪里就作用于哪里（物品只在对局中给予，因为它们在对局外会拒绝使用；{@code /effect} 可在任何地方
 * 给予活力）。
 */
public final class MedicalStamina {
    public static final Identifier MAX_STAMINA_MODIFIER_ID = SparkDLC.id("medical_stamina");
    private static boolean registered;

    private MedicalStamina() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        ServerTickEvents.END_SERVER_TICK.register(MedicalStamina::endTick);
    }

    private static void endTick(MinecraftServer server) {
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            tick(player);
        }
    }

    /**
     * Makes the max-stamina modifier of {@code player} match its effects now. / 使 {@code player} 的体力上限修饰符与其当前效果一致。
     */
    public static void tick(ServerPlayerEntity player) {
        EntityAttributeInstance instance = player.getAttributeInstance(WatheAttributes.MAX_SPRINT_TIME);
        if (instance == null) {
            return;
        }
        PlayerStaminaComponent stamina = PlayerStaminaComponent.KEY.get(player);
        double value = stamina.isInfiniteStamina() ? 0.0 : MedicalRules.maxStaminaModifier(vigorLevel(player),
                player.hasStatusEffect(MedicalEffects.regenFatigue()));
        EntityAttributeModifier current = instance.getModifier(MAX_STAMINA_MODIFIER_ID);
        if (value == 0.0) {
            if (current == null) {
                return;
            }
            instance.removeModifier(MAX_STAMINA_MODIFIER_ID);
        } else {
            if (current != null && current.value() == value
                    && current.operation() == EntityAttributeModifier.Operation.ADD_MULTIPLIED_TOTAL) {
                return;
            }
            if (current != null) {
                instance.removeModifier(MAX_STAMINA_MODIFIER_ID);
            }
            instance.addTemporaryModifier(new EntityAttributeModifier(MAX_STAMINA_MODIFIER_ID, value,
                    EntityAttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
        stamina.sync();
    }

    /**
     * The stamina before Wathe's sprint tick, or NaN for a player this side does not predict (another player on a
     * client). From the mixin at {@code tickMovement} HEAD.
     * Wathe 疾跑刻之前的体力；本端不预测的玩家（客户端上的其他玩家）为 NaN。由 mixin 在 {@code tickMovement} HEAD 调用。
     */
    public static float capture(PlayerEntity player) {
        if (!(player instanceof ServerPlayerEntity) && !player.isMainPlayer()) {
            return Float.NaN;
        }
        return PlayerStaminaComponent.KEY.get(player).getSprintingTicks();
    }

    /**
     * Scales this tick's stamina gain by the effects' factor ({@link MedicalRules#staminaRegenMultiplier}). From the
     * mixin at {@code tickMovement} TAIL. / 按效果倍率缩放本刻的体力增量。由 mixin 在 {@code tickMovement} TAIL 调用。
     */
    public static void scaleRegeneration(PlayerEntity player, float previous) {
        if (Float.isNaN(previous)) {
            return;
        }
        int vigorLevel = vigorLevel(player);
        boolean fatigue = player.hasStatusEffect(MedicalEffects.regenFatigue());
        if (vigorLevel == 0 && !fatigue) {
            return;
        }
        PlayerStaminaComponent stamina = PlayerStaminaComponent.KEY.get(player);
        if (stamina.isInfiniteStamina()) {
            return;
        }
        float now = stamina.getSprintingTicks();
        float scaled = MedicalRules.scaledStamina(previous, now, stamina.getMaxSprintTime(),
                MedicalRules.staminaRegenMultiplier(vigorLevel, fatigue));
        if (scaled != now) {
            stamina.setSprintingTicks(scaled);
        }
    }

    /**
     * The vigor level of {@code player}: its amplifier + 1, 0 without vigor. / {@code player} 的活力等级：等级 + 1，没有活力时为 0。
     */
    public static int vigorLevel(PlayerEntity player) {
        StatusEffectInstance vigor = player.getStatusEffect(MedicalEffects.vigor());
        return vigor == null ? 0 : vigor.getAmplifier() + 1;
    }
}
