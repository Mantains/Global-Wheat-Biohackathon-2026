package org.globalwheat.field;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Looper;
import java.util.HashMap;
import java.util.Map;

/** Sample only while the app is in the foreground. All calls and callbacks run on the main looper. */
final class FieldLocation implements LocationListener {
    static final String ENABLED="captureDeviceLocation";
    private final Context context;
    private final LocationManager manager;
    private final Map<String,Location> samples=new HashMap<>();
    private boolean listening;

    FieldLocation(Context context) {
        this.context=context.getApplicationContext();
        manager=this.context.getSystemService(LocationManager.class);
    }

    private boolean permitted(String permission) {
        return context.checkSelfPermission(permission)==PackageManager.PERMISSION_GRANTED;
    }

    void start() {
        if(listening || manager==null) return;
        boolean fine=permitted(Manifest.permission.ACCESS_FINE_LOCATION);
        if(!fine && !permitted(Manifest.permission.ACCESS_COARSE_LOCATION)) return;
        listening=true;
        if(fine) subscribe(LocationManager.GPS_PROVIDER);
        subscribe(LocationManager.NETWORK_PROVIDER);
    }

    private void subscribe(String provider) {
        try {
            if(!manager.isProviderEnabled(provider)) return;
            Location cached=manager.getLastKnownLocation(provider);
            if(cached!=null) onLocationChanged(cached);
            manager.requestLocationUpdates(provider,2000,0,this,Looper.getMainLooper());
        } catch(SecurityException | IllegalArgumentException ignored) {
            // Permission or provider availability can change while opening the camera.
        }
    }

    void stop() {
        if(listening) {
            listening=false;
            try { manager.removeUpdates(this); } catch(SecurityException ignored) {}
        }
        samples.clear();
    }

    @Override public void onLocationChanged(Location location) {
        if(!listening || location==null || location.getProvider()==null) return;
        Location previous=samples.get(location.getProvider());
        if(previous==null || previous.getTime()<=location.getTime())
            samples.put(location.getProvider(),new Location(location));
    }

    Location latest(long cameraTime) {
        boolean fine=permitted(Manifest.permission.ACCESS_FINE_LOCATION);
        if(!fine && !permitted(Manifest.permission.ACCESS_COARSE_LOCATION)) return null;
        Location best=null;
        for(Location sample:samples.values()) {
            if(!PhotoMetadataReader.recent(cameraTime,sample.getTime())
                    || (!fine && LocationManager.GPS_PROVIDER.equals(sample.getProvider()))) continue;
            float accuracy=sample.hasAccuracy()?sample.getAccuracy():Float.MAX_VALUE;
            float previous=best!=null && best.hasAccuracy()?best.getAccuracy():Float.MAX_VALUE;
            if(best==null || accuracy<previous || (accuracy==previous && sample.getTime()>best.getTime())) best=sample;
        }
        return best==null?null:new Location(best);
    }

    @Override public void onProviderDisabled(String provider) { samples.remove(provider); }
    @Override public void onProviderEnabled(String provider) {}
    @Override public void onStatusChanged(String provider,int status,Bundle extras) {}
}
