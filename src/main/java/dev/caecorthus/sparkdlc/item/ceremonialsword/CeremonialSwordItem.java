package dev.caecorthus.sparkdlc.item.ceremonialsword;

import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.health.MeleeAttackDamage;
import dev.caecorthus.sparkdlc.role.witch.grandwitch.GrandWitchRules;
import net.minecraft.component.type.AttributeModifierSlot;
import net.minecraft.component.type.AttributeModifiersComponent;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;
import org.jetbrains.annotations.NotNull;

public class CeremonialSwordItem extends Item {
    public static final int DASH_COOLDOWN_TICKS = 100;
    private static final net.minecraft.util.Identifier MOVEMENT_SPEED_MODIFIER_ID =
            SparkDLC.id("ceremonial_sword_movement_speed");
    private static final net.minecraft.util.Identifier ATTACK_RANGE_MODIFIER_ID =
            SparkDLC.id("ceremonial_sword_attack_range");
    /**
     * The attack damage vanilla's own attack reads with the sword now, 16: the number the sword was first meant to
     * have. It is not what vanilla read before the attribute became the body hit (2026-12-01): the modifier then was
     * 13 ({@code (int) (16 - 1 - 2)}, the 2 being the iron material's bonus, which only {@code SwordItem} adds and
     * this plain {@code Item} never got), so the live value was 1 + 13 = 14. The attribute itself holds the slash on
     * the body-health pool ({@link GrandWitchRules#CEREMONIAL_SWORD_SLASH_DAMAGE}); every sword attack is answered by
     * {@code CeremonialSwordCombatService} before vanilla's attack, so neither 14 nor 16 ever dealt anything.
     * 原版自身攻击如今持该剑时读取的攻击伤害，16：即这把剑最初想要的数值。它并不是属性改为代表部位受击（2026-12-01）之前原版所
     * 读到的值：当时的修饰是 13（{@code (int) (16 - 1 - 2)}，其中的 2 是铁材料的加成，只由 {@code SwordItem} 加上，而这个普通的
     * {@code Item} 从未得到），因此实时值为 1 + 13 = 14。属性本身保存的是部位血量池上的一斩
     * （{@link GrandWitchRules#CEREMONIAL_SWORD_SLASH_DAMAGE}）；每一次剑击都在原版攻击之前由 {@code CeremonialSwordCombatService}
     * 作答，因此 14 与 16 都从未造成过任何伤害。
     */
    public static final float VANILLA_ATTACK_DAMAGE = 16.0F;

    public static Settings createSettings() {
        return new Settings()
                .maxCount(1)
                .attributeModifiers(createAttributeModifiers());
    }

    public static AttributeModifiersComponent createAttributeModifiers() {
        // Combat attributes apply only to main-hand attacks; movement is reconciled across both hands.
        // 战斗属性仅用于主手攻击；移速单独汇总主副手持有状态。
        // Entity reach is shared by client targeting and server validation; block reach stays unchanged.
        // 实体距离同时用于客户端选中与服务端校验；方块交互距离保持不变。
        // The attack damage is the slash on the body-health pool, read from the stack (MeleeAttackDamage).
        // 攻击伤害即部位血量池上的一斩，从物品堆读取（MeleeAttackDamage）。
        return MeleeAttackDamage.withAttackDamage(AttributeModifiersComponent.builder()
                .add(
                        EntityAttributes.GENERIC_ATTACK_SPEED,
                        new EntityAttributeModifier(
                                BASE_ATTACK_SPEED_MODIFIER_ID,
                                GrandWitchRules.CEREMONIAL_SWORD_ATTACK_SPEED - 4.0,
                                EntityAttributeModifier.Operation.ADD_VALUE
                        ),
                        AttributeModifierSlot.MAINHAND
                )
                .add(
                        EntityAttributes.PLAYER_ENTITY_INTERACTION_RANGE,
                        new EntityAttributeModifier(
                                ATTACK_RANGE_MODIFIER_ID,
                                2.0,
                                EntityAttributeModifier.Operation.ADD_VALUE
                        ),
                        AttributeModifierSlot.MAINHAND
                )
                .build(), GrandWitchRules.CEREMONIAL_SWORD_SLASH_DAMAGE);
    }

    /** One player-owned modifier survives hand swaps without stacking or removing the other hand's bonus.
     * 玩家仅持有一个移速修饰器，换手或放下一把剑不会叠加或误删另一只手的加成。 */
    public static void updateMovementSpeed(PlayerEntity player) {
        var movement = player.getAttributeInstance(EntityAttributes.GENERIC_MOVEMENT_SPEED);
        if (movement == null) {
            return;
        }
        boolean holding = player.getMainHandStack().getItem() instanceof CeremonialSwordItem
                || player.getOffHandStack().getItem() instanceof CeremonialSwordItem;
        if (holding && !movement.hasModifier(MOVEMENT_SPEED_MODIFIER_ID)) {
            movement.addTemporaryModifier(new EntityAttributeModifier(
                    MOVEMENT_SPEED_MODIFIER_ID,
                    GrandWitchRules.CEREMONIAL_SWORD_MOVEMENT_SPEED_BONUS,
                    EntityAttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        } else if (!holding) {
            movement.removeModifier(MOVEMENT_SPEED_MODIFIER_ID);
        }
    }

    public CeremonialSwordItem(Settings settings) {
        super(settings);
        MeleeAttackDamage.keepVanillaAttack(this, VANILLA_ATTACK_DAMAGE);
    }

    public static boolean shouldStartDash(
            boolean serverPlayer,
            boolean alive,
            boolean spectator,
            boolean itemCoolingDown
    ) {
        return serverPlayer
                && alive
                && !spectator
                && !itemCoolingDown;
    }

    @Override
    public TypedActionResult<ItemStack> use(@NotNull World world, @NotNull PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (SparkTraitsApi.blocksWeaponAction(user, stack)) {
            return TypedActionResult.fail(stack);
        }
        if (world.isClient) {
            return TypedActionResult.success(stack);
        }
        if (!(user instanceof ServerPlayerEntity player) || !shouldStartDash(
                true,
                player.isAlive(),
                player.isSpectator(),
                player.getItemCooldownManager().isCoolingDown(this)
        )) {
            return TypedActionResult.fail(stack);
        }

        CeremonialSwordDashService.start(player);
        player.getItemCooldownManager().set(this, DASH_COOLDOWN_TICKS);
        return TypedActionResult.consume(stack);
    }
}
