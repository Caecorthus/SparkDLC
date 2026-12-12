package dev.caecorthus.sparkdlc.role.civilian.piggod;

import dev.caecorthus.sparkdlc.SparkDlcSounds;
import dev.caecorthus.sparkdlc.role.civilian.blind.perception.BlindSoundPerception;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;

import java.util.Collection;
import java.util.HashSet;
import java.util.Set;

/**
 * One start per listener when the moving caster first comes within earshot. Until tracking ends, the client
 * can mute and resume the same clip locally, even across repeated crossings of the 16-block boundary.
 * 每名听众首次进入移动中的追杀者的可闻范围时收到一次播放通知。实体仍在追踪中时，即使反复进出 16 格，
 * 客户端也只调整同一段音乐的音量。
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
        Collection<ServerPlayerEntity> tracking = PlayerLookup.tracking(caster);
        // Unloading the caster discards the client sound. A new tracker needs a fresh start at the current offset.
        // 追杀者实体卸载时客户端会丢弃声源，重新追踪时要按当前进度补发。
        listeners.removeIf(listener -> listener != caster && !tracking.contains(listener));
        startFor(caster, caster, remainingTicks);
        for (ServerPlayerEntity listener : tracking) {
            if (PigGodRules.inChaseSoundRange(listener.squaredDistanceTo(caster))) {
                startFor(caster, listener, remainingTicks);
            }
        }
    }

    private void startFor(ServerPlayerEntity caster, ServerPlayerEntity listener, int remainingTicks) {
        if (listeners.add(listener)) {
            ServerPlayNetworking.send(listener, new PigChaseMusicS2CPacket(caster.getId(), remainingTicks));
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
