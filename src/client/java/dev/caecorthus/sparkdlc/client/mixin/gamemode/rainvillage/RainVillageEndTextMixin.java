package dev.caecorthus.sparkdlc.client.mixin.gamemode.rainvillage;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.caecorthus.sparkdlc.gamemode.rainvillage.RainVillageEndText;
import dev.doctor4t.wathe.cca.GameRoundEndComponent;
import dev.doctor4t.wathe.client.gui.RoundTextRenderer;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The end title of a Rain-Prayer Village round names the winning side, and the line under it why it won
 * ({@link RainVillageEndText}), instead of the first winner's role. Both change the value Wathe's neutral win has just
 * read, after the faction core's {@code @Redirect}s on the same two reads ({@code FactionWinAnnouncementMixin}), and
 * leave it alone after a round of any other mode.
 * 祈雨村对局的结算标题显示获胜的阵营，其下一句说明获胜原因（{@link RainVillageEndText}），而不是第一名胜者的身份。二者都在阵营核心对
 * 同样两处读取的 {@code @Redirect}（{@code FactionWinAnnouncementMixin}）之后，修改 Wathe 中立胜利刚读取到的值；其他模式的对局之后
 * 不作改动。
 */
@Mixin(RoundTextRenderer.class)
public abstract class RainVillageEndTextMixin {
    @ModifyExpressionValue(
            method = "renderHud",
            at = @At(
                    value = "FIELD",
                    target = "Ldev/doctor4t/wathe/client/gui/RoleAnnouncementTexts$RoleAnnouncementText;winText:Lnet/minecraft/text/Text;"
            )
    )
    private static Text sparkdlc$sideWinTitle(Text original, TextRenderer renderer, ClientPlayerEntity player,
                                              DrawContext context) {
        Text title = RainVillageEndText.title(GameRoundEndComponent.KEY.get(player.getScoreboard()));
        return title != null ? title : original;
    }

    @ModifyExpressionValue(
            method = "renderHud",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/util/Identifier;getPath()Ljava/lang/String;"
            )
    )
    private static String sparkdlc$sideWinLine(String original, TextRenderer renderer, ClientPlayerEntity player,
                                               DrawContext context) {
        String path = RainVillageEndText.linePath(GameRoundEndComponent.KEY.get(player.getScoreboard()));
        return path != null ? path : original;
    }
}
