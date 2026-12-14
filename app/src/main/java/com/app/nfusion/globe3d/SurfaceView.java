package com.app.nfusion.globe3d;

import android.annotation.SuppressLint;
import android.content.Context;
import android.opengl.GLSurfaceView;
import android.util.AttributeSet;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;

import androidx.annotation.NonNull;

import javax.microedition.khronos.egl.EGL10;
import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.egl.EGLDisplay;

public class SurfaceView extends GLSurfaceView {

    // Static constants
    private static final float ORBIT_TOUCH_SCALE = 0.01f; // Sensitivity multiplier for touch-based camera rotation
    private static final float MIN_ELEVATION = -1.4f; // Minimum allowed camera vertical angle
    private static final float MAX_ELEVATION = 1.4f; // Maximum allowed camera vertical angle
    private static final float FULL_TURN = (float) (Math.PI * 2.0f); // Full rotation in radians
    private static final float SWIPE_THRESHOLD = 100; // Minimum distance in pixels to register a swipe
    private static final float SWIPE_VELOCITY_THRESHOLD = 100; // Minimum velocity to register a swipe
    private static final float TAP_THRESHOLD = 20; // Maximum movement in pixels to register as a tap (not a drag)
    private static final float TAP_MIN_RADIUS_DP = 24.0f; // Minimum touch radius around a body in density-independent pixels

    // Private instance variables - Core components
    private com.app.nfusion.globe3d.Renderer renderer; // OpenGL renderer managing the 3D scene
    private SwipeListener swipeListener; // Listener for swipe events to hide hint
    private TapListener tapListener; // Listener for taps on the 3D view to collapse the menu
    private BodyTapListener bodyTapListener; // Listener for taps on a body to show its card

    // Private instance variables - Gesture detectors
    private ScaleGestureDetector scaleGestureDetector; // Detects pinch-to-zoom gestures
    private GestureDetector swipeGestureDetector; // Detects swipe gestures for planet switching

    // Private instance variables - Touch state
    private float lastTouchX; // X coordinate of last touch event
    private float lastTouchY; // Y coordinate of last touch event
    private float initialTouchX; // X coordinate of initial touch down for tap detection
    private float initialTouchY; // Y coordinate of initial touch down for tap detection
    private boolean isDragging = false; // Whether user is currently dragging to rotate camera
    private boolean multiTouchInGesture = false; // Whether a second finger touched during the current gesture

    // Private instance variables - Camera
    private float orbitAzimuth; // Current camera horizontal rotation angle (starts at the renderer's initial angle)
    private float orbitElevation = 0.0f; // Current camera vertical tilt angle

    // Interface for swipe events
    public interface SwipeListener {
        void onSwipeDetected();
    }

    // Interface for tap events
    public interface TapListener {
        void onTapDetected();
    }

    // Interface for taps on a body
    public interface BodyTapListener {
        void onBodyTapped(int body);
    }

    public Renderer getRenderer() {
        return renderer;
    }

    // Set swipe listener
    public void setSwipeListener(SwipeListener listener) {
        this.swipeListener = listener;
    }

    // Set tap listener
    public void setTapListener(TapListener listener) {
        this.tapListener = listener;
    }

    // Set body tap listener
    public void setBodyTapListener(BodyTapListener listener) {
        this.bodyTapListener = listener;
    }

    // Initialize SurfaceView with default context
    public SurfaceView(Context context) {
        super(context);
        init(context);
    }

    // Initialize SurfaceView with context and attribute set
    public SurfaceView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    // Initialize SurfaceView with context, attribute set, and default style
    @SuppressWarnings("unused")
    public SurfaceView(Context context, AttributeSet attrs, int defStyle) {
        super(context, attrs);
        init(context);
    }

    // Initialize the renderer and gesture detectors
    private void init(Context context) {
        renderer = new com.app.nfusion.globe3d.Renderer(context);
        orbitAzimuth = renderer.getCameraAzimuth();
        setEGLContextClientVersion(3);
        // Prefer a 24-bit depth buffer (falls back to 16-bit) to avoid z-fighting over the 0.1..1000 depth range
        setEGLConfigChooser(new DepthConfigChooser());
        // Keep the GL context (and the large uploaded textures) alive across pause/resume
        setPreserveEGLContextOnPause(true);
        setRenderer(renderer);
        setRenderMode(GLSurfaceView.RENDERMODE_CONTINUOUSLY);
        scaleGestureDetector = new ScaleGestureDetector(context, new ScaleListener());
        swipeGestureDetector = new GestureDetector(context, new SwipeGestureListener());
    }

