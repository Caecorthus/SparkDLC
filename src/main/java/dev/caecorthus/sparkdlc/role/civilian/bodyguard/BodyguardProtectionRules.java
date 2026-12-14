package dev.caecorthus.sparkdlc.role.civilian.bodyguard;

import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.Map;

/**
 * Which kills the Bodyguard's vest and Democracy Shield stop (owner-confirmed table, 2026-10-07). Kills are told apart
 * by death reason; the ids (Wathe's, NoellesRoles' and this mod's own, the latter still rebuilt from strings, in part
 * because their roles used to live in another jar) are value-compared here and never passed back to their owners.
 * 保镖防弹衣与民主盾牌能挡哪些击杀（所有者确认的表，2026-10-07）。按死因区分；这些 id（Wathe 的、NoellesRoles 的，以及本模组
 * 自己的——后者仍用字符串重建，部分是因为所属职业曾在另一个 jar 中）在这里只做值比较，从不回传给其所有者。
 *
 * <p>The table is asked about an attack's own reason, never a death cause ({@code attack.api.DeathCause}): the vest
 * and the shield answer attacks, and the kill of a bleed-out is no attack (owner ruling 1, 2026-12-03: shields cannot
 * save a player from bleeding out), so {@code sparkdlc:bleed_out} rightly finds nothing here.
 * 这张表按攻击自身的死因查询，而非解析后的死因（{@code attack.api.DeathCause}）：防弹衣与盾回答的是攻击，而流血致死的击杀不是
 * 攻击（所有者裁决 1，2026-12-03：护盾不能救流血至死的玩家），因此 {@code sparkdlc:bleed_out} 在这里理应查不到任何东西。</p>
 */
public final class BodyguardProtectionRules {
    /** Where the shield measures the attack from. / 盾判定攻击方向时取的来源位置。 */
    public enum Source {
        /** The killer's position. / 攻击者的位置。 */
        ATTACKER,
        /** The killer, who must also be within {@link BodyguardRules#MELEE_MAX_DISTANCE}. / 攻击者，且必须在近战距离内。 */
        MELEE,
        /** The blast centre from {@link AttackOriginScope}, else the killer. / 来自作用域的爆炸中心，没有则取攻击者。 */
        BLAST
    }

    /**
     * @param vest         the vest stops it / 防弹衣能挡
     * @param shieldPoints stamina points a shield block costs; 0 when the shield cannot block it / 盾格挡所需体力点数，0 表示盾挡不住
     * @param source       where the shield's front check measures from / 盾前方判定的来源
     */
    public record Protection(boolean vest, int shieldPoints, Source source) {
        public static final Protection NONE = new Protection(false, 0, Source.ATTACKER);

        public boolean shieldBlocks() {
            return shieldPoints > 0;
        }
    }

