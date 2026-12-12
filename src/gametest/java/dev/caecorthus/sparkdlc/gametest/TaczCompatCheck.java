package dev.caecorthus.sparkdlc.gametest;

import dev.caecorthus.sparkdlc.client.compat.tacz.TaczSharedKeys;
import dev.caecorthus.sparkdlc.client.compat.tacz.TaczThermalSceneVertices;
import dev.caecorthus.sparkdlc.client.input.combo.KeyCombos;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.option.ControlsListWidget;
import net.minecraft.client.gui.screen.option.KeybindsScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.BufferAllocator;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The TACZ Refabricated part of the client audit. It only runs when TACZ is on the audit's runtime (a yarn-named copy
 * on {@code localRuntime}; Loom cannot remap its jar); without it the audit says so and goes on. With TACZ's default
 * keys it presses the keys TACZ shares the way the mouse and keyboard handlers do and checks that every binding on
 * them is held and clicked once, that the unload and config keys are the key combinations Alt+R and Alt+T and are
 * shown as such, that a plain R is refused to the unload key and given to the reload key and Alt+R the other way
 * round, and that the hooks into TACZ's press dispatch, into its local crawl (no prone position on a static rope)
 * and into its refit screen (the attachment list of a team fight refit) were merged into their classes, and that the
 * wrap of the thermal scope's vertex pair is in TACZ's {@code ThermalBuffers}. One check needs no TACZ and always
 * runs: the scene half the mod puts into that pair ({@code TaczThermalSceneVertices}) goes on writing after its
 * buffer was drawn in the middle of a model, into the buffer the provider gives next.
 * 客户端审计中关于 TACZ Refabricated 的部分。只有审计的运行环境里有 TACZ 时才执行（{@code localRuntime} 上放一份 yarn 命名的
 * 副本；Loom 无法重映射它的 jar）；没有时审计会说明并继续。在 TACZ 默认按键下，它按鼠标与键盘处理器
 * 的方式按下 TACZ 共用的按键，检查这些按键上的每个绑定都被按住且只被点击一次，卸弹键和配置键是组合键 Alt+R 与 Alt+T 并且
 * 就这样显示，单按 R 不给卸弹键而给换弹键、Alt+R 则反过来，以及注入 TACZ 按下分发的钩子、注入其本地趴下逻辑的钩子（静力绳上
 * 不能趴下）和注入其改枪界面的钩子（团队战改装的配件列表）都已合并进各自的类，以及对热成像瞄具顶点对的包装已在 TACZ 的
 * {@code ThermalBuffers} 中。有一项检查不需要 TACZ、总会执行：本模组放进该顶点对的“场景”一半（{@code TaczThermalSceneVertices}）
 * 在其缓冲于模型中途被绘制之后仍能继续写入，写进 provider 接下来给出的缓冲。
 */
final class TaczCompatCheck {
    private static final Logger LOGGER = LoggerFactory.getLogger("sparkdlc_gametest");

    private TaczCompatCheck() {
    }

