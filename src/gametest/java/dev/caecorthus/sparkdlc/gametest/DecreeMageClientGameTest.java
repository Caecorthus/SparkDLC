package dev.caecorthus.sparkdlc.gametest;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.caecorthus.sparkdlc.client.role.civilian.decreemage.DecreeBannerRules;
import dev.caecorthus.sparkdlc.client.role.civilian.decreemage.DecreeMageHudRules;
import dev.caecorthus.sparkdlc.client.role.civilian.decreemage.DecreeMageHudRules.Line;
import dev.caecorthus.sparkdlc.client.role.civilian.decreemage.DecreeOutlineRules;
import dev.caecorthus.sparkdlc.client.role.civilian.decreemage.DecreeScreenRules;
import dev.caecorthus.sparkdlc.client.role.civilian.decreemage.DecreeScreenRules.Status;
import dev.caecorthus.sparkdlc.client.role.civilian.decreemage.DecreeWords;
import dev.caecorthus.sparkdlc.client.role.neutral.fiend.FiendDashHudRules;
import dev.caecorthus.sparkdlc.guidebook.GuidebookNavigation;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.Decree;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.DecreeMageRules;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * 律令法师 the Decree Mage, the client part as pure rules (no client class is loaded: this runs on the test server): the
 * exact-word match and the status line of the word list, its grid and scrolling, the owner's corner line, the domain
 * banners (typing, fading, stacking, the place under the task compass), the cast's flash and camera tremble, the two
 * domain outlines, and that every text the client can show exists in both languages with the arguments it passes.
 * 律令法师的客户端部分，以纯规则测试（不加载任何客户端类：运行在测试服务端上）：词库的精确匹配与状态行、网格与滚动、本人的角落行、
 * 领域横幅（打字、淡入淡出、堆叠、排在任务罗盘下方）、施放的闪光与镜头震颤、两种领域描边，以及客户端可能显示的每条文字在两种语言中
 * 都存在且参数个数与传入的一致。
 */
