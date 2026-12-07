package dev.caecorthus.sparkdlc.guidebook.source;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jetbrains.annotations.Nullable;

/**
 * The {@code index.json} of the bundled source archive: which files belong to which guidebook entry, in viewer order,
 * and what each origin is. Written by the build ({@code gradle/guidebook-source.gradle}) from
 * {@code tools/guidebook-source/map.tsv}; never authored by hand.
 * 随包源码压缩包中的 {@code index.json}：每个指南条目对应哪些文件（按查看器中的顺序），以及各出处的信息。
 * 由构建（{@code gradle/guidebook-source.gradle}）根据 {@code tools/guidebook-source/map.tsv} 生成，不手写。
 */
public final class SourceIndex {
    /** No entry has source. 没有任何条目带源码。 */
    public static final SourceIndex EMPTY = new SourceIndex(Map.of(), Map.of());

    private final Map<String, SourceOrigin> origins;
    private final Map<String, List<SourceFile>> entries;

    private SourceIndex(Map<String, SourceOrigin> origins, Map<String, List<SourceFile>> entries) {
        this.origins = origins;
        this.entries = entries;
    }

    /**
     * Parses {@code {"origins": {id: {name, version, repository, license}}, "entries": {entry id: [{origin, path}]}}}.
     * Throws {@link IllegalArgumentException} on a malformed document, like {@code GuidebookJsonParser}.
     * 解析上述结构；文档格式错误时抛出 {@link IllegalArgumentException}，与 {@code GuidebookJsonParser} 一致。
     */
    public static SourceIndex parse(String indexJson) {
        try {
            JsonObject root = JsonParser.parseString(indexJson).getAsJsonObject();
            Map<String, SourceOrigin> origins = new LinkedHashMap<>();
            for (Map.Entry<String, JsonElement> origin : root.getAsJsonObject("origins").entrySet()) {
                JsonObject json = origin.getValue().getAsJsonObject();
                origins.put(origin.getKey(), new SourceOrigin(
                        origin.getKey(),
                        json.get("name").getAsString(),
                        json.get("version").getAsString(),
                        json.get("repository").getAsString(),
                        json.get("license").getAsString()
                ));
            }
            Map<String, List<SourceFile>> entries = new LinkedHashMap<>();
            for (Map.Entry<String, JsonElement> entry : root.getAsJsonObject("entries").entrySet()) {
                List<SourceFile> files = new ArrayList<>();
                for (JsonElement element : entry.getValue().getAsJsonArray()) {
                    JsonObject json = element.getAsJsonObject();
                    files.add(new SourceFile(json.get("origin").getAsString(), json.get("path").getAsString()));
                }
                entries.put(entry.getKey(), List.copyOf(files));
            }
            return new SourceIndex(Map.copyOf(origins), Map.copyOf(entries));
        } catch (RuntimeException exception) {
            throw new IllegalArgumentException("Malformed guidebook source index", exception);
        }
    }

    /** The entry's files in viewer order; empty when it has none. 条目的文件，按查看器顺序；没有时为空。 */
    public List<SourceFile> files(String entryId) {
        return entries.getOrDefault(entryId, List.of());
    }

    public @Nullable SourceOrigin origin(String originId) {
        return origins.get(originId);
    }
}
