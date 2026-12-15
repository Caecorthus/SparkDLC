package dev.caecorthus.sparkdlc.health.condition;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.doctor4t.wathe.game.GameConstants;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.damage.DamageTypes;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.util.Identifier;
import org.agmas.noellesroles.Noellesroles;

import java.util.Map;

/**
 * The one table of which wound a landed hit is ({@link BodyWoundKind}), read from the hit's death reason, and for
 * vanilla damage no weapon named from its damage source. Every death reason that can reach the body pool is listed
 * (the health-damage inventory of 2026-11-30); an unknown reason is {@link BodyWoundKind#OTHER}. A weapon that joins
 * the pool with a new death reason adds its row here, or its wounds neither bleed nor fracture beyond OTHER's chance.
 *
 * <p>The reasons of role features are written as ids here, not by their constants, because {@code health} names no
 * role; {@code BodyConditionGameTest} checks that each such id equals its role's constant. Wathe's, NoellesRoles' and
 * the mod's own registry of death reasons ({@link SparkDlcDeathReasons}) are named by their constants.</p>
 *
 * <p>Vanilla damage that no {@code VanillaHitRule} names ({@code wathe:vanilla_death}, no weapon identity) is read
 * from its source: a fall is {@link BodyWoundKind#FALL}; what vanilla lets a helmet soften (an anvil, a falling block,
 * a stalactite) is blunt; an arrow or a trident is sharp; an explosion is a blast; a melee attack by a player or a mob
 * (a bare fist, an unnamed weapon) is blunt; anything else (fire, drowning, magic, the void) is OTHER.</p>
 *
 * 一张表，说明一次落下的受击属于哪类伤口（{@link BodyWoundKind}）：依据这一击的死因；对没有任何武器为之命名的原版伤害，则依据
 * 其伤害来源。能到达部位血量池的每个死因都列于此（2026-11-30 的血量伤害清单）；未知死因为 {@link BodyWoundKind#OTHER}。以新
 * 死因加入血量池的武器要在这里添加一行，否则它的伤口只有 OTHER 的出血与骨折几率。
 *
 * <p>职业功能的死因在这里写成 id 而不是引用其常量，因为 {@code health} 不点名任何职业；{@code BodyConditionGameTest} 检查每个
 * 这样的 id 与其职业的常量相等。Wathe、NoellesRoles 以及本模组自己的死因注册类（{@link SparkDlcDeathReasons}）按常量引用。</p>
 *
 * <p>没有任何 {@code VanillaHitRule} 为之命名的原版伤害（{@code wathe:vanilla_death}，没有武器身份）按其来源判断：摔落为
 * {@link BodyWoundKind#FALL}；原版允许头盔减免的伤害（铁砧、下落方块、钟乳石）为钝器；箭与三叉戟为利器；爆炸为爆炸；玩家或
 * 生物的近战攻击（空手、未命名的武器）为钝器；其余（火焰、溺水、魔法、虚空）为 OTHER。</p>
 */
public final class BodyWoundKinds {
    /** Undercover's tomahawk ({@code UndercoverTomahawkService.DEATH_REASON}). / 卧底的战术战斧。 */
    static final Identifier TOMAHAWK = SparkDLC.id("tomahawk");
    /** Savior's lightsaber ({@code SaviorRules.LIGHTSABER_DEATH_REASON}). / 救世主的光剑。 */
    static final Identifier LIGHTSABER = SparkDLC.id("lightsaber_kill");
    /** Savior's pistol ({@code SaviorRules.PISTOL_DEATH_REASON}). / 救世主的手枪。 */
    static final Identifier SAVIOR_PISTOL = SparkDLC.id("savior_pistol_kill");
    /** A Partygoer's bite ({@code PartyAnimalRules.DEATH_REASON_EATEN}). / 派对客的啃咬。 */
    static final Identifier PARTYGOER_BITE = SparkDLC.id("partygoer_eaten");
    /** 夏目安安's Book Fangs ({@code NatsumeRules.FANGS_SKILL_ID}). / 夏目安安的书页尖牙。 */
    static final Identifier NATSUME_BOOK_FANGS = SparkDLC.id("natsume_book_fangs");

