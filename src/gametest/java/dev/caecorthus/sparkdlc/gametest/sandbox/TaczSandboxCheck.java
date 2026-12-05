package dev.caecorthus.sparkdlc.gametest.sandbox;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.Mouse;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.NbtComponent;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/**
 * Plays TACZ Refabricated in the sandbox round without a person at the keyboard
 * ({@code ./gradlew runSandbox -PsandboxTaczCheck}, with a yarn-named TACZ on the dev runtime). It feeds
 * key and mouse events into Minecraft's own handlers, so vanilla key bindings, Wathe's key suppression, the mod's key
 * gates, TACZ's hooks and {@code client.compat.tacz} all run as they do for a player, and reads the outcome from the
 * gun stack and from TACZ's own player state. The sandbox round is a running Wathe round on a map without a jump
 * rule, so jumping is forbidden: the round every case below is about.
 *
 * <p>Cases: the left button fires one round and also holds the vanilla attack key; the right button aims and also
 * holds the vanilla use key; a plain R reloads from the magazine in the inventory (it used to unload the gun);
 * Alt+R, the unload key's default key combination, empties the gun into the inventory, and a plain R loads it again;
 * releasing the crawl key stands the player up; with toggle crawl the jump key stands the player up without a jump;
 * a plain T opens no screen. TACZ only listens while the window has focus and holds the mouse, so the window must
 * stay in front for the run. The game closes itself; the exit code is non-zero when a case failed.</p>
 *
 * 在沙盒对局里无人值守地试玩 TACZ Refabricated（开发运行环境里有 yarn 命名的 TACZ 时执行
 * {@code ./gradlew runSandbox -PsandboxTaczCheck}）。它把键盘、鼠标事件送进 Minecraft 自己的处理器，因此原版按键绑定、Wathe 的按键压制、本模组的
 * 按键闸门、TACZ 的钩子以及 {@code client.compat.tacz} 都与真人操作时一样运行；结果从枪械物品和 TACZ 自己的玩家状态读取。
 * 沙盒对局是一局进行中的 Wathe 对局，地图没有跳跃规则，因此禁止跳跃——正是下面各用例所针对的对局。
 *
 * <p>用例：左键射出一发子弹，同时原版攻击键也被按住；右键瞄准，同时原版使用键也被按住；单按 R 用背包里的弹药换弹（以前会变成
 * 卸弹）；Alt+R（卸弹键的默认组合键）把枪里的弹药退回背包，再单按 R 重新装上；松开趴下键玩家起身；切换式趴下时跳跃键让玩家起身
 * 但不会跳起；单按 T 不打开任何界面。TACZ 只在窗口拥有焦点并捕获鼠标时响应，所以运行期间窗口必须保持在最前。游戏会自行关闭；
 * 有用例失败时退出码非零。</p>
 */
final class TaczSandboxCheck {
    private static final Logger LOGGER = LoggerFactory.getLogger("sparkdlc_gametest");
    private static final Identifier GUN = Identifier.of("tacz", "modern_kinetic_gun");
    private static final Identifier AMMO = Identifier.of("tacz", "ammo");

    private static final int[] WATCHED_KEYS = {GLFW.GLFW_KEY_ESCAPE, GLFW.GLFW_KEY_SPACE, GLFW.GLFW_KEY_E,
            GLFW.GLFW_KEY_R, GLFW.GLFW_KEY_C, GLFW.GLFW_KEY_T, GLFW.GLFW_KEY_W, GLFW.GLFW_KEY_A, GLFW.GLFW_KEY_S,
            GLFW.GLFW_KEY_D, GLFW.GLFW_KEY_LEFT_ALT, GLFW.GLFW_KEY_TAB};

    private record Step(int delay, Runnable action) {
    }

    private final MinecraftClient client;
    private final List<Step> steps = new ArrayList<>();
    private final List<String> failures = new ArrayList<>();
    private int next;
    private int wait;
    private int gunAmmoBefore;
    private int spareAmmoBefore;
    private int spareAmmoLoaded;
    private double standingY;
    /** What a person did to the run, or {@code null}. / 有人对本次运行做了什么；没有则为 {@code null}。 */
    private String touchedBy;

    private TaczSandboxCheck(MinecraftClient client) {
        this.client = client;
        script();
        this.wait = steps.get(0).delay();
    }

