package com.aidecompiler.ai;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import io.github.cdimascio.dotenv.Dotenv;
import okhttp3.*;
import org.objectweb.asm.tree.ClassNode;
import com.aidecompiler.core.BytecodeAnalyzer;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
public class GroqModelClient implements StreamingModelClient {
    private static final String GROQ_API_URL = "https://api.groq.com/openai/v1/chat/completions";
    private static final String MODEL = "llama-3.3-70b-versatile";
    private static final int MAX_INPUT_TOKENS = 8000;
    private final String apiKey;
    private final OkHttpClient httpClient;
    private final Gson gson;
    private final BytecodeAnalyzer analyzer;
    public GroqModelClient() {
        this.httpClient = new OkHttpClient.Builder()
            .connectTimeout(60, TimeUnit.SECONDS)
            .readTimeout(300, TimeUnit.SECONDS) // Longer for streaming
            .build();
        this.gson = new Gson();
        this.analyzer = new BytecodeAnalyzer();
        this.apiKey = loadApiKey();
        if (apiKey == null || apiKey.isEmpty()) {
            System.err.println("[Groq] No API key found. Set GROQ_API_KEY in .env");
        } else {
            System.out.println("[Groq] API key loaded (streaming enabled)");
        }
    }
    private String loadApiKey() {
        try {
            Dotenv dotenv = Dotenv.configure()
                .directory(".")
                .ignoreIfMissing()
                .load();
            return dotenv.get("GROQ_API_KEY");
        } catch (Exception e) {
            return null;
        }
    }
    public boolean isAvailable() {
        return apiKey != null && !apiKey.isEmpty();
    }
    @Override
    public boolean supportsStreaming() {
        return true;
    }
    @Override
    public String decompile(ClassNode classNode) {
        if (!isAvailable()) {
            return "// Error: Groq API key not configured\n// Add GROQ_API_KEY to your .env file";
        }
        StringBuilder result = new StringBuilder();
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<String> error = new AtomicReference<>();
        decompileStreaming(classNode, 
            chunk -> result.append(chunk),
            latch::countDown,
            err -> { error.set(err); latch.countDown(); }
        );
        try {
            latch.await(120, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return "// Error: Request interrupted";
        }
        if (error.get() != null) {
            return "// Error: " + error.get();
        }
        return "// Decompiled by Groq (Llama 3.3 70B - Streaming)\n\n" + result.toString();
    }
    @Override
    public void decompileStreaming(ClassNode classNode, Consumer<String> onChunk, 
                                    Runnable onComplete, Consumer<String> onError) {
        if (!isAvailable()) {
            onError.accept("Groq API key not configured");
            return;
        }
        String bytecodeDump = generateBytecodeDump(classNode);
        String prompt = buildPrompt(bytecodeDump);
        System.out.println("[Groq] Starting streaming request (Llama 3.3 70B)...");
        JsonObject requestBody = new JsonObject();
        requestBody.addProperty("model", MODEL);
        requestBody.addProperty("temperature", 0.1);
        requestBody.addProperty("max_tokens", 4096);
        requestBody.addProperty("stream", true); // Enable streaming
        JsonArray messages = new JsonArray();
        JsonObject systemMsg = new JsonObject();
        systemMsg.addProperty("role", "system");
        systemMsg.addProperty("content", "You are an expert Java decompiler. Output only valid Java source code, no explanations or markdown.");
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
            .url(GROQ_API_URL)
            .header("Authorization", "Bearer " + apiKey)
            .header("Content-Type", "application/json")
            .header("Accept", "text/event-stream")
            .post(body)
            .build();
        httpClient.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                System.err.println("[Groq] Streaming failed: " + e.getMessage());
                onError.accept(e.getMessage());
            }
            @Override
            public void onResponse(Call call, Response response) throws IOException {
                if (!response.isSuccessful()) {
                    String errorBody = response.body() != null ? response.body().string() : "Unknown error";
                    onError.accept("API error: " + response.code() + " - " + errorBody);
                    return;
                }
                try (BufferedReader reader = new BufferedReader(
                        new InputStreamReader(response.body().byteStream()))) {
                    String line;
                    StringBuilder contentBuffer = new StringBuilder();
                    boolean inCodeBlock = false;
                    while ((line = reader.readLine()) != null) {
                        if (line.startsWith("data: ")) {
                            String data = line.substring(6).trim();
                            if (data.equals("[DONE]")) {
                                break;
                            }
                            try {
                                JsonObject chunk = gson.fromJson(data, JsonObject.class);
                                JsonArray choices = chunk.getAsJsonArray("choices");
                                if (choices != null && choices.size() > 0) {
                                    JsonObject delta = choices.get(0).getAsJsonObject()
                                        .getAsJsonObject("delta");
                                    if (delta != null && delta.has("content")) {
                                        String content = delta.get("content").getAsString();
                                        if (content.contains("```java")) {
                                            inCodeBlock = true;
                                            content = content.replace("```java", "");
                                        } else if (content.contains("```")) {
                                            if (inCodeBlock) {
                                                content = content.replace("```", "");
                                                inCodeBlock = false;
                                            }
                                        }
                                        if (!content.isEmpty()) {
                                            onChunk.accept(content);
                                        }
                                    }
                                }
                            } catch (Exception e) {
                            }
                        }
                    }
                    System.out.println("[Groq] Streaming complete");
                    onComplete.run();
                } catch (Exception e) {
                    onError.accept("Stream parsing error: " + e.getMessage());
                }
            }
        });
    }
    private String buildPrompt(String bytecodeDump) {
        StringBuilder prompt = new StringBuilder();
        prompt.append("Convert this JVM bytecode to clean, valid Java source code:\n\n");
        prompt.append(bytecodeDump).append("\n\n");
        prompt.append("Requirements:\n");
        prompt.append("1. Preserve exact class and method names\n");
        prompt.append("2. Use proper Java naming conventions\n");
        prompt.append("3. Infer types intelligently\n");
        prompt.append("4. Output ONLY Java code, no explanations or markdown");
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
        String dump = sb.toString();
        return truncateToTokenLimit(dump);
    }
    private int estimateTokens(String text) {
        return (int) (text.length() / 0.75);
    }
    private String truncateToTokenLimit(String bytecode) {
        int estimatedTokens = estimateTokens(bytecode);
        if (estimatedTokens <= MAX_INPUT_TOKENS) {
            return bytecode;
        }
        System.out.println("[Groq] Bytecode too large (" + estimatedTokens + " tokens), truncating to fit " + MAX_INPUT_TOKENS + " token limit...");
        int targetChars = (int) (MAX_INPUT_TOKENS * 0.75);
        String truncated = bytecode.substring(0, Math.min(targetChars, bytecode.length()));
        truncated += "\n\n[... bytecode truncated to fit token limit ...]";
        return truncated;
    }
}
