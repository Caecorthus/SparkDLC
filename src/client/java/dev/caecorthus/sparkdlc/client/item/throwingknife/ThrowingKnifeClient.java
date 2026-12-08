package dev.caecorthus.sparkdlc.client.item.throwingknife;

import dev.caecorthus.sparkdlc.SparkDlcEntities;
import dev.caecorthus.sparkdlc.item.throwingknife.ThrowingKnifeRules;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.doctor4t.wathe.api.event.ShouldAllowSuppressedKey;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.entity.FlyingItemEntityRenderer;

/**
 * Client half of the Throwing Knife (2026-12-08). Wathe suppresses the drop key of a living player while the train HUD
 * is on and asks {@code ShouldAllowSuppressedKey} first; this listener lets the key through when the main hand holds a
 * knife the player may throw now ({@link ThrowingKnifeRules#mayThrow}, the server's own rule, which reads no role),
 * with no screen open: inside an inventory screen the key would throw the hovered slot. The vanilla key handler then
 * predicts the drop (the knife leaves the hand) and sends the drop action, which the server turns into the throw
 * ({@code ServerPlayNetworkHandlerThrowingKnifeDropMixin}); no packet of the mod's is involved. Any listener answering
 * true allows a key, so the registration order does not matter. The thrown knife renders its item stack like a
 * vanilla thrown item.
 * 飞刀的客户端部分（2026-12-08）。列车 HUD 开启时 Wathe 会压制存活玩家的丢弃键，但会先询问 {@code ShouldAllowSuppressedKey}；
 * 本监听器在没有打开任何界面、且主手是此刻可投出的飞刀时放行该键（{@link ThrowingKnifeRules#mayThrow}，即服务端自己的规则，不读取
 * 职业）：在物品栏界面里该键会丢出鼠标悬停的栏位。随后原版按键处理预测丢弃（飞刀离手）并发送丢弃动作，由服务端把它变成投掷
 * （{@code ServerPlayNetworkHandlerThrowingKnifeDropMixin}）；不涉及本模组的任何数据包。任一监听器返回 true 即放行按键，因此注册
 * 顺序无关紧要。投出的飞刀像原版投掷物一样渲染其物品。
 */
public final class ThrowingKnifeClient {
    private ThrowingKnifeClient() {
    }

    public static void register() {
        ShouldAllowSuppressedKey.EVENT.register(keyBinding -> {
            MinecraftClient client = MinecraftClient.getInstance();
            return SparkDlcServerConnection.isConfirmedServer()
                    && client.player != null
                    && keyBinding == client.options.dropKey
                    && client.currentScreen == null
                    && ThrowingKnifeRules.mayThrow(client.player, client.player.getMainHandStack());
        });
    }

    public static void registerEntityRenderer() {
        EntityRendererRegistry.register(SparkDlcEntities.throwingKnife(),
                context -> new FlyingItemEntityRenderer<>(context, 1.0F, true));
    }
}