public final class DecreeMageClientGameTest implements FabricGameTest {
    /**
     * A typed word names a decree only when it equals a word of the list exactly.
     * 输入的词语只有与词库中的词完全相同时才对应一条律令。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aTypedWordMustEqualAListWordExactly(TestContext context) {
        for (String language : new String[]{"zh_cn", "en_us"}) {
            JsonObject lang = lang(language);
            List<String> words = new ArrayList<>();
            for (Decree decree : Decree.values()) {
                check(lang.has(decree.translationKey()), language + " lacks " + decree.translationKey());
                words.add(lang.get(decree.translationKey()).getAsString());
            }
            for (Decree decree : Decree.values()) {
                String word = words.get(decree.ordinal());
                check(DecreeWords.match(word, words) == decree, language + ": " + word + " names " + decree);
                check(DecreeWords.match(word + " ", words) == null, language + ": a trailing space is no match");
                check(DecreeWords.match(" " + word, words) == null, language + ": a leading space is no match");
                check(word.length() < 2 || DecreeWords.match(word.substring(0, word.length() - 1), words) == null
                                || words.contains(word.substring(0, word.length() - 1)),
                        language + ": a prefix is no match");
            }
            check(words.stream().distinct().count() == words.size(), language + ": every word is its own");
        }
        List<String> english = List.of("Killing", "Movement");
        check(DecreeWords.match("killing", english) == null, "no case folding");
        check(DecreeWords.match("Movement", english) == Decree.MOVEMENT, "the second word is the second decree");
        check(DecreeWords.match("", english) == null && DecreeWords.match(null, english) == null,
                "nothing typed names nothing");
        check(DecreeWords.match("murder", english) == null, "the id on the wire is never what is typed");
        context.complete();
    }

    /**
     * The key opens the list only for a living mage of a running round with no screen up; the status line and the
     * confirm button follow the typed word, the used mark, the coins and the skill lock.
     * 只有进行中对局里存活的法师、且没有打开界面时按键才打开词库；状态行与确认按钮取决于输入的词、已用标记、金币与技能锁。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theListOpensAndConfirmsOnlyWhenItMay(TestContext context) {
        check(DecreeScreenRules.mayOpen(true, true, true, false, true), "a living mage opens the list");
        check(!DecreeScreenRules.mayOpen(false, true, true, false, true), "another role does not");
        check(!DecreeScreenRules.mayOpen(true, false, true, false, true), "not outside an ACTIVE round");
        check(!DecreeScreenRules.mayOpen(true, true, false, false, true), "not when dead");
        check(!DecreeScreenRules.mayOpen(true, true, true, true, true), "not over another screen");
        check(!DecreeScreenRules.mayOpen(true, true, true, false, false), "not when the server takes no cast");

        Decree murder = Decree.MURDER;
        check(DecreeScreenRules.status(true, true, null, false, 999) == Status.EMPTY, "nothing typed: the hint");
        check(DecreeScreenRules.status(true, false, null, false, 999) == Status.INVALID, "an unknown word");
        check(DecreeScreenRules.status(true, false, murder, true, 999) == Status.USED, "a used decree");
        check(DecreeScreenRules.status(true, false, murder, false, murder.cost() - 1) == Status.FUNDS, "too few coins");
        check(DecreeScreenRules.status(true, false, murder, false, murder.cost()) == Status.READY, "the exact price");
        // 禁止释放技能 around the mage, the cooldown, death: nothing can be confirmed, whatever is typed.
        // 法师身处“禁止释放技能”、冷却中或已死亡：无论输入什么都不能确认。
        check(DecreeScreenRules.status(false, false, murder, false, 999) == Status.UNAVAILABLE, "unavailable wins");
        for (Status status : Status.values()) {
            check(status.confirmable() == (status == Status.READY), status + ": only READY confirms");
        }
        check(DecreeScreenRules.wordActive(false, 150, Decree.BLINDNESS)
                && !DecreeScreenRules.wordActive(false, 149, Decree.BLINDNESS)
                && !DecreeScreenRules.wordActive(true, 999, Decree.BLINDNESS),
                "a word button is on while unused and affordable");
        context.complete();
    }

    /**
     * Sixteen words in four or two columns; a small window shows fewer rows and scrolls.
     * 十六个词语排成四列或两列；窗口小时显示更少的行并可滚动。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theWordGridScrollsInASmallWindow(TestContext context) {
        check(DecreeScreenRules.panelWidth(1000) == 620 && DecreeScreenRules.panelHeight(1000) == 350,
                "the panel is at most 620 x 350");
        check(DecreeScreenRules.panelWidth(400) == 384 && DecreeScreenRules.panelHeight(240) == 224,
                "and keeps 8 px to the window");
        check(DecreeScreenRules.columns(620) == 4 && DecreeScreenRules.columns(499) == 2, "four columns from 500 px");
        check(DecreeScreenRules.totalRows(4) == 4 && DecreeScreenRules.totalRows(2) == 8, "16 words");
        check(DecreeScreenRules.visibleRows(350, 4) == 4 && DecreeScreenRules.maxScroll(4, 4) == 0,
                "the full panel shows all four rows");
        int rows = DecreeScreenRules.visibleRows(224, 2);
        check(rows == 3 && DecreeScreenRules.maxScroll(2, rows) == 5, "a 240 px window shows 3 of 8 rows");
        check(DecreeScreenRules.visibleRows(100, 2) == 1, "never less than one row");
        check(DecreeScreenRules.clampScroll(-2, 2, rows) == 0 && DecreeScreenRules.clampScroll(9, 2, rows) == 5
                && DecreeScreenRules.clampScroll(3, 2, rows) == 3, "the scroll stays inside");
        check(DecreeScreenRules.cellWidth(620, 4) == 146 && DecreeScreenRules.cellWidth(384, 2) == 178,
                "the cells share the inner width");
        context.complete();
    }

    /**
     * The corner line: the cooldown in whole seconds rounded up, else "ready" with the key; the owner's only.
     * 角落行：向上取整的冷却秒数，否则为带按键的“就绪”；仅本人可见。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theCornerLineShowsTheCooldownThenReady(TestContext context) {
        Line ready = DecreeMageHudRules.line(0);
        check(ready.key().equals(DecreeMageHudRules.READY_KEY) && ready.keyHint() && !ready.hasSeconds()
                && ready.color() == (0xFF000000 | DecreeMageRules.ROLE_COLOR), "ready names the key in the role's gold");
        check(DecreeMageHudRules.line(-5).equals(ready), "negative ticks are ready");
        Line cooling = DecreeMageHudRules.line(401);
        check(cooling.key().equals(DecreeMageHudRules.COOLDOWN_KEY) && !cooling.keyHint() && cooling.seconds() == 21
                && cooling.color() == FiendDashHudRules.COOLDOWN_COLOR, "401 ticks read 21 s in the shared grey");
        check(DecreeMageHudRules.line(DecreeMageRules.OPENING_COOLDOWN_TICKS).seconds() == 80
                && DecreeMageHudRules.line(DecreeMageRules.CAST_COOLDOWN_TICKS).seconds() == 65,
                "80 s at the start, 65 s after a decree");

        check(DecreeMageHudRules.showsHud(false, true, 0, true, true, true, false), "the owner sees the line");
        check(!DecreeMageHudRules.showsHud(true, true, 0, true, true, true, false), "F1 hides it");
        check(!DecreeMageHudRules.showsHud(false, false, 0, true, true, true, false), "no line outside an ACTIVE round");
        check(!DecreeMageHudRules.showsHud(false, true, 5, true, true, true, false), "no line during the fade");
        check(!DecreeMageHudRules.showsHud(false, true, 0, false, true, true, false), "no line without the train HUD");
        check(!DecreeMageHudRules.showsHud(false, true, 0, true, false, true, false), "another role has no line");
        check(!DecreeMageHudRules.showsHud(false, true, 0, true, true, false, false), "a dead owner has no line");
        check(!DecreeMageHudRules.showsHud(false, true, 0, true, true, true, true), "a swallowed owner has no line");
        check(DecreeMageHudRules.rowX(480, 100) == FiendDashHudRules.rowX(480, 100)
                && DecreeMageHudRules.rowY(480, 270, 100, 9, true) == FiendDashHudRules.rowY(480, 270, 100, 9, true)
                && DecreeMageHudRules.measuredSeconds(3) == FiendDashHudRules.measuredSeconds(3),
                "the line takes the shared corner layout");
        context.complete();
    }

    /**
     * A banner types two characters a tick, fades in over 9 ticks and out over 13, and banners stack in rows, then
     * columns, under whatever stands at the top centre.
     * 横幅每刻打出两个字，9 刻淡入、13 刻淡出；多条横幅先按行再按列堆叠，并排在顶部正中已有内容的下方。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theDomainBannersTypeFadeAndStack(TestContext context) {
        check(DecreeBannerRules.revealCount(0, 11) == 0 && DecreeBannerRules.revealCount(1, 11) == 2
                && DecreeBannerRules.revealCount(5, 11) == 10 && DecreeBannerRules.revealCount(6, 11) == 11
                && DecreeBannerRules.revealCount(999, 11) == 11 && DecreeBannerRules.revealCount(-3, 11) == 0,
                "two characters a tick, never more than the line");

        float opacity = 0.0F;
        int in = 0;
        while (opacity < 1.0F) {
            opacity = DecreeBannerRules.fade(opacity, true);
            in++;
        }
        int out = 0;
        while (opacity > 0.0F) {
            opacity = DecreeBannerRules.fade(opacity, false);
            out++;
        }
        check(in == 9 && out == 13, "9 ticks in, 13 ticks out, got " + in + " / " + out);
        check(DecreeBannerRules.fade(1.0F, true) == 1.0F && DecreeBannerRules.fade(0.0F, false) == 0.0F,
                "the opacity stays in 0..1");

        check(DecreeBannerRules.top(0) == 20, "the first banner's text starts at 20 with nothing above");
        check(DecreeBannerRules.top(10) == 20, "something short above leaves it there");
        int under = DecreeBannerRules.top(40);
        check(under - DecreeBannerRules.GLOW_ABOVE > 40, "under the task compass, glow included: " + under);

        int rows = DecreeBannerRules.rows(270, 20);
        check(rows == 4, "a 270 px screen holds four banners in a column, got " + rows);
        check(DecreeBannerRules.rows(40, 20) == 1, "never less than one row");
        check(DecreeBannerRules.columns(1, rows) == 1 && DecreeBannerRules.columns(4, rows) == 1
                && DecreeBannerRules.columns(5, rows) == 2, "a fifth banner opens a second column");
        check(DecreeBannerRules.cellWidth(480, 1) == 400 && DecreeBannerRules.cellWidth(480, 2) == 232,
                "a cell is at most 400 wide and columns share the screen");
        check(DecreeBannerRules.cellX(0, rows, 1, 400, 480) == 40, "one column is centred");
        check(DecreeBannerRules.cellX(3, rows, 2, 232, 480) == 8 && DecreeBannerRules.cellX(4, rows, 2, 232, 480) == 240,
                "the fifth banner is in the second column");
        check(DecreeBannerRules.cellY(0, rows, 20) == 20 && DecreeBannerRules.cellY(3, rows, 20) == 98
                && DecreeBannerRules.cellY(4, rows, 20) == 20, "26 px a row, then back to the top");

        check(DecreeBannerRules.seconds(220) == 11 && DecreeBannerRules.seconds(140) == 7
                && DecreeBannerRules.seconds(1) == 1 && DecreeBannerRules.seconds(0) == 0, "seconds round up");
        check(DecreeBannerRules.textAlpha(1.0F) == 255 && DecreeBannerRules.textAlpha(0.0F) == 0, "the text alpha");
        int glow = DecreeBannerRules.glowAlpha(0.0F, 1.0F);
        check(glow == 22 && DecreeBannerRules.glowAlpha(0.0F, 0.0F) == 0, "the glow rests at 22 and fades with the banner");
        for (int age = 0; age < 120; age++) {
            int breathing = DecreeBannerRules.glowAlpha(age, 1.0F);
            check(breathing >= 17 && breathing <= 27, "the glow breathes within 22 ± 5");
        }
        check(DecreeBannerRules.argb(300, 0x12345678) == 0xFF345678 && DecreeBannerRules.argb(-1, 0xFFFFFF) == 0x00FFFFFF,
                "alpha is clamped and the colour keeps 24 bits");
        context.complete();
    }

    /**
     * The cast: 0.65 s of white-gold wash from alpha 42, 0.45 s of camera tremble from 2.2 cm, both dying by a square.
     * 施放：0.65 秒的白金色曝光（透明度自 42 起），0.45 秒的镜头震颤（自 2.2 厘米起），两者都按平方衰减。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theCastFlashesAndShakesBriefly(TestContext context) {
        check(DecreeBannerRules.flashAlpha(0.0D) == 42, "the wash starts at alpha 42");
        check(DecreeBannerRules.flashAlpha(0.325D) == 10, "a quarter of it at half time");
        check(DecreeBannerRules.flashAlpha(0.65D) == 0 && DecreeBannerRules.flashAlpha(5.0D) == 0
                && DecreeBannerRules.flashAlpha(-1.0D) == 0 && DecreeBannerRules.flashAlpha(Double.NaN) == 0,
                "nothing after 0.65 s or without a cast");
        check(DecreeBannerRules.FLASH_RGB == 0xFFF2CC, "white-gold");
        check(Math.abs(DecreeBannerRules.cameraPressure(0.0D) - 0.022F) < 1.0E-6F, "2.2 cm at the cast");
        check(DecreeBannerRules.cameraPressure(0.2D) > 0.0F && DecreeBannerRules.cameraPressure(0.2D) < 0.022F,
                "less afterwards");
        check(DecreeBannerRules.cameraPressure(0.45D) == 0.0F && DecreeBannerRules.cameraPressure(-1.0D) == 0.0F
                && DecreeBannerRules.cameraPressure(Double.NaN) == 0.0F, "nothing after 0.45 s or without a cast");
        context.complete();
    }

    /**
     * Inside a domain its caster is outlined; inside a 禁止隐身 domain so is every invisible player within 15 blocks of
     * the caster, and nobody else.
     * 身处领域内时其施法者被描边；身处“禁止隐身”领域内时，距施法者 15 格内的每名隐身玩家同样被描边，此外没有任何人。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aDomainOutlinesItsCasterAndTheInvisible(TestContext context) {
        int none = DecreeOutlineRules.NONE;
        check(DecreeOutlineRules.CASTER_COLOR == 0xEED796 && DecreeOutlineRules.INVISIBLE_COLOR == 0xFFF2CC
                && none == -1, "the caster in the role's gold, the invisible in white-gold");
        check(DecreeOutlineRules.color(true, true, false, false, false, Double.NaN) == 0xEED796,
                "the caster of any domain the viewer stands in");
        check(DecreeOutlineRules.color(true, true, true, true, false, 0.0D) == 0xEED796,
                "an invisible caster is still the caster");
        check(DecreeOutlineRules.color(false, true, true, true, false, 1.0D) == none,
                "a viewer outside the domain sees nothing extra");
        check(DecreeOutlineRules.color(true, false, false, false, false, 1.0D) == none,
                "a visible bystander is not outlined");
        check(DecreeOutlineRules.color(true, false, false, true, false, 1.0D) == none,
                "another decree reveals no invisible player");
        check(DecreeOutlineRules.color(true, false, true, true, false, 1.0D) == 0xFFF2CC,
                "禁止隐身 reveals an invisible player near the caster");
        check(DecreeOutlineRules.color(true, false, true, true, false, 225.0D) == 0xFFF2CC,
                "the edge of the 15 blocks is inside");
        check(DecreeOutlineRules.color(true, false, true, true, false, 225.01D) == none, "past 15 blocks: nothing");
        check(DecreeOutlineRules.color(true, false, true, true, true, 1.0D) == none, "a spectator is never revealed");
        check(DecreeOutlineRules.color(true, false, true, false, false, 1.0D) == none,
                "a visible player needs no reveal");
        check(DecreeOutlineRules.color(true, false, true, true, false, Double.NaN) == none,
                "a caster this client has not loaded reveals nobody");

        check(DecreeOutlineRules.revealsInvisible(true, true, true, false, 100.0D), "the Phantom's veto is lifted here");
        check(!DecreeOutlineRules.revealsInvisible(false, true, true, false, 100.0D)
                && !DecreeOutlineRules.revealsInvisible(true, false, true, false, 100.0D)
                && !DecreeOutlineRules.revealsInvisible(true, true, false, false, 100.0D)
                && !DecreeOutlineRules.revealsInvisible(true, true, true, true, 100.0D)
                && !DecreeOutlineRules.revealsInvisible(true, true, true, false, 400.0D),
                "and nowhere else");
        context.complete();
    }

    /**
     * Every text of the list, the corner, the banners and the voice exists in both languages with the arguments the
     * client passes, and the guide page lists the sixteen decrees and their shared price.
     * 词库、角落、横幅与念白的每条文字在两种语言中都存在，且参数个数与客户端传入的一致；指南页列出十六条律令及其统一价格。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void everyTextIsTranslatedAndTheGuidePageListsTheDecrees(TestContext context) {
        for (String language : new String[]{"zh_cn", "en_us"}) {
            JsonObject lang = lang(language);
            expect(lang, language, DecreeScreenRules.TITLE_KEY, 0);
            expect(lang, language, DecreeScreenRules.HINT_KEY, 0);
            expect(lang, language, DecreeScreenRules.CONFIRM_KEY, 0);
            expect(lang, language, DecreeScreenRules.WORD_PRICE_KEY, 2);
            expect(lang, language, DecreeScreenRules.WORD_USED_KEY, 1);
            expect(lang, language, DecreeScreenRules.BALANCE_KEY, 1);
            expect(lang, language, DecreeScreenRules.COOLDOWN_KEY, 1);
            for (Status status : Status.values()) {
                expect(lang, language, status.key(), 0);
            }
            // The button draws the word over its price: both lines are cut at this separator.
            // 按钮把词语画在价格上方：两行都在这个分隔符处切开。
            check(lang.get(DecreeScreenRules.WORD_PRICE_KEY).getAsString().contains(" · ")
                    && lang.get(DecreeScreenRules.WORD_USED_KEY).getAsString().contains(" · "),
                    language + ": the word and its price are separated by \" · \"");
            expect(lang, language, DecreeMageHudRules.READY_KEY, 1);
            expect(lang, language, DecreeMageHudRules.COOLDOWN_KEY, 1);
            expect(lang, language, DecreeBannerRules.PROHIBITED_KEY, 1);
            expect(lang, language, DecreeBannerRules.REMAINING_KEY, 1);
            // DecreeImpactFx.SPEECH_KEY; that class loads client classes. / DecreeImpactFx.SPEECH_KEY；该类会加载客户端类。
            expect(lang, language, "speech.sparkdlc.decree_mage", 1);
            expect(lang, language, "role.desc.decree_mage", 0);
        }
        JsonObject zh = lang("zh_cn");
        check(zh.get(DecreeScreenRules.TITLE_KEY).getAsString().equals("此地禁止______")
                && zh.get(DecreeBannerRules.PROHIBITED_KEY).getAsString().equals("此地已被禁止%s行为")
                && zh.get(DecreeBannerRules.REMAINING_KEY).getAsString().equals("剩余%s秒")
                && zh.get("speech.sparkdlc.decree_mage").getAsString().equals("此地，禁止%s。"),
                "StarRailExpress's wording is kept");

        check("roles.civilian".equals(GuidebookNavigation.roleGroup("sparkdlc:decree_mage")),
                "the guide lists the page among the civilians");
        String page = read("assets/sparkdlc/guidebook/roles/sparkdlc/decree_mage.json");
        JsonObject entry = JsonParser.parseString(page).getAsJsonObject().getAsJsonArray("entries").get(0)
                .getAsJsonObject();
        check(entry.get("id").getAsString().equals("sparkdlc:decree_mage") && entry.get("order").getAsInt() == 34
                && entry.get("color").getAsString().equals("#EED796"), "the page's id, order and colour");
        List<String> bullets = new ArrayList<>();
        for (JsonElement block : entry.getAsJsonArray("pages").get(0).getAsJsonObject().getAsJsonArray("blocks")) {
            JsonObject line = block.getAsJsonObject();
            if ("bullet".equals(line.get("type").getAsString())) {
                bullets.add(line.get("text").getAsString());
            }
        }
        String price = Decree.COST + " 金币";
        check(bullets.stream().anyMatch(line -> line.startsWith("每条律令") && line.contains(" " + price)),
                "the guide gives the shared decree price: " + price);
        List<String> labels = bullets.stream().map(line -> line.split("[：。]", 2)[0]).toList();
        for (Decree decree : Decree.values()) {
            String word = zh.get(decree.translationKey()).getAsString();
            check(labels.contains(word) || labels.contains(word + "（" + price + "）"), "the guide page lists " + word);
        }
        String text = String.join("\n", bullets);
        check(text.contains("80 秒") && text.contains("65 秒") && text.contains("15 格") && text.contains("15 秒"),
                "and the role's own numbers");
        context.complete();
    }

    private static void expect(JsonObject lang, String language, String key, int arguments) {
        check(lang.has(key), language + " lacks " + key);
        check(placeholders(lang.get(key).getAsString()) == arguments,
                language + " " + key + " takes " + arguments + " argument(s)");
    }

    private static JsonObject lang(String language) {
        return JsonParser.parseString(read("assets/sparkdlc/lang/" + language + ".json")).getAsJsonObject();
    }

    private static String read(String resource) {
        Path path = FabricLoader.getInstance().getModContainer("sparkdlc").orElseThrow()
                .findPath(resource)
                .orElseThrow(() -> new GameTestException("no resource " + resource));
        try {
            return Files.readString(path, StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new GameTestException("cannot read " + resource + ": " + exception);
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
