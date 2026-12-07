package dev.caecorthus.sparkdlc.guidebook.source;

/**
 * What a piece of highlighted source is; the viewer gives each kind one colour.
 * 一段高亮源码的类别；查看器为每个类别配一种颜色。
 */
public enum SourceTokenKind {
    PLAIN, KEYWORD, TYPE, METHOD, CONSTANT, STRING, NUMBER, COMMENT, DOC_COMMENT, ANNOTATION, OPERATOR
}
