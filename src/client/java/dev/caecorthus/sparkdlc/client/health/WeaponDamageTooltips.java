package dev.caecorthus.sparkdlc.client.health;

import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.item.blade.BladeRules;
import dev.caecorthus.sparkdlc.item.grenade.GrenadeBlastRules;
import dev.caecorthus.sparkdlc.item.gun.WatheGunRules;
import dev.caecorthus.sparkdlc.item.m16a4.M16A4Rules;
import dev.caecorthus.sparkdlc.item.m1903a4.M1903A4Rules;
import dev.caecorthus.sparkdlc.item.m67.M67Rules;
import dev.caecorthus.sparkdlc.item.throwingaxe.ThrowingAxeRules;
import dev.caecorthus.sparkdlc.role.civilian.demonhunter.DemonHunterPistolRules;
import dev.caecorthus.sparkdlc.role.civilian.savior.SaviorRules;
import dev.caecorthus.sparkdlc.role.civilian.usec.UsecAmmoType;
import dev.caecorthus.sparkdlc.role.jiahao.sphinxhao.gun.SphinxHaoGunRules;
import dev.caecorthus.sparkdlc.role.killer.bandit.BanditAmmo;
import dev.caecorthus.sparkdlc.role.killer.bandit.BanditRevolverRules;
import dev.caecorthus.sparkdlc.role.killer.bomber.drone.DroneRules;
import dev.caecorthus.sparkdlc.role.killer.hunter.HunterRules;
import dev.caecorthus.sparkdlc.role.killer.hunter.HunterShotgunAim;
import dev.caecorthus.sparkdlc.role.killer.ninja.NinjaRules;
import dev.caecorthus.sparkdlc.role.killer.serialkiller.SerialKillerConstants;
import dev.caecorthus.sparkdlc.role.witch.grandwitch.GrandWitchRules;
import dev.caecorthus.sparkdlc.role.witch.potiongunner.PotionGunnerRules;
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
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import org.agmas.noellesroles.ModItems;
import org.jetbrains.annotations.Nullable;

/**
 * Body-damage lines on the tooltips of the weapons whose health-mode damage is a Java constant rather than a vanilla
 * {@code generic.attack_damage} attribute (owner 2026-12-01): guns, thrown weapons, blasts, the stab of each blade
 * (the attribute shows only its plain click) and the dash of the Ceremonial Sword. Every number is read from the same
 * common rules constant the hit uses, so tooltip and gameplay cannot drift; it is shown in vanilla points (×10 is
 * body points), formatted like a vanilla attribute line and in its dark green. The lines are shown only while the
 * server's health mode is on ({@link HealthModeComponent}, synced to every client): with it off these weapons kill
 * outright and a damage number would be wrong. Wathe's and NoellesRoles' own items are covered through their item
 * fields, like the mod's own.
 * 部位伤害提示行，加在血量模式伤害来自 Java 常量而非原版 {@code generic.attack_damage} 属性的武器上（所有者 2026-12-01）：
 * 枪械、投掷武器、爆炸物、每把刀刃的刺击（属性只显示其普通左键）以及仪式剑的冲刺。每个数值都读自受击所用的同一个公共规则常量，
 * 因此提示与玩法不会脱节；以原版点数显示（×10 即部位点数），格式与颜色（深绿）同原版属性行。只在服务器开启血量模式时显示
 * （{@link HealthModeComponent}，同步给所有客户端）：关闭时这些武器直接击杀，显示伤害数值是错误的。Wathe 与 NoellesRoles
 * 自己的物品通过它们的物品字段覆盖，与本模组物品相同。
 */
public final class WeaponDamageTooltips {
    private static final String KEY_PREFIX = "tooltip.sparkdlc.damage.";
    private static final Formatting COLOR = Formatting.DARK_GREEN;

    /** Built on the first tooltip, when every registry is filled. / 在第一次显示提示时构建，此时所有注册表均已填充。 */
    private static @Nullable Map<Item, List<Line>> table;

    private WeaponDamageTooltips() {
    }

