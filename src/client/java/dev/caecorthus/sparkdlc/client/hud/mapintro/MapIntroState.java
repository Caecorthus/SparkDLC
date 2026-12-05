package dev.caecorthus.sparkdlc.client.hud.mapintro;

import dev.caecorthus.sparkdlc.client.SparkDLCClient;
import dev.caecorthus.sparkdlc.mapintro.MapIntroPayload;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;

/**
 * Client-thread lifecycle of the map briefing. Data comes only from the round-start server payload; round end, world
 * change and disconnect discard it.
 * 地图简报的客户端线程生命周期。数据只来自开局时服务端发送的数据包；对局结束、切换世界与断开连接时丢弃。
 */
public final class MapIntroState {
    private static final Playback PLAYBACK = new Playback();
    private static MapIntroPayload content;
    private static ClientWorld sourceWorld;

    private MapIntroState() {
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(MapIntroPayload.ID, (payload, context) -> {
            var handler = context.player().networkHandler;
            context.client().execute(() -> {
                MinecraftClient client = context.client();
                if (client.getNetworkHandler() != handler || client.world == null
                        || !payload.world().equals(client.world.getRegistryKey().getValue())) return;
                if (PLAYBACK.begin(payload.round())) {
                    content = payload;
                    sourceWorld = client.world;
                    MapIntroHud.invalidate();
                }
            });
        });
        ClientTickEvents.END_CLIENT_TICK.register(MapIntroState::tick);
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> clear());
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) ->
                SparkDLCClient.runSessionCleanup(client, handler, MapIntroState::clear));
        MapIntroHud.register();
    }

    private static void tick(MinecraftClient client) {
        if (content == null) return;
        if (client.world != sourceWorld || client.player == null) {
            clear();
            return;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(client.world);
        PLAYBACK.tick(game.getGameStatus() == GameWorldComponent.GameStatus.STARTING,
                game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE, game.getFade() <= 0, client.isPaused());
        if (!PLAYBACK.present()) {
            content = null;
            sourceWorld = null;
            MapIntroHud.invalidate();
        }
    }

    private static void clear() {
        PLAYBACK.reset();
        content = null;
        sourceWorld = null;
        MapIntroHud.invalidate();
    }

    static float age(float tickDelta) {
        return PLAYBACK.age(tickDelta);
    }

    static MapIntroPayload content() {
        return content;
    }

    /**
     * The actual playback clock, kept independent of Minecraft so lifecycle edges can be tested directly.
     * 实际的播放时钟，与 Minecraft 无关，以便直接测试生命周期的边界情况。
     */
    static final class Playback {
        private long round = -1;
        private int age = -1;
        private boolean waiting;

        boolean begin(long round) {
            if (round <= this.round) return false;
            this.round = round;
            waiting = true;
            age = -1;
            return true;
        }

        void tick(boolean starting, boolean active, boolean pastFade, boolean paused) {
            if (!present()) return;
            if (!starting && !active) {
                waiting = false;
                age = -1;
            } else if (!paused && active && pastFade) {
                if (waiting) {
                    waiting = false;
                    age = 0;
                } else if (++age > MapIntroRules.END_TICKS) {
                    age = -1;
                }
            }
        }

        boolean present() {
            return waiting || age >= 0;
        }

        float age(float tickDelta) {
            return age < 0 ? -1.0F : age + tickDelta;
        }

        void reset() {
            round = -1;
            age = -1;
            waiting = false;
        }
    }
}
