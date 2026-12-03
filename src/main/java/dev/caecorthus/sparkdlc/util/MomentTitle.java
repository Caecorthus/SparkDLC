package dev.caecorthus.sparkdlc.util;

import net.minecraft.network.packet.s2c.play.ClearTitleS2CPacket;
import net.minecraft.network.packet.s2c.play.SubtitleS2CPacket;
import net.minecraft.network.packet.s2c.play.TitleFadeS2CPacket;
import net.minecraft.network.packet.s2c.play.TitleS2CPacket;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import org.jetbrains.annotations.Nullable;

/** Shows the moment's name above its own subtitle. / 显示本次时刻的名称和对应副标题。 */
public final class MomentTitle {
    private MomentTitle() {}

    public static void show(ServerPlayerEntity player, Text title, @Nullable Text subtitle) {
        if (player.networkHandler == null) return;
        player.networkHandler.sendPacket(new ClearTitleS2CPacket(false));
        player.networkHandler.sendPacket(new TitleFadeS2CPacket(10, 100, 10));
        if (subtitle != null) player.networkHandler.sendPacket(new SubtitleS2CPacket(subtitle));
        player.networkHandler.sendPacket(new TitleS2CPacket(title));
    }
}
