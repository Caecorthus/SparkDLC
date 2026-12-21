package dev.caecorthus.sparkdlc.sound;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.util.Identifier;

/**
 * Catalog Implementation for the event sounds of Wathe, NoellesRoles and the mod itself.
 * Wathe、NoellesRoles 与本模组自身事件声音的目录实现。
 *
 * Dotted event ids and slash resource ids stay separate here, while
 * EventSoundVolumeRules remains the stable caller-facing lookup Interface.
 * 点号事件 id 和斜杠资源 id 在这里分列维护，EventSoundVolumeRules 保持稳定的调用方查询接口。
 */
final class EventSoundCatalog {
    private final Map<Identifier, EventSoundGroup> eventIdGroups;
    private final Map<Identifier, EventSoundGroup> resourceIdGroups;

    private EventSoundCatalog(List<CatalogGroup> groups) {
        Map<Identifier, EventSoundGroup> eventIdGroups = new HashMap<>();
        Map<Identifier, EventSoundGroup> resourceIdGroups = new HashMap<>();
        for (CatalogGroup group : groups) {
            group.indexInto(eventIdGroups, resourceIdGroups);
        }
        validateCrossFamilyOwnership(eventIdGroups, resourceIdGroups);
        this.eventIdGroups = Map.copyOf(eventIdGroups);
        this.resourceIdGroups = Map.copyOf(resourceIdGroups);
    }