    public static void register() {
        ItemTooltipCallback.EVENT.register((stack, context, type, lines) -> append(stack, lines));
    }

    private static void append(ItemStack stack, List<Text> lines) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (stack.isEmpty() || client.world == null || !HealthModeComponent.isEnabled(client.world)) {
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
     * The one table of item → lines. A gun whose damage depends on its round lists one line per round, labelled;
     * a round that is its own item also carries its unlabelled line.
     * 唯一的“物品 → 提示行”表。伤害取决于子弹的枪按弹种各列一行并标注弹种；本身是物品的子弹另带一行不加标注的伤害。
     */
    private static Map<Item, List<Line>> build() {
        Map<Item, List<Line>> lines = new IdentityHashMap<>();
        // Guns. / 枪械。
        add(lines, WatheItems.REVOLVER, Line.of(Kind.SHOT, WatheGunRules.REVOLVER_SHOT_DAMAGE));
        add(lines, WatheItems.DERRINGER, Line.of(Kind.SHOT, WatheGunRules.DERRINGER_SHOT_DAMAGE));
        add(lines, SparkDlcItems.m1903a4(), Line.of(Kind.SHOT, M1903A4Rules.SHOT_DAMAGE));
        add(lines, SparkDlcItems.m16a4(), Line.of(Kind.SHOT, M16A4Rules.ROUND_DAMAGE));
        add(lines, ModItems.DEMON_HUNTER_PISTOL, Line.of(Kind.SHOT, DemonHunterPistolRules.SHOT_DAMAGE));
        add(lines, SparkDlcItems.saviorPistol(), Line.of(Kind.SHOT, SaviorRules.PISTOL_SHOT_DAMAGE));
        add(lines, SparkDlcItems.serialPistol(), Line.of(Kind.SHOT, SerialKillerConstants.PISTOL_SHOT_DAMAGE));
        add(lines, SparkDlcItems.serialLeftPistol(), Line.of(Kind.SHOT, SerialKillerConstants.PISTOL_SHOT_DAMAGE));
        add(lines, SparkDlcItems.sphinxHaoHandGun(), Line.of(Kind.SHOT, SphinxHaoGunRules.FIST_DAMAGE));
        for (BanditAmmo ammo : BanditAmmo.values()) {
            add(lines, SparkDlcItems.banditRevolver(), Line.of(Kind.SHOT, BanditRevolverRules.shotDamage(ammo),
                    Text.literal(ammo.name())));
        }
        for (UsecAmmoType ammo : UsecAmmoType.values()) {
            Item round = switch (ammo) {
                case FMJ -> SparkDlcItems.usecFmjRound();
                case AP -> SparkDlcItems.usecApRound();
            };
            add(lines, SparkDlcItems.usecRifle(), Line.of(Kind.SHOT, ammo.bodyDamage(), round.getName()));
            add(lines, round, Line.of(Kind.SHOT, ammo.bodyDamage()));
        }
        Line buckshot = Line.pellets(HunterRules.BUCKSHOT_PELLET_DAMAGE, HunterShotgunAim.RAY_COUNT, null);
        Line slug = Line.of(Kind.SHOT, HunterRules.SLUG_SHOT_DAMAGE);
        add(lines, SparkDlcItems.doubleBarrelShotgun(), Line.pellets(HunterRules.BUCKSHOT_PELLET_DAMAGE,
                HunterShotgunAim.RAY_COUNT, Text.translatable("item.sparkdlc.double_barrel_shotgun.tooltip.buckshot")));
        add(lines, SparkDlcItems.doubleBarrelShotgun(), Line.of(Kind.SHOT, HunterRules.SLUG_SHOT_DAMAGE,
                Text.translatable("item.sparkdlc.double_barrel_shotgun.tooltip.slug")));
        add(lines, SparkDlcItems.doubleBarrelShell(), buckshot);
        add(lines, SparkDlcItems.doubleBarrelSlug(), slug);
        // Thrown weapons. / 投掷武器。
        add(lines, SparkDlcItems.ninjaShuriken(), Line.of(Kind.THROWN, NinjaRules.NINJA_SHURIKEN_DAMAGE));
        add(lines, ModItems.THROWING_AXE, Line.of(Kind.THROWN, ThrowingAxeRules.DAMAGE));
        // Blasts, per body ray. / 爆炸物，按每道部位射线。
        add(lines, WatheItems.GRENADE, Line.of(Kind.BLAST, GrenadeBlastRules.WATHE_RAY_DAMAGE));
        add(lines, SparkDlcItems.m67(), Line.of(Kind.BLAST, M67Rules.BLAST_RAY_DAMAGE));
        add(lines, SparkDlcItems.bombDrone(), Line.of(Kind.BLAST, DroneRules.BOMB_BLAST_RAY_DAMAGE));
        add(lines, SparkDlcItems.trShell(), Line.of(Kind.BLAST, PotionGunnerRules.TR_RAY_DAMAGE));
        add(lines, SparkDlcItems.potionLauncher(), Line.of(Kind.BACKBLAST, PotionGunnerRules.BACKBLAST_DAMAGE));
        // Blade stabs (the plain click is the attribute line) and the Ceremonial Sword's dash.
        // 刀刃刺击（普通左键由属性行显示）与仪式剑冲刺。
        add(lines, WatheItems.KNIFE, Line.of(Kind.STAB, BladeRules.KNIFE_STAB_DAMAGE));
        add(lines, SparkDlcItems.ninjaKnife(), Line.of(Kind.STAB, BladeRules.KUNAI_STAB_DAMAGE));
        add(lines, SparkDlcItems.vendettaKnife(), Line.of(Kind.STAB, BladeRules.VENDETTA_KNIFE_STAB_DAMAGE));
        add(lines, SparkDlcItems.crossSword(), Line.of(Kind.STAB, BladeRules.CROSS_SWORD_STAB_DAMAGE));
        add(lines, SparkDlcItems.swordfish(), Line.of(Kind.STAB, BladeRules.SWORDFISH_STAB_DAMAGE));
        add(lines, SparkDlcItems.ceremonialSword(), Line.of(Kind.DASH, GrandWitchRules.CEREMONIAL_SWORD_DASH_DAMAGE));
        return lines;
    }

    private static void add(Map<Item, List<Line>> lines, Item item, Line line) {
        lines.computeIfAbsent(item, ignored -> new ArrayList<>()).add(line);
    }

    /** What a line names; its lang key is {@code tooltip.sparkdlc.damage.<key>}. / 提示行的种类，语言键为该前缀加 key。 */
    private enum Kind {
        SHOT("shot"),
        PELLETS("pellets"),
        THROWN("thrown"),
        BLAST("blast"),
        BACKBLAST("backblast"),
        STAB("stab"),
        DASH("dash");

        private final String key;

        Kind(String key) {
            this.key = key;
        }
    }

    /**
     * One line: the kind, the damage in vanilla points, the pellet count (pellets only) and an optional round label.
     * 一行：种类、原版点数伤害、弹丸数（仅霰弹）与可选的弹种标注。
     */
    private record Line(Kind kind, float damage, int count, @Nullable Text label) {
        static Line of(Kind kind, float damage) {
            return new Line(kind, damage, 0, null);
        }

        static Line of(Kind kind, float damage, Text label) {
            return new Line(kind, damage, 0, label);
        }

        static Line pellets(float damage, int count, @Nullable Text label) {
            return new Line(Kind.PELLETS, damage, count, label);
        }

        Text text() {
            String number = AttributeModifiersComponent.DECIMAL_FORMAT.format(damage);
            MutableText text = kind == Kind.PELLETS
                    ? Text.translatable(KEY_PREFIX + kind.key, number, count)
                    : Text.translatable(KEY_PREFIX + kind.key, number);
            if (label != null) {
                text = Text.translatable(KEY_PREFIX + "with_round", text, label);
            }
            return text.formatted(COLOR);
        }
    }
}
