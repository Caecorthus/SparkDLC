package dev.caecorthus.sparkdlc.round.mapreset;

import dev.caecorthus.sparkdlc.mapedit.MapRules.LobbyEffect;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.world.World;

/** Each stay in the shared lobby has its own effect timers. / 每次回到共享大厅都重新计时。 */
final class LobbyEffects {
    private static final Map<ServerPlayerEntity, Map<LobbyEffect, Grant>> VISITS = new WeakHashMap<>();
    private static List<LobbyEffect> rules = List.of();

    private LobbyEffects() { }

    static void register() {
        // Remove immediately on transfer. Apply at the end of the tick, after Wathe has reset the returning player.
        // 切图立即移除，回厅在 Wathe 重置玩家后的刻末发放。
        ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.register((player, from, to) -> leave(player));
        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, player, alive) -> leave(oldPlayer));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> leave(handler.player));
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> configure(List.of()));
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (rules.isEmpty()) return;
            for (var player : server.getPlayerManager().getPlayerList()) refresh(player, server.getTicks());
        });
    }

    static void configure(List<LobbyEffect> next) {
        if (rules.equals(next)) return;
        rules = next;
        for (var visit : VISITS.entrySet()) {
            visit.getValue().entrySet().removeIf(entry -> {
                if (rules.contains(entry.getKey())) return false;
                entry.getValue().remove(visit.getKey(), entry.getKey());
                return true;
            });
        }
        if (rules.isEmpty()) VISITS.clear();
    }

    static void refresh(ServerPlayerEntity player, int tick) {
        var world = player.getServerWorld();
        if (world.getRegistryKey() != World.OVERWORLD || !player.isAlive()
                || GameWorldComponent.KEY.get(world).getGameStatus() != GameWorldComponent.GameStatus.INACTIVE) {
            leave(player);
            return;
        }
        var visit = VISITS.computeIfAbsent(player, ignored -> new HashMap<>());
        for (var rule : rules) {
            var grant = visit.computeIfAbsent(rule, ignored -> new Grant(tick));
            int remaining = rule.seconds() == -1 ? StatusEffectInstance.INFINITE : rule.seconds() * 20 - (tick - grant.start);
            if (rule.seconds() != -1 && remaining <= 0) {
                grant.remove(player, rule);
                continue;
            }
            var type = Registries.STATUS_EFFECT.getEntry(rule.id()).orElse(null);
            if (type == null) continue;
            if (type.value().isInstant()) {
                if (!grant.triggered) {
                    grant.triggered = true;
                    type.value().applyInstantEffect(null, null, player, rule.level() - 1, 1.0);
                }
                continue;
            }
            if (player.hasStatusEffect(type)) continue;
            var instance = new StatusEffectInstance(type, remaining, rule.level() - 1, true, false, true);
            if (player.addStatusEffect(instance)) {
                grant.applied = instance;
                grant.expiresAtAge = player.age + remaining;
            }
        }
    }

    static void leave(ServerPlayerEntity player) {
        var visit = VISITS.remove(player);
        if (visit != null) visit.forEach((rule, grant) -> grant.remove(player, rule));
    }

    private static final class Grant {
        final int start;
        boolean triggered;
        int expiresAtAge;
        StatusEffectInstance applied;

        Grant(int start) { this.start = start; }

        void remove(ServerPlayerEntity player, LobbyEffect rule) {
            var ours = applied;
            applied = null;
            if (ours == null || player.getStatusEffect(ours.getEffectType()) != ours) return;
            // Vanilla upgrades in place and can hide our effect below a stronger one. Keep the other layers intact.
            // 原版会原地升级并把大厅效果压入隐藏链，仅移除大厅发放的那一层。
            if (!(ours.writeNbt() instanceof NbtCompound root)) return;
            NbtCompound parent = null;
            for (var node = root; node != null; node = (NbtCompound) node.get("hidden_effect")) {
                // Even a shorter potion changes the display flags. A longer same-level timer belongs to the potion.
                // 短药水也会改写显示标记。同等级效果超过发放时的到期时间时，保留药水的计时。
                int duration = node.getInt("duration");
                boolean sameTimer = rule.seconds() == -1 ? duration == StatusEffectInstance.INFINITE
                        : duration >= 0 && duration <= expiresAtAge - player.age;
                if (node.getInt("amplifier") == rule.level() - 1 && sameTimer) {
                    var below = (NbtCompound) node.get("hidden_effect");
                    if (parent == null) {
                        if (below == null) {
                            player.removeStatusEffect(ours.getEffectType());
                            return;
                        }
                        below.putString("id", root.getString("id"));
                        root = below;
                    } else if (below == null) parent.remove("hidden_effect");
                    else parent.put("hidden_effect", below);
                    var restored = StatusEffectInstance.fromNbt(root);
                    if (restored != null) player.setStatusEffect(restored, null);
                    return;
                }
                parent = node;
            }
        }
    }
}
