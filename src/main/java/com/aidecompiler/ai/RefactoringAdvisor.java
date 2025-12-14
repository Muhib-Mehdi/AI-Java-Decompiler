package com.aidecompiler.ai;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
public class RefactoringAdvisor {
    public List<String> analyze(String javaCode) {
        List<String> suggestions = new ArrayList<>();
        if (javaCode.contains("for (int i = 0;") && javaCode.contains(".length")) {
            suggestions.add("Consider using enhanced for-each loops for array iteration.");
        }
        if (javaCode.contains("StringBuilder") && javaCode.contains("append")) {
            suggestions.add("Consider using String.join() or text blocks for string concatenation.");
        }
        if (javaCode.contains("new Runnable()") || javaCode.contains("new Callable()")) {
            suggestions.add("Anonymous classes can be replaced with lambda expressions.");
        }
        Pattern nullCheckPattern = Pattern.compile("if\\s*\\([^)]+\\s*!=\\s*null\\)");
        if (nullCheckPattern.matcher(javaCode).find()) {
            suggestions.add("Consider using Optional<T> for null-safe operations.");
        }
        if (javaCode.contains("switch (") && javaCode.contains("case ") && javaCode.contains("break;")) {
            suggestions.add("Java 14+ switch expressions provide a more concise syntax.");
        }
        Pattern getterPattern = Pattern.compile("public\\s+\\w+\\s+get\\w+\\(\\)");
        Matcher getterMatcher = getterPattern.matcher(javaCode);
        int getterCount = 0;
        while (getterMatcher.find()) getterCount++;
        if (getterCount >= 3 && javaCode.contains("private final")) {
            suggestions.add("This looks like a data class. Consider using Java 16+ records.");
        }
        if (javaCode.contains("for (") && javaCode.contains(".add(")) {
            suggestions.add("Loops that collect results can often be replaced with Stream.map().collect().");
        }
        return suggestions;
    }
    public String appendSuggestions(String javaCode) {
        List<String> suggestions = analyze(javaCode);
        if (suggestions.isEmpty()) {
            return javaCode;
        }
        StringBuilder sb = new StringBuilder(javaCode);
        sb.append("\n\n\n");
        for (String suggestion : suggestions) {
            sb.append("// → ").append(suggestion).append("\n");
        }
        sb.append("\n");
        return sb.toString();
    }
}
