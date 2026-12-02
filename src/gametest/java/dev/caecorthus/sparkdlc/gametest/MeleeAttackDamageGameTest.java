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
import org.jetbrains.annotations.Nullable;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

/**
 * The melee weapons of the damage sheet carry their body hit as vanilla's {@code generic.attack_damage}
 * ({@code health.MeleeAttackDamage}, owner 2026-12-01): each one's tooltip value is the owner's number, which is the
 * constant its hit used before, the modifier sits under vanilla's base id with the attack speed kept, and vanilla
 * itself (a holder's live attribute, the Bomber's drone weapon test) sees the attack damage the weapon is registered
 * with instead: what it always saw, except for the Ceremonial Sword, whose live value was 14 and is 16 now. The hits
 * on the pool, which read these values, are covered with their old numbers by {@code MeleeBodyHitGameTest},
 * {@code KnifeBladeGameTest}, {@code BladeWeaponsGameTest}, {@code BodyHitGameTest} and
 * {@code ProjectileBodyHitGameTest}; that a hit reads the stack and not a constant, by a patched knife in
 * {@code KnifeBladeGameTest.aPlainKnifeClickReadsTheAttackDamageOfItsStack} and a patched bat in
 * {@code MeleeBodyHitGameTest.aBatSwingReadsTheAttackDamageOfItsStack}.
 * 伤害表中的近战武器以原版 {@code generic.attack_damage} 携带其部位受击（{@code health.MeleeAttackDamage}，所有者
 * 2026-12-01）：每把武器提示中的数值即所有者的数值，也就是其受击以往使用的常量；修饰位于原版基础 id 之下且保留攻速；原版本身
 * （持有者的实时属性、炸弹客无人机的武器判定）看到的则是武器登记时附带的攻击伤害：与以往一致，唯独仪礼剑的实时值以前是 14、
 * 如今是 16。读取这些数值的血量池受击由 {@code MeleeBodyHitGameTest}、
 * {@code KnifeBladeGameTest}、{@code BladeWeaponsGameTest}、{@code BodyHitGameTest} 与 {@code ProjectileBodyHitGameTest}
 * 以原有数值覆盖；受击读取的是物品堆而非常量，则由 {@code KnifeBladeGameTest.aPlainKnifeClickReadsTheAttackDamageOfItsStack}
 * 中被改写的小刀与 {@code MeleeBodyHitGameTest.aBatSwingReadsTheAttackDamageOfItsStack} 中被改写的球棒覆盖。
 */
public final class MeleeAttackDamageGameTest implements FabricGameTest {
    /**
     * One weapon: its item, the body hit its tooltip shows (the owner's number), the attack damage it is registered
     * with for vanilla's own attack ({@code MeleeAttackDamage.keepVanillaAttack}; what vanilla always read with it,
     * except the Ceremonial Sword's 16, which was 14), the attack speed its tooltip shows (NaN: none), whether the
     * drone test counts it.
     * 一把武器：物品、提示中显示的部位受击（所有者的数值）、为原版自身攻击登记的攻击伤害
     * （{@code MeleeAttackDamage.keepVanillaAttack}；即原版一直以来持它读取的值，唯独仪礼剑的 16 以前是 14）、提示中显示的攻速
     * （NaN 表示没有）、无人机判定是否把它算作武器。
     */
    private record Weapon(String name, Item item, float bodyHit, float vanillaDamage, double attackSpeed,
                          boolean droneWeapon) {
    }

