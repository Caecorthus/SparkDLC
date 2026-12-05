package dev.caecorthus.sparkdlc.client.item.pistol;

import dev.caecorthus.sparkdlc.client.config.SparkDlcClientSettings;
import dev.caecorthus.sparkdlc.client.input.MacControlClickRules;
import dev.caecorthus.sparkdlc.client.role.killer.serialkiller.SerialPistolDualFire;
import dev.caecorthus.sparkdlc.config.SparkDlcClientConfig.GunFireButton;
import dev.caecorthus.sparkdlc.item.pistol.Pistols;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import org.lwjgl.glfw.GLFW;

/**
 * The chosen fire button of the guns in {@code sparkdlc:fire_button_guns} ({@code item.pistol.Pistols}: the pistols and
 * the double-barrel shotgun). By default ({@link GunFireButton#RIGHT}, owner 2026-12-05) every hook here stands aside
 * and those guns fire with vanilla's right click, as in Wathe; only the Serial Killer's off-hand fallback
 * ({@link #rightClickFiresOffHand}) answers. With the client setting on {@link GunFireButton#LEFT} (and from 2026-12-03
 * to 2026-12-05 for every pistol) the left button fires them: while the main hand holds one, an attack press makes the
 * same call a right click makes, vanilla
 * {@code ClientPlayerInteractionManager.interactItem}, so everything the shot went through stays exactly as it was:
 * the client cooldown check (and the Dual-Faced weapons' replacement of it), Fabric's {@code UseItemCallback} locks on
 * both sides, the item's {@code use} with every hook inside it (targets, recoil, the gun's own packet), the vanilla
 * use packet with the press-time rotation and the slot flush in front of it, and the server's half of {@code use}
 * (which is the shot itself for the Sphinx Hao "hand" gun and XiaKe's gun). Nothing new is sent, and the server
 * cannot tell the two buttons apart.
 *
 * <p>The input layer is the one every left-click weapon uses (the AXMC's {@code UsecFireInput}): one fire path, an
 * attack press edge that vanilla drains in {@code handleInputEvents} in either branch; {@code doAttack} is swallowed
 * (no attack, no swing) and {@code handleBlockBreaking} cancelled while a pistol is in the main hand. One shot per
 * press: a held mouse button makes no edges and the latch ignores a keyboard key's auto-repeat, where a held right
 * click repeats the use every 4 ticks. No shot while an item is in use ({@link PistolInputRules#usesOnPress}).
 * The stun, Seeker, Kidnapper, crow, Rift, drone and Last Escape key locks make the attack key read as released or
 * drain its presses first, so they win. A right click then uses none of those guns in either hand
 * ({@link #refusesRightClick}); it still opens doors and talks to entities, and falls through to the other hand.</p>
 *
 * <p>Hands: the main hand, or the Serial Killer's off-hand left pistol while the main one cools down
 * ({@link SerialPistolDualFire}). Wathe's receivers read only the main hand, as before.</p>
 *
 * {@code sparkdlc:fire_button_guns} 中的枪（{@code item.pistol.Pistols}：各把手枪与双管猎枪）所选的开火键。默认
 * （{@link GunFireButton#RIGHT}，所有者 2026-12-05）这里的钩子全部让开，这些枪与 Wathe 一样用原版右键开火；只有连环杀手的
 * 副手回退（{@link #rightClickFiresOffHand}）作答。客户端设置为 {@link GunFireButton#LEFT} 时（以及 2026-12-03 至 2026-12-05
 * 期间对每把手枪）由左键开火：主手持此类枪时，攻击按键会做出右键所做的同一次调用，即原版
 * {@code ClientPlayerInteractionManager.interactItem}，因此一枪经过的一切都保持原样：客户端冷却检查（以及双面人武器对它的替换）、
 * 两端 Fabric {@code UseItemCallback} 上的各种锁、物品的 {@code use} 及其内部的每个钩子（目标、后坐、枪自己的数据包）、带有按下
 * 瞬间朝向的原版使用数据包及其之前的栏位同步，以及服务端那一半 {@code use}（对狮身豪“手”枪和侠客的枪而言，那就是开枪本身）。
 * 不发送任何新内容，服务端也分不出是哪个键。
 *
 * <p>输入层即所有左键武器所用的那一层（AXMC 的 {@code UsecFireInput}）：只有一条发射路径，即原版在 {@code handleInputEvents}
 * 两个分支之一中取出的攻击按下沿；主手持手枪时吞掉 {@code doAttack}（不攻击、不挥手），取消 {@code handleBlockBreaking}。每次
 * 按下一枪：按住鼠标键不产生按下沿，闸门忽略键盘自动重复；按住右键则会每 4 刻重复使用。物品使用中不开枪
 * （{@link PistolInputRules#usesOnPress}）。眩晕、搜寻者、绑匪、乌鸦、裂隙、无人机与最后逃生的按键锁会先让攻击键读作未按下或
 * 取走其按键，因此它们优先。此时右键不再使用任一只手上的这些枪（{@link #refusesRightClick}）；它仍可开门、与实体交互，并落到另一只手。</p>
 *
 * <p>手：主手；或主手枪冷却时连环杀手副手的左手枪（{@link SerialPistolDualFire}）。Wathe 的接收端照旧只读主手。</p>
 */
