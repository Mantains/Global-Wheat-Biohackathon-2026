package org.globalwheat.field;

import android.content.*;
import androidx.work.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.concurrent.TimeUnit;

public final class Upload extends Worker {
    public Upload(Context context, WorkerParameters params) { super(context,params); }

    static void schedule(Context c) {
        if (!Vault.prefs(c).contains("secret") || Vault.prefs(c).getBoolean("paused",false)) return;
        OneTimeWorkRequest request = new OneTimeWorkRequest.Builder(Upload.class)
            .setConstraints(new Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL,30,TimeUnit.SECONDS).build();
        // Appending closes the race between the last empty read and a new photo arriving.
        WorkManager.getInstance(c).enqueueUniqueWork("wheat-queue",ExistingWorkPolicy.APPEND_OR_REPLACE,request);
    }

    @Override public Result doWork() {
        Context c = getApplicationContext();
        Store db = Store.get(c);
        SharedPreferences prefs = Vault.prefs(c);
        while (!isStopped() && !prefs.getBoolean("paused",false)) {
            String token;
            try { token = Vault.read(c); }
            catch(Exception e) { token = ""; }
            if (token.isEmpty()) {
                prefs.edit().remove("secret").apply();
                break;
            }
            Store.Photo p = db.claim();
            if (p == null) break;
            try {
                String raw = Gateway.predict(Gateway.endpoint(p.options()), token, p.file());
                Prediction prediction = new Prediction(raw,p.w(),p.h());
                File temp = new File(p.result().getPath()+".tmp");
                Files.write(temp.toPath(),raw.getBytes(StandardCharsets.UTF_8));
                Files.move(temp.toPath(),p.result().toPath(),StandardCopyOption.REPLACE_EXISTING);
                db.state(p.id(),"done","",prediction.heads.size());
            } catch (IOException e) {
                Gateway.Failure http = e instanceof Gateway.Failure ? (Gateway.Failure)e : null;
                if (http != null && (http.code == 401 || http.code == 403)) {
                    db.state(p.id(),"waiting","Update the team key",0);
                    prefs.edit().putBoolean("paused",true).apply();
                    break;
                }
                String msg = http == null ? "Network or file error" : "Gateway returned " + http.getMessage();
                if ((http == null || http.transientError()) && getRunAttemptCount() < 3) {
                    db.state(p.id(),"waiting",msg+". Will retry automatically",0);
                    return Result.retry();
                }
                db.state(p.id(),"failed",msg,0);
            } catch(Exception e) {
                db.state(p.id(),"failed","Cannot parse the result. Check the image and model.",0);
            }
        }
        return Result.success();
    }
}
