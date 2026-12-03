package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.health.BodyDamageRules;
import dev.caecorthus.sparkdlc.health.MeleeAttackDamage;
import dev.caecorthus.sparkdlc.item.bat.WatheBat;
import dev.caecorthus.sparkdlc.item.blade.BladeRules;
import dev.caecorthus.sparkdlc.role.civilian.savior.SaviorRules;
import dev.caecorthus.sparkdlc.role.civilian.undercover.UndercoverRules;
import dev.caecorthus.sparkdlc.role.killer.bomber.drone.DroneCombatService;
import dev.caecorthus.sparkdlc.role.killer.specter.SpecterRules;
import dev.caecorthus.sparkdlc.role.witch.grandwitch.GrandWitchRules;
import dev.doctor4t.wathe.index.WatheItems;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.AttributeModifierSlot;
import net.minecraft.component.type.AttributeModifiersComponent;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.common.SyncedClientOptions;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

/**
 * The melee weapons of the damage sheet carry their body hit as vanilla's {@code generic.attack_damage}
 * ({@code health.MeleeAttackDamage}, owner 2026-12-01): each one's tooltip value is the owner's number, which is the
 * constant its hit used before, the modifier sits under vanilla's base id with the attack speed kept, and vanilla
 * itself sees the same number (owner 2026-12-01: a holder's live attribute, the Bomber's drone weapon test), also for
 * an attack made in the tick of a hotbar switch. The hits on the pool, which read these values, are covered with their old numbers by {@code MeleeBodyHitGameTest},
 * {@code KnifeBladeGameTest}, {@code BladeWeaponsGameTest}, {@code BodyHitGameTest} and
 * {@code ProjectileBodyHitGameTest}.
 * 伤害表中的近战武器以原版 {@code generic.attack_damage} 携带其部位受击（{@code health.MeleeAttackDamage}，所有者
 * 2026-12-01）：每把武器提示中的数值即所有者的数值，也就是其受击以往使用的常量；修饰位于原版基础 id 之下且保留攻速；原版本身
 * 看到的也是同一个数值（所有者 2026-12-01：持有者的实时属性、炸弹客无人机的武器判定），在快捷栏切换的同一刻发起的攻击也是如此。读取这些数值的血量池受击由 {@code MeleeBodyHitGameTest}、
 * {@code KnifeBladeGameTest}、{@code BladeWeaponsGameTest}、{@code BodyHitGameTest} 与 {@code ProjectileBodyHitGameTest}
 * 以原有数值覆盖。
 */
public final class MeleeAttackDamageGameTest implements FabricGameTest {
    /**
     * One weapon: its item, the body hit its tooltip shows (the owner's number), the attack speed its tooltip shows
     * (NaN: none), whether the drone test counts it.
     * 一把武器：物品、提示中显示的部位受击（所有者的数值）、提示中显示的攻速（NaN 表示没有）、无人机判定是否把它算作武器。
     */
    private record Weapon(String name, Item item, float bodyHit, double attackSpeed, boolean droneWeapon) {
    }

    private static List<Weapon> weapons() {
        return List.of(
                new Weapon("the Wathe knife", WatheItems.KNIFE, 0.1F, Double.NaN, true),
                new Weapon("the Kunai", SparkDlcItems.ninjaKnife(), 0.2F, Double.NaN, true),
                new Weapon("the Vendetta knife", SparkDlcItems.vendettaKnife(), 0.1F, Double.NaN, true),
                new Weapon("the Cross Sword", SparkDlcItems.crossSword(), 0.5F, Double.NaN, false),
                new Weapon("the Swordfish", SparkDlcItems.swordfish(), 0.1F, Double.NaN, false),
                new Weapon("the Wathe bat", WatheItems.BAT, 10.0F, 1.0, true),
                new Weapon("the tactical tomahawk", SparkDlcItems.tacticalTomahawk(), 9.0F,
                        UndercoverRules.TOMAHAWK_ATTACK_SPEED, true),
                new Weapon("the Peachwood Sword", SparkDlcItems.peachwoodSword(), 5.0F, 1.6, true),
                new Weapon("the Savior's lightsaber", SparkDlcItems.saviorLightsaber(), 100.0F, 1.0, true),
                new Weapon("the Ceremonial Sword", SparkDlcItems.ceremonialSword(), 15.0F,
                        GrandWitchRules.CEREMONIAL_SWORD_ATTACK_SPEED, true));
    }

