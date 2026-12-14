package dev.caecorthus.sparkdlc.gamemode.selfselect;

import dev.doctor4t.wathe.game.gamemode.MurderGameMode;
import net.minecraft.util.Identifier;

/**
 * The self-select mode (owner 2026-12-14): a classic murder round in every respect; the opening in which the killers,
 * the Conscience killers, the Witch faction and Team Jiahao pick their own roles is added from the outside by
 * {@link SelfSelectService}, which recognises the round by this mode.
 * 自选模式（所有者 2026-12-14）：在各方面都是一局经典谋杀；杀手、善良杀手、魔女阵营与嘉豪阵营自选身份的开局阶段由
 * {@link SelfSelectService} 从外部加入，它凭此模式识别对局。
 */
public class SelfSelectGameMode extends MurderGameMode {
    public SelfSelectGameMode(Identifier identifier) {
        super(identifier);
    }
}
