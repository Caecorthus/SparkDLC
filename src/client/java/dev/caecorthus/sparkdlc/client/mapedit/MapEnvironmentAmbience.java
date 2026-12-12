package dev.caecorthus.sparkdlc.client.mapedit;

import dev.doctor4t.wathe.Wathe;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/** Owns custom environment loops; Wathe keeps ownership of its three pre-registered ambience loops. */
public final class MapEnvironmentAmbience {
    private static @Nullable SoundInstance playing;
    private static @Nullable Identifier soundId, worldId;

    private MapEnvironmentAmbience() { }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(MapEnvironmentAmbience::tick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> stop(client));
    }

    public static @Nullable Identifier customSound(@Nullable String configured) {
        if (configured == null || configured.equals("wathe:ambient.train.inside")
                || configured.equals("wathe:ambient.train.outside") || configured.equals("wathe:ambient.ship.outside")) return null;
        return Identifier.tryParse(configured);
    }

    private static void tick(MinecraftClient client) {
        Identifier world = client.world == null ? null : client.world.getRegistryKey().getValue();
        Identifier wanted = client.player == null || world == null ? null
                : customSound(MapEnvironmentClient.ambienceSound(!Wathe.isSkyVisibleAdjacent(client.player)));
        if (java.util.Objects.equals(wanted, soundId) && java.util.Objects.equals(world, worldId)) return;
        stop(client);
        worldId = world;
        soundId = wanted;
        if (wanted == null) return;
        playing = new PositionedSoundInstance(wanted, SoundCategory.AMBIENT, 1, 1, SoundInstance.createRandom(),
                true, 0, SoundInstance.AttenuationType.NONE, 0, 0, 0, true);
        client.getSoundManager().play(playing);
    }

    private static void stop(MinecraftClient client) {
        if (playing != null) client.getSoundManager().stop(playing);
        playing = null; soundId = worldId = null;
    }
}
