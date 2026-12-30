package com.codeinsight.analyzer;

import com.codeinsight.model.FileAnalysisResult;
import com.codeinsight.model.HalsteadMetrics;
import com.codeinsight.model.MethodMetrics;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

public class ComplexityAnalyzer {

    private static final Pattern PACKAGE_PATTERN = Pattern.compile("\\bpackage\\s+([a-zA-Z0-9_.]+)\\s*;");
    private static final Pattern TYPE_PATTERN = Pattern.compile("\\b(?:class|interface|enum|record)\\s+([A-Za-z_][A-Za-z0-9_]*)");
    private static final Set<String> CONTROL_KEYWORDS = Set.of(
            "if", "for", "while", "switch", "catch", "synchronized", "try", "else", "do", "new", "return", "throw"
    );

    public FileAnalysisResult analyzeSource(String fileName, String filePath, String source) {
        JavaLexerUtils.LineStats stats = JavaLexerUtils.sanitizeAndCountLines(source);
        String sanitized = stats.sanitizedCode;

        String packageName = extractFirst(PACKAGE_PATTERN, sanitized, "(default)");
        String className = extractFirst(TYPE_PATTERN, sanitized, stripExtension(fileName));

        HalsteadMetrics halstead = JavaLexerUtils.computeHalstead(sanitized);
        List<MethodMetrics> methods = extractAndAnalyzeMethods(sanitized);

        return new FileAnalysisResult(
                fileName,
                filePath,
                packageName,
                className,
                stats.totalLines,
                stats.sloc,
                stats.commentLines,
                stats.blankLines,
                halstead,
                methods
        );
    }

    public FileAnalysisResult analyzeFile(Path file) throws IOException {
        String content = Files.readString(file, StandardCharsets.UTF_8);
        return analyzeSource(file.getFileName().toString(), file.toAbsolutePath().toString(), content);
    }

    public List<FileAnalysisResult> analyzePath(Path root) throws IOException {
        List<FileAnalysisResult> results = new ArrayList<>();
        if (Files.isRegularFile(root)) {
            if (root.toString().endsWith(".java")) {
                results.add(analyzeFile(root));
            }
            return results;
        }

        try (Stream<Path> walk = Files.walk(root)) {
            List<Path> javaFiles = walk
                    .filter(Files::isRegularFile)
                    .filter(p -> p.toString().endsWith(".java"))
                    .sorted(Comparator.comparing(Path::toString))
                    .toList();
            for (Path p : javaFiles) {
                results.add(analyzeFile(p));
            }
        }
        return results;
    }

    private List<MethodMetrics> extractAndAnalyzeMethods(String sanitized) {
        List<MethodMetrics> methods = new ArrayList<>();
        String[] lines = sanitized.split("\n", -1);

        int braceDepth = 0;
        StringBuilder headerBuffer = new StringBuilder();
        int headerStartLine = 1;

        for (int lineIdx = 0; lineIdx < lines.length; lineIdx++) {
            String line = lines[lineIdx];
            int lineNum = lineIdx + 1;
            String trimmed = line.trim();

            if (braceDepth == 1) {
                if (trimmed.isEmpty() || trimmed.startsWith("@")) {
                    if (headerBuffer.length() == 0) {
                        headerStartLine = lineNum + 1;
                    }
                } else {
                    if (headerBuffer.length() == 0) {
                        headerStartLine = lineNum;
                    }
                    headerBuffer.append(' ').append(trimmed);
                }
            }

            for (int i = 0; i < line.length(); i++) {
                char c = line.charAt(i);
                if (c == '{') {
                    if (braceDepth == 1) {
                        String candidate = headerBuffer.toString().trim();
                        headerBuffer.setLength(0);
                        String methodName = parseMethodName(candidate);
                        if (methodName != null) {
                            int paramCount = countParameters(candidate);
                            int[] endInfo = findMatchingBrace(lines, lineIdx, i);
                            int endLineIdx = endInfo[0];
                            String body = extractSlice(lines, lineIdx, i + 1, endLineIdx, endInfo[1]);
                            MethodMetrics metrics = analyzeMethodBody(
                                    methodName, headerStartLine, endLineIdx + 1, paramCount, body);
                            methods.add(metrics);

                            // Jump to end of method body
                            lineIdx = endLineIdx;
                            line = lines[lineIdx];
                            i = endInfo[1];
                            headerStartLine = lineIdx + 2;
                            continue;
                        }
                    }
                    braceDepth++;
                } else if (c == '}') {
                    braceDepth = Math.max(0, braceDepth - 1);
                    if (braceDepth == 1) {
                        headerBuffer.setLength(0);
                        headerStartLine = lineNum + 1;
                    }
                } else if (c == ';' && braceDepth == 1) {
                    headerBuffer.setLength(0);
                    headerStartLine = lineNum + 1;
                }
            }
        }
        return methods;
    }

