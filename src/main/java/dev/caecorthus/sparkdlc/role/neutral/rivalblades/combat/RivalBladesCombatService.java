package dev.caecorthus.sparkdlc.role.neutral.rivalblades.combat;

import dev.caecorthus.sparkdlc.attack.api.ClassicProtection;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.api.event.KillPlayer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * The duel combat's listeners, registered from the Rival Blades hub: the lunges and clashes once per world tick, the
 * gun evasion's classic hook, and the cleanup of lunges and clashes at round end, a duellist's death or disconnect and
 * server stop. / 决斗战斗的监听器，由对立双刃注册中心注册：每个世界刻推进突进与拼刀，枪击闪避的原模式钩子，以及在对局结束、决斗者
 * 死亡或断线、停服时清理突进与拼刀。
 */
public final class RivalBladesCombatService {
    private static boolean registered;

    private RivalBladesCombatService() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        ServerTickEvents.END_WORLD_TICK.register(RivalBladesCombatService::tick);
        // The gun evasion's classic hook: a KillPlayer.BEFORE listener of the roles' step, after the Pig God's
        // (immunity 16 in SparkDLC.registerProtections). / 枪击闪避的原模式钩子：职业步骤中的 KillPlayer.BEFORE 监听，排在
        // 皮革噶的之后（SparkDLC.registerProtections 中的第 16 项免疫）。
        KillPlayer.BEFORE.register(ClassicProtection.before(RivalBladeEvasion.PROTECTION));
        KillPlayer.AFTER.register(RivalBladesCombatService::afterKill);
        GameEvents.ON_FINISH_FINALIZE.register((world, game) -> clearAll());
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            RivalBladeClashes.cancelFor(handler.getPlayer());
            RivalBladeCombat.forget(handler.getPlayer().getUuid());
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> clearAll());
    }

    private static void tick(ServerWorld world) {
        RivalBladeCombat.tickLunges(world);
        RivalBladeClashes.tick(world);
    }

    private static void afterKill(ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer, Identifier reason) {
        RivalBladeClashes.cancelFor(victim);
        RivalBladeCombat.forget(victim.getUuid());
    }

    private static void clearAll() {
        RivalBladeClashes.clearAll();
        RivalBladeCombat.clearLunges();
    }
}
