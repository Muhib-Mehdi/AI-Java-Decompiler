package com.aidecompiler.ai;
import com.aidecompiler.core.BytecodeAnalyzer;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;
import java.util.List;
import java.util.Map;
public class LocalHeuristicFallback implements ModelClient {
    private final BytecodeAnalyzer analyzer = new BytecodeAnalyzer();
    @Override
    public String decompile(ClassNode classNode) {
        StringBuilder source = new StringBuilder();
        String packageName = classNode.name.contains("/") 
            ? classNode.name.substring(0, classNode.name.lastIndexOf('/')).replace('/', '.') 
            : "";
        if (!packageName.isEmpty()) {
            source.append("package ").append(packageName).append(";\n\n");
        }
        String className = classNode.name.substring(classNode.name.lastIndexOf('/') + 1);
        source.append("public class ").append(className).append(" {\n\n");
        Map<String, List<String>> methodInstructions = analyzer.analyzeMethods(classNode);
        for (MethodNode method : classNode.methods) {
            String methodName = method.name;
            if ("<init>".equals(methodName)) {
                methodName = className; // Constructor
            }
            source.append("    // Method: ").append(methodName).append("\n");
            source.append("    public void ").append(methodName).append("() {\n");
            List<String> instructions = methodInstructions.get(method.name);
            if (instructions != null) {
                for (int i = 0; i < instructions.size(); i++) {
                    String insn = instructions.get(i);
                    if (insn.contains("GETSTATIC java/lang/System.out") && i + 2 < instructions.size()) {
                        String nextInsn = instructions.get(i + 1);
                        String nextNextInsn = instructions.get(i + 2);
                        if (nextInsn.startsWith("LDC") && nextNextInsn.contains("INVOKEVIRTUAL java/io/PrintStream.println")) {
                            String message = nextInsn.substring(4).trim(); // Remove "LDC "
                            source.append("        System.out.println(\"").append(message).append("\");\n");
                            i += 2; // Skip the next two instructions
                            continue;
                        }
                    }
                    if (insn.startsWith("LABEL") || insn.startsWith("FRAME")) {
                        continue;
                    }
                    if (insn.startsWith("RETURN")) {
                        continue;
                    }
                    source.append("        // ").append(insn).append("\n");
                }
            }
            source.append("    }\n\n");
        }
        source.append("}\n");
        return source.toString();
    }
}
