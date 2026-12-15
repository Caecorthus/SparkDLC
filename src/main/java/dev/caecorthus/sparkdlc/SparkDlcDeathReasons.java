package dev.caecorthus.sparkdlc;

import net.minecraft.util.Identifier;

public final class SparkDlcDeathReasons {
    public static final Identifier CEREMONIAL_BLADE = SparkDLC.id("ceremonial_blade");
    public static final Identifier MIGHTY_FORCE = SparkDLC.id("mighty_force");
    public static final Identifier PIERCED_BY_RAY = SparkDLC.id("pierced_by_ray");
    public static final Identifier NINJA_KNIFE_KILL = SparkDLC.id("ninja_knife_kill");
    public static final Identifier NINJA_SHURIKEN_KILL = SparkDLC.id("ninja_shuriken_kill");
    /**
     * Owner-approved exception: a forced kill that pierces every shield, registered as trait-terminal.
     * 所有者批准的例外：穿透所有护盾的强制击杀，并注册为天赋终结死亡原因。
     */
    public static final Identifier BELL_TOLL = SparkDLC.id("bell_toll");
    /**
     * Second owner-approved exception: the Clock curse kill is forced and registered trait-terminal, so it
     * pierces every role, item, and trait protection; only a Timekeeper purchase lifts the curse before it settles.
     * 第二个所有者批准的例外：时钟诅咒击杀为强制击杀并注册为天赋终结死亡原因，穿透所有职业、物品与天赋保护；
     * 仅计时员购买可在结算前解除诅咒。
     */
    public static final Identifier TIME_STOLEN = SparkDLC.id("time_stolen");
    /** Ordinary, non-forced Swordfish stab kill. / 普通、非强制的剑鱼刺杀。 */
    public static final Identifier SWORDFISH_STAB = SparkDLC.id("swordfish_stab");
    /** Ordinary, non-forced Potion Gunner TR shell kill. / 普通、非强制的药炮手 TR 炮弹击杀。 */
    public static final Identifier POTION_SHELL = SparkDLC.id("potion_shell");
    /** Ordinary, non-forced Potion Gunner launcher backblast kill. / 普通、非强制的药炮筒尾焰击杀。 */
    public static final Identifier POTION_BACKBLAST = SparkDLC.id("potion_backblast");
    /**
     * A Vulture ate a feigning Fiend's fake corpse: forced, body-less, and registered trait-terminal, so the
     * Fiend dies outright (owner request 2026-10-16).
     * 秃鹫吃掉了假死魔人的假尸体：强制、不留尸体，并注册为天赋终结死亡原因，魔人直接死亡（所有者 2026-10-16 需求）。
     */
    public static final Identifier FIEND_DEVOURED = SparkDLC.id("fiend_devoured");
    /**
     * Ordinary, non-forced Witch Maiden crimson wither skull kill; treated as a gunshot elsewhere (owner Q5).
     * 普通、非强制的巫女赤色凋灵之首击杀；在其他系统中按枪击处理（所有者 Q5）。
     */
    public static final Identifier CRIMSON_WITHER_SKULL = SparkDLC.id("crimson_wither_skull");
    /**
     * The Knight challenged a good player and dies at once. Forced, body kept, no killer, and registered
     * trait-terminal (owner 2026-10-30).
     * 骑士对好人发起决斗，当场自裁。强制击杀、保留尸体、无凶手，并注册为天赋终结死亡原因（所有者 2026-10-30）。
     */
    public static final Identifier DUEL_SUICIDE = SparkDLC.id("duel_suicide");
    /**
     * The duel ran 120 s without a duel kill (both die). Forced, body kept, no killer, and registered
     * trait-terminal (owner 2026-10-30). Third-party interference no longer kills the other duelist
     * (owner 2026-10-31).
     * 决斗 120 秒未分胜负（双方均死）。强制击杀、保留尸体、无凶手，并注册为天赋终结死亡原因（所有者 2026-10-30）。
     * 第三方干预不再使另一名决斗者死亡（所有者 2026-10-31）。
     */
    public static final Identifier DUEL_FAILED = SparkDLC.id("duel_failed");
    /**
     * Legacy: the Knight's push-off penalty before it moved to Wathe's {@code shot_innocent}. Nothing produces it now;
     * the id, its lang line and its Prophecy PENALTY group stay so older replays and records still read.
     * 旧版：骑士推下好人的惩罚改用 Wathe 的 {@code shot_innocent} 之前的原因。现已无处产生；保留该 id、语言条目与预言
     * PENALTY 分组，使旧回放与记录仍可读取。
     */
    public static final Identifier CEREBELLUM = SparkDLC.id("cerebellum");
    /**
     * The Ferryman's 1.5 s pardon window expired: the held kill replays with this reason when the original one is
     * unknown. Ordinary, non-forced kill; the body follows the held kill's own {@code spawnBody}.
     * 摆渡人的 1.5 秒宽恕窗口过期：原死亡原因未知时以该原因重放被扣住的击杀。普通、非强制击杀；是否留尸沿用被扣住击杀
     * 自身的 {@code spawnBody}。
     */
    public static final Identifier PARDON_EXPIRED = SparkDLC.id("pardon_expired");
    /**
     * A Vulture ate the fake corpse of a marked attacker feigning (10 s) before the Ferryman: forced, body-less and
     * registered trait-terminal, so the player dies outright (the {@link #FIEND_DEVOURED} pattern). Never shown on
     * the fake corpse itself, which carries a common murder reason.
     * 秃鹫吃掉了在摆渡人面前假死（10 秒）的被标记者的假尸体：强制、不留尸体，并注册为天赋终结死亡原因，该玩家直接
     * 死亡（沿用 {@link #FIEND_DEVOURED} 的做法）。假尸体本身从不显示该原因，而是显示常见谋杀死因。
     */
    public static final Identifier FERRYMAN_FEIGN = SparkDLC.id("ferryman_feign");
    /**
     * Every Lost Soul of a Soul Moment died: the Ferryman dies with them and the moment ends.
     * 亡魂时刻的迷失灵魂全部死亡：摆渡人随之而亡，时刻结束。
     */
    public static final Identifier FERRYMAN_MOMENT_LOST = SparkDLC.id("ferryman_moment_lost");
    /**
     * A third party attacked a duelist while the duel variable was 1. Forced, body kept, no killer, and registered
     * trait-terminal, so the attacker's traits and every shield are bypassed; the attack itself resolves normally
     * (owner 2026-10-31).
     * 决斗变量为 1 时第三人攻击决斗者。强制击杀、保留尸体、无凶手，并注册为天赋终结死亡原因，绕过攻击者
     * 的词条与一切护盾；攻击本身正常结算（所有者 2026-10-31）。
     */
    public static final Identifier DUEL_INTERFERENCE = SparkDLC.id("duel_interference");
    /**
     * A good player (for the Knight) outside the pair killed the Knight's duel target: the Knight dies with this reason
     * while the interferer still dies with {@link #DUEL_INTERFERENCE}. Same handling as that reason (forced, body
     * kept, no killer, trait-terminal); only the death message differs.
     * 决斗双方以外的（对骑士而言的）好人杀死了骑士的决斗目标：骑士以该原因死亡，干扰者仍以 {@link #DUEL_INTERFERENCE}
     * 死亡。处理方式与该原因相同（强制、保留尸体、无凶手、天赋终结死亡原因），仅死亡信息不同。
     */
    public static final Identifier DUEL_TARGET_STOLEN = SparkDLC.id("duel_target_stolen");
    /**
     * 二阶堂希罗's Rope finished its strangle (窒息 / Asphyxiated). The kill bypasses shields without consuming them
     * (owner spec 2026-11-11); how it is issued belongs to {@code item/rope/RopeStrangleService}.
     * 二阶堂希罗的绳索完成勒杀（窒息）。该击杀无视护盾且不消耗护盾（所有者规格 2026-11-11）；具体的击杀方式由
     * {@code item/rope/RopeStrangleService} 负责。
     */
    public static final Identifier STRANGLED = SparkDLC.id("strangled");
    /**
     * Sphinx Hao's "手"枪 fist landed (被嘉豪的铁拳砸死了). One non-forced kill, so every shield applies; the same id as
     * {@code SphinxHaoRules.DEATH_REASON}. The role kits read this field directly
     * (Partygoer / Bomber drone parity).
     * 狮身豪的“手”枪拳头命中（被嘉豪的铁拳砸死了）。一次非强制击杀，因此所有护盾都生效；与
     * {@code SphinxHaoRules.DEATH_REASON} 是同一 id。职业套件直接读取此字段
     * （派对客 / 轰炸者无人机一致处理）。
     */
    public static final Identifier SPHINX_HAO_FIST = SparkDLC.id("sphinx_hao_fist");
    /**
     * Bled out in body-health mode: a bleed tick of the body conditions left the pool lethal
     * ({@code health.condition.BodyConditionService}). One non-forced kill, credited to the player whose hit last
     * started or worsened the bleeding while that player is online, else to nobody.
     * 部位血量模式下失血而死：伤病状态的一次出血跳伤使血量池致死（{@code health.condition.BodyConditionService}）。一次非强制
     * 击杀，记在最后一次引发或加重出血的那一击的玩家名下（该玩家在线时），否则不记在任何人名下。
     */
    public static final Identifier BLEED_OUT = SparkDLC.id("bleed_out");
    /**
     * 夏目安安's Mischief pencil (捣蛋鬼, 2026-12-04) stabbed a player whose body-health pool it left lethal. One
     * non-forced kill credited to the placer while online; it only exists in health mode (in classic mode the pencil
     * never kills). Issued by {@code role/killer/natsume/NatsumeMischiefPencilEntity}.
     * 夏目安安的捣蛋鬼（2026-12-04）刺中一名玩家并使其部位血量池致死。一次非强制击杀，放置者在线时记在其名下；只存在于血量模式
     * （原模式下铅笔从不击杀）。由 {@code role/killer/natsume/NatsumeMischiefPencilEntity} 发出。
     */
    public static final Identifier MISCHIEF_PENCIL = SparkDLC.id("mischief_pencil");
    /**
     * The Apprentice Wand's Fireball hit a player (owner 2026-12-08: "命中玩家会使玩家死亡"). One non-forced outright
     * attack in both damage modes, credited to the caster; issued by {@code item/apprenticewand/ApprenticeWandCasting}.
     * 见习法杖的火球术命中玩家（所有者 2026-12-08：“命中玩家会使玩家死亡”）。两种伤害模式下都是一次非强制的直接击杀攻击，记在施法者
     * 名下；由 {@code item/apprenticewand/ApprenticeWandCasting} 发出。
     */
    public static final Identifier APPRENTICE_FIREBALL = SparkDLC.id("apprentice_fireball");
    /**
     * A player burned 5 s in an Apprentice Wand Fire field. One non-forced outright attack, credited to the caster only
     * while the caster is online, playing and alive; issued by {@code item/apprenticewand/ApprenticeWandFields}.
     * 玩家在见习法杖的火焰域中燃烧满 5 秒。一次非强制的直接击杀攻击，只在施法者在线、在局且存活时记在其名下；由
     * {@code item/apprenticewand/ApprenticeWandFields} 发出。
     */
    public static final Identifier APPRENTICE_FIRE_FIELD = SparkDLC.id("apprentice_fire_field");
    /**
     * A thrown Throwing Knife hit a player (owner 2026-12-08). One non-forced attack through {@code Attacks.strike},
     * credited to the thrower: outright in classic mode, 8.5 on the part its flight enters in health mode (the
     * shuriken's number). Issued by {@code entity/ThrowingKnifeEntity}.
     * 投出的飞刀命中玩家（所有者 2026-12-08）。经 {@code Attacks.strike} 的一次非强制攻击，记在投掷者名下：原模式直接击杀，血量模式
     * 对其飞行轨迹进入的部位造成 8.5（与手里剑相同）。由 {@code entity/ThrowingKnifeEntity} 发出。
     */
    public static final Identifier THROWING_KNIFE = SparkDLC.id("throwing_knife");
    /**
     * A Rival Blades duellist's longblade blow (combo step, lunge, heavy strike, lost clash) or a blank longblade's
     * melee hit (owner 2026-12-08). One attack through {@code Attacks.strike}, credited to the striker. Issued by
     * {@code item/rivallongblade} and {@code role/neutral/rivalblades}.
     * 对立双刃决斗者的长刀攻击（连招、突进、重击、拼刀落败）或白板长刀的近战命中（所有者 2026-12-08）。经 {@code Attacks.strike}
     * 的一次攻击，记在出手者名下。由 {@code item/rivallongblade} 与 {@code role/neutral/rivalblades} 发出。
     */
    public static final Identifier RIVAL_LONGBLADE = SparkDLC.id("rival_longblade");
    /**
     * A Rival Blades duellist who stayed out of combat too long and had fewer than two shields left (owner 2026-12-08).
     * A death of the duel's own rule, not an attack: no killer. Issued by {@code role/neutral/rivalblades}.
     * 对立双刃决斗者长时间脱战且剩余护盾不足两层（所有者 2026-12-08）。决斗自身规则造成的死亡，不是攻击：没有击杀者。由
     * {@code role/neutral/rivalblades} 发出。
     */
    public static final Identifier RIVAL_OUT_OF_COMBAT = SparkDLC.id("rival_out_of_combat");
    /**
     * A player burned in an Incendiary Grenade's area (2026-12-08). Non-forced attacks through {@code Attacks.strike},
     * credited to the thrower while he is alive and playing: classic mode kills after 2 s inside without leaving, health
     * mode burns every part, unarmoured, every 5 ticks inside (a full base pool dies at 2 s). Issued by
     * {@code item/areagrenade/AreaGrenadeAreas}.
     * 在燃烧弹区域里被烧（2026-12-08）。经 {@code Attacks.strike} 的非强制攻击，投掷者存活且在局时记在其名下：原模式在区域内不离开
     * 地待满 2 秒即击杀，血量模式在区域内每 5 刻对每个部位造成不经护甲的灼烧（满额基础血量池在 2 秒时死亡）。由
     * {@code item/areagrenade/AreaGrenadeAreas} 发出。
     */
    public static final Identifier INCENDIARY_GRENADE = SparkDLC.id("incendiary_grenade");
    /**
     * The Lone Walker Moment ran its 150 s (StarRailExpress' Loose End timeout): the Lone Walker dies. A death of the
     * Moment's own rule, not an attack: forced, body kept, no killer, registered trait-terminal; the death then rewinds
     * the round like any Lone Walker death. Issued by {@code role/neutral/lonewalker}.
     * 孤行者时刻满 150 秒（StarRailExpress 的亡命徒超时）：孤行者死亡。时刻自身规则造成的死亡，不是攻击：强制、保留尸体、没有
     * 击杀者，并登记为天赋终结死因；这次死亡随后像任何孤行者死亡一样触发整局回溯。由 {@code role/neutral/lonewalker} 发出。
     */
    public static final Identifier LONE_WALKER_TIMEOUT = SparkDLC.id("lone_walker_timeout");
    /**
     * A Cat Killer whose psycho mode ran out (owner 2026-12-09, StarRailExpress {@code wifi:cat_killer}, "猫娘阳寿已尽").
     * A death of the role's own rule, not an attack: no killer. Issued by {@code role/killer/catkiller}.
     * 狂暴结束的猫娘杀手（所有者 2026-12-09，StarRailExpress {@code wifi:cat_killer}，“猫娘阳寿已尽”）。职业自身规则造成的死亡，
     * 不是攻击：没有击杀者。由 {@code role/killer/catkiller} 发出。
     */
    public static final Identifier CAT_KILLER_EXPIRED = SparkDLC.id("cat_killer_expired");
    /**
     * A servant of Remilia whose 180 s ran out (owner 2026-12-09, StarRailExpress {@code DeathReasons.TIMEOUT}). A
     * death of the role's own rule, not an attack: no killer. Issued by {@code role/killer/remiliaservant}.
     * 180 秒耗尽的大小姐的仆从（所有者 2026-12-09，StarRailExpress {@code DeathReasons.TIMEOUT}）。职业自身规则造成的死亡，不是
     * 攻击：没有击杀者。由 {@code role/killer/remiliaservant} 发出。
     */
    public static final Identifier REMILIA_SERVANT_EXPIRED = SparkDLC.id("remilia_servant_expired");
    /**
     * The Sack Ghost's soul devour (魂噬, owner 2026-12-09, StarRailExpress {@code soul_devour}): its melee kill of an
     * enemy at 15 SAN or less. An attack of the Sack Ghost. Issued by {@code role/killer/sackghost}.
     * 布袋鬼的魂噬（所有者 2026-12-09，StarRailExpress {@code soul_devour}）：对心情值不高于 15 的敌人的近战击杀。布袋鬼的攻击。
     * 由 {@code role/killer/sackghost} 发出。
     */
    public static final Identifier SOUL_DEVOUR = SparkDLC.id("soul_devour");
    /**
     * The Parasite ghost art's execution (寄生噬魂, StarRailExpress {@code sack_ghost_parasite}): the art drained its
     * victim to 0 SAN. An attack of whoever used the art. Issued by {@code role/killer/sackghost}.
     * 寄生诡物的处决（寄生噬魂，StarRailExpress {@code sack_ghost_parasite}）：诡物把受害者的心情值削到了 0。使用诡物者的攻击。
     * 由 {@code role/killer/sackghost} 发出。
     */
    public static final Identifier SACK_GHOST_PARASITE = SparkDLC.id("sack_ghost_parasite");
    /**
     * The realm's verdict (里世界判死): a player marked in the Sack Ghost's realm when the realm ends by itself. A
     * forced death of the role's own rule, credited to the ghost, and a trait-terminal reason (registered by
     * {@code SackGhostFeatureService}): trait protections do not answer it.
     * 里世界判死：里世界自然结束时仍带有标记的玩家。职业自身规则造成的强制死亡，记在布袋鬼名下，并且是词条终结死因（由
     * {@code SackGhostFeatureService} 登记）：词条保护不对它作答。
     */
    public static final Identifier SACK_GHOST_CONDEMNED = SparkDLC.id("sack_ghost_condemned");
    /**
     * A stab of the Barbarian Blade (owner 2026-12-09, StarRailExpress {@code BarbarianKnifeItem}). One attack through
     * {@code Attacks.strike}, credited to the holder, with a reason of its own so that the punishments keyed on the
     * Wathe knife never read it: a kill with the blade carries no penalty. Issued by {@code item/barbarianknife}.
     * 野人利刃的一刺（所有者 2026-12-09，StarRailExpress {@code BarbarianKnifeItem}）。经 {@code Attacks.strike} 的一次攻击，
     * 记在持有者名下；使用独立死因，因此按 Wathe 小刀判定的各项惩罚都读不到它：用利刃击杀不受任何惩罚。由
     * {@code item/barbarianknife} 发出。
     */
    public static final Identifier BARBARIAN_KNIFE = SparkDLC.id("barbarian_knife");
    /**
     * A Barbarian whose berserk form (魔了形态) ran out (owner 2026-12-09, StarRailExpress {@code finishBerserk}). A death
     * of the role's own rule, not an attack: forced, no killer, registered trait-terminal. Issued by
     * {@code role/civilian/barbarian}.
     * 魔了形态结束的野人（所有者 2026-12-09，StarRailExpress {@code finishBerserk}）。职业自身规则造成的死亡，不是攻击：强制、
     * 没有击杀者，并登记为词条终结死因。由 {@code role/civilian/barbarian} 发出。
     */
    public static final Identifier BARBARIAN_BERSERK_END = SparkDLC.id("barbarian_berserk_end");
    /**
     * The 20th punch of an Ora Fist rush (owner 2026-12-09): an outright kill, the holder is the killer.
     * 欧拉一拳连打的第 20 拳（所有者 2026-12-09）：直接击杀，持有者为击杀者。
     */
    public static final Identifier ORA_FIST = SparkDLC.id("ora_fist");

