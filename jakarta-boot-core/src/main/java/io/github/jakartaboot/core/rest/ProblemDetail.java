package io.github.jakartaboot.core.rest;

import java.time.Instant;
import java.util.List;

/**
 * Representação imutável de erro HTTP segundo a RFC 9457 (Problem Details for HTTP APIs - RF12).
 */
public record ProblemDetail(
        String type,
        String title,
        int status,
        String detail,
        String instance,
        Instant timestamp,
        List<FieldViolation> errors
) {

    public static final String MEDIA_TYPE = "application/problem+json";

    public record FieldViolation(String field, String message) {
    }

    public String toJson() {
        StringBuilder sb = new StringBuilder("{");
        appendStringField(sb, "type", type != null ? type : "about:blank", true);
        appendStringField(sb, "title", title, false);
        sb.append(",\"status\":").append(status);
        if (detail != null && !detail.isBlank()) {
            appendStringField(sb, "detail", detail, false);
        }
        if (instance != null && !instance.isBlank()) {
            appendStringField(sb, "instance", instance, false);
        }
        if (timestamp != null) {
            appendStringField(sb, "timestamp", timestamp.toString(), false);
        }
        if (errors != null && !errors.isEmpty()) {
            sb.append(",\"errors\":[");
            for (int i = 0; i < errors.size(); i++) {
                if (i > 0) {
                    sb.append(',');
                }
                FieldViolation v = errors.get(i);
                sb.append("{\"field\":\"").append(escapeJson(v.field()))
                  .append("\",\"message\":\"").append(escapeJson(v.message())).append("\"}");
            }
            sb.append(']');
        }
        sb.append('}');
        return sb.toString();
    }

    private static void appendStringField(StringBuilder sb, String key, String value, boolean first) {
        if (!first) {
            sb.append(',');
        }
        sb.append('"').append(escapeJson(key)).append("\":\"").append(escapeJson(value)).append('"');
    }

    static String escapeJson(String raw) {
        if (raw == null) {
            return "";
        }
        StringBuilder out = new StringBuilder(raw.length());
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            switch (c) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\b' -> out.append("\\b");
                case '\f' -> out.append("\\f");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                default -> {
                    if (c < 0x20) {
                        out.append(String.format("\\u%04x", (int) c));
                    } else {
                        out.append(c);
                    }
                }
            }
        }
        return out.toString();
    }
}
