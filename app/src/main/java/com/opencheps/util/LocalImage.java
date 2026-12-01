package com.opencheps.util;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.util.AtomicFile;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;

public final class LocalImage {
    private LocalImage() {}

    public static boolean save(Context context, Uri uri, String filename) {
        try {
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inJustDecodeBounds = true;
            try (InputStream input = context.getContentResolver().openInputStream(uri)) {
                BitmapFactory.decodeStream(input, null, options);
            }
            if (options.outWidth <= 0 || options.outHeight <= 0) return false;

            int sample = 1;
            while (Math.max(options.outWidth, options.outHeight) / sample > 1200) sample *= 2;
            options.inJustDecodeBounds = false;
            options.inSampleSize = sample;
            Bitmap bitmap;
            try (InputStream input = context.getContentResolver().openInputStream(uri)) {
                bitmap = BitmapFactory.decodeStream(input, null, options);
            }
            if (bitmap == null) return false;

            AtomicFile file = new AtomicFile(new File(context.getFilesDir(), filename));
            FileOutputStream output = null;
            try {
                output = file.startWrite();
                if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 88, output)) {
                    file.failWrite(output);
                    return false;
                }
                file.finishWrite(output);
                return true;
            } catch (IOException | RuntimeException error) {
                if (output != null) file.failWrite(output);
                return false;
            } finally {
                bitmap.recycle();
            }
        } catch (IOException | RuntimeException error) {
            return false;
        }
    }
}