    // Handle touch events for camera rotation, zoom, and swipe gestures
    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent e) {
        int action = e.getActionMasked();
        int pointerCount = e.getPointerCount();
        boolean scaleHandled = scaleGestureDetector.onTouchEvent(e);
        boolean swipeHandled = swipeGestureDetector.onTouchEvent(e);

        if (pointerCount > 1 || scaleGestureDetector.isInProgress()) {
            isDragging = false;
            multiTouchInGesture = true; // A pinch must never be treated as a tap when the last finger lifts
            return true;
        }

        switch (action) {
            case MotionEvent.ACTION_DOWN:
                multiTouchInGesture = false;
                // The renderer may have changed the angles itself (for example in the Solar System view)
                orbitAzimuth = renderer.getCameraAzimuth();
                orbitElevation = renderer.getCameraElevation();
                initialTouchX = e.getX(0);
                initialTouchY = e.getY(0);
                lastTouchX = initialTouchX;
                lastTouchY = initialTouchY;
                isDragging = true;
                return true;

            case MotionEvent.ACTION_MOVE:
                if (isDragging) {
                    float x = e.getX(0);
                    float y = e.getY(0);
                    float deltaX = x - lastTouchX;
                    float deltaY = y - lastTouchY;

                    orbitAzimuth = wrapAngle(orbitAzimuth - (deltaX * ORBIT_TOUCH_SCALE));
                    orbitElevation = clampElevation(orbitElevation + (deltaY * ORBIT_TOUCH_SCALE));
                    final float newAzimuth = orbitAzimuth;
                    final float newElevation = orbitElevation;
                    queueEvent(() -> renderer.setCameraAngles(newAzimuth, newElevation));

                    lastTouchX = x;
                    lastTouchY = y;
                    return true;
                }
                break;

            case MotionEvent.ACTION_UP:
                isDragging = false;
                // Check if this was a single tap (minimal movement, not a drag or swipe)
                float totalMovementX = e.getX(0) - initialTouchX;
                float totalMovementY = e.getY(0) - initialTouchY;
                float totalMovement = (float) Math.sqrt(totalMovementX * totalMovementX + totalMovementY * totalMovementY);

                // If movement is minimal and no swipe was detected, treat as a tap: a body is flown to, empty space toggles pause
                if (totalMovement < TAP_THRESHOLD && !swipeHandled && !multiTouchInGesture) {
                    final float tapX = e.getX(0);
                    final float tapY = e.getY(0);
                    final float minRadius = TAP_MIN_RADIUS_DP * getResources().getDisplayMetrics().density;
                    queueEvent(() -> {
                        int body = renderer.pickBody(tapX, tapY, minRadius);
                        if (body == com.app.nfusion.globe3d.Renderer.NO_BODY) {
                            renderer.togglePause();
                        } else {
                            renderer.flyTo(body);
                            post(() -> {
                                if (bodyTapListener != null) {
                                    bodyTapListener.onBodyTapped(body);
                                }
                            });
                        }
                    });

                    // Notify listener that the view was tapped (to collapse the menu)
                    if (tapListener != null) {
                        post(() -> tapListener.onTapDetected());
                    }
                }
                performClick();
                return true;

            case MotionEvent.ACTION_CANCEL:
                isDragging = false;
                return true;

            case MotionEvent.ACTION_POINTER_DOWN:
            case MotionEvent.ACTION_POINTER_UP:
                isDragging = false;
                break;
        }

        return scaleHandled || swipeHandled || isDragging;
    }

    // Choose an RGB888 config with a 24-bit depth buffer, falling back to 16-bit
    private static class DepthConfigChooser implements GLSurfaceView.EGLConfigChooser {
        private static final int EGL_RENDERABLE_TYPE = 0x3040;
        private static final int EGL_OPENGL_ES3_BIT = 0x0040;

        @Override
        public EGLConfig chooseConfig(EGL10 egl, EGLDisplay display) {
            final int[] depthSizes = {24, 16};
            for (int depth : depthSizes) {
                final int[] attributes = {
                        EGL10.EGL_RED_SIZE, 8,
                        EGL10.EGL_GREEN_SIZE, 8,
                        EGL10.EGL_BLUE_SIZE, 8,
                        EGL10.EGL_DEPTH_SIZE, depth,
                        EGL_RENDERABLE_TYPE, EGL_OPENGL_ES3_BIT,
                        EGL10.EGL_NONE
                };
                final int[] count = new int[1];
                if (!egl.eglChooseConfig(display, attributes, null, 0, count) || count[0] <= 0) {
                    continue;
                }
                final EGLConfig[] configs = new EGLConfig[count[0]];
                if (!egl.eglChooseConfig(display, attributes, configs, count[0], count)) {
                    continue;
                }
                // The driver sorts wider color formats first, so pick an exact RGB888 config (no alpha preferred)
                EGLConfig fallback = null;
                for (EGLConfig config : configs) {
                    if (config == null
                            || getConfigValue(egl, display, config, EGL10.EGL_RED_SIZE) != 8
                            || getConfigValue(egl, display, config, EGL10.EGL_GREEN_SIZE) != 8
                            || getConfigValue(egl, display, config, EGL10.EGL_BLUE_SIZE) != 8) {
                        continue;
                    }
                    if (getConfigValue(egl, display, config, EGL10.EGL_ALPHA_SIZE) == 0) {
                        return config;
                    }
                    if (fallback == null) {
                        fallback = config;
                    }
                }
                if (fallback != null) {
                    return fallback;
                }
            }
            throw new IllegalArgumentException("No suitable EGL config found");
        }

        private static int getConfigValue(EGL10 egl, EGLDisplay display, EGLConfig config, int attribute) {
            final int[] value = new int[1];
            return egl.eglGetConfigAttrib(display, config, attribute, value) ? value[0] : 0;
        }
    }

    // Reset frame timing on resume so the paused time is not simulated
    @Override
    public void onResume() {
        super.onResume();
        queueEvent(() -> renderer.resetFrameTiming());
    }

    // Perform click action for accessibility support
    @Override
    public boolean performClick() {
        return super.performClick();
    }

    // Gesture listener for detecting pinch-to-zoom gestures
    private class ScaleListener extends ScaleGestureDetector.SimpleOnScaleGestureListener {
        // Handle scale gesture to zoom in or out
        @Override
        public boolean onScale(ScaleGestureDetector detector) {
            final float scaleFactor = detector.getScaleFactor();
            queueEvent(() -> renderer.scaleSphere(scaleFactor));
            return true;
        }
    }

    // Gesture listener for detecting swipe gestures on empty space to transition between Earth and Moon
    private class SwipeGestureListener extends GestureDetector.SimpleOnGestureListener {
        // Handle down event to enable gesture detection
        @Override
        public boolean onDown(@NonNull MotionEvent e) {
            return true;
        }

        // Handle fling gesture to transition between Earth, Sun, and Moon when swiping on empty space
        @Override
        public boolean onFling(MotionEvent e1, @NonNull MotionEvent e2, float velocityX, float velocityY) {
            if (e1 == null) {
                return false;
            }

            // Check if touch started AND ended on empty space (not on any celestial body)
            // This ensures we only switch when swiping outside objects, not when panning on them
            if (isTouchOnBody(e1.getX(), e1.getY()) || isTouchOnBody(e2.getX(), e2.getY())) {
                return false;
            }

            float diffX = e2.getX() - e1.getX();
            float diffY = e2.getY() - e1.getY();

            // Detect horizontal swipe gestures
            if (Math.abs(diffX) > Math.abs(diffY)) {
                if (Math.abs(diffX) > SWIPE_THRESHOLD && Math.abs(velocityX) > SWIPE_VELOCITY_THRESHOLD) {
                    // Swipe left (positive diffX) cycles forward: Earth → Sun → Moon → Earth
                    // Swipe right (negative diffX) cycles backward: Earth → Moon → Sun → Earth
                    boolean swipeLeft = diffX > 0;
                    queueEvent(() -> renderer.cycleCameraTarget(swipeLeft));

                    // Notify listener that swipe was detected (to hide hint)
                    if (swipeListener != null) {
                        post(() -> swipeListener.onSwipeDetected());
                    }
                    return true;
                }
            }
            return false;
        }
    }

    // Check if touch event occurred on a celestial body (not on empty space)
    private boolean isTouchOnBody(float touchX, float touchY) {
        // Get screen center
        float centerX = getWidth() / 2.0f;
        float centerY = getHeight() / 2.0f;

        // Calculate distance from center
        float dx = touchX - centerX;
        float dy = touchY - centerY;
        float distance = (float) Math.sqrt(dx * dx + dy * dy);

        // Approximate sphere radius in screen space (adjust based on zoom and screen size)
        // Use a larger radius to be more conservative - we want to ensure we're definitely outside
        // Accounts for Earth, Sun, and Moon at different zoom levels
        float approximateRadius = Math.min(getWidth(), getHeight()) * 0.35f;

        // Touch is on empty space if it's far from center
        return !(distance > approximateRadius);
    }

    // Normalize angle to range [-PI, PI]
    private float wrapAngle(float angle) {
        angle = angle % FULL_TURN;
        if (angle > Math.PI) {
            angle -= FULL_TURN;
        } else if (angle < -Math.PI) {
            angle += FULL_TURN;
        }
        return angle;
    }

    // Clamp elevation angle to valid range
    private float clampElevation(float elevation) {
        if (elevation < MIN_ELEVATION) {
            return MIN_ELEVATION;
        } else if (elevation > MAX_ELEVATION) {
            return MAX_ELEVATION;
        }
        return elevation;
    }
}
