/*
 * Derived from StarRailExpress ShisiyeItem at commit 398b503c46e278a11b310343c47264121cebacea (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.item.shisiye;

import dev.doctor4t.wathe.item.CocktailItem;
import net.minecraft.component.type.FoodComponents;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.world.World;

import java.util.List;

/**
 * 十四夜 (Shisiye, owner 2026-12-08: "饮用后获得速度10，持续20s"), the Maid Sakuya's shop drink. A Wathe
 * {@code CocktailItem} with Wathe's own cocktail settings (one per stack, the honey bottle's food values), so drinking it
 * empties the glass and counts as a drink everywhere a cocktail does (the drink task, mood, the consume record); on top
 * of that whoever drinks it gets Speed X ({@link #SPEED_AMPLIFIER}) for 20 s. Nothing reads the drinker's role.
 * 十四夜（所有者 2026-12-08：“饮用后获得速度10，持续20s”），女仆长咲夜商店里的饮品。它是 Wathe 的 {@code CocktailItem}，使用 Wathe
 * 自家鸡尾酒的设置（每组一个、蜂蜜瓶的食物数值），因此喝完即空杯，并在一切认鸡尾酒的地方都算作饮品（饮酒任务、心情、饮食记录）；
 * 此外谁喝下它，谁就获得 20 秒速度 X（{@link #SPEED_AMPLIFIER}）。不读取饮用者的职业。
 */
public class ShisiyeItem extends CocktailItem {
    /** Speed X: amplifier 9. / 速度 X：效果等级参数 9。 */
    public static final int SPEED_AMPLIFIER = 9;
    public static final int SPEED_TICKS = 20 * 20;

    public ShisiyeItem(Item.Settings settings) {
        super(settings);
    }

    public static Item.Settings createSettings() {
        return new Item.Settings().maxCount(1).food(FoodComponents.HONEY_BOTTLE);
    }

    @Override
    public ItemStack finishUsing(ItemStack stack, World world, LivingEntity user) {
        ItemStack left = super.finishUsing(stack, world, user);
        if (user instanceof ServerPlayerEntity) {
            user.addStatusEffect(new StatusEffectInstance(StatusEffects.SPEED, SPEED_TICKS, SPEED_AMPLIFIER,
                    false, true, true));
        }
        return left;
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
        tooltip.add(Text.translatable("item.sparkdlc.shisiye.desc").formatted(Formatting.GRAY));
    }
}
