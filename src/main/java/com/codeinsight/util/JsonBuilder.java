package com.codeinsight.util;

import com.codeinsight.model.FileAnalysisResult;
import com.codeinsight.model.HalsteadMetrics;
import com.codeinsight.model.MethodMetrics;

import java.util.List;
import java.util.Locale;

public final class JsonBuilder {

    private JsonBuilder() {}

    public static String escape(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder(s.length() + 16);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\b' -> sb.append("\\b");
                case '\f' -> sb.append("\\f");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
        return sb.toString();
    }

    public static String extractJsonStringField(String json, String fieldName) {
        if (json == null || fieldName == null) return null;
        String key = "\"" + fieldName + "\"";
        int searchFrom = 0;
        int colon = -1;
        while (true) {
            int idx = json.indexOf(key, searchFrom);
            if (idx < 0) return null;
            int afterKey = idx + key.length();
            int pos = afterKey;
            while (pos < json.length() && Character.isWhitespace(json.charAt(pos))) {
                pos++;
            }
            if (pos < json.length() && json.charAt(pos) == ':') {
                colon = pos;
                break;
            }
            searchFrom = afterKey;
        }
        int startQuote = -1;
        for (int i = colon + 1; i < json.length(); i++) {
            char c = json.charAt(i);
            if (!Character.isWhitespace(c)) {
                if (c == '"') {
                    startQuote = i;
                }
                break;
            }
        }
        if (startQuote < 0) return null;

        StringBuilder sb = new StringBuilder();
        for (int i = startQuote + 1; i < json.length(); i++) {
            char c = json.charAt(i);
            if (c == '\\' && i + 1 < json.length()) {
                char next = json.charAt(++i);
                switch (next) {
                    case '"' -> sb.append('"');
                    case '\\' -> sb.append('\\');
                    case '/' -> sb.append('/');
                    case 'b' -> sb.append('\b');
                    case 'f' -> sb.append('\f');
                    case 'n' -> sb.append('\n');
                    case 'r' -> sb.append('\r');
                    case 't' -> sb.append('\t');
                    case 'u' -> {
                        if (i + 4 < json.length()) {
                            String hex = json.substring(i + 1, i + 5);
                            sb.append((char) Integer.parseInt(hex, 16));
                            i += 4;
                        }
                    }
                    default -> sb.append(next);
                }
            } else if (c == '"') {
                return sb.toString();
            } else {
                sb.append(c);
            }
        }
        return null;
    }

    public static String toProjectJson(String targetLabel, List<FileAnalysisResult> files) {
        int totalSloc = 0;
        int totalLines = 0;
        int totalMethods = 0;
        int totalCyclomatic = 0;
        int totalCognitive = 0;
        int maxCyclomatic = 0;
        int maxNesting = 0;
        double sumMi = 0.0;

        for (FileAnalysisResult f : files) {
            totalSloc += f.getSloc();
            totalLines += f.getTotalLines();
            totalMethods += f.getMethodCount();
            totalCyclomatic += f.getTotalCyclomatic();
            totalCognitive += f.getTotalCognitive();
            if (f.getMaxCyclomatic() > maxCyclomatic) maxCyclomatic = f.getMaxCyclomatic();
            if (f.getMaxNestingDepth() > maxNesting) maxNesting = f.getMaxNestingDepth();
            sumMi += f.getMaintainabilityIndex();
        }

        double avgMi = files.isEmpty() ? 100.0 : sumMi / files.size();
        double avgCc = totalMethods == 0 ? 1.0 : (double) totalCyclomatic / totalMethods;

        StringBuilder sb = new StringBuilder();
        sb.append("{\n");
        sb.append("  \"target\": \"").append(escape(targetLabel)).append("\",\n");
        sb.append("  \"summary\": {\n");
        sb.append("    \"fileCount\": ").append(files.size()).append(",\n");
        sb.append("    \"totalLines\": ").append(totalLines).append(",\n");
        sb.append("    \"totalSloc\": ").append(totalSloc).append(",\n");
        sb.append("    \"totalMethods\": ").append(totalMethods).append(",\n");
        sb.append("    \"totalCyclomatic\": ").append(totalCyclomatic).append(",\n");
        sb.append("    \"avgCyclomatic\": ").append(fmt(avgCc)).append(",\n");
        sb.append("    \"maxCyclomatic\": ").append(maxCyclomatic).append(",\n");
        sb.append("    \"totalCognitive\": ").append(totalCognitive).append(",\n");
        sb.append("    \"maxNestingDepth\": ").append(maxNesting).append(",\n");
        sb.append("    \"avgMaintainabilityIndex\": ").append(fmt(avgMi)).append("\n");
        sb.append("  },\n");
        sb.append("  \"files\": [\n");
        for (int i = 0; i < files.size(); i++) {
            appendFileJson(sb, files.get(i));
            if (i < files.size() - 1) sb.append(",");
            sb.append("\n");
        }
        sb.append("  ]\n");
        sb.append("}");
        return sb.toString();
    }

