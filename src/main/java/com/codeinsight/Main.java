package com.codeinsight;

import com.codeinsight.analyzer.ComplexityAnalyzer;
import com.codeinsight.model.FileAnalysisResult;
import com.codeinsight.model.MethodMetrics;
import com.codeinsight.server.WebServer;

import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;

public class Main {

    public static void main(String[] args) throws Exception {
        if (args.length == 0 || "--serve".equals(args[0])) {
            int port = 8080;
            for (int i = 0; i < args.length - 1; i++) {
                if ("--port".equals(args[i])) {
                    port = Integer.parseInt(args[i + 1]);
                }
            }
            Path webRoot = Path.of("/home/antigravity/code-insight/web");
            WebServer server = new WebServer(port, webRoot);
            server.start();
            // Keep daemon alive
            Thread.currentThread().join();
            return;
        }

        Path target = Path.of(args[0]);
        ComplexityAnalyzer analyzer = new ComplexityAnalyzer();
        List<FileAnalysisResult> results = analyzer.analyzePath(target);

        printCliReport(target.toString(), results);
    }

    private static void printCliReport(String target, List<FileAnalysisResult> results) {
        System.out.println("================================================================================");
        System.out.println("  CODE INSIGHT : JAVA SOURCE CODE COMPLEXITY ANALYZER");
        System.out.println("  Target: " + target);
        System.out.println("================================================================================");

        if (results.isEmpty()) {
            System.out.println("No .java files found.");
            return;
        }

        int totalSloc = 0;
        int totalMethods = 0;
        int maxCc = 0;
        double sumMi = 0;

        System.out.printf("%-32s %6s %7s %7s %7s %7s %-9s%n",
                "Class / File", "SLOC", "Methods", "MaxCC", "CogCC", "MI", "Risk");
        System.out.println("--------------------------------------------------------------------------------");

        List<FileAnalysisResult> sorted = results.stream()
                .sorted(Comparator.comparingInt(FileAnalysisResult::getMaxCyclomatic).reversed())
                .toList();

        for (FileAnalysisResult f : sorted) {
            totalSloc += f.getSloc();
            totalMethods += f.getMethodCount();
            if (f.getMaxCyclomatic() > maxCc) maxCc = f.getMaxCyclomatic();
            sumMi += f.getMaintainabilityIndex();

            System.out.printf("%-32s %6d %7d %7d %7d %7.1f %-9s%n",
                    truncate(f.getFileName(), 32),
                    f.getSloc(),
                    f.getMethodCount(),
                    f.getMaxCyclomatic(),
                    f.getTotalCognitive(),
                    f.getMaintainabilityIndex(),
                    f.getRiskRating());
        }

        System.out.println("--------------------------------------------------------------------------------");
        System.out.printf("Files: %d | Total SLOC: %d | Methods: %d | Peak Cyclomatic: %d | Avg MI: %.1f/100%n",
                results.size(), totalSloc, totalMethods, maxCc, sumMi / results.size());

        System.out.println("\nTop Complex Methods:");
        results.stream()
                .flatMap(f -> f.getMethods().stream().map(m -> new Object[]{f.getFileName(), m}))
                .sorted((a, b) -> Integer.compare(
                        ((MethodMetrics) b[1]).getCyclomaticComplexity(),
                        ((MethodMetrics) a[1]).getCyclomaticComplexity()))
                .limit(10)
                .forEach(pair -> {
                    String file = (String) pair[0];
                    MethodMetrics m = (MethodMetrics) pair[1];
                    System.out.printf("  - %-28s %-24s CC=%-3d Cog=%-3d Nest=%-2d [%s]%n",
                            truncate(file, 28),
                            truncate(m.getName() + "()", 24),
                            m.getCyclomaticComplexity(),
                            m.getCognitiveComplexity(),
                            m.getMaxNestingDepth(),
                            m.getRiskLevel());
                });
        System.out.println("================================================================================");
    }

    private static String truncate(String s, int max) {
        if (s.length() <= max) return s;
        return s.substring(0, max - 3) + "...";
    }
}
