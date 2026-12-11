package dev.caecorthus.sparkdlc.client.health;

import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.health.BodyPoolCoverage;
import dev.caecorthus.sparkdlc.health.BodyDamageRules;
import dev.caecorthus.sparkdlc.health.BodyHealthRules;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.item.areagrenade.AreaGrenadeRules;
import dev.caecorthus.sparkdlc.item.blade.BladeRules;
import dev.caecorthus.sparkdlc.item.grenade.GrenadeBlastRules;
import dev.caecorthus.sparkdlc.item.gun.WatheGunRules;
import dev.caecorthus.sparkdlc.item.m16a4.M16A4Rules;
import dev.caecorthus.sparkdlc.item.m1903a4.M1903A4Rules;
import dev.caecorthus.sparkdlc.item.m67.M67Rules;
import dev.caecorthus.sparkdlc.item.rope.RopeRules;
import dev.caecorthus.sparkdlc.item.roundbow.RoundBowItem;
import dev.caecorthus.sparkdlc.item.throwingaxe.ThrowingAxeRules;
import dev.caecorthus.sparkdlc.item.throwingknife.ThrowingKnifeRules;
import dev.caecorthus.sparkdlc.role.civilian.demonhunter.DemonHunterPistolRules;
import dev.caecorthus.sparkdlc.role.civilian.savior.SaviorRules;
import dev.caecorthus.sparkdlc.role.civilian.usec.UsecAmmoType;
import dev.caecorthus.sparkdlc.role.civilian.xiake.XiaKe;
import dev.caecorthus.sparkdlc.role.jiahao.sphinxhao.gun.SphinxHaoGunRules;
import dev.caecorthus.sparkdlc.role.killer.bandit.BanditAmmo;
import dev.caecorthus.sparkdlc.role.killer.bandit.BanditAttachment;
import dev.caecorthus.sparkdlc.role.killer.bandit.BanditRevolverRules;
import dev.caecorthus.sparkdlc.role.killer.bomber.drone.DroneRules;
import dev.caecorthus.sparkdlc.role.killer.dream.DreamRole;
import dev.caecorthus.sparkdlc.role.killer.hunter.HunterRules;
import dev.caecorthus.sparkdlc.role.killer.hunter.HunterShotgunAim;
import dev.caecorthus.sparkdlc.role.killer.ninja.NinjaRules;
import dev.caecorthus.sparkdlc.role.killer.serialkiller.SerialKillerConstants;
import dev.caecorthus.sparkdlc.role.killer.witchmaiden.wither.MiniWitherRules;
import dev.caecorthus.sparkdlc.role.witch.grandwitch.GrandWitchRules;
import dev.caecorthus.sparkdlc.role.witch.potiongunner.PotionGunnerRules;
import dev.caecorthus.sparkdlc.role.witch.potiongunner.PotionShellType;
import dev.doctor4t.wathe.index.WatheItems;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.component.type.AttributeModifiersComponent;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import org.agmas.noellesroles.ModItems;
import org.jetbrains.annotations.Nullable;