    /**
     * Each tooltip value is the owner's number and the constant the weapon's hit used before (the blades' plain
     * clicks, the bat, the tomahawk, a peachwood cut, the lightsaber, a ceremonial slash), so every body hit deals what
     * it dealt; the modifier is the main hand's, under vanilla's base id (the green "When in Main Hand" line), and the
     * attack speed is kept.
     * 每个提示数值都是所有者的数值，也是该武器受击以往使用的常量（刀刃的普通左键、球棒、战术斧、桃木剑一刀、光剑、仪礼剑一斩），因此
     * 每次部位受击造成的伤害都与以往相同；修饰属于主手，位于原版基础 id 之下（绿色的“在主手时”一行），攻速保留。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void eachMeleeWeaponShowsItsBodyHitAsAttackDamage(TestContext context) {
        float[] constants = {BladeRules.KNIFE_PLAIN_DAMAGE, BladeRules.KUNAI_PLAIN_DAMAGE,
                BladeRules.VENDETTA_KNIFE_PLAIN_DAMAGE, BladeRules.CROSS_SWORD_PLAIN_DAMAGE,
                BladeRules.SWORDFISH_PLAIN_DAMAGE, WatheBat.HIT_DAMAGE, UndercoverRules.TOMAHAWK_HIT_DAMAGE,
                SpecterRules.PEACHWOOD_CUT_DAMAGE, SaviorRules.LIGHTSABER_HIT_DAMAGE,
                GrandWitchRules.CEREMONIAL_SWORD_SLASH_DAMAGE};
        List<Weapon> weapons = weapons();
        check(constants.length == weapons.size(), "one constant per weapon");
        for (int i = 0; i < weapons.size(); i++) {
            Weapon weapon = weapons.get(i);
            ItemStack stack = new ItemStack(weapon.item());
            float shown = MeleeAttackDamage.of(stack);
            check(shown == weapon.bodyHit() && shown == constants[i], weapon.name() + " shows " + weapon.bodyHit()
                    + " attack damage, its old constant " + constants[i] + ": " + shown);
            check(BodyDamageRules.fromVanilla(shown) == BodyDamageRules.fromVanilla(constants[i]),
                    weapon.name() + " deals the same body points as before");
            AttributeModifiersComponent modifiers = stack.getOrDefault(DataComponentTypes.ATTRIBUTE_MODIFIERS,
                    AttributeModifiersComponent.DEFAULT);
            EntityAttributeModifier damage = mainHand(modifiers, EntityAttributes.GENERIC_ATTACK_DAMAGE,
                    Item.BASE_ATTACK_DAMAGE_MODIFIER_ID);
            check(damage != null && damage.operation() == EntityAttributeModifier.Operation.ADD_VALUE
                            && damage.value() == (double) weapon.bodyHit() - MeleeAttackDamage.BARE_HAND,
                    weapon.name() + " carries a main-hand base attack-damage modifier of its hit minus a bare hand: "
                            + damage);
            check(modifiers.showInTooltip(), weapon.name() + " shows its attributes");
            EntityAttributeModifier speed = mainHand(modifiers, EntityAttributes.GENERIC_ATTACK_SPEED,
                    Item.BASE_ATTACK_SPEED_MODIFIER_ID);
            if (Double.isNaN(weapon.attackSpeed())) {
                check(speed == null, weapon.name() + " has no attack speed of its own: " + speed);
            } else {
                check(speed != null && Math.abs(4.0 + speed.value() - weapon.attackSpeed()) < 1.0e-6,
                        weapon.name() + " keeps its attack speed " + weapon.attackSpeed() + ": " + speed);
            }
        }
        AttributeModifiersComponent sword = new ItemStack(SparkDlcItems.ceremonialSword())
                .getOrDefault(DataComponentTypes.ATTRIBUTE_MODIFIERS, AttributeModifiersComponent.DEFAULT);
        check(sword.modifiers().size() == 3 && sword.modifiers().stream().anyMatch(entry ->
                        entry.attribute().matches(EntityAttributes.PLAYER_ENTITY_INTERACTION_RANGE)
                                && entry.modifier().value() == 2.0),
                "the Ceremonial Sword keeps its reach: " + sword.modifiers());
        check(MeleeAttackDamage.of(new ItemStack(Items.IRON_SWORD)) == 6.0F
                        && MeleeAttackDamage.of(ItemStack.EMPTY) == MeleeAttackDamage.BARE_HAND,
                "a vanilla sword reads as vanilla shows it, an empty hand as a bare hand");
        context.complete();
    }

    /**
     * Vanilla uses the same numbers (owner 2026-12-01): a holder's live attack damage with each weapon in the main hand
     * is the weapon's tooltip value, with a status effect on top as for any item (and still nothing of it in the body
     * hit, which reads the stack), and taking the weapon off leaves a bare hand. The drone weapon test reads the
     * modifier as it is, so the tomahawk and the lightsaber now break a drone; the Cross Sword and the Swordfish, whose
     * plain clicks are below a bare hand and which no other rule names, still do not.
     * 原版使用同样的数值（所有者 2026-12-01）：主手持各武器时，持有者的实时攻击伤害就是武器提示中的数值，状态效果与任何物品一样叠加
     * （部位受击读取物品堆，仍不受其影响），放下武器后恢复空手。无人机武器判定按修饰原值读取，因此战术斧与光剑如今能击毁无人机；
     * 普通左键低于空手、也没有其他规则点名的十字剑与剑鱼仍然不能。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void vanillaReadsTheAttackDamageEachWeaponShows(TestContext context) {
        ServerPlayerEntity holder = newPlayer(context, "holder");
        for (Weapon weapon : weapons()) {
            hold(holder, new ItemStack(weapon.item()));
            double live = holder.getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE);
            check(Math.abs(live - weapon.bodyHit()) < 1.0e-6, weapon.name() + " in the main hand: vanilla reads "
                    + weapon.bodyHit() + ", was " + live);
            check(DroneCombatService.isMeleeWeapon(new ItemStack(weapon.item())) == weapon.droneWeapon(),
                    weapon.name() + (weapon.droneWeapon() ? " breaks" : " does not break") + " a drone");
            hold(holder, ItemStack.EMPTY);
            check(holder.getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE) == MeleeAttackDamage.BARE_HAND,
                    "putting " + weapon.name() + " away leaves a bare hand");
        }
        holder.addStatusEffect(new StatusEffectInstance(StatusEffects.STRENGTH, 200, 0));
        hold(holder, new ItemStack(WatheItems.BAT));
        check(holder.getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE) == WatheBat.HIT_DAMAGE + 3.0
                        && MeleeAttackDamage.of(holder.getMainHandStack()) == WatheBat.HIT_DAMAGE,
                "Strength adds to vanilla's bat and changes nothing of the bat's body hit");
        holder.removeStatusEffect(StatusEffects.STRENGTH);
        hold(holder, new ItemStack(Items.IRON_SWORD));
        check(holder.getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE) == 6.0,
                "a vanilla sword is untouched");
        context.complete();
    }

    /**
     * The same-tick weapon swap: a player who held the bat through a tick (its 10 on the live attribute), then switches
     * to another item and attacks before the next tick, attacks with the item now in the hand, not with the bat. The
     * knife, the one item Wathe lets a survival player punch with, deals its 0.1, not the bat's 10. For a creative
     * player, whom Wathe lets punch with anything, a stick's punch takes a bare hand's 1 off the victim and leaves the
     * stick's attributes on the attacker; the other way round, an iron sword drawn in the same tick deals its 6.
     * Outside a round, health mode off, on vanilla health (in a round with health mode on the same amount is a vanilla
     * hit's body damage, ×10, where no rule names the hit).
     * 同一刻内换武器：主手持球棒度过一刻（实时属性上是它的 10）的玩家在下一刻之前换成另一件物品并攻击，用的是此刻手中的物品而不是
     * 球棒。小刀（Wathe 允许生存模式玩家用来出拳的唯一物品）造成它的 0.1，而不是球棒的 10。对于 Wathe 允许持任何物品出拳的创造模式
     * 玩家，木棍的一拳从受害者身上扣去空手的 1，之后攻击者身上是木棍的属性；反过来，同一刻内拔出的铁剑造成它的 6。在对局之外、
     * 血量模式关闭，作用于原版血量（对局中开启血量模式时，没有规则点名的原版受击以同一数值 ×10 作为部位伤害）。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void anAttackInTheTickOfAHotbarSwitchUsesTheItemNowHeld(TestContext context) {
        ServerPlayerEntity attacker = newPlayer(context, "swapper");
        ServerPlayerEntity victim = newPlayer(context, "swapped");
        endJoinProtection(victim);
        boolean pvpBefore = context.getWorld().getServer().isPvpEnabled();
        context.getWorld().getServer().setPvpEnabled(true);
        try {
            hold(attacker, new ItemStack(WatheItems.BAT));
            check(attacker.getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE) == WatheBat.HIT_DAMAGE,
                    "the bat's 10 is on the live attribute after a tick");
            attacker.setStackInHand(Hand.MAIN_HAND, new ItemStack(WatheItems.KNIFE));
            check(attacker.getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE) == WatheBat.HIT_DAMAGE,
                    "before the attack, without a tick, the live attribute still carries the bat");
            float lost = punch(attacker, victim);
            check(Math.abs(lost - BladeRules.KNIFE_PLAIN_DAMAGE) < 1.0e-6,
                    "the knife's click deals its 0.1, not the bat's 10: " + lost);

            attacker.changeGameMode(GameMode.CREATIVE);
            hold(attacker, new ItemStack(WatheItems.BAT));
            check(attacker.getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE) == WatheBat.HIT_DAMAGE,
                    "the bat's 10 is back on the live attribute after a tick");
            attacker.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.STICK));
            lost = punch(attacker, victim);
            check(lost == MeleeAttackDamage.BARE_HAND, "the stick's punch deals a bare hand's 1, not the bat's 10: "
                    + lost);
            check(attacker.getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE) == MeleeAttackDamage.BARE_HAND,
                    "the attack put the stick's attributes on the attacker");

            attacker.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
            lost = punch(attacker, victim);
            check(lost == 6.0F, "an iron sword drawn in the same tick deals its 6: " + lost);
        } finally {
            context.getWorld().getServer().setPvpEnabled(pvpBefore);
        }
        context.complete();
    }

    /**
     * A fully charged, non-critical attack of {@code attacker} on a whole {@code victim} out of its hurt cooldown, and
     * the vanilla health it took. / {@code attacker} 对满血且不在受击冷却中的 {@code victim} 发起的一次满蓄力、非暴击攻击，以及它
     * 扣去的原版血量。
     */
    private static float punch(ServerPlayerEntity attacker, ServerPlayerEntity victim) {
        victim.setHealth(victim.getMaxHealth());
        victim.timeUntilRegen = 0;
        attacker.fallDistance = 0.0F;
        charge(attacker);
        attacker.attack(victim);
        return victim.getMaxHealth() - victim.getHealth();
    }

