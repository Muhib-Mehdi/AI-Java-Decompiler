package com.aidecompiler.ai;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.security.MessageDigest;
import java.util.stream.Collectors;
public class FeedbackManager {
    private static final String FEEDBACK_FILE = System.getProperty("user.home") + "/.aidecompiler/feedback.json";
    private final Gson gson = new Gson();
    private List<FeedbackEntry> feedbackList;
    public FeedbackManager() {
        loadFeedback();
        if (feedbackList.isEmpty()) {
            loadSeedData();
        }
        System.out.println("[RAG] FeedbackManager initialized with " + feedbackList.size() + " entries");
    }
    private void loadFeedback() {
        try {
            Path path = Paths.get(FEEDBACK_FILE);
            if (Files.exists(path)) {
                String json = Files.readString(path);
                feedbackList = gson.fromJson(json, new TypeToken<List<FeedbackEntry>>(){}.getType());
                System.out.println("[RAG] Loaded " + feedbackList.size() + " feedback entries from " + FEEDBACK_FILE);
            } else {
                feedbackList = new ArrayList<>();
                System.out.println("[RAG] No existing feedback file found at " + FEEDBACK_FILE);
            }
        } catch (Exception e) {
            e.printStackTrace();
            feedbackList = new ArrayList<>();
        }
    }
    private void loadSeedData() {
        try (InputStream is = getClass().getResourceAsStream("/seed_feedback.json")) {
            if (is != null) {
                String json = new String(is.readAllBytes());
                List<FeedbackEntry> seeds = gson.fromJson(json, new TypeToken<List<FeedbackEntry>>(){}.getType());
                feedbackList.addAll(seeds);
                persist();
                System.out.println("[RAG] Loaded " + seeds.size() + " seed examples");
            }
        } catch (Exception e) {
            System.err.println("Failed to load seed data: " + e.getMessage());
        }
    }
    public void saveFeedback(String bytecodeSnippet, String originalOutput, String userCorrection, int rating) {
        String hash = computeHash(bytecodeSnippet);
        FeedbackEntry entry = new FeedbackEntry(hash, bytecodeSnippet, originalOutput, userCorrection, rating);
        feedbackList.add(entry);
        persist();
        System.out.println("[RAG] Saved feedback (rating=" + rating + "). Total entries: " + feedbackList.size());
        System.out.println("[RAG] Bytecode snippet (first 100 chars): " + bytecodeSnippet.substring(0, Math.min(100, bytecodeSnippet.length())));
    }
    private void persist() {
        try {
            Path path = Paths.get(FEEDBACK_FILE);
            Files.createDirectories(path.getParent());
            Files.writeString(path, gson.toJson(feedbackList));
            System.out.println("[RAG] Persisted " + feedbackList.size() + " entries to " + FEEDBACK_FILE);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }
    public List<FeedbackEntry> findRelevantFeedback(String currentBytecodeSnippet) {
        System.out.println("[RAG] Searching for relevant feedback. Current bytecode (first 100 chars): " + 
                          currentBytecodeSnippet.substring(0, Math.min(100, currentBytecodeSnippet.length())));
        List<FeedbackEntry> results = feedbackList.stream()
                .filter(e -> e.getRating() >= 4)
                .sorted((e1, e2) -> Double.compare(
                        calculateSimilarity(e2.getBytecodeSnippet(), currentBytecodeSnippet),
                        calculateSimilarity(e1.getBytecodeSnippet(), currentBytecodeSnippet)
                ))
                .limit(3)
                .collect(Collectors.toList());
        System.out.println("[RAG] Found " + results.size() + " relevant examples");
        for (int i = 0; i < results.size(); i++) {
            double sim = calculateSimilarity(results.get(i).getBytecodeSnippet(), currentBytecodeSnippet);
            System.out.println("[RAG]   Example " + (i+1) + " similarity: " + String.format("%.2f", sim));
        }
        return results;
    }
    private double calculateSimilarity(String s1, String s2) {
        Set<String> set1 = new HashSet<>(Arrays.asList(s1.split("\\s+")));
        Set<String> set2 = new HashSet<>(Arrays.asList(s2.split("\\s+")));
        Set<String> intersection = new HashSet<>(set1);
        intersection.retainAll(set2);
        Set<String> union = new HashSet<>(set1);
        union.addAll(set2);
        if (union.isEmpty()) return 0.0;
        return (double) intersection.size() / union.size();
    }
    private String computeHash(String content) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(content.getBytes("UTF-8"));
            StringBuilder hexString = new StringBuilder();
            for (byte b : hash) {
                String hex = Integer.toHexString(0xff & b);
                if (hex.length() == 1) hexString.append('0');
                hexString.append(hex);
            }
            return hexString.toString();
        } catch (Exception e) {
            return String.valueOf(content.hashCode());
        }
    }
}
