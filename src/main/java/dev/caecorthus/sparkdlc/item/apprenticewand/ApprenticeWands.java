package dev.caecorthus.sparkdlc.item.apprenticewand;

import dev.caecorthus.sparkdlc.SparkDlcDataComponents;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import net.minecraft.item.ItemStack;

/**
 * Side-neutral access to a wand stack and its state; the one place that reads and writes the component.
 * 两端通用的法杖物品与状态访问；读取与写入该组件的唯一位置。
 */
public final class ApprenticeWands {
    private ApprenticeWands() {
    }

    public static boolean isWand(ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.isOf(SparkDlcItems.apprenticeWand());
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
