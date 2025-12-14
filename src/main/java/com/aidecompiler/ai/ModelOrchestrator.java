package com.aidecompiler.ai;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;
public class ModelOrchestrator {
    private static final int COMPLEXITY_THRESHOLD = 50; // Instruction count threshold
    private static final int GROQ_TOKEN_LIMIT = 8000;
    public enum ModelTier {
        FAST("gemini-2.0-flash"),
        REASONING("gemini-2.5-pro");
        private final String modelName;
        ModelTier(String modelName) {
            this.modelName = modelName;
        }
        public String getModelName() {
            return modelName;
        }
    }
    public ModelTier selectModel(ClassNode classNode) {
        int complexity = calculateComplexity(classNode);
        int estimatedTokens = estimateBytecodeTokens(classNode);
        System.out.println("[Orchestrator] Complexity score: " + complexity);
        System.out.println("[Orchestrator] Estimated tokens: " + estimatedTokens);
        if (estimatedTokens > GROQ_TOKEN_LIMIT) {
            System.out.println("[Orchestrator] Class too large for Groq, using FAST model");
            return ModelTier.FAST;
        }
        if (complexity > COMPLEXITY_THRESHOLD) {
            System.out.println("[Orchestrator] Routing to REASONING model (gemini-2.5-pro)");
            return ModelTier.REASONING;
        } else {
            System.out.println("[Orchestrator] Routing to FAST model (gemini-2.0-flash)");
            return ModelTier.FAST;
        }
    }
    private int calculateComplexity(ClassNode classNode) {
        int score = 0;
        score += classNode.methods.size() * 2;
        if (classNode.fields != null) {
            score += classNode.fields.size();
        }
        for (MethodNode method : classNode.methods) {
            if (method.instructions != null) {
                score += method.instructions.size() / 10; // Normalized
            }
        }
        return score;
    }
    private int estimateBytecodeTokens(ClassNode classNode) {
        int estimatedChars = 100;
        for (MethodNode method : classNode.methods) {
            estimatedChars += 50;
            if (method.instructions != null) {
                estimatedChars += method.instructions.size() * 30;
            }
        }
        return (int) (estimatedChars / 0.75);
    }
}
