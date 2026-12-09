package dev.caecorthus.sparkdlc.gametest;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.SparkDlcSounds;
import dev.caecorthus.sparkdlc.sound.EventSoundGroup;
import dev.caecorthus.sparkdlc.sound.EventSoundVolumeRules;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.registry.Registries;
import net.minecraft.sound.SoundEvent;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;

/**
 * The common half of the Sack Ghost realm's presentation: the realm music's sound event and its event-volume group.
 * Everything else of that presentation is client code (the HUD, the shader, the glyphs, the outline, the fog, the
 * block retexturing); the client audit applies its mixins and compiles its post effect.
 * 布袋鬼里世界表现的公共部分：里世界音乐的声音事件及其事件音量分组。该表现的其余部分都是客户端代码（HUD、着色器、符纹、描边、雾、
 * 方块换肤）；其 mixin 的应用与后处理的编译由客户端审计覆盖。
 */
public final class SackGhostRealmFxGameTest implements FabricGameTest {
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theRealmMusicIsRegisteredWithItsOwnVolumeGroup(TestContext context) {
        Identifier eventId = SparkDLC.id("ambient.sack_ghost_realm_music");
        check(eventId.equals(SparkDlcSounds.SACK_GHOST_REALM_MUSIC_ID),
                "the realm music's event id is sparkdlc:ambient.sack_ghost_realm_music");
        SoundEvent registered = Registries.SOUND_EVENT.get(eventId);
        check(registered != null && registered == SparkDlcSounds.SACK_GHOST_REALM_MUSIC
                && eventId.equals(registered.getId()), "the realm music's sound event is registered under its id");
        check(EventSoundVolumeRules.groupFor(eventId, null) == EventSoundGroup.SACK_GHOST_REALM_MUSIC,
                "the event id belongs to the realm music's volume group");
        check(EventSoundVolumeRules.groupFor(null, SparkDLC.id("ambient/sack_ghost_realm_music"))
                        == EventSoundGroup.SACK_GHOST_REALM_MUSIC,
                "the sound file belongs to the realm music's volume group");
        check("sack_ghost_realm_music".equals(EventSoundGroup.SACK_GHOST_REALM_MUSIC.serializedName())
                        && EventSoundGroup.fromSerialized("sack_ghost_realm_music")
                        == EventSoundGroup.SACK_GHOST_REALM_MUSIC
                        && "option.sparkdlc.event_sound_volume.sack_ghost_realm_music"
                        .equals(EventSoundGroup.SACK_GHOST_REALM_MUSIC.translationKey()),
                "the group is saved as sack_ghost_realm_music and named by its option key");
        // The Cat Killer's music keeps its own group: the new one took nothing over.
        // 猫娘杀手的音乐仍属于自己的分组：新分组没有接管任何已有声音。
        check(EventSoundVolumeRules.groupFor(SparkDlcSounds.CAT_KILLER_PSYCHO_MUSIC_ID, null)
                == EventSoundGroup.CAT_KILLER_PSYCHO_MUSIC, "the Cat Killer's music keeps its group");
        context.complete();
    }

    private static void check(boolean condition, String what) {
        if (!condition) {
            throw new GameTestException(what);
        }
    }
}
