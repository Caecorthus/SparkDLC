package dev.caecorthus.sparkdlc.round.mapreset.slime;

import java.nio.file.Path;
import java.util.regex.Pattern;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * Pure filesystem conventions of the hot imports. Everything here is side-effect free.
 *
 * <p>Ordinary {@code <templates>/<ns>~<map>.sparkmap} files and Anvil directories at
 * {@code world/sparkdlc/map-imports/<ns>/<map>/} are discovered directly after copying stabilizes.
 * Both remain in place. Ordinary Anvil imports read saved terrain and components without opening
 * a writable source world. The older explicit staging forms remain supported:
 *
 * <ul>
 *   <li>Vanilla crafting source: {@code world/dimensions/<ns>/<leaf>.importing/} with the sibling
 *   marker {@code <leaf>.importing.ready}. The complete Anvil dimension directory is copied in
 *   first, the marker created last; a scan never reads a half-copied input because the marker is
 *   the only admission ticket.</li>
 *   <li>Template: {@code world/sparkdlc/map-templates/<ns>~<leaf>.importing.sparkmap} with the
 *   sibling marker {@code <ns>~<leaf>.importing.sparkmap.ready}. The superseded nested form
 *   {@code <templates>/<ns>/<leaf>.importing.sparkmap} keeps deriving the same id.</li>
 *   <li>Explicit-staging inbox: {@code world/sparkdlc/map-imports/<ns>/<leaf>.importing/} with
 *   the sibling marker {@code <leaf>.importing.ready} — a complete vanilla Anvil dimension
 *   directory (region/entities/poi/data, optionally level.dat) dropped for users who have no
 *   datapack or configuration to assemble. Unlike the in-place vanilla form the input does not
 *   sit at its final location: a successful import moves the directory into the formal
 *   dimensions tree. When nothing carries the dimension type the inbox resolves to a safe
 *   overworld placeholder instead of stalling as a draft, so the map always reaches the
 *   library and the editor — unconfigured it simply stays closed.</li>
 * </ul>
 *
 * <p>Explicit-staging outcome files, all siblings of the input:
 * {@code <input>.failed} holds a UTF-8 explanation after a rejected or failed import — the admin
 * fixes the input, deletes the failed marker and re-creates the ready marker to retry.
 * Successful imports consume their input (vanilla inputs become the formal world directory,
 * explicit template staging inputs are deleted once the formal template and catalog are secured),
 * so no duplicate copies are left behind.
 * 原地热导入的纯文件系统约定，无任何副作用。普通模板和 Anvil 目录通过稳定性检测免标记导入，原件保留。
 * 旧显式暂存流程继续使用同名 {@code .ready}；失败写 {@code .failed} 说明，成功则消耗显式暂存输入。
 */
public final class SlimeImportLayout {

    public static final String IMPORTING_DIR_SUFFIX = ".importing";
    public static final String READY_SUFFIX = ".ready";
    public static final String FAILED_SUFFIX = ".failed";
    /** Template inputs dropped for hot import: the v2 container suffix. */
    public static final String TEMPLATE_IMPORTING_SUFFIX = ".importing.sparkmap";
    public static final String TEMPLATE_SUFFIX = ".sparkmap";
    /** Ownership marker written into materialized template-source directories (mirrors NativeSlimeWorld). */
    public static final String MATERIALIZED_MARKER = ".sparkdlc-slime-imported";
    /** Module-private catalog of imported source worlds: restart recovery and persisted drafts. */
    public static final String CATALOG_FILE = "sparkdlc/slime-import-catalog.dat";
    /**
     * Root of the configuration-less inbox inside the save directory: administrators drop
     * {@code <inbox>/<ns>/<leaf>.importing/} here plus the {@code .ready} marker. Exposed for
     * administration surfaces that explain where maps without any configuration belong.
     * 无配置导入收件箱在存档内的根目录：管理员把 {@code <inbox>/<ns>/<leaf>.importing/}
     * 与 {@code .ready} 标记放在这里。向管理界面公开，用于说明无配置地图应投放的位置。
     */
    public static final String INBOX_DIRECTORY = "sparkdlc/map-imports";

