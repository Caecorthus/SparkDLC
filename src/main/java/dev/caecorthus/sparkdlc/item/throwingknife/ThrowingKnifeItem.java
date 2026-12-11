/*
 * Derived from StarRailExpress ThrowingKnife at commit 398b503c46e278a11b310343c47264121cebacea (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.item.throwingknife;

import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.CustomModelDataComponent;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.UseAction;
import net.minecraft.world.World;

import java.util.List;

/**
 * The Throwing Knife (飞刀, owner 2026-12-08), sold in the Maid Sakuya's shop and usable by whoever holds it. Raise it
 * (use key) and let go after {@link ThrowingKnifeRules#MIN_CHARGE_TICKS}, or press the drop key with it in the main
 * hand ({@code mixin/item/throwingknife/ServerPlayNetworkHandlerThrowingKnifeDropMixin}): either way the knife leaves the
 * hand as a {@link dev.caecorthus.sparkdlc.entity.ThrowingKnifeEntity} ({@link ThrowingKnifeThrows}). One per stack,
 * no cooldown (StarRailExpress dropped it so that several knives can be thrown inside one time stop).
 * Unlike StarRailExpress's knife, which extended its Wathe-like knife and stabbed a target within reach on release,
 * this one only throws: a target that close is hit by the knife on its first tick anyway.
 * 飞刀（所有者 2026-12-08），在女仆长咲夜的商店出售，谁持有谁能用。举起（使用键）并在 {@link ThrowingKnifeRules#MIN_CHARGE_TICKS}
 * 之后松手，或在主手持刀时按丢弃键（{@code mixin/item/throwingknife/ServerPlayNetworkHandlerThrowingKnifeDropMixin}）：两种方式都让
 * 飞刀作为 {@link dev.caecorthus.sparkdlc.entity.ThrowingKnifeEntity} 离手（{@link ThrowingKnifeThrows}）。每组一把，没有冷却
 * （StarRailExpress 去掉了冷却，以便在一次时停中扔出多把飞刀）。StarRailExpress 的飞刀继承其类 Wathe 小刀，松手时会刺向近身目标；
 * 这里只投掷：那么近的目标反正会在飞刀的第一刻被命中。
 */
public class ThrowingKnifeItem extends Item {
    public ThrowingKnifeItem(Settings settings) {
        super(settings);
    }

    public static Settings createSettings() {
        return new Settings().maxCount(1);
    }

    /**
     * The custom model data of the Maid Sakuya's look, StarRailExpress's {@code CustomModelData(1)}: the item model's
     * override draws {@code throwing_knife_sakuya} for it, a knife without it draws the plain knife (StarRailExpress's
     * two textures). A look only: no rule reads it, and the thrown knife's item sprite is not drawn in flight.
     * 女仆长咲夜外观的自定义模型数据，即 StarRailExpress 的 {@code CustomModelData(1)}：物品模型的 override 为它绘制
     * {@code throwing_knife_sakuya}，没有它的飞刀绘制普通飞刀（StarRailExpress 的两张贴图）。仅是外观：没有规则读取它，
     * 飞行中也不绘制飞刀的物品图片。
     */
    public static final int SAKUYA_MODEL_DATA = 1;

    /** {@code stack} with the Maid Sakuya's look. / 带女仆长咲夜外观的 {@code stack}。 */
    public static ItemStack withSakuyaLook(ItemStack stack) {
        stack.set(DataComponentTypes.CUSTOM_MODEL_DATA, new CustomModelDataComponent(SAKUYA_MODEL_DATA));
        return stack;
    }

    /**
     * Raises the knife only when a release could throw it, so nobody charges a knife that will not fly.
     * 只有松手能投出时才举起飞刀，不会让人为一把飞不出去的刀蓄力。
     */
    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (!ThrowingKnifeRules.mayThrow(user, stack)) {
            return TypedActionResult.fail(stack);
        }
        user.setCurrentHand(hand);
        return TypedActionResult.consume(stack);
    }

    /**
     * Server: a release after the charge throws. Vanilla's release reaches the server by itself (the
     * {@code RELEASE_USE_ITEM} action), so no packet of the mod's is needed for this path.
     * 服务端：蓄满后松手即投出。原版松手会自行抵达服务端（{@code RELEASE_USE_ITEM} 动作），此途径无需本模组的数据包。
     */
    @Override
    public void onStoppedUsing(ItemStack stack, World world, LivingEntity user, int remainingUseTicks) {
        if (world.isClient() || !(user instanceof ServerPlayerEntity thrower)
                || !ThrowingKnifeRules.charged(getMaxUseTime(stack, user) - remainingUseTicks)) {
            return;
        }
        ThrowingKnifeThrows.throwKnife(thrower, stack, thrower.getActiveHand());
    }

    @Override
    public UseAction getUseAction(ItemStack stack) {
        return UseAction.SPEAR;
    }

    @Override
    public int getMaxUseTime(ItemStack stack, LivingEntity user) {
        return ThrowingKnifeRules.MAX_USE_TICKS;
    }

    @Override
    public boolean postHit(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        return false;
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
        tooltip.add(Text.translatable("item.sparkdlc.throwing_knife.desc").formatted(Formatting.GRAY));
    }
}
