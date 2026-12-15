package com.app.nfusion.globe3d.ui.view;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

// Bar graph of recent frame times: one bar per frame, so stutter shows up as tall bright bars
// guidelines mark 60 fps (16.7 ms) and 30 fps (33.3 ms)
public class FrameGraphView extends View {
    private static final float MAX_MS = 50.0f; // Top of the graph (20 fps)
    private static final float SLOW_FRAME_MS = 20.0f; // Slower than this missed a 60 Hz refresh

    private final Paint normalPaint = new Paint();
    private final Paint slowPaint = new Paint();
    private final Paint guidePaint = new Paint();
    private float[] samples = new float[0];
    private int count = 0;

    public FrameGraphView(Context context) {
        this(context, null);
    }

    public FrameGraphView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        float density = getResources().getDisplayMetrics().density;
        normalPaint.setColor(Color.argb(110, 255, 255, 255));
        slowPaint.setColor(Color.WHITE);
        guidePaint.setColor(Color.argb(160, 255, 255, 255));
        guidePaint.setStrokeWidth(Math.max(1f, density * 0.75f));
        setMinimumHeight((int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, 64, getResources().getDisplayMetrics()));
    }

    // Replace the displayed frame times (ms, oldest first) and redraw
    public void setSamples(@NonNull float[] values, int valueCount) {
        samples = values;
        count = valueCount;
        invalidate();
    }

    private float yFor(float ms, float h) {
        return h - Math.min(ms, MAX_MS) / MAX_MS * h;
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        float w = getWidth();
        float h = getHeight();
        if (samples.length == 0) {
            return;
        }
        float barWidth = w / samples.length;
        float firstX = w - count * barWidth; // Newest frame sits at the right edge
        for (int i = 0; i < count; i++) {
            float x = firstX + i * barWidth;
            Paint paint = samples[i] > SLOW_FRAME_MS ? slowPaint : normalPaint;
            canvas.drawRect(x, yFor(samples[i], h), x + Math.max(1f, barWidth - 1f), h, paint);
        }
        canvas.drawLine(0, yFor(16.7f, h), w, yFor(16.7f, h), guidePaint); // 60 fps
        canvas.drawLine(0, yFor(33.3f, h), w, yFor(33.3f, h), guidePaint); // 30 fps
    }
}
