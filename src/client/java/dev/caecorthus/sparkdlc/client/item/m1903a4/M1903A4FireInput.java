package dev.caecorthus.sparkdlc.client.item.m1903a4;

import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.client.input.MacControlClickRules;
import dev.caecorthus.sparkdlc.client.mixin.input.SelectedSlotFlushInvoker;
import dev.caecorthus.sparkdlc.item.m1903a4.M1903A4Item;
import dev.caecorthus.sparkdlc.net.M1903A4FireC2SPayload;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.util.InputUtil;
import net.minecraft.item.ItemStack;
import org.lwjgl.glfw.GLFW;

/**
 * M1903A4 left-click, client side (owner 2026-12-05: left click fires, raised or from the hip; right click only
 * raises the scope). The input layer of the M16A4 and the AXMC ({@code M16A4ReloadInput}, {@code UsecFireInput}):
 * while the main hand holds the rifle the vanilla attack and block breaking are swallowed, and each fresh attack press
 * that vanilla's own {@code handleInputEvents} drains sends one {@link M1903A4FireC2SPayload} with the crosshair at
 * press time. The press edge is not gated on {@code isUsingItem()}: while the rifle is raised vanilla is in its
 * item-in-use branch, which runs {@code stopUsingItem} only for a released use key and then drains the attack key
 * itself, and that drain is the same wrapped {@code wasPressed()} read as the {@code doAttack} loop's, so a scoped
 * shot and a hip shot take one path. The press is never read anywhere else, so whoever drains the attack key first (a
 * piloted drone, a key lock) keeps it. A held key never repeats: a mouse button makes no edges while held, and a
 * keyboard-bound attack key re-arms only at a tick end that sees it up. Client intent only: the server validates
 * everything about the shot.
 * M1903A4 左键的客户端部分（所有者 2026-12-05：左键开火，举镜或腰射皆可；右键只负责举镜）。沿用 M16A4 与 AXMC 的输入层
 * （{@code M16A4ReloadInput}、{@code UsecFireInput}）：主手持步枪时吞掉原版攻击与方块破坏，原版自己的
 * {@code handleInputEvents} 每取出一次新的攻击按下，就携带按下瞬间的准星朝向发送一次 {@link M1903A4FireC2SPayload}。按下沿
 * 不以 {@code isUsingItem()} 为条件：举枪时原版处于“使用中”分支，该分支只在使用键松开时执行 {@code stopUsingItem}，随后自己
 * 取出攻击键，而这次取出与 {@code doAttack} 循环的读取是同一个被包装的 {@code wasPressed()}，因此开镜射击与腰射走同一条路径。
 * 按键不在别处读取，因此谁先取走攻击键（驾驶中的无人机、按键锁）谁就保有它。按住不放不会重复：按住鼠标键不产生按下沿，绑定
 * 在键盘上的攻击键只有在某个刻末尾观察到其松开时才重新上闸。仅为客户端意图：这一枪的一切都由服务端复核。
 */
public final class M1903A4FireInput {
    /**
     * Armed at every tick end unless a repeating keyboard attack key is held; a fired edge disarms it, so a double
     * click inside one tick sends one packet.
     * 每刻末尾解除闸门，除非按住会重复的键盘攻击键；发射的按下沿会关闭闸门，因此同一刻内的双击只发一个数据包。
     */
    private static boolean armed;

    private M1903A4FireInput() {
    }

    /**
     * Whether the local player's left click belongs to the rifle: it is the main-hand stack and the player is no
     * spectator (a spectator's left click still picks a player to watch). Raised or not makes no difference.
     * 本地玩家的左键是否归步枪所有：步枪是主手物品，且玩家不是旁观者（旁观者的左键仍用于选择观察对象）。是否举枪没有区别。
     */
    public static boolean ownsAttackKey(ClientPlayerEntity player) {
        return !player.isSpectator() && player.getMainHandStack().isOf(SparkDlcItems.m1903a4());
    }

    /** {@code doAttack} HEAD: true swallows the attack. Never fires. / {@code doAttack} HEAD：返回 true 表示吞掉攻击，从不开火。 */
    public static boolean onAttack(MinecraftClient client) {
        ClientPlayerEntity player = client.player;
        return player != null && ownsAttackKey(player);
    }

    /**
     * An attack press that vanilla's {@code handleInputEvents} just drained, in either branch. The only fire path.
     * 原版 {@code handleInputEvents} 刚在任一分支取出的攻击按键。唯一的开火路径。
     */
    public static void onPressEdge(MinecraftClient client) {
        ClientPlayerEntity player = client.player;
        if (player == null || !ownsAttackKey(player) || !armed) {
            return;
        }
        armed = false;
        requestFire(client, player);
    }

