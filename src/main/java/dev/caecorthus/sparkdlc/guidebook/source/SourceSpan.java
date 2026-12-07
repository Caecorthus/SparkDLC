package dev.caecorthus.sparkdlc.guidebook.source;

/**
 * A run of characters of one kind inside one line; never holds a line terminator or a tab.
 * 一行之内同一类别的一段字符；不含换行符与制表符。
 */
public record SourceSpan(String text, SourceTokenKind kind) {
}
