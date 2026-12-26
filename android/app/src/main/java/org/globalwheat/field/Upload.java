package org.globalwheat.field;

import android.content.*;
import androidx.work.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.concurrent.TimeUnit;

public final class Upload extends Worker {
    static final String CAPTURE_ONLY = "captureOnly";

    public Upload(Context context, WorkerParameters params) { super(context,params); }

    // This must default to true even if WorkManager starts before the first launch after an upgrade.
    static boolean captureOnly(SharedPreferences prefs) {
        return prefs.getBoolean(CAPTURE_ONLY,true);
    }

    static boolean automatic(SharedPreferences prefs) {
        return prefs.getBoolean("autoUpload",true);
    }
    static boolean allowed(SharedPreferences prefs,boolean manual) {
        return !captureOnly(prefs) && prefs.contains("secret") && !prefs.getBoolean("paused",false)
                && (manual || automatic(prefs));
    }
    static void schedule(Context c) {
        if(allowed(Vault.prefs(c),false))enqueue(c,Data.EMPTY);
    }
    static void once(Context c,long project,long[] ids) {
        if(!allowed(Vault.prefs(c),true))return;
        // WorkManager caps input size. Chunk by ID rather than authorizing future photos.
        for(int i=0;i<ids.length;i+=400) {
            long[] part=java.util.Arrays.copyOfRange(ids,i,Math.min(ids.length,i+400));
            enqueue(c,new Data.Builder().putLong("project",project).putLongArray("ids",part).build());
        }
    }
    private static void enqueue(Context c,Data input) {
        OneTimeWorkRequest request = new OneTimeWorkRequest.Builder(Upload.class)
            .setInputData(input)
            .setConstraints(new Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL,30,TimeUnit.SECONDS).build();
        // Appending closes the race between the last empty read and a new photo arriving.
        WorkManager.getInstance(c).enqueueUniqueWork("wheat-queue",ExistingWorkPolicy.APPEND_OR_REPLACE,request);
    }

    @Override public Result doWork() {
        Context c = getApplicationContext();
        Store db = Store.get(c);
        SharedPreferences prefs = Vault.prefs(c);
        long[] ids=getInputData().getLongArray("ids");
        long project=getInputData().getLong("project",0);
        boolean manual=ids!=null;
        while (!isStopped() && allowed(prefs,manual)) {
            String token;
            try { token = Vault.read(c); }
            catch(Exception e) { token = ""; }
            if (token.isEmpty()) {
                prefs.edit().remove("secret").apply();
                break;
            }
            Store.Photo p = db.claim(project,ids);
            if (p == null) break;
            String task="";
            try {
                if(p.options().perSpike) {
                    String credential = token;
                    task = "Spikelet analysis";
                    int spikes = SpikeRun.run(p, (prompt,jpeg) ->
                                    Gateway.predict(Gateway.endpoint(Parameters.defaults(Gateway.SPROUT).target(prompt)),credential,jpeg),
                            () -> !isStopped() && allowed(prefs,manual), status -> db.state(p.id(),"active",status,0));
                    db.state(p.id(),"done","",spikes);
                    continue;
                }
                if (p.options().gwhs()) {
                    String credential = token;
                    task = "GWHS full profile";
                    Parameters settings = p.options();
                    for (String id : new String[]{GwhsProfile.STRUCTURE, GwhsProfile.SYMPTOM}) {
                        File file = id.equals(GwhsProfile.STRUCTURE) ? p.result() : GwhsProfile.symptomFile(p.result());
                        if (file.isFile()) continue;
                        if (isStopped() || !allowed(prefs,manual)) {
                            db.state(p.id(),"waiting","GWHS profile paused",0);
                            return Result.success();
                        }
                        task = Parameters.title(id);
                        db.state(p.id(),"active",task,0);
                        Profile.completePass(id,file,p.w(),p.h(),
                                () -> Gateway.predict(Gateway.endpoint(settings.gwhsPass(id)),credential,p.file()));
                    }
                    task = "Matching spikelet masks";
                    org.json.JSONObject summary = GwhsProfile.analyze(p.result(),p.w(),p.h());
                    summary.put("parameters", new org.json.JSONObject(settings.json()));
                    Profile.write(Profile.summary(p.result()),summary.toString());
                    db.state(p.id(),"done","",summary.getJSONArray("spikelets").length());
                    continue;
                }
                if(p.full()) {
                    int number=0;
                    for(Profile.Pass pass:Profile.Pass.values()) {
                        number++;
                        File file=pass.file(p.result());
                        if(file.isFile())continue;
                        if(isStopped() || !allowed(prefs,manual)) {
                            db.state(p.id(),"waiting","Profile saved through step "+(number-1),0);
                            return Result.success();
                        }
                        task=pass.title+"  "+number+"/8";
                        db.state(p.id(),"active",task,0);
                        String credential=token;
                        Profile.completePass(pass,p.result(),p.w(),p.h(),
                                step->Gateway.predict(step.url(),credential,p.file()));
                    }
                    task="Local analysis";
                    org.json.JSONObject summary=Profile.analyze(p.result(),p.w(),p.h());
                    Profile.write(Profile.summary(p.result()),summary.toString());
                    db.state(p.id(),"done","",summary.getJSONArray("spikelets").length());
                    continue;
                }
                if(isStopped() || !allowed(prefs,manual)) {
                    db.state(p.id(),"waiting","",0);
                    return Result.success();
                }
                String raw = Gateway.predict(Gateway.endpoint(p.options()), token, p.file());
                Prediction prediction = new Prediction(raw,p.w(),p.h());
                if (!p.model().equals(prediction.model)) throw new org.json.JSONException("Unexpected model");
                if (!p.options().spec().instances()) ResultSummary.describe(p.model(), new org.json.JSONObject(raw), false);
                File temp = new File(p.result().getPath()+".tmp");
                Files.write(temp.toPath(),raw.getBytes(StandardCharsets.UTF_8));
                Files.move(temp.toPath(),p.result().toPath(),StandardCopyOption.REPLACE_EXISTING);
                db.state(p.id(),"done","",prediction.heads.size());
            } catch (SpikeRun.Paused e) {
                db.state(p.id(),"waiting","Spike analysis paused",0);
                return Result.success();
            } catch (IOException e) {
                Gateway.Failure http = e instanceof Gateway.Failure ? (Gateway.Failure)e : null;
                if (http != null && (http.code == 401 || http.code == 403)) {
                    db.state(p.id(),"waiting","Update the team key",0);
                    prefs.edit().putBoolean("paused",true).apply();
                    break;
                }
                String msg = http == null ? "Network or file error" : "Gateway returned " + http.getMessage();
                if(!task.isEmpty())msg=task+" · "+msg;
                if ((http == null || http.transientError()) && getRunAttemptCount() < 3) {
                    db.state(p.id(),"waiting",msg+". Will retry automatically",0);
                    return Result.retry();
                }
                db.state(p.id(),"failed",msg,0);
            } catch(Exception e) {
                db.state(p.id(),"failed",task+" · Could not read the result. Check the image and model.",0);
            }
        }
        return Result.success();
    }
}