    /**
     * Root of the formal template store inside the save directory: one flat
     * {@code <ns>~<path>~<leaf>.sparkmap} file per map, so the complete identifier travels inside
     * a single file name and no map can shadow a namespace directory or another map's segment.
     * The {@code ~} separator is reserved: it is illegal in identifier segments and never
     * produced by the store's escaping, which keeps the encoding injective and reversible.
     * 正式模板库在存档内的根目录：每张图一个扁平 {@code <ns>~<path>~<leaf>.sparkmap} 文件，
     * 完整标识符就写在一个文件名里，任何地图都不能遮蔽命名空间目录或别的地图的路径段。
     * 分隔符 {@code ~} 是保留的：它在标识符段里不合法，仓库的转义也不会产生它，编码保持单射可逆。
     */
    public static final String TEMPLATES_DIRECTORY = "sparkdlc/map-templates";
    /**
     * The superseded nested template tree: {@code sparkdlc/slime-templates/<ns>/<leaf>.sparkmap}.
     * Reads keep admitting it so existing saves keep working; nothing is written there.
     * 已被取代的嵌套模板树：{@code sparkdlc/slime-templates/<ns>/<leaf>.sparkmap}。
     * 读取继续接受它使既有存档可用；不再向它写入。
     */
    public static final String LEGACY_TEMPLATES_DIRECTORY = "sparkdlc/slime-templates";

    /** The concrete template root of one save: {@code <save>/<TEMPLATES_DIRECTORY>}. */
    public static Path templatesRoot(Path worldRoot) {
        Path current = worldRoot;
        for (String segment : TEMPLATES_DIRECTORY.split("/")) {
            current = current.resolve(segment);
        }
        return current;
    }

    /** The legacy nested template root of one save: {@code <save>/<LEGACY_TEMPLATES_DIRECTORY>}. */
    public static Path legacyTemplatesRoot(Path worldRoot) {
        Path current = worldRoot;
        for (String segment : LEGACY_TEMPLATES_DIRECTORY.split("/")) {
            current = current.resolve(segment);
        }
        return current;
    }

    /** The concrete inbox directory of one save: {@code <save>/<INBOX_DIRECTORY>}. */
    public static Path inboxRoot(Path worldRoot) {
        Path current = worldRoot;
        for (String segment : INBOX_DIRECTORY.split("/")) {
            current = current.resolve(segment);
        }
        return current;
    }

    private static final Pattern SEGMENT = Pattern.compile("[a-z0-9_.-]+");

    private SlimeImportLayout() {
    }

    /**
     * The single place that knows which file names are template inputs: exactly
     * {@link #TEMPLATE_IMPORTING_SUFFIX}.
     *
     * @return the matching suffix, or null when {@code fileName} is no template input
     */
    public static @Nullable String templateImportingSuffix(String fileName) {
        return fileName.endsWith(TEMPLATE_IMPORTING_SUFFIX) ? TEMPLATE_IMPORTING_SUFFIX : null;
    }

    /** Commit marker of one input: {@code <importing-name>.ready} next to the input itself. */
    public static Path readyMarker(Path importing) {
        return importing.resolveSibling(importing.getFileName() + READY_SUFFIX);
    }

    /** Failure note of one input: {@code <importing-name>.failed} next to the input itself. */
    public static Path failedMarker(Path importing) {
        return importing.resolveSibling(importing.getFileName() + FAILED_SUFFIX);
    }

    /**
     * Derives the dimension id {@code <ns>:<leaf>} of a vanilla input directory.
     *
     * @param namespaceDir the input's parent directory, must itself be a valid namespace segment
     * @param fileName     the input directory's file name, must end with {@link #IMPORTING_DIR_SUFFIX}
     * @return the parsed identifier, or null when any segment violates the identifier alphabet
     */
    public static @Nullable Identifier deriveDimensionId(Path dimensionsRoot, Path importing) {
        return deriveId(dimensionsRoot, importing, IMPORTING_DIR_SUFFIX);
    }

    /**
     * Derives the map id {@code <ns>:<leaf>} of a configuration-less inbox input directory. The
     * shape is identical to the in-place vanilla form, only the root differs.
     */
    public static @Nullable Identifier deriveInboxId(Path inboxRoot, Path importing) {
        return deriveId(inboxRoot, importing, IMPORTING_DIR_SUFFIX);
    }

    /** An ordinary complete Anvil folder in the inbox; completion is checked by the worker. */
    public static @Nullable Identifier deriveOrdinaryInboxId(Path inboxRoot, Path directory) {
        return deriveId(inboxRoot, directory, "");
    }

    private static @Nullable Identifier deriveId(Path root, Path importing, String suffix) {
        Path parent = importing.getParent();
        if (parent == null || parent.getParent() == null || !parent.getParent().equals(root)) {
            return null;
        }
        String namespace = parent.getFileName().toString();
        String fileName = importing.getFileName().toString();
        if (!fileName.endsWith(suffix)) {
            return null;
        }
        String leaf = fileName.substring(0, fileName.length() - suffix.length());
        if (!SEGMENT.matcher(namespace).matches() || !SEGMENT.matcher(leaf).matches()) {
            return null;
        }
        return Identifier.tryParse(namespace + ":" + leaf);
    }

