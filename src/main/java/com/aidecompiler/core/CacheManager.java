package com.aidecompiler.core;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
public class CacheManager {
    private static final String CACHE_DIR = ".cache_decompiled";
    public CacheManager() {
        createCacheDir();
    }
    private void createCacheDir() {
        File dir = new File(CACHE_DIR);
        if (!dir.exists()) {
            dir.mkdir();
        }
    }
    public String get(Path classFilePath) {
        try {
            String hash = computeHash(classFilePath);
            Path cachePath = Paths.get(CACHE_DIR, hash + ".java");
            if (Files.exists(cachePath)) {
                System.out.println("[Cache] Hit for " + classFilePath.getFileName());
                return Files.readString(cachePath, StandardCharsets.UTF_8);
            }
        } catch (Exception e) {
            System.err.println("[Cache] Error checking cache: " + e.getMessage());
        }
        return null; // Cache miss
    }
    public void put(Path classFilePath, String sourceCode) {
        if (sourceCode == null || sourceCode.isEmpty() || sourceCode.startsWith("// Error")) return;
        try {
            String hash = computeHash(classFilePath);
            Path cachePath = Paths.get(CACHE_DIR, hash + ".java");
            Files.writeString(cachePath, sourceCode, StandardCharsets.UTF_8);
            System.out.println("[Cache] Saved " + classFilePath.getFileName());
        } catch (Exception e) {
            System.err.println("[Cache] Error writing to cache: " + e.getMessage());
        }
    }
    private String computeHash(Path file) throws IOException, NoSuchAlgorithmException {
        byte[] fileBytes = Files.readAllBytes(file);
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        byte[] hashBytes = digest.digest(fileBytes);
        return bytesToHex(hashBytes);
    }
    private String bytesToHex(byte[] bytes) {
        StringBuilder hexString = new StringBuilder();
        for (byte b : bytes) {
            String hex = Integer.toHexString(0xff & b);
            if (hex.length() == 1) {
                hexString.append('0');
            }
            hexString.append(hex);
        }
        return hexString.toString();
    }
}
