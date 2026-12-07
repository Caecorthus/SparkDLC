package dev.caecorthus.sparkdlc.client.mixin.guidebook;

import net.minecraft.client.gui.screen.recipebook.RecipeBookWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * The recipe book's search field, so the guide key can tell that the player is typing a recipe search. The inventory's
 * focused element is the whole recipe book, never the field, so the screen's focus alone cannot say so.
 * 配方书的搜索框，让指南键能判断玩家是否正在输入配方搜索。背包界面的焦点元素是整个配方书而不是搜索框，
 * 单看界面焦点无法判断。
 */
@Mixin(RecipeBookWidget.class)
public interface RecipeBookWidgetAccessor {
    @Accessor("searchField")
    TextFieldWidget sparkdlc$searchField();
}