    static EventSoundCatalog createDefault() {
        return new EventSoundCatalog(List.of(
                group(EventSoundGroup.PSYCHO_MODE,
                        eventIds("wathe",
                                "ambient.psycho_drone"
                        ),
                        resourceIds("wathe",
                                "ambient/psycho_drone"
                        )
                ),
                group(EventSoundGroup.CORRUPT_COP_MOMENT,
                        eventIds("noellesroles",
                                "ambient.corrupt_cop_execution",
                                "music.corrupt_cop_moment_1",
                                "music.corrupt_cop_moment_2"
                        ),
                        resourceIds("noellesroles",
                                "ambient/manba_out",
                                "ambient/kemiao",
                                "ambient/boyi",
                                "ambient/donk"
                        )
                ),
                // The Sniper's prone-kill tell plays the Corrupt Cop's "kemiao" clip, so it follows the slider that owns
                // the clip. / 狙击手趴着击杀的暴露音播放黑警的「颗秒」音频，因此跟随拥有该音频的滑块。
                group(EventSoundGroup.CORRUPT_COP_MOMENT,
                        eventIds("sparkdlc",
                                "role.sniper.prone_kill"
                        ),
                        resourceIds("sparkdlc")
                ),
                group(EventSoundGroup.JESTER_MOMENT,
                        eventIds("noellesroles",
                                "ambient.jester_laugh",
                                "music.jester_moment"
                        ),
                        resourceIds("noellesroles",
                                "ambient/jester_laugh",
                                "ambient/dbd_jester"
                        )
                ),
                group(EventSoundGroup.TRAIN_INSIDE,
                        eventIds("wathe",
                                "ambient.train.inside"
                        ),
                        resourceIds("wathe",
                                "ambient/train_inside"
                        )
                ),
                // The ship map's outside loop is the same kind of sound as the train's, not a horn.
                // 船图的车外循环音与列车车外音是同一类声音，不是汽笛。
                group(EventSoundGroup.TRAIN_OUTSIDE,
                        eventIds("wathe",
                                "ambient.train.outside",
                                "ambient.ship.outside"
                        ),
                        resourceIds("wathe",
                                "ambient/train_outside",
                                "ambient/ship_outside"
                        )
                ),
                group(EventSoundGroup.TRAIN_HORN,
                        eventIds("wathe",
                                "ambient.train.horn"
                        ),
                        resourceIds("wathe",
                                "ambient/train_horn"
                        )
                ),
                group(EventSoundGroup.BLACKOUT,
                        eventIds("wathe",
                                "ambient.blackout"
                        ),
                        resourceIds("wathe",
                                "ambient/blackout"
                        )
                ),
                group(EventSoundGroup.ROUND_MUSIC,
                        eventIds("wathe",
                                "ui.riser",
                                "ui.piano",
                                "ui.piano_stinger",
                                "ui.piano_win",
                                "ui.piano_lose"
                        ),
                        resourceIds("wathe",
                                "ui/riser",
                                "ui/piano",
                                "ui/piano_stinger",
                                "ui/piano_win",
                                "ui/piano_lose"
                        )
                ),
                group(EventSoundGroup.ROUND_MUSIC,
                        eventIds("sparkdlc",
                                "boarding.stone", "boarding.metal", "boarding.carpet",
                                "boarding.gate", "boarding.scan", "boarding.passage", "boarding.door",
                                "boarding.stairs", "boarding.portal", "boarding.staff", "boarding.badge",
                                "boarding.duct", "boarding.grate", "boarding.train", "boarding.phone"
                        ),
                        resourceIds("sparkdlc",
                                "boarding/gate", "boarding/scan", "boarding/passage", "boarding/door",
                                "boarding/stairs", "boarding/portal", "boarding/staff", "boarding/badge",
                                "boarding/duct", "boarding/grate", "boarding/train", "boarding/phone"
                        )
                ),
                group(EventSoundGroup.SHADOW_JESTER_FINALE,
                        eventIds("sparkdlc",
                                "ambient.shadow_jester"
                        ),
                        resourceIds("sparkdlc",
                                "ambient/shadow_jester"
                        )
                ),
                group(EventSoundGroup.VULTURE_CURSE,
                        eventIds("sparkdlc",
                                "vulture.super_curse",
                                "vulture.super_curse_helium",
                                "vulture.death_scream",
                                "vulture.death_scream_helium"
                        ),
                        resourceIds("sparkdlc",
                                "vulture/super_curse",
                                "vulture/super_curse_helium",
                                "vulture/death_scream",
                                "vulture/death_scream_helium_1",
                                "vulture/death_scream_helium_2"
                        )
                ),
                group(EventSoundGroup.TIME_STEALER_CHIME,
                        eventIds("sparkdlc",
                                "ambient.time_stealer_chime",
                                "ambient.time_stealer_final"
                        ),
                        resourceIds("sparkdlc",
                                "ambient/time_stealer_chime",
                                "ambient/time_stealer_final"
                        )
                ),
                group(EventSoundGroup.HOLY_FLASH_TINNITUS,
                        eventIds("sparkdlc",
                                "skill.holy_flash_tinnitus"
                        ),
                        resourceIds("sparkdlc",
                                "skill/holy_flash_tinnitus"
                        )
                ),
                group(EventSoundGroup.SHIELD_CLANG,
                        eventIds("wathe",
                                "item.psycho.armour"
                        ),
                        resourceIds("wathe",
                                "item/psycho_armour"
                        )
                ),
                group(EventSoundGroup.SAINT_BELL,
                        eventIds("sparkdlc",
                                "ambient.saint_bell"
                        ),
                        resourceIds("sparkdlc",
                                "ambient/saint_bell"
                        )
                ),
                group(EventSoundGroup.PIG_CHASE,
                        eventIds("sparkdlc",
                                "skill.pig_chase"
                        ),
                        resourceIds("sparkdlc",
                                "skill/pig_chase"
                        )
                ),
                group(EventSoundGroup.ARROGANT_ASF_MUSIC,
                        eventIds("sparkdlc",
                                "music.takediskrush"
                        ),
                        resourceIds("sparkdlc",
                                "music/takediskrush"
                        )
                ),
                group(EventSoundGroup.GRAND_WITCH_CEREMONIAL_SWORD_BGM,
                        eventIds("sparkdlc",
                                "ambient.grand_witch_ceremonial_sword_bgm"
                        ),
                        resourceIds("sparkdlc",
                                "ambient/grand_witch_ceremonial_sword_bgm"
                        )
                ),
                // The toll plays vanilla bell audio; only the Bell Ringer's event id is cataloged so ordinary bells
                // keep their volume.
                // 丧钟复用原版钟声音频；这里只登记敲钟人的事件 id，普通钟声的音量保持不变。
                group(EventSoundGroup.BELL_RINGER_TOLL,
                        eventIds("sparkdlc",
                                "ambient.bell_ringer_toll"
                        ),
                        List.of()
                ),
                group(EventSoundGroup.DEPRESSION_PSYCHO_RANGE,
                        eventIds("sparkdlc",
                                "depression.docile_to_rage",
                                "depression.rage_loop",
                                "depression.melee_kill_1",
                                "depression.melee_kill_2",
                                "depression.rage_to_docile",
                                "depression.shyguy_killed"
                        ),
                        resourceIds("sparkdlc",
                                "depression/docile_to_rage",
                                "depression/rage_loop",
                                "depression/melee_kill_1",
                                "depression/melee_kill_2",
                                "depression/rage_to_docile",
                                "depression/shyguy_killed"
                        )
                ),
                group(EventSoundGroup.DEPRESSION_PSYCHO_MUSIC,
                        eventIds("sparkdlc",
                                "depression.blind_rage_enrage",
                                "depression.blind_rage_chase"
                        ),
                        resourceIds("sparkdlc",
                                "depression/blind_rage_enrage",
                                "depression/blind_rage_chase"
                        )
                ),
                group(EventSoundGroup.DEPRESSION_PSYCHO_ALERT,
                        eventIds("sparkdlc",
                                "depression.player_was_seen"
                        ),
                        resourceIds("sparkdlc",
                                "depression/player_was_seen"
                        )
                ),
                group(EventSoundGroup.LAST_STAND_FINAL_MOMENT,
                        eventIds("sparkdlc",
                                "music.final_moment"
                        ),
                        resourceIds("sparkdlc",
                                "music/final_moment"
                        )
                ),
                // The server plays this 10 s clip for every client during the Sphinx Hao's 豪气冲天 (AMBIENT, not
                // attenuated); only this id is cataloged, so the mod's other music keeps its volume.
                // 服务端在狮身豪「豪气冲天」期间为所有客户端播放这段 10 秒片段（AMBIENT、无距离衰减）；只登记这个 id，
                // 本模组其他音乐的音量不受影响。
                group(EventSoundGroup.SPHINX_HAO_FADE,
                        eventIds("sparkdlc",
                                "music.sphinx_hao_fade"
                        ),
                        resourceIds("sparkdlc",
                                "music/sphinx_hao_fade"
                        )
                ),
                // From here on the groups cover the rest of the mod's own sounds.json (2026-12-01). Events whose
                // sounds.json entry points at vanilla or Wathe audio list no resource id, so that audio keeps its
                // volume wherever else it plays (the same rule as the Bell Ringer's toll).
                // 以下分组覆盖本模组 sounds.json 中其余的声音（2026-12-01）。sounds.json 条目指向原版或 Wathe 音频的
                // 事件不登记资源 id，这些音频在别处播放时音量保持不变（与敲钟人丧钟同理）。
                group(EventSoundGroup.SABOTAGE,
                        eventIds("sparkdlc",
                                "block.junction_box.pry",
                                "block.junction_box.break",
                                "block.junction_box.spark",
                                "block.junction_box.hack",
                                "block.junction_box.hacked",
                                "block.junction_box.repair",
                                "block.circuit_breaker.trip",
                                "block.circuit_breaker.switch",
                                "block.circuit_breaker.restore",
                                "ui.sabotage.ready"
                        ),
                        List.of()
                ),
                group(EventSoundGroup.M67_GRENADE,
                        eventIds("sparkdlc",
                                "item.m67.equip",
                                "item.m67.pull",
                                "item.m67.land",
                                "item.m67.explode"
                        ),
                        resourceIds("sparkdlc",
                                "item/m67_equip",
                                "item/m67_pull",
                                "item/m67_land",
                                "item/m67_explode"
                        )
                ),
                group(EventSoundGroup.BOMBER_DRONE,
                        eventIds("sparkdlc",
                                "entity.grenade_drone.loop",
                                "entity.bomb_drone.loop",
                                "entity.drone.place",
                                "entity.drone.break",
                                "entity.drone.release",
                                "item.drone.bind"
                        ),
                        resourceIds("sparkdlc",
                                "entity/grenade_drone_loop",
                                "entity/bomb_drone_loop",
                                "entity/drone_place",
                                "entity/drone_break",
                                "entity/drone_release",
                                "item/drone_bind"
                        )
                ),
                group(EventSoundGroup.PARTYGOER,
                        eventIds("sparkdlc",
                                "entity.partygoer.spawn",
                                "entity.partygoer.grab",
                                "entity.partygoer.death",
                                "entity.partygoer.vanish",
                                "entity.partygoer.rage"
                        ),
                        resourceIds("sparkdlc",
                                "entity/partygoer/spawn",
                                "entity/partygoer/grab",
                                "entity/partygoer/death",
                                "entity/partygoer/vanish",
                                "entity/partygoer/rage"
                        )
                ),
                group(EventSoundGroup.HUNTER_SHOTGUN,
                        eventIds("sparkdlc",
                                "item.double_barrel.shot",
                                "item.double_barrel.load"
                        ),
                        resourceIds("sparkdlc",
                                "item/double_barrel_shot",
                                "item/double_barrel_load"
                        )
                ),
                group(EventSoundGroup.SPECTER_OTHERWORLD_BGM,
                        eventIds("sparkdlc",
                                "ambient.specter_otherworld_bgm_0",
                                "ambient.specter_otherworld_bgm_1",
                                "ambient.specter_otherworld_bgm_2"
                        ),
                        resourceIds("sparkdlc",
                                "ambient/specter_otherworld_bgm_0",
                                "ambient/specter_otherworld_bgm_1",
                                "ambient/specter_otherworld_bgm_2"
                        )
                ),
                // The Mini Wither's events default to the vanilla wither audio they replaced; only the events are
                // cataloged, so real withers keep their volume.
                // 小凋灵的事件默认指向它所替换的原版凋灵音频；只登记事件，真正的凋灵音量不变。
                group(EventSoundGroup.MINI_WITHER,
                        eventIds("sparkdlc",
                                "mini_wither.idle",
                                "mini_wither.shoot",
                                "mini_wither.summon",
                                "mini_wither.dismiss",
                                "mini_wither.unlock",
                                "mini_wither.crimson_shoot",
                                "mini_wither.crimson_hit",
                                "mini_wither.burst"
                        ),
                        List.of()
                ),
                group(EventSoundGroup.TAOTIE_HEAD,
                        eventIds("sparkdlc",
                                "entity.taotie_head.bonk"
                        ),
                        resourceIds("sparkdlc",
                                "entity/taotie_head_bonk"
                        )
                ),
                group(EventSoundGroup.M1903A4_RIFLE,
                        eventIds("sparkdlc",
                                "item.m1903a4.shoot",
                                "item.m1903a4.bolt",
                                "item.m1903a4.bolt_1",
                                "item.m1903a4.openbolt",
                                "item.m1903a4.load",
                                "item.m1903a4.kill"
                        ),
                        resourceIds("sparkdlc",
                                "item/m1903a4_shoot",
                                "item/m1903a4_bolt",
                                "item/m1903a4_bolt_1",
                                "item/m1903a4_openbolt",
                                "item/m1903a4_load",
                                "item/m1903a4_kill"
                        )
                ),
                group(EventSoundGroup.USEC_RIFLE,
                        eventIds("sparkdlc",
                                "item.usec_rifle.shoot",
                                "item.usec_rifle.shoot_suppressed",
                                "item.usec_rifle.bolt",
                                "item.usec_rifle.magazine",
                                "item.usec_rifle.load_round",
                                "item.usec_rifle.scope"
                        ),
                        resourceIds("sparkdlc",
                                "item/usec_rifle_shoot",
                                "item/usec_rifle_shoot_suppressed",
                                "item/usec_rifle_bolt",
                                "item/usec_rifle_magazine",
                                "item/usec_rifle_load_round",
                                "item/usec_rifle_scope"
                        )
                ),
                group(EventSoundGroup.SAVIOR_PISTOL,
                        eventIds("sparkdlc",
                                "item.savior_pistol.shoot",
                                "item.savior_pistol.click"
                        ),
                        resourceIds("sparkdlc",
                                "item/savior_pistol_shoot",
                                "item/savior_pistol_click"
                        )
                ),
                group(EventSoundGroup.SAVIOR_LIGHTSABER,
                        eventIds("sparkdlc",
                                "item.savior_lightsaber.hit",
                                "item.savior_lightsaber.ignite",
                                "item.savior_lightsaber.hum",
                                "item.savior_lightsaber.swing"
                        ),
                        resourceIds("sparkdlc",
                                "item/savior_lightsaber_hit",
                                "item/savior_lightsaber_ignite",
                                "item/savior_lightsaber_hum",
                                "item/savior_lightsaber_swing"
                        )
                ),
                group(EventSoundGroup.SEEKER_DEVICES,
                        eventIds("sparkdlc",
                                "seeker_car_motor",
                                "seeker_car_break",
                                "seeker_camera_break",
                                "seeker_car_swallow",
                                "seeker_battery_low",
                                "seeker_battery_dead"
                        ),
                        List.of()
                ),
                group(EventSoundGroup.BLIND_CANE,
                        eventIds("sparkdlc",
                                "blind.cane_tap"
                        ),
                        List.of()
                ),
                group(EventSoundGroup.BEAR_LAUNCHER,
                        eventIds("sparkdlc",
                                "bear.m32.fire",
                                "bear.m32.load",
                                "bear.m32.unload",
                                "bear.m32.empty",
                                "bear.smoke.burst"
                        ),
                        resourceIds("sparkdlc",
                                "bear/m32_fire",
                                "bear/m32_load",
                                "bear/m32_unload",
                                "bear/m32_empty",
                                "bear/smoke_burst"
                        )
                ),
                group(EventSoundGroup.BEAR_GEAR,
                        eventIds("sparkdlc",
                                "bear.rys_t.visor_down",
                                "bear.rys_t.visor_up",
                                "bear.rys_t.ricochet",
                                "bear.rys_t.visor_hit",
                                "bear.earplugs.insert"
                        ),
                        resourceIds("sparkdlc",
                                "bear/rys_t_visor_down",
                                "bear/rys_t_visor_up",
                                "bear/rys_t_ricochet",
                                "bear/rys_t_ricochet_2",
                                "bear/rys_t_ricochet_3",
                                "bear/rys_t_visor_hit",
                                "bear/rys_t_visor_hit_2",
                                "bear/rys_t_visor_hit_3",
                                "bear/earplugs_insert"
                        )
                ),
                group(EventSoundGroup.BEAR_TINNITUS,
                        eventIds("sparkdlc",
                                "bear.rys_t.tinnitus"
                        ),
                        resourceIds("sparkdlc",
                                "bear/rys_t_tinnitus"
                        )
                ),
                group(EventSoundGroup.KNIGHT_DUEL,
                        eventIds("sparkdlc",
                                "duel.manba",
                                "duel.sf"
                        ),
                        resourceIds("sparkdlc",
                                "duel/manba",
                                "duel/sf"
                        )
                ),
                group(EventSoundGroup.M16A4_RIFLE,
                        eventIds("sparkdlc",
                                "item.m16a4.shoot",
                                "item.m16a4.reload_tactical",
                                "item.m16a4.reload_empty"
                        ),
                        resourceIds("sparkdlc",
                                "item/m16a4_shoot",
                                "item/m16a4_reload_tactical",
                                "item/m16a4_reload_empty"
                        )
                ),
                group(EventSoundGroup.DREAM_MASK_MUSIC,
                        eventIds("sparkdlc",
                                "ambient.dream_mask_music"
                        ),
                        resourceIds("sparkdlc",
                                "ambient/dream_mask_music"
                        )
                ),
                // The Two-Faced Players' tracks reuse the Shadow Jester, Sphinx Hao and Final Moment audio; only the
                // events are cataloged, so those tracks keep their own sliders where they play for their own roles.
                // 双面怜人的曲目沿用影子小丑、狮身豪与终局时刻的音频；只登记事件，这些曲目在各自角色处播放时仍由各自的滑块控制。
                group(EventSoundGroup.DUAL_FACED_MUSIC,
                        eventIds("sparkdlc",
                                "music.dual_faced_curtain",
                                "music.dual_faced_harvest",
                                "music.dual_faced_dancer"
                        ),
                        List.of()
                ),
                group(EventSoundGroup.STOWAWAY_WHISTLE,
                        eventIds("sparkdlc",
                                "player.stowaway_whistle"
                        ),
                        resourceIds("sparkdlc",
                                "player/stowaway_whistle"
                        )
                ),
                group(EventSoundGroup.FERRYMAN_PARDON,
                        eventIds("sparkdlc",
                                "entity.warden.heartbeat",
                                "item.shield.block",
                                "role.ferryman.pardon_failed"
                        ),
                        resourceIds("sparkdlc")
                ),
                // The time stop's cues point at vanilla audio, so only the events are cataloged.
                // 时停提示音指向原版音频，因此只登记事件。
                group(EventSoundGroup.TIME_STOP,
                        eventIds("sparkdlc",
                                "time_stop",
                                "time_start"
                        ),
                        resourceIds("sparkdlc")
                ),
                group(EventSoundGroup.RIVAL_BLADES,
                        eventIds("sparkdlc",
                                "rival_blades.sword_parry_1",
                                "rival_blades.sword_parry_2"
                        ),
                        resourceIds("sparkdlc",
                                "rival_blades/sword_parry_1",
                                "rival_blades/sword_parry_2"
                        )
                ),
                group(EventSoundGroup.LONE_WALKER_MOMENT,
                        eventIds("sparkdlc",
                                "music.lone_walker"
                        ),
                        resourceIds("sparkdlc",
                                "music/lone_walker"
                        )
                ),
                group(EventSoundGroup.REMILIA_PSYCHO_MUSIC,
                        eventIds("sparkdlc", "ambient.remilia_psycho_music"),
                        resourceIds("sparkdlc", "ambient/remilia_psycho_music")
                ),
                group(EventSoundGroup.FURANDORU_CLOCK_MUSIC,
                        eventIds("sparkdlc", "ambient.furandoru_clock_music"),
                        resourceIds("sparkdlc", "ambient/furandoru_clock_music")
                ),
                group(EventSoundGroup.CAT_KILLER_PSYCHO_MUSIC,
                        eventIds("sparkdlc",
                                "ambient.cat_killer_psycho_music"
                        ),
                        resourceIds("sparkdlc",
                                "ambient/cat_killer_psycho_music"
                        )
                ),
                group(EventSoundGroup.SACK_GHOST_REALM_MUSIC,
                        eventIds("sparkdlc",
                                "ambient.sack_ghost_realm_music"
                        ),
                        resourceIds("sparkdlc",
                                "ambient/sack_ghost_realm_music"
                        )
                ),
                group(EventSoundGroup.DIO_ENTRANCE,
                        eventIds("sparkdlc",
                                "ambient.dio_entrance"
                        ),
                        resourceIds("sparkdlc",
                                "ambient/dio_entrance"
                        )
                ),
                group(EventSoundGroup.TOMATO,
                        eventIds("sparkdlc",
                                "item.tomato.splat"
                        ),
                        resourceIds("sparkdlc",
                                "item/tomato_splat"
                        )
                ),
                // The rest of Wathe's library. Sounds already owned by a train, role or weapon group above are not
                // repeated here: one identifier belongs to one group (validateCrossFamilyOwnership).
                // Wathe 其余音频。上面列车行、角色行、武器行已经占用的声音不在这里重复：一个标识符只属于一个分组。
                group(EventSoundGroup.WATHE_DOOR,
                        eventIds("wathe",
                                "block.door.toggle"
                        ),
                        resourceIds("wathe",
                                "block/toggle_door"
                        )
                ),
                group(EventSoundGroup.WATHE_LOCK,
                        eventIds("wathe",
                                "block.door.locked",
                                "item.key.door",
                                "item.lockpick.door",
                                "item.crowbar.pry"
                        ),
                        resourceIds("wathe",
                                "block/door_locked",
                                "item/key_door",
                                "item/lockpick_door",
                                "item/crowbar_pry"
                        )
                ),
                group(EventSoundGroup.WATHE_BLOCK,
                        eventIds("wathe",
                                "block.cargo_box.close",
                                "block.cargo_box.open",
                                "block.light.toggle",
                                "block.privacy_panel.toggle",
                                "block.space_button.toggle",
                                "block.sprinkler.run",
                                "block.vent_shaft.break",
                                "block.vent_shaft.fall",
                                "block.vent_shaft.hit",
                                "block.vent_shaft.place",
                                "block.vent_shaft.step"
                        ),
                        resourceIds("wathe",
                                "block/cargo_box/close",
                                "block/cargo_box/open1",
                                "block/light_toggle",
                                "block/privacy_panel_toggle",
                                "block/space_button_toggle",
                                "block/sprinkler_run",
                                "block/vent_shaft/break1",
                                "block/vent_shaft/break2",
                                "block/vent_shaft/break3",
                                "block/vent_shaft/break4",
                                "block/vent_shaft/step1",
                                "block/vent_shaft/step2",
                                "block/vent_shaft/step3"
                        )
                ),
                group(EventSoundGroup.WATHE_MELEE,
                        eventIds("wathe",
                                "item.knife.prepare",
                                "item.knife.stab",
                                "item.bat.hit"
                        ),
                        resourceIds("wathe",
                                "item/knife_prepare",
                                "item/knife_stab",
                                "item/bat_hit_1",
                                "item/bat_hit_2",
                                "item/bat_hit_3",
                                "item/bat_hit_4"
                        )
                ),
                group(EventSoundGroup.WATHE_GUN,
                        eventIds("wathe",
                                "item.revolver.click",
                                "item.revolver.shoot",
                                "item.derringer.reload"
                        ),
                        resourceIds("wathe",
                                "item/revolver_click",
                                "item/revolver_shoot",
                                "item/derringer_reload"
                        )
                ),
                group(EventSoundGroup.WATHE_THROWABLE,
                        eventIds("wathe",
                                "item.grenade.throw",
                                "item.grenade.explode"
                        ),
                        resourceIds("wathe",
                                "item/grenade_throw",
                                "item/grenade_explode"
                        )
                ),
                group(EventSoundGroup.WATHE_UI,
                        eventIds("wathe",
                                "ui.shop.buy",
                                "ui.shop.buy_fail"
                        ),
                        resourceIds("wathe",
                                "ui/shop_buy",
                                "ui/shop_buy_fail"
                        )
                )
        ));
    }

