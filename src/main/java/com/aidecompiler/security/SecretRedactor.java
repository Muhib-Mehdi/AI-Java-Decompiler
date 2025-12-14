package com.aidecompiler.security;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
public class SecretRedactor {
    private static final Pattern[] SECRET_PATTERNS = {
        Pattern.compile("(?i)(api[_-]?key|apikey|secret[_-]?key|auth[_-]?token)\\s*[=:]\\s*[\"']?([A-Za-z0-9_\\-]{20,})[\"']?"),
        Pattern.compile("AKIA[0-9A-Z]{16}"),
        Pattern.compile("(?i)(password|passwd|pwd|secret|token)\\s*[=:]\\s*[\"']?([^\"'\\s]{8,})[\"']?"),
        Pattern.compile("Bearer\\s+[A-Za-z0-9\\-_\\.]{20,}"),
        Pattern.compile("(?i)(jdbc:|mongodb://|mysql://|postgresql://)[^\\s\"']+"),
    };
    private boolean enabled = false;
    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }
    public boolean isEnabled() {
        return enabled;
    }
    public String redact(String text) {
        if (!enabled || text == null) {
            return text;
        }
        String result = text;
        int redactedCount = 0;
        for (Pattern pattern : SECRET_PATTERNS) {
            Matcher matcher = pattern.matcher(result);
            StringBuffer sb = new StringBuffer();
            while (matcher.find()) {
                redactedCount++;
                matcher.appendReplacement(sb, "[REDACTED]");
            }
            matcher.appendTail(sb);
            result = sb.toString();
        }
        if (redactedCount > 0) {
            System.out.println("[SecretRedactor] Redacted " + redactedCount + " potential secrets");
        }
        return result;
    }
}
