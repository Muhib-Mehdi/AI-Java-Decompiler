package com.aidecompiler.plugin;
import javax.script.*;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
public class PluginManager {
    private static final String PLUGINS_DIR = "plugins";
    private final List<PluginScript> loadedPlugins = new ArrayList<>();
    private final ScriptEngine groovyEngine;
    public PluginManager() {
        ScriptEngineManager manager = new ScriptEngineManager();
        this.groovyEngine = manager.getEngineByName("groovy");
        if (groovyEngine == null) {
            System.err.println("[Plugin] Groovy script engine not available. Plugins disabled.");
        } else {
            loadPlugins();
        }
    }
    private void loadPlugins() {
        File pluginsDir = new File(PLUGINS_DIR);
        if (!pluginsDir.exists()) {
            pluginsDir.mkdir();
            System.out.println("[Plugin] Created plugins directory. Add .groovy scripts there.");
            return;
        }
        File[] files = pluginsDir.listFiles((dir, name) -> name.endsWith(".groovy"));
        if (files == null || files.length == 0) {
            System.out.println("[Plugin] No plugins found in " + PLUGINS_DIR);
            return;
        }
        for (File file : files) {
            try {
                String script = Files.readString(file.toPath(), StandardCharsets.UTF_8);
                loadedPlugins.add(new PluginScript(file.getName(), script));
                System.out.println("[Plugin] Loaded: " + file.getName());
            } catch (IOException e) {
                System.err.println("[Plugin] Failed to load " + file.getName() + ": " + e.getMessage());
            }
        }
    }
    public void reload() {
        loadedPlugins.clear();
        loadPlugins();
    }
    public int getPluginCount() {
        return loadedPlugins.size();
    }
    public String transform(String code) {
        if (groovyEngine == null || loadedPlugins.isEmpty()) {
            return code;
        }
        String result = code;
        for (PluginScript plugin : loadedPlugins) {
            try {
                groovyEngine.eval(plugin.script);
                Invocable invocable = (Invocable) groovyEngine;
                Object transformed = invocable.invokeFunction("transform", result);
                if (transformed instanceof String) {
                    result = (String) transformed;
                    System.out.println("[Plugin] Applied: " + plugin.name);
                }
            } catch (ScriptException | NoSuchMethodException e) {
                System.err.println("[Plugin] Error in " + plugin.name + ": " + e.getMessage());
            }
        }
        return result;
    }
    private static class PluginScript {
        String name;
        String script;
        PluginScript(String name, String script) {
            this.name = name;
            this.script = script;
        }
    }
}
