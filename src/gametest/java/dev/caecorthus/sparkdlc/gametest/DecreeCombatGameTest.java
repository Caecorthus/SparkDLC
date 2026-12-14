package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.attack.api.AttackScope;
import dev.caecorthus.sparkdlc.attack.api.Protections;
import dev.caecorthus.sparkdlc.item.tofana.TofanaRules;
import dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.Decree;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.DecreeDomainService;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.DecreeItemUse;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.DecreeMurderProtection;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.DecreeWeapons;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.Decrees;
import dev.caecorthus.sparkdlc.role.civilian.usec.UsecAmmoType;
import dev.caecorthus.sparkdlc.role.civilian.usec.UsecRifleFireService;
import dev.caecorthus.sparkdlc.role.civilian.usec.UsecRifleState;
import dev.caecorthus.sparkdlc.role.civilian.usec.net.FireUsecRifleC2SPacket;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostThreat;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheItems;
import dev.doctor4t.wathe.util.GunShootPayload;
import dev.doctor4t.wathe.util.KnifeStabPayload;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.fabric.api.networking.v1.PacketSender;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.Entity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.PacketCallbacks;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.SyncedClientOptions;
import net.minecraft.network.packet.s2c.play.GameMessageS2CPacket;
import net.minecraft.network.packet.s2c.play.OverlayMessageS2CPacket;
import net.minecraft.registry.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.PlayerManager;
import net.minecraft.server.network.ConnectedClientData;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.text.Text;
import net.minecraft.text.TranslatableTextContent;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The Decree Mage's combat decrees: 禁止杀人 as an immunity of the attack protocol ({@code DecreeMurderProtection}),
 * and 禁止使用枪械 / 禁止使用刀具 / 禁止使用物品 on every path an item is used through ({@code DecreeItemUse},
 * {@code DecreeWeapons}, the weapon-action block of {@code SparkTraitsApi}). Every bound player here has another role
 * than the mage: a decree restricts by where a player stands, never by who they are. The two-mode run of 禁止杀人 is
 * {@code DecreeMurderParityFixture} in {@code ModeParityGameTest}; its place in the kill order is pinned by
 * {@code ImmunityParityGameTest}. Harness as {@code DecreeMageGameTest}: fresh server players that never joined, a
 * faked running round, and a {@code finally} that puts every global back.
 * 律令法师的战斗类律令：作为攻击协议中一项免疫的“禁止杀人”（{@code DecreeMurderProtection}），以及接在物品每条使用路径上的
 * “禁止使用枪械 / 刀具 / 物品”（{@code DecreeItemUse}、{@code DecreeWeapons}、{@code SparkTraitsApi} 的武器动作封锁）。这里每名
 * 被约束的玩家都不是法师：律令按玩家所处的位置约束，从不看他是谁。“禁止杀人”的双模式对照是 {@code ModeParityGameTest} 中的
 * {@code DecreeMurderParityFixture}，它在击杀顺序中的位置由 {@code ImmunityParityGameTest} 固定。测试支架同
 * {@code DecreeMageGameTest}：从未加入的新建服务端玩家、伪造的进行中对局，以及在 {@code finally} 中把所有全局状态恢复原状。
 */
public final class DecreeCombatGameTest implements FabricGameTest {
    // ---- 禁止杀人 ----

