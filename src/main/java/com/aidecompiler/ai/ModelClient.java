package com.aidecompiler.ai;
import org.objectweb.asm.tree.ClassNode;
public interface ModelClient {
    String decompile(ClassNode classNode);
}
