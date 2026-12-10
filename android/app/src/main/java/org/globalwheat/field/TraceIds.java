package org.globalwheat.field;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/** External identifiers retain their spelling. Only file names use bounded, filesystem-safe segments. */
final class TraceIds {
    private TraceIds() {}

    static String suggest(String name) {
        return segment(name,"field") + "-" + UUID.randomUUID().toString().substring(0,8);
    }

    static String code(String requested, String name) {
        if (requested == null || requested.trim().isEmpty()) return suggest(name);
        String id = requested.trim();
        if (id.length() > 128 || id.codePoints().anyMatch(Character::isISOControl))
            throw new IllegalArgumentException("Identifiers must use at most 128 printable characters");
        return id;
    }

    private static String segment(String value, String fallback) {
        if (value == null) return fallback;
        String cleaned = value.trim().replaceAll("[^\\p{L}\\p{M}\\p{N}_-]+","-").replaceAll("^-+|-+$","");
        if (cleaned.isEmpty()) return fallback;
        // Bound by UTF-8 bytes, not UTF-16 characters, including on multilingual filesystems.
        int bytes = 0, end = 0;
        while (end < cleaned.length()) {
            int cp = cleaned.codePointAt(end);
            int next = end + Character.charCount(cp);
            bytes += cleaned.substring(end,next).getBytes(StandardCharsets.UTF_8).length;
            if (bytes > 44) break;
            end = next;
        }
        return cleaned.substring(0,end);
    }

    static String displayLabel(String project, String session, String plot, long number, String imageId) {
        String scope = project + "-" + session + (plot.isEmpty() ? "" : "-" + plot);
        return scope + "-" + (number > 0 ? "#" + number : imageId);
    }

    static String imageStem(String project, String session, String plot, String imageId) {
        return imageStem(project,session,plot,imageId,0);
    }

    static String imageStem(String project, String session, String plot, String imageId, long number) {
        return "WheatField_" + segment(project,"project") + "_" + segment(session,"session") + "_"
                + segment(plot,"unassigned") + (number > 0 ? "_#" + number : "") + "_" + segment(imageId,"image");
    }

    static String plotUid(String project, String session, String plot) {
        if (plot.isEmpty()) return "";
        return scopeKey(project,session,plot);
    }

    static String scopeKey(String project, String session, String plot) {
        // Percent-escape the separator to retain distinct tuples with user-supplied slashes.
        return escape(project) + "/" + escape(session) + "/" + escape(plot);
    }

    private static String escape(String text) {
        return text.replace("%","%25").replace("/","%2F");
    }
}
