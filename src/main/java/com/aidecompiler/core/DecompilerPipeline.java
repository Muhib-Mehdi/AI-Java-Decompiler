package com.aidecompiler.core;
import com.aidecompiler.ai.ModelClient;
import org.objectweb.asm.tree.ClassNode;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
public class DecompilerPipeline {
    private final ClassParser parser;
    private final ModelClient modelClient;
    private final BytecodeAnalyzer analyzer;
    public DecompilerPipeline(ModelClient modelClient) {
        this.parser = new ClassParser();
        this.modelClient = modelClient;
        this.analyzer = new BytecodeAnalyzer();
    }
    public String decompile(Path classFilePath) throws IOException {
        ClassNode classNode = parser.parse(classFilePath);
        return modelClient.decompile(classNode);
    }
    public String getBytecodeDump(Path classFilePath) throws IOException {
        ClassNode classNode = parser.parse(classFilePath);
        return generateBytecodeDump(classNode);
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