    /** The pure decision, the delayed reasons, and the rule's place: the last immunity before the resistance. */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theMurderRuleIsTheLastImmunityAndSparesDelayedHarm(TestContext context) {
        check(DecreeMurderProtection.voids(false, false, false), "an instant attack is voided");
        check(!DecreeMurderProtection.voids(true, false, false) && !DecreeMurderProtection.voids(false, true, false)
                && !DecreeMurderProtection.voids(false, false, true), "forced, terminal and delayed attacks pass");
        for (Identifier delayed : List.of(GameConstants.DeathReasons.POISON, SparkDlcDeathReasons.BLEED_OUT,
                TofanaRules.DEATH_REASON_ID, GameConstants.DeathReasons.GRENADE, Identifier.of("noellesroles", "bomb"),
                SparkDlcDeathReasons.DRONE_EXPLOSION, SparkDlcDeathReasons.INCENDIARY_GRENADE, SparkDlcDeathReasons.APPRENTICE_FIRE_FIELD,
                SparkDlcDeathReasons.MISCHIEF_PENCIL, Identifier.of("noellesroles", "voodoo"),
                SparkDlcDeathReasons.SACK_GHOST_PARASITE, Identifier.of("noellesroles", "digested"),
                Identifier.of("noellesroles", "bodyguard_sacrifice"))) {
            check(DecreeMurderProtection.isDelayed(delayed), delayed + " is delayed harm");
        }
        check(DecreeMurderProtection.DELAYED_REASONS.size() == 13, "the delayed reasons are listed deliberately: "
                + DecreeMurderProtection.DELAYED_REASONS);
        for (Identifier instant : List.of(GameConstants.DeathReasons.KNIFE, GameConstants.DeathReasons.GUN,
                GameConstants.DeathReasons.BAT, SparkDlcDeathReasons.THROWING_KNIFE,
                SparkDlcDeathReasons.APPRENTICE_FIREBALL, SparkDlcDeathReasons.STRANGLED,
                SparkDlcDeathReasons.BARBARIAN_KNIFE, Identifier.of("noellesroles", "throwing_axe"))) {
            check(!DecreeMurderProtection.isDelayed(instant), instant + " is an instant weapon");
        }
        List<Identifier> immunities = Protections.ids(AttackScope.Stage.IMMUNITIES).stream()
                .filter(id -> id.getNamespace().equals("sparkdlc")).toList();
        int at = immunities.indexOf(DecreeMurderProtection.PROTECTION);
        check(at == immunities.size() - 2 && immunities.get(at + 1).getPath().equals("resistance")
                        && immunities.get(at - 1).getPath().equals("barbarian_berserk"),
                "the rule is asked after the Barbarian's and before the resistance: " + immunities);
        context.complete();
    }