    /** {@code null} unless the run asked for the check and TACZ is loaded. / 除非本次运行要求检查且已加载 TACZ，否则为 {@code null}。 */
    static TaczSandboxCheck createIfRequested(MinecraftClient client) {
        if (!Boolean.getBoolean("sparkdlc.sandbox.taczCheck")) {
            return null;
        }
        if (!FabricLoader.getInstance().isModLoaded("tacz")) {
            throw new IllegalStateException("-PsandboxTaczCheck needs TACZ Refabricated on the runtime");
        }
        return new TaczSandboxCheck(client);
    }

    /** One client tick, after the sandbox world is set up. / 沙盒世界布置完成后的每个客户端刻。 */
    void tick() {
        if (next >= steps.size()) {
            return;
        }
        watchForAPerson();
        if (--wait > 0) {
            return;
        }
        steps.get(next).action().run();
        // One line per step, so a failed run shows where the game stopped following. / 每步一行，失败时能看出游戏从哪一步开始不对。
        if (client.player != null) {
            LOGGER.info("[SparkDLC TACZ check] step {}: hand={} gun={} spare={} aim={} prone={} screen={}", next,
                    Registries.ITEM.getId(client.player.getMainHandStack().getItem()), gunAmmo(), spareAmmo(),
                    taczState("isAim"), taczState("isCrawl"),
                    client.currentScreen == null ? "none" : client.currentScreen.getClass().getSimpleName());
        }
        next++;
        if (next < steps.size()) {
            wait = steps.get(next).delay();
        }
    }

