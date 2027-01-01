package dev.caecorthus.sparkdlc.role;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.role.killer.catkiller.CatKillerRules;
import dev.caecorthus.sparkdlc.role.neutral.lonewalker.LoneWalkerRules;
import dev.doctor4t.wathe.api.Role;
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
 * Living Cat Killers and Lone Walkers can listen but cannot speak. Chat, /me and /say are stopped before any
 * default-phase relay. The microphone and public tablet chat share this rule; dead players have separate rules.
 * 存活的猫娘杀手和孤行者只能听，不能说话。聊天、/me 和 /say 在默认阶段的转发前拦截。麦克风和平板公共频道共用此规则，
 * 死者交流另有规则。
 */
public final class RoleSpeech {
    public static final String CAT_KILLER_MUTED_KEY = "message.sparkdlc.cat_killer.muted";
    private static final String LONE_WALKER_MUTED_KEY = "message.sparkdlc.lone_walker.muted";
    /** Keep the original phase ahead of the Reporter relay. / 沿用原阶段，在记者转发前拦截。 */
    private static final Identifier MUTE_PHASE = SparkDLC.id("cat_killer_mute");

    private RoleSpeech() {
    }

    /** Read from the voice thread too; never send a hint here. / 语音线程也会读取，不能在这里发送提示。 */
    public static boolean isMuted(@Nullable PlayerEntity player) {
        return muteReason(player) != null;
    }

    private static @Nullable String muteReason(@Nullable PlayerEntity player) {
        if (player == null || !GameFunctions.isPlayerPlayingAndAlive(player)) {
            return null;
        }
        Role role = GameWorldComponent.KEY.get(player.getWorld()).getRole(player);
        if (CatKillerRules.isCatKiller(role)) {
            return CAT_KILLER_MUTED_KEY;
        }
        return LoneWalkerRules.isLoneWalker(role) ? LONE_WALKER_MUTED_KEY : null;
    }

    public static void register() {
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
        String reason = muteReason(sender);
        if (reason == null) {
            return true;
        }
        sender.sendMessage(Text.translatable(reason), true);
        return false;
    }
}
