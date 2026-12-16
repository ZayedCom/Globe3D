package com.app.nfusion.globe3d.ui.activity;

import com.app.nfusion.globe3d.R;
import com.app.nfusion.globe3d.data.LayerPrefs;
import com.app.nfusion.globe3d.render.ArRenderer;
import com.app.nfusion.globe3d.ui.view.ArLabelView;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.pm.PackageManager;
import android.graphics.PixelFormat;
import android.hardware.display.DisplayManager;
import android.opengl.GLSurfaceView;
import android.os.Build;
import android.os.Bundle;
import android.view.Display;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Arrays;
import java.util.function.Consumer;

import androidx.activity.ComponentActivity;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import com.google.ar.core.ArCoreApk;
import com.google.ar.core.Config;
import com.google.ar.core.Session;
import com.google.ar.core.exceptions.CameraNotAvailableException;
import com.google.ar.core.exceptions.UnavailableException;

// Shows a miniature solar system on a surface in the real world with ARCore
public class ArActivity extends ComponentActivity {

    // Private instance variables - AR
    private Session session; // ARCore session, created once the camera permission and ARCore are available
    private ArRenderer renderer; // Draws the camera image and the miniature solar system
    private GLSurfaceView surfaceView; // OpenGL surface for the AR scene
    private boolean installRequested = false; // Whether the ARCore install prompt was shown already
    private ScaleGestureDetector scaleDetector; // Detects pinch gestures that resize the solar system
    private float lastTouchX; // X position of the last touch in a drag
    private float lastTouchY; // Y position of the last touch in a drag
    private boolean dragging = false; // Whether a single finger is dragging the solar system
    private int placementState = ArRenderer.STATE_SCANNING; // Last placement state shown in the UI
    private static final String PREFS_NAME = "data"; // SharedPreferences name, the same as the main screen
    private boolean blurPreference = true; // Whether the Blur layer is switched on
    private boolean windowBlurSupported = false; // Whether the device and its current power state allow blurring
    private boolean panelRectsPublished = false; // Whether the renderer has rectangles to blur behind
    private Consumer<Boolean> crossWindowBlurListener; // Follows the system blur support (Android 12 and later)

    // Private instance variables - UI components
    private TextView tvStatus; // Instruction shown until the solar system is placed
    private View panel; // Controls shown after the solar system is placed
    private TextView chipOrbits; // Chip that shows or hides the orbit rings
    private TextView chipLabels; // Chip that shows or hides the planet names
    private TextView chipRealSpeed; // Chip that switches between real speed and a fast demo speed

