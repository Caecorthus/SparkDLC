package dev.caecorthus.sparkdlc.role.neutral.dualfaced;

import dev.caecorthus.sparkdlc.SparkDlcSounds;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;

final class DualFacedMusic {
    private DualFacedMusic() {}

    static void bell(ServerWorld world) {
        for (ServerPlayerEntity listener : world.getPlayers()) {
            listener.playSoundToPlayer(SparkDlcSounds.SAINT_BELL, SoundCategory.PLAYERS, 1F, 1F);
        }
    }

    static void tick(ServerWorld world) {
        DualFacedRound round = DualFacedRound.KEY.get(world);
        if (round.entranceTime < 0) return;
        long elapsed = world.getTime() - round.entranceTime;
        if (elapsed == 13 || elapsed == 26) bell(world);
        if (elapsed >= 40) {
            round.entranceTime = -1;
            DualFacedRound.KEY.sync(world);
        }
    }
}
