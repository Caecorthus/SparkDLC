package dev.caecorthus.sparkdlc.gametest;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.caecorthus.sparkdlc.client.item.tomato.TomatoSauceRules;
import dev.caecorthus.sparkdlc.client.role.civilian.tomatohead.TomatoFormViewRules;
import dev.caecorthus.sparkdlc.client.role.civilian.tomatohead.TomatoFormViewRules.Look;
import dev.caecorthus.sparkdlc.client.role.civilian.tomatohead.TomatoHeadHudRules;
import dev.caecorthus.sparkdlc.client.role.civilian.tomatohead.TomatoHeadHudRules.Line;
import dev.caecorthus.sparkdlc.client.role.neutral.fiend.FiendDashHudRules;
import dev.caecorthus.sparkdlc.item.tomato.TomatoRules;
import dev.caecorthus.sparkdlc.role.civilian.tomatohead.TomatoHeadRules;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

/**
 * 特码头 the Tomato Head and the Tomato, the client part as pure rules (no client class is loaded: this runs on the test
 * server): the owner's corner line, what is drawn in place of a tomato-form player, its label, the forced view and its
 * camera point, the sauce overlay's gate and fade, and that every text the HUD can show exists in both languages with
 * the arguments the HUD passes.
 * 特码头与西红柿的客户端部分，以纯规则测试（不加载任何客户端类：运行在测试服务端上）：本人的角落行、以什么代替西红柿形态的玩家绘制、
 * 其标签、强制视角及镜头环绕点、番茄酱覆盖层的门槛与淡入淡出，以及 HUD 可能显示的每条文字在两种语言中都存在且参数个数与 HUD 传入的
 * 一致。
 */
public final class TomatoHeadClientGameTest implements FabricGameTest {
    private static final float EPSILON = 1.0E-4F;

