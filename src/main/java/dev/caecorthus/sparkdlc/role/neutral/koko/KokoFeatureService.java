package dev.caecorthus.sparkdlc.role.neutral.koko;

import dev.caecorthus.sparkdlc.role.neutral.koko.net.KokoLiveCloseC2SPayload;
import dev.caecorthus.sparkdlc.role.neutral.koko.net.KokoLiveEndS2CPayload;
import dev.caecorthus.sparkdlc.role.neutral.koko.net.KokoLiveFrameS2CPayload;
import dev.caecorthus.sparkdlc.role.neutral.koko.net.KokoLiveInputC2SPayload;
import dev.caecorthus.sparkdlc.role.neutral.koko.net.KokoLiveOpenS2CPayload;
import dev.caecorthus.sparkdlc.role.neutral.koko.net.KokoSpeedToggleC2SPayload;
import dev.caecorthus.sparkdlc.role.neutral.koko.net.UseKokoStreamC2SPayload;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.api.event.RoleAssigned;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * Registers 泽渡可可 outside the witch skill dispatcher, from the common initializer: her payloads (the three C2S
 * requests {@code use_koko_stream}, {@code koko_live_input}, {@code koko_live_close} and {@code koko_speed_toggle},
 * whose receivers only act on the server — Fabric already runs them on the server thread — and the three S2C types
 * {@code koko_live_open}, {@code koko_live_frame} and {@code koko_live_end}, registered here so both sides know them;
 * the client receivers are the client's), the replay formatter, her shop ({@link KokoShopService}), her coins
 * ({@link KokoEconomyService}), her master key and its doors ({@link KokoKeyService}), her settlement (the
 * co-win with the winning side and the settlement exclusion, {@link KokoWinService}), the Split Screen's kill transfer
 * ({@link KokoSplitScreenService}), the live sessions ({@link KokoLiveService}), the corpse-stream interaction and world tick
 * ({@link KokoStreamService}) and the per-round state in {@link KokoComponent}: role assignment aborts a running
 * session, clears it and starts the 60 s opening cooldown for a drawn Koko; Wathe's {@code ResetPlayer} (every round
 * end) does the same without the cooldown.
 * <p>Mana is not granted here. She joins the shared mana system through {@code WitchManaRules} on the Murderous
 * Witch's regeneration plus 20 per task, which {@code WitchManaService} applies from {@code RoleEvents}' shared
 * listeners. She never gets a witch skill, so the witch skill panel stays empty for her.
 * 在魔女技能分发路径之外、于通用初始化器中注册泽渡可可：她的数据包（四个 C2S 请求 {@code use_koko_stream}、
 * {@code koko_live_input}、{@code koko_live_close} 与 {@code koko_speed_toggle}，其接收器只在服务端执行——Fabric 已在服务端
 * 线程上运行它们；以及三个 S2C 类型 {@code koko_live_open}、{@code koko_live_frame} 与 {@code koko_live_end}，在此注册使两端都
 * 知道它们，客户端接收器由客户端注册）、回放格式化器、商店（{@link KokoShopService}）、金币（{@link KokoEconomyService}）、
 * 万能钥匙及其可开的门（{@link KokoKeyService}）、结算（跟随获胜方一同获胜与结算排除，{@link KokoWinService}）、小分屏的击杀
 * 传递（{@link KokoSplitScreenService}）、直播会话（{@link KokoLiveService}）、尸体
 * 直播交互与世界刻（{@link KokoStreamService}），以及 {@link KokoComponent} 中的每局状态：身份分配时中断进行中的会话、清空状态，
 * 并为抽到的可可开始 60 秒开局冷却；Wathe 的 {@code ResetPlayer}（每局结束）做同样的事，但不设冷却。
 * <p>魔力不在此处发放。她通过 {@code WitchManaRules} 加入共享魔力系统，恢复方式与杀意魔女相同，另加每个任务 20 点，由
 * {@code RoleEvents} 的共享监听器中的 {@code WitchManaService} 执行。她从不获得魔女技能，因此魔女技能面板对她始终为空。
 */
public final class KokoFeatureService {
    private static boolean registered;

    private KokoFeatureService() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        PayloadTypeRegistry.playC2S().register(UseKokoStreamC2SPayload.ID, UseKokoStreamC2SPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(KokoLiveInputC2SPayload.ID, KokoLiveInputC2SPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(KokoLiveCloseC2SPayload.ID, KokoLiveCloseC2SPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(KokoSpeedToggleC2SPayload.ID, KokoSpeedToggleC2SPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(KokoLiveOpenS2CPayload.ID, KokoLiveOpenS2CPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(KokoLiveFrameS2CPayload.ID, KokoLiveFrameS2CPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(KokoLiveEndS2CPayload.ID, KokoLiveEndS2CPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(UseKokoStreamC2SPayload.ID,
                (payload, context) -> KokoLiveService.tryGoLive(context.player()));
        ServerPlayNetworking.registerGlobalReceiver(KokoLiveInputC2SPayload.ID,
                (payload, context) -> KokoLiveService.onInput(context.player(), payload));
        ServerPlayNetworking.registerGlobalReceiver(KokoLiveCloseC2SPayload.ID,
                (payload, context) -> KokoLiveService.onClose(context.player(), payload));
        ServerPlayNetworking.registerGlobalReceiver(KokoSpeedToggleC2SPayload.ID,
                (payload, context) -> KokoSpeedService.toggle(context.player()));
        KokoReplay.register();
        KokoShopService.register();
        KokoEconomyService.register();
        KokoKeyService.register();
        KokoWinService.register();
        KokoSplitScreenService.register();
        KokoLiveService.register();
        KokoStreamService.register();
        RoleAssigned.EVENT.register((player, role) -> {
            if (!(player instanceof ServerPlayerEntity serverPlayer)) {
                return;
            }
            KokoStreamService.clear(serverPlayer);
            if (KokoRules.isKoko(role)) {
                KokoComponent.KEY.get(serverPlayer).setReadyTick(
                        serverPlayer.getWorld().getTime() + KokoRules.INITIAL_COOLDOWN_TICKS);
            }
        });
        ResetPlayer.EVENT.register(KokoStreamService::clear);
    }
}
