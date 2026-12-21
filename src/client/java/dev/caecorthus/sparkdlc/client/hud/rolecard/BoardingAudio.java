package dev.caecorthus.sparkdlc.client.hud.rolecard;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.gamemode.DrawPreview;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.client.sound.SoundManager;
import net.minecraft.sound.SoundCategory;

import java.util.ArrayList;
import java.util.List;

/**
 * The scene recordings leave footsteps to vanilla. Local aliases keep the opening volume off normal footsteps.
 * 场景录音不含脚步，按步幅另播原版声音。本地别名让开场音量不影响平时的脚步声。
 */
public final class BoardingAudio {
    private static final List<SoundInstance> playing = new ArrayList<>();
    private static int lastAge = -1;

    private BoardingAudio() {
    }

    public static boolean active() {
        return lastAge >= 0;
    }

    public static boolean allows(SoundInstance sound) {
        return !active() || playing.contains(sound);
    }

    static void tick(SoundManager sounds, float masterVolume, PlatformRoute route, int age) {
        if (age <= lastAge) {
            return;
        }
        if (!active()) {
            // Wathe already muted the listener this tick, before the first cue can play.
            // 本刻 Wathe 已将监听者静音，须在第一声之前恢复玩家设置的音量。
            sounds.stopAll();
            sounds.updateSoundVolume(SoundCategory.MASTER, masterVolume);
        }
        // Clock sync can skip a tick. Never replay a whole earlier shot on a late join.
        // 校时可能跳过触发刻；中途加入时不补播已经过去的镜头。
        int from = lastAge < 0 ? age : lastAge + 1;
        lastAge = age;
        if (age >= DrawPreview.ENTRANCE_TICKS) {
            if (from <= DrawPreview.ENTRANCE_TICKS) {
                silence(sounds);
                play(sounds, "train", 1.0F);
            }
            if (from <= BoardingPass.PHONE_READY && age >= BoardingPass.PHONE_READY) {
                play(sounds, "phone", 1.0F);
            }
            return;
        }
        if (age == 0) {
            play(sounds, route.structure, 1.0F);
            return;
        }
        switch (route) {
            case GATE -> action(sounds, from, TicketGate.SCAN, "scan");
            case PASSAGE -> action(sounds, from, PlatformRoute.DOOR_SLIDE, "door");
            case STAIRS -> action(sounds, from, PlatformRoute.CROSS_PORTAL, "portal");
            case STAFF -> action(sounds, from, PlatformRoute.BADGE_READ, "badge");
            case DUCT -> action(sounds, from, PlatformRoute.KICK, "grate");
        }
        if (route.strideAt(from - 1) != route.strideAt(age)) {
            footstep(sounds, route, age);
        }
    }

    private static void action(SoundManager sounds, int from, int cue, String sound) {
        if (from <= cue && cue <= lastAge) {
            silence(sounds);
            play(sounds, sound, 1.0F);
        }
    }

    private static void footstep(SoundManager sounds, PlatformRoute route, int age) {
        // The vent approach already contains the scrape of crawling, not walking.
        // 踢开栅栏前是爬行，管道录音里已有摩擦声，不叠加走路声。
        if (route == PlatformRoute.DUCT && age < PlatformRoute.KICK) {
            return;
        }
        // Floor strips under the camera in staff.nbt and passage.nbt, independent of door timing.
        // 按 staff.nbt 和 passage.nbt 中脚下的地面分段，不以开门时刻代替换地面。
        int z = (int) route.z(age);
        String surface = switch (route) {
            case GATE, STAIRS -> "stone";
            case STAFF -> z < 13 ? "stone" : z == 13 ? "metal" : "carpet";
            case PASSAGE -> switch (z) {
                case 5, 8, 11, 14 -> "stone";
                default -> "metal";
            };
            case DUCT -> "metal";
        };
        play(sounds, surface, 0.82F);
    }

    private static void play(SoundManager sounds, String sound, float volume) {
        SoundInstance instance = new PositionedSoundInstance(SparkDLC.id("boarding." + sound), SoundCategory.MASTER,
                volume, 1.0F, SoundInstance.createRandom(), false, 0, SoundInstance.AttenuationType.NONE, 0, 0, 0, true);
        playing.add(instance);
        sounds.play(instance);
    }

    private static void silence(SoundManager sounds) {
        playing.forEach(sounds::stop);
        playing.clear();
    }

    static void stop(SoundManager sounds) {
        silence(sounds);
        lastAge = -1;
    }
}
