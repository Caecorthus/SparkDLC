package dev.caecorthus.sparkdlc.client.guidebook;

import dev.caecorthus.sparkdlc.guidebook.GuidebookEntry;
import dev.caecorthus.sparkdlc.guidebook.content.GuidebookBlock;
import dev.caecorthus.sparkdlc.guidebook.content.GuidebookBlockType;
import dev.caecorthus.sparkdlc.guidebook.content.GuidebookRun;
import dev.caecorthus.sparkdlc.guidebook.content.GuidebookTone;
import java.util.ArrayList;
import java.util.List;

/**
 * The blocks of a guide entry's article, the one recipe every reader of the guide typesets (the full guide, the
 * inventory's role drawer and trait cards, the self-select opening screen): the entry's authored pages joined by a
 * spacer, or, for an entry without authored pages (a role or trait discovered from a registry), one paragraph per
 * page key (its summary when it has none).
 * 指南条目正文的内容块，所有阅读指南的界面（完整指南、背包的身份抽屉与词条卡、自选开局界面）共用的同一做法：条目的人工页面以空行
 * 相接；没有人工页面的条目（从注册表发现的身份或词条）则每个页面键一段（没有页面键时用其简介）。
 */
public final class GuidebookArticles {
    private GuidebookArticles() {
    }

    public static List<GuidebookBlock> blocks(GuidebookEntry entry) {
        List<GuidebookBlock> blocks = new ArrayList<>();
        if (entry.pages().isEmpty()) {
            List<String> keys = entry.pageKeys().isEmpty() ? List.of(entry.summaryKey()) : entry.pageKeys();
            for (String key : keys) {
                blocks.add(paragraph(key));
            }
        } else {
            for (var page : entry.pages()) {
                if (!blocks.isEmpty()) {
                    blocks.add(new GuidebookBlock(GuidebookBlockType.SPACER, List.of()));
                }
                blocks.addAll(page.blocks());
            }
        }
        return blocks;
    }

    /** One plain paragraph of a translated key. / 一段取自翻译键的普通段落。 */
    public static GuidebookBlock paragraph(String key) {
        return new GuidebookBlock(GuidebookBlockType.PARAGRAPH,
                List.of(GuidebookRun.translated(key, false, false, GuidebookTone.DEFAULT)));
    }
}
