package com.litechat.app.util;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import java.io.File;

/** Small bitmap loader; avoids adding an image-loading dependency. */
public final class ImageUtils {
    private ImageUtils() {}

    public static Bitmap thumbnail(File file, int maxPx) {
        if (file == null || !file.isFile()) {
            return null;
        }
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(file.getAbsolutePath(), bounds);
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                return null;
            }
            int sample = 1;
            while (bounds.outWidth / (sample * 2) >= maxPx
                    && bounds.outHeight / (sample * 2) >= maxPx) {
                sample *= 2;
            }
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inSampleSize = sample;
            return BitmapFactory.decodeFile(file.getAbsolutePath(), options);
        } catch (Exception | OutOfMemoryError e) {
            return null;
        }
    }

    public static String formatSize(long bytes) {
        if (bytes < 1024) {
            return bytes + " B";
        }
        if (bytes < 1024 * 1024) {
            return String.format(java.util.Locale.CHINA, "%.1f KB", bytes / 1024.0);
        }
        return String.format(java.util.Locale.CHINA, "%.1f MB", bytes / (1024.0 * 1024.0));
    }
}
