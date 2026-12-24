package dev.caecorthus.sparkdlc.client.hooks;

import dev.caecorthus.sparkdlc.client.input.InstinctKeyController;
import dev.caecorthus.sparkdlc.client.render.LocalViewerSnapshot;
import dev.caecorthus.sparkdlc.role.witch.WitchFactionRules;
import dev.caecorthus.sparkdlc.role.witch.WitchInstinctPolicy;
import dev.caecorthus.sparkdlc.role.witch.grandwitch.GrandWitchFearService;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.client.WatheClient;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

/**
 * Client-side Fear gates for local keybinds and outgoing role-skill packets.
 * 客户端恐惧拦截：本地按键和发往服务端的角色技能包。
 */
public final class GrandWitchFearClientHooks {
    private static int instinctMessageCooldownTicks;
    private static int skillMessageCooldownTicks;

    private GrandWitchFearClientHooks() {
    }

    public static void tick() {
        if (instinctMessageCooldownTicks > 0) {
            instinctMessageCooldownTicks--;
        }
        if (skillMessageCooldownTicks > 0) {
            skillMessageCooldownTicks--;
        }
    }

    /**
     * Both instinct gates ask this for every rendered entity. Only the viewer-only Fear fact is memoized per world pass
     * ({@link LocalViewerSnapshot}); the key read and the rate-limited message stay per call, because the key can read
     * as released for one target (the sabotage Blackout, the USEC cloak).
     * 两个本能入口会对每个渲染实体询问。只有与观察者有关的恐惧事实按世界 pass 缓存；按键读取与限频提示仍逐次执行，
     * 因为本能键可能只对某个目标视为松开（破坏的熄灯、USEC 隐蔽）。
     */
    public static boolean shouldBlockInstinct() {
        if (!SparkDlcServerConnection.isConfirmedServer()) {
            return false;
        }
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (!LocalViewerSnapshot.localFact(LocalViewerSnapshot.Fact.GRAND_WITCH_FEARED,
                GrandWitchFearClientHooks::isLocalPlayerFeared)) {
            return false;
        }
        // The instinct moodles' probe holds the key for a question, not a press: no message then.
        // 本能 moodle 的探测只是为了提问而视为按住按键，并非玩家按下：此时不发提示。
        if (WatheClient.instinctKeybind != null && !InstinctKeyController.isKeyForced()
                && WatheClient.instinctKeybind.isPressed()) {
            sendInstinctBlocked(player);
        }
        return true;
    }

    private static boolean isLocalPlayerFeared() {
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        return GrandWitchFearService.isPlayerFeared(player) && WitchFactionRules.isAffectedByFear(
                WitchInstinctPolicy.roleForInstinct(player, GameWorldComponent.KEY.get(player.getWorld())));
    }

    public static boolean shouldBlockRoleAbilityKey(KeyBinding keyBinding, boolean originalPressed) {
        if (!SparkDlcServerConnection.isConfirmedServer()
                || !originalPressed
                || keyBinding == null
                || !AbilityKeyBridge.SHARED_ABILITY_TRANSLATION_KEY.equals(keyBinding.getTranslationKey())) {
            return false;
        }
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (!GrandWitchFearService.isPlayerFeared(player)) {
            return false;
        }
        sendSkillBlocked(player);
        return true;
    }

    public static boolean shouldBlockRoleSkillPayload(CustomPayload payload) {
        if (!SparkDlcServerConnection.isConfirmedServer() || payload == null || payload.getId() == null) {
            return false;
        }
        Identifier payloadId = payload.getId().id();
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (!GrandWitchFearService.shouldBlockRoleSkillPayload(player, payloadId)) {
            return false;
        }
        // Per-tick streams (Raven Form crow moves) are dropped silently, like on the server; one-shot skill packets
        // still say "skill blocked". 逐刻数据流（化鸦乌鸦移动）与服务端一样静默丢弃；一次性技能包仍提示“技能被封锁”。
        if (!GrandWitchFearService.isSilentlyBlockedPayload(payloadId)) {
            sendSkillBlocked(player);
        }
        return true;
    }

    private static void sendSkillBlocked(ClientPlayerEntity player) {
        if (player == null || skillMessageCooldownTicks > 0) {
            return;
        }
        skillMessageCooldownTicks = 20;
        player.sendMessage(Text.translatable(GrandWitchFearService.SKILL_BLOCKED_KEY), true);
    }

    private static void sendInstinctBlocked(ClientPlayerEntity player) {
        if (player == null || instinctMessageCooldownTicks > 0) {
            return;
        }
        instinctMessageCooldownTicks = 20;
        player.sendMessage(Text.translatable(GrandWitchFearService.INSTINCT_BLOCKED_KEY), true);
    }
}