    private void script() {
        // The window has to own the input before TACZ listens. / 窗口必须先拥有输入，TACZ 才会响应。
        step(60, () -> GLFW.glfwFocusWindow(client.getWindow().getHandle()));
        step(20, () -> {
            client.mouse.lockCursor();
            expect(client.isWindowFocused() && client.mouse.isCursorLocked(),
                    "the game window has no focus, so TACZ ignores every key; keep it in front and run again");
            ClientPlayerEntity player = client.player;
            for (int slot = 0; slot < 9; slot++) {
                if (isOf(player.getInventory().getStack(slot), GUN)) {
                    player.getInventory().selectedSlot = slot;
                }
            }
            expect(isOf(player.getMainHandStack(), GUN), "the sandbox did not hand out the TACZ pistol");
        });

        // Left button: one shot, and the vanilla attack key held with it. / 左键：射出一发，同时原版攻击键也被按住。
        step(60, () -> {
            gunAmmoBefore = gunAmmo();
            spareAmmoBefore = spareAmmo();
            mouse(GLFW.GLFW_MOUSE_BUTTON_LEFT, true);
            expect(client.options.attackKey.isPressed(), "the left button did not hold the vanilla attack key");
        });
        step(3, () -> mouse(GLFW.GLFW_MOUSE_BUTTON_LEFT, false));
        step(20, () -> expect(gunAmmo() == gunAmmoBefore - 1,
                "the left button fired " + (gunAmmoBefore - gunAmmo()) + " rounds, expected 1"));

        // Right button: aiming while held, and the vanilla use key held with it. / 右键：按住时瞄准，同时原版使用键也被按住。
        step(5, () -> {
            mouse(GLFW.GLFW_MOUSE_BUTTON_RIGHT, true);
            expect(client.options.useKey.isPressed(), "the right button did not hold the vanilla use key");
        });
        step(12, () -> expect(taczState("isAim"), "holding the right button did not aim"));
        step(1, () -> mouse(GLFW.GLFW_MOUSE_BUTTON_RIGHT, false));
        step(10, () -> expect(!taczState("isAim"), "releasing the right button did not stop aiming"));

        // A plain R: a reload from the inventory, not an unload. / 单按 R：用背包弹药换弹，而不是卸弹。
        step(5, () -> key(GLFW.GLFW_KEY_R, true));
        step(2, () -> key(GLFW.GLFW_KEY_R, false));
        step(100, () -> {
            expect(gunAmmo() == gunAmmoBefore, "after a plain R the gun holds " + gunAmmo() + " rounds, expected "
                    + gunAmmoBefore + " (0 means R unloaded it)");
            expect(spareAmmo() == spareAmmoBefore - 1, "after a plain R the inventory holds " + spareAmmo()
                    + " spare rounds, expected " + (spareAmmoBefore - 1));
        });

        // Alt+R: the unload key's key combination empties the gun into the inventory. The modifier is followed from
        // the key events, so the fed Alt counts. / Alt+R：卸弹键的组合键把枪里的弹药退回背包。修饰键状态取自按键事件，
        // 因此送入的 Alt 有效。
        step(5, () -> {
            spareAmmoLoaded = spareAmmo();
            key(GLFW.GLFW_KEY_LEFT_ALT, true);
            key(GLFW.GLFW_KEY_R, true);
        });
        step(2, () -> {
            key(GLFW.GLFW_KEY_R, false);
            key(GLFW.GLFW_KEY_LEFT_ALT, false);
        });
        step(30, () -> {
            expect(gunAmmo() == 0, "after Alt+R the gun still holds " + gunAmmo() + " rounds, expected 0");
            expect(spareAmmo() > spareAmmoLoaded, "after Alt+R the inventory holds " + spareAmmo()
                    + " spare rounds, expected more than " + spareAmmoLoaded);
        });
        // A plain R loads it again; the closing check counts from here. / 再单按 R 重新装弹；收尾检查从这里算起。
        step(5, () -> key(GLFW.GLFW_KEY_R, true));
        step(2, () -> key(GLFW.GLFW_KEY_R, false));
        step(100, () -> {
            expect(gunAmmo() >= gunAmmoBefore - 1, "after unloading, a plain R loaded " + gunAmmo() + " rounds");
            gunAmmoBefore = gunAmmo();
        });

        // The premise of the prone cases: this round forbids jumping. / 趴下用例的前提：本局禁止跳跃。
        step(5, () -> {
            standingY = client.player.getY();
            key(GLFW.GLFW_KEY_SPACE, true);
        });
        step(4, () -> {
            expect(!client.options.jumpKey.isPressed() && client.player.getY() == standingY,
                    "the sandbox round allows jumping, so the prone cases prove nothing");
            key(GLFW.GLFW_KEY_SPACE, false);
        });

        // Hold to crawl (TACZ's default): prone while held, up on release. / 按住趴下（TACZ 默认）：按住时趴下，松开起身。
        step(5, () -> key(GLFW.GLFW_KEY_C, true));
        step(8, () -> expect(taczState("isCrawl"), "holding the crawl key did not go prone"));
        step(1, () -> key(GLFW.GLFW_KEY_C, false));
        step(5, () -> expect(!taczState("isCrawl"), "releasing the crawl key did not stand the player up"));

        // Toggle crawl: the jump key stands the player up, and there is still no jump. / 切换式趴下：跳跃键让玩家起身，且仍然不会跳起。
        step(15, () -> {
            holdToCrawl(false);
            key(GLFW.GLFW_KEY_C, true);
        });
        step(2, () -> key(GLFW.GLFW_KEY_C, false));
        step(8, () -> {
            expect(taczState("isCrawl"), "a tap of the crawl key did not go prone in toggle mode");
            key(GLFW.GLFW_KEY_SPACE, true);
        });
        step(6, () -> {
            expect(!taczState("isCrawl"), "the jump key did not stand a prone player up on a map without jumping");
            expect(client.player.getY() == standingY, "standing up with the jump key also jumped");
            key(GLFW.GLFW_KEY_SPACE, false);
            holdToCrawl(true);
        });

        // A plain T: TACZ's config screen is Alt+T. / 单按 T：TACZ 的配置界面是 Alt+T。
        step(5, () -> key(GLFW.GLFW_KEY_T, true));
        step(2, () -> key(GLFW.GLFW_KEY_T, false));
        step(5, () -> {
            expect(client.currentScreen == null, "a plain T opened " + client.currentScreen);
            client.setScreen(null);
        });

        step(5, () -> {
            expect(gunAmmo() == gunAmmoBefore, "the gun ends with " + gunAmmo() + " rounds, expected " + gunAmmoBefore
                    + ": something fired it besides the one shot of this check");
            if (touchedBy != null) {
                failures.add("somebody used the keyboard or mouse during the run (" + touchedBy
                        + "), so nothing above can be trusted; run it again hands off");
            }
            if (failures.isEmpty()) {
                LOGGER.info("[SparkDLC TACZ check] every case passed");
                client.scheduleStop();
                return;
            }
            failures.forEach(failure -> LOGGER.error("[SparkDLC TACZ check] FAILED: {}", failure));
            throw new IllegalStateException("TACZ sandbox check: " + failures.size() + " case(s) failed: " + failures);
        });
    }

