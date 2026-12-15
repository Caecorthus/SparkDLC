package dev.caecorthus.sparkdlc.client.codex.gui;

import dev.caecorthus.sparkdlc.client.codex.CodexClient;
import dev.caecorthus.sparkdlc.client.codex.roles.RoleCatalog;
import dev.caecorthus.sparkdlc.client.codex.roles.TraitCatalog;
import dev.caecorthus.sparkdlc.client.codex.ui.Theme;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import com.mojang.authlib.GameProfile;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.PlayerSkinDrawer;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.util.SkinTextures;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 身份图鉴：
 * 左边选身份 → 右边列出这个身份能用的词条，多选 → 左下角一键复制「锁身份 + 加词条」指令。
 */
public final class RoleListScreen extends Screen {

    private static final int ROW = 13;
    private static final int TRAIT_ROW = 12;

    private final Screen parent;
    private final List<RoleCatalog.Entry> entries = new ArrayList<>();
    private final List<RoleCatalog.Entry> filtered = new ArrayList<>();
    private final List<TraitCatalog.Entry> traits = new ArrayList<>();
    private final Set<String> selectedTraits = new LinkedHashSet<>();
    private String notice = "";
    private long noticeAt;
    private boolean dlcOnly = true;
    private boolean choosingTarget;
    /** The confirmed target, null for the operator themself (@s). / 已确认的目标，null 表示自己（@s）。 */
    private String targetName;
    /** The picker's own choice, applied only on Execute: a name, or self. / 选择面板自己的选择，仅在点执行时生效：玩家名或自己。 */
    private String pickedName;
    private boolean pickedSelf;
    private TextFieldWidget targetSearch;
    private int targetPage;
    private static final int PICK_COLS = 6;
    private static final int PICK_ROWS = 3;

    private TextFieldWidget search;
    private RoleCatalog.Entry selected;
    private int panelX;
    private int panelY;
    private int panelW;
    private int panelH;
    private int listTop;
    private int listBottom;
    private int listRight;
    private int traitLeft;
    private int traitTop;
    private int traitBottom;
    private int scroll;
    private int maxScroll;
    private int traitScroll;
    private int traitMaxScroll;
    private int buttonX;
    private int buttonY;
    private int buttonW;
    private int buttonH;
    private String copied = "";
    private long copiedAt;
    private dev.caecorthus.sparkdlc.client.codex.roles.SelfStatus.Info self;
    private long selfAt;

