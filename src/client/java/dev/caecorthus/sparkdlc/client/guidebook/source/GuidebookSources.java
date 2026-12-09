package dev.caecorthus.sparkdlc.client.guidebook.source;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.guidebook.source.SourceArchive;
import dev.caecorthus.sparkdlc.guidebook.source.SourceFile;
import dev.caecorthus.sparkdlc.guidebook.source.SourceIndex;
import dev.caecorthus.sparkdlc.guidebook.source.SourceOrigin;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resource.Resource;
import net.minecraft.resource.ResourceManager;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The source code behind guidebook pages ("查看源码"): one zip resource the build puts into the jar
 * ({@code gradle/guidebook-source.gradle}, from {@code tools/guidebook-source/map.tsv}). A zip, because a resource id
 * cannot hold an upper-case Java file name. A resource reload only remembers the resource; the zip is read the first
 * time a page asks whether it has source, and one file is unpacked the first time it is shown. A missing or broken
 * zip means that no entry has source: one logged error, never a crash.
 * 指南页面背后的源码（“查看源码”）：构建放入 jar 的一个 zip 资源（{@code gradle/guidebook-source.gradle}，依据
 * {@code tools/guidebook-source/map.tsv}）。用 zip 是因为资源 id 不能包含大写的 Java 文件名。资源重载时只记下这个资源；
 * 页面第一次询问是否有源码时才读取 zip，某个文件第一次显示时才解压。zip 缺失或损坏即视为所有条目都没有源码：
 * 只记录一条错误，绝不崩溃。
 */
public final class GuidebookSources {
    public static final Identifier RESOURCE = Identifier.of(SparkDLC.MOD_ID, "guidebook_source/sources.zip");
    private static final Logger LOGGER = LoggerFactory.getLogger("SparkDLC/Guidebook");

    private static @Nullable Resource resource;
    private static boolean loaded;
    private static SourceIndex index = SourceIndex.EMPTY;
    private static @Nullable SourceArchive archive;
    /** Texts already unpacked; a file that could not be read is remembered as absent. 已解压的文本；读不出的文件记为缺失。 */
    private static final Map<SourceFile, Optional<String>> TEXTS = new HashMap<>();

    private GuidebookSources() {
    }

    /** Called on every client resource reload; cheap. 每次客户端资源重载时调用；开销很小。 */
    public static synchronized void reload(ResourceManager manager) {
        resource = manager.getResource(RESOURCE).orElse(null);
        loaded = false;
        index = SourceIndex.EMPTY;
        archive = null;
        TEXTS.clear();
    }

    public static boolean has(String entryId) {
        return !files(entryId).isEmpty();
    }

    /** The entry's files in viewer order; empty when it has none. 条目的文件，按查看器顺序；没有时为空。 */
    public static synchronized List<SourceFile> files(String entryId) {
        load();
        return index.files(entryId);
    }

    public static synchronized @Nullable SourceOrigin origin(String originId) {
        load();
        return index.origin(originId);
    }

    /** The file's text exactly as bundled; null when the zip does not hold it. 文件的原样文本；zip 中没有时为 null。 */
    public static synchronized @Nullable String text(SourceFile file) {
        load();
        SourceArchive current = archive;
        if (current == null) {
            return null;
        }
        return TEXTS.computeIfAbsent(file, key -> {
            String text = current.text(SourceArchive.entryName(key));
            if (text == null) {
                LOGGER.error("Guidebook source {} does not hold {}", RESOURCE, SourceArchive.entryName(key));
            }
            return Optional.ofNullable(text);
        }).orElse(null);
    }

    private static void load() {
        if (loaded) {
            return;
        }
        loaded = true;
        Resource current = resource;
        if (current == null) {
            LOGGER.error("Guidebook source {} is missing; no page offers its source", RESOURCE);
            return;
        }
        try (InputStream input = current.getInputStream()) {
            SourceArchive opened = SourceArchive.open(input.readAllBytes());
            String indexJson = opened.text(SourceArchive.INDEX);
            if (indexJson == null) {
                throw new IllegalArgumentException("no " + SourceArchive.INDEX);
            }
            index = SourceIndex.parse(indexJson);
            archive = opened;
        } catch (IOException | RuntimeException exception) {
            LOGGER.error("Could not read guidebook source {}; no page offers its source", RESOURCE, exception);
        }
    }
}