    /**
     * Classic mode: a bound killer's knife and gun kills are voided and he is told; poison, a bleed-out, the Tofana
     * backlash, a grenade, a terminal reason and a forced kill still kill; a victim inside dies to an attacker outside;
     * a bound civilian is held the same; once the domain is gone the knife kills.
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aBoundAttackerKillsOnlyWithHarmSetUpEarlier(TestContext context) {
        Stage stage = new Stage(context);
        try {
            List<String> heard = new ArrayList<>();
            ServerPlayerEntity mage = stage.join("mk_mage", SparkDlcRoles.decreeMage(), 0.0, 0.0, null);
            ServerPlayerEntity killer = stage.join("mk_killer", WatheRoles.KILLER, 1.0, 0.0, heard);
            ServerPlayerEntity civilian = stage.join("mk_civil", WatheRoles.CIVILIAN, -1.0, 0.0, null);
            ServerPlayerEntity outside = stage.join("mk_out", WatheRoles.KILLER, 0.0, 0.0, null);
            outside.setPosition(stage.centre.add(16.0, 0.0, 0.0));
            List<ServerPlayerEntity> victims = new ArrayList<>();
            for (int i = 0; i < 10; i++) {
                victims.add(stage.join("mk_v" + i, WatheRoles.CIVILIAN, 0.0, 1.0, null));
            }
            DecreeDomainService.cast(mage, Decree.MURDER);
            check(Decrees.isRestricted(killer, Decree.MURDER) && Decrees.isRestricted(civilian, Decree.MURDER)
                    && Decrees.isRestricted(victims.get(0), Decree.MURDER)
                    && !Decrees.isRestricted(outside, Decree.MURDER), "who stands inside is bound, who stands outside is not");

            ServerPlayerEntity spared = victims.get(0);
            GameFunctions.killPlayer(spared, true, killer, GameConstants.DeathReasons.KNIFE);
            check(GameFunctions.isPlayerPlayingAndAlive(spared), "a bound killer's knife kill is voided");
            check(heard.contains(Decrees.BLOCKED_KEY), "and the killer is told: " + heard);
            GameFunctions.killPlayer(spared, true, killer, GameConstants.DeathReasons.GUN);
            GameFunctions.killPlayer(spared, true, killer, SparkDlcDeathReasons.THROWING_KNIFE);
            check(GameFunctions.isPlayerPlayingAndAlive(spared), "a gun and a thrown blade are voided too");
            GameFunctions.killPlayer(spared, true, civilian, GameConstants.DeathReasons.GUN);
            check(GameFunctions.isPlayerPlayingAndAlive(spared), "a bound civilian is held like a bound killer");

            List<Identifier> passing = List.of(GameConstants.DeathReasons.POISON, SparkDlcDeathReasons.BLEED_OUT,
                    TofanaRules.DEATH_REASON_ID, GameConstants.DeathReasons.GRENADE,
                    SparkDlcDeathReasons.INCENDIARY_GRENADE, SparkDlcDeathReasons.BELL_TOLL);
            check(SparkTraitsApi.isTerminalDeathReason(SparkDlcDeathReasons.BELL_TOLL), "the Bell's toll is terminal");
            for (int i = 0; i < passing.size(); i++) {
                ServerPlayerEntity victim = victims.get(1 + i);
                GameFunctions.killPlayer(victim, true, killer, passing.get(i));
                check(!GameFunctions.isPlayerPlayingAndAlive(victim), passing.get(i) + " of a bound killer still kills");
            }
            ServerPlayerEntity forced = victims.get(7);
            GameFunctions.killPlayer(forced, true, killer, GameConstants.DeathReasons.KNIFE, true);
            check(!GameFunctions.isPlayerPlayingAndAlive(forced), "a forced kill passes");
            ServerPlayerEntity nobody = victims.get(8);
            GameFunctions.killPlayer(nobody, true, null, GameConstants.DeathReasons.FELL_OUT_OF_TRAIN);
            check(!GameFunctions.isPlayerPlayingAndAlive(nobody), "a death nobody answers for passes");
            ServerPlayerEntity fromOutside = victims.get(9);
            GameFunctions.killPlayer(fromOutside, true, outside, GameConstants.DeathReasons.KNIFE);
            check(!GameFunctions.isPlayerPlayingAndAlive(fromOutside),
                    "a victim inside dies to an attacker who stands outside");

            // The rule sees where the attacker stands when the attack lands. / 规则看的是攻击落下时攻击者所处的位置。
            killer.setPosition(stage.centre.add(0.0, 0.0, 16.0));
            DecreeDomainService.tick(stage.world);
            GameFunctions.killPlayer(spared, true, killer, GameConstants.DeathReasons.KNIFE);
            check(!GameFunctions.isPlayerPlayingAndAlive(spared), "a killer who walked out kills");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    // ---- 禁止使用枪械 / 刀具 / 物品 ----

    /** What counts as a gun and as a knife, by the item alone; every tag entry is a registered item. */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void gunsAndKnivesAreSortedByTheItem(TestContext context) {
        List<Identifier> guns = List.of(Identifier.of("wathe", "revolver"), Identifier.of("wathe", "derringer"),
                Identifier.of("noellesroles", "demon_hunter_pistol"), id("serial_pistol"), id("serial_left_pistol"),
                id("bandit_revolver"), id("savior_pistol"), id("sphinx_hao_hand_gun"), id("gun_of_benevolence"),
                id("outlaw_gun"), id("double_barrel_shotgun"), id("axmc"), id("m1903a4"), id("m16a4"), id("m32a1"),
                id("anti_tank_launcher"), id("taser"), id("shriek_gun"), id("wither_gohei"));
        List<Identifier> knives = List.of(Identifier.of("wathe", "knife"), Identifier.of("noellesroles", "poison_needle"),
                id("feather_blade"), id("ninja_knife"), id("ninja_shuriken"), id("throwing_knife"), id("swordfish"),
                id("cross_sword"), id("vendetta_knife"), id("barbarian_knife"), id("outlaw_knife"),
                id("rival_longblade"), id("ceremonial_sword"), id("blade_of_justice"), id("peachwood_sword"),
                id("savior_lightsaber"));
        List<Identifier> neither = List.of(Identifier.of("wathe", "bat"), Identifier.of("wathe", "grenade"),
                Identifier.of("wathe", "lockpick"), Identifier.of("noellesroles", "throwing_axe"), id("m67"),
                id("tactical_tomahawk"), id("fire_poker"), id("bomb_drone"), id("capture_device"), id("tomato"),
                id("apprentice_wand"), id("bandage"), Identifier.of("minecraft", "bread"));
        for (Identifier gun : guns) {
            ItemStack stack = stackOf(gun);
            check(DecreeWeapons.isGun(stack) && !DecreeWeapons.isKnife(stack), gun + " is a gun and no knife");
        }
        for (Identifier knife : knives) {
            ItemStack stack = stackOf(knife);
            check(DecreeWeapons.isKnife(stack) && !DecreeWeapons.isGun(stack), knife + " is a knife and no gun");
        }
        for (Identifier other : neither) {
            ItemStack stack = stackOf(other);
            check(!DecreeWeapons.isKnife(stack) && !DecreeWeapons.isGun(stack), other + " is neither");
        }
        check(!DecreeWeapons.isGun(ItemStack.EMPTY) && !DecreeWeapons.isKnife(ItemStack.EMPTY)
                && !DecreeWeapons.isGun(null) && !DecreeWeapons.isKnife(null), "an empty hand is neither");
        // Whatever warns the Sack Ghost as a gun is a gun here. / 凡是向布袋鬼示警为枪的，在这里都是枪。
        for (Item item : Registries.ITEM) {
            ItemStack stack = new ItemStack(item);
            check(!SackGhostThreat.isGun(stack) || DecreeWeapons.isGun(stack),
                    Registries.ITEM.getId(item) + " warns the Sack Ghost as a gun, so 禁止使用枪械 forbids it");
        }
        context.complete();
    }

