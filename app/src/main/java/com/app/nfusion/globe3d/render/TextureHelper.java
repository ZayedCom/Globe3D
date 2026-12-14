package com.app.nfusion.globe3d.render;

import android.app.ActivityManager;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.opengl.GLES32;
import android.opengl.GLUtils;
import android.util.Log;

import java.util.Locale;

public class TextureHelper {

    private static final String TAG = "Globe3D.Texture";

    private static final int GL_TEXTURE_MAX_ANISOTROPY = 0x84FE; // glTexParameter name
    private static final int GL_MAX_TEXTURE_MAX_ANISOTROPY = 0x84FF; // glGet name for the device limit

    private static final double ADAPTIVE_FULL_GB = 5.5; // Memory from which big optional textures load at full size
    private static final double ADAPTIVE_MEDIUM_GB = 3.5; // Memory from which they load at half size, below it at a quarter

    // Cached device capabilities, queried once on the GL thread
    private static int adaptiveLimit = 0;
    private static int maxTextureSize = 0;
    private static float maxAnisotropy = -1.0f;

    // Get the largest texture dimension the GPU supports (source files are never modified)
    private static int getMaxTextureSize() {
        if (maxTextureSize <= 0) {
            int[] value = new int[1];
            GLES32.glGetIntegerv(GLES32.GL_MAX_TEXTURE_SIZE, value, 0);
            maxTextureSize = value[0] > 0 ? value[0] : 2048; // Conservative fallback
            Log.d(TAG, "GL_MAX_TEXTURE_SIZE = " + maxTextureSize);
        }
        return maxTextureSize;
    }

    // Get the maximum anisotropy supported by the GPU (0 if unavailable)
    private static float getMaxAnisotropy() {
        if (maxAnisotropy < 0.0f) {
            maxAnisotropy = 0.0f;
            String extensions = GLES32.glGetString(GLES32.GL_EXTENSIONS);
            if (extensions != null && extensions.contains("texture_filter_anisotropic")) {
                float[] value = new float[1];
                GLES32.glGetFloatv(GL_MAX_TEXTURE_MAX_ANISOTROPY, value, 0);
                maxAnisotropy = Math.max(0.0f, value[0]);
            }
        }
        return maxAnisotropy;
    }

    // Get the largest dimension a big optional texture may have on this device: the full size when the device has plenty of memory
    private static int getAdaptiveLimit(Context context) {
        if (adaptiveLimit <= 0) {
            ActivityManager manager = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
            ActivityManager.MemoryInfo info = new ActivityManager.MemoryInfo();
            manager.getMemoryInfo(info);
            double gigabytes = info.totalMem / (1024.0 * 1024.0 * 1024.0); // Devices report a little less than their nominal size
            if (manager.isLowRamDevice() || gigabytes < ADAPTIVE_MEDIUM_GB) {
                adaptiveLimit = 2048;
            } else if (gigabytes < ADAPTIVE_FULL_GB) {
                adaptiveLimit = 4096;
            } else {
                adaptiveLimit = Integer.MAX_VALUE;
            }
            Log.d(TAG, String.format(Locale.US, "Device memory %.1f GB, adaptive texture limit %d", gigabytes, adaptiveLimit));
        }
        return adaptiveLimit;
    }

    // Decode a drawable at full resolution, downsampling in memory only if it exceeds the GPU limit or the given limit
    private static Bitmap decodeBitmap(Context context, int resourceId, int limit) {
        final BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeResource(context.getResources(), resourceId, bounds);

        int sampleSize = 1;
        final int maxSize = Math.min(getMaxTextureSize(), limit);
        while (bounds.outWidth / sampleSize > maxSize || bounds.outHeight / sampleSize > maxSize) {
            sampleSize *= 2;
        }

        while (true) {
            final BitmapFactory.Options options = new BitmapFactory.Options();
            options.inScaled = false;
            options.inSampleSize = sampleSize;
            options.inPreferredConfig = Bitmap.Config.ARGB_8888;
            try {
                Bitmap bitmap = BitmapFactory.decodeResource(context.getResources(), resourceId, options);
                if (bitmap == null) {
                    throw new RuntimeException("Could not decode texture resource " + resourceId);
                }
                if (sampleSize > 1) {
                    Log.w(TAG, "Resource " + resourceId + " (" + bounds.outWidth + "x" + bounds.outHeight
                            + ") downsampled by " + sampleSize + " at runtime");
                }
                return bitmap;
            } catch (OutOfMemoryError e) {
                if (sampleSize >= 16) {
                    throw e;
                }
                sampleSize *= 2;
                Log.w(TAG, "Out of memory decoding resource " + resourceId + ", retrying with sample size " + sampleSize);
            }
        }
    }

