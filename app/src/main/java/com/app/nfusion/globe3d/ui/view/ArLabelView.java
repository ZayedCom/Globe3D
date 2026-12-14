package com.app.nfusion.globe3d.ui.view;

import com.app.nfusion.globe3d.render.ar.ArRenderer;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.View;

import androidx.annotation.NonNull;

// Overlay that draws the names of the planets of the AR solar system
public class ArLabelView extends View {

    // Static constants
    private static final float LABEL_SIZE_SP = 13.0f; // Text size of the names

    // Private instance variables
    private ArRenderer renderer; // Renderer that publishes the label positions of each frame
    private String[] names; // Name of every planet in drawing order
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG); // Paint for the names

    // Initialize ArLabelView with default context
    public ArLabelView(Context context) {
        this(context, null);
    }

    // Initialize ArLabelView with context and attribute set
    public ArLabelView(Context context, AttributeSet attrs) {
        super(context, attrs);
        float density = getResources().getDisplayMetrics().density;
        labelPaint.setColor(Color.WHITE);
        labelPaint.setTextAlign(Paint.Align.CENTER);
        labelPaint.setTypeface(Typeface.DEFAULT_BOLD);
        labelPaint.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, LABEL_SIZE_SP, getResources().getDisplayMetrics()));
        labelPaint.setShadowLayer(2.0f * density, density, density, Color.BLACK);
    }

    // Set the renderer whose label positions are drawn and the planet names
    public void setRenderer(ArRenderer renderer, String[] names) {
        this.renderer = renderer;
        this.names = names;
        invalidate();
    }

    // Draw the name of every planet that is on screen, then schedule the next frame
    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        if (renderer == null) return;

        float[] labels = renderer.getLabels();
        for (int i = 0; i < names.length; i++) {
            if (labels[i * 3 + 2] != 0.0f) {
                canvas.drawText(names[i], labels[i * 3], labels[i * 3 + 1], labelPaint);
            }
        }
        postInvalidateOnAnimation();
    }
}
