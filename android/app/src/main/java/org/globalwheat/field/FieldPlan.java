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
    }

    static String number(String id,String metadata) {
        if(metadata.isEmpty())return id;
        try {
            JSONObject fields=new JSONObject(metadata);
            for(java.util.Iterator<String> names=fields.keys();names.hasNext();) {
                String name=names.next();
                if(name.equalsIgnoreCase("plot_number")) {
                    String value=fields.optString(name,"").trim();
                    if(!value.isEmpty())return value;
                }
            }
        } catch(org.json.JSONException ignored) { /* Historical records may have no field metadata. */ }
        return id;
    }

    private static final int MAX_CHARS = 4_000_000, MAX_ROWS = 100_000, MAX_COLUMNS = 512;

    private FieldPlan() {}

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
            int idColumn = -1, numberColumn = -1;
            for (int i = 0; i < raw.size(); i++) {
                String header = raw.get(i).trim();
                if (header.isEmpty()) throw new IllegalArgumentException("CSV header " + (i + 1) + " is blank");
                String key = header.toLowerCase(Locale.ROOT);
                if (!seen.add(key)) throw new IllegalArgumentException("duplicate CSV header: " + header);
                headers.add(header);
                if (key.equals("plot_id")) idColumn = i;
                if (key.equals("plot_number")) numberColumn = i;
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
                    if (i == keyColumn) continue;
                    try { metadata.put(headers.get(i), record.get(i)); }
                    catch(org.json.JSONException e) { throw new IOException("Invalid plot metadata",e); }
                }
                plots.add(new Plot(id, metadata.toString()));
            }
            if(plots.isEmpty())throw new IllegalArgumentException("Design contains no plots");
            return plots;
        }
    }

    private static String value(CSVRecord record, int column) {
        return column >= 0 && column < record.size() ? record.get(column).trim() : "";
    }
}
