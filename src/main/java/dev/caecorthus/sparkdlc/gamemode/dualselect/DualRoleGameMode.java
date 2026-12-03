package dev.caecorthus.sparkdlc.gamemode.dualselect;

import dev.doctor4t.wathe.game.gamemode.MurderGameMode;
import net.minecraft.util.Identifier;

/**
 * The dual-select mode: a classic murder round in every respect; the opening pick is added from the outside by
 * {@link DualSelectService}, which recognises the round by this mode. Nothing in Wathe or the mod compares a mode
 * with {@code WatheGameModes.MURDER}, so the subclass gains and loses nothing else.
 * 双选模式：在各方面都是一局经典谋杀；开局抉择由 {@link DualSelectService} 从外部加入，它凭此模式识别对局。Wathe 与本模组都不会
 * 把模式与 {@code WatheGameModes.MURDER} 比较，因此这个子类不会因此多得或缺少任何东西。
 */
public class DualRoleGameMode extends MurderGameMode {
    public DualRoleGameMode(Identifier identifier) {
        super(identifier);
    }
}
