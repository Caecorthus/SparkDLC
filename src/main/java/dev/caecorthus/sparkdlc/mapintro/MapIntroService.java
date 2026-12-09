package dev.caecorthus.sparkdlc.mapintro;

import dev.caecorthus.sparkdlc.round.mapreset.slime.NativeSlimeWorld;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.MapEnhancementsWorldComponent;
import dev.doctor4t.wathe.config.datapack.MapRegistry;
import dev.doctor4t.wathe.config.datapack.MapRegistryEntry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;

/**
 * Sends one authoritative briefing per initialized round, to the players then in the round's world; ordinary welcome
 * messages never replay it and late joiners never receive it.
 * 每个完成初始化的对局发送一份权威简报，发给当时位于该对局世界的玩家；普通欢迎词不会重放它，中途加入的玩家也收不到。
 */
public final class MapIntroService {
    private static boolean registered;
    private static long nextRound;

    private MapIntroService() {
    }

    public static void register() {
        if (registered) return;
        registered = true;
        GameEvents.ON_FINISH_INITIALIZE.register((world, game) -> {
            if (world instanceof ServerWorld serverWorld) {
                MapIntroPayload payload = snapshot(serverWorld, game, ++nextRound);
                for (var player : serverWorld.getPlayers()) {
                    if (ServerPlayNetworking.canSend(player, MapIntroPayload.ID)) {
                        ServerPlayNetworking.send(player, payload);
                    }
                }
            }
        });
    }

    /**
     * Map ids need not equal their dimension ids; use the configured dimension as the lookup key, as Wathe's own map
     * enhancements configuration does.
     * 地图 id 不一定等于其维度 id；与 Wathe 自身的地图增强配置相同，以配置的维度作为查找键。
     */
    static MapIntroPayload snapshot(ServerWorld world, GameWorldComponent game, long round) {
        Identifier dimension = world.getRegistryKey().getValue();
        Identifier logicalMap = NativeSlimeWorld.sourceKey(world).getValue();
        MapRegistryEntry entry = MapRegistry.getInstance().getAllMaps().stream()
                .filter(map -> logicalMap.equals(map.dimensionId())).findFirst().orElse(null);
        String title = entry == null ? "" : entry.displayName();
        String description = entry == null ? "" : entry.description().orElse("");
        int players = game.getAllPlayers().size();
        boolean jumpAllowed = MapEnhancementsWorldComponent.KEY.get(world).getJumpConfig().allowed();
        return new MapIntroPayload(dimension, round, bounded(title, MapIntroPayload.MAX_TITLE_LENGTH),
                bounded(description, MapIntroPayload.MAX_DESCRIPTION_LENGTH), players, jumpAllowed);
    }

    private static String bounded(String text, int limit) {
        String value = text.strip();
        if (value.length() <= limit) return value;
        int end = Character.isHighSurrogate(value.charAt(limit - 1)) ? limit - 1 : limit;
        return value.substring(0, end);
    }
}
