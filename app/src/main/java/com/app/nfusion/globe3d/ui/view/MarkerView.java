package com.app.nfusion.globe3d.ui.view;

import com.app.nfusion.globe3d.R;
import com.app.nfusion.globe3d.data.SolarSystemData;
import com.app.nfusion.globe3d.render.Renderer;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Region;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;

// Overlay that draws a hollow ring and the name over every body that is too small to see
public class MarkerView extends View {

    // Static constants
    private static final float RING_DIAMETER_DP = 8.0f; // Diameter of the ring marker
    private static final float RING_STROKE_DP = 1.5f; // Stroke width of the ring marker
    private static final float LABEL_SIZE_SP = 13.0f; // Text size of the body names
    private static final float SUB_LABEL_SIZE_SP = 12.0f; // Text size of the line under a name
    private static final float LABEL_GAP_DP = 6.0f; // Gap between the ring or body edge and the name
    private static final float TAP_RING_DIAMETER_DP = 44.0f; // Diameter of the ring around a tapped moon
    private static final float MAX_BODY_SCREEN_FRACTION = 0.4f; // Bodies larger than this fraction of the screen get no label
    private static final float SUN_GLOW_RADIUS_DP = 28.0f; // Radius of the Sun glow

    // Private instance variables
    private Renderer renderer; // Renderer that publishes the marker data of each frame
    private String[] names; // Display name of every marker slot
    private String cometDetail; // Line under the comet name
    private final String[] siteNames = new String[Renderer.MARKER_SITE_COUNT]; // Name of every marked eclipse site
    private String siteDetail = ""; // Line under the name of an eclipse site
    private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG); // Paint for the ring markers
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG); // Paint for the body names
    private final Paint subLabelPaint = new Paint(Paint.ANTI_ALIAS_FLAG); // Paint for the line under a name
    private final float density; // Screen density used to convert dp to pixels
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG); // Paint for the glow that stands in for a Sun too small to see
    private final Drawable tapRing; // Ring drawn around a tapped moon

    // Initialize MarkerView with default context
    private static final int PANEL_RECT_FIELDS = 6; // Numbers per rectangle in the renderer's panel list
    private final Path clipPath = new Path(); // Panels and buttons that hide the markers behind them

    public MarkerView(Context context) {
        this(context, null);
    }

    // Initialize MarkerView with context and attribute set
    public MarkerView(Context context, AttributeSet attrs) {
        super(context, attrs);
        density = getResources().getDisplayMetrics().density;

        // White hollow ring
        ringPaint.setStyle(Paint.Style.STROKE);
        ringPaint.setStrokeWidth(RING_STROKE_DP * density);
        ringPaint.setColor(Color.WHITE);

        // Bold white name with the same shadow as the other labels
        labelPaint.setColor(Color.WHITE);
        labelPaint.setTextAlign(Paint.Align.CENTER);
        labelPaint.setTypeface(Typeface.DEFAULT_BOLD);
        labelPaint.setTextSize(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_SP, LABEL_SIZE_SP, getResources().getDisplayMetrics()));
        labelPaint.setShadowLayer(2.0f * density, density, density, Color.BLACK);

        // Smaller, dimmer line under a name
        subLabelPaint.setColor(0xB3FFFFFF);
        subLabelPaint.setTextAlign(Paint.Align.CENTER);
        subLabelPaint.setTextSize(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_SP, SUB_LABEL_SIZE_SP, getResources().getDisplayMetrics()));
        subLabelPaint.setShadowLayer(2.0f * density, density, density, Color.BLACK);

        // Warm glow in the color of the sunlight, centered on the origin and moved with the canvas
        glowPaint.setShader(new RadialGradient(0.0f, 0.0f, SUN_GLOW_RADIUS_DP * density,
                new int[]{0xFFFFE9C0, 0x99FFB45A, 0x00FFB45A}, new float[]{0.0f, 0.25f, 1.0f}, Shader.TileMode.CLAMP));

        // Selection ring of a tapped moon
        tapRing = ContextCompat.getDrawable(context, R.drawable.bg_tap_ring);
        if (tapRing != null) {
            int half = Math.round(TAP_RING_DIAMETER_DP * density / 2.0f);
            tapRing.setBounds(-half, -half, half, half);
        }
    }

    // Set the renderer whose marker data is drawn and start drawing
    public void setRenderer(Renderer renderer) {
        this.renderer = renderer;
        names = new String[Renderer.MARKER_COUNT];
        for (int slot = 0; slot < Renderer.MARKER_COUNT; slot++) {
            if (slot == Renderer.MARKER_BELT) {
                names[slot] = getContext().getString(R.string.asteroid_belt);
            } else if (slot == Renderer.MARKER_COMET) {
                names[slot] = getContext().getString(R.string.comet);
            } else if (slot >= Renderer.MARKER_SITE_FIRST) {
                names[slot] = "";
            } else if (slot >= Renderer.MARKER_MOON_FIRST) {
                names[slot] = renderer.getBodyName(SolarSystemData.MOON_FIRST + slot - Renderer.MARKER_MOON_FIRST);
            } else {
                names[slot] = renderer.getBodyName(slot);
            }
        }
        cometDetail = getContext().getString(R.string.comet_tails);
        invalidate();
    }

    // Set the names of the marked eclipse sites and the line under each of them
    public void setSiteLabels(String[] names, String detail) {
        for (int i = 0; i < siteNames.length; i++) {
            siteNames[i] = i < names.length ? names[i] : "";
        }
        siteDetail = detail;
    }

    // Draw the ring and name of every visible marker, then schedule the next frame
    @Override
    @SuppressWarnings("deprecation") // clipPath with an operation is the only way to cut a shape out below Android 8
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        if (renderer == null) return;

        // Markers are not part of the 3D frame, so keep them out of the panels and buttons that blur it
        float[] panelRects = renderer.getPanelRects();
        if (panelRects.length >= PANEL_RECT_FIELDS) {
            clipPath.reset();
            for (int i = 0; i + PANEL_RECT_FIELDS <= panelRects.length; i += PANEL_RECT_FIELDS) {
                if (panelRects[i + 5] <= 0.0f) continue;
                clipPath.addRoundRect(panelRects[i], panelRects[i + 1], panelRects[i + 2], panelRects[i + 3],
                        panelRects[i + 4], panelRects[i + 4], Path.Direction.CW);
            }
            canvas.clipPath(clipPath, Region.Op.DIFFERENCE);
        }

        float[] markers = renderer.getMarkers();
        boolean showLabels = renderer.isLabelsVisible();
        int highlighted = Math.round(markers[Renderer.MARKER_COUNT * 4]);
        float ringRadius = RING_DIAMETER_DP * density / 2.0f;
        float maxBodyRadius = Math.min(getWidth(), getHeight()) * MAX_BODY_SCREEN_FRACTION;
        for (int slot = 0; slot < Renderer.MARKER_COUNT; slot++) {
            int base = slot * 4;
            if (markers[base + 3] == 0.0f) continue;

            float x = markers[base];
            float y = markers[base + 1];
            float bodyRadius = markers[base + 2];
            if (x < 0 || x > getWidth() || y < 0 || y > getHeight() || bodyRadius > maxBodyRadius) continue;

            if (slot == SolarSystemData.SUN && bodyRadius < ringRadius) {
                // A Sun too small to see is drawn as a glow without a name
                canvas.save();
                canvas.translate(x, y);
                canvas.drawCircle(0.0f, 0.0f, SUN_GLOW_RADIUS_DP * density, glowPaint);
                canvas.restore();
                continue;
            }

            // A tapped moon gets a selection ring until the camera arrives
            if (slot == highlighted && tapRing != null) {
                canvas.save();
                canvas.translate(x, y);
                tapRing.draw(canvas);
                canvas.restore();
            }

            // The belt and comet only get a name, small bodies get the ring, larger bodies are visible themselves and only get the name
            boolean nameOnly = slot == Renderer.MARKER_BELT || slot == Renderer.MARKER_COMET;
            float edge = nameOnly ? 0.0f : Math.max(ringRadius, bodyRadius);
            if (!nameOnly && bodyRadius < ringRadius) {
                canvas.drawCircle(x, y, ringRadius, ringPaint);
            }
            if (!showLabels) continue;

            float labelY = nameOnly && slot == Renderer.MARKER_BELT ? y
                    : y + edge + LABEL_GAP_DP * density + labelPaint.getTextSize();
            boolean isSite = slot >= Renderer.MARKER_SITE_FIRST;
            String name = isSite ? siteNames[slot - Renderer.MARKER_SITE_FIRST] : names[slot];
            if (name == null || (isSite && name.isEmpty())) continue;
            canvas.drawText(name, x, labelY, labelPaint);
            String detail = slot == Renderer.MARKER_COMET ? cometDetail : isSite ? siteDetail : null;
            if (detail != null) {
                canvas.drawText(detail, x, labelY + subLabelPaint.getTextSize() + 2.0f * density, subLabelPaint);
            }
        }
        postInvalidateOnAnimation();
    }
}
