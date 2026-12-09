package dev.caecorthus.sparkdlc.role.neutral.rivalblades.net;

import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalBladesCombatInputs;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalBladesVictoryInputs;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

/**
 * Registers every Rival Blades payload type (common initializer, so both sides know them) and the server receivers of
 * the C2S ones. Receivers only hand the request to {@link RivalBladesCombatInputs} / {@link RivalBladesVictoryInputs},
 * which re-check everything against server state; the client can only ask. The S2C types have no server receiver; the
 * client registers its own handlers.
 * 注册对立双刃的全部数据包类型（在通用初始化器中注册，两端都知道它们）以及 C2S 数据包的服务端接收器。接收器只把请求交给
 * {@link RivalBladesCombatInputs} / {@link RivalBladesVictoryInputs}，后者按服务端状态重新检查一切；客户端只能请求。S2C 类型没有
 * 服务端接收器；客户端自行注册处理器。
 */
public final class RivalBladesNetworking {
    private static boolean registered;

    private RivalBladesNetworking() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        PayloadTypeRegistry.playS2C().register(RivalBladesCombatFxS2CPayload.ID, RivalBladesCombatFxS2CPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(RivalBladesFxS2CPayload.ID, RivalBladesFxS2CPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(RivalBladesClashStateS2CPayload.ID, RivalBladesClashStateS2CPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(RivalBladesOpenFactionS2CPayload.ID,
                RivalBladesOpenFactionS2CPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(RivalBladesClashInputC2SPayload.ID, RivalBladesClashInputC2SPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(RivalBladesChooseFactionC2SPayload.ID,
                RivalBladesChooseFactionC2SPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(UseRivalBladesDodgeC2SPayload.ID, UseRivalBladesDodgeC2SPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(UseRivalBladesHeavyC2SPayload.ID, UseRivalBladesHeavyC2SPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(UseRivalBladesJiaoZhengC2SPayload.ID,
                UseRivalBladesJiaoZhengC2SPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(UseRivalBladesFactionC2SPayload.ID, UseRivalBladesFactionC2SPayload.CODEC);

        ServerPlayNetworking.registerGlobalReceiver(RivalBladesClashInputC2SPayload.ID,
                (payload, context) -> RivalBladesCombatInputs.clashInput(context.player(), payload.input()));
        ServerPlayNetworking.registerGlobalReceiver(UseRivalBladesDodgeC2SPayload.ID,
                (payload, context) -> RivalBladesCombatInputs.dodge(context.player()));
        ServerPlayNetworking.registerGlobalReceiver(UseRivalBladesHeavyC2SPayload.ID,
                (payload, context) -> RivalBladesCombatInputs.heavy(context.player()));
        ServerPlayNetworking.registerGlobalReceiver(RivalBladesChooseFactionC2SPayload.ID,
                (payload, context) -> RivalBladesVictoryInputs.chooseFaction(context.player(), payload.choice()));
        ServerPlayNetworking.registerGlobalReceiver(UseRivalBladesJiaoZhengC2SPayload.ID,
                (payload, context) -> RivalBladesVictoryInputs.jiaoZheng(context.player()));
        ServerPlayNetworking.registerGlobalReceiver(UseRivalBladesFactionC2SPayload.ID,
                (payload, context) -> RivalBladesVictoryInputs.reopenFaction(context.player()));
    }
}
