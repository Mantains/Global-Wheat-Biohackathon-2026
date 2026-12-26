package org.globalwheat.field;

import android.content.res.AssetManager;
import android.database.sqlite.SQLiteDatabase;
import android.net.Uri;
import android.util.JsonWriter;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.BufferedWriter;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.List;

/** Serve only this viewer's packaged assets and its read-only session snapshot, on a private HTTPS origin. */
final class FieldMapAssets extends WebViewClient {
    static final String ORIGIN="https://appassets.androidplatform.net";
    private final AssetManager assets;
    private final Store store;
    private final long session;

    FieldMapAssets(AssetManager assets,Store store,long session) {
        this.assets=assets;
        this.store=store;
        this.session=session;
    }

    @Override public boolean shouldOverrideUrlLoading(WebView view,WebResourceRequest request) { return true; }

    @Override public WebResourceResponse shouldInterceptRequest(WebView view,WebResourceRequest request) {
        Uri uri=request.getUrl();
        if("GET".equals(request.getMethod()) && "https".equals(uri.getScheme())
                && "appassets.androidplatform.net".equals(uri.getAuthority())) {
            String path=uri.getPath();
            try {
                if("/design.json".equals(path))return new WebResourceResponse("application/json","UTF-8",snapshot());
                String mime=switch(path==null?"":path) {
                    case "/index.html" -> "text/html";
                    case "/map.css","/leaflet.css" -> "text/css";
                    case "/map.js","/layout.js","/leaflet.js","/rbush.js" -> "application/javascript";
                    default -> null;
                };
                if(mime!=null)return new WebResourceResponse(mime,"UTF-8",assets.open("field-map"+path));
            } catch(Exception error) { return error(500,"Read error"); }
        }
        return error(404,"Not found");
    }

    private static WebResourceResponse error(int code,String reason) {
        return new WebResourceResponse("text/plain","UTF-8",code,reason,null,new ByteArrayInputStream(new byte[0]));
    }

    private ByteArrayInputStream snapshot() throws Exception {
        // Session IDs start at 1. A sample stays in memory and never touches a real route.
        if(session==0) {
            List<FieldRoute.Stop> sample=new java.util.ArrayList<>();
            try(InputStreamReader reader=new InputStreamReader(assets.open("field-design.csv"),StandardCharsets.UTF_8)) {
                for(FieldPlan.Plot plot:FieldPlan.parse(reader))sample.add(new FieldRoute.Stop(plot,0));
            }
            return encode(sample,"");
        }
        SQLiteDatabase db=store.getReadableDatabase();
        List<FieldRoute.Stop> stops;
        String current;
        db.beginTransactionNonExclusive();
        try {
            current=FieldRoute.current(db,session).plot();
            stops=FieldRoute.stops(db,session);
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
        return encode(stops,current);
    }

    private static ByteArrayInputStream encode(List<FieldRoute.Stop> stops,String current) throws Exception {
        FieldDesignLayout layout=FieldDesignLayout.build(stops);
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        try(JsonWriter out=new JsonWriter(new BufferedWriter(new OutputStreamWriter(bytes,StandardCharsets.UTF_8)))) {
            out.beginObject().name("total").value(layout.total()).name("complete").value(layout.complete())
                    .name("current").value(current).name("blocks").beginArray();
            for(FieldDesignLayout.Block block:layout.blocks()) {
                out.beginObject().name("name").value(block.name()).name("positioned").value(block.positioned())
                        .name("complete").value(block.complete()).name("plots").beginArray();
                for(FieldDesignLayout.Tile tile:block.tiles()) {
                    out.beginObject().name("id").value(tile.id()).name("number").value(tile.number())
                            .name("saved").value(tile.saved()).name("target").value(tile.target());
                    if(!tile.accession().isEmpty())out.name("accession").value(tile.accession());
                    if(block.positioned())out.name("row").value(tile.position().row()).name("col").value(tile.position().column());
                    out.endObject();
                }
                out.endArray().endObject();
            }
            out.endArray().endObject();
        }
        return new ByteArrayInputStream(bytes.toByteArray());
    }
}
