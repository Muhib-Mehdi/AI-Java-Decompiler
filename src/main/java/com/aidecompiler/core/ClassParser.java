package com.aidecompiler.core;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
public class ClassParser {
    public ClassNode parse(Path classFilePath) throws IOException {
        byte[] bytes = Files.readAllBytes(classFilePath);
        return parse(bytes);
    }
    public ClassNode parse(byte[] classBytes) {
        try {
            int majorVersion = ((classBytes[6] & 0xFF) << 8) | (classBytes[7] & 0xFF);
            if (majorVersion > 65) {
                System.out.println("// Warning: Detected class version " + majorVersion + ". Downgrading to 65 (Java 21) for ASM compatibility.");
                classBytes[6] = 0;
                classBytes[7] = 65;
            }
            ClassReader reader = new ClassReader(classBytes);
            ClassNode classNode = new ClassNode();
            reader.accept(classNode, ClassReader.EXPAND_FRAMES);
            return classNode;
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Unsupported class file version. Please ensure the file is a valid Java class file supported by ASM 9.7. Error: " + e.getMessage(), e);
        }
    }
}
