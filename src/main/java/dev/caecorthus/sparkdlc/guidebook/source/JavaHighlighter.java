package dev.caecorthus.sparkdlc.guidebook.source;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Splits Java source into coloured spans, line by line, for the guidebook's source viewer. A hand-written lexer, not a
 * parser: it knows comments, literals, keywords and annotations exactly, and guesses the rest from spelling (a type
 * starts with an upper-case letter, a constant is ALL_CAPS, a method is followed by a parenthesis), as an editor does
 * before its index is ready. It never throws, whatever the input (an unterminated string ends at its line, an
 * unterminated comment or text block at the end of the file), and reads the text once.
 * 把 Java 源码逐行切成带类别的片段，供指南书的源码查看器着色。这是手写的词法分析器，不是语法分析器：注释、字面量、关键字与
 * 注解按语言规则识别，其余按拼写推断（大写字母开头为类型，全大写为常量，后跟括号为方法），与编辑器在索引就绪前的做法相同。
 * 任何输入都不会抛出异常（未闭合的字符串到行尾为止，未闭合的注释或文本块到文件末尾为止），且只扫描一遍。
 */
public final class JavaHighlighter {
    private static final String TAB = "    ";

    private static final Set<String> KEYWORDS = Set.of(
            "abstract", "assert", "boolean", "break", "byte", "case", "catch", "char", "class", "const", "continue",
            "default", "do", "double", "else", "enum", "extends", "final", "finally", "float", "for", "goto", "if",
            "implements", "import", "instanceof", "int", "interface", "long", "native", "new", "package", "private",
            "protected", "public", "return", "short", "static", "strictfp", "super", "switch", "synchronized", "this",
            "throw", "throws", "transient", "try", "void", "volatile", "while",
            "true", "false", "null"
    );
    /** After a contextual {@code yield}, these start something that makes it a plain name instead. */
    private static final String NOT_AFTER_YIELD = "=.;,)]:?*/%&|^<>";

    private JavaHighlighter() {
    }

    /**
     * One {@link SourceLine} per line of {@code source} ({@code \n}, {@code \r\n} or {@code \r}); a final line
     * terminator does not start another line, and the empty string has no line.
     * {@code source} 的每一行对应一个 {@link SourceLine}（换行可为 {@code \n}、{@code \r\n} 或 {@code \r}）；
     * 末尾的换行符不会多出一行，空字符串没有任何行。
     */
    public static List<SourceLine> highlight(String source) {
        String text = source.replace("\r\n", "\n").replace('\r', '\n').replace("\t", TAB);
        Lexer lexer = new Lexer(text);
        lexer.run();
        return lexer.lines;
    }

    private static final class Lexer {
        private final String text;
        private final int length;
        private final List<SourceLine> lines = new ArrayList<>();
        private List<SourceSpan> line = new ArrayList<>();
        private final StringBuilder pending = new StringBuilder();
        private SourceTokenKind pendingKind;
        /** Last character that is neither white space nor inside a comment; 0 at the start. */
        private char previous;

        private Lexer(String text) {
            this.text = text;
            this.length = text.length();
        }

        private void run() {
            int at = 0;
            while (at < length) {
                at = token(at);
            }
            flush();
            if (!line.isEmpty() || (length > 0 && text.charAt(length - 1) != '\n')) {
                lines.add(new SourceLine(line));
            }
        }

