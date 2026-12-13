package dev.caecorthus.sparkdlc.client.role.civilian.piggod;

import dev.caecorthus.sparkdlc.SparkDlcSounds;
import dev.caecorthus.sparkdlc.role.civilian.piggod.PigChaseMusicS2CPacket;
import dev.caecorthus.sparkdlc.role.civilian.piggod.PigGodRules;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.sound.EntityTrackingSoundInstance;
import net.minecraft.client.sound.SoundManager;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.sound.SoundCategory;

import java.util.HashMap;
import java.util.Map;

/** One stereo clip per chasing player, including the local player. / 每名追杀者各自播放一段立体声音乐，包括自己。 */
public final class PigChaseSound extends EntityTrackingSoundInstance {
    private static final int RETRY_TICKS = 10;
    private static final Map<Integer, PigChaseSound> playing = new HashMap<>();
    private final PlayerEntity caster;
    private final int ticksAtStart;
    private int remainingTicks;

    private PigChaseSound(PlayerEntity caster, PlayerEntity listener, int remainingTicks) {
        super(SparkDlcSounds.PIG_CHASE, SoundCategory.PLAYERS, PigGodRules.chaseVolume(listener.squaredDistanceTo(caster)),
                PigGodRules.SOUND_PITCH, caster, caster.getRandom().nextLong());
        this.caster = caster;
        this.ticksAtStart = remainingTicks;
        this.remainingTicks = remainingTicks;
        // Stereo ignores OpenAL distance attenuation. Apply it once here, including for mono resource packs.
        // 立体声不受 OpenAL 距离衰减影响。统一手动衰减，资源包换成单声道也只衰减一次。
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
        if (packet.remainingTicks() > 0 && client.world != null && client.player != null
                && client.world.getEntityById(packet.casterId()) instanceof PlayerEntity caster) {
            PigChaseSound sound = new PigChaseSound(caster, client.player, packet.remainingTicks());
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
            if (client.player == null || client.world != sound.caster.getWorld() || sound.caster.isRemoved()
                    || sound.remainingTicks <= 0) {
                sounds.stop(sound);
                it.remove();
                continue;
            }
            // A reload or volume change may drop a silent source. Retry in range at the current playback position.
            // 资源重载或调整音量可能丢弃静音中的声源。回到范围内时按当前进度恢复。
            if (sound.ticksAtStart - sound.remainingTicks >= RETRY_TICKS && !sounds.isPlaying(sound)
                    && PigGodRules.inChaseSoundRange(client.player.squaredDistanceTo(sound.caster))) {
                PigChaseSound resumed = new PigChaseSound(sound.caster, client.player, sound.remainingTicks);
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

    @Override
    public void tick() {
        super.tick();
        PlayerEntity listener = MinecraftClient.getInstance().player;
        volume = listener == null ? 0.0F : PigGodRules.chaseVolume(listener.squaredDistanceTo(caster));
    }
}