/**
 * Body-damage lines on the tooltips of the weapons whose health-mode damage is a Java constant rather than a vanilla
 * {@code generic.attack_damage} attribute (owner 2026-12-01): guns and the rounds that are items, thrown weapons,
 * blasts, the stab of each blade (the attribute shows only its plain click), the dash of the Ceremonial Sword, the
 * Wither Gohei's crimson skull, the Rope's chokes, and the PR #21 weapons that deal damage since owner ruling 2
 * (2026-12-03): the poison arrow of the round bows, the Blade of Justice's stab and the Dream axe's chop. A melee weapon's attack damage is not repeated here: vanilla's
 * own "When in Main Hand" line shows it, with health mode on or off ({@code health.MeleeAttackDamage}). Every number
 * is read from the same common rules constant the hit uses, so tooltip and gameplay cannot drift; it is shown in
 * vanilla points (×10 is body points), formatted like a vanilla attribute value but in red, so it does not read as one
 * of vanilla's dark-green attribute lines (owner 2026-12-03). A gun that loads rounds which are items carries no damage
 * line of its own: what it deals is the round's, so the line is on each round (owner 2026-12-03). An item whose hit
 * breaks through shield layers ({@code BodyHit.Builder#piercing}) adds a gold line with how many (owner 2026-12-03),
 * and a Bandit part that adds layers says how many it adds. A blast line also names what its damage per ray is out
 * of: the {@code GrenadeBlastRules.BODY_RAY_COUNT} rays one blast casts in all directions and how far they reach, each
 * ray hurting the part it strikes first. The lines are shown only while health mode is on for the local player
 * ({@link BodyPoolCoverage#healthModeFor}: the server's switch, synced to every client, or a coverage rule on synced
 * state): with it off these weapons kill outright and the numbers would be wrong. Wathe's and NoellesRoles' own items are covered through their item fields, like the mod's own.
 * 部位伤害提示行，加在血量模式伤害来自 Java 常量而非原版 {@code generic.attack_damage} 属性的武器上（所有者 2026-12-01）：
 * 枪械及本身是物品的子弹、投掷武器、爆炸物、每把刀刃的刺击（属性只显示其普通左键）、仪式剑的冲刺、凋灵御币的赤首、绳索的勒颈，
 * 以及自所有者裁决 2（2026-12-03）起造成伤害的 PR #21 武器：圆弓的毒箭、正义之刃的刺击与巨幕之斧的劈砍。
 * 近战武器的攻击伤害不在此重复：原版自身的“在主手时”一行会显示它，无论血量模式开关（{@code health.MeleeAttackDamage}）。每个
 * 数值都读自受击所用的同一个公共规则常量，因此提示与玩法不会脱节；以原版点数显示（×10 即部位点数），数值格式同原版属性，但为
 * 红色，以免被看成原版深绿色的属性行（所有者 2026-12-03）。装填物品子弹的枪自身不带伤害行：它造成的伤害取决于子弹，因此伤害
 * 写在每种子弹上（所有者 2026-12-03）。受击能击穿护盾层（{@code BodyHit.Builder#piercing}）的物品另加一行金色的穿甲层数
 * （所有者 2026-12-03），能增加穿甲层数的强盗配件写明增加多少。爆炸行还说明“每道射线”的伤害出自什么：一次爆炸向四周投出的
 * {@code GrenadeBlastRules.BODY_RAY_COUNT} 道射线及其射程，每道射线伤害它最先击中的部位。只在血量模式对本地玩家开启时显示
 * （{@link BodyPoolCoverage#healthModeFor}：服务器的开关，同步给所有客户端；或基于同步状态的覆盖规则）：关闭时这些武器直接
 * 击杀，显示这些数值是错误的。Wathe 与 NoellesRoles
 * 自己的物品通过它们的物品字段覆盖，与本模组物品相同。
 */
public final class WeaponDamageTooltips {
    private static final String KEY_PREFIX = "tooltip.sparkdlc.damage.";
    private static final Formatting DAMAGE_COLOR = Formatting.RED;
    private static final Formatting PIERCE_COLOR = Formatting.GOLD;

    /** Built on the first tooltip, when every registry is filled. / 在第一次显示提示时构建，此时所有注册表均已填充。 */
    private static @Nullable Map<Item, List<Line>> table;

    private WeaponDamageTooltips() {
    }

    public static void register() {
        ItemTooltipCallback.EVENT.register((stack, context, type, lines) -> append(stack, lines));
    }

    private static void append(ItemStack stack, List<Text> lines) {
        MinecraftClient client = MinecraftClient.getInstance();
        // Health mode for the local player: the switch, or a coverage rule (BodyPoolCoverage). / 血量模式对本地玩家开启：
        // 开关，或覆盖规则（BodyPoolCoverage）。
        if (stack.isEmpty() || client.player == null || !BodyPoolCoverage.healthModeFor(client.player)) {
            return;
        }
        List<Line> own = table().get(stack.getItem());
        if (own == null) {
            return;
        }
        for (Line line : own) {
            lines.add(line.text());
        }
    }

    private static Map<Item, List<Line>> table() {
        if (table == null) {
            table = build();
        }
        return table;
    }