    /**
     * Derives the map id of a template input file. The flat current form encodes the complete
     * identifier inside the file name: {@code <templates>/<ns>~<seg>~<leaf>.sparkmap} decodes to
     * {@code <ns>:<seg>/<leaf>} — every {@code ~} switches to the next path segment and each
     * part reverses the store's {@code =xx} escaping. The superseded nested form
     * {@code <templates>/<ns>/<seg>/<leaf>.sparkmap} escapes each segment the same way. The leaf
     * must end with one of the suffixes admitted by {@link #templateImportingSuffix(String)} or
     * the plain {@link #TEMPLATE_SUFFIX}; segments follow the identifier alphabet.
     */
    public static @Nullable Identifier deriveTemplateId(Path templatesRoot, Path importing) {
        Path parent = importing.getParent();
        if (parent == null) {
            return null;
        }
        String fileName = importing.getFileName().toString();
        String suffix = templateImportingSuffix(fileName);
        if (suffix == null && fileName.endsWith(TEMPLATE_SUFFIX)) suffix = TEMPLATE_SUFFIX;
        if (suffix == null) {
            return null;
        }
        String stem = fileName.substring(0, fileName.length() - suffix.length());
        if (parent.equals(templatesRoot)) {
            return deriveFlatTemplateId(stem);
        }
        if (!parent.startsWith(templatesRoot) || stem.indexOf('~') >= 0) return null;
        StringBuilder nested = new StringBuilder();
        for (Path part : templatesRoot.relativize(parent)) {
            String segment = part.toString();
            if (segment.equals(".") || segment.equals("..") || segment.indexOf('~') >= 0) return null;
            nested.append(segment).append('~');
        }
        return deriveFlatTemplateId(nested.append(stem).toString());
    }

    /**
     * Decodes the flat {@code <ns>~<seg>~...} stem back into its identifier, or null when the
     * encoding is malformed: no separator, empty segments, truncated escapes or an escaped
     * prefix that does not reproduce a legal identifier.
     */
    private static @Nullable Identifier deriveFlatTemplateId(String stem) {
        int first = stem.indexOf('~');
        if (first <= 0 || first == stem.length() - 1) {
            return null;
        }
        StringBuilder id = new StringBuilder(stem.length());
        String namespace = unescapeSegment(stem.substring(0, first));
        if (namespace == null || !SEGMENT.matcher(namespace).matches()) {
            return null;
        }
        id.append(namespace).append(':');
        int from = first + 1;
        while (true) {
            int next = stem.indexOf('~', from);
            String encoded = next < 0 ? stem.substring(from) : stem.substring(from, next);
            String segment = unescapeSegment(encoded);
            if (segment == null || !SEGMENT.matcher(segment).matches()) {
                return null;
            }
            id.append(segment);
            if (next < 0) {
                return Identifier.tryParse(id.toString());
            }
            id.append('/');
            from = next + 1;
            if (from >= stem.length()) {
                return null; // trailing separator
            }
        }
    }

    /**
     * Inverse of the store's segment escaping: {@code =xx} decodes one byte, a leading
     * {@code =} on the whole encoded form is the prefix the writer adds for segments that
     * would otherwise start with {@code =}, hit a Windows device name or end with dot/space.
     * Returns null on malformed input (odd {@code =} positions, non-hex digits) instead of
     * producing a half-decoded segment.
     */
    private static @Nullable String unescapeSegment(String encoded) {
        if (encoded.isEmpty()) {
            return null;
        }
        String body = encoded.startsWith("=") ? encoded.substring(1) : encoded;
        if (body.isEmpty()) {
            return null;
        }
        StringBuilder out = new StringBuilder(body.length());
        for (int i = 0; i < body.length(); i++) {
            char c = body.charAt(i);
            if (c != '=') {
                out.append(c);
                continue;
            }
            if (i + 2 >= body.length()) {
                return null;
            }
            int hi = Character.digit(body.charAt(i + 1), 16);
            int lo = Character.digit(body.charAt(i + 2), 16);
            if (hi < 0 || lo < 0) {
                return null;
            }
            out.append((char) ((hi << 4) | lo));
            i += 2;
        }
        return out.toString();
    }




    /** A displayable default map name derived from the id leaf: {@code harbor_pier} → "Harbor Pier". */
    public static String defaultDisplayName(Identifier id) {
        StringBuilder out = new StringBuilder();
        boolean upper = true;
        for (char c : id.getPath().toCharArray()) {
            if (c == '_' || c == '-' || c == '/' || c == '.') {
                out.append(' ');
                upper = true;
            } else if (upper) {
                out.append(Character.toUpperCase(c));
                upper = false;
            } else {
                out.append(c);
            }
        }
        return out.toString().trim();
    }
}
