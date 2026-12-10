package dev.caecorthus.sparkdlc.client.item.tomato;

import dev.caecorthus.sparkdlc.item.tomato.TomatoRules;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.doctor4t.wathe.api.event.ShouldAllowSuppressedKey;
import net.minecraft.client.MinecraftClient;

/**
 * Client half of the Tomato (西红柿, 2026-12-09), an item of no role, written like the Throwing Knife's
 * ({@code ThrowingKnifeClient}). Wathe suppresses the drop key of a living player while the train HUD is on and asks
 * {@code ShouldAllowSuppressedKey} first; this listener lets the key through when the main hand holds a Tomato the
 * player may throw now ({@link TomatoRules#mayThrow}, the server's own rule: the stack, the round, the cooldown and
 * the player's locks, never a role), with no screen open: inside an inventory screen the key would throw the hovered
 * slot. The vanilla key handler then predicts the drop (the Tomato leaves the hand, the arm swings) and sends the drop
 * action, which the server turns into the throw ({@code ServerPlayNetworkHandlerTomatoDropMixin}); no packet of the
 * mod's is involved. While the Tomato cools down the key stays suppressed, so nothing is predicted that the server
 * would undo. Any listener answering true allows a key, so the registration order does not matter. The sauce over a
 * hit player's screen is {@link TomatoSauceOverlay}; the thrown Tomato's renderer is registered with the other thrown
 * items in {@code SparkDLCClient}.
 * 西红柿（2026-12-09）的客户端部分，它不属于任何职业，写法与飞刀（{@code ThrowingKnifeClient}）相同。列车 HUD 开启时 Wathe 会压制
 * 存活玩家的丢弃键，但会先询问 {@code ShouldAllowSuppressedKey}；本监听器在没有打开任何界面、且主手是此刻可投出的西红柿时放行该键
 * （{@link TomatoRules#mayThrow}，即服务端自己的规则：物品、回合、冷却与玩家身上的锁，从不读取职业）：在物品栏界面里该键会丢出鼠标悬停
 * 的栏位。随后原版按键处理预测丢弃（西红柿离手、挥动手臂）并发送丢弃动作，由服务端把它变成投掷
 * （{@code ServerPlayNetworkHandlerTomatoDropMixin}）；不涉及本模组的任何数据包。西红柿冷却期间该键保持被压制，因此不会预测出服务端
 * 将撤销的结果。任一监听器返回 true 即放行按键，因此注册顺序无关紧要。被砸中者屏幕上的番茄酱见 {@link TomatoSauceOverlay}；投出的
 * 西红柿的渲染器与其他投掷物一起在 {@code SparkDLCClient} 中注册。
 */
public final class TomatoClient {
    private static boolean registered;

    private TomatoClient() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        ShouldAllowSuppressedKey.EVENT.register(keyBinding -> {
            MinecraftClient client = MinecraftClient.getInstance();
            return SparkDlcServerConnection.isConfirmedServer()
                    && client.player != null
                    && keyBinding == client.options.dropKey
                    && client.currentScreen == null
                    && TomatoRules.mayThrow(client.player, client.player.getMainHandStack());
        });
    }
}
