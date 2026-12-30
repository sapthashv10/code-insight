package com.codeinsight.model;

public class HalsteadMetrics {
    private final int distinctOperators;
    private final int distinctOperands;
    private final int totalOperators;
    private final int totalOperands;
    private final int vocabulary;
    private final int length;
    private final double volume;
    private final double difficulty;
    private final double effort;
    private final double estimatedBugs;

    public HalsteadMetrics(
            int distinctOperators,
            int distinctOperands,
            int totalOperators,
            int totalOperands) {
        this.distinctOperators = distinctOperators;
        this.distinctOperands = distinctOperands;
        this.totalOperators = totalOperators;
        this.totalOperands = totalOperands;
        this.vocabulary = distinctOperators + distinctOperands;
        this.length = totalOperators + totalOperands;

        if (this.vocabulary > 0 && this.length > 0) {
            this.volume = this.length * (Math.log(this.vocabulary) / Math.log(2));
        } else {
            this.volume = 0.0;
        }

        if (distinctOperands > 0) {
            this.difficulty = (distinctOperators / 2.0) * ((double) totalOperands / distinctOperands);
        } else {
            this.difficulty = 0.0;
        }

        this.effort = this.difficulty * this.volume;
        this.estimatedBugs = this.volume / 3000.0;
    }

    public int getDistinctOperators() { return distinctOperators; }
    public int getDistinctOperands() { return distinctOperands; }
    public int getTotalOperators() { return totalOperators; }
    public int getTotalOperands() { return totalOperands; }
    public int getVocabulary() { return vocabulary; }
    public int getLength() { return length; }
    public double getVolume() { return volume; }
    public double getDifficulty() { return difficulty; }
    public double getEffort() { return effort; }
    public double getEstimatedBugs() { return estimatedBugs; }
}
