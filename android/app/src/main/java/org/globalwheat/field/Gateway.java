package org.globalwheat.field;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.UUID;

final class Gateway {
    static final String SPROUT = "sprout2-instance", SAM = "sam3.1-meta", WEVIS = "wevisone-vl-4b";
    static URL endpoint(String model) throws MalformedURLException {
        return endpoint(Parameters.defaults(model));
    }
    static URL endpoint(Parameters options) throws MalformedURLException {
        String query = options.query();
        return new URL("https://api.global-wheat.com/models/" + options.model +
                "/predict/upload" + (query.isEmpty() ? "" : "?" + query));
    }

    static final class Failure extends IOException {
        final int code;
        Failure(int code) {
            super("HTTP " + code);
            this.code = code;
        }
        boolean transientError() { return code == 408 || code == 429 || code >= 500; }
    }

    interface BodyWriter { void write(OutputStream out) throws IOException; }
    record Jpeg(long size, BodyWriter body) {
        static Jpeg file(File image) { return new Jpeg(image.length(),out -> Files.copy(image.toPath(),out)); }
        static Jpeg memory(ByteArrayOutputStream image) { return new Jpeg(image.size(),image::writeTo); }
    }

    static String predict(URL url, String token, File jpeg) throws IOException {
        return predict(url,token,Jpeg.file(jpeg));
    }

    static String predict(URL url, String token, Jpeg jpeg) throws IOException {
        String boundary = UUID.randomUUID().toString();
        byte[] prefix = ("--" + boundary + "\r\nContent-Disposition: form-data; name=\"file\"; " +
                "filename=\"photo.jpg\"\r\nContent-Type: image/jpeg\r\n\r\n").getBytes(StandardCharsets.US_ASCII);
        byte[] suffix = ("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.US_ASCII);
        HttpURLConnection conn = (HttpURLConnection)url.openConnection();
        try {
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(20000);
            conn.setReadTimeout(120000);
            conn.setRequestMethod("POST");
            conn.setRequestProperty("X-API-Key",token);
            conn.setRequestProperty("Content-Type","multipart/form-data; boundary=" + boundary);
            conn.setDoOutput(true);
            conn.setFixedLengthStreamingMode(prefix.length + jpeg.size() + suffix.length);
            try (OutputStream out = new BufferedOutputStream(conn.getOutputStream())) {
                out.write(prefix);
                jpeg.body().write(out);
                out.write(suffix);
            }
            int code = conn.getResponseCode();
            if (code != 200) throw new Failure(code);
            try (InputStream in = conn.getInputStream(); ByteArrayOutputStream data = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[16384];
                for(int n; (n=in.read(buffer)) != -1;) {
                    if (data.size()+n > 16*1024*1024) throw new IOException("Response too large");
                    data.write(buffer,0,n);
                }
                return data.toString("UTF-8");
            }
        } finally { conn.disconnect(); }
    }
}