    static void run(MinecraftClient client) {
        thermalSceneVerticesOutliveADraw();
        if (!FabricLoader.getInstance().isModLoaded("tacz")) {
            LOGGER.info("[SparkDLC client audit] TACZ Refabricated is not on this runtime; its compatibility was not "
                    + "checked");
            return;
        }
        KeyBinding shoot = binding(client, "key.tacz.shoot.desc");
        KeyBinding aim = binding(client, "key.tacz.aim.desc");
        KeyBinding reload = binding(client, "key.tacz.reload.desc");
        KeyBinding unload = binding(client, "key.tacz.unload.desc");
        KeyBinding config = binding(client, "key.tacz.open_config.desc");

        heldAndClickedTogether(InputUtil.Type.MOUSE.createFromCode(GLFW.GLFW_MOUSE_BUTTON_LEFT),
                client.options.attackKey, shoot);
        heldAndClickedTogether(InputUtil.Type.MOUSE.createFromCode(GLFW.GLFW_MOUSE_BUTTON_RIGHT),
                client.options.useKey, aim);
        checkControlsConflicts(client, shoot, aim);

        InputUtil.Key r = InputUtil.Type.KEYSYM.createFromCode(GLFW.GLFW_KEY_R);
        expect(KeyCombos.modifiersOf(unload) == KeyCombos.ALT, "the unload key must default to Alt+R");
        expect(KeyCombos.modifiersOf(config) == KeyCombos.ALT, "the config key must default to Alt+T");
        expect(KeyCombos.modifiersOf(reload) == 0, "the reload key never takes Alt");
        expect(unload.isDefault() && config.isDefault(), "Alt+R and Alt+T are the defaults, nothing to reset");
        // The key's own name depends on the keyboard layout. / 按键自身的名称取决于键盘布局。
        expect(("Alt + " + r.getLocalizedText().getString()).equals(unload.getBoundKeyLocalizedText().getString()),
                "the unload key is shown as " + unload.getBoundKeyLocalizedText().getString());
        InputUtil.Key t = InputUtil.Type.KEYSYM.createFromCode(GLFW.GLFW_KEY_T);
        expect(("Alt + " + t.getLocalizedText().getString()).equals(config.getBoundKeyLocalizedText().getString()),
                "the config key is shown as " + config.getBoundKeyLocalizedText().getString());
        expect(!reload.equals(unload), "reload on R and unload on Alt+R must not be marked as a conflict");
        expect(!TaczSharedKeys.allowsPress(reload), "a reload key that is not held must not act");
        KeyBinding.setKeyPressed(r, true);
        try {
            expect(TaczSharedKeys.allowsPress(reload), "a plain R must reach the reload key");
            expect(!TaczSharedKeys.allowsPress(unload), "a plain R must not reach the unload key");
        } finally {
            KeyBinding.setKeyPressed(r, false);
        }
        KeyCombos.onRawKey(GLFW.GLFW_KEY_LEFT_ALT, GLFW.GLFW_PRESS);
        KeyBinding.setKeyPressed(r, true);
        try {
            expect(TaczSharedKeys.allowsPress(unload), "Alt+R must reach the unload key");
            expect(!TaczSharedKeys.allowsPress(reload), "Alt+R must not reach the reload key");
        } finally {
            KeyBinding.setKeyPressed(r, false);
            KeyCombos.onRawKey(GLFW.GLFW_KEY_LEFT_ALT, GLFW.GLFW_RELEASE);
        }
        expect(!unload.isPressed() && !reload.isPressed(), "R released must release reload and unload");

        expect(merged("com.tacz.guns.client.input.GunInputHandler", "sparkdlc$gatePressAction"),
                "the press gate was not merged into TACZ's GunInputHandler");
        expect(merged("com.tacz.guns.client.gameplay.LocalPlayerCrawl", "sparkdlc$noCrawlOnStaticRope"),
                "the static rope's crawl refusal was not merged into TACZ's LocalPlayerCrawl");
        expect(merged("com.tacz.guns.client.gui.GunRefitScreen", "sparkdlc$listCatalogAttachments"),
                "the team fight refit's attachment list was not merged into TACZ's GunRefitScreen");
        // The list is built from TACZ's own widgets, found by their constructors' parameter types: a TACZ that
        // changed them would leave the refit screen with its inventory list, silently.
        // 该列表由 TACZ 自己的控件构成，按构造器参数类型查找：若 TACZ 改动了它们，改枪界面会悄悄退回背包列表。
        expect(refitScreen("isAvailable") == Boolean.TRUE, "the team fight refit cannot reach TACZ's refit screen");
        expect(refitScreen("turnPageButton", 0, 0, true, (ButtonWidget.PressAction) button -> { }) != null,
                "the team fight refit cannot build TACZ's turn-page button");
        expect(refitScreen("attachmentSlot", 0, 0, new ItemStack(Items.STICK),
                        new PlayerInventory(null), (ButtonWidget.PressAction) button -> { }) != null,
                "the team fight refit cannot build TACZ's attachment slot");
        expect(merged("com.tacz.guns.client.renderer.scope.ScopeThermalRenderer$ThermalBuffers",
                        "sparkdlc$keepSceneVerticesAlive"),
                "the thermal scope's scene vertices were not wrapped in TACZ's ThermalBuffers");
        LOGGER.info("[SparkDLC client audit] TACZ Refabricated: shared keys press every binding, a plain R reloads, "
                + "Alt+R unloads, the crawl refusal on a static rope, the team fight refit list and the thermal "
                + "scope's scene vertices are in place");
    }

