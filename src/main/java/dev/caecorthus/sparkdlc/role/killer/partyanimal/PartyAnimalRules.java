package dev.caecorthus.sparkdlc.role.killer.partyanimal;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.doctor4t.wathe.api.Role;
import net.minecraft.util.Identifier;
import org.agmas.noellesroles.Noellesroles;
import org.jetbrains.annotations.Nullable;

/**
 * Pure rules for the Party Animal's second skill, the Partygoer (派对客) summon. Owner rules, 2026-10-21:
 * 派对狂二技能「派对客」召唤的纯规则。主人 2026-10-21 定下的规则：
 * <ul>
 *   <li>50 coins, unlocked by 2 tasks done as the Party Animal, 60 s cooldown once the Partygoer is gone, one at a
 *   time. / 50 金币；当派对狂期间做完 2 个任务解锁；派对客离场后冷却 60 秒；同时只能有一只。</li>
 *   <li>Hunts at Speed II, carries at Speed IV, rages at Speed V (no particles). / 追人速度 II，扛人速度 IV，狂怒速度 V（无粒子）。</li>
 *   <li>Eats for 5 s plus 5 s per shield layer. / 吃人 5 秒，每层盾加 5 秒。</li>
 *   <li>Prey: alive, playing, not the summoner, and either balloon-marked (any faction, owner 2026-10-25) or under
 *   helium while not the killer faction, an Undercover only from stage 2. / 猎物：存活、在局内、不是召唤者，且被塞了
 *   气球（任何阵营，主人 2026-10-25），或受氦气影响且不是杀手阵营（卧底从二阶段开始才算）。</li>
 *   <li>Rage triggers at most once per Partygoer. / 每只派对客最多狂怒一次。</li>
 *   <li>Killed by anything that can kill a player, in one hit: the killer gets 25 coins and 20% sanity.
 *   / 任何能杀死玩家的东西一击即可打死它：击杀者获得 25 金币与 20% 理智。</li>
 * </ul>
 */
public final class PartyAnimalRules {
    public static final Identifier PARTY_ANIMAL_ID = Identifier.of("noellesroles", "party_animal");

    public static final int SKILL_PRICE = 50;
    public static final int UNLOCK_TASKS = 2;
    public static final int COOLDOWN_TICKS = 60 * 20;

    /** Player walking speed in blocks per tick (0.1 movement attribute = 4.317 b/s). / 玩家步行速度（格/刻）。 */
    public static final double WALK_BLOCKS_PER_TICK = 4.317 / 20.0;
    public static final int HUNT_SPEED_LEVEL = 2;
    public static final int CARRY_SPEED_LEVEL = 4;
    public static final int RAGE_SPEED_LEVEL = 5;
    /**
     * Ladder speed in every phase, a player's climb (2.35 b/s): Speed doesn't make a player climb faster either.
     * 各阶段的爬梯速度，与玩家爬梯相同（2.35 格/秒）：速度效果也不会让玩家爬得更快。
     */
    public static final double CLIMB_BLOCKS_PER_TICK = 2.35 / 20.0;

    public static final int EAT_TICKS_PER_LAYER = 5 * 20;
    /**
     * Vanilla damage points one bite that is not the last deals to the whole body (shared by each part's maximum),
     * through armour, where the body-health pool covers the prey; a shield still takes a whole bite, one layer per
     * bite, and the last bite is still a forced kill (owner's damage sheet, 2026-11-30: {@code partygoer} hit 1,
     * whole body, ×10 body points).
     * 部位血量池覆盖猎物时，非最后一口的每一口经护甲对全身造成的原版伤害点数（按各部位上限分担）；护盾仍整口吸收、每口一层，
     * 最后一口仍为强制击杀（所有者伤害表，2026-11-30：{@code partygoer} 命中 1，全身，部位伤害为其 10 倍）。
     */
    public static final float BITE_DAMAGE = 1.0F;
    /** Eating sound and particles every this many ticks, like a player eating. / 进食声与粒子间隔，与玩家进食相同。 */
    public static final int EAT_SOUND_INTERVAL = 4;
    public static final int HUNT_TIMEOUT_TICKS = 60 * 20;
    public static final int RAGE_STUN_TICKS = 2 * 20;
    public static final int RAGE_CHASE_TIMEOUT_TICKS = 30 * 20;

    /** Grab when the prey's box comes this close (horizontal, between centres). / 猎物水平中心距离不超过此值时抓住。 */
    public static final double GRAB_DISTANCE = 1.1;
    public static final double GRAB_VERTICAL = 1.5;

    public static final int KILL_REWARD_COINS = 25;
    public static final float KILL_REWARD_SANITY = 0.2F;

    /** The Taotie that swallows a Partygoer: Slowness IV, then dies after 5 s. / 吞下派对客的饕餮：缓慢 IV，5 秒后死亡。 */
    public static final int TAOTIE_DEATH_TICKS = 5 * 20;
    public static final int TAOTIE_SLOWNESS_AMPLIFIER = 3;

    /** Sounds reach about 24 blocks (vanilla range = 16 x volume). / 声音约 24 格可闻（原版范围 = 16 x 音量）。 */
    public static final float SOUND_VOLUME = 1.5F;