    public RoleListScreen(Screen parent) {
        super(Text.literal("身份图鉴"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        RoleCatalog.reload();
        entries.clear();
        entries.addAll(RoleCatalog.all());

        panelW = Math.min(432, this.width - 12);
        panelH = Math.min(240, this.height - 8);
        panelX = (this.width - panelW) / 2;
        panelY = (this.height - panelH) / 2;

        if (Boolean.getBoolean("sparkdlc.codex.debugdemo")) {
            entries.clear();
            entries.addAll(DemoData.roles());
        }

        search = new TextFieldWidget(this.textRenderer, panelX + 12, panelY + 26, panelW - 24, 14, Text.literal("搜索"));
        search.setMaxLength(40);
        search.setDrawsBackground(false);
        search.setPlaceholder(Text.literal("搜索身份：中文名 / 注册名 / 命名空间…"));
        search.setChangedListener(s -> {
            scroll = 0;
            applyFilter();
        });
        addDrawableChild(search);

        targetSearch = new TextFieldWidget(this.textRenderer, panelX + 12, panelY + 26, panelW - 24, 14, Text.literal("搜索玩家"));
        targetSearch.setMaxLength(16);
        targetSearch.setDrawsBackground(false);
        targetSearch.setPlaceholder(Text.literal("搜索玩家名…"));
        targetSearch.setChangedListener(s -> targetPage = 0);
        targetSearch.setVisible(false);
        addDrawableChild(targetSearch);

        listTop = panelY + 62;
        listBottom = panelY + panelH - 26;
        listRight = panelX + (panelW * 45) / 100;
        traitLeft = listRight + 8;
        traitTop = listTop + 12;
        traitBottom = listBottom;
        buttonX = panelX + 12;
        buttonY = panelY + panelH - 22;
        buttonW = 116;
        buttonH = 14;

        applyFilter();
    }

    private void applyFilter() {
        filtered.clear();
        String q = search == null ? "" : search.getText().trim().toLowerCase();
        for (RoleCatalog.Entry entry : entries) {
            if (dlcOnly && !isDlc(entry)) {
                continue;
            }
            if (q.isEmpty()
                    || entry.name().toLowerCase().contains(q)
                    || entry.id().toLowerCase().contains(q)
                    || entry.ns().toLowerCase().contains(q)) {
                filtered.add(entry);
            }
        }
        filtered.sort(java.util.Comparator
                .comparing((RoleCatalog.Entry e) -> isDlc(e) ? 0 : 1)
                .thenComparing(RoleCatalog.Entry::ns)
                .thenComparing(RoleCatalog.Entry::name));
        int visible = Math.max(1, (listBottom - listTop) / ROW);
        maxScroll = Math.max(0, filtered.size() - visible);
        scroll = Math.max(0, Math.min(scroll, maxScroll));
        if (selected == null || (dlcOnly && !isDlc(selected))) {
            if (!filtered.isEmpty()) {
                select(filtered.get(0));
            }
        }
    }

    private static boolean isDlc(RoleCatalog.Entry entry) {
        String ns = entry.ns() == null ? "" : entry.ns().toLowerCase(java.util.Locale.ROOT);
        return ns.contains("dlc");
    }

    private static String fullId(TraitCatalog.Entry trait) {
        return trait.ns() + ":" + trait.id();
    }

    private void select(RoleCatalog.Entry entry) {
        selected = entry;
        traitScroll = 0;
        rebuildTraits();
        selectedTraits.clear();
    }

    /**
     * The traits an operator lock of the selected role can hold, from the trait registry (see TraitCatalog).
     * 所选身份的管理员锁定能持有的词条，取自词条注册表（见 TraitCatalog）。
     */
    private void rebuildTraits() {
        traits.clear();
        if (selected == null) {
            return;
        }
        RoleCatalog.Entry entry = selected;
        if (Boolean.getBoolean("sparkdlc.codex.debugdemo")) {
            traits.addAll(DemoData.traits(entry.faction()));
        } else {
            traits.addAll(TraitCatalog.forRole(entry));
        }
        int visible = Math.max(1, (traitBottom - traitTop) / TRAIT_ROW);
        traitMaxScroll = Math.max(0, traits.size() - visible);
        traitScroll = Math.max(0, Math.min(traitScroll, traitMaxScroll));
    }

    private static String shortNs(String ns) {
        String s = ns;
        if (s.startsWith("spark")) {
            s = s.substring(5);
        }
        if (s.endsWith("roles")) {
            s = s.substring(0, s.length() - 5);
        }
        return s;
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        Theme.backdrop(context);
        Theme.panel(context, panelX, panelY, panelW, panelH);
        super.render(context, mouseX, mouseY, delta);

        Theme.card(context, panelX + 10, panelY + 23, panelW - 20, 18, Theme.CARD_SUNK);
        Theme.outline(context, panelX + 10, panelY + 23, panelW - 20, 18,
                search != null && search.isFocused() ? 0x99F2B04A : 0x22FFFFFF);

        Theme.text(context, "身份图鉴", panelX + 12, panelY + 8, Theme.ACCENT);
        drawSelfLine(context);
        Theme.textRight(context, filtered.size() + " / " + entries.size(), panelX + panelW - 14, panelY + 8, Theme.TEXT_DIM);

        // 「DLC / 全部」切换（默认只看 DLC 身份）
        int chipW = 40;
        int chipX = panelX + panelW - 14 - this.textRenderer.getWidth(filtered.size() + " / " + entries.size()) - chipW - 10;
        int chipY = panelY + 6;
        boolean chipHover = mouseX >= chipX && mouseX < chipX + chipW && mouseY >= chipY && mouseY < chipY + 11;
        Theme.card(context, chipX, chipY, chipW, 11,
                dlcOnly ? Theme.ACCENT : (chipHover ? Theme.CARD_HOVER : Theme.CARD));
        Theme.text(context, dlcOnly ? "DLC" : "全部", chipX + 7, chipY + 2,
                dlcOnly ? 0xFF1A1310 : Theme.TEXT_DIM);

        if (choosingTarget) {
            renderTargetPicker(context, mouseX, mouseY);
        } else {
            renderRoles(context, mouseX, mouseY);
            renderTraits(context, mouseX, mouseY);
            renderButton(context, mouseX, mouseY);
        }

        if (!choosingTarget) {
            int hintX = buttonX + 84 + 6 + 52 + 10;
            Theme.textClipped(context, "Esc 关闭 · 滚轮翻页 · 点词条多选",
                    hintX, buttonY + 3, panelX + panelW - 12 - hintX, Theme.TEXT_DIM);
        }

        if (!notice.isEmpty() && System.currentTimeMillis() - noticeAt < 6000) {
            Theme.textClipped(context, notice, panelX + 12, panelY + panelH - 36, panelW - 24, Theme.DANGER);
        } else if (!copied.isEmpty() && System.currentTimeMillis() - copiedAt < 3000) {
            Theme.textClipped(context, "已复制：" + copied, panelX + 12, panelY + panelH - 36, panelW - 24, Theme.OK);
        }
    }

    private void renderRoles(DrawContext context, int mouseX, int mouseY) {
        int width = listRight - panelX - 12;
        int visible = Math.max(1, (listBottom - listTop) / ROW);
        int end = Math.min(filtered.size(), scroll + visible);
        for (int i = scroll; i < end; i++) {
            RoleCatalog.Entry entry = filtered.get(i);
            int y = listTop + (i - scroll) * ROW;
            boolean hover = mouseX >= panelX + 8 && mouseX < listRight && mouseY >= y && mouseY < y + ROW;
            boolean active = selected != null && selected.id().equals(entry.id()) && selected.ns().equals(entry.ns());
            if (active) {
                Theme.card(context, panelX + 8, y, width + 2, ROW - 1, 0x55F2B04A);
            } else if (hover) {
                Theme.card(context, panelX + 8, y, width + 2, ROW - 1, Theme.CARD_HOVER);
            }
            Theme.textClipped(context, shortNs(entry.ns()), panelX + 12, y + 3, 34, 0xFF8C7660);
            Theme.textClipped(context, entry.name(), panelX + 48, y + 3,
                    width - 46 - this.textRenderer.getWidth(entry.id()) - 6,
                    active ? 0xFFFFF6E8 : Theme.TEXT);
            Theme.textRight(context, entry.id(), listRight - 6, y + 3, Theme.ACCENT);
        }
        if (filtered.isEmpty()) {
            Theme.text(context, entries.isEmpty() ? "未检测到身份" : "没有匹配的身份", panelX + 12, listTop + 6, Theme.TEXT_DIM);
        }
        if (maxScroll > 0) {
            int barX = listRight - 4;
            int barH = listBottom - listTop;
            context.fill(barX, listTop, barX + 3, listBottom, 0x44000000);
            int thumbH = Math.max(6, barH * visible / Math.max(1, filtered.size()));
            int thumbY = listTop + (barH - thumbH) * scroll / Math.max(1, maxScroll);
            context.fill(barX, thumbY, barX + 3, thumbY + thumbH, Theme.ACCENT);
        }
    }

    private void renderTraits(DrawContext context, int mouseX, int mouseY) {
        if (selected == null) {
            Theme.text(context, "← 先选一个身份", traitLeft, traitTop + 4, Theme.TEXT_DIM);
            return;
        }
        String head = "词条 · " + selected.name() + "（" + traits.size() + " 条"
                + (selectedTraits.isEmpty() ? "" : " · 已选 " + selectedTraits.size()) + "）";
        Theme.textClipped(context, head, traitLeft, traitTop - 11,
                panelW - (traitLeft - panelX) - 14, Theme.ACCENT_SOFT);

        int visible = Math.max(1, (traitBottom - traitTop) / TRAIT_ROW);
        int end = Math.min(traits.size(), traitScroll + visible);
        for (int i = traitScroll; i < end; i++) {
            TraitCatalog.Entry trait = traits.get(i);
            int y = traitTop + (i - traitScroll) * TRAIT_ROW;
            boolean hover = mouseX >= traitLeft && mouseX < panelX + panelW - 12 && mouseY >= y && mouseY < y + TRAIT_ROW;
            String full = fullId(trait);
            boolean checked = selectedTraits.contains(full);
            java.util.List<String> clash = checked ? java.util.List.of()
                    : dev.caecorthus.sparkdlc.client.codex.roles.TraitConflicts.conflictsWith(selectedTraits, full);
            if (hover) {
                Theme.card(context, traitLeft - 2, y, panelX + panelW - 12 - traitLeft + 2, TRAIT_ROW - 1, Theme.CARD_HOVER);
            }
            int boxX = traitLeft;
            int boxY = y + 2;
            context.fill(boxX, boxY, boxX + 8, boxY + 8, checked ? Theme.ACCENT : 0xFF000000);
            Theme.outline(context, boxX, boxY, 8, 8, checked ? Theme.ACCENT : 0xFF5A4736);
            if (checked) {
                context.fill(boxX + 2, boxY + 2, boxX + 6, boxY + 6, 0xFF140F0B);
            }
            int nameColor = checked ? 0xFFFFF6E8 : (clash.isEmpty() ? Theme.TEXT : 0xFF7A6A5A);
            int idWidth = this.textRenderer.getWidth(trait.id());
            int idX = panelX + panelW - 14 - idWidth;
            int tagWidth = this.textRenderer.getWidth("互斥");
            int nameRight = clash.isEmpty() ? idX - 8 : idX - 10 - tagWidth;
            Theme.textClipped(context, trait.name(), boxX + 12, y + 2,
                    Math.max(20, nameRight - (boxX + 12)), nameColor);
            if (!clash.isEmpty()) {
                Theme.textRight(context, "互斥", idX - 10, y + 2, Theme.DANGER);
            }
            Theme.text(context, trait.id(), idX, y + 2, 0xFF8C7660);
        }
        if (traits.isEmpty()) {
            Theme.text(context, "该身份没有可用词条", traitLeft, traitTop + 4, Theme.TEXT_DIM);
        }

        if (traitMaxScroll > 0) {
            int barX = panelX + panelW - 12;
            int barH = traitBottom - traitTop;
            context.fill(barX, traitTop, barX + 3, traitBottom, 0x44000000);
            int thumbH = Math.max(6, barH * visible / Math.max(1, traits.size()));
            int thumbY = traitTop + (barH - thumbH) * traitScroll / Math.max(1, traitMaxScroll);
            context.fill(barX, thumbY, barX + 3, thumbY + thumbH, Theme.ACCENT);
        }
    }

    private void renderButton(DrawContext context, int mouseX, int mouseY) {
        boolean enabled = selected != null && selected.forceable();

        int execX = buttonX;
        int execW = 84;
        boolean execHover = mouseX >= execX && mouseX < execX + execW && mouseY >= buttonY && mouseY < buttonY + buttonH;
        int execBg = !enabled ? Theme.CARD_SUNK : (execHover ? Theme.ACCENT : Theme.ACCENT_SOFT);
        Theme.card(context, execX, buttonY, execW, buttonH, execBg);
        centered(context, "执行", execX, execW, buttonY + 3, enabled ? 0xFF1A1310 : Theme.TEXT_DIM);

        int copyX = execX + execW + 6;
        int copyW = 52;
        boolean copyHover = mouseX >= copyX && mouseX < copyX + copyW && mouseY >= buttonY && mouseY < buttonY + buttonH;
        int copyBg = !enabled ? Theme.CARD_SUNK : (copyHover ? Theme.CARD_HOVER : Theme.CARD);
        Theme.card(context, copyX, buttonY, copyW, buttonH, copyBg);
        centered(context, "复制", copyX, copyW, buttonY + 3, enabled ? Theme.ACCENT : Theme.TEXT_DIM);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        if (button != 0) {
            return false;
        }
        if (choosingTarget) {
            return handlePickerClick(mouseX, mouseY);
        }
        // 执行按钮：先选目标
        if (mouseX >= buttonX && mouseX < buttonX + 84 && mouseY >= buttonY && mouseY < buttonY + buttonH) {
            if (requireForceable()) {
                openTargetPicker();
            }
            return true;
        }
        // 复制按钮
        int copyX = buttonX + 84 + 6;
        if (mouseX >= copyX && mouseX < copyX + 52 && mouseY >= buttonY && mouseY < buttonY + buttonH) {
            if (requireForceable()) {
                copyCommand();
            }
            return true;
        }
        // DLC / 全部 切换
        int chipW = 40;
        int chipX = panelX + panelW - 14 - this.textRenderer.getWidth(filtered.size() + " / " + entries.size()) - chipW - 10;
        int chipY = panelY + 6;
        if (mouseX >= chipX && mouseX < chipX + chipW && mouseY >= chipY && mouseY < chipY + 11) {
            dlcOnly = !dlcOnly;
            scroll = 0;
            applyFilter();
            return true;
        }
        // 右侧词条多选
        int traitRows = Math.max(1, (traitBottom - traitTop) / TRAIT_ROW);
        if (selected != null && mouseX >= traitLeft && mouseX < panelX + panelW - 12
                && mouseY >= traitTop && mouseY < traitTop + traitRows * TRAIT_ROW) {
            int index = traitScroll + (int) ((mouseY - traitTop) / TRAIT_ROW);
            if (index >= 0 && index < traits.size()) {
                String refusal = toggleTrait(traits.get(index));
                if (refusal != null) {
                    notice = refusal;
                    noticeAt = System.currentTimeMillis();
                }
                return true;
            }
        }
        // 左侧身份
        int roleRows = Math.max(1, (listBottom - listTop) / ROW);
        if (mouseX >= panelX + 8 && mouseX < listRight && mouseY >= listTop && mouseY < listTop + roleRows * ROW) {
            int index = scroll + (int) ((mouseY - listTop) / ROW);
            if (index >= 0 && index < filtered.size()) {
                select(filtered.get(index));
                return true;
            }
        }
        return false;
    }

    /**
     * Ticks or unticks a trait; returns why a tick was refused (a clash, or no free slot left), else null. Free traits
     * (those that take no slot) can always join, as the server's lock accepts them past three.
     * 勾选或取消勾选一个词条；被拒绝时返回原因（互斥，或已没有空余槽位），否则返回 null。免费词条（不占槽位）总能加入，服务端锁定
     * 在三条之外也接受它们。
     */
    private String toggleTrait(TraitCatalog.Entry trait) {
        String id = fullId(trait);
        if (selectedTraits.remove(id)) {
            return null;
        }
        java.util.List<String> clash = dev.caecorthus.sparkdlc.client.codex.roles.TraitConflicts.conflictsWith(selectedTraits, id);
        if (!clash.isEmpty()) {
            return "与已选的 " + String.join("、", clash) + " 互斥，不能同时选";
        }
        if (trait.occupiesSlot() && occupiedSlots() >= SparkTraitsApi.maxTraitSlots()) {
            return "最多锁定 " + SparkTraitsApi.maxTraitSlots() + " 个占槽词条";
        }
        selectedTraits.add(id);
        return null;
    }

    private int occupiedSlots() {
        int count = 0;
        for (TraitCatalog.Entry trait : traits) {
            if (selectedTraits.contains(fullId(trait)) && trait.occupiesSlot()) {
                count++;
            }
        }
        return count;
    }

    /**
     * Whether the selected role can be locked with /wathe:forceRole; says why not otherwise (a special role such as the
     * Wraith, a language-file row, or a path another role shadows).
     * 所选身份能否用 /wathe:forceRole 锁定；不能时说明原因（冤魂等特殊身份、语言文件兜底条目，或被另一身份占用的路径）。
     */
    private boolean requireForceable() {
        if (selected != null && selected.forceable()) {
            return true;
        }
        notice = "该身份无法用 /wathe:forceRole 锁定";
        noticeAt = System.currentTimeMillis();
        return false;
    }

    /** 拼出「锁身份 + 加词条」的指令（不带前导斜杠，逐条发送用）。 */
    private boolean handlePickerClick(double mouseX, double mouseY) {
        List<PlayerListEntry> players = pickerPlayers();
        int perPage = PICK_COLS * PICK_ROWS;
        int pages = Math.max(1, (players.size() + perPage - 1) / perPage);
        targetPage = Math.max(0, Math.min(targetPage, pages - 1));
        int startIdx = targetPage * perPage;
        int endIdx = Math.min(players.size(), startIdx + perPage);

        int gridTop = panelY + 50;
        int cellW = Math.min(56, (panelW - 24) / PICK_COLS);
        int cellH = 52;
        for (int i = startIdx; i < endIdx; i++) {
            int rel = i - startIdx;
            int cx = panelX + 12 + (rel % PICK_COLS) * cellW;
            int cy = gridTop + (rel / PICK_COLS) * cellH;
            if (mouseX >= cx && mouseX < cx + cellW - 2 && mouseY >= cy && mouseY < cy + cellH - 2) {
                GameProfile profile = players.get(i).getProfile();
                pickedName = profile == null ? null : profile.getName();
                pickedSelf = false;
                notice = "已选择目标：" + pickedName + "（再点执行发送）";
                noticeAt = System.currentTimeMillis();
                return true;
            }
        }

        int pageY = panelY + panelH - 22;
        int prevX = panelX + 12;
        int nextX = panelX + 12 + 20;
        if (mouseY >= pageY && mouseY < pageY + 14) {
            if (mouseX >= prevX && mouseX < prevX + 18) {
                targetPage = Math.max(0, targetPage - 1);
                return true;
            }
            if (mouseX >= nextX && mouseX < nextX + 18) {
                targetPage = Math.min(pages - 1, targetPage + 1);
                return true;
            }
        }

        int bx = panelX + panelW - 12 - 46 * 3 - 12;
        if (mouseY >= pageY && mouseY < pageY + 14) {
            // 自己
            if (mouseX >= bx && mouseX < bx + 46) {
                pickedName = null;
                pickedSelf = true;
                notice = "目标已设为：自己(@s)";
                noticeAt = System.currentTimeMillis();
                return true;
            }
            // 执行
            if (mouseX >= bx + 52 && mouseX < bx + 104) {
                if (!pickedSelf && pickedName == null) {
                    notice = "先点一个头像选目标，或者点「自己」";
                    noticeAt = System.currentTimeMillis();
                    return true;
                }
                targetName = pickedSelf ? null : pickedName;
                closeTargetPicker();
                executeCommands();
                return true;
            }
            // 取消
            if (mouseX >= bx + 110 && mouseX < bx + 156) {
                closeTargetPicker();
                return true;
            }
        }
        return true;
    }

    private java.util.List<String> buildCommands() {
        java.util.List<String> list = new java.util.ArrayList<>();
        if (selected == null) {
            return list;
        }
        String who = targetName == null || targetName.isEmpty() ? "@s" : targetName;
        list.add("wathe:forceRole " + who + " " + selected.id());
        for (String traitId : selectedTraits) {
            list.add("sparkdlc addTrait " + traitId + " " + who);
        }
        return list;
    }

    /** 打开目标选择面板（先选人，再点执行）。 */
    private void openTargetPicker() {
        if (selected == null) {
            return;
        }
        choosingTarget = true;
        targetPage = 0;
        pickedName = null;
        pickedSelf = false;
        if (targetSearch != null) {
            targetSearch.setVisible(true);
            targetSearch.setText("");
            targetSearch.setFocused(true);
        }
        if (search != null) {
            search.setVisible(false);
            search.setFocused(false);
        }
    }

    private void closeTargetPicker() {
        choosingTarget = false;
        if (targetSearch != null) {
            targetSearch.setVisible(false);
        }
        if (search != null) {
            search.setVisible(true);
        }
        if (targetSearch != null) {
            targetSearch.setFocused(false);
        }
    }

    /** 在线玩家（含自己），按搜索过滤。 */
    private List<PlayerListEntry> pickerPlayers() {
        List<PlayerListEntry> out = new ArrayList<>();
        if (this.client == null || this.client.getNetworkHandler() == null) {
            return out;
        }
        String q = targetSearch == null ? "" : targetSearch.getText().trim().toLowerCase();
        for (PlayerListEntry entry : this.client.getNetworkHandler().getPlayerList()) {
            GameProfile profile = entry.getProfile();
            String name = profile == null ? "" : profile.getName();
            if (q.isEmpty() || name.toLowerCase().contains(q)) {
                out.add(entry);
            }
        }
        out.sort(java.util.Comparator.comparing(e -> e.getProfile() == null ? "" : e.getProfile().getName()));
        return out;
    }

    private void renderTargetPicker(DrawContext context, int mouseX, int mouseY) {
        Theme.text(context, "选择目标（点头像高亮，再点执行发送）", panelX + 12, panelY + 8, Theme.ACCENT);

        int gridTop = panelY + 50;
        List<PlayerListEntry> players = pickerPlayers();
        int perPage = PICK_COLS * PICK_ROWS;
        int pages = Math.max(1, (players.size() + perPage - 1) / perPage);
        targetPage = Math.max(0, Math.min(targetPage, pages - 1));
        int startIdx = targetPage * perPage;
        int endIdx = Math.min(players.size(), startIdx + perPage);

        int cellW = Math.min(56, (panelW - 24) / PICK_COLS);
        int cellH = 52;

        for (int i = startIdx; i < endIdx; i++) {
            PlayerListEntry entry = players.get(i);
            GameProfile profile = entry.getProfile();
            String name = profile == null ? "?" : profile.getName();
            int rel = i - startIdx;
            int cx = panelX + 12 + (rel % PICK_COLS) * cellW;
            int cy = gridTop + (rel / PICK_COLS) * cellH;

            boolean hover = mouseX >= cx && mouseX < cx + cellW - 2 && mouseY >= cy && mouseY < cy + cellH - 2;
            boolean picked = pickedName != null && pickedName.equals(name);
            Theme.card(context, cx, cy, cellW - 2, cellH - 2, picked ? 0x66F2B04A : (hover ? Theme.CARD_HOVER : Theme.CARD));
            if (picked) {
                Theme.outline(context, cx, cy, cellW - 2, cellH - 2, Theme.ACCENT);
            }

            int headSize = 28;
            int headX = cx + (cellW - 2 - headSize) / 2;
            int headY = cy + 4;
            try {
                SkinTextures textures = this.client == null ? null
                        : this.client.getSkinProvider().getSkinTextures(profile);
                if (textures != null) {
                    PlayerSkinDrawer.draw(context, textures, headX, headY, headSize);
                }
            } catch (Throwable ignored) {
                // 皮肤没拿到就只显示名字
            }
            Theme.textClipped(context, name, cx + 3, cy + 36, cellW - 8, picked ? 0xFFFFF6E8 : Theme.TEXT);
        }

        if (players.isEmpty()) {
            Theme.text(context, "没有在线玩家（单机存档就只有你自己）", panelX + 12, gridTop + 8, Theme.TEXT_DIM);
        }

        // 翻页
        int pageY = panelY + panelH - 22;
        int prevX = panelX + 12;
        int nextX = panelX + 12 + 20;
        Theme.card(context, prevX, pageY, 18, 14, Theme.CARD);
        Theme.text(context, "‹", prevX + 6, pageY + 3, Theme.ACCENT);
        Theme.card(context, nextX, pageY, 18, 14, Theme.CARD);
        Theme.text(context, "›", nextX + 6, pageY + 3, Theme.ACCENT);
        Theme.text(context, (targetPage + 1) + " / " + pages, nextX + 24, pageY + 3, Theme.TEXT_DIM);

        // 自己 / 执行 / 取消
        int bx = panelX + panelW - 12 - 46 * 3 - 12;
        int selfW = 46;
        Theme.card(context, bx, pageY, selfW, 14, pickedSelf ? Theme.ACCENT : Theme.CARD);
        Theme.text(context, "自己", bx + 10, pageY + 3, pickedSelf ? 0xFF1A1310 : Theme.TEXT_DIM);

        int execX = bx + selfW + 6;
        boolean ready = pickedSelf || pickedName != null;
        Theme.card(context, execX, pageY, 52, 14, ready ? Theme.ACCENT_SOFT : Theme.CARD_SUNK);
        Theme.text(context, "执行", execX + 14, pageY + 3, ready ? 0xFF1A1310 : Theme.TEXT_DIM);

        int cancelX = execX + 52 + 6;
        Theme.card(context, cancelX, pageY, 46, 14, Theme.CARD);
        Theme.text(context, "取消", cancelX + 10, pageY + 3, Theme.TEXT_DIM);

        Theme.textClipped(context, "目标：" + (pickedSelf ? "自己(@s)" : pickedName == null ? "未选择" : pickedName),
                panelX + 12 + 90, pageY + 3, panelW - 220, Theme.TEXT_DIM);
    }

    /** 复制成多行文本（给外部用；游戏聊天框一次只能执行一条）。 */
    private void copyCommand() {
        java.util.List<String> commands = buildCommands();
        if (commands.isEmpty() || this.client == null) {
            return;
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < commands.size(); i++) {
            if (i > 0) {
                sb.append('\n');
            }
            sb.append('/').append(commands.get(i));
        }
        this.client.keyboard.setClipboard(sb.toString());
        copied = commands.size() + " 条指令（多行，聊天框不能一次粘贴执行）";
        copiedAt = System.currentTimeMillis();
    }

    /** 逐条帮你执行（需要 OP；聊天框一次一条，这里按 tick 间隔发）。 */
    private void executeCommands() {
        java.util.List<String> commands = buildCommands();
        if (commands.isEmpty()) {
            return;
        }
        if (this.client == null || this.client.player == null
                || this.client.player.networkHandler == null) {
            notice = "不在对局中，无法执行（可以先复制）";
            noticeAt = System.currentTimeMillis();
            return;
        }
        CodexClient.send(commands);
        notice = "开始执行 " + commands.size() + " 条指令…";
        noticeAt = System.currentTimeMillis();
    }

    /** 身份注册表是延迟填充的：一旦运行时可读到身份，重建列表与词条（阵营也就有了）。 */
    private void refreshRuntimeCatalog() {
        int runtime = RoleCatalog.runtimeCount();
        if (runtime == lastRuntime) {
            return;
        }
        lastRuntime = runtime;
        if (runtime <= 0) {
            return;
        }
        RoleCatalog.reload();
        String keepId = selected == null ? null : selected.id();
        String keepNs = selected == null ? null : selected.ns();
        entries.clear();
        entries.addAll(RoleCatalog.all());
        applyFilter();
        if (keepId != null) {
            for (RoleCatalog.Entry entry : entries) {
                if (entry.id().equals(keepId) && entry.ns().equals(keepNs)) {
                    select(entry);
                    break;
                }
            }
        }
    }
    private int lastRuntime = -1;

    @Override
    public void tick() {
        super.tick();
        refreshRuntimeCatalog();
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        int step = (int) Math.signum(verticalAmount);
        if (mouseX >= traitLeft && traitMaxScroll > 0) {
            traitScroll = Math.max(0, Math.min(traitMaxScroll, traitScroll - step * 2));
            return true;
        }
        if (maxScroll > 0) {
            scroll = Math.max(0, Math.min(maxScroll, scroll - step * 2));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        // A focused search box takes every key but Escape, so typing a name never closes the codex.
        // 搜索框获得焦点时接收除 Esc 以外的全部按键，输入名字时不会关闭图鉴。
        boolean typing = (search != null && search.isFocused()) || (targetSearch != null && targetSearch.isFocused());
        if (keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE) {
            if (choosingTarget) {
                closeTargetPicker();
            } else {
                this.close();
            }
            return true;
        }
        if (!typing && CodexClient.matchesOpenKey(keyCode, scanCode)) {
            this.close();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    /** 调试用：直接填入搜索词。 */
    public void debugSetSearch(String q) {
        if (search != null) {
            search.setText(q);
            applyFilter();
        }
    }

    /** 调试用：选中某个身份（按注册名）。 */
    public void debugSelect(String id) {
        for (RoleCatalog.Entry entry : entries) {
            if (entry.id().equals(id)) {
                select(entry);
                return;
            }
        }
    }

    /** 调试用：切换某个词条。 */
    public void debugToggleTrait(String traitId) {
        for (TraitCatalog.Entry trait : traits) {
            if (fullId(trait).equals(traitId)) {
                toggleTrait(trait);
                return;
            }
        }
    }

    /** 在给定宽度里居中绘制一行文字。 */
    private void centered(DrawContext context, String text, int x, int width, int y, int color) {
        int textWidth = this.textRenderer.getWidth(text);
        Theme.text(context, text, x + Math.max(0, (width - textWidth) / 2), y, color);
    }

    private void drawSelfLine(DrawContext context) {
        long now = System.currentTimeMillis();
        if (self == null || now - selfAt > 1000L) {
            self = dev.caecorthus.sparkdlc.client.codex.roles.SelfStatus.read();
            selfAt = now;
        }
        String text;
        int color;
        if (self.roleId().isEmpty()) {
            text = "我：未分配身份 / 不在对局";
            color = Theme.TEXT_DIM;
        } else {
            text = "我：" + self.roleName() + " (" + self.roleId() + ")";
            color = Theme.ACCENT;
        }
        Theme.textClipped(context, text, panelX + 12, panelY + 42, panelW - 24, color);
    }

    public void close() {
        if (this.client != null) {
            this.client.setScreen(parent);
        }
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
