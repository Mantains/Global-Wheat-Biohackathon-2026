package org.globalwheat.field;

import java.io.*;
import java.util.*;
import org.apache.commons.csv.*;
import org.json.JSONObject;

/** Parses a bounded plot CSV. Row order is sample order. */
public final class FieldPlan {
    public record Plot(String id, String metadata) {
        public Plot {
            if (id == null || id.trim().isEmpty()) throw new IllegalArgumentException("plot id is blank");
            if (metadata == null || metadata.trim().isEmpty()) metadata = "{}";
        }
        int target() { return FieldPlan.target(metadata); }
    }

    static String number(String id,String metadata) {
        String number = fieldValue(metadata,"plot_number");
        return number.isEmpty() ? id : number;
    }

    /** The plot number is the printed field label. A replicate does not imply a block. */
    static String position(String plotId,String metadata,boolean chinese) {
        if (plotId == null || plotId.isEmpty()) return "";
        String plot = (chinese ? "小区 " : "Plot ") + number(plotId,metadata);
        String block = block(metadata);
        return block.isEmpty() ? plot : (chinese ? "区组 " : "Block ") + block + " · " + plot;
    }

    static String block(String metadata) { return fieldValue(metadata,"block","block_number","block_id"); }

    private static String fieldValue(String metadata,String... keys) {
        if (metadata == null || metadata.isEmpty()) return "";
        try { return fieldValue(new JSONObject(metadata),keys); }
        catch(org.json.JSONException ignored) { return ""; }
    }

    static String fieldValue(JSONObject fields,String... keys) {
        for (String key : keys) {
            for (Iterator<String> names=fields.keys(); names.hasNext();) {
                String name=names.next();
                if (name.equalsIgnoreCase(key) && !fields.isNull(name)) {
                    String value=fields.optString(name).trim();
                    if (!value.isEmpty()) return value;
                }
            }
        }
        return "";
    }

    static final String DEFAULT_TARGET = "3";
    static final int MAX_ROWS = 100_000;
    private static final int MAX_CHARS = 4_000_000, MAX_COLUMNS = 512;

    private FieldPlan() {}

    // Saved designs from before per-plot targets used one photo per plot.
    static int target(String metadata) {
        return metadata.isEmpty() ? 1 : Math.max(1,object(metadata).optInt("target_images",1));
    }

    private static JSONObject object(String metadata) {
        try { return new JSONObject(metadata); }
        catch (org.json.JSONException e) { throw new IllegalArgumentException("Invalid plot metadata",e); }
    }

    static int positive(String value) {
        try {
            int parsed = Integer.parseInt(value.trim());
            if (parsed > 0) return parsed;
        } catch (NumberFormatException ignored) { }
        throw new IllegalArgumentException("Enter a positive whole number");
    }