    /**
     * {@code blocksWeaponAction} and the interaction guards per decree and per stack, for a killer and a civilian
     * inside (neither is the mage) and a player outside; the three decrees one after the other.
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void eachDecreeBlocksItsStacksForWhoeverStandsInside(TestContext context) {
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity mage = stage.join("wb_mage", SparkDlcRoles.decreeMage(), 0.0, 0.0, null);
            ServerPlayerEntity killer = stage.join("wb_killer", WatheRoles.KILLER, 1.0, 0.0, null);
            ServerPlayerEntity civilian = stage.join("wb_civil", WatheRoles.CIVILIAN, -1.0, 0.0, null);
            ServerPlayerEntity outside = stage.join("wb_out", WatheRoles.KILLER, 0.0, 0.0, null);
            outside.setPosition(stage.centre.add(16.0, 0.0, 0.0));
            ItemStack revolver = new ItemStack(WatheItems.REVOLVER);
            ItemStack axmc = new ItemStack(SparkDlcItems.usecRifle());
            ItemStack knife = new ItemStack(WatheItems.KNIFE);
            ItemStack thrown = stackOf(id("throwing_knife"));
            ItemStack bread = new ItemStack(Items.BREAD);
            List<ItemStack> all = List.of(revolver, axmc, knife, thrown, bread);

            for (ItemStack stack : all) {
                check(!blocked(killer, stack) && !blocked(civilian, stack), "no decree, nothing is blocked: " + stack);
            }
            record Case(Decree decree, List<ItemStack> forbidden) {
            }
            for (Case each : List.of(new Case(Decree.GUN, List.of(revolver, axmc)),
                    new Case(Decree.KNIFE, List.of(knife, thrown)), new Case(Decree.ITEM_USE, all))) {
                DecreeDomainService.cast(mage, each.decree());
                for (ServerPlayerEntity inside : List.of(mage, killer, civilian)) {
                    String who = inside.getGameProfile().getName() + " under " + each.decree();
                    for (ItemStack stack : all) {
                        boolean forbidden = each.forbidden().contains(stack);
                        check(blocked(inside, stack) == forbidden, who + ": " + stack + " blocked = " + forbidden);
                        inside.setStackInHand(Hand.MAIN_HAND, stack);
                        check((UseItemCallback.EVENT.invoker().interact(inside, stage.world, Hand.MAIN_HAND)
                                        .getResult() == ActionResult.FAIL) == forbidden,
                                who + ": using " + stack + " fails = " + forbidden);
                        check(!forbidden || UseBlockCallback.EVENT.invoker().interact(inside, stage.world,
                                Hand.MAIN_HAND, floor(stage)) == ActionResult.FAIL, who + ": no block use with " + stack);
                        check(!forbidden || UseEntityCallback.EVENT.invoker().interact(inside, stage.world,
                                Hand.MAIN_HAND, outside, null) == ActionResult.FAIL, who + ": no entity use with " + stack);
                        check(!forbidden || AttackEntityCallback.EVENT.invoker().interact(inside, stage.world,
                                Hand.MAIN_HAND, outside, null) == ActionResult.FAIL, who + ": no attack with " + stack);
                        inside.setStackInHand(Hand.MAIN_HAND, ItemStack.EMPTY);
                    }
                    check(!blocked(inside, ItemStack.EMPTY) && !SparkTraitsApi.blocksWeaponAction(inside, null)
                            && UseBlockCallback.EVENT.invoker().interact(inside, stage.world, Hand.MAIN_HAND,
                            floor(stage)) != ActionResult.FAIL, who + ": bare hands stay free");
                }
                for (ItemStack stack : all) {
                    check(!blocked(outside, stack), "outside the domain " + stack + " works under " + each.decree());
                }
                DecreeDomainService.end(mage.getUuid());
                DecreeDomainService.tick(stage.world);
            }
            for (ItemStack stack : all) {
                check(!blocked(killer, stack), "after the domains nothing is blocked: " + stack);
            }
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /**
     * The real server entries: Wathe's knife packet under 禁止使用刀具, Wathe's gun packet and the AXMC's fire packet
     * under 禁止使用枪械 are refused for a bound holder and told; the same packet works once the domain is gone.
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theWeaponPacketsAreRefusedInsideADomain(TestContext context) {
        Stage stage = new Stage(context);
        try {
            List<String> heard = new ArrayList<>();
            ServerPlayerEntity mage = stage.join("wp_mage", SparkDlcRoles.decreeMage(), 0.0, 0.0, null);
            ServerPlayerEntity killer = stage.join("wp_killer", WatheRoles.KILLER, 1.0, 0.0, heard);
            ServerPlayerEntity stabbed = stage.join("wp_stab", WatheRoles.CIVILIAN, 2.0, 0.0, null);
            ServerPlayerEntity shot = stage.join("wp_shot", WatheRoles.CIVILIAN, 2.0, 1.0, null);
            // A civilian holds the rifle: where, not who. / 步枪在平民手里：看位置，不看身份。
            ServerPlayerEntity rifleman = stage.join("wp_rifle", WatheRoles.CIVILIAN, -1.0, 0.0, null);

            // 禁止使用刀具: the knife packet. / “禁止使用刀具”：小刀数据包。
            killer.setStackInHand(Hand.MAIN_HAND, new ItemStack(WatheItems.KNIFE));
            DecreeDomainService.cast(mage, Decree.KNIFE);
            new KnifeStabPayload.Receiver().receive(new KnifeStabPayload(stabbed.getId()), new Sender(killer));
            check(GameFunctions.isPlayerPlayingAndAlive(stabbed), "the bound killer's stab is refused");
            check(!killer.getItemCooldownManager().isCoolingDown(WatheItems.KNIFE), "and costs no cooldown");
            check(heard.contains(Decrees.BLOCKED_KEY), "and the killer is told: " + heard);
            DecreeDomainService.end(mage.getUuid());
            DecreeDomainService.tick(stage.world);
            new KnifeStabPayload.Receiver().receive(new KnifeStabPayload(stabbed.getId()), new Sender(killer));
            check(!GameFunctions.isPlayerPlayingAndAlive(stabbed), "the same packet stabs once the domain is gone");

            // 禁止使用枪械: the gun packet; a knife is not a gun. / “禁止使用枪械”：枪械数据包；刀不是枪。
            killer.setStackInHand(Hand.MAIN_HAND, new ItemStack(WatheItems.REVOLVER));
            killer.getItemCooldownManager().remove(WatheItems.REVOLVER);
            DecreeDomainService.cast(mage, Decree.GUN);
            check(!blocked(killer, new ItemStack(WatheItems.KNIFE)), "禁止使用枪械 leaves the knife alone");
            new GunShootPayload.Receiver().receive(new GunShootPayload(shot.getId()), new Sender(killer));
            check(GameFunctions.isPlayerPlayingAndAlive(shot), "the bound killer's shot is refused");
            // No second notice is asked for: the line is limited to one a second. / 不再要求第二条提示：该提示每秒至多一条。
            check(!killer.getItemCooldownManager().isCoolingDown(WatheItems.REVOLVER), "and costs no cooldown");

            ItemStack rifle = new ItemStack(SparkDlcItems.usecRifle());
            rifleman.setStackInHand(Hand.MAIN_HAND, rifle);
            UsecRifleState.write(rifle, new UsecRifleState(UsecAmmoType.FMJ, null, false));
            rifleman.getItemCooldownManager().remove(rifle.getItem());
            UsecRifleFireService.fire(rifleman, new FireUsecRifleC2SPacket(rifleman.getYaw(), rifleman.getPitch()));
            check(UsecRifleState.read(rifle).chamber() == UsecAmmoType.FMJ, "the bound civilian's AXMC does not fire");

            DecreeDomainService.end(mage.getUuid());
            DecreeDomainService.tick(stage.world);
            new GunShootPayload.Receiver().receive(new GunShootPayload(shot.getId()), new Sender(killer));
            check(!GameFunctions.isPlayerPlayingAndAlive(shot), "the same packet shoots once the domain is gone");
            UsecRifleFireService.fire(rifleman, new FireUsecRifleC2SPacket(rifleman.getYaw(), rifleman.getPitch()));
            check(UsecRifleState.read(rifle).chamber() == null, "and the AXMC fires");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /**
     * A use that runs when the decree arrives ends without its release: eating under 禁止使用物品, a raised knife under
     * 禁止使用刀具; the bread under 禁止使用刀具 is left alone.
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aRunningUseEndsWhenTheDecreeArrives(TestContext context) {
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity mage = stage.join("ru_mage", SparkDlcRoles.decreeMage(), 0.0, 0.0, null);
            ServerPlayerEntity eater = stage.join("ru_eater", WatheRoles.CIVILIAN, 1.0, 0.0, null);
            ServerPlayerEntity stabber = stage.join("ru_knife", WatheRoles.KILLER, -1.0, 0.0, null);
            eater.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.BREAD));
            stabber.setStackInHand(Hand.MAIN_HAND, new ItemStack(WatheItems.KNIFE));
            eater.setCurrentHand(Hand.MAIN_HAND);
            stabber.setCurrentHand(Hand.MAIN_HAND);
            check(eater.isUsingItem() && stabber.isUsingItem(), "both uses run");
            DecreeItemUse.endRunningUse(eater);
            check(eater.isUsingItem(), "no decree, the use goes on");

            DecreeDomainService.cast(mage, Decree.KNIFE);
            DecreeItemUse.endRunningUse(eater);
            DecreeItemUse.endRunningUse(stabber);
            check(eater.isUsingItem() && !stabber.isUsingItem(), "禁止使用刀具 lowers the knife and leaves the bread");
            check(eater.getMainHandStack().isOf(Items.BREAD) && stabber.getMainHandStack().isOf(WatheItems.KNIFE),
                    "nothing is taken from a holder");
            DecreeDomainService.cast(mage, Decree.ITEM_USE);
            DecreeItemUse.endRunningUse(eater);
            check(!eater.isUsingItem() && eater.getMainHandStack().getCount() == 1, "禁止使用物品 ends the meal uneaten");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    // ---- Harness (see DecreeMageGameTest) / 测试支架（见 DecreeMageGameTest） ----

    private static boolean blocked(ServerPlayerEntity player, ItemStack stack) {
        boolean decree = DecreeItemUse.blocks(player, stack);
        check(SparkTraitsApi.blocksWeaponAction(player, stack) == decree
                        && SparkTraitsApi.blocksWeaponActionByRule(player, stack) == decree,
                "the weapon-action block answers as the decree does for " + stack);
        return decree;
    }

    private static BlockHitResult floor(Stage stage) {
        BlockPos below = BlockPos.ofFloored(stage.centre).down();
        return new BlockHitResult(stage.centre, Direction.UP, below, false);
    }

    private static Identifier id(String path) {
        return Identifier.of("sparkdlc", path);
    }

    private static ItemStack stackOf(Identifier id) {
        check(Registries.ITEM.containsId(id), id + " is a registered item");
        return new ItemStack(Registries.ITEM.get(id));
    }

    private record Sender(ServerPlayerEntity player) implements ServerPlayNetworking.Context {
        @Override
        public MinecraftServer server() {
            return player.getServer();
        }

        @Override
        public PacketSender responseSender() {
            return ServerPlayNetworking.getSender(player);
        }
    }

    /**
     * One faked running round and its cast. Everything it changes is put back in {@link #restore}.
     * 一场伪造的进行中对局及其参与者。它改动的一切都在 {@link #restore} 中恢复。
     */
    private static final class Stage {
        final ServerWorld world;
        final GameWorldComponent game;
        final Vec3d centre;
        private final Map<UUID, ServerPlayerEntity> online;
        private final List<ServerPlayerEntity> playerList;
        private final List<ServerPlayerEntity> cast = new ArrayList<>();
        private final GameWorldComponent.GameStatus statusBefore;