        /** Emits the token starting at {@code at} and returns the index after it (always further). */
        private int token(int at) {
            char c = text.charAt(at);
            if (c == '\n') {
                flush();
                lines.add(new SourceLine(line));
                line = new ArrayList<>();
                return at + 1;
            }
            if (Character.isWhitespace(c)) {
                return emit(SourceTokenKind.PLAIN, at, at + 1);
            }
            if (c == '/' && startsWith("//", at)) {
                return emit(SourceTokenKind.COMMENT, at, lineEnd(at));
            }
            if (c == '/' && startsWith("/*", at)) {
                // "/**/" is an empty block comment, not Javadoc. / "/**/" 是空的块注释，不是 Javadoc。
                boolean doc = startsWith("/**", at) && !startsWith("/**/", at);
                int close = text.indexOf("*/", at + 2);
                return emit(doc ? SourceTokenKind.DOC_COMMENT : SourceTokenKind.COMMENT, at,
                        close < 0 ? length : close + 2);
            }
            int end;
            if (c == '"') {
                end = emit(SourceTokenKind.STRING, at, startsWith("\"\"\"", at) ? textBlockEnd(at + 3) : quotedEnd(at));
            } else if (c == '\'') {
                end = emit(SourceTokenKind.STRING, at, quotedEnd(at));
            } else if (isDigit(c) || (c == '.' && at + 1 < length && isDigit(text.charAt(at + 1)))) {
                end = emit(SourceTokenKind.NUMBER, at, numberEnd(at));
            } else if (c == '@' && at + 1 < length && Character.isJavaIdentifierStart(text.charAt(at + 1))) {
                end = annotation(at);
            } else if (Character.isJavaIdentifierStart(c)) {
                end = word(at);
            } else {
                end = emit(isPunctuation(c) ? SourceTokenKind.OPERATOR : SourceTokenKind.PLAIN, at, at + 1);
            }
            previous = text.charAt(end - 1);
            return end;
        }

        private int annotation(int at) {
            int end = identifierEnd(at + 1);
            if (text.regionMatches(at + 1, "interface", 0, end - at - 1) && end - at - 1 == "interface".length()) {
                return emit(SourceTokenKind.KEYWORD, at, end);
            }
            // A qualified annotation name, @a.b.C, is one token. / 带包名的注解 @a.b.C 是一个记号。
            while (end + 1 < length && text.charAt(end) == '.'
                    && Character.isJavaIdentifierStart(text.charAt(end + 1))) {
                end = identifierEnd(end + 1);
            }
            return emit(SourceTokenKind.ANNOTATION, at, end);
        }

        private int word(int at) {
            int end = identifierEnd(at);
            String word = text.substring(at, end);
            if (word.equals("non") && startsWith("-sealed", end)
                    && (end + 7 >= length || !Character.isJavaIdentifierPart(text.charAt(end + 7)))) {
                return emit(SourceTokenKind.KEYWORD, at, end + 7);
            }
            return emit(kindOf(word, end), at, end);
        }

        private SourceTokenKind kindOf(String word, int end) {
            if (KEYWORDS.contains(word)) {
                return SourceTokenKind.KEYWORD;
            }
            int next = skipSpaces(end);
            char after = next < length ? text.charAt(next) : '\n';
            if (previous != '.' && next > end) {
                switch (word) {
                    // Two names in a row: the first is a type or a modifier, and none of these may name a type.
                    // 连续两个名字时，前一个是类型或修饰符，而这几个词都不能用作类型名。
                    case "var", "record", "sealed", "permits" -> {
                        if (Character.isJavaIdentifierStart(after)) {
                            int nameEnd = identifierEnd(next);
                            boolean operator = text.regionMatches(next, "instanceof", 0, nameEnd - next)
                                    && nameEnd - next == "instanceof".length();
                            // "record Name(" or "record Name<": anything else is a variable called record.
                            // 只有 "record 名称(" 或 "record 名称<" 才是记录声明，否则是名为 record 的变量。
                            int afterName = skipSpaces(nameEnd);
                            boolean header = !word.equals("record") || (afterName < length
                                    && (text.charAt(afterName) == '(' || text.charAt(afterName) == '<'));
                            if (!operator && header) {
                                return SourceTokenKind.KEYWORD;
                            }
                        }
                    }
                    case "yield" -> {
                        boolean operand = NOT_AFTER_YIELD.indexOf(after) < 0 && after != '\n'
                                && !((after == '+' || after == '-') && next + 1 < length
                                && (text.charAt(next + 1) == after || text.charAt(next + 1) == '='));
                        if (operand) {
                            return SourceTokenKind.KEYWORD;
                        }
                    }
                    default -> {
                    }
                }
            }
            boolean upper = false;
            boolean lower = false;
            for (int i = 0; i < word.length(); i++) {
                char c = word.charAt(i);
                upper |= Character.isUpperCase(c);
                lower |= Character.isLowerCase(c);
            }
            if (upper && !lower && word.length() >= 2) {
                return SourceTokenKind.CONSTANT;
            }
            if (Character.isUpperCase(word.charAt(0))) {
                return SourceTokenKind.TYPE;
            }
            return after == '(' ? SourceTokenKind.METHOD : SourceTokenKind.PLAIN;
        }