    /**
     * GLFW's own key and button state only follows the real devices, never the events this check feeds in, so it
     * tells a person's input apart from the script's. A run somebody touched proves nothing either way.
     * GLFW 自己的按键状态只跟随真实设备，不受本检查送入的事件影响，因此能把人的输入与脚本的输入区分开。有人碰过的一次运行，
     * 无论结果如何都说明不了问题。
     */
    private void watchForAPerson() {
        if (next < 2 || touchedBy != null) {
            return;
        }
        long window = client.getWindow().getHandle();
        if (!client.isWindowFocused()) {
            touchedBy = "the window lost focus at step " + next;
            return;
        }
        for (int button = GLFW.GLFW_MOUSE_BUTTON_1; button <= GLFW.GLFW_MOUSE_BUTTON_3; button++) {
            if (GLFW.glfwGetMouseButton(window, button) == GLFW.GLFW_PRESS) {
                touchedBy = "mouse button " + button + " was really pressed at step " + next;
                return;
            }
        }
        for (int key : WATCHED_KEYS) {
            if (GLFW.glfwGetKey(window, key) == GLFW.GLFW_PRESS) {
                touchedBy = "key " + key + " was really pressed at step " + next;
                return;
            }
        }
    }

    private void step(int delay, Runnable action) {
        steps.add(new Step(delay, action));
    }

    private void expect(boolean condition, String failure) {
        if (condition) {
            return;
        }
        failures.add(failure);
        LOGGER.error("[SparkDLC TACZ check] {}", failure);
    }

    private void key(int key, boolean down) {
        client.keyboard.onKey(client.getWindow().getHandle(), key, GLFW.glfwGetKeyScancode(key),
                down ? GLFW.GLFW_PRESS : GLFW.GLFW_RELEASE, 0);
    }

    /** {@code Mouse.onMouseButton} is the private GLFW callback. / {@code Mouse.onMouseButton} 是私有的 GLFW 回调。 */
    private void mouse(int button, boolean down) {
        try {
            Method onMouseButton = Mouse.class.getDeclaredMethod("onMouseButton",
                    long.class, int.class, int.class, int.class);
            onMouseButton.setAccessible(true);
            onMouseButton.invoke(client.mouse, client.getWindow().getHandle(), button,
                    down ? GLFW.GLFW_PRESS : GLFW.GLFW_RELEASE, 0);
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("Could not send a mouse button to the game", exception);
        }
    }

    /** {@code isAim} / {@code isCrawl} of TACZ's client player operator. / TACZ 客户端玩家操作接口的 isAim / isCrawl。 */
    private boolean taczState(String method) {
        try {
            Class<?> operator = Class.forName("com.tacz.guns.api.client.gameplay.IClientPlayerGunOperator");
            return (boolean) operator.getMethod(method).invoke(client.player);
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("TACZ's client player state is gone", exception);
        }
    }

    private static void holdToCrawl(boolean hold) {
        try {
            Object value = Class.forName("com.tacz.guns.config.client.KeyConfig").getField("HOLD_TO_CRAWL").get(null);
            value.getClass().getMethod("set", Object.class).invoke(value, hold);
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("TACZ's HoldToCrawl setting is gone", exception);
        }
    }

    private int gunAmmo() {
        NbtComponent data = client.player.getMainHandStack().get(DataComponentTypes.CUSTOM_DATA);
        return data == null ? -1 : data.copyNbt().getInt("GunCurrentAmmoCount");
    }

    private int spareAmmo() {
        int count = 0;
        for (int slot = 0; slot < client.player.getInventory().size(); slot++) {
            ItemStack stack = client.player.getInventory().getStack(slot);
            if (isOf(stack, AMMO)) {
                count += stack.getCount();
            }
        }
        return count;
    }

    private static boolean isOf(ItemStack stack, Identifier id) {
        return !stack.isEmpty() && Registries.ITEM.getId(stack.getItem()).equals(id);
    }
}