        Stage(TestContext context) {
            world = context.getWorld();
            game = GameWorldComponent.KEY.get(world);
            online = onlinePlayers(world);
            playerList = playerList(world);
            statusBefore = game.getGameStatus();
            centre = Vec3d.ofBottomCenter(context.getAbsolutePos(new BlockPos(4, 2, 4)));
            // See BodyDamageGameTest.Round: a test may start inside the fade of Wathe's own stop at server start.
            // 见 BodyDamageGameTest.Round：测试可能在服务器启动时 Wathe 自身停止流程的淡出期间开始。
            if (statusBefore == GameWorldComponent.GameStatus.STOPPING && game.getRoles().isEmpty()) {
                game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
            }
            check(!game.isRunning(), "no round runs when a test starts: " + statusBefore);
            check(DecreeDomainService.activeDomains().isEmpty(), "no domain is left over from another test");
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
        }

        ServerPlayerEntity join(String name, Role role, double east, double south, @Nullable List<String> heard) {
            ServerPlayerEntity player = newPlayer(world, name, heard);
            player.setPosition(centre.add(east, 0.0, south));
            game.addRole(player, role);
            cast.add(player);
            check(world.spawnEntity(player) && world.getPlayers().contains(player), name + " is in the world");
            online.put(player.getUuid(), player);
            playerList.add(player);
            check(GameFunctions.isPlayerPlayingAndAlive(player), "the faked round counts " + name + " as alive");
            return player;
        }