        /** End of a string or char literal opened at {@code at}: after its closing quote, or the end of the line. */
        private int quotedEnd(int at) {
            char quote = text.charAt(at);
            int i = at + 1;
            while (i < length) {
                char c = text.charAt(i);
                if (c == '\n') {
                    return i;
                }
                if (c == '\\' && i + 1 < length && text.charAt(i + 1) != '\n') {
                    i += 2;
                } else if (c == quote) {
                    return i + 1;
                } else {
                    i++;
                }
            }
            return length;
        }

        /** End of a text block whose content starts at {@code from}: after the closing delimiter, or the file end. */
        private int textBlockEnd(int from) {
            int i = from;
            while (i < length) {
                char c = text.charAt(i);
                if (c == '\\') {
                    i += 2;
                } else if (c == '"' && startsWith("\"\"\"", i)) {
                    return i + 3;
                } else {
                    i++;
                }
            }
            return length;
        }

        private int numberEnd(int at) {
            boolean hex = startsWith("0x", at) || startsWith("0X", at);
            boolean dot = false;
            int i = at;
            while (i < length) {
                char c = text.charAt(i);
                if (c == '.') {
                    // One decimal point, and not the dot of a member access or of "..".
                    // 只接受一个小数点，且不是成员访问或 ".." 的点。
                    char after = i + 1 < length ? text.charAt(i + 1) : ' ';
                    if (dot || after == '.' || (!isDigit(after) && Character.isJavaIdentifierStart(after)
                            && "eEfFdD".indexOf(after) < 0)) {
                        break;
                    }
                    dot = true;
                    i++;
                } else if ((c == '+' || c == '-') && i > at) {
                    // The sign of an exponent: 1e-3, 0x1p+4. / 指数的符号：1e-3、0x1p+4。
                    char mark = text.charAt(i - 1);
                    boolean exponent = hex ? (mark == 'p' || mark == 'P') : (mark == 'e' || mark == 'E');
                    if (!exponent || i + 1 >= length || !isDigit(text.charAt(i + 1))) {
                        break;
                    }
                    i++;
                } else if (Character.isLetterOrDigit(c) || c == '_') {
                    i++;
                } else {
                    break;
                }
            }
            return i;
        }

        private int identifierEnd(int at) {
            int i = at;
            while (i < length && Character.isJavaIdentifierPart(text.charAt(i)) && text.charAt(i) != '\n') {
                i++;
            }
            return Math.max(i, at + 1);
        }

        private int skipSpaces(int at) {
            int i = at;
            while (i < length && text.charAt(i) == ' ') {
                i++;
            }
            return i;
        }

        private int lineEnd(int at) {
            int end = text.indexOf('\n', at);
            return end < 0 ? length : end;
        }

        private boolean startsWith(String prefix, int at) {
            return text.startsWith(prefix, at);
        }

        /** Adds {@code [from, to)} as {@code kind}, split at line ends; returns {@code to}, never before from + 1. */
        private int emit(SourceTokenKind kind, int from, int to) {
            int end = Math.min(Math.max(to, from + 1), length);
            int start = from;
            for (int i = from; i < end; i++) {
                if (text.charAt(i) == '\n') {
                    append(kind, start, i);
                    flush();
                    lines.add(new SourceLine(line));
                    line = new ArrayList<>();
                    start = i + 1;
                }
            }
            append(kind, start, end);
            return end;
        }

        /** Neighbouring white space and punctuation join into one span; every other token keeps its own. */
        private void append(SourceTokenKind kind, int from, int to) {
            if (from >= to) {
                return;
            }
            boolean joins = kind == SourceTokenKind.PLAIN || kind == SourceTokenKind.OPERATOR;
            if (pendingKind != kind || !joins) {
                flush();
            }
            pendingKind = kind;
            pending.append(text, from, to);
            if (!joins) {
                flush();
            }
        }

        private void flush() {
            if (pending.length() > 0) {
                line.add(new SourceSpan(pending.toString(), pendingKind));
                pending.setLength(0);
            }
            pendingKind = null;
        }

        private static boolean isDigit(char c) {
            return c >= '0' && c <= '9';
        }

        private static boolean isPunctuation(char c) {
            return c < 0x7F && c > ' ' && !Character.isLetterOrDigit(c);
        }
    }
}
