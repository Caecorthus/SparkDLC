package dev.caecorthus.sparkdlc.item.tofana;

import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.attack.api.AttackScope;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerWorldEvents;
import net.minecraft.item.ItemStack;
import net.minecraft.server.PlayerManager;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;

/** Each elixir pays for one ordinary counter-kill. / 每瓶仙液换取一次普通反杀。 */
public final class TofanaProtectionService {
    private static final TofanaRetaliationQueue<ServerPlayerEntity> RETALIATIONS = new TofanaRetaliationQueue<>();
    private static final ArrayDeque<Deferred> DEFERRED = new ArrayDeque<>();
    private static boolean registered;

    private TofanaProtectionService() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        ServerTickEvents.END_SERVER_TICK.register(server -> drainRetaliations());
        GameEvents.ON_FINISH_FINALIZE.register((world, gameComponent) -> DEFERRED.clear());
        ServerWorldEvents.UNLOAD.register((server, world) -> DEFERRED.clear());
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> DEFERRED.clear());
    }

    public static boolean protect(
            ServerPlayerEntity holder,
            @Nullable ServerPlayerEntity attacker,
            boolean forced
    ) {
        boolean distinctPlayerKiller = attacker != null && !holder.getUuid().equals(attacker.getUuid());
        boolean killerPlayingAndAlive = attacker != null && GameFunctions.isPlayerPlayingAndAlive(attacker);
        if (!TofanaRules.canProtect(forced, distinctPlayerKiller, killerPlayingAndAlive)
                || !consumeOne(holder)) {
            return false;
        }

        retaliate(holder, attacker);
        return true;
    }

    private static void retaliate(ServerPlayerEntity holder, ServerPlayerEntity attacker) {
        RETALIATIONS.enqueue(holder, attacker);
        RETALIATIONS.drain(TofanaProtectionService::counterKill);
    }

    private static void counterKill(TofanaRetaliationQueue.Attempt<ServerPlayerEntity> attempt) {
        ServerPlayerEntity attacker = attempt.attacker();
        // A chain can come back to the original victim before Wathe has taken the first kill back. Only that
        // overlap must wait: it would inherit the first hit's answered shields and give it credit for the death.
        // 连环反噬可能在原击杀撤回前回到最初的受害者。仅此时需等原击杀退出，否则会沿用已结算的护盾并把死因记到原攻击上。
        if (AttackScope.current(attacker) != null) {
            DEFERRED.addLast(new Deferred(attempt.holder(), attempt.holder().getServerWorld(), attacker, attacker.getServerWorld()));
        } else if (GameFunctions.isPlayerPlayingAndAlive(attacker)) {
            GameFunctions.killPlayer(attacker, true, attempt.holder(), TofanaRules.DEATH_REASON_ID);
        }
    }

    private static void drainRetaliations() {
        Deferred attempt;
        while ((attempt = DEFERRED.pollFirst()) != null) {
            PlayerManager players = attempt.attackerWorld().getServer().getPlayerManager();
            ServerPlayerEntity holder = players.getPlayer(attempt.holder().getUuid());
            ServerPlayerEntity attacker = players.getPlayer(attempt.attacker().getUuid());
            if ((holder == null || holder.getServerWorld() == attempt.holderWorld())
                    && attacker != null && attacker.getServerWorld() == attempt.attackerWorld()) {
                retaliate(attempt.holder(), attacker);
            }
        }
    }

    private static boolean consumeOne(ServerPlayerEntity holder) {
        for (ItemStack stack : holder.getInventory().offHand) {
            if (consume(stack, holder)) {
                return true;
            }
        }
        for (ItemStack stack : holder.getInventory().main) {
            if (consume(stack, holder)) {
                return true;
            }
        }
        return false;
    }

    private static boolean consume(ItemStack stack, ServerPlayerEntity holder) {
        if (stack.isEmpty() || !stack.isOf(SparkDlcItems.tofanaElixir())) {
            return false;
        }
        stack.decrement(1);
        holder.getInventory().markDirty();
        return true;
    }

    private record Deferred(ServerPlayerEntity holder, ServerWorld holderWorld,
                            ServerPlayerEntity attacker, ServerWorld attackerWorld) {
    }
}
