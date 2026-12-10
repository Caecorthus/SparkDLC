package dev.caecorthus.sparkdlc.client.role.civilian.controlexpert;

import dev.caecorthus.sparkdlc.client.hooks.AbilityKeyBridge;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.caecorthus.sparkdlc.role.civilian.controlexpert.ControlExpertStun;
import dev.caecorthus.sparkdlc.role.civilian.controlexpert.ControlExpertStunRules;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.ScreenHandlerProvider;
import net.minecraft.client.gui.screen.option.GameOptionsScreen;
import net.minecraft.client.gui.screen.option.OptionsScreen;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.KeyBinding;
import org.jetbrains.annotations.Nullable;

/**
 * Client prediction of the stun input lock; the server independently rejects every blocked action. Esc, F-keys,
 * voice-chat keys, mouse look and screen input stay usable. The owner's client unlocks only after the server's
 * zero sync, so it can never unlock early.
 *
 * <p>A light hold ({@code ControlExpertStun.isLightHold}: the Tomato Head's 30 s tomato form, which forbids only
 * moving, using items, the inventory and skills) is the same lock with more keys let through
 * ({@code ControlExpertStunRules.isLightHoldExemptKey}: chat, command, player list, the miscellaneous keys) and the
 * chat screen left open. A full hold beginning on top of a light one is a start edge of its own.</p>
 * 眩晕输入锁的客户端预测；服务端会独立拒绝所有被阻止的行为。Esc、F 键、语音聊天按键、鼠标视角与界面输入
 * 仍可使用。拥有者客户端只在收到服务端的归零同步后才解锁，因此不会提前解锁。
 *
 * <p>轻定身（{@code ControlExpertStun.isLightHold}：特码头 30 秒的西红柿形态，只禁止移动、使用物品、背包与技能）是同一把锁，只是
 * 放行更多按键（{@code ControlExpertStunRules.isLightHoldExemptKey}：聊天、命令、玩家列表、杂项按键），并保留聊天界面。在轻定身
 * 之上开始的完整定身自成一次起始边沿。</p>
 */
public final class ControlExpertStunClient {
    private static boolean registered;
    private static Hold lastHold = Hold.NONE;

    /** How the local player is held, weakest first. / 本地玩家被定身的程度，由弱到强。 */
    enum Hold { NONE, LIGHT, FULL }

