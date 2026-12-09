/*
 * Derived from StarRailExpress RemiliaBloodServantRoleData (envCheck) at commit eaabe9d (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.killer.remiliaservant;

import dev.caecorthus.sparkdlc.role.neutral.taotie.TaotieHeadDaze;
import dev.doctor4t.wathe.cca.WorldBlackoutComponent;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.LightType;

/**
 * What a servant fears (owner 2026-12-09, StarRailExpress {@code envCheck}), looked at every 40 ticks for a living
 * servant of an ACTIVE round ({@link RemiliaServantLifeService}):
 * <ul>
 *   <li>in water or rain: Slowness II and "cannot use weapons or items", 60 ticks each;</li>
 *   <li>else in bright light ({@link RemiliaServantRules#brightLight}: lamp light above 6, or daylight above 13 under
 *   the sky, at the eyes; never while Wathe's blackout, which the lights sabotage is built on, is on): Slowness II for
 *   60 ticks.</li>
 * </ul>
 * "Cannot use" is a status on the player, never a question about the role (items are never bound to a role): it is the
 * mod's existing no-items lock that leaves walking free, the daze ({@link TaotieHeadDaze}, named after the Taotie head
 * that first gave it), whose gates read only the status. So a servant in water is refused, like any dazed player, every
 * item use, entity use, attack and block attack, block use with an item in hand (bare-hand doors and buttons stay), and
 * every payload of the DAZE column of {@code config/payload-policy/actions.tsv} (Wathe's knife stab and gun shot, every
 * payload-fired weapon, role skills, medical treatment, tablet meetings and votes, breaker repair); a running item use,
 * a blade stance and a medical use are cut short. Buying, walking, sprinting and the inventory stay. Whoever else holds
 * the status is locked the same and a servant without it is not.
 *
 * <p>One short action-bar line tells the servant why when an effect begins (not on every renewal).</p>
 *
 * 仆从惧怕的东西（所有者 2026-12-09，StarRailExpress {@code envCheck}），对 ACTIVE 回合中存活的仆从每 40 刻检查一次
 * （{@link RemiliaServantLifeService}）：处于水或雨中时，缓慢 II 与“无法使用武器与道具”各 60 刻；否则处于亮光中时
 * （{@link RemiliaServantRules#brightLight}：眼睛处灯光高于 6，或露天日光高于 13；Wathe 的关灯——灯光破坏即建立在它之上——期间一律
 * 不算），缓慢 II 60 刻。“无法使用”是玩家身上的状态，从不询问职业（物品永远不绑定角色）：它就是本模组已有的、不限制走动的禁用物品
 * 锁——眩晕（{@link TaotieHeadDaze}，因最先施加它的饕餮头颅得名），其各处门槛只读取该状态。因此水中的仆从与任何被眩晕的玩家一样，
 * 被拒绝一切物品使用、实体使用、攻击与方块攻击，以及手持物品时的方块使用（空手开门、按按钮仍可），还有
 * {@code config/payload-policy/actions.tsv} 中 DAZE 列的全部数据包（Wathe 的刀刺与开枪、所有数据包开火的武器、职业技能、医疗、平板
 * 会议与投票、修电闸）；正在进行的物品使用、举刀架势与医疗使用会被打断。购买、行走、疾跑与背包不受影响。其他任何带有该状态的人同样
 * 被锁，而没有该状态的仆从不受限制。
 *
 * <p>效果开始时（而非每次续期）用一条简短的动作栏提示告诉仆从原因。</p>
 */
public final class RemiliaServantEnvironment {
    static final String WATER_KEY = "message.sparkdlc.remilia_blood_servant.water";
    static final String LIGHT_KEY = "message.sparkdlc.remilia_blood_servant.light";

    private RemiliaServantEnvironment() {
    }

    /** Server only: one check of a living servant. / 仅服务端：对一名存活仆从的一次检查。 */
    static void check(ServerWorld world, ServerPlayerEntity servant) {
        boolean wet = servant.isTouchingWaterOrRain();
        boolean bright = false;
        if (!wet) {
            BlockPos eyes = BlockPos.ofFloored(servant.getEyePos());
            bright = RemiliaServantRules.brightLight(
                    world.getLightLevel(LightType.BLOCK, eyes),
                    world.getLightLevel(LightType.SKY, eyes),
                    world.getTimeOfDay() % 24000L,
                    WorldBlackoutComponent.KEY.get(world).isBlackoutActive());
        }
        apply(servant, RemiliaServantRules.fear(wet, bright));
    }

    /** Server only: gives what one check found. / 仅服务端：施加一次检查得出的效果。 */
    static void apply(ServerPlayerEntity servant, RemiliaServantRules.Fear fear) {
        switch (fear) {
            case NONE -> {
            }
            case LIGHT -> {
                boolean begins = !servant.hasStatusEffect(StatusEffects.SLOWNESS);
                slow(servant);
                if (begins) {
                    tell(servant, LIGHT_KEY);
                }
            }
            case WATER -> {
                boolean begins = !TaotieHeadDaze.isDazed(servant);
                slow(servant);
                TaotieHeadDaze.apply(servant, RemiliaServantRules.ENVIRONMENT_EFFECT_TICKS);
                if (begins) {
                    tell(servant, WATER_KEY);
                }
            }
        }
    }

    private static void slow(ServerPlayerEntity servant) {
        servant.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS,
                RemiliaServantRules.ENVIRONMENT_EFFECT_TICKS, RemiliaServantRules.SLOWNESS_AMPLIFIER, false, false, true));
    }

    private static void tell(ServerPlayerEntity servant, String key) {
        servant.sendMessage(Text.translatable(key).formatted(Formatting.RED), true);
    }
}