    /**
     * What crashed a client aiming a thermal scope at a corpse (owner 2026-12-06): something draws the scene buffer
     * while a renderer still holds TACZ's vertex pair, and the next model part writes to a builder that is over. Here
     * the provider hands out plain builders and the first one is ended by hand, so nothing is drawn.
     * 曾让用热成像瞄具瞄向尸体的客户端崩溃的情形（所有者 2026-12-06）：渲染器仍持有 TACZ 的顶点对时，场景缓冲被绘制，下一个模型部件
     * 便写入已结束的 builder。这里 provider 只交出普通 builder，第一个由手动结束，不会真的绘制。
     */
    private static void thermalSceneVerticesOutliveADraw() {
        RenderLayer layer = RenderLayer.getSolid();
        List<BufferBuilder> handed = new ArrayList<>();
        try (BufferAllocator allocator = new BufferAllocator(1 << 12)) {
            VertexConsumerProvider provider = asked -> {
                BufferBuilder builder = new BufferBuilder(allocator, VertexFormat.DrawMode.QUADS,
                        VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL);
                handed.add(builder);
                return builder;
            };
            VertexConsumer scene = new TaczThermalSceneVertices(provider, layer, provider.getBuffer(layer));
            for (int corner = 0; corner < 4; corner++) {
                scene.vertex(corner, 0.0F, 0.0F, -1, 0.0F, 0.0F, OverlayTexture.DEFAULT_UV, 0xF000F0, 0.0F, 1.0F, 0.0F);
            }
            expectQuads(handed.get(0), 1, "the thermal scene's first buffer");
            // The pair is still in the renderer's hands; both ways of writing a vertex must find a live buffer.
            // 顶点对仍在渲染器手里；两种写顶点的方式都必须找到可用的缓冲。
            for (int corner = 0; corner < 4; corner++) {
                scene.vertex(corner, 1.0F, 0.0F, -1, 0.0F, 0.0F, OverlayTexture.DEFAULT_UV, 0xF000F0, 0.0F, 1.0F, 0.0F);
            }
            for (int corner = 0; corner < 4; corner++) {
                scene.vertex(corner, 2.0F, 0.0F).color(255, 255, 255, 255).texture(0.0F, 0.0F)
                        .overlay(OverlayTexture.DEFAULT_UV).light(0xF000F0).normal(0.0F, 1.0F, 0.0F);
            }
            expect(handed.size() == 2, "a drawn thermal scene buffer must be fetched again once, was fetched "
                    + (handed.size() - 1) + " times");
            expectQuads(handed.get(1), 2, "the thermal scene's second buffer");
        }
        LOGGER.info("[SparkDLC client audit] the thermal scope's scene vertices go on in a new buffer after a draw");
    }

    /** Ends {@code builder} and checks how many quads it held. / 结束 {@code builder} 并检查其中有多少个四边形。 */
    private static void expectQuads(BufferBuilder builder, int quads, String what) {
        try (BuiltBuffer built = builder.endNullable()) {
            expect(built != null && built.getDrawParameters().vertexCount() == quads * 4,
                    what + " must hold " + quads + " quad(s)");
        }
    }

    /** Whether a handler of one of the mod's mixins is in the TACZ class. / 本模组某个 mixin 的处理方法是否已在该 TACZ 类中。 */
    private static boolean merged(String taczClass, String handler) {
        boolean merged = false;
        try {
            for (Method method : Class.forName(taczClass).getDeclaredMethods()) {
                merged |= method.getName().contains(handler);
            }
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("TACZ's class " + taczClass + " is gone", exception);
        }
        return merged;
    }