    private static final Map<Identifier, BodyWoundKind> BY_REASON = Map.ofEntries(
            // Blades, thrown blades and bites. / 刀刃、投掷利刃与咬伤。
            Map.entry(GameConstants.DeathReasons.KNIFE, BodyWoundKind.SHARP),
            Map.entry(Noellesroles.DEATH_REASON_THROWING_AXE, BodyWoundKind.SHARP),
            Map.entry(SparkDlcDeathReasons.SWORDFISH_STAB, BodyWoundKind.SHARP),
            Map.entry(SparkDlcDeathReasons.NINJA_KNIFE_KILL, BodyWoundKind.SHARP),
            Map.entry(SparkDlcDeathReasons.NINJA_SHURIKEN_KILL, BodyWoundKind.SHARP),
            Map.entry(SparkDlcDeathReasons.THROWING_KNIFE, BodyWoundKind.SHARP),
            // The Rival Blades longblade (2026-12-08). / 对立双刃的长刀（2026-12-08）。
            Map.entry(SparkDlcDeathReasons.RIVAL_LONGBLADE, BodyWoundKind.SHARP),
            Map.entry(SparkDlcDeathReasons.BARBARIAN_KNIFE, BodyWoundKind.SHARP),
            // The Ora Fist's 20th punch (2026-12-09). / 欧拉一拳的第 20 拳（2026-12-09）。
            Map.entry(SparkDlcDeathReasons.ORA_FIST, BodyWoundKind.BLUNT),
            Map.entry(SparkDlcDeathReasons.CEREMONIAL_BLADE, BodyWoundKind.SHARP),
            Map.entry(TOMAHAWK, BodyWoundKind.SHARP),
            Map.entry(LIGHTSABER, BodyWoundKind.SHARP),
            Map.entry(PARTYGOER_BITE, BodyWoundKind.SHARP),
            Map.entry(NATSUME_BOOK_FANGS, BodyWoundKind.SHARP),
            // 夏目安安's Mischief pencil: a stab of its graphite tip. / 夏目安安的捣蛋鬼：笔尖的一刺。
            Map.entry(SparkDlcDeathReasons.MISCHIEF_PENCIL, BodyWoundKind.SHARP),
            // Guns, projectiles and piercing rays. / 枪械、投射物与穿透射线。
            Map.entry(GameConstants.DeathReasons.GUN, BodyWoundKind.BALLISTIC),
            Map.entry(Noellesroles.DEATH_REASON_DEMON_HUNTER, BodyWoundKind.BALLISTIC),
            Map.entry(SAVIOR_PISTOL, BodyWoundKind.BALLISTIC),
            Map.entry(SparkDlcDeathReasons.CRIMSON_WITHER_SKULL, BodyWoundKind.BALLISTIC),
            Map.entry(SparkDlcDeathReasons.PIERCED_BY_RAY, BodyWoundKind.BALLISTIC),
            // Blasts. / 爆炸。
            Map.entry(GameConstants.DeathReasons.GRENADE, BodyWoundKind.BLAST),
            Map.entry(Noellesroles.DEATH_REASON_BOMB, BodyWoundKind.BLAST),
            // The bomb drone's blast (its own reason since 2026-12-14). / 炸弹无人机的爆炸（自 2026-12-14 起的自有死因）。
            Map.entry(SparkDlcDeathReasons.DRONE_EXPLOSION, BodyWoundKind.BLAST),
            Map.entry(SparkDlcDeathReasons.POTION_SHELL, BodyWoundKind.BLAST),
            Map.entry(SparkDlcDeathReasons.POTION_BACKBLAST, BodyWoundKind.BLAST),
            Map.entry(SparkDlcDeathReasons.DEMOLITION_BOMB, BodyWoundKind.BLAST),
            // The Apprentice Wand's Fireball bursts on the body. / 见习法杖的火球术在身上炸开。
            Map.entry(SparkDlcDeathReasons.APPRENTICE_FIREBALL, BodyWoundKind.BLAST),
            // Blunt blows. / 钝器打击。
            Map.entry(GameConstants.DeathReasons.BAT, BodyWoundKind.BLUNT),
            Map.entry(SparkDlcDeathReasons.MIGHTY_FORCE, BodyWoundKind.BLUNT),
            Map.entry(SparkDlcDeathReasons.SPHINX_HAO_FIST, BodyWoundKind.BLUNT),
            // Choking is no wound that bleeds or breaks a limb. / 窒息不是会出血或折断肢体的伤口。
            Map.entry(SparkDlcDeathReasons.STRANGLED, BodyWoundKind.OTHER),
            // Burning in an Apprentice Wand Fire field neither bleeds nor breaks. / 在见习法杖火焰域中燃烧既不出血也不骨折。
            Map.entry(SparkDlcDeathReasons.APPRENTICE_FIRE_FIELD, BodyWoundKind.OTHER),
            // The Incendiary Grenade's burn (2026-12-08): fire, like the Fire field. / 燃烧弹的灼烧（2026-12-08）：火焰，与火焰域相同。
            Map.entry(SparkDlcDeathReasons.INCENDIARY_GRENADE, BodyWoundKind.OTHER),
            // Dio's daylight burn (2026-12-09): fire, like the Incendiary Grenade's. / 迪奥的日光灼烧（2026-12-09）：火焰，与燃烧弹相同。
            Map.entry(SparkDlcDeathReasons.DIO_SUNLIGHT, BodyWoundKind.OTHER)
    );

    private BodyWoundKinds() {
    }

    /** The kind of a landed hit (class comment). / 一次落下的受击的伤口类别（见类注释）。 */
    public static BodyWoundKind kindOf(BodyHit hit) {
        if (!hit.weapon()) {
            return kindOf(hit.source());
        }
        return kindOf(hit.deathReason());
    }

    /** The kind a death reason names; {@link BodyWoundKind#OTHER} when the table does not list it. / 死因所指的伤口类别；表中没有时为 OTHER。 */
    public static BodyWoundKind kindOf(Identifier deathReason) {
        return BY_REASON.getOrDefault(deathReason, BodyWoundKind.OTHER);
    }

    /** The kind of vanilla damage no weapon named, from its source (class comment). / 没有武器命名的原版伤害按来源判断的类别（见类注释）。 */
    public static BodyWoundKind kindOf(DamageSource source) {
        if (source.isIn(DamageTypeTags.IS_FALL)) {
            return BodyWoundKind.FALL;
        }
        if (source.isIn(DamageTypeTags.DAMAGES_HELMET)) {
            return BodyWoundKind.BLUNT;
        }
        if (source.isOf(DamageTypes.ARROW) || source.isOf(DamageTypes.TRIDENT)) {
            return BodyWoundKind.SHARP;
        }
        if (source.isIn(DamageTypeTags.IS_EXPLOSION)) {
            return BodyWoundKind.BLAST;
        }
        if (source.isOf(DamageTypes.PLAYER_ATTACK) || source.isOf(DamageTypes.MOB_ATTACK)
                || source.isOf(DamageTypes.MOB_ATTACK_NO_AGGRO)) {
            return BodyWoundKind.BLUNT;
        }
        return BodyWoundKind.OTHER;
    }
}
