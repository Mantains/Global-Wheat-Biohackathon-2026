package org.globalwheat.field;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Rect;
import com.canhub.cropper.CropImageOptions;
import com.canhub.cropper.CropImageView;
import java.util.function.Consumer;

/** Maps CanHub's selection on a bounded preview to the oriented, full-resolution original. */
final class SourceRegionPicker extends android.widget.FrameLayout {
    private final CropImageView picker;
    private final int width, height, previewWidth, previewHeight;
    private final Consumer<Rect> changed;

    SourceRegionPicker(Context context, Bitmap preview, int width, int height, Consumer<Rect> changed) {
        super(context);
        this.width = width;
        this.height = height;
        this.changed = changed;
        previewWidth = preview.getWidth();
        previewHeight = preview.getHeight();
        picker = new CropImageView(context);
        CropImageOptions options = new CropImageOptions();
        options.borderCornerColor = FieldActivity.BRAND;
        options.fixAspectRatio = false;
        options.autoZoomEnabled = false;
        options.initialCropWindowPaddingRatio = 0f;
        options.minCropResultWidth = 1;
        options.minCropResultHeight = 1;
        picker.setImageCropOptions(options);
        picker.setSaveEnabled(false);
        picker.setImageBitmap(preview);
        picker.setOnSetCropOverlayReleasedListener(rect -> {
            Rect active = picker.getCropRect();
            if (active != null && !active.isEmpty()) changed.accept(toSource(active));
        });
        addView(picker, LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT);
    }

    @Override public boolean dispatchTouchEvent(android.view.MotionEvent event) {
        // Keep a vertical corner drag with the cropper inside the preparation scroll view.
        int action = event.getActionMasked();
        getParent().requestDisallowInterceptTouchEvent(action != android.view.MotionEvent.ACTION_UP
                && action != android.view.MotionEvent.ACTION_CANCEL);
        return super.dispatchTouchEvent(event);
    }

    private Rect toSource(Rect rect) {
        return new Rect(scale(rect.left, previewWidth, width), scale(rect.top, previewHeight, height),
                scale(rect.right, previewWidth, width), scale(rect.bottom, previewHeight, height));
    }

    private static int scale(int value, int from, int to) {
        return (int) Math.round((double) value * to / from);
    }

    void select(Rect rect) {
        picker.setCropRect(new Rect(scale(rect.left, width, previewWidth), scale(rect.top, height, previewHeight),
                scale(rect.right, width, previewWidth), scale(rect.bottom, height, previewHeight)));
        changed.accept(new Rect(rect));
    }
}