    /**
     * Calls a static method of the refit's package-private handle class by name; the audit is no part of the mod.
     * 按名称调用改装功能中包私有句柄类的静态方法；审计不属于模组本身。
     */
    private static Object refitScreen(String name, Object... arguments) {
        try {
            Class<?> type = Class.forName("dev.caecorthus.sparkdlc.client.gamemode.teamfight.refit.TaczRefitScreen");
            for (Method method : type.getDeclaredMethods()) {
                if (method.getName().equals(name) && method.getParameterCount() == arguments.length) {
                    method.setAccessible(true);
                    return method.invoke(null, arguments);
                }
            }
            throw new IllegalStateException("TaczRefitScreen has no " + name);
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("TaczRefitScreen." + name + " failed", exception);
        }
    }

    /** Check the actual conflict tooltips on both rows of each pair. / 检查设置界面中每对绑定的两行冲突提示。 */
    private static void checkControlsConflicts(MinecraftClient client, KeyBinding shoot, KeyBinding aim) {
        KeyBinding attack = client.options.attackKey;
        KeyBinding use = client.options.useKey;
        expect(attack.equals(shoot) && use.equals(aim), "shared inputs must still compare equal for key locks");
        ControlsListWidget list = new ControlsListWidget(new KeybindsScreen(client.currentScreen, client.options), client);
        // Vanilla inserts one edit button per sorted binding, interspersed with category headings.
        // 原版按绑定排序插入编辑按钮，分类标题不算按键行。
        List<KeyBinding> keys = Arrays.stream(client.options.allKeys).sorted().toList();
        List<ButtonWidget> buttons = list.children().stream()
                .filter(ControlsListWidget.KeyBindingEntry.class::isInstance)
                .map(row -> (ButtonWidget) row.children().getFirst()).toList();
        list.updateChildren();
        for (KeyBinding key : List.of(attack, shoot, use, aim)) {
            expect(buttons.get(keys.indexOf(key)).getTooltip() == null, "false conflict on " + key.getTranslationKey());
        }

        // Aim on the left button really does clash with both actions. / 把瞄准也绑到左键，确实与另两个动作冲突。
        InputUtil.Key before = KeyBindingHelper.getBoundKeyOf(aim);
        try {
            aim.setBoundKey(KeyBindingHelper.getBoundKeyOf(attack));
            list.updateChildren();
            for (KeyBinding key : List.of(attack, shoot, aim)) {
                expect(buttons.get(keys.indexOf(key)).getTooltip() != null, "lost conflict on " + key.getTranslationKey());
            }
        } finally {
            aim.setBoundKey(before);
            KeyBinding.updateKeysByCode();
        }
    }

    private static void heldAndClickedTogether(InputUtil.Key key, KeyBinding vanilla, KeyBinding tacz) {
        expect(TaczSharedKeys.sharers(key) != null, key + " is not seen as shared with TACZ");
        while (vanilla.wasPressed()) {
            // Clicks left over from the title screen. / 标题界面遗留的点击。
        }
        KeyBinding.setKeyPressed(key, true);
        KeyBinding.onKeyPressed(key);
        try {
            expect(vanilla.isPressed() && tacz.isPressed(),
                    key + " must hold both " + vanilla.getTranslationKey() + " and " + tacz.getTranslationKey());
            expect(vanilla.wasPressed(), key + " must click " + vanilla.getTranslationKey());
            expect(!vanilla.wasPressed(), key + " must click " + vanilla.getTranslationKey() + " once only");
        } finally {
            KeyBinding.setKeyPressed(key, false);
        }
        expect(!vanilla.isPressed() && !tacz.isPressed(), key + " released must release both bindings");
    }

    private static KeyBinding binding(MinecraftClient client, String translationKey) {
        for (KeyBinding binding : client.options.allKeys) {
            if (translationKey.equals(binding.getTranslationKey())) {
                return binding;
            }
        }
        throw new IllegalStateException("TACZ key binding " + translationKey + " is not registered");
    }

    private static void expect(boolean condition, String message) {
        if (!condition) {
            throw new IllegalStateException("TACZ compatibility: " + message);
        }
    }
}