    /** Fills the attacker's attack charge. / 蓄满攻击者的攻击蓄力。 */
    private static void charge(ServerPlayerEntity player) {
        try {
            Field ticks = LivingEntity.class.getDeclaredField("lastAttackedTicks");
            ticks.setAccessible(true);
            ticks.setInt(player, 100);
        } catch (ReflectiveOperationException failure) {
            throw new GameTestException("cannot charge the attack of the test player: " + failure);
        }
    }

    /** Ends vanilla's join protection of a new player. / 结束新玩家的原版加入保护。 */
    private static void endJoinProtection(ServerPlayerEntity player) {
        try {
            Field ticks = ServerPlayerEntity.class.getDeclaredField("joinInvulnerabilityTicks");
            ticks.setAccessible(true);
            ticks.setInt(player, 0);
        } catch (ReflectiveOperationException failure) {
            throw new GameTestException("cannot end the join protection of the test player: " + failure);
        }
    }

    private static @Nullable EntityAttributeModifier mainHand(AttributeModifiersComponent modifiers,
                                                              RegistryEntry<EntityAttribute> attribute, Identifier id) {
        for (AttributeModifiersComponent.Entry entry : modifiers.modifiers()) {
            if (entry.matches(attribute, id) && entry.slot() == AttributeModifierSlot.MAINHAND) {
                return entry.modifier();
            }
        }
        return null;
    }