    private static void appendFileJson(StringBuilder sb, FileAnalysisResult f) {
        HalsteadMetrics h = f.getHalstead();
        sb.append("    {\n");
        sb.append("      \"fileName\": \"").append(escape(f.getFileName())).append("\",\n");
        sb.append("      \"filePath\": \"").append(escape(f.getFilePath())).append("\",\n");
        sb.append("      \"packageName\": \"").append(escape(f.getPackageName())).append("\",\n");
        sb.append("      \"className\": \"").append(escape(f.getClassName())).append("\",\n");
        sb.append("      \"totalLines\": ").append(f.getTotalLines()).append(",\n");
        sb.append("      \"sloc\": ").append(f.getSloc()).append(",\n");
        sb.append("      \"commentLines\": ").append(f.getCommentLines()).append(",\n");
        sb.append("      \"blankLines\": ").append(f.getBlankLines()).append(",\n");
        sb.append("      \"methodCount\": ").append(f.getMethodCount()).append(",\n");
        sb.append("      \"totalCyclomatic\": ").append(f.getTotalCyclomatic()).append(",\n");
        sb.append("      \"avgCyclomatic\": ").append(fmt(f.getAvgCyclomatic())).append(",\n");
        sb.append("      \"maxCyclomatic\": ").append(f.getMaxCyclomatic()).append(",\n");
        sb.append("      \"totalCognitive\": ").append(f.getTotalCognitive()).append(",\n");
        sb.append("      \"maxNestingDepth\": ").append(f.getMaxNestingDepth()).append(",\n");
        sb.append("      \"maintainabilityIndex\": ").append(fmt(f.getMaintainabilityIndex())).append(",\n");
        sb.append("      \"riskRating\": \"").append(f.getRiskRating()).append("\",\n");
        sb.append("      \"halstead\": {\n");
        sb.append("        \"distinctOperators\": ").append(h.getDistinctOperators()).append(",\n");
        sb.append("        \"distinctOperands\": ").append(h.getDistinctOperands()).append(",\n");
        sb.append("        \"totalOperators\": ").append(h.getTotalOperators()).append(",\n");
        sb.append("        \"totalOperands\": ").append(h.getTotalOperands()).append(",\n");
        sb.append("        \"vocabulary\": ").append(h.getVocabulary()).append(",\n");
        sb.append("        \"length\": ").append(h.getLength()).append(",\n");
        sb.append("        \"volume\": ").append(fmt(h.getVolume())).append(",\n");
        sb.append("        \"difficulty\": ").append(fmt(h.getDifficulty())).append(",\n");
        sb.append("        \"effort\": ").append(fmt(h.getEffort())).append(",\n");
        sb.append("        \"estimatedBugs\": ").append(fmt3(h.getEstimatedBugs())).append("\n");
        sb.append("      },\n");
        sb.append("      \"methods\": [\n");
        List<MethodMetrics> methods = f.getMethods();
        for (int i = 0; i < methods.size(); i++) {
            MethodMetrics m = methods.get(i);
            sb.append("        {");
            sb.append("\"name\": \"").append(escape(m.getName())).append("\", ");
            sb.append("\"startLine\": ").append(m.getStartLine()).append(", ");
            sb.append("\"endLine\": ").append(m.getEndLine()).append(", ");
            sb.append("\"sloc\": ").append(m.getSloc()).append(", ");
            sb.append("\"cyclomaticComplexity\": ").append(m.getCyclomaticComplexity()).append(", ");
            sb.append("\"cognitiveComplexity\": ").append(m.getCognitiveComplexity()).append(", ");
            sb.append("\"maxNestingDepth\": ").append(m.getMaxNestingDepth()).append(", ");
            sb.append("\"parameterCount\": ").append(m.getParameterCount()).append(", ");
            sb.append("\"riskLevel\": \"").append(m.getRiskLevel()).append("\"");
            sb.append("}");
            if (i < methods.size() - 1) sb.append(",");
            sb.append("\n");
        }
        sb.append("      ]\n");
        sb.append("    }");
    }

    private static String fmt(double v) {
        return String.format(Locale.US, "%.2f", v);
    }

    private static String fmt3(double v) {
        return String.format(Locale.US, "%.3f", v);
    }
}