    EventSoundGroup groupFor(Identifier id) {
        if (id == null) {
            return null;
        }
        EventSoundGroup eventGroup = eventIdGroups.get(id);
        if (eventGroup != null) {
            return eventGroup;
        }
        return resourceIdGroups.get(id);
    }

    private static CatalogGroup group(
            EventSoundGroup group,
            List<Identifier> eventIds,
            List<Identifier> resourceIds
    ) {
        return new CatalogGroup(group, eventIds, resourceIds);
    }

    private static List<Identifier> eventIds(String namespace, String... paths) {
        return identifiers(namespace, paths);
    }

    private static List<Identifier> resourceIds(String namespace, String... paths) {
        return identifiers(namespace, paths);
    }

    private static List<Identifier> identifiers(String namespace, String... paths) {
        List<Identifier> ids = new ArrayList<>(paths.length);
        for (String path : paths) {
            ids.add(Identifier.of(namespace, path));
        }
        return List.copyOf(ids);
    }

    /**
     * Keeps every catalog identifier owned by exactly one event group.
     * 保证目录中的每个标识符只归属于一个事件声音分组。
     */
    static void putUnique(
            Map<Identifier, EventSoundGroup> index,
            Identifier id,
            EventSoundGroup group,
            String identifierKind
    ) {
        EventSoundGroup existing = index.putIfAbsent(id, group);
        if (existing != null) {
            throw new IllegalArgumentException(
                    "Duplicate " + identifierKind + " sound identifier " + id
                            + " is owned by both " + existing + " and " + group
            );
        }
    }

    static void validateCrossFamilyOwnership(
            Map<Identifier, EventSoundGroup> eventIdGroups,
            Map<Identifier, EventSoundGroup> resourceIdGroups
    ) {
        eventIdGroups.forEach((id, eventGroup) -> {
            EventSoundGroup resourceGroup = resourceIdGroups.get(id);
            if (resourceGroup != null && resourceGroup != eventGroup) {
                throw new IllegalArgumentException(
                        "Sound identifier " + id + " is owned by both " + eventGroup + " and " + resourceGroup
                );
            }
        });
    }

    private record CatalogGroup(
            EventSoundGroup group,
            List<Identifier> eventIds,
            List<Identifier> resourceIds
    ) {
        private CatalogGroup {
            eventIds = List.copyOf(eventIds);
            resourceIds = List.copyOf(resourceIds);
        }

        private void indexInto(
                Map<Identifier, EventSoundGroup> eventIdGroups,
                Map<Identifier, EventSoundGroup> resourceIdGroups
        ) {
            for (Identifier eventId : eventIds) {
                putUnique(eventIdGroups, eventId, group, "event");
            }
            for (Identifier resourceId : resourceIds) {
                putUnique(resourceIdGroups, resourceId, group, "resource");
            }
        }
    }
}
