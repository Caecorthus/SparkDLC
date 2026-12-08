/*
 * Derived from StarRailExpress RivalBladeFx and RivalBladeCombat at commit 018097da624ab5f1e1f5511d259eb7cdb501aacd
 * (GPL-3.0-only). SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.neutral.rivalblades;

import dev.caecorthus.sparkdlc.role.neutral.rivalblades.net.RivalBladesCombatFxS2CPayload;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.net.RivalBladesFxS2CPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.Vec3d;

/**
 * TEMPORARY minimal copy, replaced at merge by wip/rb-client (the presentation stream owns this class): only the three
 * server helpers the combat code calls, with the same signatures, sending the payloads directly.
 * 临时的最小副本，合并时由 wip/rb-client 的版本替换（表现工作流拥有此类）：只含战斗代码调用的三个服务端辅助方法，签名相同，
 * 直接发送数据包。
 */
public final class RivalBladesPresentation {
    private static final double RANGE_SQUARED = 64.0 * 64.0;

    private RivalBladesPresentation() {
    }

    /** EVENT_HIT to the attacker, EVENT_HURT / EVENT_SHIELD_BREAK to the victim. / 命中给攻击者，受击 / 破盾给受害者。 */
    public static void hit(ServerPlayerEntity attacker, ServerPlayerEntity victim, float strength, boolean shieldBroken) {
        Vec3d at = victim.getPos().add(0.0, 1.0, 0.0);
        send(attacker, new RivalBladesFxS2CPayload(RivalBladesFxS2CPayload.EVENT_HIT, attacker.getUuid(), at,
                Vec3d.ZERO, strength, 0));
        send(victim, new RivalBladesFxS2CPayload(shieldBroken ? RivalBladesFxS2CPayload.EVENT_SHIELD_BREAK
                : RivalBladesFxS2CPayload.EVENT_HURT, attacker.getUuid(), at, Vec3d.ZERO, strength, 0));
    }

    /** EVENT_PARRY to the receiver only. / 格挡反馈只发给接收者。 */
    public static void parryTo(ServerPlayerEntity receiver, Vec3d origin, float strength) {
        send(receiver, new RivalBladesFxS2CPayload(RivalBladesFxS2CPayload.EVENT_PARRY, receiver.getUuid(), origin,
                Vec3d.ZERO, strength, 0));
    }

    /** One combat effect to every player within 64 blocks of {@code origin}. / 一次战斗特效，发给 64 格内的玩家。 */
    public static void combatFx(ServerPlayerEntity actor, int fxType, int color, Vec3d origin, Vec3d dir, float shake) {
        RivalBladesCombatFxS2CPayload payload = new RivalBladesCombatFxS2CPayload(actor.getUuid(), fxType, color,
                origin, dir, shake);
        for (ServerPlayerEntity viewer : actor.getServerWorld().getPlayers()) {
            if (viewer.squaredDistanceTo(origin) <= RANGE_SQUARED) {
                send(viewer, payload);
            }
        }
    }

    private static void send(ServerPlayerEntity player, net.minecraft.network.packet.CustomPayload payload) {
        if (ServerPlayNetworking.canSend(player, payload.getId())) {
            ServerPlayNetworking.send(player, payload);
        }
    }
}
