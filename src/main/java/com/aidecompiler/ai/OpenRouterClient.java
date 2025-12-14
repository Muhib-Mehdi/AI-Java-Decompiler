package com.aidecompiler.ai;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import io.github.cdimascio.dotenv.Dotenv;
import okhttp3.*;
import org.objectweb.asm.tree.ClassNode;
import com.aidecompiler.core.BytecodeAnalyzer;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
public class OpenRouterClient implements ModelClient {
    private static final String OPENROUTER_API_URL = "https://openrouter.ai/api/v1/chat/completions";
    private static final String MODEL = "meta-llama/llama-3.3-70b-instruct:free";
    private final String apiKey;
    private final OkHttpClient httpClient;
    private final Gson gson;
    private final BytecodeAnalyzer analyzer;
    public OpenRouterClient() {
        this.httpClient = new OkHttpClient.Builder()
            .connectTimeout(60, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .build();
        this.gson = new Gson();
        this.analyzer = new BytecodeAnalyzer();
        this.apiKey = loadApiKey();
        if (apiKey == null || apiKey.isEmpty()) {
            System.err.println("[OpenRouter] No API key found. Set OPENROUTER_API_KEY in .env");
        } else {
            System.out.println("[OpenRouter] API key loaded successfully");
        }
    }
    private String loadApiKey() {
        try {
            Dotenv dotenv = Dotenv.configure()
                .directory(".")
                .ignoreIfMissing()
                .load();
            return dotenv.get("OPENROUTER_API_KEY");
        } catch (Exception e) {
            return null;
        }
    }
    public boolean isAvailable() {
        return apiKey != null && !apiKey.isEmpty();
    }
    @Override
    public String decompile(ClassNode classNode) {
        if (!isAvailable()) {
            return "// Error: OpenRouter API key not configured\n// Add OPENROUTER_API_KEY to your .env file\n// Get key at: https://openrouter.ai/keys";
        }
        String bytecodeDump = generateBytecodeDump(classNode);
        String prompt = buildPrompt(bytecodeDump);
        System.out.println("[OpenRouter] Sending request (Llama 3.3 70B Free)...");
        int maxRetries = 3;
        for (int attempt = 0; attempt < maxRetries; attempt++) {
            try {
                String response = callAPI(prompt);
                Thread.sleep(500);
                return "// Decompiled by OpenRouter (Llama 3.3 70B)\n\n" + response;
            } catch (IOException e) {
                System.err.println("[OpenRouter] API call failed (attempt " + (attempt + 1) + "): " + e.getMessage());
                if (e.getMessage().contains("429")) {
                    try {
                        Thread.sleep(2000 * (attempt + 1));
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                    }
                }
                if (attempt == maxRetries - 1) {
                    return "// Error: OpenRouter failed\n// " + e.getMessage();
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return "// Error: Request interrupted";
            }
        }
        return "// Error: Failed to decompile with OpenRouter";
    }
    private String callAPI(String prompt) throws IOException {
        JsonObject requestBody = new JsonObject();
        requestBody.addProperty("model", MODEL);
        requestBody.addProperty("temperature", 0.1);
        requestBody.addProperty("max_tokens", 4096);
        JsonArray messages = new JsonArray();
        JsonObject systemMsg = new JsonObject();
        systemMsg.addProperty("role", "system");
        systemMsg.addProperty("content", "You are an expert Java decompiler. Output only valid Java source code.");
        messages.add(systemMsg);
        JsonObject userMsg = new JsonObject();
        userMsg.addProperty("role", "user");
        userMsg.addProperty("content", prompt);
        messages.add(userMsg);
        requestBody.add("messages", messages);
        RequestBody body = RequestBody.create(
            requestBody.toString(),
            MediaType.parse("application/json")
        );
        Request request = new Request.Builder()
            .url(OPENROUTER_API_URL)
            .header("Authorization", "Bearer " + apiKey)
            .header("Content-Type", "application/json")
            .header("HTTP-Referer", "https://github.com/Muhib-Mehdi/4AI-Code-Decompiler")
            .header("X-Title", "4AI Code Decompiler")
            .post(body)
            .build();
        try (Response response = httpClient.newCall(request).execute()) {
            if (!response.isSuccessful()) {
                String errorBody = response.body() != null ? response.body().string() : "No error body";
                throw new IOException("API request failed: " + response.code() + " - " + errorBody);
            }
            String responseBody = response.body().string();
            return parseResponse(responseBody);
        }
    }
    private String parseResponse(String jsonResponse) {
        try {
            JsonObject root = gson.fromJson(jsonResponse, JsonObject.class);
            String content = root.getAsJsonArray("choices")
                .get(0).getAsJsonObject()
                .getAsJsonObject("message")
                .get("content").getAsString()
                .trim();
            if (content.startsWith("```java")) content = content.substring(7);
            else if (content.startsWith("```")) content = content.substring(3);
            if (content.endsWith("```")) content = content.substring(0, content.length() - 3);
            return content.trim();
        } catch (Exception e) {
            return "// Error parsing response: " + e.getMessage();
        }
    }
    private String buildPrompt(String bytecodeDump) {
        return "Convert this JVM bytecode to clean Java source code:\n\n" + bytecodeDump + 
               "\n\nOutput ONLY valid Java code, no explanations.";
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