    // Asks for the camera permission, the AR view cannot run without it
    private final ActivityResultLauncher<String> permissionLauncher = registerForActivityResult(
            new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted) {
                    startSession();
                } else {
                    Toast.makeText(this, R.string.ar_camera_permission, Toast.LENGTH_LONG).show();
                    finish();
                }
            });

    @SuppressLint("ClickableViewAccessibility") // The AR surface reacts to taps, drags and pinches only
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_ar);
        setupEdgeToEdge();

        tvStatus = findViewById(R.id.tv_ar_status);
        panel = findViewById(R.id.ar_panel);
        chipOrbits = findViewById(R.id.chip_ar_orbits);
        chipLabels = findViewById(R.id.chip_ar_labels);
        chipRealSpeed = findViewById(R.id.chip_ar_real_speed);

        // OpenGL surface and renderer
        renderer = new ArRenderer(this);
        renderer.setListener(this::onPlacementStateChanged);
        surfaceView = findViewById(R.id.ar_surface);
        surfaceView.setPreserveEGLContextOnPause(true);
        surfaceView.setEGLContextClientVersion(3);
        surfaceView.setEGLConfigChooser(8, 8, 8, 8, 16, 0);
        surfaceView.setRenderer(renderer);
        surfaceView.setRenderMode(GLSurfaceView.RENDERMODE_CONTINUOUSLY);
        surfaceView.setWillNotDraw(false);
        surfaceView.getHolder().setFormat(PixelFormat.RGBA_8888);

        String[] names = {getString(R.string.mercury_name), getString(R.string.venus_name), getString(R.string.earth_name),
                getString(R.string.mars_name), getString(R.string.jupiter_name), getString(R.string.saturn_name),
                getString(R.string.uranus_name), getString(R.string.neptune_name)};
        ((ArLabelView) findViewById(R.id.ar_labels)).setRenderer(renderer, names);

        // A tap places the solar system, a drag moves it and a pinch resizes it
        scaleDetector = new ScaleGestureDetector(this, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override
            public boolean onScale(@NonNull ScaleGestureDetector detector) {
                renderer.onScale(detector.getScaleFactor());
                return true;
            }
        });
        surfaceView.setOnTouchListener((v, event) -> {
            scaleDetector.onTouchEvent(event);
            handleTouch(event);
            return true;
        });

        // Close, reset and the chips
        findViewById(R.id.btn_ar_close).setOnClickListener(v -> finish());

        // Back leaves the whole app, the close button is the way back to the globe
        getOnBackPressedDispatcher().addCallback(this, new androidx.activity.OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                finishAffinity();
            }
        });
        findViewById(R.id.btn_ar_reset).setOnClickListener(v -> renderer.reset());
        ((TextView) findViewById(R.id.tv_ar_hint)).setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_pinch, 0, 0, 0);
        chipOrbits.setSelected(true);
        chipOrbits.setOnClickListener(v -> {
            chipOrbits.setSelected(!chipOrbits.isSelected());
            renderer.setShowOrbits(chipOrbits.isSelected());
        });
        chipLabels.setOnClickListener(v -> {
            chipLabels.setSelected(!chipLabels.isSelected());
            renderer.setShowLabels(chipLabels.isSelected());
        });
        chipRealSpeed.setOnClickListener(v -> {
            chipRealSpeed.setSelected(!chipRealSpeed.isSelected());
            renderer.setRealSpeed(chipRealSpeed.isSelected());
        });
        tvStatus.setText(R.string.ar_find_surface);
        setupPanelBlur();
    }

    // Follow the Blur layer and the system blur support, and hand the panel and the buttons to the renderer on every frame
    private void setupPanelBlur() {
        blurPreference = LayerPrefs.get(getSharedPreferences(PREFS_NAME, MODE_PRIVATE), LayerPrefs.BLUR);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            windowBlurSupported = getWindowManager().isCrossWindowBlurEnabled();
            crossWindowBlurListener = supported -> {
                windowBlurSupported = supported;
                updateBlurBackgrounds();
            };
            getWindowManager().addCrossWindowBlurEnabledListener(getMainExecutor(), crossWindowBlurListener);
        }
        updateBlurBackgrounds();
        findViewById(R.id.ar_root_layout).getViewTreeObserver().addOnPreDrawListener(() -> {
            publishPanelRects();
            return true;
        });
    }

    // Whether the panel and the buttons blur what is behind them
    private boolean isBlurActive() {
        return blurPreference && windowBlurSupported;
    }

    // Give the panel and the buttons their see-through look while the blur is on, otherwise the usual one
    private void updateBlurBackgrounds() {
        boolean blur = isBlurActive();
        panel.setBackgroundResource(blur ? R.drawable.bg_panel_blur : R.drawable.bg_panel);
        findViewById(R.id.btn_ar_close).setBackgroundResource(blur ? R.drawable.bg_button_blur : R.drawable.bg_button);
        findViewById(R.id.btn_ar_reset).setBackgroundResource(blur ? R.drawable.bg_button_blur : R.drawable.bg_button);
    }

    // Tell the renderer where the panel and the buttons are so it blurs the camera image behind them
    private void publishPanelRects() {
        if (!isBlurActive()) {
            if (panelRectsPublished) {
                renderer.setPanelRects(new float[0]);
                panelRectsPublished = false;
            }
            return;
        }
        View[] views = {panel, findViewById(R.id.btn_ar_close), findViewById(R.id.btn_ar_reset)};
        float radius = 8 * getResources().getDisplayMetrics().density;
        float[] rects = new float[views.length * 6];
        int count = 0;
        int[] origin = new int[2];
        int[] position = new int[2];
        surfaceView.getLocationInWindow(origin);
        for (View view : views) {
            if (!view.isShown() || view.getWidth() == 0 || view.getHeight() == 0 || view.getAlpha() <= 0.0f) continue;
            view.getLocationInWindow(position);
            float left = position[0] - origin[0];
            float top = position[1] - origin[1];
            int base = count * 6;
            rects[base] = left;
            rects[base + 1] = top;
            rects[base + 2] = left + view.getWidth();
            rects[base + 3] = top + view.getHeight();
            rects[base + 4] = radius;
            rects[base + 5] = view.getAlpha();
            count++;
        }
        if (count == 0 && !panelRectsPublished) return;
        renderer.setPanelRects(Arrays.copyOf(rects, count * 6));
        panelRectsPublished = count > 0;
    }

    // Turn raw touches into a tap, a drag or a pinch for the renderer
    private void handleTouch(MotionEvent event) {
        int action = event.getActionMasked();
        if (scaleDetector.isInProgress() || event.getPointerCount() > 1) {
            dragging = false;
            return;
        }
        if (action == MotionEvent.ACTION_DOWN) {
            lastTouchX = event.getX();
            lastTouchY = event.getY();
            dragging = false;
        } else if (action == MotionEvent.ACTION_MOVE) {
            float moved = Math.abs(event.getX() - lastTouchX) + Math.abs(event.getY() - lastTouchY);
            if (placementState == ArRenderer.STATE_PLACED && (dragging || moved > 24.0f * getResources().getDisplayMetrics().density)) {
                dragging = true;
                renderer.onDrag(event.getX(), event.getY());
            }
        } else if (action == MotionEvent.ACTION_UP) {
            // A touch that did not move is a tap
            if (!dragging) {
                renderer.onTap(event.getX(), event.getY());
            }
            dragging = false;
        }
    }

    // Show the instruction while looking for a surface and the controls once the solar system is placed
    private void onPlacementStateChanged(int state) {
        placementState = state;
        if (state == ArRenderer.STATE_PLACED) {
            tvStatus.setVisibility(View.GONE);
            panel.setVisibility(View.VISIBLE);
        } else {
            panel.setVisibility(View.GONE);
            tvStatus.setVisibility(View.VISIBLE);
            tvStatus.setText(state == ArRenderer.STATE_FOUND ? R.string.ar_tap_to_place : R.string.ar_find_surface);
        }
    }

    // Draw behind system bars and display cutouts, and offset the controls using the window insets
    @SuppressWarnings("deprecation") // Bar colors are only set below Android 15
    private void setupEdgeToEdge() {
        Window window = getWindow();
        WindowCompat.setDecorFitsSystemWindows(window, false);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.getAttributes().layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.getAttributes().layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            window.setStatusBarColor(android.graphics.Color.TRANSPARENT);
            window.setNavigationBarColor(android.graphics.Color.TRANSPARENT);
        }
        WindowInsetsControllerCompat controller = WindowCompat.getInsetsController(window, window.getDecorView());
        controller.setAppearanceLightStatusBars(false);
        controller.setAppearanceLightNavigationBars(false);

        View root = findViewById(R.id.ar_root_layout);
        View title = findViewById(R.id.tv_ar_title);
        View closeButton = findViewById(R.id.btn_ar_close);
        View resetButton = findViewById(R.id.btn_ar_reset);
        View barPanel = findViewById(R.id.ar_panel);

        // Remember the designed margins so repeated inset dispatches never accumulate
        final int[] titleBase = marginsOf(title);
        final int[] closeBase = marginsOf(closeButton);
        final int[] resetBase = marginsOf(resetButton);
        final int[] panelBase = marginsOf(barPanel);

        ViewCompat.setOnApplyWindowInsetsListener(root, (view, windowInsets) -> {
            Insets bars = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            boolean rtl = view.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
            int startInset = rtl ? bars.right : bars.left;
            int endInset = rtl ? bars.left : bars.right;

            applyMargins(title, titleBase[0], titleBase[1] + bars.top, titleBase[2], titleBase[3]);
            applyMargins(closeButton, closeBase[0] + startInset, closeBase[1] + bars.top, closeBase[2], closeBase[3]);
            applyMargins(resetButton, resetBase[0], resetBase[1] + bars.top, resetBase[2] + endInset, resetBase[3]);
            applyMargins(barPanel, panelBase[0] + startInset, panelBase[1], panelBase[2] + endInset, panelBase[3] + bars.bottom);
            return windowInsets;
        });
        ViewCompat.requestApplyInsets(root);
    }

    // Get the current {start, top, end, bottom} margins of a view
    private static int[] marginsOf(View view) {
        ViewGroup.MarginLayoutParams params = (ViewGroup.MarginLayoutParams) view.getLayoutParams();
        return new int[]{params.getMarginStart(), params.topMargin, params.getMarginEnd(), params.bottomMargin};
    }

    // Apply start, top, end and bottom margins to a view if they changed
    private static void applyMargins(View view, int start, int top, int end, int bottom) {
        ViewGroup.MarginLayoutParams params = (ViewGroup.MarginLayoutParams) view.getLayoutParams();
        if (params.getMarginStart() != start || params.topMargin != top
                || params.getMarginEnd() != end || params.bottomMargin != bottom) {
            params.setMarginStart(start);
            params.setMarginEnd(end);
            params.topMargin = top;
            params.bottomMargin = bottom;
            view.setLayoutParams(params);
        }
    }

    // Start or resume the AR session once the camera permission is granted
    @Override
    protected void onResume() {
        super.onResume();
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            permissionLauncher.launch(Manifest.permission.CAMERA);
            return;
        }
        startSession();
    }

    // Create the ARCore session if needed, and resume it together with the surface
    private void startSession() {
        try {
            if (session == null) {
                // Offer the ARCore install prompt if ARCore is supported but not installed
                if (ArCoreApk.getInstance().requestInstall(this, !installRequested) == ArCoreApk.InstallStatus.INSTALL_REQUESTED) {
                    installRequested = true;
                    return;
                }
                session = new Session(this);
                Config config = new Config(session);
                config.setPlaneFindingMode(Config.PlaneFindingMode.HORIZONTAL);
                config.setUpdateMode(Config.UpdateMode.LATEST_CAMERA_IMAGE);
                config.setLightEstimationMode(Config.LightEstimationMode.DISABLED);
                session.configure(config);
                renderer.setSession(session);
            }
            session.resume();
        } catch (UnavailableException | CameraNotAvailableException e) {
            Toast.makeText(this, R.string.ar_not_available, Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        // The display rotation tells ARCore how to turn the camera image
        DisplayManager displayManager = (DisplayManager) getSystemService(DISPLAY_SERVICE);
        Display display = displayManager.getDisplay(Display.DEFAULT_DISPLAY);
        if (display != null) {
            renderer.setDisplayRotation(display.getRotation());
        }
        surfaceView.onResume();
    }

    // Pause the surface and the session
    @Override
    protected void onPause() {
        super.onPause();
        surfaceView.onPause();
        if (session != null) {
            session.pause();
        }
    }

    // Release the session when the activity is destroyed
    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (crossWindowBlurListener != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            getWindowManager().removeCrossWindowBlurEnabledListener(crossWindowBlurListener);
        }
        if (session != null) {
            session.close();
            session = null;
        }
    }
}
