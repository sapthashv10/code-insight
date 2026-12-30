package com.codeinsight.analyzer;

import com.codeinsight.model.HalsteadMetrics;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public final class JavaLexerUtils {

    private static final Set<String> OPERATOR_KEYWORDS = Set.of(
            "if", "else", "for", "while", "do", "switch", "case", "default",
            "break", "continue", "return", "throw", "throws", "try", "catch", "finally",
            "new", "instanceof", "class", "interface", "enum", "record", "extends",
            "implements", "import", "package", "public", "private", "protected",
            "static", "final", "abstract", "synchronized", "volatile", "transient",
            "native", "void", "boolean", "byte", "short", "int", "long", "float",
            "double", "char", "var", "assert", "yield", "permits", "sealed", "non-sealed"
    );

    private static final Set<String> LITERAL_KEYWORDS = Set.of("true", "false", "null");

    private JavaLexerUtils() {}

    public static class LineStats {
        public final int totalLines;
        public final int sloc;
        public final int commentLines;
        public final int blankLines;
        public final String sanitizedCode;

        public LineStats(int totalLines, int sloc, int commentLines, int blankLines, String sanitizedCode) {
            this.totalLines = totalLines;
            this.sloc = sloc;
            this.commentLines = commentLines;
            this.blankLines = blankLines;
            this.sanitizedCode = sanitizedCode;
        }
    }

    /**
     * Strips comments and string/char literal contents while preserving newlines
     * so line numbers stay exact, and computes LOC/SLOC/Comment/Blank counts.
     */
    public static LineStats sanitizeAndCountLines(String source) {
        if (source == null || source.isEmpty()) {
            return new LineStats(0, 0, 0, 0, "");
        }

        StringBuilder sanitized = new StringBuilder(source.length());
        int n = source.length();
        boolean inBlockComment = false;
        boolean inLineComment = false;
        boolean inString = false;
        boolean inChar = false;
        boolean inTextBlock = false;

        int totalLines = 1;
        int blankLines = 0;
        int commentLines = 0;
        int sloc = 0;

        boolean lineHasCode = false;
        boolean lineHasComment = false;

        for (int i = 0; i < n; i++) {
            char c = source.charAt(i);
            char next = (i + 1 < n) ? source.charAt(i + 1) : '\0';

            if (c == '\r') {
                continue;
            }

            if (c == '\n') {
                if (!lineHasCode && !lineHasComment) {
                    blankLines++;
                } else if (lineHasCode) {
                    sloc++;
                } else {
                    commentLines++;
                }
                lineHasCode = false;
                lineHasComment = false;
                inLineComment = false;
                totalLines++;
                sanitized.append('\n');
                continue;
            }

            if (inLineComment) {
                lineHasComment = true;
                sanitized.append(' ');
                continue;
            }

            if (inBlockComment) {
                lineHasComment = true;
                if (c == '*' && next == '/') {
                    inBlockComment = false;
                    sanitized.append("  ");
                    i++;
                } else {
                    sanitized.append(' ');
                }
                continue;
            }

            if (inTextBlock) {
                lineHasCode = true;
                if (c == '\\' && next != '\0') {
                    sanitized.append("  ");
                    i++;
                } else if (c == '"' && next == '"' && i + 2 < n && source.charAt(i + 2) == '"') {
                    inTextBlock = false;
                    sanitized.append("\"\"\"");
                    i += 2;
                } else {
                    sanitized.append(' ');
                }
                continue;
            }

            if (inString) {
                lineHasCode = true;
                if (c == '\\' && next != '\0') {
                    sanitized.append("  ");
                    i++;
                } else if (c == '"') {
                    inString = false;
                    sanitized.append('"');
                } else {
                    sanitized.append(' ');
                }
                continue;
            }

            if (inChar) {
                lineHasCode = true;
                if (c == '\\' && next != '\0') {
                    sanitized.append("  ");
                    i++;
                } else if (c == '\'') {
                    inChar = false;
                    sanitized.append('\'');
                } else {
                    sanitized.append(' ');
                }
                continue;
            }

            // Not inside any comment or literal
            if (c == '/' && next == '/') {
                inLineComment = true;
                lineHasComment = true;
                sanitized.append("  ");
                i++;
            } else if (c == '/' && next == '*') {
                inBlockComment = true;
                lineHasComment = true;
                sanitized.append("  ");
                i++;
            } else if (c == '"' && next == '"' && i + 2 < n && source.charAt(i + 2) == '"') {
                inTextBlock = true;
                lineHasCode = true;
                sanitized.append("\"\"\"");
                i += 2;
            } else if (c == '"') {
                inString = true;
                lineHasCode = true;
                sanitized.append('"');
            } else if (c == '\'') {
                inChar = true;
                lineHasCode = true;
                sanitized.append('\'');
            } else {
                if (!Character.isWhitespace(c)) {
                    lineHasCode = true;
                }
                sanitized.append(c);
            }
        }

        // Handle last line if source doesn't end with '\n'
        if (lineHasCode) {
            sloc++;
        } else if (lineHasComment) {
            commentLines++;
        } else {
            blankLines++;
        }

        return new LineStats(totalLines, sloc, commentLines, blankLines, sanitized.toString());
    }

    public static HalsteadMetrics computeHalstead(String sanitizedCode) {
        Map<String, Integer> operators = new HashMap<>();
        Map<String, Integer> operands = new HashMap<>();

        int n = sanitizedCode.length();
        int i = 0;
        while (i < n) {
            char c = sanitizedCode.charAt(i);
            if (Character.isWhitespace(c)) {
                i++;
                continue;
            }

            // String or char literal placeholder
            if (c == '"' || c == '\'') {
                char quote = c;
                int start = i++;
                while (i < n && sanitizedCode.charAt(i) != quote) {
                    i++;
                }
                if (i < n) i++;
                operands.merge(quote == '"' ? "\"\"" : "''", 1, Integer::sum);
                continue;
            }

            // Identifier or keyword
            if (Character.isJavaIdentifierStart(c)) {
                int start = i;
                while (i < n && Character.isJavaIdentifierPart(sanitizedCode.charAt(i))) {
                    i++;
                }
                String word = sanitizedCode.substring(start, i);
                if (OPERATOR_KEYWORDS.contains(word)) {
                    operators.merge(word, 1, Integer::sum);
                } else {
                    operands.merge(word, 1, Integer::sum);
                }
                continue;
            }

            // Numeric literal
            if (Character.isDigit(c)) {
                int start = i;
                while (i < n && (Character.isLetterOrDigit(sanitizedCode.charAt(i)) || sanitizedCode.charAt(i) == '.' || sanitizedCode.charAt(i) == '_')) {
                    i++;
                }
                operands.merge(sanitizedCode.substring(start, i), 1, Integer::sum);
                continue;
            }

            // Multi-char symbolic operators
            String op = matchSymbolicOperator(sanitizedCode, i);
            operators.merge(op, 1, Integer::sum);
            i += op.length();
        }

        int totalOps = operators.values().stream().mapToInt(Integer::intValue).sum();
        int totalOpnds = operands.values().stream().mapToInt(Integer::intValue).sum();
        return new HalsteadMetrics(operators.size(), operands.size(), totalOps, totalOpnds);
    }

    private static String matchSymbolicOperator(String s, int i) {
        int rem = s.length() - i;
        if (rem >= 4 && s.startsWith(">>>=", i)) return ">>>=";
        if (rem >= 3) {
            String three = s.substring(i, i + 3);
            if (three.equals(">>>") || three.equals("<<=") || three.equals(">>=")) {
                return three;
            }
        }
        if (rem >= 2) {
            String two = s.substring(i, i + 2);
            if (Set.of("==", "!=", "<=", ">=", "&&", "||", "++", "--", "+=", "-=",
                    "*=", "/=", "%=", "&=", "|=", "^=", "<<", ">>", "->", "::").contains(two)) {
                return two;
            }
        }
        return String.valueOf(s.charAt(i));
    }
}