    private String parseMethodName(String header) {
        if (header.isEmpty()) return null;
        // Ignore type declarations, static initializers, lambdas, or assignments
        if (header.contains("=") && !header.contains("(")) return null;
        if (Pattern.compile("\\b(?:class|interface|enum|record)\\b").matcher(header).find()) return null;

        int parenOpen = header.indexOf('(');
        int parenClose = header.lastIndexOf(')');
        if (parenOpen <= 0 || parenClose < parenOpen) return null;

        // Check if '=' appears before '(' (e.g. field initializer with lambda or method call)
        int eqIdx = header.indexOf('=');
        if (eqIdx >= 0 && eqIdx < parenOpen) return null;

        String beforeParen = header.substring(0, parenOpen).trim();
        String[] tokens = beforeParen.split("\\s+");
        if (tokens.length == 0) return null;
        String name = tokens[tokens.length - 1];
        if (!name.matches("[A-Za-z_][A-Za-z0-9_]*")) return null;
        if (CONTROL_KEYWORDS.contains(name)) return null;
        return name;
    }

    private int countParameters(String header) {
        int open = header.indexOf('(');
        int close = header.lastIndexOf(')');
        if (open < 0 || close <= open + 1) return 0;
        String params = header.substring(open + 1, close).trim();
        if (params.isEmpty()) return 0;

        int count = 1;
        int angleDepth = 0;
        int parenDepth = 0;
        for (int i = 0; i < params.length(); i++) {
            char c = params.charAt(i);
            if (c == '<') angleDepth++;
            else if (c == '>') angleDepth = Math.max(0, angleDepth - 1);
            else if (c == '(') parenDepth++;
            else if (c == ')') parenDepth = Math.max(0, parenDepth - 1);
            else if (c == ',' && angleDepth == 0 && parenDepth == 0) count++;
        }
        return count;
    }

    private int[] findMatchingBrace(String[] lines, int startLineIdx, int openBraceCol) {
        int depth = 1;
        for (int l = startLineIdx; l < lines.length; l++) {
            String line = lines[l];
            int startCol = (l == startLineIdx) ? openBraceCol + 1 : 0;
            for (int c = startCol; c < line.length(); c++) {
                char ch = line.charAt(c);
                if (ch == '{') depth++;
                else if (ch == '}') {
                    depth--;
                    if (depth == 0) {
                        return new int[]{l, c};
                    }
                }
            }
        }
        return new int[]{lines.length - 1, Math.max(0, lines[lines.length - 1].length() - 1)};
    }

    private String extractSlice(String[] lines, int startLine, int startCol, int endLine, int endCol) {
        StringBuilder sb = new StringBuilder();
        for (int l = startLine; l <= endLine; l++) {
            String line = lines[l];
            int from = (l == startLine) ? Math.min(startCol, line.length()) : 0;
            int to = (l == endLine) ? Math.min(endCol, line.length()) : line.length();
            if (from <= to) {
                sb.append(line, from, to);
            }
            if (l < endLine) sb.append('\n');
        }
        return sb.toString();
    }

