package com.aidecompiler.ai;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import io.github.cdimascio.dotenv.Dotenv;
import okhttp3.*;
import org.objectweb.asm.tree.ClassNode;
import com.aidecompiler.core.BytecodeAnalyzer;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
public class GeminiModelClient implements ModelClient {
    private static final String GEMINI_API_URL = "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent";
    private final List<String> apiKeys;
    private int currentKeyIndex = 0;
    private final OkHttpClient httpClient;
    private final Gson gson;
    private final BytecodeAnalyzer analyzer;
    private final FeedbackManager feedbackManager;
    public GeminiModelClient() {
        this.httpClient = new OkHttpClient();
        this.gson = new Gson();
        this.analyzer = new BytecodeAnalyzer();
        this.feedbackManager = new FeedbackManager();
        this.apiKeys = loadApiKeys();
        if (apiKeys.isEmpty()) {
            throw new RuntimeException("No Gemini API keys found in .env file");
        }
        System.out.println("[Gemini AI] Loaded " + apiKeys.size() + " API keys");
    }
    private List<String> loadApiKeys() {
        List<String> keys = new ArrayList<>();
        try {
            Dotenv dotenv = Dotenv.configure()
                    .directory(".")
                    .ignoreIfMissing()
                    .load();
            for (int i = 1; i <= 6; i++) {
                String key = dotenv.get("GEMINI_API_KEY_" + i);
                if (key != null && !key.isEmpty()) {
                    keys.add(key);
                }
            }
        } catch (Exception e) {
            System.err.println("[Gemini AI] Error loading .env file: " + e.getMessage());
        }
        return keys;
    }
    @Override
    public String decompile(ClassNode classNode) {
        String bytecodeDump = generateBytecodeDump(classNode);
        String prompt = buildPrompt(bytecodeDump);
        System.out.println("[Gemini AI] Sending request to Gemini API...");
        int maxRetries = apiKeys.size() * 3; // More retries with backoff
        int baseDelayMs = 1000;
        for (int attempt = 0; attempt < maxRetries; attempt++) {
            try {
                String response = callGeminiAPI(prompt);
                Thread.sleep(500);
                return "// Decompiled by Gemini AI (gemini-2.5-flash + RAG)\n\n" + response;
            } catch (IOException e) {
                String errorMsg = e.getMessage();
                boolean isRateLimit = errorMsg.contains("429") || errorMsg.contains("RATE_LIMIT") || errorMsg.contains("quota");
                boolean isTimeout = errorMsg.contains("timeout") || errorMsg.contains("timed out");
                System.err.println("[Gemini AI] API call failed (attempt " + (attempt + 1) + "): " + errorMsg);
                if (isRateLimit || isTimeout) {
                    int delayMs = baseDelayMs * (1 << Math.min(attempt, 5)); // Max 32 seconds
                    System.out.println("[Gemini AI] Rate limited. Waiting " + (delayMs / 1000) + "s before retry...");
                    try {
                        Thread.sleep(delayMs);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                    }
                }
                currentKeyIndex = (currentKeyIndex + 1) % apiKeys.size();
                if (attempt == maxRetries - 1) {
                    return "// Error: All Gemini API keys exhausted after " + maxRetries + " attempts\n// " + errorMsg;
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return "// Error: Request interrupted";
            }
        }
        return "// Error: Failed to decompile with Gemini AI";
    }
    private String callGeminiAPI(String prompt) throws IOException {
        String apiKey = apiKeys.get(currentKeyIndex);
        String url = GEMINI_API_URL + "?key=" + apiKey;
        JsonObject requestBody = new JsonObject();
        JsonObject contents = new JsonObject();
        JsonObject parts = new JsonObject();
        parts.addProperty("text", prompt);
        com.google.gson.JsonArray partsArray = new com.google.gson.JsonArray();
        partsArray.add(parts);
        contents.add("parts", partsArray);
        com.google.gson.JsonArray contentsArray = new com.google.gson.JsonArray();
        contentsArray.add(contents);
        requestBody.add("contents", contentsArray);
        RequestBody body = RequestBody.create(
                requestBody.toString(),
                MediaType.parse("application/json")
        );
        Request request = new Request.Builder()
                .url(url)
                .post(body)
                .build();
        try (Response response = httpClient.newCall(request).execute()) {
            if (!response.isSuccessful()) {
                String errorBody = response.body() != null ? response.body().string() : "No error body";
                System.err.println("[Gemini AI] Error Body: " + errorBody);
                throw new IOException("API request failed: " + response.code() + " " + response.message());
            }
            String responseBody = response.body().string();
            return parseGeminiResponse(responseBody);
        }
    }
    private String parseGeminiResponse(String jsonResponse) {
        try {
            JsonObject root = gson.fromJson(jsonResponse, JsonObject.class);
            return root.getAsJsonArray("candidates")
                    .get(0).getAsJsonObject()
                    .getAsJsonObject("content")
                    .getAsJsonArray("parts")
                    .get(0).getAsJsonObject()
                    .get("text").getAsString()
                    .trim();
        } catch (Exception e) {
            System.err.println("[Gemini AI] Failed to parse response: " + e.getMessage());
            return "// Error parsing Gemini response";
        }
    }
    private String buildPrompt(String bytecodeDump) {
        StringBuilder prompt = new StringBuilder();
        List<FeedbackEntry> examples = feedbackManager.findRelevantFeedback(bytecodeDump);
        prompt.append("You are an expert Java decompiler. Convert the following JVM Bytecode into clean, valid Java source code.\n\n");
        if (!examples.isEmpty()) {
            System.out.println("[Gemini AI] Including " + examples.size() + " RAG examples in prompt");
            prompt.append("Here are some reference examples:\n\n");
            for (FeedbackEntry entry : examples) {
                prompt.append("Input Bytecode:\n").append(entry.getBytecodeSnippet()).append("\n\n")
                      .append("Output Java Code:\n").append(entry.getUserCorrection()).append("\n\n");
            }
        } else {
            System.out.println("[Gemini AI] No RAG examples found for this bytecode");
        }
        prompt.append("Now decompile this bytecode:\n\n")
              .append(bytecodeDump).append("\n\n")
              .append("Return ONLY the Java source code, no explanations or markdown formatting.");
        return prompt.toString();
    }
    private String generateBytecodeDump(ClassNode classNode) {
        StringBuilder sb = new StringBuilder();
        sb.append("Class: ").append(classNode.name).append("\n");
        Map<String, List<String>> methods = analyzer.analyzeMethods(classNode);
        for (org.objectweb.asm.tree.MethodNode mn : classNode.methods) {
            sb.append("\nMethod: ").append(mn.name).append(" ").append(mn.desc).append("\n");
            List<String> instructions = methods.get(mn.name);
            if (instructions != null) {
                for (String insn : instructions) {
                    if (!insn.startsWith("LABEL") && !insn.startsWith("FRAME") && !insn.startsWith("LINE")) {
                        sb.append("  ").append(insn).append("\n");
                    }
                }
            }
        }
        return sb.toString();
    }
}