public final class PistolLeftClick {
    /**
     * Fire gate, as the AXMC's {@code UsecFireLatch}: an edge seen with such a gun in the main hand fires once and
     * disarms the gate until a tick end that sees no auto-repeating attack key held. Starts closed.
     * 发射闸门，同 AXMC 的 {@code UsecFireLatch}：主手持此类枪时观察到的按下沿开火一次，并关闭闸门，直到某个刻末尾没有观察到按住
     * 会自动重复的攻击键。初始为关闭。
     */
    private static boolean armed;
    private static boolean registered;

    private PistolLeftClick() {
    }

    /** End-of-tick latch and the session resets. / 刻末尾的闸门处理与会话重置。 */
    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        ClientTickEvents.END_CLIENT_TICK.register(PistolLeftClick::tick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> reset());
        // Also on JOIN: a proxy backend switch re-joins without a disconnect.
        // JOIN 时同样重置：代理切换后端时不会断线而是重新加入。
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> reset());
    }

    /** Whether the player chose the left button. / 玩家是否选择了左键。 */
    public static boolean leftButtonFires() {
        return SparkDlcClientSettings.gunFireButton() == GunFireButton.LEFT;
    }

    /**
     * Whether the left button fires the main-hand gun now: the setting is on the left button and the main hand holds a
     * gun of {@code sparkdlc:fire_button_guns}. Every left-click hook here answers only then.
     * 此刻左键是否开主手的枪：设置为左键，且主手持 {@code sparkdlc:fire_button_guns} 中的枪。这里的每个左键钩子只在此时作答。
     */
    public static boolean leftFiresMainHand(ClientPlayerEntity player) {
        return player != null && leftButtonFires() && Pistols.takesFireButton(player.getMainHandStack());
    }

    /**
     * The key that is the trigger of these guns now: the attack key on the left button, else the use key. For a held
     * trigger (the Bandit's long barrel).
     * 此刻这些枪的扳机键：选左键时为攻击键，否则为使用键。用于需要扣住的扳机（土匪的长枪管）。
     */
    public static KeyBinding triggerKey(MinecraftClient client) {
        return leftButtonFires() ? client.options.attackKey : client.options.useKey;
    }

    /**
     * {@code doAttack} HEAD: true swallows the attack (vanilla gets false). It never fires; the press that led here was
     * already seen as an edge by {@link #onPressEdge}.
     * {@code doAttack} HEAD：返回 true 表示吞掉本次攻击。它从不开火：引出此调用的按键已由 {@link #onPressEdge} 处理。
     */
    public static boolean onAttack(MinecraftClient client) {
        return leftFiresMainHand(client.player);
    }

    /**
     * An attack press that vanilla's {@code handleInputEvents} just drained, in either branch. The only fire path.
     * 原版 {@code handleInputEvents} 刚在任一分支取出的攻击按键。唯一的开火路径。
     */
    public static void onPressEdge(MinecraftClient client) {
        ClientPlayerEntity player = client.player;
        if (!leftFiresMainHand(player) || !armed) {
            return;
        }
        armed = false;
        if (client.interactionManager == null || !PistolInputRules.usesOnPress(
                client.currentScreen != null,
                player.isSpectator(),
                client.getCameraEntity() == player,
                player.isUsingItem())) {
            return;
        }
        Hand hand = SerialPistolDualFire.firesOffHand(player) ? Hand.OFF_HAND : Hand.MAIN_HAND;
        ActionResult result = client.interactionManager.interactItem(player, hand);
        // What doItemUse does after an accepted use, minus resetEquipProgress: a shot plays no equip animation (Wathe
        // and the guns' own equip mixins cancel it on the right click). / 与 doItemUse 在使用被接受后所做的相同，只是没有
        // resetEquipProgress：开枪不播装备动画（右键时由 Wathe 与各枪自己的装备 mixin 取消它）。
        if (result.isAccepted() && result.shouldSwingHand()) {
            player.swingHand(hand);
        }
    }

    /**
     * {@code handleBlockBreaking} HEAD: true cancels it (no mining or swinging). Never fires.
     * {@code handleBlockBreaking} HEAD：返回 true 表示取消（不挖掘、不挥手）。从不开火。
     */
    public static boolean onBlockBreaking(MinecraftClient client) {
        return leftFiresMainHand(client.player);
    }

    /**
     * {@code doItemUse}'s own {@code interactItem} call for one hand: true refuses it (PASS, nothing sent), so on the
     * left button a right click never uses such a gun and vanilla goes on to the other hand. The left click calls
     * {@code interactItem} directly and is not refused. On the right button nothing is refused.
     * {@code doItemUse} 自己对某只手的 {@code interactItem} 调用：返回 true 时拒绝（PASS，不发送任何内容），于是选左键时右键从不
     * 使用此类枪，原版继续尝试另一只手。左键直接调用 {@code interactItem}，不受此拒绝。选右键时什么都不拒绝。
     */
    public static boolean refusesRightClick(MinecraftClient client, Hand hand) {
        ClientPlayerEntity player = client.player;
        return player != null && leftButtonFires() && Pistols.takesFireButton(player.getStackInHand(hand));
    }

    /**
     * {@code doItemUse}, right before its first {@code interactItem} (block and entity interactions already passed): on
     * the right button, true when this right click belongs to the Serial Killer's off-hand left pistol
     * ({@link SerialPistolDualFire#firesOffHand}); the caller then uses the off hand and ends the click, as the right
     * click did before 2026-12-03. On the left button {@link #onPressEdge} picks the hand instead.
     * {@code doItemUse} 第一次 {@code interactItem} 之前（方块与实体交互均未接受）：选右键时，本次右键应交给连环杀手副手左手枪
     * （{@link SerialPistolDualFire#firesOffHand}）时为 true；调用方随后使用副手并结束本次点击，与 2026-12-03 之前的右键相同。
     * 选左键时改由 {@link #onPressEdge} 选手。
     */
    public static boolean rightClickFiresOffHand(MinecraftClient client) {
        ClientPlayerEntity player = client.player;
        return player != null && !leftButtonFires() && SerialPistolDualFire.firesOffHand(player);
    }

    /**
     * {@code Mouse.onMouseButton}, at its only {@code IS_SYSTEM_MAC} read (macOS only): true keeps this left press as
     * button 0, so Ctrl + left click (sprint is Left Ctrl) fires like a plain left click; see
     * {@link MacControlClickRules#keepsLeftPress}.
     * {@code Mouse.onMouseButton} 中唯一一次读取 {@code IS_SYSTEM_MAC} 处（仅 macOS）：返回 true 时本次左键按下保持为按键 0，于是
     * Ctrl + 左键（疾跑是左 Ctrl）像普通左键一样开火；见 {@link MacControlClickRules#keepsLeftPress}。
     */
    public static boolean keepsMacLeftPress(MinecraftClient client, int button, int action,
                                            int pendingRemappedReleases) {
        return MacControlClickRules.keepsLeftPress(
                button == GLFW.GLFW_MOUSE_BUTTON_LEFT,
                action == GLFW.GLFW_PRESS,
                client.currentScreen != null,
                leftFiresMainHand(client.player),
                pendingRemappedReleases);
    }

    private static void tick(MinecraftClient client) {
        armed = !repeatingAttackKeyHeld(client);
    }

    private static void reset() {
        armed = false;
    }

    /**
     * True when the attack key is bound to a keyboard key that is physically down (GLFW state, which no key lock or
     * screen hides). Mouse buttons never repeat; a scancode-only key falls back to {@code isPressed()}. The same check
     * as the AXMC's, the launcher's and the M32's private copies.
     * 攻击键绑定在键盘键上且该键物理按下时为 true（GLFW 状态，任何按键锁或界面都无法隐藏）。鼠标键从不重复；仅有扫描码的按键退回
     * {@code isPressed()}。与 AXMC、炮筒、M32 各自的私有副本相同。
     */
    private static boolean repeatingAttackKeyHeld(MinecraftClient client) {
        if (client.getWindow() == null) {
            return false;
        }
        InputUtil.Key key = KeyBindingHelper.getBoundKeyOf(client.options.attackKey);
        return switch (key.getCategory()) {
            case KEYSYM -> key.getCode() != InputUtil.UNKNOWN_KEY.getCode()
                    && InputUtil.isKeyPressed(client.getWindow().getHandle(), key.getCode());
            case SCANCODE -> client.options.attackKey.isPressed();
            case MOUSE -> false;
        };
    }
}
