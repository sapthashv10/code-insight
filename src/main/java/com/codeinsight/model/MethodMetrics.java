package com.codeinsight.model;

public class MethodMetrics {
    private final String name;
    private final int startLine;
    private final int endLine;
    private final int sloc;
    private final int cyclomaticComplexity;
    private final int cognitiveComplexity;
    private final int maxNestingDepth;
    private final int parameterCount;
    private final String riskLevel;

    public MethodMetrics(
            String name,
            int startLine,
            int endLine,
            int sloc,
            int cyclomaticComplexity,
            int cognitiveComplexity,
            int maxNestingDepth,
            int parameterCount) {
        this.name = name;
        this.startLine = startLine;
        this.endLine = endLine;
        this.sloc = sloc;
        this.cyclomaticComplexity = cyclomaticComplexity;
        this.cognitiveComplexity = cognitiveComplexity;
        this.maxNestingDepth = maxNestingDepth;
        this.parameterCount = parameterCount;
        this.riskLevel = computeRiskLevel(cyclomaticComplexity);
    }

    private static String computeRiskLevel(int cc) {
        if (cc <= 5) return "LOW";
        if (cc <= 10) return "MODERATE";
        if (cc <= 20) return "HIGH";
        return "CRITICAL";
    }

    public String getName() { return name; }
    public int getStartLine() { return startLine; }
    public int getEndLine() { return endLine; }
    public int getSloc() { return sloc; }
    public int getCyclomaticComplexity() { return cyclomaticComplexity; }
    public int getCognitiveComplexity() { return cognitiveComplexity; }
    public int getMaxNestingDepth() { return maxNestingDepth; }
    public int getParameterCount() { return parameterCount; }
    public String getRiskLevel() { return riskLevel; }
}