    /**
     * The one table of item → lines, each item's damage first and its pierce after. A gun that loads rounds which are
     * items (the M1903A4, Sphinx Hao's hand gun, the Bandit's revolver, the AXMC, the double-barrel shotgun) is not
     * in it: its rounds carry the lines.
     * 唯一的“物品 → 提示行”表，每个物品先列伤害再列穿甲。装填物品子弹的枪（M1903A4、嘉豪手枪、强盗左轮、AXMC、双管猎枪）不在表中：
     * 提示行在它们的子弹上。
     */
    private static Map<Item, List<Line>> build() {
        Map<Item, List<Line>> lines = new IdentityHashMap<>();
        // Guns that load no round item. / 不装填物品子弹的枪。
        add(lines, WatheItems.REVOLVER, Line.of(Kind.SHOT, WatheGunRules.REVOLVER_SHOT_DAMAGE));
        add(lines, WatheItems.DERRINGER, Line.of(Kind.SHOT, WatheGunRules.DERRINGER_SHOT_DAMAGE));
        add(lines, SparkDlcItems.m16a4(), Line.of(Kind.SHOT, M16A4Rules.ROUND_DAMAGE));
        add(lines, ModItems.DEMON_HUNTER_PISTOL, Line.of(Kind.SHOT, DemonHunterPistolRules.SHOT_DAMAGE));
        add(lines, SparkDlcItems.saviorPistol(), Line.of(Kind.SHOT, SaviorRules.PISTOL_SHOT_DAMAGE));
        addPierce(lines, SparkDlcItems.saviorPistol(), SaviorRules.SHIELD_LAYERS_PIERCED);
        add(lines, SparkDlcItems.serialPistol(), Line.of(Kind.SHOT, SerialKillerConstants.PISTOL_SHOT_DAMAGE));
        add(lines, SparkDlcItems.serialLeftPistol(), Line.of(Kind.SHOT, SerialKillerConstants.PISTOL_SHOT_DAMAGE));
        // Rounds that are items: the damage of the gun they are loaded into. / 本身是物品的子弹：装入枪后造成的伤害。
        add(lines, SparkDlcItems.ammo3006(), Line.of(Kind.SHOT, M1903A4Rules.SHOT_DAMAGE));
        add(lines, SparkDlcItems.sphinxHaoFistAmmo(), Line.of(Kind.SHOT, SphinxHaoGunRules.FIST_DAMAGE));
        for (BanditAmmo ammo : BanditAmmo.values()) {
            Item round = SparkDlcItems.banditAmmo(ammo);
            add(lines, round, Line.of(Kind.SHOT, BanditRevolverRules.shotDamage(ammo)));
            addPierce(lines, round, BanditRevolverRules.shieldLayersPierced(null, ammo));
        }
        for (UsecAmmoType ammo : UsecAmmoType.values()) {
            Item round = switch (ammo) {
                case FMJ -> SparkDlcItems.usecFmjRound();
                case AP -> SparkDlcItems.usecApRound();
            };
            add(lines, round, Line.of(Kind.SHOT, ammo.bodyDamage()));
            addPierce(lines, round, ammo.shieldPierce());
        }
        add(lines, SparkDlcItems.doubleBarrelShell(),
                Line.of(Kind.PELLETS, HunterRules.BUCKSHOT_PELLET_DAMAGE, HunterShotgunAim.RAY_COUNT));
        add(lines, SparkDlcItems.doubleBarrelSlug(), Line.of(Kind.SHOT, HunterRules.SLUG_SHOT_DAMAGE));
        // The poison arrow, the round both round bows load (owner ruling 2, 2026-12-03: the Detective's and the Dream's
        // arrow deal the same). / 毒箭，两张圆弓都装填的弹药（所有者裁决 2，2026-12-03：侦探与巨幕的箭伤害相同）。
        add(lines, SparkDlcItems.poisonArrow(), Line.of(Kind.SHOT, RoundBowItem.ARROW_DAMAGE));
        // A Bandit part whose shot breaks through more layers says how many more (the long barrel's extra attack).
        // 能让一枪多击穿护盾层的强盗配件写明多几层（长枪管的额外攻击）。
        for (BanditAttachment attachment : BanditAttachment.values()) {
            int bonus = BanditRevolverRules.shieldLayersPierced(attachment, null);
            if (bonus > 0) {
                add(lines, SparkDlcItems.banditAttachment(attachment), Line.of(Kind.PIERCE_BONUS, bonus));
            }
        }
        // Thrown weapons, and the crimson skull the Wither Gohei's left-click asks the Mini Wither for.
        // 投掷武器，以及凋灵御币左键令小凋灵射出的赤首。
        add(lines, SparkDlcItems.ninjaShuriken(), Line.of(Kind.THROWN, NinjaRules.NINJA_SHURIKEN_DAMAGE));
        add(lines, ModItems.THROWING_AXE, Line.of(Kind.THROWN, ThrowingAxeRules.DAMAGE));
        add(lines, SparkDlcItems.throwingKnife(), Line.of(Kind.THROWN, ThrowingKnifeRules.DAMAGE));
        add(lines, SparkDlcItems.witherGohei(), Line.of(Kind.SKULL, MiniWitherRules.CRIMSON_SKULL_DAMAGE));
        // Blasts: the damage of one ray, of the rays one blast casts and within its reach. The Grenade Drone drops
        // an ordinary M67 (DroneCombatService), so its blast is the M67's.
        // 爆炸物：一道射线的伤害、一次爆炸投出的射线数及其射程。手雷无人机投下的是普通 M67（DroneCombatService），因此其爆炸即
        // M67 的爆炸。
        Line m67 = Line.of(Kind.BLAST, M67Rules.BLAST_RAY_DAMAGE, GrenadeBlastRules.BODY_RAY_COUNT,
                M67Rules.BLAST_RADIUS);
        add(lines, WatheItems.GRENADE, Line.of(Kind.BLAST, GrenadeBlastRules.WATHE_RAY_DAMAGE,
                GrenadeBlastRules.BODY_RAY_COUNT, GrenadeBlastRules.WATHE_BLAST_RADIUS));
        add(lines, SparkDlcItems.m67(), m67);
        add(lines, SparkDlcItems.grenadeDrone(), m67);
        add(lines, SparkDlcItems.bombDrone(), Line.of(Kind.BLAST, DroneRules.BOMB_BLAST_RAY_DAMAGE,
                GrenadeBlastRules.BODY_RAY_COUNT, DroneRules.BOMB_BLAST_RADIUS));
        add(lines, SparkDlcItems.trShell(), Line.of(Kind.BLAST_CUBE, PotionGunnerRules.TR_RAY_DAMAGE,
                GrenadeBlastRules.BODY_RAY_COUNT, PotionShellType.TR.size()));
        add(lines, SparkDlcItems.potionLauncher(), Line.of(Kind.BACKBLAST, PotionGunnerRules.BACKBLAST_DAMAGE));
        // Blade stabs (the plain click is the attribute line), the Ceremonial Sword's dash, and the melee weapons that
        // break through shield layers: the Savior's lightsaber, and the Ceremonial Sword, whose slash and dash both
        // break through every layer (CeremonialSwordCombatService).
        // 刀刃刺击（普通左键由属性行显示）、仪式剑冲刺，以及能击穿护盾层的近战武器：救世主光剑，以及挥砍与冲刺都击穿所有护盾层的
        // 仪式剑（CeremonialSwordCombatService）。
        add(lines, WatheItems.KNIFE, Line.of(Kind.STAB, BladeRules.KNIFE_STAB_DAMAGE));
        // The Throwing Knife stabs as a Wathe knife; its thrown line is with the thrown weapons above.
        // 飞刀以 Wathe 小刀的方式刺击；其投掷行在上方的投掷武器中。
        add(lines, SparkDlcItems.throwingKnife(), Line.of(Kind.STAB, BladeRules.KNIFE_STAB_DAMAGE));
        add(lines, SparkDlcItems.ninjaKnife(), Line.of(Kind.STAB, BladeRules.KUNAI_STAB_DAMAGE));
        add(lines, SparkDlcItems.vendettaKnife(), Line.of(Kind.STAB, BladeRules.VENDETTA_KNIFE_STAB_DAMAGE));
        add(lines, SparkDlcItems.crossSword(), Line.of(Kind.STAB, BladeRules.CROSS_SWORD_STAB_DAMAGE));
        add(lines, SparkDlcItems.swordfish(), Line.of(Kind.STAB, BladeRules.SWORDFISH_STAB_DAMAGE));
        add(lines, SparkDlcItems.barbarianKnife(), Line.of(Kind.STAB, BladeRules.KNIFE_STAB_DAMAGE));
        // Owner ruling 2 (2026-12-03): the Blade of Justice's second hit in its window is a stab; the Dream axe's killing
        // blow a chop. Neither weapon's vanilla attack is used, so its attribute line says nothing of these.
        // 所有者裁决 2（2026-12-03）：正义之刃窗口内的第二击是一次刺击；巨幕之斧致命的那一下是一次劈砍。两件武器都不使用原版攻击，
        // 因此其属性行与这些数值无关。
        add(lines, SparkDlcItems.bladeOfJustice(), Line.of(Kind.STAB, XiaKe.SECOND_HIT_DAMAGE));
        add(lines, SparkDlcItems.dreamAxe(), Line.of(Kind.CHOP, DreamRole.AXE_DAMAGE));
        add(lines, SparkDlcItems.ceremonialSword(), Line.of(Kind.DASH, GrandWitchRules.CEREMONIAL_SWORD_DASH_DAMAGE));
        add(lines, SparkDlcItems.ceremonialSword(), Line.of(Kind.PIERCE_ALL));
        addPierce(lines, SparkDlcItems.saviorLightsaber(), SaviorRules.SHIELD_LAYERS_PIERCED);
        // The Rope: one choke on the head, unarmoured, at each hit tick of the strangle (RopeStrangleService).
        // 绳索：勒杀的每个受击刻对头部造成一次不经护甲的勒颈（RopeStrangleService）。
        add(lines, SparkDlcItems.rope(), Line.of(Kind.CHOKE, RopeRules.CHOKE_HEAD_DAMAGE,
                RopeRules.CHANNEL_TICKS / RopeRules.HIT_INTERVAL_TICKS));
        // The Incendiary Grenade: inside its fire every part burns, unarmoured, losing its whole base maximum in 2 s
        // (AreaGrenadeRules.burnPoints). / 燃烧弹：在其火中每个部位都被不经护甲地灼烧，2 秒内失去全部基础上限。
        add(lines, SparkDlcItems.incendiaryGrenade(), Line.of(Kind.BURN,
                BodyHealthRules.TOTAL_MAX / (float) BodyDamageRules.VANILLA_DAMAGE_SCALE,
                AreaGrenadeRules.FIRE_LETHAL_TICKS / 20));
        return lines;
    }

