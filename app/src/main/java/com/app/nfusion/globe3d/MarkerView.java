package com.app.nfusion.globe3d;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.View;

import androidx.annotation.NonNull;

// Overlay that draws a hollow ring and the name over every body that is too small to see in real scale
public class MarkerView extends View {

    // Static constants
    private static final float RING_DIAMETER_DP = 8.0f; // Diameter of the ring marker
    private static final float RING_STROKE_DP = 1.5f; // Stroke width of the ring marker
    private static final float LABEL_SIZE_SP = 13.0f; // Text size of the body names
    private static final float LABEL_GAP_DP = 6.0f; // Gap between the ring or body edge and the name
    private static final float MAX_BODY_SCREEN_FRACTION = 0.4f; // Bodies larger than this fraction of the screen get no label
    private static final float SUN_GLOW_RADIUS_DP = 28.0f; // Radius of the Sun glow

    // Private instance variables
    private Renderer renderer; // Renderer that publishes the marker data of each frame
    private String[] names; // Display name of every body
    private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG); // Paint for the ring markers
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG); // Paint for the body names
    private final float density; // Screen density used to convert dp to pixels
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG); // Paint for the glow that stands in for a Sun too small to see

    // Initialize MarkerView with default context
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

        // Warm glow in the color of the sunlight, centered on the origin and moved with the canvas
        glowPaint.setShader(new RadialGradient(0.0f, 0.0f, SUN_GLOW_RADIUS_DP * density,
                new int[]{0xFFFFE9C0, 0x99FFB45A, 0x00FFB45A}, new float[]{0.0f, 0.25f, 1.0f}, Shader.TileMode.CLAMP));
    }

    // Set the renderer whose marker data is drawn and start drawing
    public void setRenderer(Renderer renderer) {
        this.renderer = renderer;
        names = new String[SolarSystemData.BODY_COUNT];
        for (int body = 0; body < SolarSystemData.BODY_COUNT; body++) {
            names[body] = renderer.getBodyName(body);
        }
        invalidate();
    }

    // Draw the ring and name of every visible body, then schedule the next frame
    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        if (renderer == null) return;

        float[] markers = renderer.getMarkers();
        float ringRadius = RING_DIAMETER_DP * density / 2.0f;
        float maxBodyRadius = Math.min(getWidth(), getHeight()) * MAX_BODY_SCREEN_FRACTION;
        for (int body = 0; body < SolarSystemData.BODY_COUNT; body++) {
            int base = body * 4;
            if (markers[base + 3] == 0.0f) continue;

            float x = markers[base];
            float y = markers[base + 1];
            float bodyRadius = markers[base + 2];
            if (x < 0 || x > getWidth() || y < 0 || y > getHeight() || bodyRadius > maxBodyRadius) continue;

            // Bodies smaller than the ring get the ring, larger bodies are visible themselves and only get the name
            if (body == SolarSystemData.SUN && bodyRadius < ringRadius) {
                // A Sun too small to see is drawn as a glow without a name
                canvas.save();
                canvas.translate(x, y);
                canvas.drawCircle(0.0f, 0.0f, SUN_GLOW_RADIUS_DP * density, glowPaint);
                canvas.restore();
                continue;
            }
            float edge = Math.max(ringRadius, bodyRadius);
            if (bodyRadius < ringRadius) {
                canvas.drawCircle(x, y, ringRadius, ringPaint);
            }
            canvas.drawText(names[body], x, y + edge + LABEL_GAP_DP * density + labelPaint.getTextSize(), labelPaint);
        }
        postInvalidateOnAnimation();
    }
}
