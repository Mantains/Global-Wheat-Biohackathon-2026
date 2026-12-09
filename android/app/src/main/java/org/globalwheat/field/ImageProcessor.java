package org.globalwheat.field;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.ColorSpace;
import android.graphics.ImageDecoder;
import android.net.Uri;
import java.io.*;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;

/** Worker-thread codec. Each output is private and unreferenced until Store commits it. */
final class ImageProcessor {
    record Copy(File file, int width, int height, ImageSettings settings) {}

    private final Context context;

    ImageProcessor(Context context) { this.context = context; }

    Copy encode(Uri uri, ImageSettings settings) throws IOException {
        return encode(uri, settings, null);
    }

    Copy encode(Uri uri, ImageSettings settings, SourceCrop selection) throws IOException {
        ImageDecoder.Source input = ImageDecoder.createSource(context.getContentResolver(), uri);
        Bitmap bitmap = ImageDecoder.decodeBitmap(input, (decoder, info, source) -> {
            int width = info.getSize().getWidth(), height = info.getSize().getHeight();
            SourceCrop crop = selection == null ? SourceCrop.full(width, height) : selection;
            if (width != crop.width() || height != crop.height())
                throw new IllegalArgumentException("Source image dimensions changed");
            ImageSettings.Size out = crop.output(settings);
            // ImageDecoder takes its crop in target-size pixels. Size the selected region first.
            double sx = (double) out.width() / (crop.right()-crop.left());
            double sy = (double) out.height() / (crop.bottom()-crop.top());
            int left = (int)Math.round(sx*crop.left()), top = (int)Math.round(sy*crop.top());
            decoder.setTargetSize(Math.max(left + out.width(), (int)Math.round(width*sx)),
                    Math.max(top + out.height(), (int)Math.round(height*sy)));
            decoder.setCrop(new android.graphics.Rect(left, top, left+out.width(), top+out.height()));
            decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
            decoder.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB));
        });
        try {
            File file = File.createTempFile("field_", ".jpg", context.getFilesDir());
            try {
                try (OutputStream out = new BufferedOutputStream(new FileOutputStream(file))) {
                    if (!bitmap.compress(Bitmap.CompressFormat.JPEG, settings.quality(), out)) {
                        throw new IOException("JPEG encoding failed");
                    }
                }
                return new Copy(file, bitmap.getWidth(), bitmap.getHeight(), settings);
            } catch (IOException | RuntimeException e) {
                file.delete();
                throw e;
            }
        } finally {
            bitmap.recycle();
        }
    }

    Copy rebuild(Store.Photo photo, ImageSettings settings) throws IOException {
        Uri original = photo.original().verified(context);
        return encode(original, settings, photo.crop());
    }

    Copy duplicate(Store.Photo source) throws IOException {
        File file = File.createTempFile("field_", ".jpg", context.getFilesDir());
        try {
            Files.copy(source.file().toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING);
            return new Copy(file, source.w(), source.h(), source.processing());
        } catch (IOException | RuntimeException e) {
            file.delete();
            throw e;
        }
    }
}
