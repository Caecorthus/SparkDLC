package dev.caecorthus.sparkdlc.gamemode.teamfight;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.gamemode.demolition.DemolitionMapComponent;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.ArmorPiece;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.ArmorSet;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.ArmorSetEdit;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.GearItem;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.GunCatalog;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.GunChoice;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.GunSlot;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.Loadout;
import dev.caecorthus.sparkdlc.headset.HeadsetSlots;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.BodyHealthRules;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.role.civilian.bear.BearItems;
import dev.caecorthus.sparkdlc.item.m67.M67RoundService;
import dev.caecorthus.sparkdlc.role.special.operator.OperatorRole;
import dev.doctor4t.wathe.api.GameMode;
import dev.doctor4t.wathe.api.WatheGameModes;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.cca.GameRoundEndComponent;
import dev.doctor4t.wathe.cca.GameTimeComponent;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.MapVariablesWorldComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheItems;
import dev.doctor4t.wathe.util.ShopEntry;
import dev.doctor4t.wathe.util.ShopUtils;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.ItemEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.command.CommandOutput;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec2f;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.Vec3i;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * The team fight mode ({@code sparkdlc:team_fight}): its pure rules, what a loadout and an armor set may keep, the
 * administrator commands, the saved forms of its components, and a round played by fake players. The class sits in
 * the feature's package so it reaches the package-private members (one runtime package under Knot).
 * <p>
 * A round is not started through {@code GameFunctions.startGame} / {@code initializeGame}: Wathe's base start queues a
 * map reset, changes game rules and the difficulty and removes whoever is not in the ready area, which a shared
 * game-test world cannot take. The round tests therefore walk Wathe's own order by hand (the mode's
 * {@code initializeGame}, then {@code ON_FINISH_INITIALIZE}, then ACTIVE, the mode's {@code tickServerGameLoop} per
 * tick, and {@code ON_FINISH_FINALIZE} after the stop), all within one server tick, in a batch of their own, and put
 * every global back (game, time, round result, body-health switch, Wathe's map areas, the mode's map and settings,
 * its round). Tests that need a play area give the world one of their own for their length instead of relying on
 * Wathe's defaults.
 * Without TACZ the gun catalog is empty; no assertion depends on that, so the tests also hold where it is installed.
 * <p>
 * 团队战模式（{@code sparkdlc:team_fight}）的测试：纯规则、配装与护甲套可以保留的内容、管理员命令、各组件的存档形式，以及由假玩家
 * 进行的一局。本类放在功能所在的包中，以便访问包内可见的成员（Knot 下属于同一运行时包）。
 * <p>
 * 对局不经 {@code GameFunctions.startGame} / {@code initializeGame} 启动：Wathe 的基础开局会排队重置地图、修改游戏规则与难度，并
 * 移走不在准备区内的玩家，共享的游戏测试世界承受不了这些。因此对局测试按 Wathe 自己的顺序手动走一遍（模式的
 * {@code initializeGame}、{@code ON_FINISH_INITIALIZE}、切换为 ACTIVE、每刻调用模式的 {@code tickServerGameLoop}、停止后的
 * {@code ON_FINISH_FINALIZE}），全部在同一个服务端刻内完成，放在单独的批次里，并恢复所有全局状态（对局、计时、结算、部位血量开关、
 * Wathe 的地图区域、本模式的地图与设置组件、对局组件）。需要游玩区域的测试会在测试期间为世界设置自己的区域，而不依赖 Wathe 的默认值。
 * 没有 TACZ 时枪械目录为空；没有任何断言依赖这一点，因此装有 TACZ 时这些测试同样成立。
 */
public final class TeamFightGameTest implements FabricGameTest {
    private static final Logger LOGGER = LoggerFactory.getLogger("sparkdlc_gametest");

    // The round tests fire Wathe's round events on the shared world: no other test may be mid-flight then.
    // 对局测试会在共享世界上触发 Wathe 的对局事件：此时不能有其他测试正在进行。
    private static final String ROUND_BATCH = "team_fight_round";

    private static final Identifier KNIFE = GameConstants.DeathReasons.KNIFE;
    private static final Identifier NO_SUCH_GUN = Identifier.of("sparkdlc_gametest", "no_such_gun");
    private static final double EPSILON = 1.0E-9;