    private MethodMetrics analyzeMethodBody(
            String name, int startLine, int endLine, int paramCount, String body) {
        int cyclomatic = 1;
        int cognitive = 0;
        int maxNesting = 0;
        int currentNesting = 0;

        int sloc = 0;
        for (String l : body.split("\n", -1)) {
            if (!l.trim().isEmpty()) sloc++;
        }

        // Tokenize body for accurate control-flow and nesting analysis
        int n = body.length();
        int i = 0;
        String lastLogicalOp = null;
        boolean pendingElse = false;

        while (i < n) {
            char c = body.charAt(i);
            if (Character.isWhitespace(c)) {
                i++;
                continue;
            }

            if (c == '{') {
                currentNesting++;
                if (currentNesting > maxNesting) {
                    maxNesting = currentNesting;
                }
                pendingElse = false;
                i++;
                continue;
            }

            if (c == '}') {
                currentNesting = Math.max(0, currentNesting - 1);
                pendingElse = false;
                i++;
                continue;
            }

            if (c == '&' && i + 1 < n && body.charAt(i + 1) == '&') {
                cyclomatic++;
                if (!"&&".equals(lastLogicalOp)) {
                    cognitive++;
                    lastLogicalOp = "&&";
                }
                i += 2;
                continue;
            }

            if (c == '|' && i + 1 < n && body.charAt(i + 1) == '|') {
                cyclomatic++;
                if (!"||".equals(lastLogicalOp)) {
                    cognitive++;
                    lastLogicalOp = "||";
                }
                i += 2;
                continue;
            }

            if (c == ';') {
                lastLogicalOp = null;
                pendingElse = false;
                i++;
                continue;
            }

            // Ternary '?' (avoid generic wildcard <?>)
            if (c == '?') {
                char prevNonSpace = prevNonSpace(body, i - 1);
                if (prevNonSpace != '<' && prevNonSpace != ',') {
                    cyclomatic++;
                    cognitive += 1 + currentNesting;
                }
                i++;
                continue;
            }

            if (Character.isJavaIdentifierStart(c)) {
                int start = i;
                while (i < n && Character.isJavaIdentifierPart(body.charAt(i))) {
                    i++;
                }
                String word = body.substring(start, i);

                switch (word) {
                    case "else" -> {
                        pendingElse = true;
                        // Peek if next word is "if"; if not, it's a plain else (+1 cognitive)
                        String nextWord = peekNextWord(body, i);
                        if (!"if".equals(nextWord)) {
                            cognitive += 1;
                        }
                    }
                    case "if" -> {
                        cyclomatic++;
                        if (pendingElse) {
                            cognitive += 1;
                            pendingElse = false;
                        } else {
                            cognitive += 1 + currentNesting;
                        }
                    }
                    case "for", "while", "catch" -> {
                        cyclomatic++;
                        cognitive += 1 + currentNesting;
                        pendingElse = false;
                    }
                    case "switch" -> {
                        cognitive += 1 + currentNesting;
                        pendingElse = false;
                    }
                    case "case" -> {
                        cyclomatic++;
                        pendingElse = false;
                    }
                    default -> {
                        if (!word.equals("if")) {
                            pendingElse = false;
                        }
                    }
                }
                continue;
            }

            i++;
        }

        return new MethodMetrics(
                name,
                startLine,
                endLine,
                Math.max(1, sloc),
                cyclomatic,
                cognitive,
                maxNesting,
                paramCount
        );
    }

    private char prevNonSpace(String s, int idx) {
        for (int i = idx; i >= 0; i--) {
            char c = s.charAt(i);
            if (!Character.isWhitespace(c)) return c;
        }
        return '\0';
    }

    private String peekNextWord(String s, int idx) {
        int i = idx;
        while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++;
        if (i < s.length() && Character.isJavaIdentifierStart(s.charAt(i))) {
            int start = i;
            while (i < s.length() && Character.isJavaIdentifierPart(s.charAt(i))) i++;
            return s.substring(start, i);
        }
        return "";
    }

    private String extractFirst(Pattern pattern, String text, String fallback) {
        Matcher m = pattern.matcher(text);
        return m.find() ? m.group(1) : fallback;
    }

    private String stripExtension(String name) {
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }
}
