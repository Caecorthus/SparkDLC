package dev.caecorthus.sparkdlc.guidebook.source;

/**
 * One bundled source file: the origin id and the path inside that origin, with {@code /} separators (for
 * {@code sparkdlc} relative to the repository root, for an upstream relative to its own repository root).
 * 一个随包源码文件：出处 id 与该出处内的路径，以 {@code /} 分隔（{@code sparkdlc} 相对本仓库根目录，上游相对其自身仓库根目录）。
 */
public record SourceFile(String origin, String path) {
    /** The last path segment, e.g. {@code NoaRules.java}. 路径的最后一段，例如 {@code NoaRules.java}。 */
    public String fileName() {
        return path.substring(path.lastIndexOf('/') + 1);
    }
}
