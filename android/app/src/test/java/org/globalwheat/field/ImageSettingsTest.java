package org.globalwheat.field;

import org.junit.Test;
import static org.junit.Assert.*;

public class ImageSettingsTest {
    @Test public void fitsLandscapePortraitAndSmallImages() {
        assertEquals(new ImageSettings.Size(1008, 672), ImageSettings.FAST.fit(5568, 3712));
        assertEquals(new ImageSettings.Size(1592, 2386), ImageSettings.HIGH.fit(3712, 5568));
        assertEquals(new ImageSettings.Size(320, 200), ImageSettings.HIGH.fit(320, 200));
        assertEquals(new ImageSettings.Size(2048, 1024), new ImageSettings(2048, 85).fit(6000, 3000));
    }

    @Test public void enforcesBudgetForEveryShape() {
        for (int w : new int[]{1, 2000, 3072, 5568, 12000, 80000}) {
            for (int h : new int[]{1, 2048, 3712, 80000}) {
                ImageSettings.Size size = ImageSettings.HIGH.fit(w, h);
                assertTrue(size.width() > 0 && size.width() <= Math.min(w, 3072));
                assertTrue(size.height() > 0 && size.height() <= Math.min(h, 3072));
                assertTrue((long) size.width() * size.height() <= ImageSettings.PIXEL_BUDGET);
            }
        }
        assertThrows(IllegalArgumentException.class, () -> new ImageSettings(1008, 80));
        assertThrows(IllegalArgumentException.class, () -> new ImageSettings(8192, 93));
        assertThrows(IllegalArgumentException.class, () -> new ImageSettings(2048, 101));
    }

    @Test public void scalesExamplesWithoutChangingModelInputOrLabels() {
        Parameters request = new Parameters(Gateway.SAM, "wheat head", 0.4, 784, 64,
                "[[50,10,50,40,0]]", "[[10,15,1]]");
        Parameters resized = ImageGeometry.remap(request, 100, 50, 200, 100);
        assertEquals("[[100,20,100,80,0]]", resized.boxes);
        assertEquals("[[20,30,1]]", resized.points);
        assertEquals(request.size, resized.size);
        assertEquals(request.threshold, resized.threshold, 0);
        assertTrue(ImageGeometry.remap(Parameters.profile(), 100, 50, 200, 100).full);
    }
}
