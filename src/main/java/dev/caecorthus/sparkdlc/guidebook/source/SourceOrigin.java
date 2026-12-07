package dev.caecorthus.sparkdlc.guidebook.source;

/**
 * Where bundled source comes from: this mod ({@code sparkdlc}) or a pinned upstream ({@code wathe},
 * {@code noellesroles}), with the version, repository and licence the viewer shows beside the file.
 * 随包源码的出处：本模组（{@code sparkdlc}）或固定版本的上游（{@code wathe}、{@code noellesroles}），
 * 以及查看器在文件旁显示的版本、仓库与许可证。
 */
public record SourceOrigin(String id, String name, String version, String repository, String license) {
}
