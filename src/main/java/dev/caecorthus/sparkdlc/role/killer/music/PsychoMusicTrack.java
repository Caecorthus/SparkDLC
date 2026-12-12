package dev.caecorthus.sparkdlc.role.killer.music;

import dev.caecorthus.sparkdlc.role.killer.catkiller.CatKillerRules;
import dev.caecorthus.sparkdlc.role.killer.remilia.RemiliaRules;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerPsychoComponent;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.world.World;

/** Choose just one theme, independent of player iteration order. Dream's world-wide signal includes the mask.
 * 同时疯魔只选一首，优先级不随玩家遍历顺序改变。巨幕的全场信号包含面具。 */
public enum PsychoMusicTrack {
    NONE, DREAM, REMILIA, CAT_KILLER;

    public static PsychoMusicTrack select(World world, boolean dreamPlaying) {
        if (dreamPlaying) return DREAM;
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        if (game.getGameStatus() != GameWorldComponent.GameStatus.ACTIVE) return NONE;
        PsychoMusicTrack result = NONE;
        for (PlayerEntity player : world.getPlayers()) {
            if (player.isSpectator() || game.isPlayerDead(player.getUuid())
                    || PlayerPsychoComponent.KEY.get(player).getPsychoTicks() <= 0) continue;
            var role = game.getRole(player);
            if (RemiliaRules.isRemilia(role)) return REMILIA;
            if (CatKillerRules.isCatKiller(role)) result = CAT_KILLER;
        }
        return result;
    }
}