    /**
     * A Dio burned by daylight (白天自燃, owner 2026-12-09): an attack with no killer, a per-second unarmoured hit on
     * the pool and one kill call after 20 s of sun elsewhere; protections and death-savers answer it like any
     * attack. Issued by {@code role/killer/dio}.
     * 被日光灼烧的迪奥（白天自燃，所有者 2026-12-09）：一次没有凶手的攻击，在血量池上是每秒一次的无护甲受击，否则是日晒满
     * 20 秒后的一次击杀调用；各项保护与保命效果像对待任何攻击一样对它作答。由 {@code role/killer/dio} 发出。
     */
    public static final Identifier DIO_SUNLIGHT = SparkDLC.id("dio_sunlight");

    /**
     * A Dio whose Final Carnival (最后的狂欢) ran out (owner 2026-12-09, StarRailExpress
     * {@code cancelFinalCarnival}). A death of the role's own rule, not an attack: forced, no killer, registered
     * trait-terminal. Issued by {@code role/killer/dio}.
     * 最后的狂欢时间耗尽的迪奥（所有者 2026-12-09，StarRailExpress {@code cancelFinalCarnival}）。职业自身规则造成的死亡，
     * 不是攻击：强制、没有击杀者，并登记为词条终结死因。由 {@code role/killer/dio} 发出。
     */
    public static final Identifier DIO_FINAL_CARNIVAL_END = SparkDLC.id("dio_final_carnival_end");
    /**
     * The Pathogen Moment's 引爆病毒 (owner 2026-12-13): a Pathogen detonated the shop Virus in a carrier within 3 blocks.
     * An ordinary, non-forced attack of the Pathogen, so protections and shields answer it. Issued by
     * {@code role/neutral/pathogen}.
     * 病原时刻的引爆病毒（所有者 2026-12-13）：病原体引爆了 3 格内带毒者身上的商店病毒。病原体的一次普通、非强制攻击，因此各项
     * 保护与护盾照常作答。由 {@code role/neutral/pathogen} 发出。
     */
    public static final Identifier PATHOGEN_DETONATION = SparkDLC.id("pathogen_detonation");
    /**
     * A bomb drone's blast (owner 2026-12-14, 「自爆无人机不再被认定为定时炸弹击杀，而是无人机爆炸」). Ordinary, non-forced
     * attacks credited to the drone's owner. Until 2026-12-14 the drone passed NoellesRoles' {@code noellesroles:bomb},
     * which stays the timed bomb's own reason (and is still how older replays and records name those drone kills).
     * Issued by {@code role/killer/bomber/drone/DroneCombatService}.
     * 炸弹无人机的爆炸（所有者 2026-12-14，「自爆无人机不再被认定为定时炸弹击杀，而是无人机爆炸」）。普通、非强制的攻击，记在
     * 无人机主人名下。2026-12-14 之前无人机沿用 NoellesRoles 的 {@code noellesroles:bomb}；该死因仍只属于定时炸弹（较早的回放与
     * 记录里那些无人机击杀仍以它命名）。由 {@code role/killer/bomber/drone/DroneCombatService} 发出。
     */
    public static final Identifier DRONE_EXPLOSION = SparkDLC.id("drone_explosion");

    /**
     * Caught in the blast of the demolition mode's bomb ({@code gamemode/demolition/DemolitionService}). One
     * non-forced kill per victim, credited to nobody: the bomb spares neither side and rewards no one.
     * 被爆破模式的炸弹炸死（{@code gamemode/demolition/DemolitionService}）。每名受害者一次非强制击杀，不记在任何人名下：炸弹不分
     * 敌我，也不给任何人奖励。
     */
    public static final Identifier DEMOLITION_BOMB = SparkDLC.id("demolition_bomb");

    private SparkDlcDeathReasons() {
    }
}