    /**
     * The form's seconds win over the cooldown, which wins over "ready"; whole seconds are rounded up.
     * 形态秒数优先于冷却，冷却优先于“就绪”；秒数向上取整。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theCornerLineShowsTheFormThenTheCooldownThenReady(TestContext context) {
        Line ready = TomatoHeadHudRules.line(0, 0);
        check(ready.key().equals(TomatoHeadHudRules.READY_KEY) && ready.keyHint() && !ready.hasSeconds()
                && ready.color() == TomatoHeadHudRules.READY_COLOR, "a ready transform names the ability key");
        check(TomatoHeadHudRules.line(-3, -7).equals(ready), "negative ticks are ready");

        Line cooling = TomatoHeadHudRules.line(0, 401);
        check(cooling.key().equals(TomatoHeadHudRules.COOLDOWN_KEY) && !cooling.keyHint() && cooling.seconds() == 21
                && cooling.color() == FiendDashHudRules.COOLDOWN_COLOR,
                "a cooling transform shows whole seconds rounded up, in the shared cooldown grey");
        check(TomatoHeadHudRules.line(0, TomatoHeadRules.TRANSFORM_COOLDOWN_TICKS).seconds() == 90,
                "the full cooldown reads 90 s");

        Line form = TomatoHeadHudRules.line(TomatoHeadRules.FORM_TICKS, TomatoHeadRules.TRANSFORM_COOLDOWN_TICKS);
        check(form.key().equals(TomatoHeadHudRules.FORM_KEY) && !form.keyHint() && form.seconds() == 30
                && form.color() == TomatoHeadHudRules.FORM_COLOR, "in the form the line counts the form down from 30");
        check(TomatoHeadHudRules.line(1, 1200).seconds() == 1 && TomatoHeadHudRules.line(21, 0).seconds() == 2,
                "1 tick of form = 1 s, 21 ticks = 2 s");
        context.complete();
    }

    /**
     * Only the Tomato Head's own living client in an ACTIVE round after the fade, with the train HUD and no F1.
     * 仅特码头本人存活的客户端，ACTIVE 对局且淡入结束，列车 HUD 显示且未按 F1。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theCornerLineIsTheLivingOwnersOnly(TestContext context) {
        check(TomatoHeadHudRules.showsHud(false, true, 0, true, true, true, false), "the owner sees the line");
        check(!TomatoHeadHudRules.showsHud(true, true, 0, true, true, true, false), "F1 hides it");
        check(!TomatoHeadHudRules.showsHud(false, false, 0, true, true, true, false), "no line outside an ACTIVE round");
        check(!TomatoHeadHudRules.showsHud(false, true, 5, true, true, true, false), "no line during the fade");
        check(!TomatoHeadHudRules.showsHud(false, true, 0, false, true, true, false), "no line without the train HUD");
        check(!TomatoHeadHudRules.showsHud(false, true, 0, true, false, true, false), "another role has no line");
        check(!TomatoHeadHudRules.showsHud(false, true, 0, true, true, false, false), "a dead owner has no line");
        check(!TomatoHeadHudRules.showsHud(false, true, 0, true, true, true, true), "a swallowed owner has no line");
        check(TomatoHeadHudRules.rowX(480, 100) == FiendDashHudRules.rowX(480, 100)
                && TomatoHeadHudRules.rowY(480, 270, 100, 9, true) == FiendDashHudRules.rowY(480, 270, 100, 9, true)
                && TomatoHeadHudRules.measuredSeconds(3) == FiendDashHudRules.measuredSeconds(3),
                "the line takes the shared corner layout");
        context.complete();
    }

    /**
     * A tomato-form player is drawn as the dropped item, or as nothing when invisible to the viewer; its motion is a
     * ground item's; its shadow is a ground item's; only a viewer with spectator information reads its name.
     * 西红柿形态的玩家绘制为掉落物，对观察者隐身时什么都不画；其运动与地面物品相同；影子与地面物品相同；只有可查看旁观信息的观察者
     * 能读到它的名字。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aTomatoIsDrawnAsADroppedItemWithoutALabel(TestContext context) {
        check(TomatoFormViewRules.look(false, false) == Look.PLAYER && TomatoFormViewRules.look(false, true) == Look.PLAYER,
                "outside the form the player render runs, invisible or not");
        check(TomatoFormViewRules.look(true, false) == Look.TOMATO, "in the form the tomato is drawn");
        check(TomatoFormViewRules.look(true, true) == Look.NOTHING, "an invisible tomato is not drawn");

        check(TomatoFormViewRules.hidesNameTag(true, false), "a living viewer reads no name off a tomato");
        check(!TomatoFormViewRules.hidesNameTag(true, true), "a spectator still reads it");
        check(!TomatoFormViewRules.hidesNameTag(false, false) && !TomatoFormViewRules.hidesNameTag(false, true),
                "a player outside the form keeps its name");

        check(TomatoFormViewRules.SHADOW_RADIUS == 0.15F && TomatoFormViewRules.GROUND_LIFT == 0.25F,
                "the shadow and the lift are vanilla's dropped-item values");
        UUID id = UUID.fromString("7a0f6c1e-52c1-4d0e-9d6b-0a8a51a3c2f4");
        float phase = TomatoFormViewRules.phase(id);
        check(phase >= 0.0F && phase < (float) (Math.PI * 2.0D) && phase == TomatoFormViewRules.phase(id),
                "the phase is stable and inside one turn");
        for (int age = 0; age < 200; age++) {
            float bob = TomatoFormViewRules.bob(age, phase);
            check(bob >= -EPSILON && bob <= 0.2F + EPSILON, "the bob stays within vanilla's 0 to 0.2 at age " + age);
        }
        check(Math.abs(TomatoFormViewRules.spin(40.0F, phase) - TomatoFormViewRules.spin(20.0F, phase) - 1.0F) < EPSILON,
                "the spin is vanilla's one radian per second");
        context.complete();
    }

    /**
     * Third person is forced only for a confirmed server's local tomato looking through its own camera; the camera
     * turns around a point above the tomato that stays under a low ceiling and never below the eyes.
     * 仅当已确认服务器上的本地西红柿通过自己的镜头观看时才强制第三人称；镜头环绕西红柿上方的一点，该点保持在低矮顶面之下且从不低于眼睛。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theForcedViewTurnsAroundAPointAboveTheTomato(TestContext context) {
        check(TomatoFormViewRules.forcesThirdPerson(true, true, true), "the local tomato is in third person");
        check(!TomatoFormViewRules.forcesThirdPerson(false, true, true), "fail closed on an unconfirmed server");
        check(!TomatoFormViewRules.forcesThirdPerson(true, false, true), "no forced view outside the form");
        check(!TomatoFormViewRules.forcesThirdPerson(true, true, false), "another camera entity keeps its own view");

        float eyes = TomatoHeadRules.FORM_EYE_HEIGHT;
        check(TomatoFormViewRules.CAMERA_PIVOT_HEIGHT > eyes && TomatoFormViewRules.CAMERA_DISTANCE > 0.0F,
                "the point is above the tomato's eyes");
        check(Math.abs(TomatoFormViewRules.cameraPivotHeight(eyes, Double.POSITIVE_INFINITY)
                        - TomatoFormViewRules.CAMERA_PIVOT_HEIGHT) < EPSILON, "open air: the full height");
        check(Math.abs(TomatoFormViewRules.cameraPivotHeight(eyes, 0.5D) - 0.4F) < EPSILON,
                "a block 0.5 above the feet: the margin under it");
        check(Math.abs(TomatoFormViewRules.cameraPivotHeight(eyes, 0.25D) - eyes) < EPSILON,
                "a block right on the tomato: never below the eyes");
        check(Math.abs(TomatoFormViewRules.cameraPivotHeight(eyes, 5.0D) - TomatoFormViewRules.CAMERA_PIVOT_HEIGHT)
                < EPSILON, "a high ceiling changes nothing");
        context.complete();
    }

    /**
     * The sauce: only a living player's, in over 12 ticks and out over 16, at most 0.88, and a second hit while it is
     * on neither clears the screen nor fades in again.
     * 番茄酱：只有存活玩家能看到，12 刻淡入、16 刻淡出，最高 0.88；尚在时再次被砸中既不会让屏幕变清，也不会重新淡入。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theSauceFadesInAndOutOnce(TestContext context) {
        int total = TomatoRules.SAUCE_TICKS;
        check(TomatoSauceRules.shows(true, true, 1), "a living player with sauce sees it");
        check(!TomatoSauceRules.shows(false, true, 60) && !TomatoSauceRules.shows(true, false, 60)
                && !TomatoSauceRules.shows(true, true, 0), "no server, no life or no sauce: nothing");

        check(TomatoSauceRules.alpha(0.0F, total) == 0.0F && TomatoSauceRules.alpha(30.0F, 0.0F) == 0.0F,
                "nothing at the very start and at the very end");
        check(Math.abs(TomatoSauceRules.alpha(6.0F, total - 6.0F) - 0.44F) < EPSILON, "half way in after 6 ticks");
        check(Math.abs(TomatoSauceRules.alpha(12.0F, total - 12.0F) - TomatoSauceRules.MAX_ALPHA) < EPSILON
                        && Math.abs(TomatoSauceRules.alpha(30.0F, 30.0F) - 0.88F) < EPSILON, "full at 0.88 in the middle");
        check(Math.abs(TomatoSauceRules.alpha(total - 8.0F, 8.0F) - 0.44F) < EPSILON, "half way out with 8 ticks left");
        float last = 0.0F;
        for (int tick = 0; tick <= 12; tick++) {
            float alpha = TomatoSauceRules.alpha(tick, total - tick);
            check(alpha >= last, "the fade-in never dips at tick " + tick);
            last = alpha;
        }

        check(TomatoSauceRules.splatStart(0L, 0L, 1060L, 1000L, total) == 1000L, "a first splat starts 60 before its end");
        check(TomatoSauceRules.splatStart(1000L, 1060L, 1090L, 1030L, total) == 1000L,
                "a hit while sauce is on keeps the running splat's start");
        check(TomatoSauceRules.splatStart(1000L, 1060L, 1260L, 1200L, total) == 1200L,
                "a hit after the sauce is gone starts a new splat");
        check(TomatoSauceRules.splatStart(1000L, 1060L, 1055L, 1030L, total) == 995L,
                "an end tick that moved back is a state of its own");
        check(TomatoSauceRules.TEXTURE_WIDTH == 800 && TomatoSauceRules.TEXTURE_HEIGHT == 450, "the texture is 800 x 450");
        context.complete();
    }

    /**
     * Every line the corner can show exists in both languages and takes exactly the one argument the HUD passes.
     * 角落可能显示的每一行在两种语言中都存在，且恰好接受 HUD 传入的一个参数。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void everyCornerLineIsTranslatedWithOneArgument(TestContext context) {
        for (String language : new String[]{"zh_cn", "en_us"}) {
            JsonObject lang = lang(language);
            for (String key : new String[]{TomatoHeadHudRules.READY_KEY, TomatoHeadHudRules.COOLDOWN_KEY,
                    TomatoHeadHudRules.FORM_KEY}) {
                check(lang.has(key), language + " lacks " + key);
                check(placeholders(lang.get(key).getAsString()) == 1, language + " " + key + " takes one argument");
            }
        }
        context.complete();
    }

    private static JsonObject lang(String language) {
        Path path = FabricLoader.getInstance().getModContainer("sparkdlc").orElseThrow()
                .findPath("assets/sparkdlc/lang/" + language + ".json")
                .orElseThrow(() -> new GameTestException("no lang file " + language));
        try {
            return JsonParser.parseString(Files.readString(path, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException exception) {
            throw new GameTestException("cannot read lang file " + language + ": " + exception);
        }
    }

    private static int placeholders(String text) {
        int count = 0;
        for (int index = text.indexOf("%s"); index >= 0; index = text.indexOf("%s", index + 2)) {
            count++;
        }
        return count;
    }

    private static void check(boolean condition, String what) {
        if (!condition) {
            throw new GameTestException(what);
        }
    }
}
