package dev.caecorthus.sparkdlc.item.tomato;

import dev.caecorthus.sparkdlc.SparkDlcEntities;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import net.minecraft.entity.Entity;
import net.minecraft.server.world.ServerWorld;

/**
 * The Tomato's lifecycle (an item of no role, so registered from {@code SparkDLC} beside the other free items): a
 * Wathe reset and a death end a trip and wipe the sauce, and the round's end removes every tomato still in the air.
 * Ground tomatoes need nothing: Wathe discards every item entity when a round stops and when the map resets, and
 * {@code ResetPlayer} empties the inventories.
 * 西红柿的生命周期（不属于任何职业的物品，因此与其他自由物品一样由 {@code SparkDLC} 注册）：Wathe 重置与死亡会结束摔倒并清除番茄酱，
 * 回合结束时移除所有仍在空中的西红柿。地上的西红柿无需处理：Wathe 在回合停止与地图重置时会清除所有掉落物实体，{@code ResetPlayer}
 * 会清空背包。
 */
public final class TomatoService {
    private static boolean registered;

    private TomatoService() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        ResetPlayer.EVENT.register(TomatoEffects::clear);
        KillPlayer.AFTER.register((victim, killer, reason) -> TomatoEffects.clear(victim));
        GameEvents.ON_FINISH_FINALIZE.register((world, game) -> {
            if (world instanceof ServerWorld serverWorld) {
                serverWorld.getEntitiesByType(SparkDlcEntities.tomatoProjectile(), entity -> true)
                        .forEach(Entity::discard);
            }
        });
    }
}
