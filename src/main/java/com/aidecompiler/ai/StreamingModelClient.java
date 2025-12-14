package com.aidecompiler.ai;
import org.objectweb.asm.tree.ClassNode;
import java.util.function.Consumer;
public interface StreamingModelClient extends ModelClient {
    void decompileStreaming(
        ClassNode classNode, 
        Consumer<String> onChunk,
        Runnable onComplete,
        Consumer<String> onError
    );
    default boolean supportsStreaming() {
        return true;
    }
}
