package com.example.plantshare.util;

import android.content.ContentResolver;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.ImageDecoder;
import android.net.Uri;
import android.os.Build;
import android.util.Base64;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

/** Resizing, JPEG compression and Base64 conversion of images. */
public final class ImageUtils {

    /** Longest side of the full image stored in "media". */
    public static final int FULL_MAX_SIZE_PX = 1024;
    /** Longest side of the thumbnail stored inside the photo document. */
    public static final int THUMB_MAX_SIZE_PX = 300;
    /** Byte limits, keeping Base64 documents well under the 1 MB Firestore limit. */
    public static final int FULL_MAX_BYTES = 650_000;
    public static final int THUMB_MAX_BYTES = 40_000;

    private ImageUtils() {
    }

    /**
     * Decodes an image and scales it so that its longest side is at most maxSize.
     * On Android 9+ the EXIF orientation of camera photos is applied automatically.
     * Must be called off the main thread.
     */
    public static Bitmap loadScaledBitmap(ContentResolver resolver, Uri uri, int maxSize)
            throws IOException {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            ImageDecoder.Source source = ImageDecoder.createSource(resolver, uri);
            return ImageDecoder.decodeBitmap(source, (decoder, info, src) -> {
                int width = info.getSize().getWidth();
                int height = info.getSize().getHeight();
                float scale = Math.min(1f, (float) maxSize / Math.max(width, height));
                decoder.setTargetSize(Math.max(1, Math.round(width * scale)),
                        Math.max(1, Math.round(height * scale)));
                decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
            });
        }

        // Android 8 (API 26-27): decode with sub-sampling, then scale.
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        try (InputStream in = resolver.openInputStream(uri)) {
            BitmapFactory.decodeStream(in, null, bounds);
        }
        int sampleSize = 1;
        while (Math.max(bounds.outWidth, bounds.outHeight) / (sampleSize * 2) >= maxSize) {
            sampleSize *= 2;
        }
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = sampleSize;
        Bitmap bitmap;
        try (InputStream in = resolver.openInputStream(uri)) {
            bitmap = BitmapFactory.decodeStream(in, null, options);
        }
        if (bitmap == null) {
            throw new IOException("Cannot decode image: " + uri);
        }
        return scaleDown(bitmap, maxSize);
    }

    /** Returns a copy whose longest side is at most maxSize (or the bitmap itself if already small). */
    public static Bitmap scaleDown(Bitmap source, int maxSize) {
        int width = source.getWidth();
        int height = source.getHeight();
        int longest = Math.max(width, height);
        if (longest <= maxSize) {
            return source;
        }
        float scale = (float) maxSize / longest;
        return Bitmap.createScaledBitmap(source,
                Math.round(width * scale), Math.round(height * scale), true);
    }

    /** JPEG-compresses the bitmap, lowering quality until the result fits in maxBytes. */
    public static byte[] compressJpeg(Bitmap bitmap, int maxBytes) {
        int quality = 85;
        byte[] bytes;
        do {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out);
            bytes = out.toByteArray();
            quality -= 10;
        } while (bytes.length > maxBytes && quality >= 25);
        return bytes;
    }

    public static String toBase64(byte[] data) {
        return Base64.encodeToString(data, Base64.NO_WRAP);
    }

    public static byte[] fromBase64(String base64) {
        return Base64.decode(base64, Base64.DEFAULT);
    }
}
