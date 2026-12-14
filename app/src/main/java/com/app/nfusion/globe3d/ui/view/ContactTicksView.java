package com.app.nfusion.globe3d.ui.view;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.View;

import androidx.annotation.NonNull;

// Row of labels (C1 to C4) placed under a slider at the fractions where the contacts of an eclipse happen
public class ContactTicksView extends View {

    // Static constants
    private static final float LABEL_SIZE_SP = 12.0f; // Text size of the labels
    private static final float TRACK_INSET_DP = 12.0f; // Space between the view edge and the start of the slider track
    private static final float MIN_GAP_DP = 14.0f; // Smallest space between two labels

    // Private instance variables
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG); // Paint for the labels
    private float[] fractions = new float[0]; // Position of every label along the track (0 to 1)
    private String[] labels = new String[0]; // Text of every label
    private float[] positions = new float[0]; // Drawn x position of every label after pushing close labels apart

    // Initialize ContactTicksView with default context
    public ContactTicksView(Context context) {
        this(context, null);
    }

    // Initialize ContactTicksView with context and attribute set
    public ContactTicksView(Context context, AttributeSet attrs) {
        super(context, attrs);
        paint.setColor(0xB3FFFFFF);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, LABEL_SIZE_SP, getResources().getDisplayMetrics()));
    }

    // Set the labels and where along the track they are drawn
    public void setTicks(float[] fractions, String[] labels) {
        this.fractions = fractions;
        this.labels = labels;
        this.positions = new float[labels.length];
        invalidate();
    }

    // Draw every label under its position on the track
    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        float inset = TRACK_INSET_DP * getResources().getDisplayMetrics().density;
        float trackWidth = getWidth() - 2.0f * inset;
        float baseline = getHeight() - paint.descent();

        // Labels of contacts that are close in time (C2 and C3) are pushed apart so they stay readable
        for (int i = 0; i < labels.length; i++) {
            positions[i] = inset + fractions[i] * trackWidth;
        }
        float minimumGap = paint.measureText("C0") + MIN_GAP_DP * getResources().getDisplayMetrics().density;
        for (int i = 1; i < labels.length; i++) {
            float overlap = minimumGap - (positions[i] - positions[i - 1]);
            if (overlap > 0.0f) {
                positions[i - 1] -= overlap / 2.0f;
                positions[i] += overlap / 2.0f;
            }
        }
        for (int i = 0; i < labels.length; i++) {
            canvas.drawText(labels[i], positions[i], baseline, paint);
        }
    }
}
