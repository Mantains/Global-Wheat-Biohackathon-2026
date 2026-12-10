package org.globalwheat.field;

import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

/** Stored external IDs keep their spelling. Labels and filenames omit generated identifiers. */
final class TraceIds {
    private static final String UUID_TEXT = "[0-9a-fA-F]{8}(?:-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}";
    private static final Pattern UUID_SUFFIX = Pattern.compile("(?:^|-)" + UUID_TEXT + "$");
    private static final Pattern LEGACY_SUFFIX = Pattern.compile("-(?=[0-9a-f]*[a-f])[0-9a-f]{8}(?:-[0-9]+)?$");
    private static final Pattern PENDING_UUID = Pattern.compile("_pending_" + UUID_TEXT + "$");

    private TraceIds() {}

    static String suggest(String name) {
        return segment(name,"field");
    }

    static String code(String requested, String name) {
        if (requested == null || requested.trim().isEmpty()) return suggest(name);
        String id = requested.trim();
        if (id.length() > 128 || id.codePoints().anyMatch(Character::isISOControl))
            throw new IllegalArgumentException("Identifiers must use at most 128 printable characters");
        return id;
    }

    static String segment(String value, String fallback) {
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

    // Old automatic study codes included a random suffix. Keep the exact IDs in the trace and CSV.
    private static String readable(String code, String fallback, boolean study) {
        String value = UUID_SUFFIX.matcher(code).replaceFirst("");
        if (study) value = LEGACY_SUFFIX.matcher(value).replaceFirst("");
        return value.isEmpty() ? fallback : value;
    }

    static String displayLabel(String project, String session, String plot, long number) {
        String scope = readable(project,"experiment",true) + "-" + readable(session,"session",true);
        if (!plot.isEmpty()) scope += "-" + readable(plot,"plot",false);
        return number > 0 ? scope + "-#" + number : scope;
    }

    static String imageStem(String project, String session, String plot, long number) {
        return "WheatField_" + segment(readable(project,"experiment",true),"experiment")
                + "_" + segment(readable(session,"session",true),"session")
                + "_" + segment(readable(plot,"unassigned",false),"unassigned")
                + (number > 0 ? "_#" + number : "");
    }

    // Only the private staging file needs an intake token before the record receives its number.
    static String pendingStem(String project, String session, String plot, String token) {
        return imageStem(project,session,plot,0) + "_pending_" + segment(token,"pending");
    }

    static String unfiledAlbumName(String pendingName) {
        String stem = pendingName.replaceFirst("[.]jpg$","");
        if (!PENDING_UUID.matcher(stem).find()) return "WheatField_uncatalogued.jpg";
        return PENDING_UUID.matcher(stem).replaceFirst("_uncatalogued") + ".jpg";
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