    public static final Identifier DEATH_REASON_EATEN = SparkDLC.id("partygoer_eaten");
    public static final Identifier DEATH_REASON_KICKED = SparkDLC.id("partygoer_kicked");

    private PartyAnimalRules() {
    }

    public static boolean isPartyAnimal(@Nullable Role role) {
        return role != null && (role == Noellesroles.PARTY_ANIMAL || PARTY_ANIMAL_ID.equals(role.identifier()));
    }

    /** Speed level n adds 20% per level, like the vanilla Speed effect. / 速度等级 n 每级加 20%，与原版速度效果一致。 */
    public static double blocksPerTick(int speedLevel) {
        return WALK_BLOCKS_PER_TICK * (1.0 + 0.2 * Math.max(0, speedLevel));
    }

    /** 5 s for the meal plus 5 s per shield layer. / 5 秒本体加每层盾 5 秒。 */
    public static int eatTicks(int shieldLayers) {
        return EAT_TICKS_PER_LAYER * (Math.max(0, shieldLayers) + 1);
    }

    /** Tasks still missing before the skill unlocks. / 解锁还差的任务数。 */
    public static int remainingTasks(int completedTasks) {
        return Math.max(0, UNLOCK_TASKS - completedTasks);
    }

    public static boolean isUnlocked(int completedTasks) {
        return completedTasks >= UNLOCK_TASKS;
    }

    /**
     * Whether a player may be hunted. A balloon makes anyone prey, killer teammates included (owner 2026-10-25), so
     * hunting a balloon-marked Undercover outs nothing. Helium alone spares the killer faction, and the Undercover reads
     * as a killer until stage 2, so before that it is left alone like a real killer (hunting it would out it).
     * 玩家能否被猎捕。被塞气球的人一律是猎物，包括杀手队友（主人 2026-10-25），所以抓被塞气球的卧底不会暴露身份。只受氦气
     * 影响时不抓杀手阵营；卧底在二阶段前看起来是杀手，因此像真杀手一样不抓（否则会暴露身份）。
     */
    public static boolean isValidPrey(boolean aliveAndPlaying, boolean swallowed, boolean isSummoner,
                                      boolean effectiveKiller, boolean undercover, boolean undercoverStage2,
                                      boolean helium, boolean balloonMarked, boolean alreadyCarried) {
        if (!aliveAndPlaying || swallowed || isSummoner || alreadyCarried) {
            return false;
        }
        if (balloonMarked) {
            return true;
        }
        if (!helium) {
            return false;
        }
        if (undercover) {
            return undercoverStage2;
        }
        return !effectiveKiller;
    }

    /**
     * Rage needs the prey in hand (carried or being eaten), rage still unused, and a living killer who is neither the
     * prey nor on the summoner's team ({@link #isSummonerTeam}); otherwise the Partygoer gives up and vanishes.
     * 狂怒需要猎物在手中（被扛着或正在被吃）、狂怒未用过，且击杀者还活着、不是猎物本人、也不是召唤者一方（isSummonerTeam）；
     * 否则派对客放弃并消失。
     */
    public static boolean triggersRage(boolean preyInHand, boolean rageUsed, boolean killerKnown, boolean killerAlive,
                                       boolean killerIsPrey, boolean killerIsSummonerTeam) {
        return preyInHand && !rageUsed && killerKnown && killerAlive && !killerIsPrey && !killerIsSummonerTeam;
    }

    /** A player's side for the rage rule. / 狂怒规则中玩家所属的一方。 */
    public enum Side {
        KILLER,
        CIVILIAN,
        /** Neutrals: each is a team of one. / 中立：各自一队。 */
        OTHER
    }

    /**
     * The side a player reads as. The Undercover reads as a killer until stage 2, like {@link #isValidPrey}, so rage
     * never outs it.
     * 玩家看起来属于哪一方。卧底在二阶段前看起来是杀手（与 isValidPrey 一致），因此狂怒不会暴露它。
     */
    public static Side side(boolean effectiveKiller, boolean effectiveCivilian, boolean undercover,
                            boolean undercoverStage2) {
        if (undercover) {
            return undercoverStage2 ? Side.CIVILIAN : Side.KILLER;
        }
        if (effectiveKiller) {
            return Side.KILLER;
        }
        return effectiveCivilian ? Side.CIVILIAN : Side.OTHER;
    }

    /**
     * Rage never turns on its own team (owner rule 2026-10-21): the summoner and anyone on the summoner's side.
     * 狂怒从不冲自己人（所有者规则 2026-10-21）：召唤者本人及与召唤者同一方的人。
     */
    public static boolean isSummonerTeam(boolean killerIsSummoner, Side summoner, Side killer) {
        return killerIsSummoner || summoner != Side.OTHER && summoner == killer;
    }

    /** HUD/sync cadence: once per second, plus the last tick. / HUD 同步节奏：每秒一次，以及最后一刻。 */
    public static boolean shouldSyncCooldown(int ticks) {
        return ticks % 20 == 0 || ticks == 1;
    }
}
