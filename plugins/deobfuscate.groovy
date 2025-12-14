// Sample deobfuscation plugin
// This plugin replaces common obfuscated names with descriptive ones

def transform(String code) {
    def result = code
    
    // Replace single-letter variable names with descriptive ones
    result = result.replaceAll(/\bvar_a\b/, 'counter')
    result = result.replaceAll(/\bvar_b\b/, 'result')
    result = result.replaceAll(/\bvar_c\b/, 'temp')
    
    // Add a comment indicating the plugin ran
    if (!result.startsWith("// Plugin: deobfuscate")) {
        result = "// Plugin: deobfuscate.groovy applied\n" + result
    }
    
    return result
}
