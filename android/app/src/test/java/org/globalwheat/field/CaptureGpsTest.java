package org.globalwheat.field;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class CaptureGpsTest {
    @Test public void measuredLocationIsShownOnlyForAPermittedCameraCapture() {
        CaptureMetadata sample=new CaptureMetadata(1000,"camera-return",-33.25,151.125,7.5,"foreground-gps",1000L);
        assertEquals("Capture GPS · -33.250000°, 151.125000° ± 7.5 m",PreflightActivity.gpsLabel(true,true,true,sample,false));
        assertEquals("Capture GPS · Missing (gallery import)",PreflightActivity.gpsLabel(false,true,true,sample,false));
        assertEquals("Capture GPS · Missing (no permission)",PreflightActivity.gpsLabel(true,false,true,sample,false));
        assertEquals("拍摄 GPS · 缺失（未取得定位）",PreflightActivity.gpsLabel(true,true,true,CaptureMetadata.unknown(),true));
        assertEquals("拍摄 GPS · 缺失（拍摄定位已关闭）",PreflightActivity.gpsLabel(true,true,false,CaptureMetadata.unknown(),true));
    }
}