    private static final int BLOCK = BodyguardRules.SHIELD_BLOCK_POINTS;
    private static final Protection PHYSICAL = new Protection(true, BLOCK, Source.ATTACKER);
    private static final Identifier BOMB = Identifier.of("noellesroles", "bomb");
    private static final Identifier DRONE_EXPLOSION = Identifier.of("sparkdlc", "drone_explosion");
    private static final Identifier SAVIOR_PISTOL_KILL = Identifier.of("sparkdlc", "savior_pistol_kill");
    private static final Identifier SAVIOR_LIGHTSABER_KILL = Identifier.of("sparkdlc", "lightsaber_kill");
    private static final Map<Identifier, Protection> TABLE = Map.ofEntries(
            Map.entry(Identifier.of("wathe", "knife_stab"), new Protection(true, BLOCK, Source.MELEE)),
            Map.entry(Identifier.of("wathe", "gun_shot"), PHYSICAL),
            Map.entry(Identifier.of("wathe", "bat_hit"), new Protection(true, BLOCK, Source.MELEE)),
            // The Ora Fist's 20th punch (2026-12-09): a melee kill like the bat. / 欧拉一拳的第 20 拳（2026-12-09）：与球棒相同的近战击杀。
            Map.entry(Identifier.of("sparkdlc", "ora_fist"), new Protection(true, BLOCK, Source.MELEE)),
            // The stage-2 Undercover's tactical tomahawk: a melee kill like the knife. / 二阶段卧底的战术斧：与刀相同的近战击杀。
            Map.entry(Identifier.of("sparkdlc", "tomahawk"), new Protection(true, BLOCK, Source.MELEE)),
            Map.entry(Identifier.of("wathe", "grenade"), new Protection(false, BLOCK, Source.BLAST)),
            Map.entry(Identifier.of("noellesroles", "throwing_axe"), PHYSICAL),
            Map.entry(Identifier.of("noellesroles", "demon_hunter_shot"), PHYSICAL),
            Map.entry(Identifier.of("sparkdlc", "ceremonial_blade"),
                    new Protection(false, BodyguardRules.SHIELD_CEREMONIAL_SWORD_POINTS, Source.ATTACKER)),
            // Only the TR shell kills with potion_shell. / 只有 TR 弹会以 potion_shell 致死。
            Map.entry(Identifier.of("sparkdlc", "potion_shell"),
                    new Protection(false, BodyguardRules.SHIELD_TR_SHELL_POINTS, Source.ATTACKER)),
            Map.entry(Identifier.of("sparkdlc", "potion_backblast"), new Protection(false, BLOCK, Source.ATTACKER)),
            Map.entry(Identifier.of("sparkdlc", "ninja_knife_kill"), PHYSICAL),
            Map.entry(Identifier.of("sparkdlc", "ninja_shuriken_kill"), PHYSICAL),
            // The Throwing Knife (2026-12-08): a thrown blade, as the shuriken. / 飞刀（2026-12-08）：投掷利刃，与手里剑相同。
            Map.entry(Identifier.of("sparkdlc", "throwing_knife"), PHYSICAL),
            Map.entry(Identifier.of("sparkdlc", "swordfish_stab"), PHYSICAL),
            Map.entry(Identifier.of("sparkdlc", "mighty_force"), PHYSICAL),
            // The Witch Maiden's crimson wither skull: a gunshot for protections (owner 2026-10-20).
            // 巫女的赤色凋灵之首：防护按枪击处理（所有者 2026-10-20）。
            Map.entry(Identifier.of("sparkdlc", "crimson_wither_skull"), PHYSICAL),
            // The 狮身豪 (Sphinx Hao) hand-gun fist: a gunshot for protections like the crimson skull (vest and
            // shield both stop it; coordinator decision 2026-11-17). / 狮身豪的“手”枪铁拳：防护与赤色凋灵之首
            // 一样按枪击处理（防弹衣与盾都能挡下；协调者 2026-11-17 决定）。
            Map.entry(Identifier.of("sparkdlc", "sphinx_hao_fist"), PHYSICAL),
            // The Savior's pistol and lightsaber kills (SparkWitch PR #200): the shield blocks them, the vest does
            // not (owner 2026-11-09, "盾可以挡住它的击杀"). Each hit is one attack piercing nine layers, which the
            // shield, a barrier, stops whole. / 救世主的手枪与光剑击杀（SparkWitch PR #200）：盾能挡，防弹衣不能（所有者
            // 2026-11-09，“盾可以挡住它的击杀”）。每次命中都是击穿九层的一次攻击，而盾作为屏障把它整个挡下。
            Map.entry(SAVIOR_PISTOL_KILL, new Protection(false, BLOCK, Source.ATTACKER)),
            Map.entry(SAVIOR_LIGHTSABER_KILL, new Protection(false, BLOCK, Source.MELEE)),
            // Party Animal's Partygoer: a worn vest is one layer it chews through (one 5 s bite); a raised shield can't
            // stop a meal. / 派对狂的派对客：穿着的防弹衣算一层，被啃掉一口（5 秒）；举盾挡不住被吃。
            Map.entry(Identifier.of("sparkdlc", "partygoer_eaten"), new Protection(true, 0, Source.ATTACKER))
    );
    /**
     * A Bomber drone's blast ({@code sparkdlc:drone_explosion} since 2026-12-14; before, it shared the carried bomb's
     * reason and was told apart by its blast scope, which the bomb reason still is).
     * 炸弹客无人机的爆炸（自 2026-12-14 起为 {@code sparkdlc:drone_explosion}；此前它与随身炸弹共用死因，靠爆炸作用域区分，
     * 炸弹死因至今仍如此区分）。
     */
    private static final Protection DRONE_BLAST = new Protection(false, BLOCK, Source.BLAST);

    private BodyguardProtectionRules() {
    }

    /**
     * Stamina points a shield block of this kill costs, given the round of the USEC shield-piercing shot being
     * settled (null when there is none): the AXMC never pierces the shield, but a blocked FMJ round costs
     * {@link BodyguardRules#SHIELD_AXMC_FMJ_POINTS} and an AP round {@link BodyguardRules#SHIELD_AXMC_AP_POINTS}
     * (owner 2026-10-07). Null or any other id keeps the table's cost, so revolvers and every other weapon are unchanged.
     * 本次击杀被盾挡下时消耗的体力点数，取决于正在结算的 USEC 穿盾射击的弹种（没有则为 null）：AXMC 从不击穿盾牌，但 FMJ
     * 子弹消耗 {@link BodyguardRules#SHIELD_AXMC_FMJ_POINTS} 点，AP 子弹消耗 {@link BodyguardRules#SHIELD_AXMC_AP_POINTS} 点
     * （所有者 2026-10-07）。null 或其他 id 保持表中的消耗，因此左轮与其他所有武器不变。
     */
    public static int shieldPoints(Protection protection, @Nullable String piercingRoundId) {
        if (BodyguardRules.AXMC_FMJ_ROUND_ID.equals(piercingRoundId)) {
            return BodyguardRules.SHIELD_AXMC_FMJ_POINTS;
        }
        if (BodyguardRules.AXMC_AP_ROUND_ID.equals(piercingRoundId)) {
            return BodyguardRules.SHIELD_AXMC_AP_POINTS;
        }
        return protection.shieldPoints();
    }

    /**
     * @param inBlastScope whether the kill runs inside an {@link AttackOriginScope} blast (grenade, M67, drone)
     *                     / 击杀是否发生在爆炸作用域内（手雷、M67、无人机）
     */
    public static Protection forReason(@Nullable Identifier deathReason, boolean inBlastScope) {
        if (deathReason == null) {
            return Protection.NONE;
        }
        if (BOMB.equals(deathReason) || DRONE_EXPLOSION.equals(deathReason)) {
            return inBlastScope ? DRONE_BLAST : Protection.NONE;
        }
        return TABLE.getOrDefault(deathReason, Protection.NONE);
    }
}
