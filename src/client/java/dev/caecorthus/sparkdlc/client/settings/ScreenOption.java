package dev.caecorthus.sparkdlc.client.settings;

import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
import org.jetbrains.annotations.Nullable;

/**
 * A row whose value is edited on a screen of its own: clicking it (or Enter) opens that screen over the settings,
 * which comes back when it closes. The value still takes part in Undo and "Reset page" like any other row, so
 * {@code T} must compare by value ({@code equals}), not by identity.
 * 值在单独界面中编辑的行：点击（或回车）在设置之上打开该界面，关闭后回到设置。该值与其他行一样参与「撤销」和「恢复本页
 * 默认」，因此 T 必须按值比较（equals），而不是按对象身份。
 */
public final class ScreenOption<T> extends SettingsOption {
    private final Supplier<T> getter;
    private final Consumer<T> setter;
    private final T defaultValue;
    private final Function<T, Text> names;
    private final Text defaultName;
    private final Function<Screen, Screen> editor;

    /**
     * @param names       the value shown on the row / 行上显示的值
     * @param defaultName the default, in the description panel / 说明面板中的默认值
     * @param editor      builds the editing screen; its argument is the screen to go back to / 构建编辑界面，参数为返回的界面
     */
    public ScreenOption(String id, Text label, Text description, @Nullable Text source, SettingsStore store,
                        Supplier<T> getter, Consumer<T> setter, T defaultValue, Function<T, Text> names,
                        Text defaultName, Function<Screen, Screen> editor) {
        super(id, label, description, source, store);
        this.getter = Objects.requireNonNull(getter);
        this.setter = Objects.requireNonNull(setter);
        this.defaultValue = Objects.requireNonNull(defaultValue);
        this.names = Objects.requireNonNull(names);
        this.defaultName = Objects.requireNonNull(defaultName);
        this.editor = Objects.requireNonNull(editor);
    }

    /** Opens the editing screen over {@code parent}. 在 parent 之上打开编辑界面。 */
    public void open(Screen parent) {
        MinecraftClient.getInstance().setScreen(editor.apply(parent));
    }

    @Override
    public Object capture() {
        return getter.get();
    }

    @Override
    @SuppressWarnings("unchecked")
    public void restore(Object captured) {
        setter.accept((T) captured);
    }

    @Override
    public void resetToDefault() {
        setter.accept(defaultValue);
    }

    @Override
    public boolean isDefault() {
        return defaultValue.equals(getter.get());
    }

    @Override
    public Text valueText() {
        return names.apply(getter.get());
    }

    @Override
    public Text defaultValueText() {
        return defaultName;
    }
}
