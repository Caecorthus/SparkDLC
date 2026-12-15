package dev.caecorthus.sparkdlc.client.guidebook;

import dev.caecorthus.sparkdlc.client.guidebook.render.GuidebookContentRenderer;
import dev.caecorthus.sparkdlc.client.guidebook.ui.ExpressPaint;
import dev.caecorthus.sparkdlc.client.guidebook.ui.ReaderPainter;
import dev.caecorthus.sparkdlc.client.guidebook.ui.decor.DecorLayer;
import dev.caecorthus.sparkdlc.client.guidebook.ui.decor.DecorSettings;
import dev.caecorthus.sparkdlc.client.guidebook.ui.decor.DrawContextSink;
import dev.caecorthus.sparkdlc.client.guidebook.ui.decor.GuidebookDecorator;
import dev.caecorthus.sparkdlc.client.gui.OwnerInventoryPresenter;
import dev.caecorthus.sparkdlc.client.gui.ZoomedDrawContext;
import dev.caecorthus.sparkdlc.client.ponder.PonderSupport;
import dev.caecorthus.sparkdlc.guidebook.GuidebookCatalog;
import dev.caecorthus.sparkdlc.guidebook.GuidebookEntry;
import dev.caecorthus.sparkdlc.guidebook.GuidebookEntryPoint;
import dev.caecorthus.sparkdlc.guidebook.GuidebookInventoryLayout;
import dev.caecorthus.sparkdlc.guidebook.GuidebookLayout;
import dev.caecorthus.sparkdlc.guidebook.GuidebookLayout.Region;
import dev.caecorthus.sparkdlc.guidebook.GuidebookPanelState;
import dev.caecorthus.sparkdlc.guidebook.content.GuidebookBlock;
import dev.caecorthus.sparkdlc.guidebook.content.GuidebookBlockType;
import dev.caecorthus.sparkdlc.guidebook.content.GuidebookPage;
import dev.caecorthus.sparkdlc.guidebook.content.GuidebookRun;
import dev.caecorthus.sparkdlc.guidebook.content.GuidebookTone;
import dev.caecorthus.sparkdlc.guidebook.decor.DecorRandom;
import dev.caecorthus.sparkdlc.guidebook.decor.DecorSet;
import dev.caecorthus.sparkdlc.guidebook.decor.DecorSetResolver;
import dev.caecorthus.sparkdlc.guidebook.decor.DrawerPaint;
import dev.caecorthus.sparkdlc.guidebook.decor.GuidePalette;
import dev.caecorthus.sparkdlc.guidebook.decor.PixelBuffer;
import dev.doctor4t.wathe.client.gui.screen.ingame.LimitedInventoryScreen;
import dev.doctor4t.wathe.client.gui.screen.ingame.LimitedInventoryScreen.StoreItemWidget;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.tooltip.HoveredTooltipPositioner;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.resource.language.TranslationStorage;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Util;
import org.lwjgl.glfw.GLFW;

/**
 * The owner-only role reader beside the live inventory: the guidebook's ticket on dark enamel (chapter plate, 2x title,
 * faction decor) in a resizable drawer on the left, with Role / Traits tabs for the round's observed traits, opened and
 * closed by a toggle on its middle edge. The native right-hand trait/skill card is kept. {@link #roleBounds} is the panel's actual on-screen region this frame (the animated one), so hit
 * tests and outside assertions read the visible rectangle; {@link #layout}'s role region keeps the fully expanded
 * target geometry. The fold state and the animation live in statics for the client's lifetime, so reopening the
 * inventory shows the remembered state directly without a flash of the other.
 * 背包左侧的本人身份阅读区：深色搪瓷底板上的指南车票（扉画、2 倍标题、阵营点缀）放在可调宽度的抽屉里，“身份 / 词条”两个标签页
 * 分别显示身份与本局已观察到的词条，由中部边缘的开关展开或收起。右侧原生的词条/技能卡片保持不变。{@link #roleBounds} 为本帧面板在屏幕上的实际区域（动画中的区域），命中测试与外部断言
 * 读取可见矩形；{@link #layout} 的 role 区域保持完全展开的目标几何。折叠状态与动画进度是客户端生命周期的静态量，
 * 重开背包直接呈现记忆状态，不会闪现另一种状态。
 */
