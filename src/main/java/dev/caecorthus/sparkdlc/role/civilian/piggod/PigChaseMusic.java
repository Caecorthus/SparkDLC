package dev.caecorthus.sparkdlc.role.civilian.piggod;

import dev.caecorthus.sparkdlc.SparkDlcSounds;
import dev.caecorthus.sparkdlc.role.civilian.blind.perception.BlindSoundPerception;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;

import java.util.HashSet;
import java.util.Set;

/**
 * Everyone in the round world hears the chase once, including late arrivals at the current playback position.
 * 对局世界内的所有人都能听到追杀音乐。每人只播放一次，中途进场的玩家从当前进度开始听。
 */
public final class PigChaseMusic {
    private final Set<ServerPlayerEntity> listeners = new HashSet<>();

    void start(ServerPlayerEntity caster, int remainingTicks) {
        // Keep the public cast's single Blind perception pulse despite using per-listener audio packets.
        // 自定义声音包不经过世界音效钩子，施放时保留一次盲人声音感知。
        BlindSoundPerception.onEntitySound(caster.getServerWorld(), null, caster,
                Registries.SOUND_EVENT.getEntry(SparkDlcSounds.PIG_CHASE), SoundCategory.PLAYERS);
        tick(caster, remainingTicks);
    }

    void tick(ServerPlayerEntity caster, int remainingTicks) {
        listeners.removeIf(listener -> listener.isRemoved() || listener.getWorld() != caster.getWorld());
        for (ServerPlayerEntity listener : caster.getServerWorld().getPlayers()) {
            if (listeners.add(listener)) {
                ServerPlayNetworking.send(listener, new PigChaseMusicS2CPacket(caster.getId(), remainingTicks));
            }
        }
    }

    void stop(ServerPlayerEntity caster) {
        PigChaseMusicS2CPacket stop = new PigChaseMusicS2CPacket(caster.getId(), 0);
        for (ServerPlayerEntity listener : listeners) {
            ServerPlayNetworking.send(listener, stop);
        }
        listeners.clear();
    }
}