    // Load a texture from a resource ID with mipmaps and return the OpenGL texture handle
    public static int loadTexture(Context context, int resourceId) {
        return upload(context, resourceId, true, Integer.MAX_VALUE);
    }

    // Load a big optional detail texture with mipmaps: full size on devices with plenty of memory, shrunk in memory on the others
    public static int loadAdaptiveTexture(Context context, int resourceId) {
        return upload(context, resourceId, true, getAdaptiveLimit(context));
    }

    // Load a high-resolution texture without mipmaps (always sampled from the base level)
    public static int loadHighQualityTexture(Context context, int resourceId) {
        return upload(context, resourceId, false, Integer.MAX_VALUE);
    }

    // Clear any pending GL errors
    private static void drainGlErrors() {
        int error;
        do {
            error = GLES32.glGetError();
        } while (error != GLES32.GL_NO_ERROR);
    }

    private static int upload(Context context, int resourceId, boolean mipmaps, int limit) {
        final int[] textureHandle = new int[1];
        GLES32.glGenTextures(1, textureHandle, 0);
        if (textureHandle[0] == 0) {
            throw new RuntimeException("Error loading texture.");
        }

        final Bitmap bitmap = decodeBitmap(context, resourceId, limit);

        // Discard errors left over from earlier GL calls so the check after the upload only reports this texture
        drainGlErrors();

        GLES32.glBindTexture(GLES32.GL_TEXTURE_2D, textureHandle[0]);
        GLES32.glTexParameteri(GLES32.GL_TEXTURE_2D, GLES32.GL_TEXTURE_WRAP_S, GLES32.GL_REPEAT);
        GLES32.glTexParameteri(GLES32.GL_TEXTURE_2D, GLES32.GL_TEXTURE_WRAP_T, GLES32.GL_REPEAT);
        GLES32.glTexParameteri(GLES32.GL_TEXTURE_2D, GLES32.GL_TEXTURE_MAG_FILTER, GLES32.GL_LINEAR);

        if (mipmaps) {
            GLES32.glTexParameteri(GLES32.GL_TEXTURE_2D, GLES32.GL_TEXTURE_MIN_FILTER, GLES32.GL_LINEAR_MIPMAP_LINEAR);
        } else {
            // Base level only, so zooming never falls back to a blurrier mip level
            GLES32.glTexParameteri(GLES32.GL_TEXTURE_2D, GLES32.GL_TEXTURE_BASE_LEVEL, 0);
            GLES32.glTexParameteri(GLES32.GL_TEXTURE_2D, GLES32.GL_TEXTURE_MAX_LEVEL, 0);
            GLES32.glTexParameteri(GLES32.GL_TEXTURE_2D, GLES32.GL_TEXTURE_MIN_FILTER, GLES32.GL_LINEAR);
        }

        final float anisotropy = getMaxAnisotropy();
        if (anisotropy > 0.0f) {
            GLES32.glTexParameterf(GLES32.GL_TEXTURE_2D, GL_TEXTURE_MAX_ANISOTROPY, Math.min(16.0f, anisotropy));
        }

        GLUtils.texImage2D(GLES32.GL_TEXTURE_2D, 0, bitmap, 0);
        if (mipmaps) {
            GLES32.glGenerateMipmap(GLES32.GL_TEXTURE_2D);
        }
        bitmap.recycle();

        final int error = GLES32.glGetError();
        if (error != GLES32.GL_NO_ERROR) {
            Log.e(TAG, "GL error 0x" + Integer.toHexString(error) + " uploading resource " + resourceId);
        }
        return textureHandle[0];
    }
}