public final class GuidebookInventoryPanels implements AutoCloseable {
    /** Milliseconds of one fold/unfold pass; reversing midway continues from the current openness. 一次展开/收起的时长。 */
    private static final int OPEN_MS = 200;
    private static final GuidebookPanelState FOLDS = new GuidebookPanelState();
    /** Openness in [0, 1]: 0 folded to the band, 1 fully expanded. Client-lifetime, like the fold itself. 展开度。 */
    private static float openness = 1.0F;
    private static long opennessFrameAt;

    /** Smallest frame that shows the tab band and its lower rule. 可以完整显示标签带与下边线的最小高度。 */
    private static final int BAND_HEIGHT = GuidebookInventoryLayout.BAND_HEIGHT;
    /** Leave a full, unscaled line for the guide key. 为完整指南按键提示留一行原字号空间。 */
    private static final int FULL_GUIDE_FOOTER = 14;

    private final Screen parent;
    /** The sidebar's decorator with a narrower plate threshold: the panel shrinks as a whole at GUI scale 3, so its
     * plate stays readable where the centered guide would drop it. 侧栏点缀使用更小的扉画阈值：GUI 缩放 3 时面板
     * 整体缩小，居中指南会省略扉画的宽度下这里仍清晰。 */
    private final GuidebookDecorator decorator = new GuidebookDecorator(40);
    private final DecorLayer surface = new DecorLayer("sparkdlc_sidebar_surface");
    private final List<SectionHit> sectionHits = new ArrayList<>();
    private final GuidebookSidebarTraits traitReader = new GuidebookSidebarTraits();
    private Region roleTabBounds = new Region(0, 0, 0, 0);
    private Region traitsTabBounds = new Region(0, 0, 0, 0);
    private Region contentBounds = new Region(0, 0, 0, 0);
    private Region bannerBounds = new Region(0, 0, 0, 0);
    private ReaderPainter.Sheet currentSheet;
    private int bodyOrigin;
    private int contentHeight;
    private GuidebookInventoryLayout layout = GuidebookInventoryLayout.compute(0, 0, List.of());
    private List<Region> previousObstacles = List.of();
    private int layoutWidth = -1;
    private int layoutHeight = -1;
    private ContentKey key;
    private Article role;
    private List<OrderedText> waiting = List.of();
    /** Actual on-screen region of the panel this frame (the animated rect). 本帧面板实际屏幕区域。 */
    private Region roleBounds = new Region(0, 0, 0, 0);
    /** Actual on-screen region of the fold band this frame, for the click toggle. 本帧标题带的实际屏幕区域。 */
    private Region bandBounds = new Region(0, 0, 0, 0);
    /** Expanded target rect this frame (width/height before the animation). 本帧完全展开的目标矩形。 */
    private Region expandedBounds = new Region(0, 0, 0, 0);
    private int roleScroll;
    private int preferredWidth = -1;
    private double canvasZoom = 1.0;
    private boolean resizing;
    private double resizeOffset;
    private Region resizeBounds = new Region(0, 0, 0, 0);
    private static long resizeCursor;
    private boolean ownsCursor;

    public GuidebookInventoryPanels(Screen parent) {
        this.parent = parent;
        // Wathe rebuilds the inventory on every open: reopening shows the remembered fold state directly, never a
        // mid-animation leftover of the previous screen. 每次打开背包都新建界面：重开直接呈现记忆的折叠状态，
        // 不延续上一个界面未完成的动画。
        openness = FOLDS.roleFolded() ? 0.0F : 1.0F;
        opennessFrameAt = 0;
    }

    public static boolean enabled(Screen screen) {
        MinecraftClient client = MinecraftClient.getInstance();
        return screen instanceof LimitedInventoryScreen && client.world != null && client.player != null
                && GuidebookClientState.entryPoint(client) == GuidebookEntryPoint.LIMITED_INVENTORY
                && GuidebookClientState.session().roundActive();
    }

    /** Release the decorator's textures when the screen is discarded. 界面销毁时释放点缀纹理。 */
    @Override
    public void close() {
        decorator.close();
        surface.close();
        resizing = false;
        if (ownsCursor) GLFW.glfwSetCursor(MinecraftClient.getInstance().getWindow().getHandle(), 0);
        ownsCursor = false;
    }

