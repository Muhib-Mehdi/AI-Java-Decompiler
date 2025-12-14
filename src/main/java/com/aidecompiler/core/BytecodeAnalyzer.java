package com.aidecompiler.core;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.AnalyzerException;
import org.objectweb.asm.tree.analysis.BasicInterpreter;
import org.objectweb.asm.tree.analysis.Frame;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
public class BytecodeAnalyzer {
    public Map<String, List<String>> analyzeMethods(ClassNode classNode) {
        Map<String, List<String>> methodInstructions = new HashMap<>();
        for (MethodNode method : classNode.methods) {
            List<String> instructions = new ArrayList<>();
            for (AbstractInsnNode insn : method.instructions) {
                String opcodeName = (insn.getOpcode() >= 0) ? org.objectweb.asm.util.Printer.OPCODES[insn.getOpcode()] : "";
                String details = "";
                if (insn instanceof org.objectweb.asm.tree.LdcInsnNode) {
                    details = " " + ((org.objectweb.asm.tree.LdcInsnNode) insn).cst;
                } else if (insn instanceof org.objectweb.asm.tree.MethodInsnNode) {
                    org.objectweb.asm.tree.MethodInsnNode mNode = (org.objectweb.asm.tree.MethodInsnNode) insn;
                    details = " " + mNode.owner + "." + mNode.name + " " + mNode.desc;
                } else if (insn instanceof org.objectweb.asm.tree.FieldInsnNode) {
                    org.objectweb.asm.tree.FieldInsnNode fNode = (org.objectweb.asm.tree.FieldInsnNode) insn;
                    details = " " + fNode.owner + "." + fNode.name + " " + fNode.desc;
                } else if (insn instanceof org.objectweb.asm.tree.VarInsnNode) {
                    details = " var" + ((org.objectweb.asm.tree.VarInsnNode) insn).var;
                } else if (insn instanceof org.objectweb.asm.tree.TypeInsnNode) {
                    details = " " + ((org.objectweb.asm.tree.TypeInsnNode) insn).desc;
                } else if (insn.getOpcode() < 0) {
                    opcodeName = "LABEL/FRAME";
                }
                instructions.add(opcodeName + details);
            }
            methodInstructions.put(method.name, instructions);
        }
        return methodInstructions;
    }
}
