package dev.caecorthus.sparkdlc.item.apprenticewand;

import dev.caecorthus.sparkdlc.SparkDlcDataComponents;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.NbtComponent;
import net.minecraft.item.ItemStack;

/**
 * Side-neutral access to a wand stack and its state; the one place that reads and writes the component.
 * 两端通用的法杖物品与状态访问；读取与写入该组件的唯一位置。
 */
public final class ApprenticeWands {
    private static final String FIREBALL_READY_AT = "sparkdlc:fireball_ready_at";

    private ApprenticeWands() {
    }

    public static boolean isWand(ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.isOf(SparkDlcItems.apprenticeWand());
    }

    /**
     * The deadline follows the starter stack across spell and holder changes, outside the frozen wand codec.
     * 开局火球术的就绪刻跟随法杖，不随法术或持有者改变，也不改动法杖的固定编解码格式。
     */
    public static void startFireballOpeningCooldown(ItemStack stack, long now) {
        NbtComponent.set(DataComponentTypes.CUSTOM_DATA, stack,
                nbt -> nbt.putLong(FIREBALL_READY_AT, now + ApprenticeWandRules.FIREBALL_OPENING_TICKS));
    }

    public static void clearFireballOpeningCooldown(ItemStack stack) {
        NbtComponent.set(DataComponentTypes.CUSTOM_DATA, stack, nbt -> nbt.remove(FIREBALL_READY_AT));
    }

    static int openingTicksRemaining(ItemStack stack, long now) {
        if (state(stack).selectedSpell() != WandSpell.FIREBALL) {
            return 0;
        }
        long readyAt = stack.getOrDefault(DataComponentTypes.CUSTOM_DATA, NbtComponent.DEFAULT)
                .copyNbt().getLong(FIREBALL_READY_AT);
        return Math.clamp(readyAt - now, 0, ApprenticeWandRules.FIREBALL_OPENING_TICKS);
    }

    /** The wand's state; a wand without the component reads as a fresh one. / 法杖状态；缺少组件时视为新法杖。 */
    public static ApprenticeWandState state(ItemStack stack) {
        ApprenticeWandState state = stack.get(SparkDlcDataComponents.APPRENTICE_WAND);
        return state == null ? ApprenticeWandState.INITIAL : state;
    }

    public static void setState(ItemStack stack, ApprenticeWandState state) {
        stack.set(SparkDlcDataComponents.APPRENTICE_WAND, state);
    }
}
