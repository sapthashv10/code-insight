package com.codeinsight.model;

import java.util.List;

public class FileAnalysisResult {
    private final String fileName;
    private final String filePath;
    private final String packageName;
    private final String className;
    private final int totalLines;
    private final int sloc;
    private final int commentLines;
    private final int blankLines;
    private final int methodCount;
    private final int totalCyclomatic;
    private final double avgCyclomatic;
    private final int maxCyclomatic;
    private final int totalCognitive;
    private final int maxNestingDepth;
    private final double maintainabilityIndex;
    private final String riskRating;
    private final HalsteadMetrics halstead;
    private final List<MethodMetrics> methods;

    public FileAnalysisResult(
            String fileName,
            String filePath,
            String packageName,
            String className,
            int totalLines,
            int sloc,
            int commentLines,
            int blankLines,
            HalsteadMetrics halstead,
            List<MethodMetrics> methods) {
        this.fileName = fileName;
        this.filePath = filePath;
        this.packageName = packageName;
        this.className = className;
        this.totalLines = totalLines;
        this.sloc = sloc;
        this.commentLines = commentLines;
        this.blankLines = blankLines;
        this.halstead = halstead;
        this.methods = methods;
        this.methodCount = methods.size();

        int sumCc = 0;
        int maxCc = methods.isEmpty() ? 1 : 0;
        int sumCog = 0;
        int maxNest = 0;
        for (MethodMetrics m : methods) {
            sumCc += m.getCyclomaticComplexity();
            if (m.getCyclomaticComplexity() > maxCc) maxCc = m.getCyclomaticComplexity();
            sumCog += m.getCognitiveComplexity();
            if (m.getMaxNestingDepth() > maxNest) maxNest = m.getMaxNestingDepth();
        }
        this.totalCyclomatic = methods.isEmpty() ? 1 : sumCc;
        this.avgCyclomatic = methods.isEmpty() ? 1.0 : (double) sumCc / methods.size();
        this.maxCyclomatic = maxCc;
        this.totalCognitive = sumCog;
        this.maxNestingDepth = maxNest;
        this.maintainabilityIndex = computeMaintainabilityIndex(halstead.getVolume(), this.avgCyclomatic, sloc);
        this.riskRating = computeRiskRating(this.maxCyclomatic, this.maintainabilityIndex);
    }

    private static double computeMaintainabilityIndex(double volume, double avgCc, int sloc) {
        if (sloc <= 0) return 100.0;
        double lnVol = volume > 0 ? Math.log(volume) : 0.0;
        double lnLoc = Math.log(sloc);
        double rawMi = 171.0 - 5.2 * lnVol - 0.23 * avgCc - 16.2 * lnLoc;
        double normalized = (rawMi * 100.0) / 171.0;
        return Math.max(0.0, Math.min(100.0, normalized));
    }

    private static String computeRiskRating(int maxCc, double mi) {
        if (maxCc > 20 || mi < 35.0) return "CRITICAL";
        if (maxCc > 10 || mi < 55.0) return "HIGH";
        if (maxCc > 5 || mi < 75.0) return "MODERATE";
        return "LOW";
    }

    public String getFileName() { return fileName; }
    public String getFilePath() { return filePath; }
    public String getPackageName() { return packageName; }
    public String getClassName() { return className; }
    public int getTotalLines() { return totalLines; }
    public int getSloc() { return sloc; }
    public int getCommentLines() { return commentLines; }
    public int getBlankLines() { return blankLines; }
    public int getMethodCount() { return methodCount; }
    public int getTotalCyclomatic() { return totalCyclomatic; }
    public double getAvgCyclomatic() { return avgCyclomatic; }
    public int getMaxCyclomatic() { return maxCyclomatic; }
    public int getTotalCognitive() { return totalCognitive; }
    public int getMaxNestingDepth() { return maxNestingDepth; }
    public double getMaintainabilityIndex() { return maintainabilityIndex; }
    public String getRiskRating() { return riskRating; }
    public HalsteadMetrics getHalstead() { return halstead; }
    public List<MethodMetrics> getMethods() { return methods; }
}
