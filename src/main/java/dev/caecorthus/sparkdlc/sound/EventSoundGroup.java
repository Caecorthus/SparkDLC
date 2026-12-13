package dev.caecorthus.sparkdlc.sound;

/**
 * Event-level sound groups exposed in the mod's client settings. Serialized names are config keys and must not
 * change; new groups are appended and default to full volume.
 * 本模组客户端设置里暴露的事件级音量分组。序列化名称即配置键，不得更改；新分组追加在末尾，默认满音量。
 */
public enum EventSoundGroup {
    PSYCHO_MODE("psycho_mode", "option.sparkdlc.event_sound_volume.psycho_mode"),
    CORRUPT_COP_MOMENT("corrupt_cop_moment", "option.sparkdlc.event_sound_volume.corrupt_cop_moment"),
    JESTER_MOMENT("jester_moment", "option.sparkdlc.event_sound_volume.jester_moment"),
    TRAIN_OUTSIDE("train_outside", "option.sparkdlc.event_sound_volume.train_outside"),
    TRAIN_HORN("train_horn", "option.sparkdlc.event_sound_volume.train_horn"),
    PIG_CHASE("pig_chase", "option.sparkdlc.event_sound_volume.pig_chase"),
    ARROGANT_ASF_MUSIC("arrogant_asf_music", "option.sparkdlc.event_sound_volume.arrogant_asf_music"),
    GRAND_WITCH_CEREMONIAL_SWORD_BGM(
            "grand_witch_ceremonial_sword_bgm",
            "option.sparkdlc.event_sound_volume.grand_witch_ceremonial_sword_bgm"
    ),
    BELL_RINGER_TOLL("bell_ringer_toll", "option.sparkdlc.event_sound_volume.bell_ringer_toll"),
    DEPRESSION_PSYCHO_RANGE("depression_psycho_range", "option.sparkdlc.event_sound_volume.depression_psycho_range"),
    DEPRESSION_PSYCHO_MUSIC("depression_psycho_music", "option.sparkdlc.event_sound_volume.depression_psycho_music"),
    DEPRESSION_PSYCHO_ALERT("depression_psycho_alert", "option.sparkdlc.event_sound_volume.depression_psycho_alert"),
    TRAIN_INSIDE("train_inside", "option.sparkdlc.event_sound_volume.train_inside"),
    BLACKOUT("blackout", "option.sparkdlc.event_sound_volume.blackout"),
    ROUND_MUSIC("round_music", "option.sparkdlc.event_sound_volume.round_music"),
    SHADOW_JESTER_FINALE("shadow_jester_finale", "option.sparkdlc.event_sound_volume.shadow_jester_finale"),
    VULTURE_CURSE("vulture_curse", "option.sparkdlc.event_sound_volume.vulture_curse"),
    TIME_STEALER_CHIME("time_stealer_chime", "option.sparkdlc.event_sound_volume.time_stealer_chime"),
    SAINT_BELL("saint_bell", "option.sparkdlc.event_sound_volume.saint_bell"),
    HOLY_FLASH_TINNITUS("holy_flash_tinnitus", "option.sparkdlc.event_sound_volume.holy_flash_tinnitus"),
    SHIELD_CLANG("shield_clang", "option.sparkdlc.event_sound_volume.shield_clang"),
    LAST_STAND_FINAL_MOMENT("last_stand_final_moment", "option.sparkdlc.event_sound_volume.last_stand_final_moment"),
    /** The Sphinx Hao's 《Fade》 during 豪气冲天 (2026-11-17). 狮身豪「豪气冲天」期间的《Fade》。 */
    SPHINX_HAO_FADE("sphinx_hao_fade", "option.sparkdlc.event_sound_volume.sphinx_hao_fade"),
    // 2026-12-01: every remaining sound event of the mod's own sounds.json got a group, one per role kit, item or
    // feature (the build's verifyEventSoundCoverage keeps it that way).
    // 2026-12-01：本模组 sounds.json 中其余的声音事件都有了分组，按角色套件、道具或功能各一个（构建中的
    // verifyEventSoundCoverage 保证以后也如此）。
    SABOTAGE("sabotage", "option.sparkdlc.event_sound_volume.sabotage"),
    M67_GRENADE("m67_grenade", "option.sparkdlc.event_sound_volume.m67_grenade"),
    BOMBER_DRONE("bomber_drone", "option.sparkdlc.event_sound_volume.bomber_drone"),
    PARTYGOER("partygoer", "option.sparkdlc.event_sound_volume.partygoer"),
    HUNTER_SHOTGUN("hunter_shotgun", "option.sparkdlc.event_sound_volume.hunter_shotgun"),
    SPECTER_OTHERWORLD_BGM("specter_otherworld_bgm", "option.sparkdlc.event_sound_volume.specter_otherworld_bgm"),
    MINI_WITHER("mini_wither", "option.sparkdlc.event_sound_volume.mini_wither"),
    TAOTIE_HEAD("taotie_head", "option.sparkdlc.event_sound_volume.taotie_head"),
    M1903A4_RIFLE("m1903a4_rifle", "option.sparkdlc.event_sound_volume.m1903a4_rifle"),
    USEC_RIFLE("usec_rifle", "option.sparkdlc.event_sound_volume.usec_rifle"),
    SAVIOR_PISTOL("savior_pistol", "option.sparkdlc.event_sound_volume.savior_pistol"),
    SAVIOR_LIGHTSABER("savior_lightsaber", "option.sparkdlc.event_sound_volume.savior_lightsaber"),
    SEEKER_DEVICES("seeker_devices", "option.sparkdlc.event_sound_volume.seeker_devices"),
    BLIND_CANE("blind_cane", "option.sparkdlc.event_sound_volume.blind_cane"),
    BEAR_LAUNCHER("bear_launcher", "option.sparkdlc.event_sound_volume.bear_launcher"),
    BEAR_GEAR("bear_gear", "option.sparkdlc.event_sound_volume.bear_gear"),
    BEAR_TINNITUS("bear_tinnitus", "option.sparkdlc.event_sound_volume.bear_tinnitus"),
    KNIGHT_DUEL("knight_duel", "option.sparkdlc.event_sound_volume.knight_duel"),
    // 2026-12-02: the sounds main gained alongside the groups above (the M16A4 bonus rifle, the Dream's mask and the
    // Two-Faced Players), grouped when the two lines met in one build.
    // 2026-12-02：main 在上述分组之外新增的声音（M16A4 彩蛋步枪、巨幕的面具、双面怜人），在两条线合入同一构建时补上分组。
    M16A4_RIFLE("m16a4_rifle", "option.sparkdlc.event_sound_volume.m16a4_rifle"),
    DREAM_MASK_MUSIC("dream_mask_music", "option.sparkdlc.event_sound_volume.dream_mask_music"),
    DUAL_FACED_MUSIC("dual_faced_music", "option.sparkdlc.event_sound_volume.dual_faced_music"),
    // 2026-12-03: the Stowaway's whistle main gained with PR #31, grouped when main met this branch again.
    // 2026-12-03：main 随 PR #31 新增的偷渡客哨声，在 main 再次合入本分支时补上分组。
    STOWAWAY_WHISTLE("stowaway_whistle", "option.sparkdlc.event_sound_volume.stowaway_whistle"),
    // 2026-12-06: the Charon's three pardon cues (a heartbeat when the window opens, the shield block when the key
    // refuses the held death, the redstone-torch burnout for a whiff or a lapsed window), plus the feign heartbeat.
    // 2026-12-06：卡戎的三条宽恕提示音（窗口开启的心跳、按键拒绝死亡时的盾牌格挡、空放或窗口过期时的红石火把熄灭声），
    // 以及假死心跳。
    FERRYMAN_PARDON("ferryman_pardon", "option.sparkdlc.event_sound_volume.ferryman_pardon"),
    /**
     * The rest of Wathe's own sound library, split by what a player would reach for. Everything already covered by a
     * train, role or weapon row above stays there.
     * Wathe 自己其余的音频，按玩家想调的维度拆开。上面列车行、角色行、武器行已经占用的声音保持原样。
     */
    WATHE_DOOR("wathe_door", "option.sparkdlc.event_sound_volume.wathe_door"),
    WATHE_LOCK("wathe_lock", "option.sparkdlc.event_sound_volume.wathe_lock"),
    WATHE_BLOCK("wathe_block", "option.sparkdlc.event_sound_volume.wathe_block"),
    /** Knife and bat. 刀与球棒。 */
    WATHE_MELEE("wathe_melee", "option.sparkdlc.event_sound_volume.wathe_melee"),
    /** Wathe's revolver and derringer. Wathe 的左轮与短管枪。 */
    WATHE_GUN("wathe_gun", "option.sparkdlc.event_sound_volume.wathe_gun"),
    /** Wathe's grenades. Wathe 的手雷。 */
    WATHE_THROWABLE("wathe_throwable", "option.sparkdlc.event_sound_volume.wathe_throwable"),
    WATHE_UI("wathe_ui", "option.sparkdlc.event_sound_volume.wathe_ui"),
    /**
     * 2026-12-08: the time stop's stop and resume cues (the Maid Sakuya's 「The World」), heard by every player.
     * 2026-12-08：时停的停止与恢复提示音（女仆长咲夜的「The World」），所有玩家都会听到。
     */
    TIME_STOP("time_stop", "option.sparkdlc.event_sound_volume.time_stop"),
    /**
     * 2026-12-08: the Rival Longblade's clashing steel (combo steps, parries, blade clashes, heavy strikes).
     * 2026-12-08：对立长刀的刀刃交击声（连招、格挡、拼刀、破阵重击）。
     */
    RIVAL_BLADES("rival_blades", "option.sparkdlc.event_sound_volume.rival_blades"),
    /**
     * 2026-12-08: the Lone Walker Moment's music, heard by every player from the Refugee's comeback until the rewind.
     * 2026-12-08：孤行者时刻的配乐，从难民归来到回溯期间所有玩家都会听到。
     */
    LONE_WALKER_MOMENT("lone_walker_moment", "option.sparkdlc.event_sound_volume.lone_walker_moment"),
    /** The Cat Killer's psycho music (2026-12-09). 猫娘杀手的疯魔音乐（2026-12-09）。 */
    CAT_KILLER_PSYCHO_MUSIC("cat_killer_psycho_music", "option.sparkdlc.event_sound_volume.cat_killer_psycho_music"),
    REMILIA_PSYCHO_MUSIC("remilia_psycho_music", "option.sparkdlc.event_sound_volume.remilia_psycho_music"),
    /**
     * The Devil's Sister's clock music, after her clock cut (2026-12-12). 恶魔之妹拨快时针之后的音乐（2026-12-12）。
     */
    FURANDORU_CLOCK_MUSIC("furandoru_clock_music", "option.sparkdlc.event_sound_volume.furandoru_clock_music"),
    /** The Sack Ghost realm's looped music (2026-12-09). 布袋鬼里世界的循环音乐（2026-12-09）。 */
    SACK_GHOST_REALM_MUSIC("sack_ghost_realm_music", "option.sparkdlc.event_sound_volume.sack_ghost_realm_music"),
    /** The Tomato's splat: a hit on a player and a trip (2026-12-09). 西红柿的碎裂声：砸中玩家与绊倒（2026-12-09）。 */
    TOMATO("tomato", "option.sparkdlc.event_sound_volume.tomato"),
    /**
     * Dio's entrance: the exchange with Jotaro heard by everyone at the start of a round that has a Dio (2026-12-11).
     * 迪奥的出场语音：本局有迪奥时，开局全场都能听到的他与承太郎的对话（2026-12-11）。
     */
    DIO_ENTRANCE("dio_entrance", "option.sparkdlc.event_sound_volume.dio_entrance");

    private final String serializedName;
    private final String translationKey;

    EventSoundGroup(String serializedName, String translationKey) {
        this.serializedName = serializedName;
        this.translationKey = translationKey;
    }

    public static EventSoundGroup fromSerialized(String serializedName) {
        for (EventSoundGroup group : values()) {
            if (group.serializedName.equals(serializedName)) {
                return group;
            }
        }
        return null;
    }

    public String serializedName() {
        return serializedName;
    }

    public String translationKey() {
        return translationKey;
    }
}