    private static void add(Map<Item, List<Line>> lines, Item item, Line line) {
        lines.computeIfAbsent(item, ignored -> new ArrayList<>()).add(line);
    }

    /** The pierce line, for an item that breaks through at least one layer. / 穿甲行，仅加给至少击穿一层的物品。 */
    private static void addPierce(Map<Item, List<Line>> lines, Item item, int layers) {
        if (layers > 0) {
            add(lines, item, Line.of(Kind.PIERCE, layers));
        }
    }

    /**
     * What a line names and its colour; its lang key is {@code tooltip.sparkdlc.damage.<key>}, whose placeholders are
     * the line's numbers in order: the damage first, then what the kind adds (pellets or chokes; a blast's rays and its
     * radius, or the edge of its cube); a pierce line's only number is its layers.
     * 提示行的种类及其颜色，语言键为 {@code tooltip.sparkdlc.damage.<key>}，其占位符依次为该行的数值：先是伤害，再是该种类附加
     * 的内容（弹丸数或勒颈次数；爆炸的射线数与半径，或其立方体的边长）；穿甲行唯一的数值是层数。
     */
    private enum Kind {
        SHOT("shot", DAMAGE_COLOR),
        PELLETS("pellets", DAMAGE_COLOR),
        THROWN("thrown", DAMAGE_COLOR),
        SKULL("skull", DAMAGE_COLOR),
        BLAST("blast", DAMAGE_COLOR),
        BLAST_CUBE("blast_cube", DAMAGE_COLOR),
        BACKBLAST("backblast", DAMAGE_COLOR),
        STAB("stab", DAMAGE_COLOR),
        CHOP("chop", DAMAGE_COLOR),
        DASH("dash", DAMAGE_COLOR),
        CHOKE("choke", DAMAGE_COLOR),
        BURN("burn", DAMAGE_COLOR),
        /** Shield layers one hit breaks through. / 一击可击穿的护盾层数。 */
        PIERCE("pierce", PIERCE_COLOR),
        /** Every absorbing layer ({@code piercing(Integer.MAX_VALUE)}). / 所有吸收型护盾层。 */
        PIERCE_ALL("pierce_all", PIERCE_COLOR),
        /** Layers a Bandit part adds to each shot. / 强盗配件为每一枪增加的层数。 */
        PIERCE_BONUS("pierce_bonus", PIERCE_COLOR);

        private final String key;
        private final Formatting color;

        Kind(String key, Formatting color) {
            this.key = key;
            this.color = color;
        }
    }

    /**
     * One line: the kind and its numbers in the order of the lang key's placeholders (each already formatted).
     * 一行：种类与按语言键占位符顺序排列的数值（均已格式化）。
     */
    private record Line(Kind kind, Object[] numbers) {
        /** Whole numbers are counts; the rest are formatted like a vanilla attribute value. / 整数是计数；其余按原版属性数值格式化。 */
        static Line of(Kind kind, Number... numbers) {
            Object[] formatted = new Object[numbers.length];
            for (int index = 0; index < numbers.length; index++) {
                Number number = numbers[index];
                formatted[index] = number instanceof Integer
                        ? number.toString()
                        : AttributeModifiersComponent.DECIMAL_FORMAT.format(number.doubleValue());
            }
            return new Line(kind, formatted);
        }

        Text text() {
            return Text.translatable(KEY_PREFIX + kind.key, numbers).formatted(kind.color);
        }
    }
}
