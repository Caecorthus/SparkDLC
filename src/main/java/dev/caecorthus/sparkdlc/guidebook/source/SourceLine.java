package dev.caecorthus.sparkdlc.guidebook.source;

import java.util.List;

/**
 * One line of highlighted source: its spans joined give the line back, without the line terminator and with every tab
 * already expanded to four spaces. An empty line has no span.
 * 一行高亮源码：各段拼接即原行，不含换行符，制表符已展开为四个空格。空行没有任何段。
 */
public record SourceLine(List<SourceSpan> spans) {
    public SourceLine {
        spans = List.copyOf(spans);
    }
}