    // ---- pure rules / 纯规则 ----

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void teamNumbersFollowTheMapAndThePlayers(TestContext test) {
        require(TeamFightRules.teamCount(0, 0, 8) == 2, "an unset map plays two teams");
        require(TeamFightRules.teamCount(1, 5, 8) == 2, "a limit below two counts as two");
        require(TeamFightRules.teamCount(4, 0, 8) == 4, "without team spawn points the configured limit stands");
        require(TeamFightRules.teamCount(4, 1, 8) == 4, "a single spawn point limits nothing");
        require(TeamFightRules.teamCount(4, 3, 8) == 3, "never more teams than team spawn points");
        require(TeamFightRules.teamCount(4, 4, 3) == 3, "never more teams than players");
        require(TeamFightRules.teamCount(4, 4, 1) == 2, "at least two teams, even for one player");

        int[] sizes = new int[3];
        for (int index = 0; index < 7; index++) {
            int team = TeamFightRules.teamOf(index, 3);
            require(team == index % 3 + 1, "player " + index + " of three teams is dealt team " + team);
            sizes[team - 1]++;
        }
        require(Arrays.equals(sizes, new int[]{3, 2, 2}), "seven players in three teams: " + Arrays.toString(sizes));
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void reservesAndPartMaximaAreTheOwnersNumbers(TestContext test) {
        require(TeamFightRules.reserveFor("rifle", 30) == 180, "a rifle carries 180 rounds in reserve");
        require(TeamFightRules.reserveFor("sniper", 5) == 20, "a sniper rifle carries 20");
        require(TeamFightRules.reserveFor("mg", 100) == 350, "a machine gun carries 350");
        require(TeamFightRules.reserveFor("smg", 30) == 180 && TeamFightRules.reserveFor("pistol", 17) == 60
                && TeamFightRules.reserveFor("dmr", 20) == 60 && TeamFightRules.reserveFor("shotgun", 8) == 32,
                "the other TACZ types keep their reserve");
        require(TeamFightRules.reserveFor("pack_type", 40) == 160, "an unknown type gets four magazines");
        require(TeamFightRules.reserveFor("pack_type", 10) == 60 && TeamFightRules.reserveFor("pack_type", -3) == 60,
                "an unknown type gets at least 60");

        Map<BodyPart, Integer> expected = new LinkedHashMap<>();
        expected.put(BodyPart.HEAD, 45);
        expected.put(BodyPart.CHEST, 180);
        expected.put(BodyPart.ABDOMEN, 140);
        expected.put(BodyPart.LEFT_ARM, 110);
        expected.put(BodyPart.RIGHT_ARM, 110);
        expected.put(BodyPart.LEFT_LEG, 120);
        expected.put(BodyPart.RIGHT_LEG, 120);
        expected.put(BodyPart.LEFT_FOOT, 40);
        expected.put(BodyPart.RIGHT_FOOT, 40);
        int[] max = TeamFightRules.defaultPartMax();
        require(max.length == BodyPart.values().length && expected.size() == max.length, "one maximum per body part");
        expected.forEach((part, value) -> require(max[part.ordinal()] == value,
                "the Operator's " + part.id() + " is " + max[part.ordinal()] + " instead of " + value));
        // A fresh array each time: a caller that changes its copy changes nobody else's.
        // 每次返回新数组：调用方修改自己的副本不会影响其他人。
        max[BodyPart.HEAD.ordinal()] = 1;
        require(TeamFightRules.defaultPartMax()[BodyPart.HEAD.ordinal()] == 45, "the defaults are not shared");
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theWinnerIsTheLastTeamOrTheStrongerOneWhenTimeIsUp(TestContext test) {
        int[] noKills = {0, 0};
        require(TeamFightRules.winner(new int[]{2, 2}, noKills, false) == 0, "two living teams with time left: undecided");
        require(TeamFightRules.winner(new int[]{2, 0}, noKills, false) == 1, "the last team standing wins");
        require(TeamFightRules.winner(new int[]{0, 3}, new int[]{9, 0}, false) == 2,
                "the last team standing wins whatever the kills");
        require(TeamFightRules.winner(new int[]{0, 1}, noKills, true) == 2, "the last team standing wins at time up too");
        require(TeamFightRules.winner(new int[]{0, 0, 0}, new int[]{1, 2, 3}, false) == -1, "nobody alive is a draw");
        require(TeamFightRules.winner(new int[]{0, 0, 0}, new int[]{1, 2, 3}, true) == -1,
                "nobody alive is a draw at time up too");

        require(TeamFightRules.winner(new int[]{2, 1}, new int[]{0, 5}, true) == 1, "time up: the most alive win");
        require(TeamFightRules.winner(new int[]{1, 2, 2}, new int[]{5, 1, 3}, true) == 3,
                "time up, equal alive: the most kills win");
        require(TeamFightRules.winner(new int[]{2, 2}, new int[]{0, 4}, true) == 2, "time up, equal alive: kills decide");
        require(TeamFightRules.winner(new int[]{2, 2}, new int[]{1, 1}, true) == -1, "time up, all equal: a draw");
        require(TeamFightRules.winner(new int[]{3, 3, 1}, new int[]{0, 0, 9}, true) == -1,
                "time up: a weaker third team does not break the tie of the first two");
        require(TeamFightRules.winner(new int[]{2, 2, 3}, new int[]{4, 4, 0}, true) == 3,
                "time up: a later team with more alive ends an earlier tie");
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theZoneClosesToItsFinalSquare(TestContext test) {
        require(TeamFightRules.zoneShrinkTicks(6000) == 6000 - TeamFightRules.ZONE_HOLD_TICKS,
                "the zone closes until the hold time before the end");
        require(TeamFightRules.zoneShrinkTicks(TeamFightRules.ZONE_HOLD_TICKS + 100) == TeamFightRules.ZONE_MIN_SHRINK_TICKS
                && TeamFightRules.zoneShrinkTicks(0) == TeamFightRules.ZONE_MIN_SHRINK_TICKS,
                "the zone never closes faster than its minimum");

        double start = 100.0;
        int shrink = 1000;
        require(same(TeamFightRules.zoneSize(start, 0, shrink), start) && same(TeamFightRules.zoneSize(start, -5, shrink), start),
                "the zone starts at its start size");
        require(same(TeamFightRules.zoneSize(start, shrink, shrink), TeamFightRules.ZONE_FINAL_SIZE)
                && same(TeamFightRules.zoneSize(start, 5 * shrink, shrink), TeamFightRules.ZONE_FINAL_SIZE),
                "the zone ends at its final size and holds it");
        require(same(TeamFightRules.zoneSize(start, shrink / 2, shrink), (start + TeamFightRules.ZONE_FINAL_SIZE) / 2.0),
                "halfway the zone is halfway");
        double previous = start;
        for (int elapsed = 0; elapsed <= shrink; elapsed += 50) {
            double size = TeamFightRules.zoneSize(start, elapsed, shrink);
            require(size <= previous + EPSILON, "the zone grew at " + elapsed);
            previous = size;
        }
        // A play area smaller than the final square never grows to it. / 小于最终方形的游玩区域不会被放大到最终大小。
        require(same(TeamFightRules.zoneSize(10.0, 0, shrink), 10.0) && same(TeamFightRules.zoneSize(10.0, 500, shrink), 10.0)
                && same(TeamFightRules.zoneSize(10.0, shrink, shrink), 10.0), "a small zone keeps its size");
        test.complete();
    }

    // ---- loadouts and armor sets / 配装与护甲套 ----

    /**
     * Armor sets are uploaded from the administrator's own inventory (owner 2026-12-05): the editor names slots, the
     * server copies the stacks it finds there, one item each, components included. Any item may stand in any place
     * ("anything can be chosen"): only a slot that holds nothing leaves its place empty.
     * 护甲套从管理员自己的背包上传（所有者 2026-12-05）：编辑界面只指明栏位，服务端复制该栏位里的物品堆（各取一件，连同组件）。
     * 任何物品都可以放在任何位置（“不管什么都能选”）：只有空栏位才会让所在位置留空。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void armorSetsAreUploadedFromTheAdministratorsInventory(TestContext test) {
        Identifier chestplate = id(Items.DIAMOND_CHESTPLATE);
        Identifier boots = id(Items.LEATHER_BOOTS);
        Item headset = headsetItem();

        // The record itself: a trimmed name of at most 24 characters, always one single-item entry per place, and
        // equality by content. / 记录本身：名称去除首尾空白且至多 24 个字符，每个位置恒有一个数量为一的条目，并按内容判等。
        ArmorSet raw = new ArmorSet("  " + "x".repeat(40) + "  ", List.of(new ItemStack(Items.IRON_HELMET, 5)));
        require(raw.name().length() == Loadout.MAX_NAME_LENGTH && raw.pieces().size() == ArmorPiece.values().length
                        && raw.piece(ArmorPiece.HEAD).isOf(Items.IRON_HELMET) && raw.piece(ArmorPiece.HEAD).getCount() == 1
                        && raw.piece(ArmorPiece.HEADSET).isEmpty(),
                "an armor set normalises its name and its places: " + raw);
        require(ArmorSet.named("Same").with(ArmorPiece.HEAD, new ItemStack(Items.IRON_HELMET))
                        .equals(ArmorSet.named("Same").with(ArmorPiece.HEAD, id(Items.IRON_HELMET)))
                        && !ArmorSet.named("Same").equals(ArmorSet.named("Other")),
                "two sets with the same name and equal stacks are equal");
        ArmorSetEdit partial = new ArmorSetEdit("  Edit ", "", List.of(3));
        require(partial.name().equals("Edit") && partial.slots().equals(List.of(3, ArmorSetEdit.KEEP, ArmorSetEdit.KEEP,
                        ArmorSetEdit.KEEP, ArmorSetEdit.KEEP)) && partial.slot(ArmorPiece.HEAD) == 3
                        && partial.with(ArmorPiece.FEET, ArmorSetEdit.EMPTY).slot(ArmorPiece.FEET) == ArmorSetEdit.EMPTY,
                "an edit has one slot per place and keeps what it does not name: " + partial);

        // What the administrator holds: a worn, named helmet, a chestplate, five named sticks (no armor at all), and a
        // headset in the headset slot.
        // 管理员持有的物品：一顶有磨损、带自定义名称的头盔，一件胸甲，五根带自定义名称的木棍（根本不是护甲），以及耳机槽中的耳机。
        ItemStack helmet = new ItemStack(Items.IRON_HELMET);
        helmet.set(DataComponentTypes.CUSTOM_NAME, Text.literal("Alpha helmet"));
        helmet.setDamage(7);
        ItemStack sticks = new ItemStack(Items.STICK, 5);
        sticks.set(DataComponentTypes.CUSTOM_NAME, Text.literal("Baton"));
        Map<Integer, ItemStack> held = new LinkedHashMap<>();
        held.put(0, helmet);
        held.put(1, new ItemStack(Items.IRON_CHESTPLATE));
        held.put(2, sticks);
        held.put(ArmorSetEdit.WORN_HEADSET, new ItemStack(headset));
        List<ArmorSet> stored = List.of(ArmorSet.named("Old").with(ArmorPiece.CHEST, chestplate)
                .with(ArmorPiece.FEET, boots));

        ArmorSetEdit alpha = new ArmorSetEdit("Alpha", "", List.of(0, 1, ArmorSetEdit.EMPTY, ArmorSetEdit.KEEP,
                ArmorSetEdit.WORN_HEADSET));
        ArmorSetEdit nameless = new ArmorSetEdit("   ", "", List.of(0));
        ArmorSetEdit duplicate = new ArmorSetEdit("ALPHA", "Old", List.of());
        // Renamed from the stored set: its chestplate stays; a chestplate on the head, the sticks on the legs and the
        // helmet as a headset are kept where they were dropped; the feet are taken from a slot that holds nothing.
        // 由已保存的护甲套改名而来：胸甲保留；头部放的胸甲、腿部放的木棍、耳机位放的头盔都留在放下的位置；脚部取自一个空栏位。
        ArmorSetEdit renamed = new ArmorSetEdit("Bravo", "Old", List.of(1, ArmorSetEdit.KEEP, 2, 999, 0));
        ArmorSetEdit orphan = new ArmorSetEdit("  Charlie ", "No such set", List.of());
        // The same stack named for every place, the worn headset on the head.
        // 每个位置都指向同一个物品堆；头部则取佩戴中的耳机。
        ArmorSetEdit anything = new ArmorSetEdit("Delta", "", List.of(ArmorSetEdit.WORN_HEADSET, 2, 2, 2, 2));
        ItemStack uploadedHelmet = helmet.copy();
        ItemStack oneStick = sticks.copyWithCount(1);
        List<ArmorSet> kept = TeamFightLoadouts.editSets(stored,
                List.of(alpha, nameless, duplicate, renamed, orphan, anything),
                slot -> held.getOrDefault(slot, ItemStack.EMPTY));
        require(kept.size() == 4, "a nameless set and a second set of a name are dropped: " + kept);
        ArmorSet first = kept.get(0);
        require(first.name().equals("Alpha") && ItemStack.areEqual(first.piece(ArmorPiece.HEAD), helmet)
                        && first.piece(ArmorPiece.HEAD).getDamage() == 7
                        && first.piece(ArmorPiece.CHEST).isOf(Items.IRON_CHESTPLATE)
                        && first.piece(ArmorPiece.LEGS).isEmpty() && first.piece(ArmorPiece.FEET).isEmpty()
                        && first.piece(ArmorPiece.HEADSET).isOf(headset),
                "the pieces are the stacks of the named slots, components included: " + first);
        helmet.setDamage(20);
        require(kept.get(0).piece(ArmorPiece.HEAD).getDamage() == 7 && held.get(0).getCount() == 1,
                "the set holds a copy and the administrator keeps the item");
        ArmorSet second = kept.get(1);
        require(second.name().equals("Bravo")
                        && ItemStack.areEqual(second.piece(ArmorPiece.HEAD), new ItemStack(Items.IRON_CHESTPLATE))
                        && ItemStack.areEqual(second.piece(ArmorPiece.CHEST), new ItemStack(Items.DIAMOND_CHESTPLATE)),
                "a kept piece stays, and a chestplate named for the head is kept on the head: " + second);
        require(ItemStack.areEqual(second.piece(ArmorPiece.LEGS), oneStick)
                        && second.piece(ArmorPiece.LEGS).getCount() == 1 && held.get(2).getCount() == 5,
                "an item that is no armor is kept in an armor place, one of it and with its components, and the"
                        + " administrator keeps the stack: " + second);
        require(ItemStack.areEqual(second.piece(ArmorPiece.HEADSET), uploadedHelmet)
                        && second.piece(ArmorPiece.HEADSET).getDamage() == 7,
                "an item that is no headset is kept in the headset place, components included: " + second);
        require(second.piece(ArmorPiece.FEET).isEmpty(),
                "a slot that holds nothing leaves its place empty, whatever the stored set had there: " + second);
        require(kept.get(2).name().equals("Charlie") && kept.get(2).isEmpty(),
                "keeping from a set that is not stored keeps nothing, and a set without pieces is still a set");
        ArmorSet fourth = kept.get(3);
        require(fourth.name().equals("Delta") && fourth.piece(ArmorPiece.HEAD).isOf(headset),
                "a headset may stand on the head: " + fourth);
        for (ArmorPiece piece : List.of(ArmorPiece.CHEST, ArmorPiece.LEGS, ArmorPiece.FEET, ArmorPiece.HEADSET)) {
            require(ItemStack.areEqual(fourth.piece(piece), oneStick),
                    "any item may stand in the " + piece.id() + " place: " + fourth);
        }
        // Air is the one thing no place takes: a function that answers nothing at all changes no set.
        // 唯独空气放不进任何位置：什么都不给出的函数不会改变任何护甲套。
        require(TeamFightLoadouts.editSets(stored, List.of(anything), slot -> null)
                        .equals(List.of(ArmorSet.named("Delta")))
                        && TeamFightLoadouts.editSets(stored, List.of(anything), slot -> ItemStack.EMPTY)
                        .equals(List.of(ArmorSet.named("Delta"))),
                "an empty or missing stack fills no place");

        List<ArmorSetEdit> many = new ArrayList<>();
        List<ArmorSet> expected = new ArrayList<>();
        for (int index = 0; index < ArmorSet.MAX_SETS + 4; index++) {
            many.add(new ArmorSetEdit("Set " + index, "", List.of()));
            expected.add(ArmorSet.named("Set " + index));
        }
        require(TeamFightLoadouts.editSets(stored, many, slot -> ItemStack.EMPTY)
                .equals(expected.subList(0, ArmorSet.MAX_SETS)), "at most " + ArmorSet.MAX_SETS + " sets, the first ones");
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aLoadoutKeepsOnlyCatalogGunsAndExistingArmorSets(TestContext test) {
        List<ArmorSet> sets = List.of(ArmorSet.named("Alpha"), ArmorSet.named("Bravo"));
        Optional<GunChoice> none = Optional.empty();

        // The record itself: only known gear bits, one melee weapon (the first of several), a name of at most 24
        // characters. / 记录本身：只保留已知的道具位，只保留一件近战武器（有多件时取第一件），名称至多 24 个字符。
        Loadout raw = new Loadout(none, none, -1, "x".repeat(40));
        int oneMelee = (GearItem.ALL_MASK & ~GearItem.MELEE_MASK) | GearItem.KNIFE.bit();
        require(raw.gear() == oneMelee && raw.melee() == GearItem.KNIFE
                        && raw.armorSet().length() == Loadout.MAX_NAME_LENGTH,
                "a loadout masks its gear, keeps one melee weapon and cuts its armor set name: " + raw);
        require(new Loadout(none, none, GearItem.BAT.bit() | GearItem.TACTICAL_TOMAHAWK.bit(), "").melee()
                        == GearItem.BAT && new Loadout(none, none, GearItem.CROWBAR.bit(), "").melee() == null,
                "of two melee weapons the first is kept, and none is allowed");
        Loadout bat = Loadout.EMPTY.withGear(GearItem.BAT, true);
        require(bat.melee() == GearItem.BAT && !bat.has(GearItem.KNIFE)
                        && bat.withGear(GearItem.TACTICAL_TOMAHAWK, true).gear() == GearItem.TACTICAL_TOMAHAWK.bit()
                        && bat.withGear(GearItem.BAT, false).melee() == null
                        && bat.withGear(GearItem.CROWBAR, true).melee() == GearItem.BAT,
                "choosing a melee weapon replaces the one carried, a tool does not: " + bat);
        require(Loadout.EMPTY.gear() == GearItem.KNIFE.bit() && Loadout.EMPTY.has(GearItem.KNIFE)
                && !Loadout.EMPTY.has(GearItem.BAT), "the empty loadout carries a knife and nothing else");

        // No gun pack: every gun goes, gear stays, an armor set that does not exist is no armor set.
        // 没有枪包：所有枪都被去掉，道具保留，不存在的护甲套视为不选。
        int gear = GearItem.KNIFE.bit() | GearItem.M67.bit();
        Loadout wish = new Loadout(Optional.of(GunChoice.bare(NO_SUCH_GUN).with(GunSlot.SCOPE, NO_SUCH_GUN)),
                Optional.of(GunChoice.bare(NO_SUCH_GUN)), gear, "Charlie");
        require(TeamFightLoadouts.sanitize(wish, GunCatalog.EMPTY, sets).equals(new Loadout(none, none, gear, "")),
                "without a catalog the guns and an unknown armor set are dropped");
        require(TeamFightLoadouts.sanitize(wish.withArmorSet("Bravo"), GunCatalog.EMPTY, sets)
                .equals(new Loadout(none, none, gear, "Bravo")), "an existing armor set is kept");
        require(TeamFightLoadouts.sanitize(wish.withArmorSet("bravo"), GunCatalog.EMPTY, sets).armorSet().isEmpty(),
                "an armor set is chosen by its exact name");
        require(TeamFightLoadouts.orDefault(null, GunCatalog.EMPTY, sets).equals(new Loadout(none, none,
                GearItem.KNIFE.bit(), "Alpha")), "the default is the first armor set and a knife");
        require(TeamFightLoadouts.orDefault(null, GunCatalog.EMPTY, List.of()).equals(Loadout.EMPTY),
                "the default without armor sets is the knife alone");
        require(TeamFightLoadouts.orDefault(wish, GunCatalog.EMPTY, sets).equals(new Loadout(none, none, gear, "")),
                "a saved loadout is sanitized, not replaced by the default");

        // A hand-made catalog: an SMG taking a scope and a muzzle, a rifle taking the scope, a pistol taking nothing.
        // 手工目录：一把可装瞄具与枪口的冲锋枪、一把可装瞄具的步枪、一把什么都不能装的手枪。
        Identifier scope = gameTestId("scope");
        Identifier otherScope = gameTestId("other_scope");
        Identifier muzzle = gameTestId("muzzle");
        Identifier smg = gameTestId("smg");
        Identifier rifle = gameTestId("rifle");
        Identifier pistol = gameTestId("pistol");
        List<GunCatalog.AttachmentEntry> attachments = List.of(
                new GunCatalog.AttachmentEntry(scope, GunSlot.SCOPE),
                new GunCatalog.AttachmentEntry(muzzle, GunSlot.MUZZLE),
                new GunCatalog.AttachmentEntry(otherScope, GunSlot.SCOPE));
        GunCatalog catalog = new GunCatalog(attachments, List.of(
                new GunCatalog.GunEntry(smg, "smg", 30, 180, List.of(0, 1)),
                new GunCatalog.GunEntry(rifle, "rifle", 30, 180, List.of(0)),
                new GunCatalog.GunEntry(pistol, GunCatalog.PISTOL_TYPE, 17, 60, List.of())));

        GunChoice dressed = GunChoice.bare(smg).with(GunSlot.SCOPE, scope).with(GunSlot.MUZZLE, muzzle)
                .with(GunSlot.GRIP, scope).with(GunSlot.STOCK, NO_SUCH_GUN);
        Loadout granted = TeamFightLoadouts.sanitize(new Loadout(Optional.of(dressed),
                Optional.of(GunChoice.bare(pistol).with(GunSlot.SCOPE, scope)), gear, "Alpha"), catalog, sets);
        require(granted.equals(new Loadout(
                        Optional.of(GunChoice.bare(smg).with(GunSlot.SCOPE, scope).with(GunSlot.MUZZLE, muzzle)),
                        Optional.of(GunChoice.bare(pistol)), gear, "Alpha")),
                "a gun keeps only the attachments the catalog lists for it in that slot: " + granted);
        require(TeamFightLoadouts.sanitize(new Loadout(Optional.of(GunChoice.bare(smg).with(GunSlot.SCOPE, otherScope)),
                        none, gear, ""), catalog, sets).primary().equals(Optional.of(GunChoice.bare(smg))),
                "an attachment of the right slot that this gun does not take is dropped");
        Loadout swapped = TeamFightLoadouts.sanitize(new Loadout(Optional.of(GunChoice.bare(pistol)),
                Optional.of(GunChoice.bare(rifle)), gear, ""), catalog, sets);
        require(swapped.primary().isEmpty() && swapped.secondary().isEmpty(),
                "a pistol is no primary and a rifle no secondary: " + swapped);
        require(TeamFightLoadouts.sanitize(new Loadout(Optional.of(GunChoice.bare(NO_SUCH_GUN)), none, gear, ""),
                catalog, sets).primary().isEmpty(), "a gun outside the catalog is dropped");

        Loadout fallback = TeamFightLoadouts.orDefault(null, catalog, List.of());
        require(fallback.primary().equals(Optional.of(GunChoice.bare(rifle)))
                        && fallback.secondary().equals(Optional.of(GunChoice.bare(pistol))),
                "without an M4A1 and a Glock 17 the default is the first rifle and the first pistol: " + fallback);
        Identifier m4a1 = Identifier.of("tacz", "m4a1");
        Identifier glock = Identifier.of("tacz", "glock_17");
        List<GunCatalog.GunEntry> withPreferred = new ArrayList<>(catalog.guns());
        withPreferred.add(new GunCatalog.GunEntry(m4a1, "rifle", 30, 180, List.of()));
        withPreferred.add(new GunCatalog.GunEntry(glock, GunCatalog.PISTOL_TYPE, 17, 60, List.of()));
        Loadout preferred = TeamFightLoadouts.orDefault(null, new GunCatalog(attachments, withPreferred), sets);
        require(preferred.equals(new Loadout(Optional.of(GunChoice.bare(m4a1)), Optional.of(GunChoice.bare(glock)),
                GearItem.KNIFE.bit(), "Alpha")), "the default prefers the M4A1 and the Glock 17: " + preferred);
        test.complete();
    }

    /**
     * The static rope and the M67 are the gear items a loadout carries several of (owner 2026-12-05: up to four, and
     * four once chosen): the count follows the gear bit, is bounded by the record whatever arrives, survives a save,
     * and is what the kit hands out, as one stack each.
     * 静力绳与 M67 是配装中可以携带多个的道具（所有者 2026-12-05：至多四个，选中即为四个）：数量跟随道具位，无论收到什么都由记录自身
     * 限制，能经受存档，并且就是发放装备时给出的数量（各放在一个物品堆里）。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void consumablesAreCountedOnlyWithTheirGearBit(TestContext test) {
        Optional<GunChoice> none = Optional.empty();
        int rope = GearItem.STATIC_ROPE.bit();
        int grenade = GearItem.M67.bit();
        int max = TeamFightRules.MAX_STATIC_ROPES;
        require(max == 4 && GearItem.STATIC_ROPE.maxCount() == max, "a loadout carries up to four static ropes");
        require(TeamFightRules.MAX_M67 == 4 && GearItem.M67.maxCount() == 4, "a loadout carries up to four M67");
        for (GearItem item : GearItem.values()) {
            boolean counted = item == GearItem.STATIC_ROPE || item == GearItem.M67;
            require(item.counted() == counted && (counted || item.maxCount() == 1),
                    "a loadout carries one " + item.id() + " unless it is a consumable");
        }

        require(new Loadout(none, none, GearItem.KNIFE.bit(), 3, 3, "").staticRopes() == 0
                        && new Loadout(none, none, GearItem.KNIFE.bit(), 3, 3, "").grenades() == 0,
                "without the item's bit there is nothing to count");
        require(new Loadout(none, none, rope | grenade, 0, -7, "").staticRopes() == 1
                && new Loadout(none, none, rope | grenade, 0, -7, "").grenades() == 1, "with the bit there is at least one");
        require(new Loadout(none, none, rope | grenade, max + 5, 99, "").staticRopes() == max
                && new Loadout(none, none, rope | grenade, max + 5, 99, "").grenades() == 4, "never more than the maximum");
        require(new Loadout(none, none, rope | grenade, "").staticRopes() == max
                        && new Loadout(none, none, rope | grenade, "").grenades() == 4,
                "the short form carries the full number of every consumable");

        Loadout three = Loadout.EMPTY.withCount(GearItem.STATIC_ROPE, 3);
        require(three.has(GearItem.STATIC_ROPE) && three.staticRopes() == 3 && three.count(GearItem.STATIC_ROPE) == 3
                && three.count(GearItem.KNIFE) == 1 && three.count(GearItem.BAT) == 0, "three ropes and a knife: " + three);
        require(three.withGear(GearItem.STATIC_ROPE, true).count(GearItem.STATIC_ROPE) == 3,
                "ticking a carried item again keeps its count");
        require(Loadout.EMPTY.withGear(GearItem.STATIC_ROPE, true).count(GearItem.STATIC_ROPE) == max
                        && Loadout.EMPTY.withGear(GearItem.M67, true).count(GearItem.M67) == 4,
                "a newly chosen consumable starts at four");
        require(three.withCount(GearItem.STATIC_ROPE, 99).count(GearItem.STATIC_ROPE) == max, "a count is bounded");
        require(three.withCount(GearItem.STATIC_ROPE, 0).equals(Loadout.EMPTY)
                && three.withGear(GearItem.STATIC_ROPE, false).equals(Loadout.EMPTY), "no rope left is no rope bit");
        require(Loadout.EMPTY.withCount(GearItem.KNIFE, 5).equals(Loadout.EMPTY)
                && !Loadout.EMPTY.withCount(GearItem.KNIFE, 0).has(GearItem.KNIFE), "any other item is carried once or not");
        Loadout both = three.withCount(GearItem.M67, 2);
        require(both.grenades() == 2 && both.count(GearItem.M67) == 2 && both.staticRopes() == 3,
                "the two counts are kept apart: " + both);

        require(TeamFightLoadouts.sanitize(both, GunCatalog.EMPTY, List.of()).equals(both),
                "the counts are granted as the record bounds them");
        require(both.equals(Loadout.fromNbt(both.toNbt())), "the counts survive a save and load");
        NbtCompound old = both.toNbt();
        old.remove("Grenades");
        require(Loadout.fromNbt(old).grenades() == 4 && Loadout.fromNbt(old).staticRopes() == 3,
                "a loadout saved before grenades were counted carries the full number");

        ServerPlayerEntity player = new Actor(test.getWorld(), "tf-ropes", 0);
        TeamFightKit.give(player, both.withCount(GearItem.M67, 4), List.of());
        require(stacks(player, GearItem.STATIC_ROPE.item()) == 1 && count(player, GearItem.STATIC_ROPE.item()) == 3
                        && count(player, WatheItems.KNIFE) == 1, "the kit hands out the ropes as one stack of three");
        require(stacks(player, GearItem.M67.item()) == 1 && count(player, GearItem.M67.item()) == 4,
                "the kit hands out the grenades as one stack of four");
        // An M67 normally is a stack of one; the stack of four must be one the game saves and sends.
        // M67 平时的堆叠上限为一；这一堆四个必须是游戏能够存档与发送的物品堆。
        RegistryWrapper.WrapperLookup lookup = test.getWorld().getRegistryManager();
        for (int slot = 0; slot < player.getInventory().size(); slot++) {
            ItemStack stack = player.getInventory().getStack(slot);
            if (stack.isOf(GearItem.M67.item())) {
                require(stack.getMaxCount() == 4 && ItemStack.fromNbt(lookup, stack.encode(lookup))
                                .filter(read -> read.getCount() == 4).isPresent(),
                        "the stack of four grenades survives a save and load: " + stack);
            }
        }
        TeamFightKit.strip(player);
        require(count(player, GearItem.STATIC_ROPE.item()) == 0 && count(player, GearItem.M67.item()) == 0
                        && count(player, WatheItems.KNIFE) == 0, "the kit is taken back whole");
        test.complete();
    }

    /**
     * Storing through the service outside a round: armor sets only from somebody who holds the administrator
     * permission (the packet proves nothing), and a loadout sanitized and kept with the player without a hand-out.
     * 在对局之外经由服务保存：护甲套只接受持有管理员权限者发来的（数据包本身证明不了什么）；配装经校正后随玩家保存，不发放任何物品。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void armorSetsNeedThePermissionAndALoadoutSavedInTheLobbyIsOnlyStored(TestContext test) {
        ServerWorld world = test.getWorld();
        RegistryWrapper.WrapperLookup lookup = world.getRegistryManager();
        TeamFightSettingsComponent settings = TeamFightSettingsComponent.get(world.getServer());
        NbtCompound settingsBefore = new NbtCompound();
        settings.writeToNbt(settingsBefore, lookup);
        try {
            settings.readFromNbt(new NbtCompound(), lookup);
            require(!TeamFightRoundComponent.KEY.get(world).active(), "no team fight round is running");
            ServerPlayerEntity player = new Actor(world, "tf-plain", 0);
            ServerPlayerEntity admin = new Actor(world, "tf-admin", 4);

            // Both hold a helmet in their first slot; the edit takes it for the head and for the chest as well, which
            // is kept (any item may stand in any place), and the feet from a slot that holds nothing.
            // 两人的第一个栏位都有一顶头盔；编辑把它用于头部，也用于胸部并被保留（任何物品都可以放在任何位置）；脚部则取自一个空栏位。
            Identifier helmet = id(Items.IRON_HELMET);
            player.getInventory().setStack(0, new ItemStack(Items.IRON_HELMET));
            admin.getInventory().setStack(0, new ItemStack(Items.IRON_HELMET));
            List<ArmorSetEdit> sent = List.of(
                    new ArmorSetEdit("Alpha", "", List.of(0, 0, ArmorSetEdit.EMPTY, 5, ArmorSetEdit.EMPTY)),
                    new ArmorSetEdit("alpha", "", List.of()),
                    new ArmorSetEdit("Bravo", "", List.of()));
            TeamFightService.saveArmorSets(player, sent);
            require(settings.armorSets().isEmpty(), "a player without the permission stores no armor set");
            TeamFightService.saveArmorSets(admin, sent);
            require(settings.armorSets().equals(List.of(ArmorSet.named("Alpha").with(ArmorPiece.HEAD, helmet)
                            .with(ArmorPiece.CHEST, helmet), ArmorSet.named("Bravo"))),
                    "an administrator stores what their inventory holds, in the places they chose: "
                            + settings.armorSets());
            require(count(admin, Items.IRON_HELMET) == 1, "uploading a piece does not take it from the administrator");
            admin.getInventory().clear();
            TeamFightService.saveArmorSets(admin, List.of(ArmorSetEdit.keep("Alpha").withName("Alfa"),
                    ArmorSetEdit.keep("Bravo")));
            require(settings.armorSets().equals(List.of(ArmorSet.named("Alfa").with(ArmorPiece.HEAD, helmet)
                            .with(ArmorPiece.CHEST, helmet), ArmorSet.named("Bravo"))),
                    "a stored piece is kept without the item, also under a new name: " + settings.armorSets());
            TeamFightService.saveArmorSets(admin, List.of(ArmorSetEdit.keep("Alfa").withName("Alpha"),
                    ArmorSetEdit.keep("Bravo")));
            player.getInventory().clear();

            TeamFightLoadoutComponent saved = TeamFightLoadoutComponent.KEY.get(player);
            Loadout fallback = TeamFightService.loadoutOf(player);
            require(saved.loadout() == null && fallback.gear() == GearItem.KNIFE.bit()
                    && fallback.armorSet().equals("Alpha"), "nothing saved: the mode's default, " + fallback);
            Optional<GunChoice> noSuchGun = Optional.of(GunChoice.bare(NO_SUCH_GUN));
            TeamFightService.saveLoadout(player, new Loadout(noSuchGun, noSuchGun, -1, "Charlie"));
            Loadout expected = new Loadout(Optional.empty(), Optional.empty(), GearItem.ALL_MASK, "");
            require(expected.equals(saved.loadout()) && expected.equals(TeamFightService.loadoutOf(player)),
                    "what is saved is what is allowed: " + saved.loadout());
            for (GearItem item : GearItem.values()) {
                require(count(player, item.item()) == 0, "a loadout saved outside a round hands out no " + item.id());
            }
        } finally {
            settings.readFromNbt(settingsBefore, lookup);
        }
        test.complete();
    }

    // ---- saved and sent forms / 存档与线路形式 ----

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void mapSettingsAndLoadoutSurviveASaveAndLoad(TestContext test) {
        ServerWorld world = test.getWorld();
        MinecraftServer server = world.getServer();
        RegistryWrapper.WrapperLookup lookup = world.getRegistryManager();

        // Detached instances: the world's own components are not touched. / 使用独立实例：不触碰世界自身的组件。
        TeamFightMapComponent map = new TeamFightMapComponent(world);
        TeamFightMapComponent.SpawnPoint first = new TeamFightMapComponent.SpawnPoint(1.5, 64.0, -2.5, 90.0F, 10.0F);
        TeamFightMapComponent.SpawnPoint second = new TeamFightMapComponent.SpawnPoint(-7.25, 70.0, 3.0, -45.0F, 0.0F);
        TeamFightMapComponent.SpawnPoint third = new TeamFightMapComponent.SpawnPoint(0.0, 65.0, 0.0, 0.0F, 0.0F);
        require(map.addSpawnPoint(first) == 1 && map.addSpawnPoint(second) == 2 && map.addSpawnPoint(third) == 3,
                "the n-th spawn point is team n's");
        map.setTeams(3);
        map.setZoneCenter(new TeamFightMapComponent.ZoneCenter(8.5, -3.25));
        TeamFightMapComponent loadedMap = reload(map, new TeamFightMapComponent(world), lookup);
        require(loadedMap.spawnPoints().equals(List.of(first, second, third)) && loadedMap.teams() == 3
                        && new TeamFightMapComponent.ZoneCenter(8.5, -3.25).equals(loadedMap.zoneCenter()),
                "spawn points, team limit and zone centre survive a save and load: " + loadedMap.spawnPoints());

        require(!map.removeSpawnPoint(0) && !map.removeSpawnPoint(4), "only an existing team's spawn point is removed");
        require(map.removeSpawnPoint(1) && map.spawnPoints().equals(List.of(second, third)) && map.teams() == 2,
                "removing a spawn point moves the later ones up and shrinks the team limit");
        map.setZoneCenter(null);
        map.setTeams(-3);
        TeamFightMapComponent withoutZone = reload(map, new TeamFightMapComponent(world), lookup);
        require(withoutZone.zoneCenter() == null && withoutZone.teams() == 0 && withoutZone.spawnPoints().size() == 2,
                "no zone centre stays none, and a team limit is never negative");
        map.clearSpawnPoints();
        for (int team = 1; team <= TeamFightMapComponent.MAX_SPAWN_POINTS; team++) {
            require(map.addSpawnPoint(third) == team, "spawn point " + team + " is accepted");
        }
        require(map.addSpawnPoint(third) == 0 && map.spawnPoints().size() == TeamFightMapComponent.MAX_SPAWN_POINTS,
                "a full map takes no further spawn point");

        TeamFightSettingsComponent settings = new TeamFightSettingsComponent(server.getScoreboard());
        require(Arrays.equals(settings.partMax(), TeamFightRules.defaultPartMax()) && settings.armorSets().isEmpty()
                && !settings.healthModeForced(), "fresh settings are the mode's defaults");
        settings.setPartMax(BodyPart.CHEST, 150);
        settings.setPartMax(BodyPart.LEFT_FOOT, BodyHealthRules.MAX_BASE + 500);
        // An uploaded piece keeps its components. / 上传的部件保留其组件。
        ItemStack helmet = new ItemStack(Items.IRON_HELMET);
        helmet.set(DataComponentTypes.CUSTOM_NAME, Text.literal("Alpha helmet"));
        helmet.setDamage(7);
        List<ArmorSet> sets = List.of(ArmorSet.named("Alpha").with(ArmorPiece.HEAD, helmet), ArmorSet.named("Bravo"));
        settings.setArmorSets(sets);
        settings.setHealthModeForced(true);
        TeamFightSettingsComponent loadedSettings = reload(settings, new TeamFightSettingsComponent(server.getScoreboard()), lookup);
        int[] expectedMax = TeamFightRules.defaultPartMax();
        expectedMax[BodyPart.CHEST.ordinal()] = 150;
        expectedMax[BodyPart.LEFT_FOOT.ordinal()] = BodyHealthRules.MAX_BASE;
        require(Arrays.equals(loadedSettings.partMax(), expectedMax) && loadedSettings.partMax(BodyPart.CHEST) == 150
                        && loadedSettings.partMax(BodyPart.HEAD) == 45,
                "changed part maxima survive, the others stay the defaults: " + Arrays.toString(loadedSettings.partMax()));
        require(loadedSettings.armorSets().equals(sets) && loadedSettings.healthModeForced()
                        && loadedSettings.armorSets().getFirst().piece(ArmorPiece.HEAD).getDamage() == 7,
                "armor sets, their stacks' components and the forced body-health mark survive: "
                        + loadedSettings.armorSets());
        // A set saved when a piece was a bare item id reads as that item's default stack.
        // 部件还只是物品 id 时保存的护甲套，读作该物品的默认物品堆。
        NbtCompound byId = new NbtCompound();
        byId.putString("Name", "Old");
        byId.putString("Chest", id(Items.IRON_CHESTPLATE).toString());
        byId.putString("Feet", "sparkdlc_gametest:no_such_item");
        require(ArmorSet.fromNbt(byId, lookup).equals(ArmorSet.named("Old")
                .with(ArmorPiece.CHEST, id(Items.IRON_CHESTPLATE))), "an armor set saved by item id is still read");

        // The running round is saved like Wathe's game, so a restart in the middle of one keeps teams, clock, kills
        // and the armor set each Operator was handed. / 进行中的对局与 Wathe 的游戏一样存盘，因此对局中途重启会保留队伍、时钟、
        // 击杀数与每名干员领到的护甲套。
        TeamFightRoundComponent running = new TeamFightRoundComponent(world);
        require(!reload(running, new TeamFightRoundComponent(world), lookup).active(), "no round is saved outside one");
        UUID firstMember = UUID.randomUUID();
        UUID secondMember = UUID.randomUUID();
        running.begin(Map.of(firstMember, 1, secondMember, 2), 2);
        for (int tick = 0; tick < TeamFightRules.TRUCE_TICKS + 5; tick++) {
            running.tick();
        }
        running.addKill(2);
        running.setIssuedArmor(firstMember, "Alpha");
        TeamFightRoundComponent resumed = reload(running, new TeamFightRoundComponent(world), lookup);
        require(resumed.active() && resumed.teamCount() == 2 && resumed.teamOf(firstMember) == 1
                        && resumed.teamOf(secondMember) == 2 && !resumed.truce() && !resumed.decided()
                        && resumed.ticks() == TeamFightRules.TRUCE_TICKS + 5 && resumed.kills(2) == 1
                        && resumed.kills(1) == 0 && "Alpha".equals(resumed.issuedArmor(firstMember))
                        && resumed.issuedArmor(secondMember).isEmpty(),
                "a running round survives a save and load: " + resumed.teams());

        Loadout loadout = new Loadout(
                Optional.of(GunChoice.bare(gameTestId("rifle")).with(GunSlot.SCOPE, gameTestId("scope"))
                        .with(GunSlot.EXTENDED_MAG, gameTestId("mag"))),
                Optional.of(GunChoice.bare(gameTestId("pistol"))),
                GearItem.BAT.bit() | GearItem.STATIC_ROPE.bit() | GearItem.M67.bit(), 3, 2, "Alpha");
        ServerPlayerEntity player = new Actor(world, "tf-saved", 0);
        TeamFightLoadoutComponent component = new TeamFightLoadoutComponent(player);
        require(component.loadout() == null
                        && reload(component, new TeamFightLoadoutComponent(player), lookup).loadout() == null,
                "no loadout until the player saves one, also after a save and load");
        component.setLoadout(loadout);
        require(loadout.equals(reload(component, new TeamFightLoadoutComponent(player), lookup).loadout()),
                "a saved loadout survives a save and load");

        // The wire forms the two screens receive and send. / 两个界面接收与发送的线路形式。
        RegistryByteBuf buffer = new RegistryByteBuf(Unpooled.buffer(), world.getRegistryManager());
        List<ArmorSetEdit> edits = List.of(new ArmorSetEdit("Alpha", "Old", List.of(3, ArmorSetEdit.KEEP,
                ArmorSetEdit.EMPTY, 39, ArmorSetEdit.WORN_HEADSET)), ArmorSetEdit.keep("Bravo"));
        try {
            Loadout.PACKET_CODEC.encode(buffer, loadout);
            ArmorSet.LIST_CODEC.encode(buffer, sets);
            ArmorSetEdit.LIST_CODEC.encode(buffer, edits);
            require(loadout.equals(Loadout.PACKET_CODEC.decode(buffer)), "a loadout survives the wire");
            require(sets.equals(ArmorSet.LIST_CODEC.decode(buffer)), "armor sets survive the wire");
            require(edits.equals(ArmorSetEdit.LIST_CODEC.decode(buffer)) && !buffer.isReadable(),
                    "armor set edits survive the wire");
        } finally {
            buffer.release();
        }
        test.complete();
    }

    // ---- map points and commands / 地图上的点与命令 ----

    /**
     * A point an administrator names is kept where it is during a round: as it is inside the play area, moved by the
     * area's own offset from the reset template or the ready area, and not at all from anywhere else.
     * 管理员指定的点按其在对局中的位置保存：位于游玩区域内的原样保存，位于重置模板或准备区域内的按该区域自身的偏移平移，其余位置一概
     * 不接受。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aMapPointIsKeptInPlayAreaCoordinates(TestContext test) {
        ServerWorld world = test.getWorld();
        try (Areas areas = new Areas(world)) {
            Vec3d inPlay = new Vec3d(150.5, 70.0, 120.25);
            TeamFightMapPoints.Resolved kept = TeamFightMapPoints.resolve(world, inPlay, false);
            require(kept != null && kept.origin() == TeamFightMapPoints.Origin.PLAY_AREA && kept.point().equals(inPlay),
                    "a point inside the play area is kept as it is: " + kept);
            TeamFightMapPoints.Resolved onTop = TeamFightMapPoints.resolve(world, new Vec3d(200.0, 90.0, 100.0), false);
            require(onTop != null && onTop.origin() == TeamFightMapPoints.Origin.PLAY_AREA,
                    "the top and the edges of the play area are inside it");

            TeamFightMapPoints.Resolved pasted = TeamFightMapPoints.resolve(world, new Vec3d(150.5, 20.0, 350.5), false);
            require(pasted != null && pasted.origin() == TeamFightMapPoints.Origin.TEMPLATE
                    && pasted.point().equals(new Vec3d(150.5, 70.0, 150.5)),
                    "a point in the reset template is moved by the paste offset: " + pasted);
            TeamFightMapPoints.Resolved walked = TeamFightMapPoints.resolve(world, new Vec3d(-490.0, 2.0, -490.0), false);
            require(walked != null && walked.origin() == TeamFightMapPoints.Origin.READY_AREA
                    && walked.point().equals(new Vec3d(130.0, 64.0, 130.0)),
                    "a point in the ready area is moved by the play-area offset: " + walked);

            require(TeamFightMapPoints.resolve(world, Vec3d.ZERO, false) == null
                    && TeamFightMapPoints.resolve(world, Vec3d.ZERO, true) == null, "a point in none of the areas is refused");
            Vec3d above = new Vec3d(150.0, 95.0, 150.0);
            TeamFightMapPoints.Resolved flat = TeamFightMapPoints.resolve(world, above, true);
            require(TeamFightMapPoints.resolve(world, above, false) == null && flat != null
                    && flat.origin() == TeamFightMapPoints.Origin.PLAY_AREA && flat.point().equals(above),
                    "a point above the play area is outside it, unless only x and z count: " + flat);
            // A zone centre has no height: only x and z move. / 缩圈圆心没有高度：只平移 x 与 z。
            TeamFightMapPoints.Resolved flatPasted = TeamFightMapPoints.resolve(world, new Vec3d(110.0, 500.0, 350.0), true);
            require(flatPasted != null && flatPasted.origin() == TeamFightMapPoints.Origin.TEMPLATE
                    && flatPasted.point().equals(new Vec3d(110.0, 500.0, 150.0)),
                    "x and z of a template point are moved, its height is left alone: " + flatPasted);

            require(TeamFightMapPoints.inPlayArea(world, 150.5, 70.0, 150.5)
                    && !TeamFightMapPoints.inPlayArea(world, 150.5, 20.0, 350.5)
                    && !TeamFightMapPoints.inPlayArea(world, 150.0, 95.0, 150.0), "inPlayArea asks the play area alone");

            // A template that is pasted somewhere else than the play area gives no play-area point.
            // 粘贴位置不在游玩区域内的模板给不出游玩区域内的点。
            areas.map.setResetPasteOffset(new Vec3i(0, 500, 0));
            require(TeamFightMapPoints.resolve(world, new Vec3d(150.5, 20.0, 350.5), false) == null,
                    "a template point that does not end up inside the play area is refused");
        }
        test.complete();
    }

    /**
     * {@code /sparkdlc teamFight} through the dispatcher, on a map whose three areas are known: the spawn points and
     * the zone centre it stores (as given inside the play area, moved from the template and the ready area, refused
     * elsewhere), the team limit, the Operator's part maxima, and who may run what.
     * 经由命令分发器执行 {@code /sparkdlc teamFight}，所用地图的三个区域已知：它保存的出生点与缩圈圆心（位于游玩区域内的原样保存，
     * 位于模板或准备区域内的经平移保存，其余位置拒绝）、队伍上限、干员的部位上限，以及谁可以执行什么。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theAdministratorCommandsSetUpTheMap(TestContext test) {
        ServerWorld world = test.getWorld();
        MinecraftServer server = world.getServer();
        RegistryWrapper.WrapperLookup lookup = world.getRegistryManager();
        CommandDispatcher<ServerCommandSource> dispatcher = server.getCommandManager().getDispatcher();
        TeamFightMapComponent map = TeamFightMapComponent.KEY.get(world);
        TeamFightSettingsComponent settings = TeamFightSettingsComponent.get(server);
        NbtCompound mapBefore = new NbtCompound();
        NbtCompound settingsBefore = new NbtCompound();
        map.writeToNbt(mapBefore, lookup);
        settings.writeToNbt(settingsBefore, lookup);
        try (Areas areas = new Areas(world)) {
            map.readFromNbt(new NbtCompound(), lookup);
            settings.readFromNbt(new NbtCompound(), lookup);
            // The administrator stands in the play area. / 管理员站在游玩区域内。
            Vec3d standing = new Vec3d(150.5, 70.0, 150.5);
            require(areas.map.getPlayArea().contains(standing), "the administrator stands in the play area");
            // A command source's rotation: x is the pitch, y the yaw. / 命令源的朝向：x 为俯仰，y 为偏航。
            Vec2f facing = new Vec2f(15.0F, 90.0F);
            List<String> answers = new ArrayList<>();
            ServerCommandSource admin = source(world, 4, standing, facing, answers);
            ServerCommandSource plain = source(world, 0, standing, facing, new ArrayList<>());

            require(run(dispatcher, admin, "sparkdlc teamFight spawnPoint 110 61 190.5") == 1,
                    "the first spawn point is team 1's");
            require(map.spawnPoints().equals(List.of(spawnPoint(110.0, 61.0, 190.5, facing))),
                    "typed coordinates inside the play area, the administrator's facing: " + map.spawnPoints());
            require(failure(dispatcher, admin, "sparkdlc teamFight teams 2") != null && map.teams() == 0,
                    "two teams are refused on a map with one team spawn point");

            require(run(dispatcher, admin, "sparkdlc teamFight spawnPoint") == 2, "the second spawn point is team 2's");
            require(map.spawnPoints().get(1).equals(spawnPoint(150.5, 70.0, 150.5, facing)),
                    "without coordinates it is where the administrator stands: " + map.spawnPoints().get(1));
            require(run(dispatcher, admin, "sparkdlc teamFight spawnPoint 120.5") == 3
                            && map.spawnPoints().get(2).equals(spawnPoint(120.5, 70.0, 150.5, facing)),
                    "a coordinate left out is the administrator's own: " + map.spawnPoints());

            require(run(dispatcher, admin, "sparkdlc teamFight teams 3") == 3 && map.teams() == 3,
                    "as many teams as team spawn points are accepted");
            require(failure(dispatcher, admin, "sparkdlc teamFight teams 4") != null && map.teams() == 3,
                    "more teams than team spawn points are refused");
            require(failure(dispatcher, admin, "sparkdlc teamFight teams 1") != null && map.teams() == 3,
                    "fewer than two teams are refused");
            require(run(dispatcher, admin, "sparkdlc teamFight spawnPoint list") == 3, "the list counts the spawn points");

            // Given in the reset template or in the ready area: stored where that place is in the play area.
            // 在重置模板或准备区域内给出的点：按该位置在游玩区域中的对应位置保存。
            require(run(dispatcher, admin, "sparkdlc teamFight spawnPoint 150.5 20 350.5") == 4
                            && map.spawnPoints().get(3).equals(spawnPoint(150.5, 70.0, 150.5, facing)),
                    "a spawn point typed in the reset template is moved by the paste offset: " + map.spawnPoints());
            ServerCommandSource inTemplate = source(world, 4, new Vec3d(160.5, 20.0, 360.5), facing, new ArrayList<>());
            require(run(dispatcher, inTemplate, "sparkdlc teamFight spawnPoint") == 5
                            && map.spawnPoints().get(4).equals(spawnPoint(160.5, 70.0, 160.5, facing)),
                    "so is the place of an administrator who stands in the template: " + map.spawnPoints());
            require(run(dispatcher, admin, "sparkdlc teamFight spawnPoint -490 2 -490") == 6
                            && map.spawnPoints().get(5).equals(spawnPoint(130.0, 64.0, 130.0, facing)),
                    "a spawn point in the ready area is moved by the play-area offset: " + map.spawnPoints());
            List<TeamFightMapComponent.SpawnPoint> stored = List.copyOf(map.spawnPoints());
            for (String outside : List.of("sparkdlc teamFight spawnPoint 0 0 0", "sparkdlc teamFight spawnPoint 150 95 150")) {
                require(refused(dispatcher, admin, outside) && map.spawnPoints().equals(stored),
                        "'" + outside + "' is outside every area and refused");
            }
            ServerCommandSource nowhere = source(world, 4, Vec3d.ZERO, facing, new ArrayList<>());
            require(refused(dispatcher, nowhere, "sparkdlc teamFight spawnPoint") && map.spawnPoints().equals(stored),
                    "an administrator who stands outside every area adds no spawn point");

            require(run(dispatcher, admin, "sparkdlc teamFight teams 6") == 6 && map.teams() == 6,
                    "every team spawn point may have its team");
            require(run(dispatcher, admin, "sparkdlc teamFight spawnPoint remove 1") == 1
                            && map.spawnPoints().equals(stored.subList(1, 6)) && map.teams() == 5,
                    "removing team 1's spawn point moves the others up and shrinks the limit: " + map.spawnPoints());
            require(failure(dispatcher, admin, "sparkdlc teamFight spawnPoint remove 9") != null
                    && map.spawnPoints().size() == 5, "a team without a spawn point has none to remove");
            require(run(dispatcher, admin, "sparkdlc teamFight spawnPoint clear") == 5
                    && map.spawnPoints().isEmpty() && map.teams() == 0, "clear removes every spawn point and the limit");
            require(run(dispatcher, admin, "sparkdlc teamFight spawnPoint list") == 0, "an empty map lists nothing");

            require(run(dispatcher, admin, "sparkdlc teamFight zoneCenter 150.5 120.25") == 1
                            && new TeamFightMapComponent.ZoneCenter(150.5, 120.25).equals(map.zoneCenter()),
                    "the typed zone centre is stored: " + map.zoneCenter());
            require(run(dispatcher, admin, "sparkdlc teamFight zoneCenter") == 1
                            && new TeamFightMapComponent.ZoneCenter(150.5, 150.5).equals(map.zoneCenter()),
                    "without coordinates the zone centre is where the administrator stands: " + map.zoneCenter());
            require(run(dispatcher, admin, "sparkdlc teamFight zoneCenter 110 350") == 1
                            && new TeamFightMapComponent.ZoneCenter(110.0, 150.0).equals(map.zoneCenter()),
                    "a zone centre in the reset template is moved by the paste offset: " + map.zoneCenter());
            require(run(dispatcher, admin, "sparkdlc teamFight zoneCenter -490 -490") == 1
                            && new TeamFightMapComponent.ZoneCenter(130.0, 130.0).equals(map.zoneCenter()),
                    "a zone centre in the ready area is moved by the play-area offset: " + map.zoneCenter());
            require(refused(dispatcher, admin, "sparkdlc teamFight zoneCenter 0 0")
                            && new TeamFightMapComponent.ZoneCenter(130.0, 130.0).equals(map.zoneCenter()),
                    "a zone centre outside every area is refused: " + map.zoneCenter());
            require(run(dispatcher, admin, "sparkdlc teamFight zoneCenter clear") == 1 && map.zoneCenter() == null,
                    "the zone centre is cleared");
            require(failure(dispatcher, admin, "sparkdlc teamFight zoneCenter clear") != null,
                    "there is no zone centre to clear twice");

            require(run(dispatcher, admin, "sparkdlc teamFight healthSet chest 150") == 150
                            && settings.partMax(BodyPart.CHEST) == 150 && settings.partMax(BodyPart.HEAD) == 45,
                    "healthSet changes one part: " + Arrays.toString(settings.partMax()));
            int[] afterHealthSet = settings.partMax();
            for (String refused : List.of("sparkdlc teamFight healthSet nose 10", "sparkdlc teamFight healthSet chest 0",
                    "sparkdlc teamFight healthSet chest " + (BodyHealthRules.MAX_BASE + 1))) {
                require(failure(dispatcher, admin, refused) != null && Arrays.equals(settings.partMax(), afterHealthSet),
                        "'" + refused + "' is refused");
            }

            answers.clear();
            require(run(dispatcher, admin, "sparkdlc teamFight") == 1 && !answers.isEmpty(),
                    "the bare command reports the set-up: " + answers);

            // Permissions: the set-up is the administrators', the loadout screen is everybody's.
            // 权限：设置属于管理员，配装界面属于所有人。
            map.setZoneCenter(null);
            // Under the shared /sparkdlc root a refused subcommand is an unknown argument; its old colon root, an
            // alias that carries the same requirement, is an unknown command.
            // 在共用的 /sparkdlc 根节点下，被拒绝的子命令是未知参数；它的旧冒号根节点是带有同一权限要求的别名，表现为未知命令。
            CommandSyntaxException denied = failure(dispatcher, plain, "sparkdlc teamFight zoneCenter 1 2");
            require(denied != null
                            && denied.getType() == CommandSyntaxException.BUILT_IN_EXCEPTIONS.dispatcherUnknownArgument()
                            && map.zoneCenter() == null,
                    "a player without the permission does not have the command: " + denied);
            CommandSyntaxException deniedOldRoot = failure(dispatcher, plain, "sparkdlc:teamFight zoneCenter 1 2");
            require(deniedOldRoot != null
                            && deniedOldRoot.getType()
                            == CommandSyntaxException.BUILT_IN_EXCEPTIONS.dispatcherUnknownCommand()
                            && map.zoneCenter() == null,
                    "a player without the permission does not have the old colon root either: " + deniedOldRoot);
            CommandSyntaxException editorNeedsPlayer = failure(dispatcher, admin, "sparkdlc teamFight armorSet");
            require(editorNeedsPlayer != null
                            && editorNeedsPlayer.getType() == ServerCommandSource.REQUIRES_PLAYER_EXCEPTION,
                    "the armor set editor opens for a player only: " + editorNeedsPlayer);
            CommandSyntaxException screenNeedsPlayer = failure(dispatcher, plain, "sparkdlc loadOut");
            require(screenNeedsPlayer != null
                            && screenNeedsPlayer.getType() == ServerCommandSource.REQUIRES_PLAYER_EXCEPTION,
                    "loadOut needs no permission, only a player: " + screenNeedsPlayer);
            require(run(dispatcher, plain.withEntity(new Actor(world, "tf-screen", 0)), "sparkdlc loadOut") == 1,
                    "any player opens the loadout screen");
        } finally {
            map.readFromNbt(mapBefore, lookup);
            settings.readFromNbt(settingsBefore, lookup);
        }
        test.complete();
    }

    // ---- a round / 一局 ----

    /**
     * Start, truce, friendly fire, kill reward and the last team standing, on a map with a spawn point per team and
     * a server that had body health off. The kills go through Wathe's {@code killPlayer}, so the truce and the
     * friendly-fire rule are seen where they act: as the {@code faction_veto} immunity on a player's kill.
     * 开局、非交战时间、友伤、击杀奖励与最后存活的队伍；地图为每支队伍设有出生点，服务器原本关闭部位血量。击杀经由 Wathe 的
     * {@code killPlayer} 进行，因此非交战时间与友伤规则是在其实际生效之处被观察到的：即玩家击杀上的 {@code faction_veto} 免疫。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = ROUND_BATCH)
    public void aRoundDealsTeamsAndEndsWithTheLastTeamStanding(TestContext test) {
        // The demolition mode's own spawn points on the same map, the other way round and elsewhere: a team fight
        // never stands anyone on them (owner 2026-12-13: the two modes' set-ups are apart).
        // 同一张地图上爆破模式自己的出生点，顺序相反且位置不同：团队战绝不会把任何人送到那里（所有者 2026-12-13：两种模式的设置分开）。
        try (Round table = new Round(test, false);
             DemolitionPoints ignored = new DemolitionPoints(table.world,
                     spawnPoint(Vec3d.ofBottomCenter(table.anchor.add(6, 0, 1)), 0.0F),
                     spawnPoint(Vec3d.ofBottomCenter(table.anchor.add(1, 0, 6)), 0.0F))) {
            Vec3d firstSpawn = Vec3d.ofBottomCenter(table.anchor.add(0, 0, 5));
            Vec3d secondSpawn = Vec3d.ofBottomCenter(table.anchor.add(5, 0, 5));
            table.map.addSpawnPoint(spawnPoint(firstSpawn, 90.0F));
            table.map.addSpawnPoint(spawnPoint(secondSpawn, -90.0F));
            table.map.setTeams(2);
            require(ignored.map.spawnPoints().size() == 2, "the demolition mode has two spawn points of its own here");
            require(TeamFightMapPoints.inPlayArea(table.world, firstSpawn.x, firstSpawn.y, firstSpawn.z)
                    && TeamFightMapPoints.inPlayArea(table.world, secondSpawn.x, secondSpawn.y, secondSpawn.z),
                    "both team spawn points are inside the play area");
            table.settings.setPartMax(BodyPart.CHEST, 150);
            int[] operatorMax = TeamFightRules.defaultPartMax();
            operatorMax[BodyPart.CHEST.ordinal()] = 150;
            List<ServerPlayerEntity> players = table.add(4);
            ServerPlayerEntity outsider = new Actor(table.world, "tf-outsider", 0);

            table.begin();
            table.game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);

            require(table.round.active() && table.round.teamCount() == 2 && table.round.truce()
                    && table.round.ticks() == 0 && !table.round.decided(), "the round runs, in truce, with two teams");
            require(table.round.teams().keySet().equals(uuids(players)), "every player is in a team, nobody else");
            List<ServerPlayerEntity> one = table.team(1);
            List<ServerPlayerEntity> two = table.team(2);
            require(one.size() == 2 && two.size() == 2, "four players are dealt two and two: " + table.round.teams());
            require(table.healthMode.isEnabled() && table.settings.healthModeForced(),
                    "the round switches body health on and remembers that it did");
            for (ServerPlayerEntity player : players) {
                String name = player.getName().getString();
                require(table.game.getRole(player) == OperatorRole.ROLE, name + " is an Operator");
                BodyHealthComponent body = BodyHealthComponent.KEY.get(player);
                for (BodyPart part : BodyPart.values()) {
                    int max = operatorMax[part.ordinal()];
                    require(body.baseMaxHealth(part) == max && body.maxHealth(part) == max && body.health(part) == max,
                            name + "'s " + part.id() + " is " + body.health(part) + "/" + body.maxHealth(part)
                                    + " of " + body.baseMaxHealth(part) + " instead of " + max);
                }
                boolean first = table.round.teamOf(player) == 1;
                require(player.getPos().squaredDistanceTo(first ? firstSpawn : secondSpawn) < EPSILON
                                && Math.abs(player.getYaw() - (first ? 90.0F : -90.0F)) < 0.001F,
                        name + " of team " + table.round.teamOf(player) + " stands at " + player.getPos()
                                + " facing " + player.getYaw());
            }

            ServerPlayerEntity attacker = one.get(0);
            ServerPlayerEntity mate = one.get(1);
            ServerPlayerEntity victim = two.get(0);
            ServerPlayerEntity lastEnemy = two.get(1);

            // Truce: nobody of the round affects another; somebody outside it is none of the mode's business.
            // 非交战时间：对局内的玩家互不影响；对局之外的人与本模式无关。
            table.tick(TeamFightRules.TRUCE_TICKS - 1);
            require(table.round.truce() && table.round.ticks() == TeamFightRules.TRUCE_TICKS - 1,
                    "the truce holds until its last tick");
            for (ServerPlayerEntity actor : players) {
                for (ServerPlayerEntity target : players) {
                    require(SparkFactionApi.allowsPlayerAction(actor, target, KNIFE) == (actor == target),
                            "truce: " + actor.getName().getString() + " on " + target.getName().getString());
                }
            }
            require(SparkFactionApi.allowsPlayerAction(outsider, victim, KNIFE)
                    && SparkFactionApi.allowsPlayerAction(victim, outsider, KNIFE), "the truce binds only the round's players");
            GameFunctions.killPlayer(victim, false, attacker, KNIFE);
            require(!table.game.isPlayerDead(victim.getUuid()) && table.round.kills(1) == 0,
                    "a kill during the truce is voided");

            // After the truce: enemies yes, teammates still no. / 非交战时间之后：敌人可以，队友依然不行。
            table.tick(1);
            require(!table.round.truce() && !table.round.decided(), "the truce is over");
            for (ServerPlayerEntity actor : players) {
                for (ServerPlayerEntity target : players) {
                    boolean expected = actor == target || !table.round.sameTeam(actor, target);
                    require(SparkFactionApi.allowsPlayerAction(actor, target, KNIFE) == expected,
                            "after the truce: " + actor.getName().getString() + " on " + target.getName().getString());
                }
            }
            int attackerCoins = coins(attacker);
            GameFunctions.killPlayer(mate, false, attacker, KNIFE);
            require(!table.game.isPlayerDead(mate.getUuid()) && coins(attacker) == attackerCoins
                    && table.round.kills(1) == 0, "friendly fire is off: a teammate's kill is voided and pays nothing");

            GameFunctions.killPlayer(victim, false, attacker, KNIFE);
            require(table.game.isPlayerDead(victim.getUuid()), "an enemy's kill after the truce kills");
            require(coins(attacker) == attackerCoins + TeamFightRules.KILL_REWARD,
                    "the killer is paid " + TeamFightRules.KILL_REWARD + ", has " + coins(attacker) + " after "
                            + attackerCoins);
            require(table.round.kills(1) == 1 && table.round.kills(2) == 0, "the kill counts for the killer's team");
            table.tick(1);
            require(!table.round.decided() && table.game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE,
                    "two teams still have a living member");

            int mateCoins = coins(mate);
            GameFunctions.killPlayer(lastEnemy, false, mate, KNIFE);
            require(table.game.isPlayerDead(lastEnemy.getUuid()) && coins(mate) == mateCoins + TeamFightRules.KILL_REWARD
                    && table.round.kills(1) == 2, "the second kill pays its killer and counts too");
            table.tick(1);
            require(table.round.decided() && table.game.getGameStatus() == GameWorldComponent.GameStatus.STOPPING,
                    "with one team left the round is decided and Wathe is told to stop");
            require(table.results.getPlayers().size() == 4 && winners(table.results).equals(uuids(one)),
                    "the round result names team 1 as the winners: " + winners(table.results));
            int ticksAtEnd = table.round.ticks();
            table.tick(3);
            require(table.round.ticks() == ticksAtEnd, "a decided round no longer ticks");

            // What Wathe fires once it has finalized the round. / Wathe 完成对局收尾后触发的事件。
            table.finishFinalize();
            require(!table.round.active() && table.round.teams().isEmpty() && !table.round.truce(),
                    "the round component is cleared");
            require(!table.healthMode.isEnabled() && !table.settings.healthModeForced(),
                    "body health is switched back off for a server that had it off");
            require(SparkFactionApi.allowsPlayerAction(attacker, mate, KNIFE), "former teammates are no team any more");
            // Wathe resets every player when it finalizes; that ends the Operator's maxima.
            // Wathe 收尾时会重置每名玩家；干员的上限随之结束。
            ResetPlayer.EVENT.invoker().onReset(attacker);
            BodyHealthComponent body = BodyHealthComponent.KEY.get(attacker);
            for (BodyPart part : BodyPart.values()) {
                require(body.baseMaxHealth(part) == part.maxHealth() && body.health(part) == part.maxHealth(),
                        "a reset gives " + part.id() + " its own maximum back");
            }
        }
        test.complete();
    }

    /**
     * The kit and the coins at {@code ON_FINISH_INITIALIZE} (fired for real, so every round-start listener of the mod
     * runs on an Operator-only round), a loadout saved in the lobby, during the truce and after it, the armor refill, a
     * draw when the time runs out, and {@code ON_FINISH_FINALIZE} on a server that had body health on by itself.
     * {@code ON_FINISH_INITIALIZE} 时的装备与金币（真实触发该事件，因此模组的每个开局监听器都会在只有干员的对局上运行）、在大厅、
     * 非交战时间内及之后保存的配装、护甲补充、时间耗尽时的平局，以及服务器原本自行开启部位血量时的 {@code ON_FINISH_FINALIZE}。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = ROUND_BATCH)
    public void kitsCoinsAndLoadoutsFollowWathesRoundEvents(TestContext test) {
        try (Round table = new Round(test, true)) {
            Item headset = headsetItem();
            // The legs hold an item that is no armor: a set may put any item in any place, and the kit wears it there.
            // 腿部放的是一件不是护甲的物品：护甲套的任何位置都可以放任何物品，发放时就穿在那个位置。
            ArmorSet alpha = ArmorSet.named("Alpha")
                    .with(ArmorPiece.HEAD, id(Items.IRON_HELMET))
                    .with(ArmorPiece.CHEST, id(Items.IRON_CHESTPLATE))
                    .with(ArmorPiece.LEGS, id(Items.STICK))
                    .with(ArmorPiece.HEADSET, id(headset));
            ArmorSet bravo = ArmorSet.named("Bravo").with(ArmorPiece.FEET, id(Items.LEATHER_BOOTS));
            table.settings.setArmorSets(List.of(alpha, bravo));
            // Three team spawn points, the third outside the play area (as after the map's areas were changed): the
            // round then sends nobody anywhere.
            // 三个团队出生点，第三个位于游玩区域之外（如同地图区域事后被修改）：此时对局不会传送任何人。
            Vec3d outside = Vec3d.ofBottomCenter(table.anchor.add(1000, 0, 0));
            table.map.addSpawnPoint(spawnPoint(Vec3d.ofBottomCenter(table.anchor.add(0, 0, 6)), 0.0F));
            table.map.addSpawnPoint(spawnPoint(Vec3d.ofBottomCenter(table.anchor.add(6, 0, 6)), 0.0F));
            table.map.addSpawnPoint(spawnPoint(outside, 0.0F));
            table.map.setTeams(3);
            require(!TeamFightMapPoints.inPlayArea(table.world, outside.x, outside.y, outside.z),
                    "the third team spawn point is outside the play area");
            List<ServerPlayerEntity> players = table.add(5);

            // Saved in the lobby: kept for the round, nothing handed out yet. / 在大厅保存：留待开局，此时不发放任何物品。
            ServerPlayerEntity planner = players.get(0);
            Loadout planned = new Loadout(Optional.empty(), Optional.empty(), GearItem.BAT.bit(), "Bravo");
            TeamFightService.saveLoadout(planner, planned.withPrimary(Optional.of(GunChoice.bare(NO_SUCH_GUN))));
            require(planned.equals(TeamFightLoadoutComponent.KEY.get(planner).loadout())
                    && count(planner, WatheItems.BAT) == 0, "a loadout saved in the lobby is stored, not handed out");
            Map<UUID, Vec3d> startedAt = new LinkedHashMap<>();
            players.forEach(player -> startedAt.put(player.getUuid(), player.getPos()));

            table.begin();
            require(table.healthMode.isEnabled() && !table.settings.healthModeForced(),
                    "a server with body health on keeps its own switch");
            require(table.round.teamCount() == 3 && table.team(1).size() == 2 && table.team(2).size() == 2
                    && table.team(3).size() == 1, "five players in three teams: " + table.round.teams());
            for (ServerPlayerEntity player : players) {
                require(player.getPos().squaredDistanceTo(startedAt.get(player.getUuid())) < EPSILON,
                        "with a team spawn point outside the play area nobody is moved");
            }

            // What Wathe's own start leaves before the event: a shop balance, the letter and the room key. Somebody
            // who is in the world but not in the round gets nothing and loses nothing.
            // Wathe 自身的开局在该事件之前留下的东西：商店余额、信件与房间钥匙。身在世界中却不在对局内的人什么也得不到，也什么都不失去。
            ServerPlayerEntity outsider = table.add(1).getFirst();
            for (ServerPlayerEntity player : table.connected()) {
                PlayerShopComponent.KEY.get(player).setBalance(7);
                player.getInventory().insertStack(new ItemStack(WatheItems.LETTER));
                player.getInventory().insertStack(new ItemStack(WatheItems.KEY));
            }
            table.finishInitialize();
            for (ServerPlayerEntity player : players) {
                String name = player.getName().getString();
                require(coins(player) == TeamFightRules.START_COINS, name + " starts with " + coins(player) + " coins");
                require(count(player, WatheItems.LETTER) == 0 && count(player, WatheItems.KEY) == 0,
                        name + " keeps neither the letter nor the room key");
                if (player == planner) {
                    continue;
                }
                require(count(player, WatheItems.KNIFE) == 1 && count(player, WatheItems.BAT) == 0,
                        name + " gets the default gear, a knife");
                require(player.getEquippedStack(EquipmentSlot.HEAD).isOf(Items.IRON_HELMET)
                                && player.getEquippedStack(EquipmentSlot.CHEST).isOf(Items.IRON_CHESTPLATE)
                                && player.getEquippedStack(EquipmentSlot.FEET).isEmpty()
                                && HeadsetSlots.get(player).isOf(headset),
                        name + " wears the first armor set, headset included");
                require(player.getEquippedStack(EquipmentSlot.LEGS).isOf(Items.STICK)
                                && player.getEquippedStack(EquipmentSlot.LEGS).getCount() == 1
                                && count(player, Items.STICK) == 1,
                        name + " wears the set's item that is no armor in the place it stands in, the legs: "
                                + player.getEquippedStack(EquipmentSlot.LEGS));
            }
            require(count(planner, WatheItems.BAT) == 1 && count(planner, WatheItems.KNIFE) == 0
                            && planner.getEquippedStack(EquipmentSlot.FEET).isOf(Items.LEATHER_BOOTS)
                            && planner.getEquippedStack(EquipmentSlot.HEAD).isEmpty() && HeadsetSlots.get(planner).isEmpty(),
                    "the saved loadout is the kit: a bat and the second armor set");
            require(coins(outsider) == 7 && count(outsider, WatheItems.KNIFE) == 0
                    && count(outsider, WatheItems.KEY) == 1
                    && outsider.getEquippedStack(EquipmentSlot.HEAD).isEmpty(), "nobody outside the round gets a kit");

            // Saved during the truce: the old kit is taken back and the new one handed out at once.
            // 在非交战时间内保存：立即收回旧装备并发放新装备。
            ServerPlayerEntity changer = players.get(1);
            Loadout changed = new Loadout(Optional.empty(), Optional.empty(),
                    GearItem.BAT.bit() | GearItem.CROWBAR.bit() | GearItem.STATIC_ROPE.bit(), 3, 0, "Bravo");
            TeamFightService.saveLoadout(changer, changed);
            require(changed.equals(TeamFightService.loadoutOf(changer)), "the changed loadout is stored");
            require(count(changer, WatheItems.KNIFE) == 0 && count(changer, WatheItems.BAT) == 1
                    && count(changer, WatheItems.CROWBAR) == 1 && count(changer, GearItem.STATIC_ROPE.item()) == 3,
                    "the gear is swapped during the truce, three static ropes included");
            require(changer.getEquippedStack(EquipmentSlot.HEAD).isEmpty()
                            && changer.getEquippedStack(EquipmentSlot.CHEST).isEmpty()
                            && changer.getEquippedStack(EquipmentSlot.LEGS).isEmpty()
                            && HeadsetSlots.get(changer).isEmpty()
                            && changer.getEquippedStack(EquipmentSlot.FEET).isOf(Items.LEATHER_BOOTS),
                    "the armor set is swapped during the truce");
            require(coins(changer) == TeamFightRules.START_COINS, "changing the loadout costs nothing");

            changer.equipStack(EquipmentSlot.FEET, ItemStack.EMPTY);
            require(TeamFightKit.refillArmor(changer, changed, table.settings.armorSets())
                            && changer.getEquippedStack(EquipmentSlot.FEET).isOf(Items.LEATHER_BOOTS),
                    "the armor refill puts a lost piece back");
            require(!TeamFightKit.refillArmor(changer, Loadout.EMPTY, table.settings.armorSets()),
                    "without an armor set there is nothing to refill");

            // Saved after the truce: the kit of the next round. / 非交战时间之后保存：是下一局的装备。
            table.tick(TeamFightRules.TRUCE_TICKS);
            require(!table.round.truce() && !table.round.decided(), "the truce is over and the round goes on");
            ServerPlayerEntity late = players.get(2);
            TeamFightService.saveLoadout(late, planned);
            require(planned.equals(TeamFightLoadoutComponent.KEY.get(late).loadout()), "a late loadout is stored");
            require(count(late, WatheItems.KNIFE) == 1 && count(late, WatheItems.BAT) == 0
                            && late.getEquippedStack(EquipmentSlot.HEAD).isOf(Items.IRON_HELMET),
                    "a loadout saved after the truce does not change the kit of this round");

            // Time up with two teams of two and no kill: a draw. / 时间耗尽，两支两人队伍且无击杀：平局。
            table.time.setTime(0);
            table.tick(1);
            require(table.round.decided() && table.game.getGameStatus() == GameWorldComponent.GameStatus.STOPPING,
                    "when the time is up the round is decided");
            require(table.results.getPlayers().size() == 5 && winners(table.results).isEmpty(),
                    "a draw names no winner: " + winners(table.results));

            table.finishFinalize();
            require(!table.round.active() && table.round.teams().isEmpty(), "the round component is cleared");
            require(table.healthMode.isEnabled() && !table.settings.healthModeForced(),
                    "body health stays on for a server that had it on");
        }
        test.complete();
    }

    /**
     * The Operator's shop as Wathe builds it and sells from it ({@code getShopEntriesForPlayer}, {@code tryBuy}):
     * four entries at the owner's prices, a refill that would change nothing charges nothing, one launcher each.
     * The balance is kept above every price: Wathe tops a short balance up in a development run.
     * 由 Wathe 构建并售卖的干员商店（{@code getShopEntriesForPlayer}、{@code tryBuy}）：四个条目，价格为所有者指定的数值；不会带来
     * 任何变化的补充不扣费；发射器每人限一把。余额始终高于各项价格：开发环境下 Wathe 会把不足的余额补上。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = ROUND_BATCH)
    public void theOperatorShopSellsRefillsAndTheSmokeLauncher(TestContext test) {
        try (Round table = new Round(test, true)) {
            table.settings.setArmorSets(List.of(
                    ArmorSet.named("Alpha").with(ArmorPiece.CHEST, id(Items.IRON_CHESTPLATE))));
            List<ServerPlayerEntity> players = table.add(2);
            table.begin();
            table.finishInitialize();
            require(OperatorRole.ROLE.getMaxSprintTime() == -1, "an Operator sprints without limit");
            // The M67's opening lock is the truce here, not the murder mode's 90 seconds.
            // 这里 M67 的开局锁就是非交战时间，而不是谋杀模式的 90 秒。
            int grenadeLock = M67RoundService.openingRemaining(test.getWorld());
            require(grenadeLock > 0 && grenadeLock <= TeamFightRules.TRUCE_TICKS,
                    "the M67 is locked for the truce only, " + grenadeLock + " ticks left");

            ServerPlayerEntity buyer = players.get(0);
            List<ShopEntry> entries = ShopUtils.getShopEntriesForPlayer(buyer);
            List<String> ids = new ArrayList<>();
            List<Integer> prices = new ArrayList<>();
            for (ShopEntry entry : entries) {
                ids.add(entry.id());
                prices.add(entry.price());
            }
            require(ids.equals(List.of("team_fight_ammo", "team_fight_armor", "team_fight_m32a1",
                    "team_fight_smoke_round_40mm")), "the Operator's shop has its four entries and nothing else: " + ids);
            require(prices.equals(List.of(100, 100, 50, 25)), "the entries cost what the owner set: " + prices);

            PlayerShopComponent shop = PlayerShopComponent.KEY.get(buyer);
            shop.initializeShop(entries);
            shop.setBalance(500);
            require(buyer.getEquippedStack(EquipmentSlot.CHEST).isOf(Items.IRON_CHESTPLATE), "the kit has the chestplate");
            buyer.equipStack(EquipmentSlot.CHEST, ItemStack.EMPTY);
            shop.tryBuy(ids.indexOf(TeamFightShop.ARMOR_ENTRY_ID));
            require(buyer.getEquippedStack(EquipmentSlot.CHEST).isOf(Items.IRON_CHESTPLATE) && coins(buyer) == 400,
                    "the armor refill puts the lost piece back for 100, balance " + coins(buyer));
            shop.tryBuy(ids.indexOf(TeamFightShop.ARMOR_ENTRY_ID));
            require(coins(buyer) == 400, "a refill of intact armor is not charged, balance " + coins(buyer));

            shop.tryBuy(ids.indexOf(TeamFightShop.LAUNCHER_ENTRY_ID));
            require(count(buyer, BearItems.M32A1) == 1 && coins(buyer) == 350,
                    "the launcher costs 50, balance " + coins(buyer));
            shop.tryBuy(ids.indexOf(TeamFightShop.LAUNCHER_ENTRY_ID));
            require(count(buyer, BearItems.M32A1) == 1 && coins(buyer) == 350,
                    "a second launcher is refused and not charged, balance " + coins(buyer));

            shop.tryBuy(ids.indexOf(TeamFightShop.SMOKE_ROUND_ENTRY_ID));
            shop.tryBuy(ids.indexOf(TeamFightShop.SMOKE_ROUND_ENTRY_ID));
            require(count(buyer, BearItems.SMOKE_ROUND) == 2 && coins(buyer) == 300,
                    "a smoke round costs 25 each time, balance " + coins(buyer));

            // Without a gun pack no kit has a gun: there is no ammunition to refill, so nothing is charged.
            // 没有枪包时任何装备里都没有枪：没有可补充的弹药，因此不扣费。
            if (TeamFightLoadouts.catalog().guns().isEmpty()) {
                shop.tryBuy(ids.indexOf(TeamFightShop.AMMO_ENTRY_ID));
                require(coins(buyer) == 300, "an ammunition refill without a gun is not charged, balance " + coins(buyer));
            }

            // An Operator whose loadout has no armor set has no armor to refill.
            // 配装没有护甲套的干员没有可补充的护甲。
            ServerPlayerEntity bare = players.get(1);
            TeamFightService.saveLoadout(bare, Loadout.EMPTY);
            require(bare.getEquippedStack(EquipmentSlot.CHEST).isEmpty(), "the loadout without an armor set is worn");
            PlayerShopComponent bareShop = PlayerShopComponent.KEY.get(bare);
            bareShop.initializeShop(ShopUtils.getShopEntriesForPlayer(bare));
            bareShop.setBalance(500);
            bareShop.tryBuy(ids.indexOf(TeamFightShop.ARMOR_ENTRY_ID));
            require(coins(bare) == 500 && bare.getEquippedStack(EquipmentSlot.CHEST).isEmpty(),
                    "an armor refill without an armor set is not charged, balance " + coins(bare));
        }
        test.complete();
    }

    // ---- helpers / 辅助 ----

    private static Identifier id(Item item) {
        return Registries.ITEM.getId(item);
    }

    private static Identifier gameTestId(String path) {
        return Identifier.of("sparkdlc_gametest", path);
    }

    private static boolean same(double left, double right) {
        return Math.abs(left - right) < EPSILON;
    }

    private static int coins(ServerPlayerEntity player) {
        return PlayerShopComponent.KEY.get(player).getBalance();
    }

    private static int count(ServerPlayerEntity player, Item item) {
        return player.getInventory().count(item);
    }

    private static int stacks(ServerPlayerEntity player, Item item) {
        int stacks = 0;
        for (int slot = 0; slot < player.getInventory().size(); slot++) {
            if (player.getInventory().getStack(slot).isOf(item)) {
                stacks++;
            }
        }
        return stacks;
    }

    /**
     * The first registered item the headset slot itself takes (a set's headset place takes any item).
     * 耳机槽本身接受的第一个已注册物品（护甲套的耳机位置可以放任何物品）。
     */
    private static Item headsetItem() {
        for (Item item : Registries.ITEM) {
            if (HeadsetSlots.acceptsType(item.getClass())) {
                return item;
            }
        }
        throw new GameTestException("the mod has no item for the headset slot");
    }

    private static Set<UUID> uuids(List<ServerPlayerEntity> players) {
        Set<UUID> uuids = new LinkedHashSet<>();
        players.forEach(player -> uuids.add(player.getUuid()));
        return uuids;
    }

    private static Set<UUID> winners(GameRoundEndComponent results) {
        Set<UUID> winners = new HashSet<>();
        for (GameRoundEndComponent.RoundEndData data : results.getPlayers()) {
            if (data.isWinner()) {
                winners.add(data.player().getId());
            }
        }
        return winners;
    }

    /** Saves {@code from} and loads the result into {@code into}, which is returned. / 保存 {@code from} 并读入 {@code into}，返回后者。 */
    private static <C extends org.ladysnake.cca.api.v3.component.Component> C reload(
            C from, C into, RegistryWrapper.WrapperLookup lookup) {
        NbtCompound tag = new NbtCompound();
        from.writeToNbt(tag, lookup);
        into.readFromNbt(tag, lookup);
        return into;
    }

    /** A command source that records what it is told instead of broadcasting it. / 记录收到的消息而不广播的命令源。 */
    private static ServerCommandSource source(ServerWorld world, int level, Vec3d position, Vec2f rotation,
                                              List<String> answers) {
        CommandOutput output = new CommandOutput() {
            @Override
            public void sendMessage(Text message) {
                answers.add(message.getString());
            }

            @Override
            public boolean shouldReceiveFeedback() {
                return true;
            }

            @Override
            public boolean shouldTrackOutput() {
                return true;
            }

            @Override
            public boolean shouldBroadcastConsoleToOps() {
                return false;
            }
        };
        return new ServerCommandSource(output, position, rotation, world, level, "TeamFightGameTest",
                Text.literal("TeamFightGameTest"), world.getServer(), null);
    }

    private static int run(CommandDispatcher<ServerCommandSource> dispatcher, ServerCommandSource source,
                           String command) {
        try {
            return dispatcher.execute(command, source);
        } catch (CommandSyntaxException failure) {
            throw new GameTestException("'" + command + "' failed: " + failure.getMessage());
        }
    }

    private static CommandSyntaxException failure(CommandDispatcher<ServerCommandSource> dispatcher,
                                                  ServerCommandSource source, String command) {
        try {
            dispatcher.execute(command, source);
            return null;
        } catch (CommandSyntaxException failure) {
            return failure;
        }
    }

    /**
     * Whether the command was refused: a command error, or Brigadier's result for "nothing done".
     * 命令是否被拒绝：抛出命令错误，或返回 Brigadier 表示“什么也没做”的结果。
     */
    private static boolean refused(CommandDispatcher<ServerCommandSource> dispatcher, ServerCommandSource source,
                                   String command) {
        try {
            return dispatcher.execute(command, source) == 0;
        } catch (CommandSyntaxException failure) {
            return true;
        }
    }

    /** A spawn point facing as a command source of that rotation faces. / 朝向与具有该朝向的命令源相同的出生点。 */
    private static TeamFightMapComponent.SpawnPoint spawnPoint(double x, double y, double z, Vec2f facing) {
        return new TeamFightMapComponent.SpawnPoint(x, y, z, facing.y, facing.x);
    }

    private static TeamFightMapComponent.SpawnPoint spawnPoint(Vec3d at, float yaw) {
        return new TeamFightMapComponent.SpawnPoint(at.x, at.y, at.z, yaw, 0.0F);
    }

    private static void require(boolean value, String description) {
        if (!value) {
            throw new GameTestException(description);
        }
    }

    /**
     * Wathe's three map areas replaced by known ones for the length of a test, and put back after it: a play area, a
     * reset template that is pasted exactly onto it, and a ready area whose players are moved into it. None of the
     * three overlaps another, also not seen from above, so every point has one answer.
     * 在测试期间把 Wathe 的三个地图区域换成已知的区域，测试后恢复：一个游玩区域、一个恰好粘贴到其上的重置模板，以及一个其中玩家会被
     * 移入游玩区域的准备区域。三者互不重叠（俯视时亦然），因此每个点只有一个答案。
     */
    private static final class Areas implements AutoCloseable {
        static final Box PLAY = new Box(100.0, 60.0, 100.0, 200.0, 90.0, 200.0);
        static final Box TEMPLATE = new Box(100.0, 10.0, 300.0, 200.0, 40.0, 400.0);
        static final Vec3i PASTE_OFFSET = new Vec3i(0, 50, -200);
        static final Box READY = new Box(-500.0, 0.0, -500.0, -480.0, 4.0, -480.0);
        static final Vec3i PLAY_AREA_OFFSET = new Vec3i(620, 62, 620);

        final MapVariablesWorldComponent map;
        private final RegistryWrapper.WrapperLookup lookup;
        private final NbtCompound previous = new NbtCompound();

        Areas(ServerWorld world) {
            map = MapVariablesWorldComponent.KEY.get(world);
            lookup = world.getRegistryManager();
            map.writeToNbt(previous, lookup);
            map.setPlayArea(PLAY);
            map.setResetTemplateArea(TEMPLATE);
            map.setResetPasteOffset(PASTE_OFFSET);
            map.setReadyArea(READY);
            map.setPlayAreaOffset(PLAY_AREA_OFFSET);
        }

        @Override
        public void close() {
            map.readFromNbt(previous, lookup);
            map.sync();
        }
    }

    /**
     * The demolition mode's own spawn points on the test world for one test; {@link #close} puts the map's own
     * set-up back.
     * 一个测试期间测试世界上爆破模式自己的出生点；{@link #close} 会恢复地图原有的设置。
     */
    private static final class DemolitionPoints implements AutoCloseable {
        final DemolitionMapComponent map;
        private final RegistryWrapper.WrapperLookup lookup;
        private final NbtCompound previous = new NbtCompound();

        DemolitionPoints(ServerWorld world, TeamFightMapComponent.SpawnPoint... points) {
            map = DemolitionMapComponent.KEY.get(world);
            lookup = world.getRegistryManager();
            map.writeToNbt(previous, lookup);
            map.readFromNbt(new NbtCompound(), lookup);
            for (TeamFightMapComponent.SpawnPoint point : points) {
                map.addSpawnPoint(point);
            }
        }

        @Override
        public void close() {
            map.readFromNbt(previous, lookup);
        }
    }

    /**
     * A fake player outside the world with a chosen permission level: the level is what its command source carries,
     * which is what the administrator check of {@code saveArmorSets} asks.
     * 不在世界中的假玩家，带有指定的权限等级：该等级由其命令源携带，{@code saveArmorSets} 的管理员检查问的正是它。
     */
    private static final class Actor extends FakePlayer {
        private final int level;

        Actor(ServerWorld world, String name, int level) {
            super(world, new GameProfile(UUID.randomUUID(), name));
            this.level = level;
        }

        @Override
        protected int getPermissionLevel() {
            return level;
        }
    }

    /**
     * A team fight table on the test world: the mode switched on, an empty role map, time on the clock, a play area
     * around the test, the mode's map and settings at their defaults, and every global the round touches remembered
     * so that {@link #close} puts it back.
     * 测试世界上的一张团队战牌桌：开启团队战模式、清空身份表、计时器留有时间、游玩区域围绕测试所在处、本模式的地图与设置取默认值，
     * 并记住对局会触及的每个全局状态，由 {@link #close} 恢复。
     */
    private static final class Round implements AutoCloseable {
        final ServerWorld world;
        final GameWorldComponent game;
        final GameMode mode;
        final TeamFightRoundComponent round;
        final TeamFightMapComponent map;
        final TeamFightSettingsComponent settings;
        final HealthModeComponent healthMode;
        final GameTimeComponent time;
        final GameRoundEndComponent results;
        final MapVariablesWorldComponent areas;
        final BlockPos anchor;
        private final RegistryWrapper.WrapperLookup lookup;
        private final NbtCompound previousGame = new NbtCompound();
        private final NbtCompound previousTime = new NbtCompound();
        private final NbtCompound previousResults = new NbtCompound();
        private final NbtCompound previousMap = new NbtCompound();
        private final NbtCompound previousSettings = new NbtCompound();
        private final NbtCompound previousAreas = new NbtCompound();
        private final boolean previousHealthMode;
        private final List<ServerPlayerEntity> connected = new ArrayList<>();
        private boolean initialized;
        private boolean finalized;

        Round(TestContext test, boolean healthModeOn) {
            world = test.getWorld();
            lookup = world.getRegistryManager();
            MinecraftServer server = world.getServer();
            game = GameWorldComponent.KEY.get(world);
            round = TeamFightRoundComponent.KEY.get(world);
            map = TeamFightMapComponent.KEY.get(world);
            settings = TeamFightSettingsComponent.get(server);
            healthMode = HealthModeComponent.KEY.get(server.getScoreboard());
            time = GameTimeComponent.KEY.get(world);
            results = GameRoundEndComponent.KEY.get(world.getScoreboard());
            areas = MapVariablesWorldComponent.KEY.get(world);
            anchor = test.getAbsolutePos(new BlockPos(1, 2, 1));
            require(!round.active(), "no other team fight round is running");
            mode = WatheGameModes.GAME_MODES.get(TeamFightService.MODE_ID);
            require(mode instanceof TeamFightGameMode, "the team fight mode is registered");

            game.writeToNbt(previousGame, lookup);
            time.writeToNbt(previousTime, lookup);
            results.writeToNbt(previousResults, lookup);
            map.writeToNbt(previousMap, lookup);
            settings.writeToNbt(previousSettings, lookup);
            areas.writeToNbt(previousAreas, lookup);
            previousHealthMode = healthMode.isEnabled();

            game.clearRoleMap();
            game.setGameMode(mode);
            require(TeamFightService.isTeamFight(game), "the table plays the team fight mode");
            // Without time on Wathe's clock the first tick would end the round. / Wathe 计时器上没有时间的话，第一刻就会结束对局。
            time.setTime(TeamFightRules.DEFAULT_MINUTES * 60 * 20);
            map.readFromNbt(new NbtCompound(), lookup);
            settings.readFromNbt(new NbtCompound(), lookup);
            // The round is played where the test stands: team spawn points count only inside the play area.
            // 对局就在测试所在处进行：团队出生点只有位于游玩区域内才算数。
            areas.setPlayArea(new Box(anchor).expand(32.0));
            healthMode.setEnabled(healthModeOn);
        }

        /** Fake players standing in the world, where the round's ticks find them. / 站在世界中的假玩家，对局的每刻都能找到他们。 */
        List<ServerPlayerEntity> add(int count) {
            List<ServerPlayerEntity> added = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                int index = connected.size();
                ServerPlayerEntity player = FakePlayer.get(world, new GameProfile(UUID.randomUUID(), "tf-" + index));
                Vec3d at = Vec3d.ofBottomCenter(anchor.add(index % 4, 0, index / 4));
                player.refreshPositionAndAngles(at.x, at.y, at.z, 0, 0);
                player.changeGameMode(net.minecraft.world.GameMode.ADVENTURE);
                world.onPlayerConnected(player);
                connected.add(player);
                added.add(player);
            }
            return added;
        }

        List<ServerPlayerEntity> connected() {
            return List.copyOf(connected);
        }

        /** The mode's start, through Wathe's entry, for everyone added so far. / 经由 Wathe 的入口为目前已加入的所有人执行模式的开局。 */
        void begin() {
            mode.initializeGame(world, game, List.copyOf(connected));
        }

        /** What Wathe does after the mode's start: the event, then ACTIVE. / Wathe 在模式开局之后所做的：触发事件，然后切换为 ACTIVE。 */
        void finishInitialize() {
            initialized = true;
            GameEvents.ON_FINISH_INITIALIZE.invoker().onFinishInitialize(world, game);
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
        }

        void finishFinalize() {
            finalized = true;
            GameEvents.ON_FINISH_FINALIZE.invoker().onFinishFinalize(world, game);
        }

        /** Round ticks through Wathe's entry, without the world ticking. / 经由 Wathe 的入口推进对局刻，世界本身不 tick。 */
        void tick(int ticks) {
            for (int i = 0; i < ticks; i++) {
                mode.tickServerGameLoop(world, game);
            }
        }

        List<ServerPlayerEntity> team(int team) {
            List<ServerPlayerEntity> members = new ArrayList<>();
            for (ServerPlayerEntity player : connected) {
                if (round.teamOf(player) == team) {
                    members.add(player);
                }
            }
            return members;
        }

        @Override
        public void close() {
            // The round-start listeners of the whole mod ran: let their round-end halves run too.
            // 整个模组的开局监听器都已运行：让它们的收尾部分也运行。
            if (initialized && !finalized) {
                try {
                    finishFinalize();
                } catch (RuntimeException failure) {
                    LOGGER.warn("Team fight test clean-up: ON_FINISH_FINALIZE failed", failure);
                }
            }
            TeamFightZone.end(world);
            round.clear();
            for (ServerPlayerEntity player : connected) {
                world.removePlayer(player, Entity.RemovalReason.DISCARDED);
            }
            world.getEntitiesByClass(Entity.class, new Box(anchor).expand(16.0),
                    entity -> entity instanceof ItemEntity || entity instanceof PlayerBodyEntity).forEach(Entity::discard);
            game.clearRoleMap();
            game.readFromNbt(previousGame, lookup);
            game.sync();
            time.readFromNbt(previousTime, lookup);
            results.readFromNbt(previousResults, lookup);
            map.readFromNbt(previousMap, lookup);
            settings.readFromNbt(previousSettings, lookup);
            areas.readFromNbt(previousAreas, lookup);
            areas.sync();
            healthMode.setEnabled(previousHealthMode);
        }
    }
}