    private static List<Weapon> weapons() {
        return List.of(
                new Weapon("the Wathe knife", WatheItems.KNIFE, 0.1F, 1.0F, Double.NaN, true),
                new Weapon("the Kunai", SparkDlcItems.ninjaKnife(), 0.2F, 1.0F, Double.NaN, true),
                new Weapon("the Vendetta knife", SparkDlcItems.vendettaKnife(), 0.1F, 1.0F, Double.NaN, true),
                new Weapon("the Cross Sword", SparkDlcItems.crossSword(), 0.5F, 1.0F, Double.NaN, false),
                new Weapon("the Swordfish", SparkDlcItems.swordfish(), 0.1F, 1.0F, Double.NaN, false),
                new Weapon("the Wathe bat", WatheItems.BAT, 10.0F, 1.0F, 1.0, true),
                new Weapon("the tactical tomahawk", SparkDlcItems.tacticalTomahawk(), 9.0F, 1.0F,
                        UndercoverRules.TOMAHAWK_ATTACK_SPEED, false),
                new Weapon("the Peachwood Sword", SparkDlcItems.peachwoodSword(), 5.0F, 4.0F, 1.6, true),
                new Weapon("the Savior's lightsaber", SparkDlcItems.saviorLightsaber(), 100.0F, 1.0F, 1.0, false),
                new Weapon("the Ceremonial Sword", SparkDlcItems.ceremonialSword(), 15.0F, 16.0F,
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
            // What vanilla is shown of that modifier: the one of the registered attack damage, none for a bare hand.
            // 原版所见的该修饰：对应登记的攻击伤害，空手时没有。
            EntityAttributeModifier seen = damage == null ? null
                    : MeleeAttackDamage.vanillaSide(stack, EntityAttributes.GENERIC_ATTACK_DAMAGE, damage);
            double vanillaReads = MeleeAttackDamage.BARE_HAND + (seen == null ? 0.0 : seen.value());
            check(seen != damage && vanillaReads == weapon.vanillaDamage(), weapon.name()
                    + " is a registered weapon whose vanilla attack reads " + weapon.vanillaDamage() + ": "
                    + vanillaReads);
        }
        AttributeModifiersComponent sword = new ItemStack(SparkDlcItems.ceremonialSword())
                .getOrDefault(DataComponentTypes.ATTRIBUTE_MODIFIERS, AttributeModifiersComponent.DEFAULT);
        check(sword.modifiers().size() == 3 && sword.modifiers().stream().anyMatch(entry ->
                        entry.attribute().matches(EntityAttributes.PLAYER_ENTITY_INTERACTION_RANGE)
                                && entry.modifier().value() == 2.0),
                "the Ceremonial Sword keeps its reach: " + sword.modifiers());
        ItemStack ironSword = new ItemStack(Items.IRON_SWORD);
        EntityAttributeModifier ironDamage = mainHand(ironSword.getOrDefault(DataComponentTypes.ATTRIBUTE_MODIFIERS,
                AttributeModifiersComponent.DEFAULT), EntityAttributes.GENERIC_ATTACK_DAMAGE,
                Item.BASE_ATTACK_DAMAGE_MODIFIER_ID);
        check(MeleeAttackDamage.of(ironSword) == 6.0F
                        && MeleeAttackDamage.of(ItemStack.EMPTY) == MeleeAttackDamage.BARE_HAND
                        && ironDamage != null && MeleeAttackDamage.vanillaSide(ironSword,
                        EntityAttributes.GENERIC_ATTACK_DAMAGE, ironDamage) == ironDamage,
                "a vanilla sword reads as vanilla shows it, an empty hand as a bare hand, and the sword is no "
                        + "registered weapon: vanilla sees its own modifier");
        context.complete();
    }

    /**
     * Vanilla does not use the new numbers: a holder's live attack damage with each weapon in the main hand is the one
     * the weapon is registered with. For all but one that is what vanilla always read with it (a bare hand, the
     * Peachwood Sword's 4); the Ceremonial Sword's is 16 now where it was 14 (its old modifier was 13 on a plain
     * item), which changes no hit, since the sword's own handler answers every attack. A status effect comes on top as
     * before, and taking the weapon off leaves a bare hand; a stack that is no registered weapon is untouched. The
     * drone weapon test counts each weapon as it did.
     * 原版不使用新的数值：主手持各武器时，持有者的实时攻击伤害就是该武器登记时附带的值。除一把之外，这都是原版一直以来持它读取的值
     * （空手、桃木剑的 4）；仪礼剑如今是 16，而以前是 14（其旧修饰是普通物品上的 13），这不改变任何一击，因为每一次攻击都由该剑
     * 自己的处理器作答。状态效果照旧叠加，放下武器后恢复空手；不是已登记武器的物品堆不受影响。无人机武器判定对每把武器的认定与
     * 以往相同。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void vanillaKeepsTheAttackDamageItAlwaysRead(TestContext context) {
        ServerPlayerEntity holder = newPlayer(context, "holder");
        for (Weapon weapon : weapons()) {
            hold(holder, new ItemStack(weapon.item()));
            double live = holder.getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE);
            check(live == weapon.vanillaDamage(), weapon.name() + " in the main hand: vanilla reads its registered "
                    + weapon.vanillaDamage() + ", was " + live);
            check(DroneCombatService.isMeleeWeapon(new ItemStack(weapon.item())) == weapon.droneWeapon(),
                    weapon.name() + (weapon.droneWeapon() ? " breaks" : " does not break") + " a drone, as before");
            hold(holder, ItemStack.EMPTY);
            check(holder.getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE) == MeleeAttackDamage.BARE_HAND,
                    "putting " + weapon.name() + " away leaves a bare hand");
        }
        holder.addStatusEffect(new StatusEffectInstance(StatusEffects.STRENGTH, 200, 0));
        hold(holder, new ItemStack(WatheItems.BAT));
        check(holder.getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE) == 4.0
                        && MeleeAttackDamage.of(holder.getMainHandStack()) == WatheBat.HIT_DAMAGE,
                "Strength adds to vanilla's bat as before and changes nothing of the bat's body hit");
        holder.removeStatusEffect(StatusEffects.STRENGTH);
        hold(holder, new ItemStack(Items.IRON_SWORD));
        check(holder.getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE) == 6.0,
                "a vanilla sword is untouched");
        context.complete();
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