    static Plot settings(Plot plot, String target, String latitude, String longitude) {
        JSONObject fields = object(plot.metadata());
        int images = positive(target);
        FieldSite location;
        try { location=FieldSite.parse(latitude,longitude); }
        catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Enter both WGS84 coordinates (latitude −90 to 90, longitude −180 to 180), or leave both blank",e);
        }
        // Earlier imports could store these optional columns with the user's capitalization.
        for (Iterator<String> keys=fields.keys(); keys.hasNext();) {
            String key=keys.next();
            if (key.equalsIgnoreCase("latitude") || key.equalsIgnoreCase("longitude") || key.equalsIgnoreCase("target_images"))
                keys.remove();
        }
        try {
            fields.put("target_images",images);
            if (location!=null) {
                fields.put("latitude",location.latitude());
                fields.put("longitude",location.longitude());
            }
        } catch (org.json.JSONException e) { throw new IllegalArgumentException("Invalid plot settings",e); }
        return new Plot(plot.id(),fields.toString());
    }

    static List<Plot> sequential(String prefix, String start, String count, String target) {
        start = start.trim();
        prefix = prefix.trim();
        int size = positive(count);
        if (size > MAX_ROWS) throw new IllegalArgumentException("Too many plots");
        if (!start.matches("[0-9]{1,18}")) throw new IllegalArgumentException("Enter a starting plot number (up to 18 digits)");
        long first = Long.parseLong(start);
        int width = Math.max(start.length(),Long.toString(first+size-1).length());
        if (((long)prefix.length()+width)*size > MAX_CHARS)
            throw new IllegalArgumentException("The generated plot IDs exceed the field design size limit");
        String metadata = settings(new Plot("template","{}"),target,"","").metadata();
        List<Plot> result = new ArrayList<>(size);
        for (int i=0; i<size; i++) {
            String number = Long.toString(first+i);
            int padding = Math.max(0,start.length()-number.length());
            // Any characters needed to pad the next number are leading zeroes of the original.
            result.add(new Plot(prefix+start.substring(0,padding)+number,metadata));
        }
        return result;
    }

    public static List<Plot> parse(Reader reader) throws IOException {
        if (reader == null) throw new IllegalArgumentException("reader is null");
        StringBuilder text = new StringBuilder();
        char[] buffer = new char[8192];
        for (int n; (n = reader.read(buffer)) != -1; ) {
            if (text.length() + n > MAX_CHARS) {
                throw new IllegalArgumentException("CSV exceeds " + MAX_CHARS + " characters");
            }
            text.append(buffer, 0, n);
        }
        if (text.length() > 0 && text.charAt(0) == '\uFEFF') text.deleteCharAt(0);

        CSVFormat format = CSVFormat.DEFAULT.builder()
                .setHeader().setSkipHeaderRecord(true)
                .setIgnoreEmptyLines(true).setTrim(true).get();
        try (CSVParser parser = CSVParser.parse(new StringReader(text.toString()), format)) {
            List<String> raw = parser.getHeaderNames();
            if (raw.isEmpty()) throw new IllegalArgumentException("CSV header is required");
            if (raw.size() > MAX_COLUMNS) throw new IllegalArgumentException("CSV has too many columns");
            List<String> headers = new ArrayList<>();
            Set<String> seen = new HashSet<>();
            int idColumn = -1, numberColumn = -1, targetColumn = -1, latitudeColumn = -1, longitudeColumn = -1;
            for (int i = 0; i < raw.size(); i++) {
                String header = raw.get(i).trim();
                if (header.isEmpty()) throw new IllegalArgumentException("CSV header " + (i + 1) + " is blank");
                String key = header.toLowerCase(Locale.ROOT);
                if (!seen.add(key)) throw new IllegalArgumentException("duplicate CSV header: " + header);
                headers.add(header);
                if (key.equals("plot_id")) idColumn = i;
                if (key.equals("plot_number")) numberColumn = i;
                if (key.equals("target_images")) targetColumn = i;
                if (key.equals("latitude")) latitudeColumn = i;
                if (key.equals("longitude")) longitudeColumn = i;
            }
            if (idColumn < 0 && numberColumn < 0) {
                throw new IllegalArgumentException("CSV needs plot_id or plot_number");
            }

            List<Plot> plots = new ArrayList<>();
            Set<String> ids = new HashSet<>();
            for (CSVRecord record : parser) {
                if (plots.size() >= MAX_ROWS) throw new IllegalArgumentException("CSV has too many plots");
                if(record.size()!=headers.size())throw new IllegalArgumentException("Wrong number of fields at row "+record.getRecordNumber());
                int keyColumn = idColumn >= 0 ? idColumn : numberColumn;
                String id = value(record, keyColumn);
                if (id.isEmpty()) {
                    throw new IllegalArgumentException("plot row " + record.getRecordNumber()
                            + " has no plot_id or plot_number");
                }
                if (!ids.add(id)) throw new IllegalArgumentException("duplicate plot id: " + id);
                JSONObject metadata = new JSONObject();
                for (int i = 0; i < headers.size(); i++) {
                    if (i == keyColumn || i == targetColumn || i == latitudeColumn || i == longitudeColumn) continue;
                    try { metadata.put(headers.get(i), record.get(i)); }
                    catch(org.json.JSONException e) { throw new IOException("Invalid plot metadata",e); }
                }
                String target = value(record,targetColumn);
                try {
                    plots.add(settings(new Plot(id,metadata.toString()),target.isEmpty() ? DEFAULT_TARGET : target,
                            value(record,latitudeColumn),value(record,longitudeColumn)));
                } catch (IllegalArgumentException e) {
                    throw new IllegalArgumentException("Plot " + id + ": " + e.getMessage(),e);
                }
            }
            if(plots.isEmpty())throw new IllegalArgumentException("Design contains no plots");
            return plots;
        }
    }

    private static String value(CSVRecord record, int column) {
        return column >= 0 && column < record.size() ? record.get(column).trim() : "";
    }
}
