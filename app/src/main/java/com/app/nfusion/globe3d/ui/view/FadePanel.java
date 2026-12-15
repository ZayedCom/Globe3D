package com.app.nfusion.globe3d.ui.view;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.util.AttributeSet;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

// Panel that fades in when it is shown and fades out when it is hidden
// While it fades out it already reports GONE, so the code that reads the visibility sees it as closed
public class FadePanel extends LinearLayout {
    private static final int FADE_DURATION = 180;

    private ValueAnimator fade;
    private boolean hiding = false;
    private boolean laidOutSinceShown = false;
    private long nextFadeMs = 0;

    public FadePanel(Context context) {
        super(context);
    }

    public FadePanel(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
    }

    public FadePanel(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
    }

    // Whether the panel is still drawn, which includes the time it fades out
    public boolean isOnScreen() {
        return super.getVisibility() == VISIBLE;
    }

    // Make the next fade take this long for a full fade, after that the usual time is back
    public void setNextFadeDuration(long milliseconds) {
        nextFadeMs = milliseconds;
    }

    // Whether the panel has been laid out since it was last shown, until then it keeps its old bounds
    public boolean hasSettledLayout() {
        return laidOutSinceShown;
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        super.onLayout(changed, l, t, r, b);
        laidOutSinceShown = true;
    }

    @Override
    public int getVisibility() {
        return hiding ? GONE : super.getVisibility();
    }

    @Override
    public void setVisibility(int visibility) {
        if (visibility == VISIBLE && !isOnScreen()) {
            laidOutSinceShown = false;
        }
        if (!isLaidOut()) {
            cancelFade();
            super.setVisibility(visibility);
            return;
        }
        boolean shown = isOnScreen() && !hiding;
        if (visibility == VISIBLE) {
            if (shown) return;
            // Fade in from where a fade out stopped or from nothing, a panel whose alpha is set elsewhere fades itself
            float from = hiding ? getAlpha() : (getAlpha() == 1.0f ? 0.0f : -1.0f);
            cancelFade();
            super.setVisibility(VISIBLE);
            if (from >= 0.0f) {
                setAlpha(from);
                startFade(from, 1.0f, visibility);
            }
        } else {
            if (hiding) return;
            if (!isOnScreen()) {
                super.setVisibility(visibility);
                return;
            }
            cancelFade();
            hiding = true;
            startFade(getAlpha(), 0.0f, visibility);
        }
    }

    private void startFade(float from, float to, int endVisibility) {
        fade = ValueAnimator.ofFloat(from, to);
        long full = nextFadeMs > 0 ? nextFadeMs : FADE_DURATION;
        nextFadeMs = 0;
        fade.setDuration((long) (full * Math.abs(to - from)) + 40);
        fade.addUpdateListener(animation -> setAlpha((float) animation.getAnimatedValue()));
        fade.addListener(new AnimatorListenerAdapter() {
            private boolean canceled = false;

            @Override
            public void onAnimationCancel(@NonNull Animator animation) {
                canceled = true;
            }

            @Override
            public void onAnimationEnd(@NonNull Animator animation) {
                if (canceled) return;
                fade = null;
                if (to == 0.0f) {
                    hiding = false;
                    setAlpha(1.0f);
                    FadePanel.super.setVisibility(endVisibility);
                } else {
                    setAlpha(1.0f);
                }
            }
        });
        fade.start();
    }

    private void cancelFade() {
        if (fade != null) {
            fade.cancel();
            fade = null;
        }
        hiding = false;
    }
}