    public void render(DrawContext context, int mouseX, int mouseY) {
        if (!enabled(parent)) {
            roleBounds = bandBounds = expandedBounds = resizeBounds = new Region(0, 0, 0, 0);
            updateCursor(false);
            return;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        GuidebookClientState.tick(client);
        TextRenderer font = client.textRenderer;
        canvasZoom = ZoomedDrawContext.guiZoom();
        int width = (int) Math.ceil(parent.width * canvasZoom);
        int height = (int) Math.ceil(parent.height * canvasZoom);
        List<Region> occupied = obstacles(font).stream()
                .map(bounds -> GuidebookInventoryLayout.canvas(bounds, canvasZoom)).toList();
        if (layoutWidth != width || layoutHeight != height || preferredWidth != FOLDS.roleWidth()
                || !occupied.equals(previousObstacles)) {
            layout = GuidebookInventoryLayout.drawer(width, height, FOLDS.roleWidth(), occupied);
            previousObstacles = occupied;
            layoutWidth = width;
            layoutHeight = height;
            preferredWidth = FOLDS.roleWidth();
        }
        prepare(client, font);
        tickOpenness();
        context.getMatrices().push();
        try {
            context.getMatrices().translate(0, 0, 100);
            drawRole(context, font, mouseX, mouseY);
        } finally {
            context.getMatrices().pop();
        }
        updateCursor(resizing || resizeBounds.contains(mouseX, mouseY));
    }

    private List<Region> obstacles(TextRenderer font) {
        List<Region> occupied = new ArrayList<>();
        // The top-left corner reserves nothing: the mood flag, task rows and sanity are pure HUD text the reader may
        // cover (the user reads the role page over them; they answer no clicks here), and the interactive body figure
        // is drawn beside the equipment slots while the inventory is open (since 2026-12-07), as a child widget below.
        // 左上角不保留任何区域：心情旗帜、任务行与理智是纯 HUD 文本，阅读区可以覆盖（它们不响应点击）；可交互的身体示意图在背包打开时
        // 画在装备槽位旁（自 2026-12-07 起），作为下方的子控件处理。
        occupied.add(new Region((parent.width - 176) / 2, (parent.height - 32) / 2 - 22, 176, 54));
        for (var child : parent.children()) {
            if (!(child instanceof ClickableWidget widget) || !widget.visible) continue;
            if (widget instanceof StoreItemWidget item) {
                int priceWidth = Math.max(font.getWidth(item.entry.price() + ""), font.getWidth("9999 "));
                var price = HoveredTooltipPositioner.INSTANCE.getPosition(parent.width, parent.height,
                        item.getX() - 4 - priceWidth / 2, item.getY() - 9, priceWidth, 8);
                int left = Math.min(item.getX() - 7, price.x() - 4) - 2;
                int top = Math.min(item.getY() - 7, price.y() - 4) - 2;
                int right = Math.max(item.getX() + 23, price.x() + priceWidth + 4) + 2;
                int bottom = Math.max(item.getY() + 23, price.y() + 12) + 2;
                occupied.add(new Region(left, top, right - left, bottom - top));
            } else {
                occupied.add(GuidebookLayout.widgetObstacle(widget.getX(), widget.getY(), widget.getWidth(), widget.getHeight()));
            }
        }
        var skill = OwnerInventoryPresenter.guideObstacle(parent);
        if (skill != null) occupied.add(new Region(skill.x(), skill.y(), skill.width(), skill.height()));
        return occupied;
    }

    private void prepare(MinecraftClient client, TextRenderer font) {
        GuidebookCatalog catalog = GuidebookResources.catalog(client);
        TranslationStorage translations = GuidebookResources.chineseTranslations(client);
        String roleId = GuidebookClientState.session().currentRoleId().orElse(null);
        int measure = measure(layout.role().width() - GuidebookInventoryLayout.DRAWER_RAIL);
        traitReader.prepare(catalog, translations, font, measure, GuidebookClientState.session().observedTraitIds(),
                FOLDS, value -> translations.hasTranslation(value) ? translations.get(value) : Text.translatable(value).getString());
        ContentKey next = new ContentKey(catalog, translations, font, measure, roleId, FOLDS.sectionRevision());
        if (next.equals(key)) return;
        if (!Objects.equals(key == null ? null : key.roleId(), roleId)) roleScroll = 0;
        key = next;
        GuidebookEntry entry = roleId == null ? null : catalog.find(roleId).orElse(null);
        role = entry == null ? null : article(entry, font, measure);
        waiting = entry == null ? font.wrapLines(Text.translatable("guidebook.sparkdlc.inventory.waiting"), measure)
                : List.of();
    }

    /** Keep 13 px margins normally. In a narrow inventory gap let the text borrow their inner edges.
     * 通常留 13 像素边距，背包空隙过窄时把部分边距让给文字。 */
    private static int measure(int width) {
        return Math.max(24, Math.max(width - 26, Math.min(40, width - 10)));
    }

    private Article article(GuidebookEntry entry, TextRenderer font, int measure) {
        List<GuidebookBlock> blocks = new ArrayList<>();
        if (entry.pages().isEmpty()) {
            List<String> keys = entry.pageKeys().isEmpty() ? List.of(entry.summaryKey()) : entry.pageKeys();
            for (String translation : keys) blocks.add(new GuidebookBlock(GuidebookBlockType.PARAGRAPH,
                    List.of(GuidebookRun.translated(translation, false, false, GuidebookTone.DEFAULT))));
        } else {
            for (GuidebookPage page : entry.pages()) {
                if (!blocks.isEmpty()) blocks.add(new GuidebookBlock(GuidebookBlockType.SPACER, List.of()));
                blocks.addAll(page.blocks());
            }
        }
        // Cache title wrapping with the body. The caption shows the name only (owner 2026-12-14: no new text).
        // 标题随正文缓存换行结果。标题栏只显示名称（所有者 2026-12-14：不新增文字）。
        int titleX = DrawerPaint.titleInset(measure);
        List<OrderedText> title = font.wrapLines(Text.literal(translate(entry.nameKey())),
                Math.max(1, (measure - titleX - 2) / 2));
        var content = GuidebookSidebarContent.layout(entry.id(), blocks, font, measure, this::translate, FOLDS);
        return new Article(entry.id(), title, titleX,
                DecorSetResolver.forEntry(entry), content.body(), content.sections());
    }

    private String translate(String key) {
        if (this.key != null && this.key.translations().hasTranslation(key)) return this.key.translations().get(key);
        return Text.translatable(key).getString();
    }

    /** Advance the fold animation by wall clock, towards the remembered fold state. 按墙钟推进展开度。 */
    private static void tickOpenness() {
        long now = Util.getMeasuringTimeMs();
        long step = opennessFrameAt == 0 ? 0 : Math.min(1000, now - opennessFrameAt);
        opennessFrameAt = now;
        float target = FOLDS.roleFolded() ? 0.0F : 1.0F;
        float delta = step / (float) OPEN_MS;
        if (openness < target) openness = Math.min(target, openness + delta);
        else if (openness > target) openness = Math.max(target, openness - delta);
    }

    /** Smoothstep easing over the monotone openness, so reversals never jump. 平滑缓动；中途反向不跳变。 */
    private static float eased(float t) {
        return t * t * (3.0F - 2.0F * t);
    }

    private static Region physical(Region rect, double zoom) {
        return GuidebookInventoryLayout.screen(rect, zoom);
    }

    private void drawSurface(DrawContext context, int x, int y, int width, int height) {
        long seed = GuidebookClientState.session().roundSeed();
        SurfaceKey texture = new SurfaceKey(width, height, seed, DecorSettings.density());
        if (!surface.isCurrent(texture)) {
            PixelBuffer pixels = new PixelBuffer(width, height);
            DrawerPaint.surface(pixels, width, height, seed, DecorSettings.enabled());
            surface.update(texture, pixels);
        }
        context.draw();
        surface.draw(context, x, y);
    }

    private void drawToggle(DrawContext context, TextRenderer font, Region button, boolean hovered) {
        context.draw(() -> {
            String action = Text.translatable(FOLDS.roleFolded() ? "guidebook.sparkdlc.inventory.open"
                    : "guidebook.sparkdlc.inventory.collapse").getString();
            int[] letters = action.codePoints().toArray();
            boolean caption = letters.length == 2 && button.height() >= 35;
            DrawerPaint.toggle(new DrawContextSink(context), button, FOLDS.roleFolded(), hovered, caption);
            if (caption) {
                for (int i = 0; i < letters.length; i++) {
                    String glyph = new String(Character.toChars(letters[i]));
                    context.drawText(font, glyph, button.x() + (button.width() - font.getWidth(glyph)) / 2,
                            button.y() + 15 + i * 10, GuidePalette.TEXT, false);
                }
            }
        });
    }

    private void drawRole(DrawContext context, TextRenderer font, int mouseX, int mouseY) {
        sectionHits.clear();
        traitReader.clearHits();
        roleTabBounds = traitsTabBounds = new Region(0, 0, 0, 0);
        bannerBounds = new Region(0, 0, 0, 0);
        Region area = layout.role();
        if (area.width() < GuidebookInventoryLayout.DRAWER_RAIL || area.height() < BAND_HEIGHT) {
            roleBounds = bandBounds = contentBounds = expandedBounds = resizeBounds = new Region(0, 0, 0, 0);
            return;
        }
        float open = eased(openness);
        Region visible = GuidebookInventoryLayout.drawerBounds(area, open);
        Region button = GuidebookInventoryLayout.drawerToggle(area, open);
        expandedBounds = area;
        contentBounds = physical(visible, canvasZoom);
        bandBounds = physical(button, canvasZoom);
        roleBounds = visible.width() == 0 ? bandBounds : physical(new Region(area.x(), area.y(),
                visible.width() + button.width(), area.height()), canvasZoom);
        resizeBounds = FOLDS.roleFolded() || openness < 0.99F ? new Region(0, 0, 0, 0)
                : physical(new Region(visible.right() - GuidebookInventoryLayout.RESIZE_EDGE, visible.y(),
                        GuidebookInventoryLayout.RESIZE_EDGE, visible.height()), canvasZoom);
        ZoomedDrawContext zc = new ZoomedDrawContext(context, canvasZoom, 0, 0);
        double mx = zc.mouseX(mouseX), my = zc.mouseY(mouseY);
        int bodyWidth = area.width() - GuidebookInventoryLayout.DRAWER_RAIL;
        int slideX = visible.right() - bodyWidth;
        String fullGuide = area.height() >= BAND_HEIGHT + FULL_GUIDE_FOOTER + 3 ? fullGuideHint(font, bodyWidth) : null;
        int footer = fullGuide == null ? 0 : FULL_GUIDE_FOOTER;
        // The sheet has its own 11 px margins. The outer scissor still stops at the moving edge.
        // 纸页自带 11 像素边距，外层裁剪始终止于移动边缘。
        int textWidth = measure(bodyWidth);
        int sheetX = slideX + (bodyWidth - textWidth) / 2 - 11;
        currentSheet = new ReaderPainter.Sheet(sheetX, area.y() + 24, textWidth + 22, area.height() - 27 - footer);
        if (visible.width() > 0) {
            zc.enableScissor(visible.x(), visible.y(), visible.right(), visible.bottom());
            try {
                drawSurface(zc, slideX, area.y(), bodyWidth, area.height());
                drawTabs(zc, font, slideX, area.y(), bodyWidth, mx, my);
                if (FOLDS.traitsSelected()) {
                    DecorSet set = role == null ? DecorSetResolver.forRole(null) : role.set();
                    decorator.drawPaperWatermark(zc, currentSheet, set, GuidebookClientState.session().roundSeed(),
                            GuidebookDecorator.SIDEBAR_WATERMARK_MINT);
                    traitReader.draw(zc, font, currentSheet, FOLDS, mx, my, canvasZoom, openness > 0.99F);
                } else drawSheet(zc, font, currentSheet, mx, my);
                if (fullGuide != null) drawFullGuideHint(zc, font, fullGuide, slideX, currentSheet.bottom(), bodyWidth);
            } finally {
                zc.disableScissor();
            }
        }
        drawToggle(zc, font, button, bandBounds.contains(mouseX, mouseY));
        if (bandBounds.contains(mouseX, mouseY)) context.drawTooltip(font, toggleTooltip(), mouseX, mouseY);
        else if (resizeBounds.contains(mouseX, mouseY)) context.drawTooltip(font,
                Text.translatable("guidebook.sparkdlc.inventory.resize"), mouseX, mouseY);
    }

    /**
     * The full-guide key line ("按 X 打开完整指南"), or null while the key is unbound. In a round the key is the only
     * way to the whole guide from this inventory. A line too long for the drawer ends in an ellipsis; the whole
     * hint is also in the toggle's tooltip.
     * 完整指南按键提示（“按 X 打开完整指南”），按键未绑定时为 null。对局中这是从背包进入完整指南的唯一途径。
     * 放不下时以省略号结尾，完整文字也在开关的悬停提示里。
     */
    private static String fullGuideHint(TextRenderer font, int width) {
        var key = GuidebookKeybind.keyBinding();
        if (key == null || key.isUnbound()) return null;
        Text label = key.getBoundKeyLocalizedText();
        int room = width - 12;
        String full = Text.translatable("guidebook.sparkdlc.inventory.full_guide", label).getString();
        return ExpressPaint.ellipsize(font, full, room);
    }

    /** Centre on whole pixels, with the complete hint also available on hover. 整像素居中，悬停时还可查看完整提示。 */
    private static void drawFullGuideHint(DrawContext context, TextRenderer font, String line, int x, int top, int width) {
        context.drawText(font, line, x + (width - font.getWidth(line)) / 2, top + 3, GuidePalette.MUTED, false);
    }

    /**
     * The toggle's tooltip, plus the full-guide key while it is bound: in a round that key is the only way to the
     * whole guide from this inventory. 抽屉开关的提示，指南键已绑定时附上它：对局中这是从背包进入完整指南的唯一途径。
     */
    private static List<Text> toggleTooltip() {
        List<Text> lines = new ArrayList<>(2);
        lines.add(Text.translatable(FOLDS.roleFolded()
                ? "guidebook.sparkdlc.inventory.open" : "guidebook.sparkdlc.inventory.collapse"));
        var key = GuidebookKeybind.keyBinding();
        if (key != null && !key.isUnbound()) {
            lines.add(Text.translatable("guidebook.sparkdlc.inventory.full_guide", key.getBoundKeyLocalizedText())
                    .formatted(Formatting.GRAY));
        }
        return lines;
    }

    private void drawTabs(DrawContext context, TextRenderer font, int x, int y, int width, double mouseX, double mouseY) {
        String[] labels = {Text.translatable("guidebook.sparkdlc.inventory.tab_role").getString(),
                Text.translatable("guidebook.sparkdlc.inventory.tab_traits").getString()};
        // At narrow widths the tabs use the whole band except the draggable edge.
        // 窄抽屉把标题带让给标签页，保留可拖动的边缘。
        int pad = width >= 96 ? 12 : GuidebookInventoryLayout.RESIZE_EDGE;
        int tabWidth = Math.min(Math.max(font.getWidth(labels[0]), font.getWidth(labels[1])) + 10, width / 2 - pad);
        int left = x + width - pad - 2 * tabWidth;
        String heading = Text.translatable(FOLDS.traitsSelected() ? "guidebook.sparkdlc.inventory.traits_title"
                : "guidebook.sparkdlc.inventory.role").getString();
        context.draw(() -> {
            DrawContextSink sink = new DrawContextSink(context);
            context.drawText(font, ExpressPaint.ellipsize(font, heading, Math.max(0, left - x - 19)),
                    x + 13, y + 8, GuidePalette.MUTED, false);
            for (int i = 0; i < 2; i++) {
                Region tab = new Region(left + i * tabWidth, y + 2, tabWidth, 20);
                boolean selected = FOLDS.traitsSelected() == (i == 1);
                DrawerPaint.tab(sink, tab, selected, tab.contains(mouseX, mouseY));
                String label = labels[i];
                if (font.getWidth(label) > tab.width() - 2) {
                    label = label.substring(0, label.offsetByCodePoints(0, 1));
                }
                context.drawText(font, label, tab.x() + (tab.width() - font.getWidth(label)) / 2,
                        y + 8, selected ? GuidePalette.NIGHT : GuidePalette.TEXT, false);
                if (openness > 0.99F) {
                    if (i == 0) roleTabBounds = physical(tab, canvasZoom);
                    else traitsTabBounds = physical(tab, canvasZoom);
                }
            }
        });
    }

    private void drawSheet(DrawContext context, TextRenderer font, ReaderPainter.Sheet sheet,
                           double mouseX, double mouseY) {
        Region view = sheet.viewport();
        if (view.width() <= 0 || view.height() <= 0) return;
        context.enableScissor(view.x(), view.y(), view.right(), view.bottom());
        try {
            if (role == null) {
                int y = view.y() + 6;
                for (var line : waiting) {
                    context.drawText(font, line, sheet.textLeft(), y, GuidePalette.MUTED, false);
                    y += GuidebookContentRenderer.LINE_HEIGHT;
                }
                return;
            }
            long seed = DecorRandom.pageSeed(role.id(), GuidebookClientState.session().roundSeed());
            DecorSet set = role.set();
            int bannerHeight = decorator.sidebarBannerHeight(sheet.measure(), set);
            int ticketHeight = Math.max(1, role.title().size()) * (font.fontHeight + 2) * 2 + 10;
            int headerHeight = bannerHeight + ticketHeight + 10;
            contentHeight = headerHeight + role.body().height() + 26;
            roleScroll = clampScroll(roleScroll, Math.max(0, contentHeight - view.height()));
            int origin = view.y() - roleScroll;
            decorator.drawPaperWatermark(context, sheet, set, seed, GuidebookDecorator.SIDEBAR_WATERMARK_MINT);
            if (bannerHeight > 0) {
                Region banner = new Region(sheet.textLeft(), origin + 2, sheet.measure(), bannerHeight);
                bannerBounds = physical(banner, canvasZoom);
                decorator.drawSidebarBanner(context, banner, set, seed);
            }
            Region ticket = new Region(sheet.textLeft(), origin + 2 + bannerHeight, sheet.measure(), ticketHeight);
            bodyOrigin = origin + headerHeight;
            context.draw(() -> {
                if (ticket.bottom() > view.y() && ticket.y() < view.bottom()) {
                    DrawerPaint.ticket(new DrawContextSink(context), ticket, set.theme(), set.colour());
                    context.getMatrices().push();
                    try {
                        context.getMatrices().translate(ticket.x() + role.titleX(), ticket.y() + 7, 0);
                        context.getMatrices().scale(2, 2, 1);
                        for (int i = 0; i < role.title().size(); i++) {
                            context.drawText(font, role.title().get(i), 0, i * (font.fontHeight + 2), GuidePalette.TEXT, false);
                        }
                    } finally {
                        context.getMatrices().pop();
                    }
                }
                for (var section : role.sections()) {
                    int top = bodyOrigin + section.y();
                    int bottom = Math.min(view.bottom(), top + section.height());
                    int clippedTop = Math.max(view.y(), top);
                    if (bottom <= clippedTop || openness < 0.99F) continue;
                    Region row = new Region(sheet.textLeft(), clippedTop, sheet.measure(), bottom - clippedTop);
                    sectionHits.add(new SectionHit(section, physical(row, canvasZoom)));
                    if (row.contains(mouseX, mouseY)) context.fill(row.x(), row.y(), row.right(), row.bottom(), 0x2285E3CB);
                }
                var demo = demoAt(sheet, mouseX, mouseY);
                ReaderPainter.body(context, font, role.body(), sheet.textLeft(), bodyOrigin, view.y(), view.bottom(), demo);
                for (var section : role.sections()) {
                    int y = bodyOrigin + section.y() + 6;
                    if (y + 4 < view.y() || y - 3 >= view.bottom()) continue;
                    int x = sheet.textLeft();
                    context.fill(x, y, x + 7, y + 1, GuidePalette.MINT);
                    if (section.folded()) context.fill(x + 3, y - 3, x + 4, y + 4, GuidePalette.MINT);
                }
                GuidebookSidebarContent.scrollbar(context, sheet, view, contentHeight, roleScroll);
            });
            decorator.drawEndSeal(context, sheet, set, contentHeight - 26, roleScroll);
        } finally {
            context.disableScissor();
        }
    }

    private GuidebookContentRenderer.Demo demoAt(ReaderPainter.Sheet sheet, double mouseX, double mouseY) {
        if (role == null || role.body().demos().isEmpty() || !sheet.viewport().contains(mouseX, mouseY)
                || mouseX < sheet.textLeft() || mouseX >= sheet.textRight()) return null;
        return role.body().demoAt((int) Math.floor(mouseY) - bodyOrigin);
    }

    private static int clampScroll(int value, int max) {
        return Math.max(0, Math.min(value, max));
    }

    public boolean capturesMouse(double x, double y) {
        return enabled(parent) && (resizing || contentBounds.contains(x, y) || bandBounds.contains(x, y));
    }


    public boolean mouseClicked(double x, double y, int button) {
        if (button != 0 || !capturesMouse(x, y)) return false;
        if (bandBounds.contains(x, y)) {
            resizing = false;
            tickOpenness();
            FOLDS.toggleRole();
            return true;
        }
        if (resizeBounds.contains(x, y)) {
            resizing = true;
            resizeOffset = expandedBounds.right() - GuidebookInventoryLayout.DRAWER_RAIL - x * canvasZoom;
            return true;
        }
        if (roleTabBounds.contains(x, y)) {
            FOLDS.selectTraits(false);
            return true;
        }
        if (traitsTabBounds.contains(x, y)) {
            FOLDS.selectTraits(true);
            return true;
        }
        if (FOLDS.traitsSelected()) {
            traitReader.click(x, y, FOLDS);
            return true;
        }
        for (SectionHit hit : sectionHits) if (hit.bounds().contains(x, y)) {
            FOLDS.toggleSection(hit.section().id(), hit.section().index());
            return true;
        }
        if (openness > 0.99F && role != null && currentSheet != null) {
            var demo = demoAt(currentSheet, x * canvasZoom, y * canvasZoom);
            if (demo != null) PonderSupport.play(demo.target(), parent);
        }
        return true;
    }

    public boolean capturesScroll(double x, double y) {
        return enabled(parent) && !FOLDS.roleFolded() && contentBounds.contains(x, y);
    }

    public void mouseScrolled(double x, double y, double vertical) {
        if (!capturesScroll(x, y)) return;
        if (FOLDS.traitsSelected()) traitReader.scroll(vertical);
        else roleScroll = Math.max(0, roleScroll - (int) (vertical * 24));
    }

    public boolean mouseDragged(double x, double y, int button) {
        if (!resizing || button != 0) return false;
        int width = (int) Math.round(x * canvasZoom + resizeOffset - expandedBounds.x())
                + GuidebookInventoryLayout.DRAWER_RAIL;
        FOLDS.setRoleWidth(Math.max(GuidebookInventoryLayout.DRAWER_MIN_WIDTH,
                Math.min(layoutWidth / 2 - GuidebookInventoryLayout.GAP, width)));
        return true;
    }

    public void mouseReleased(int button) {
        if (button == 0) resizing = false;
    }

    private void updateCursor(boolean resize) {
        long window = MinecraftClient.getInstance().getWindow().getHandle();
        if (resize && !ownsCursor) {
            if (resizeCursor == 0) resizeCursor = GLFW.glfwCreateStandardCursor(GLFW.GLFW_HRESIZE_CURSOR);
            GLFW.glfwSetCursor(window, resizeCursor);
            ownsCursor = true;
        } else if (!resize && ownsCursor) {
            GLFW.glfwSetCursor(window, 0);
            ownsCursor = false;
        }
    }

    private record Article(String id, List<OrderedText> title, int titleX,
                           DecorSet set, GuidebookContentRenderer.Layout body,
                           List<GuidebookSidebarContent.Section> sections) { }
    private record SectionHit(GuidebookSidebarContent.Section section, Region bounds) { }
    private record SurfaceKey(int width, int height, long seed, int density) { }

    private record ContentKey(GuidebookCatalog catalog, TranslationStorage translations, TextRenderer font,
                              int measure, String roleId, int sections) { }
}
