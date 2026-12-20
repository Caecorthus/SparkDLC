package dev.caecorthus.sparkdlc.client.role.civilian.piggod;

import dev.caecorthus.sparkdlc.SparkDlcSounds;
import dev.caecorthus.sparkdlc.role.civilian.piggod.PigChaseMusicS2CPacket;
import dev.caecorthus.sparkdlc.role.civilian.piggod.PigGodRules;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.sound.AbstractSoundInstance;
import net.minecraft.client.sound.SoundManager;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.math.random.Random;

import java.util.HashMap;
import java.util.Map;

/**
 * The caster id only pairs starts and stops: the caster may be outside entity tracking range.
 * 追杀者可能在实体追踪范围外，实体编号只用来配对播放与停止通知。
 */
public final class PigChaseSound extends AbstractSoundInstance {
    private static final int RETRY_TICKS = 10;
    private static final Map<Integer, PigChaseSound> playing = new HashMap<>();
    private final ClientWorld world;
    private final int ticksAtStart;
    private int remainingTicks;

    private PigChaseSound(ClientWorld world, int remainingTicks) {
        super(SparkDlcSounds.PIG_CHASE, SoundCategory.PLAYERS, Random.create());
        this.world = world;
        this.ticksAtStart = remainingTicks;
        this.remainingTicks = remainingTicks;
        this.volume = PigGodRules.SOUND_VOLUME;
        this.pitch = PigGodRules.SOUND_PITCH;
        this.relative = true;
        this.attenuationType = AttenuationType.NONE;
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(PigChaseMusicS2CPacket.ID,
                (packet, context) -> receive(context.client(), packet));
        ClientTickEvents.END_CLIENT_TICK.register(PigChaseSound::update);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> {
            playing.values().forEach(client.getSoundManager()::stop);
            playing.clear();
        }));
    }

    private static void receive(MinecraftClient client, PigChaseMusicS2CPacket packet) {
        PigChaseSound previous = playing.remove(packet.casterId());
        if (previous != null) {
            client.getSoundManager().stop(previous);
        }
        if (packet.remainingTicks() > 0 && client.world != null) {
            PigChaseSound sound = new PigChaseSound(client.world, packet.remainingTicks());
            playing.put(packet.casterId(), sound);
            client.getSoundManager().play(sound);
        }
    }

    private static void update(MinecraftClient client) {
        if (playing.isEmpty() || client.isPaused()) {
            return;
        }
        SoundManager sounds = client.getSoundManager();
        var it = playing.entrySet().iterator();
        while (it.hasNext()) {
            var entry = it.next();
            PigChaseSound sound = entry.getValue();
            sound.remainingTicks--;
            if (client.world != sound.world || sound.remainingTicks <= 0) {
                sounds.stop(sound);
                it.remove();
                continue;
            }
            // A reload or volume change may drop a silent source. Retry at the current playback position.
            // 资源重载或调整音量可能丢弃静音中的声源。按当前进度恢复。
            if (sound.ticksAtStart - sound.remainingTicks >= RETRY_TICKS && !sounds.isPlaying(sound)) {
                PigChaseSound resumed = new PigChaseSound(sound.world, sound.remainingTicks);
                entry.setValue(resumed);
                sounds.play(resumed);
            }
        }
    }

    public float startSeconds() {
        return Math.max(0, PigGodRules.CHASE_TICKS - ticksAtStart) / 20.0F;
    }

    @Override
    public boolean shouldAlwaysPlay() {
        return true;
    }
}
