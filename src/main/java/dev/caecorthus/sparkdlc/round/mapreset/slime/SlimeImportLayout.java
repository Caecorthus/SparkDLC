package dev.caecorthus.sparkdlc.round.mapreset.slime;

import java.nio.file.Path;
import java.util.regex.Pattern;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * Pure filesystem conventions of the hot imports. Everything here is side-effect free.
 *
 * <p>Three input forms, all committed through a sibling marker file:
 *
 * <ul>
 *   <li>Vanilla crafting source: {@code world/dimensions/<ns>/<leaf>.importing/} with the sibling
 *   marker {@code <leaf>.importing.ready}. The complete Anvil dimension directory is copied in
 *   first, the marker created last; a scan never reads a half-copied input because the marker is
 *   the only admission ticket.</li>
 *   <li>Template: {@code world/sparkdlc/slime-templates/<ns>/<leaf>.importing.sparkmap} with the
 *   sibling marker {@code <leaf>.importing.sparkmap.ready}.</li>
 *   <li>Configuration-less inbox: {@code world/sparkdlc/map-imports/<ns>/<leaf>.importing/} with
 *   the sibling marker {@code <leaf>.importing.ready} — a complete vanilla Anvil dimension
 *   directory (region/entities/poi/data, optionally level.dat) dropped for users who have no
 *   datapack or configuration to assemble. Unlike the in-place vanilla form the input does not
 *   sit at its final location: a successful import moves the directory into the formal
 *   dimensions tree. When nothing carries the dimension type the inbox resolves to a safe
 *   overworld placeholder instead of stalling as a draft, so the map always reaches the
 *   library and the editor — unconfigured it simply stays closed.</li>
 * </ul>
 *
 * <p>Outcome files, all siblings of the input:
 * {@code <input>.failed} holds a UTF-8 explanation after a rejected or failed import — the admin
 * fixes the input, deletes the failed marker and re-creates the ready marker to retry.
 * Successful imports consume their input (vanilla inputs become the formal world directory,
 * template inputs are deleted once both the formal template and the crafting source are secured),
 * so no duplicate copies are left behind.
 * 原地热导入的纯文件系统约定，无任何副作用。提交标记是输入旁边的同名 {@code .ready} 文件；
 * 失败写 {@code .failed} 说明，成功则消耗输入（原版输入改名为正式目录，模板输入删除临时副本）。
 */
public final class SlimeImportLayout {

    public static final String IMPORTING_DIR_SUFFIX = ".importing";
    public static final String READY_SUFFIX = ".ready";
    public static final String FAILED_SUFFIX = ".failed";
    /** Template inputs dropped for hot import: the v2 container suffix. */
    public static final String TEMPLATE_IMPORTING_SUFFIX = ".importing.sparkmap";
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
     * Derives the map id {@code <ns>:<leaf>} of a template input file. The leaf must end with
     * one of the suffixes admitted by {@link #templateImportingSuffix(String)}; namespaces
     * follow the same alphabet as dimension ids.
     */
    public static @Nullable Identifier deriveTemplateId(Path templatesRoot, Path importing) {
        Path parent = importing.getParent();
        if (parent == null || parent.getParent() == null || !parent.getParent().equals(templatesRoot)) {
            return null;
        }
        String namespace = parent.getFileName().toString();
        String fileName = importing.getFileName().toString();
        String suffix = templateImportingSuffix(fileName);
        if (suffix == null) {
            return null;
        }
        String leaf = fileName.substring(0, fileName.length() - suffix.length());
        if (!SEGMENT.matcher(namespace).matches() || !SEGMENT.matcher(leaf).matches()) {
            return null;
        }
        return Identifier.tryParse(namespace + ":" + leaf);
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
