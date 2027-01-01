package dev.caecorthus.sparkdlc.mixin.role.neutral.newyearpig;

import net.minecraft.advancement.PlayerAdvancementTracker;
import net.minecraft.server.PlayerManager;
import net.minecraft.stat.ServerStatHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Map;
import java.util.UUID;

/** Vanilla caches both at construction, but only evicts logged-in players. / 原版构造时即缓存两者，却只清理登录过的玩家。 */
@Mixin(PlayerManager.class)
public interface NewYearPigPlayerManagerAccessor {
    @Accessor("statisticsMap")
    Map<UUID, ServerStatHandler> sparkdlc$getStatisticsMap();

    @Accessor("advancementTrackers")
    Map<UUID, PlayerAdvancementTracker> sparkdlc$getAdvancementTrackers();
}