    /**
     * Puts {@code stack} in the main hand and runs one player tick, in which vanilla applies the equipment change to
     * the live attributes ({@code LivingEntity.getEquipmentChanges}).
     * 把 {@code stack} 放入主手并运行一个玩家刻，原版在其中把装备变化应用到实时属性（{@code LivingEntity.getEquipmentChanges}）。
     */
    private static void hold(ServerPlayerEntity holder, ItemStack stack) {
        holder.setStackInHand(Hand.MAIN_HAND, stack);
        holder.playerTick();
    }

    /** A connected survival player standing in the structure. / 站在测试结构中、已连接的生存模式玩家。 */
    private static ServerPlayerEntity newPlayer(TestContext context, String name) {
        ServerWorld world = context.getWorld();
        UUID uuid = UUID.nameUUIDFromBytes(("sparkdlc-gametest-melee-attack-" + name).getBytes(StandardCharsets.UTF_8));
        ServerPlayerEntity player = new ServerPlayerEntity(world.getServer(), world, new GameProfile(uuid, name),
                SyncedClientOptions.createDefault());
        new SilentNetworkHandler(player);
        player.setPosition(Vec3d.ofBottomCenter(context.getAbsolutePos(new BlockPos(1, 2, 1))));
        check(!player.isSpectator() && !player.isCreative(), "a new server player is in survival");
        return player;
    }

    /** Sends nothing; its superclass makes it the player's handler. / 不发送任何数据；其父类会把它设为该玩家的处理器。 */
    private static final class SilentNetworkHandler extends net.minecraft.server.network.ServerPlayNetworkHandler {
        SilentNetworkHandler(ServerPlayerEntity player) {
            super(player.getServer(), new net.minecraft.network.ClientConnection(
                    net.minecraft.network.NetworkSide.CLIENTBOUND), player,
                    net.minecraft.server.network.ConnectedClientData.createDefault(player.getGameProfile(), false));
        }

        @Override
        public void send(net.minecraft.network.packet.Packet<?> packet,
                         @Nullable net.minecraft.network.PacketCallbacks callbacks) {
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new GameTestException(message);
        }
    }
}