        void restore() {
            // Ends every domain of this world and frees its players while they are still there.
            // 在玩家仍在场时结束本世界的所有领域并解除约束。
            GameEvents.ON_FINISH_FINALIZE.invoker().onFinishFinalize(world, game);
            Box area = new Box(centre, centre).expand(24.0);
            for (ServerPlayerEntity player : cast) {
                UUID uuid = player.getUuid();
                DecreeDomainService.end(uuid);
                world.getEntitiesByClass(PlayerBodyEntity.class, area,
                        corpse -> !corpse.isRemoved() && uuid.equals(corpse.getPlayerUuid())).forEach(Entity::discard);
                online.remove(uuid, player);
                playerList.remove(player);
                game.getRoles().remove(uuid);
                game.getGameProfiles().remove(uuid);
                ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().remove(uuid);
                player.remove(Entity.RemovalReason.DISCARDED);
            }
            DecreeDomainService.tick(world);
            if (game.getGameStatus() != statusBefore) {
                game.setGameStatus(statusBefore);
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static List<ServerPlayerEntity> playerList(ServerWorld world) {
        try {
            Field field = PlayerManager.class.getDeclaredField("players");
            field.setAccessible(true);
            return (List<ServerPlayerEntity>) field.get(world.getServer().getPlayerManager());
        } catch (ReflectiveOperationException e) {
            throw new GameTestException("the player manager has no player list: " + e);
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<UUID, ServerPlayerEntity> onlinePlayers(ServerWorld world) {
        try {
            Field field = PlayerManager.class.getDeclaredField("playerMap");
            field.setAccessible(true);
            return (Map<UUID, ServerPlayerEntity>) field.get(world.getServer().getPlayerManager());
        } catch (ReflectiveOperationException e) {
            throw new GameTestException("the player manager has no player map: " + e);
        }
    }

    private static ServerPlayerEntity newPlayer(ServerWorld world, String name, @Nullable List<String> heard) {
        UUID uuid = UUID.nameUUIDFromBytes(("sparkdlc-gametest-decree-combat-" + name).getBytes(StandardCharsets.UTF_8));
        ServerPlayerEntity player = new ServerPlayerEntity(world.getServer(), world, new GameProfile(uuid, name),
                SyncedClientOptions.createDefault());
        new ListeningNetworkHandler(player, heard);
        check(player.networkHandler != null && !player.isSpectator() && !player.isCreative(),
                "a new server player is connected and in survival");
        return player;
    }

    /** Sends nothing; keeps the translation key of every chat or action-bar line. / 不发送；记下每条文本的翻译键。 */
    private static final class ListeningNetworkHandler extends ServerPlayNetworkHandler {
        private final @Nullable List<String> heard;

        ListeningNetworkHandler(ServerPlayerEntity player, @Nullable List<String> heard) {
            super(player.getServer(), new ClientConnection(NetworkSide.CLIENTBOUND), player,
                    ConnectedClientData.createDefault(player.getGameProfile(), false));
            this.heard = heard;
        }

        @Override
        public void send(Packet<?> packet, @Nullable PacketCallbacks callbacks) {
            if (heard == null) {
                return;
            }
            Text content = packet instanceof GameMessageS2CPacket message ? message.content()
                    : packet instanceof OverlayMessageS2CPacket overlay ? overlay.text() : null;
            if (content != null && content.getContent() instanceof TranslatableTextContent text) {
                heard.add(text.getKey());
            }
        }
    }

    private static void check(boolean condition, String what) {
        if (!condition) {
            throw new GameTestException(what);
        }
    }
}
