package dev.caecorthus.sparkdlc.client.role.civilian.priest;

import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.caecorthus.sparkdlc.role.civilian.priest.PriestHeavenStateS2CPacket;
import dev.caecorthus.sparkdlc.role.civilian.priest.PriestRules;
import dev.doctor4t.wathe.api.Role;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import org.jetbrains.annotations.Nullable;

/**
 * Client side of the Priest (2026-12-09): the receiver of {@code sparkdlc:priest_heaven_state}, which mirrors every
 * packet into the common {@code PriestHeavenView} (the round-clock hold and the movement lock read it there) and
 * plays its cue (and raises the broadcast banner of the two cues that have one); the reset on join and disconnect;
 * the per-tick clocks; one confirmed-server-gated HUD callback (the full-screen clock, the broadcast banner and, when
 * the post pass cannot run, the filter's veil); and the chant screen's key, dispatched
 * here by {@code SparkDLCClient}. The overhead camera, the hidden hands, the mouse lock, the day-time fast-forward and
 * the missing in-wall overlay are mixins in {@code client.mixin.role.civilian.priest} that read
 * {@link PriestHeavenClient} and add no listener; the key lock is a line in {@code ClientKeyGate}; the screen filter
 * runs from {@code WorldPostEffectsMixin}. Server authority: the client only sends typed lines.
 * 神父（2026-12-09）的客户端部分：{@code sparkdlc:priest_heaven_state} 的接收器，它把每个数据包镜像到通用的 {@code PriestHeavenView}
 * （对局时钟的暂停与移动锁从那里读取）并播放提示音（两个带播报的提示同时显示播报横幅）；加入与断开连接时的重置；每刻推进的时钟；
 * 一个仅在已确认服务器上生效的 HUD 回调（全屏时钟、播报横幅，以及后处理无法运行时的滤镜叠层）；以及由 {@code SparkDLCClient} 分发到这里的咏诵界面按键。俯视镜头、隐藏的手、鼠标锁、
 * 昼夜快进与取消的墙内遮挡都是 {@code client.mixin.role.civilian.priest} 中读取 {@link PriestHeavenClient} 的 mixin，不新增监听器；
 * 按键锁是 {@code ClientKeyGate} 中的一行；画面滤镜由 {@code WorldPostEffectsMixin} 运行。服务端权威：客户端只发送打出的台词。
 */
public final class PriestClientModule {
    private static boolean initialized;

    private PriestClientModule() {
    }

    public static synchronized void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        ClientPlayNetworking.registerGlobalReceiver(PriestHeavenStateS2CPacket.ID,
                (payload, context) -> PriestHeavenClient.accept(context.client(), payload));
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> PriestHeavenClient.reset());
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> PriestHeavenClient.reset());
        ClientTickEvents.END_CLIENT_TICK.register(PriestHeavenClient::tick);
        PriestHeavenShader.registerLifecycle();
        HudRenderCallback.EVENT.register((context, tickCounter) -> {
            if (!SparkDlcServerConnection.isConfirmedServer()) {
                return;
            }
            float tickDelta = tickCounter.getTickDelta(false);
            PriestHeavenClient.frame(tickCounter.getLastDuration());
            PriestHeavenShader.renderHudFallback(context, tickDelta);
            PriestHeavenHud.render(context, tickDelta);
        });
    }

    /**
     * Whether the shared ability key is the chant screen's right now: the local player's real role is the Priest and
     * the lines are being typed. Asked by the dispatcher in {@code SparkDLCClient} with the role it already read.
     * 共享技能键此刻是否属于咏诵界面：本地玩家的真实职业为神父，且正在逐句打台词。由 {@code SparkDLCClient} 的分发用它已读到的职业询问。
     */
    public static boolean ownsAbilityKey(MinecraftClient client, @Nullable Role role) {
        return client != null && PriestRules.isPriest(role) && PriestHeavenClient.opensChantScreen(client);
    }

    /** The press {@link #ownsAbilityKey} claimed: opens the chant screen. / 被 ownsAbilityKey 认领的按下：打开咏诵界面。 */
    public static void onAbilityKey(MinecraftClient client) {
        if (client != null) {
            PriestHeavenClient.openChantScreen(client);
        }
    }
}