    private ControlExpertStunClient() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        // START_CLIENT_TICK runs before handleInputEvents in the same tick, unlike a CCA client tick.
        // START_CLIENT_TICK 在同一刻的 handleInputEvents 之前运行，CCA 客户端 tick 则太晚。
        ClientTickEvents.START_CLIENT_TICK.register(ControlExpertStunClient::tick);
    }

    public static boolean isLocalStunned() {
        MinecraftClient client = MinecraftClient.getInstance();
        return client != null
                && SparkDlcServerConnection.isConfirmedServer()
                && client.player != null
                && ControlExpertStun.isStunned(client.player);
    }

    /** The local player's hold right now. / 本地玩家此刻的定身程度。 */
    static Hold localHold() {
        if (!isLocalStunned()) {
            return Hold.NONE;
        }
        return ControlExpertStun.isLightHold(MinecraftClient.getInstance().player) ? Hold.LIGHT : Hold.FULL;
    }

    /**
     * True when {@code key} must read as released: under a full hold every key outside the voice category, under a
     * light hold every key {@link ControlExpertStunRules#isLightHoldExemptKey} does not let through.
     * {@code key} 需视为未按下时返回 true：完整定身下为语音分类之外的所有按键，轻定身下为
     * {@link ControlExpertStunRules#isLightHoldExemptKey} 未放行的所有按键。
     */
    public static boolean blocksKey(KeyBinding key) {
        return blocksKey(localHold(), key.getCategory(), key.getTranslationKey());
    }

    /** Pure form of {@link #blocksKey(KeyBinding)}. / {@link #blocksKey(KeyBinding)} 的纯函数形式。 */
    static boolean blocksKey(Hold hold, @Nullable String category, @Nullable String translationKey) {
        return switch (hold) {
            case NONE -> false;
            case LIGHT -> !ControlExpertStunRules.isLightHoldExemptKey(category, translationKey);
            case FULL -> !ControlExpertStunRules.isExemptKeyCategory(category);
        };
    }

    /**
     * Backup for handleInputEvents: cancel item use without a release and stop mining every tick of the stun.
     * handleInputEvents 的兜底：在眩晕的每一刻取消物品使用（不触发松手）并停止挖掘。
     */
    public static void settleInput(MinecraftClient client) {
        if (!isLocalStunned()) {
            return;
        }
        ClientPlayerEntity player = client.player;
        if (player != null && player.isUsingItem()) {
            player.clearActiveItem();
        }
        if (client.interactionManager != null) {
            client.interactionManager.cancelBlockBreaking();
        }
    }

    enum Edge { NONE, START, END }

    /**
     * A hold that grows (none to any, light to full) starts; one that ends, ends; a full hold falling back to the
     * light one under it changes nothing that has to be settled.
     * 定身加重（从无到有、从轻到完整）即开始；定身消失即结束；完整定身退回其下的轻定身时没有需要处理的事。
     */
    static Edge edge(Hold before, Hold now) {
        if (now.ordinal() > before.ordinal()) {
            return Edge.START;
        }
        return now == Hold.NONE && before != Hold.NONE ? Edge.END : Edge.NONE;
    }

    /**
     * Pause and option screens stay open; gameplay screens close. Under a light hold the chat screen stays too (a
     * tomato may talk). / 暂停与设置界面保留；游戏玩法界面关闭。轻定身下聊天界面同样保留（西红柿可以说话）。
     */
    static boolean keepsScreenOpen(@Nullable Class<?> screenClass, Hold hold) {
        if (screenClass == null) {
            return false;
        }
        return GameMenuScreen.class.isAssignableFrom(screenClass)
                || OptionsScreen.class.isAssignableFrom(screenClass)
                || GameOptionsScreen.class.isAssignableFrom(screenClass)
                || (hold == Hold.LIGHT && ChatScreen.class.isAssignableFrom(screenClass));
    }

    private static void tick(MinecraftClient client) {
        Hold hold = localHold();
        Edge transition = edge(lastHold, hold);
        lastHold = hold;
        if (transition == Edge.START) {
            onStunStart(client, hold);
        } else if (transition == Edge.END) {
            // Presses made during the stun must not replay afterwards. / 眩晕期间的按键不得在结束后重放。
            drainQueuedPresses(client, Hold.FULL);
        }
    }

    private static void onStunStart(MinecraftClient client, Hold hold) {
        ClientPlayerEntity player = client.player;
        if (player != null && player.isUsingItem()) {
            player.clearActiveItem();
        }
        if (client.interactionManager != null) {
            client.interactionManager.cancelBlockBreaking();
        }
        closeGameplayScreen(client, hold);
        AbilityKeyBridge.reset();
        drainQueuedPresses(client, hold);
    }

    private static void closeGameplayScreen(MinecraftClient client, Hold hold) {
        Screen screen = client.currentScreen;
        if (screen == null || keepsScreenOpen(screen.getClass(), hold)) {
            return;
        }
        // Wathe's inventory and shop are ScreenHandlerProviders but not vanilla HandledScreens.
        // Wathe 的背包与商店实现 ScreenHandlerProvider，但并非原版 HandledScreen。
        if (screen instanceof ScreenHandlerProvider<?> && client.player != null) {
            client.player.closeHandledScreen();
        } else {
            client.setScreen(null);
        }
    }

    /**
     * Zeroes queued presses through the duck interface. It never calls wasPressed in a loop (that would feed other
     * mods' return hooks) and never unpresses keys (that would drop toggle sneak/sprint).
     * 通过鸭子接口清零排队的按键次数。从不循环调用 wasPressed（会触发其他模组的返回钩子），
     * 也不强制松开按键（会丢失切换潜行/疾跑状态）。Only the keys {@code hold} locks are drained.
     * 只清零 {@code hold} 所锁定的按键。
     */
    static void drainQueuedPresses(MinecraftClient client, Hold hold) {
        if (client.options == null) {
            return;
        }
        for (KeyBinding key : client.options.allKeys) {
            if (blocksKey(hold, key.getCategory(), key.getTranslationKey())) {
                ((ControlExpertKeyDrain) key).sparkdlc$discardQueuedPresses();
            }
        }
    }
}
