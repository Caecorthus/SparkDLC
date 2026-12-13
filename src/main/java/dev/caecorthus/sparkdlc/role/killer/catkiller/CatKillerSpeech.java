package dev.caecorthus.sparkdlc.role.killer.catkiller;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * A living Cat Killer cannot speak (owner 2026-12-12: "猫娘杀手不再能说话"), by the T-Virus Pathogen's mute: no chat
 * line, no /me or /say ({@link #register}, before every default-phase chat listener so no relay forwards it), no
 * /msg, /tell, /w, /teammsg or /tm (vanilla delivers those directly; the mixins there ask {@link #mayUseText}),
 * no microphone ({@code SparkDlcVoiceChatPlugin}, still hears) and no public tablet chat ({@code TabletStateService});
 * the killers' tablet channel is text the Pathogen keeps too, so it stays. A dead Cat Killer is a spectator like any
 * other.
 * 存活的猫娘杀手不能说话（所有者 2026-12-12：「猫娘杀手不再能说话」），沿用 T病毒病原体的禁言：不能发送聊天，不能使用 /me、/say
 * （{@link #register}，先于所有默认阶段的聊天监听器，因此不会被任何转发送出），不能使用 /msg、/tell、/w、/teammsg、/tm（原版直接
 * 投递，那里的 mixin 询问 {@link #mayUseText}），不能使用麦克风（{@code SparkDlcVoiceChatPlugin}，
 * 仍能听见），也不能在平板公共频道发言（{@code TabletStateService}）；杀手平板频道是病原体同样保留的文字频道，因此不受影响。死亡的
 * 猫娘杀手与其他旁观者相同。
 */
public final class CatKillerSpeech {
    public static final String MUTED_KEY = "message.sparkdlc.cat_killer.muted";
    /** Ordered before {@link Event#DEFAULT_PHASE}, like the Pathogen's. / 排在默认阶段之前，与病原体相同。 */
    static final Identifier MUTE_PHASE = SparkDLC.id("cat_killer_mute");

    private CatKillerSpeech() {
    }

    /**
     * Server, any thread (the voice chat thread asks it): whether this player is a living Cat Killer of the round.
     * 服务端，任意线程（语音线程会调用）：该玩家是否为本局存活的猫娘杀手。
     */
    public static boolean isMuted(@Nullable PlayerEntity player) {
        return player != null && GameFunctions.isPlayerPlayingAndAlive(player)
                && CatKillerRules.isCatKiller(GameWorldComponent.KEY.get(player.getWorld()).getRole(player));
    }

    static void register() {
        ServerMessageEvents.ALLOW_CHAT_MESSAGE.addPhaseOrdering(MUTE_PHASE, Event.DEFAULT_PHASE);
        ServerMessageEvents.ALLOW_CHAT_MESSAGE.register(MUTE_PHASE,
                (message, sender, params) -> mayUseText(sender));
        ServerMessageEvents.ALLOW_COMMAND_MESSAGE.addPhaseOrdering(MUTE_PHASE, Event.DEFAULT_PHASE);
        ServerMessageEvents.ALLOW_COMMAND_MESSAGE.register(MUTE_PHASE,
                (message, source, params) -> source.getPlayer() == null || mayUseText(source.getPlayer()));
    }

    /**
     * Server thread: false and an action-bar line for a muted sender. Also asked by the {@code /msg} and
     * {@code /teammsg} mixins ({@code MessageCommandDecreeSpeechMixin}, {@code TeamMsgCommandDecreeSpeechMixin}), since
     * vanilla delivers those directly, past {@code ALLOW_COMMAND_MESSAGE}.
     * 服务端线程：被禁言的发送者得到 false 与动作栏提示。{@code /msg} 与 {@code /teammsg} 的 mixin（
     * {@code MessageCommandDecreeSpeechMixin}、{@code TeamMsgCommandDecreeSpeechMixin}）也会询问，因为原版直接投递这两类消息，
     * 不经过 {@code ALLOW_COMMAND_MESSAGE}。
     */
    public static boolean mayUseText(ServerPlayerEntity sender) {
        if (!isMuted(sender)) {
            return true;
        }
        sender.sendMessage(Text.translatable(MUTED_KEY), true);
        return false;
    }
}
