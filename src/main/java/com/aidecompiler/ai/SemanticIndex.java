package com.aidecompiler.ai;
import java.util.*;
public class SemanticIndex {
    private final List<IndexEntry> entries = new ArrayList<>();
    public void addEntry(String id, String text) {
        entries.add(new IndexEntry(id, text, tokenize(text)));
    }
    public void clear() {
        entries.clear();
    }
    public List<String> findSimilar(String query, int topK) {
        if (entries.isEmpty()) {
            return Collections.emptyList();
        }
        Set<String> queryTokens = tokenize(query);
        Map<String, Double> idfCache = computeIDF();
        List<ScoredEntry> scored = new ArrayList<>();
        for (IndexEntry entry : entries) {
            double score = cosineSimilarity(queryTokens, entry.tokens, idfCache);
            scored.add(new ScoredEntry(entry.id, score));
        }
        scored.sort((a, b) -> Double.compare(b.score, a.score));
        List<String> results = new ArrayList<>();
        for (int i = 0; i < Math.min(topK, scored.size()); i++) {
            if (scored.get(i).score > 0) {
                results.add(scored.get(i).id);
            }
        }
        return results;
    }
    private Set<String> tokenize(String text) {
        Set<String> tokens = new HashSet<>();
        if (text == null) return tokens;
        for (String token : text.toLowerCase().split("[^a-z0-9]+")) {
            if (token.length() > 2) { // Skip very short tokens
                tokens.add(token);
            }
        }
        return tokens;
    }
    private Map<String, Double> computeIDF() {
        Map<String, Integer> docFreq = new HashMap<>();
        for (IndexEntry entry : entries) {
            for (String token : entry.tokens) {
                docFreq.merge(token, 1, Integer::sum);
            }
        }
        Map<String, Double> idf = new HashMap<>();
        int n = entries.size();
        for (Map.Entry<String, Integer> e : docFreq.entrySet()) {
            idf.put(e.getKey(), Math.log((double) n / e.getValue()));
        }
        return idf;
    }
    private double cosineSimilarity(Set<String> a, Set<String> b, Map<String, Double> idf) {
        double dotProduct = 0;
        double normA = 0;
        double normB = 0;
        Set<String> allTokens = new HashSet<>(a);
        allTokens.addAll(b);
        for (String token : allTokens) {
            double weightA = a.contains(token) ? idf.getOrDefault(token, 1.0) : 0;
            double weightB = b.contains(token) ? idf.getOrDefault(token, 1.0) : 0;
            dotProduct += weightA * weightB;
            normA += weightA * weightA;
            normB += weightB * weightB;
        }
        if (normA == 0 || normB == 0) return 0;
        return dotProduct / (Math.sqrt(normA) * Math.sqrt(normB));
    }
    private static class IndexEntry {
        String id;
        String text;
        Set<String> tokens;
        IndexEntry(String id, String text, Set<String> tokens) {
            this.id = id;
            this.text = text;
            this.tokens = tokens;
        }
    }
    private static class ScoredEntry {
        String id;
        double score;
        ScoredEntry(String id, double score) {
            this.id = id;
            this.score = score;
        }
    }
}
