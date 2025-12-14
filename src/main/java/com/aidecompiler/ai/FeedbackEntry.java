package com.aidecompiler.ai;
public class FeedbackEntry {
    private String bytecodeHash;
    private String bytecodeSnippet;
    private String originalOutput;
    private String userCorrection;
    private int rating;
    private long timestamp;
    public FeedbackEntry(String bytecodeHash, String bytecodeSnippet, String originalOutput, String userCorrection, int rating) {
        this.bytecodeHash = bytecodeHash;
        this.bytecodeSnippet = bytecodeSnippet;
        this.originalOutput = originalOutput;
        this.userCorrection = userCorrection;
        this.rating = rating;
        this.timestamp = System.currentTimeMillis();
    }
    public String getBytecodeHash() { return bytecodeHash; }
    public String getBytecodeSnippet() { return bytecodeSnippet; }
    public String getOriginalOutput() { return originalOutput; }
    public String getUserCorrection() { return userCorrection; }
    public int getRating() { return rating; }
    public long getTimestamp() { return timestamp; }
}
