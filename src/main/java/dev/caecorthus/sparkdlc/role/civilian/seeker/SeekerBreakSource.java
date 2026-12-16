package dev.caecorthus.sparkdlc.role.civilian.seeker;

import java.util.Locale;

/**
 * Every source that can break a Seeker device (owner decision Q4). Firecrackers, the Bomber timed bomb and poison
 * gas have no hit geometry and are deliberately absent. Battery depletion, recall and Taotie swallow are not breaks.
 * 所有能损坏搜寻者设备的来源（所有者决定 Q4）。鞭炮、定时炸弹与毒气没有命中几何，刻意不列入。
 * 电量耗尽、回收与饕餮吞噬都不算损坏。
 */
public enum SeekerBreakSource {
    MELEE(Kind.MELEE),
    REVOLVER(Kind.RAY),
    DERRINGER(Kind.RAY),
    SHOTGUN(Kind.RAY),
    DEMON_HUNTER_PISTOL(Kind.RAY),
    TASER(Kind.RAY),
    KNIFE_STAB(Kind.RAY),
    /** Piercing: the ray is cut at the nearest device. / 穿透射线：在最近的设备处截断。 */
    DEATH_RAY(Kind.RAY),
    /** Black Raven's right-click "throw" is a server hitscan (no projectile entity). / 黑鸦右键“投掷”是服务端即时射线（无投射物实体）。 */
    FEATHER_BLADE(Kind.RAY),
    /** Time Stealer Clock: a server hitscan (no projectile entity). / 窃时者时钟：服务端即时射线（无投射物实体）。 */
    CLOCK(Kind.RAY),
    THROWING_AXE(Kind.PROJECTILE),
    SHURIKEN(Kind.PROJECTILE),
    SHOCK_DEVICE(Kind.PROJECTILE),
    GRENADE(Kind.BLAST),
    M67(Kind.BLAST),
    /** Fell out of the train or left the play area: 90 s, never marks. / 掉出列车或离开游戏区域：90 秒，不标记。 */
    VOID(Kind.ENVIRONMENT),
    /** Independent single-use Fisher weapon; keeps its own item/payload identity. / 钓鱼佬独立的一次性武器与数据包。 */
    SWORDFISH(Kind.RAY),
    /**
     * Abyss Listener Shriek Gun: a server hitscan through vanilla's use-item packet, appended after the pre-existing
     * sources so every earlier replay id keeps its value.
     * 聆渊者啸音铳：经原版使用物品数据包的服务端即时射线，追加在既有来源之后，既有回放 id 不变。
     */
    SHRIEK_GUN(Kind.RAY),
    /**
     * Potion Gunner shell, recorded for its impact blast (sphere, never blocking), its in-flight sweep (a device in
     * the path breaks and the shell bursts there), and the launcher backblast lane (nearest wins).
     * 药炮手炮弹：命中爆炸（球形，不遮挡）、飞行扫掠（路径上的设备被打坏，炮弹在该处爆炸）以及炮筒尾焰通道（最近者命中）
     * 都记录为此来源。
     */
    POTION_SHELL(Kind.BLAST),
    /**
     * USEC sniper rifle: a server polyline (AP pierces blocks and sinks), nearest-wins along the whole path, through
     * {@code SeekerDeviceHits.onUsecRifleFired}. Appended last so every earlier replay id keeps its value.
     * USEC 狙击步枪：服务端折线弹道（AP 穿透方块并下坠），沿整条路径最近者命中，经 {@code SeekerDeviceHits.onUsecRifleFired}。
     * 追加在最后，既有回放 id 不变。
     */
    USEC_RIFLE(Kind.RAY),
    /**
     * Witch Maiden crimson wither skull: a fast projectile swept at the top of its tick like the shuriken; the harmless
     * auto-fired skulls break nothing. Appended last so every earlier replay id keeps its value.
     * 巫女赤色凋灵之首：与手里剑一样在 tick 开头扫掠的快速投射物；无害的自动射击头颅不打坏任何东西。追加在最后，既有回放 id 不变。
     */
    CRIMSON_SKULL(Kind.PROJECTILE),
    /**
     * Sphinx Hao "手"枪 fist: a server hitscan through vanilla's use-item packet, like the Taser. Appended last so every
     * earlier replay id keeps its value.
     * 狮身豪“手”枪的拳头：经原版使用物品数据包的服务端即时射线，与电击枪相同。追加在最后，既有回放 id 不变。
     */
    SPHINX_HAO_FIST(Kind.RAY),
    /**
     * Sniper M1903A4 round: a server hitscan when the rifle fires, like the Sphinx Hao fist, through
     * {@code SeekerDeviceHits.onM1903A4Fired}. Appended last so every earlier replay id keeps its value.
     * 狙击手 M1903A4 子弹：开火时的服务端即时射线，与狮身豪拳头相同，经 {@code SeekerDeviceHits.onM1903A4Fired}。
     * 追加在最后，既有回放 id 不变。
     */
    M1903A4(Kind.RAY),
    /**
     * Thrown Throwing Knife (2026-12-08): a projectile swept at the top of its tick like the shuriken, through
     * {@code SeekerDeviceHits.onThrowingKnifeSweep}. Appended last so every earlier replay id keeps its value.
     * 投出的飞刀（2026-12-08）：与手里剑一样在 tick 开头扫掠的投射物，经 {@code SeekerDeviceHits.onThrowingKnifeSweep}。
     * 追加在最后，既有回放 id 不变。
     */
    THROWING_KNIFE(Kind.PROJECTILE),
    /**
     * Owner 2026-12-16 ("能以任何方式破坏"): the weapons that used to pass through a device. Appended last so every earlier
     * replay id keeps its value.
     * 所有者 2026-12-16（“能以任何方式破坏”）：此前会直接穿过设备的武器。追加在最后，既有回放 id 不变。
     */
    OUTLAW_GUN(Kind.RAY),
    BENEVOLENCE_GUN(Kind.RAY),
    APPRENTICE_WAND(Kind.RAY),
    ORA_FIST(Kind.RAY),
    KUNAI(Kind.RAY),
    BLADE_STAB(Kind.RAY),
    BLADE_DASH(Kind.MELEE),
    NATSUME_FANGS(Kind.MELEE),
    POISON_ARROW(Kind.PROJECTILE),
    DRONE_BOMB(Kind.BLAST),
    INCENDIARY_GRENADE(Kind.BLAST);

    /** Geometry family; rays and projectiles use nearest-wins blocking, blasts do not. / 几何类别。 */
    public enum Kind {
        MELEE,
        RAY,
        PROJECTILE,
        BLAST,
        ENVIRONMENT
    }

    private final Kind kind;

    SeekerBreakSource(Kind kind) {
        this.kind = kind;
    }

    public Kind kind() {
        return kind;
    }

    /** Whether a player breaker is recorded and may be marked. / 是否记录并可能标记损坏者。 */
    public boolean attributable() {
        return kind != Kind.ENVIRONMENT;
    }

    /** Stable replay NBT value. / 稳定的回放 NBT 值。 */
    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }
}