    /** {@code handleBlockBreaking} HEAD: true cancels it. / {@code handleBlockBreaking} HEAD：返回 true 表示取消。 */
    public static boolean onBlockBreaking(MinecraftClient client) {
        ClientPlayerEntity player = client.player;
        return player != null && ownsAttackKey(player);
    }

    /**
     * macOS only: keeps Ctrl + left-click (sprint is Left Ctrl) a left press while the rifle is held, so it fires
     * instead of raising the scope. Never fires by itself and never touches a release; see
     * {@link MacControlClickRules#keepsLeftPress}.
     * 仅 macOS：手持步枪时 Ctrl + 左键（疾跑是左 Ctrl）仍是左键，因此是开火而不是举镜。它自身从不开火，也从不改动松开；见
     * {@link MacControlClickRules#keepsLeftPress}。
     */
    public static boolean keepsMacLeftPress(MinecraftClient client, int button, int action,
                                            int pendingRemappedReleases) {
        ClientPlayerEntity player = client.player;
        return MacControlClickRules.keepsLeftPress(
                button == GLFW.GLFW_MOUSE_BUTTON_LEFT,
                action == GLFW.GLFW_PRESS,
                client.currentScreen != null,
                player != null && ownsAttackKey(player),
                pendingRemappedReleases);
    }

    /** End of every client tick on a confirmed server. / 已确认服务器上的每个客户端刻末尾。 */
    public static void tick(MinecraftClient client) {
        armed = !repeatingAttackKeyHeld(client);
    }

    /** Fails closed until the next tick end. / 失败即关闭，直到下一个刻末尾。 */
    public static void reset() {
        armed = false;
    }

    /**
     * True when the attack key is bound to a keyboard key that is physically down (GLFW state, which no key lock or
     * screen hides). Mouse buttons never repeat; a scancode-only key falls back to {@code isPressed()}.
     * 攻击键绑定在键盘键上且该键物理按下时为 true（GLFW 状态，任何按键锁或界面都无法隐藏）。鼠标键从不重复；仅有扫描码的
     * 按键退回 {@code isPressed()}。
     */
    private static boolean repeatingAttackKeyHeld(MinecraftClient client) {
        InputUtil.Key key = KeyBindingHelper.getBoundKeyOf(client.options.attackKey);
        return switch (key.getCategory()) {
            case KEYSYM -> key.getCode() != InputUtil.UNKNOWN_KEY.getCode()
                    && InputUtil.isKeyPressed(client.getWindow().getHandle(), key.getCode());
            case SCANCODE -> client.options.attackKey.isPressed();
            case MOUSE -> false;
        };
    }

    private static void requestFire(MinecraftClient client, ClientPlayerEntity player) {
        ItemStack rifle = player.getMainHandStack();
        boolean canSend = SparkDlcServerConnection.isConfirmedServer()
                && client.getNetworkHandler() != null
                && ClientPlayNetworking.canSend(M1903A4FireC2SPayload.ID);
        if (!M1903A4InputRules.sendsFire(
                client.currentScreen != null,
                client.getCameraEntity() == player,
                player.getItemCooldownManager().isCoolingDown(rifle.getItem()),
                M1903A4Item.getLoadedRounds(rifle),
                canSend)) {
            return;
        }
        // The server fires only the rifle in its main hand, but a hotbar key handled earlier in this tick changed only
        // the client's slot (vanilla sends it at the next tick). Flush it first, as interactItem does, so the server
        // reads the slot before the shot. It sends nothing when the slot is unchanged.
        // 服务端只让其主手中的步枪开火，但本刻早先处理的快捷栏按键只改变了客户端栏位（原版在下一刻才发送）。像 interactItem
        // 一样先同步，服务端便会先读到栏位再处理开火。栏位未变时不发送任何内容。
        if (client.interactionManager != null) {
            ((SelectedSlotFlushInvoker) client.interactionManager).sparkdlc$flushSelectedSlot();
        }
        // Rotation at press time: the attack key is handled before this tick's rotation packet (AXMC precedent).
        // 按下瞬间的朝向：攻击键先于本刻的朝向数据包处理（参照 AXMC）。
        ClientPlayNetworking.send(new M1903A4FireC2SPayload(player.getYaw(), player.getPitch()));
    }
}
