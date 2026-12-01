package com.example.swatchtag;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.TextView;

public class EditorialHeaderView extends FrameLayout {

    public interface OnHeaderScrollListener {
        void onScrollChanged(float scrollPosition);
        void onTabSettled(int activeIndex);
    }

    private static final String[] TITLES = new String[]{
            "SPEC SHEET", "SWATCH BOOK", "FIT STUDIO"
    };

    // 원단 카드 슬라이더와 100% 동일한 무게감을 만드는 460ms 크리티컬 댐핑 스프링 곡선
    public static final PathInterpolator WEIGHTED_SPRING_INTERPOLATOR =
            new PathInterpolator(0.20f, 0.96f, 0.24f, 1.0f);
    public static final int WEIGHTED_SETTLE_DURATION_MS = 460;

    private final TextView[] tabViews = new TextView[TITLES.length];
    private final float[] tabWidths = new float[TITLES.length];
    private final float[] tabLocalX = new float[TITLES.length];
    private View dotIndicator;

    private float density = 1f;
    private float scrollPosition = 0f;
    private float targetDragPosition = 0f;
    private int activeIndex = 0;
    private float stripTotalWidth = 0f;

    private float downX, downY;
    private float startScrollPos;
    private boolean isDragging = false;
    private VelocityTracker velocityTracker;
    private ValueAnimator snapAnimator;
    private OnHeaderScrollListener listener;

    public EditorialHeaderView(Context context) {
        super(context);
        init(context);
    }

    public EditorialHeaderView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    private void init(Context context) {
        density = getResources().getDisplayMetrics().density;
        setClipChildren(false);
        setClipToPadding(false);

        Typeface displayFont;
        try {
            displayFont = Typeface.createFromAsset(context.getAssets(), "fonts/zoom_regular.otf");
        } catch (Exception e) {
            displayFont = Typeface.DEFAULT_BOLD;
        }

        for (int i = 0; i < TITLES.length; i++) {
            TextView tv = new TextView(context);
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
            lp.gravity = Gravity.START | Gravity.CENTER_VERTICAL;
            tv.setLayoutParams(lp);
            tv.setText(TITLES[i]);
            tv.setTypeface(displayFont, Typeface.BOLD);
            tv.setTextColor(Color.parseColor("#111111"));
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 36f);
            tv.setIncludeFontPadding(false);
            tv.setSingleLine(true);
            tv.setMaxLines(1);
            tabViews[i] = tv;
            addView(tv);
        }

        dotIndicator = new View(context);
        int dotSize = (int) (4.5f * density);
        FrameLayout.LayoutParams dotLp = new FrameLayout.LayoutParams(dotSize, dotSize);
        dotLp.gravity = Gravity.BOTTOM | Gravity.START;
        dotLp.bottomMargin = (int) (2f * density);
        dotIndicator.setLayoutParams(dotLp);
        dotIndicator.setBackgroundResource(R.drawable.bg_dot_indicator);
        addView(dotIndicator);

        measureStripGeometry();
    }

    private void measureStripGeometry() {
        float gap = 48f * density;
        float currentX = 0f;

        for (int i = 0; i < tabViews.length; i++) {
            tabViews[i].measure(MeasureSpec.UNSPECIFIED, MeasureSpec.UNSPECIFIED);
            tabWidths[i] = tabViews[i].getMeasuredWidth();
            tabLocalX[i] = currentX;
            currentX += tabWidths[i];
            if (i < tabViews.length - 1) {
                currentX += gap;
            }
        }
        stripTotalWidth = currentX;
    }

    public void setOnHeaderScrollListener(OnHeaderScrollListener listener) {
        this.listener = listener;
    }

    public void setActiveTab(int index, boolean animate) {
        int clamped = Math.max(0, Math.min(TITLES.length - 1, index));
        activeIndex = clamped;
        if (snapAnimator != null && snapAnimator.isRunning()) {
            snapAnimator.cancel();
        }
        if (!animate) {
            scrollPosition = clamped;
            targetDragPosition = clamped;
            updateHeaderPositions();
            if (listener != null) {
                listener.onScrollChanged(scrollPosition);
                listener.onTabSettled(activeIndex);
            }
        } else {
            animateToTab(clamped);
        }
    }

    private float getStripOffsetForPosition(float pos, int screenW) {
        float edgeMargin = 18f * density;

        float stripX0 = edgeMargin;
        float bookCenterInStrip = tabLocalX[1] + (tabWidths[1] * 0.5f);
        float stripX1 = (screenW * 0.5f) - bookCenterInStrip;
        float stripX2 = (screenW - edgeMargin) - stripTotalWidth;

        if (pos <= 1.0f) {
            return stripX0 + (stripX1 - stripX0) * pos;
        } else {
            return stripX1 + (stripX2 - stripX1) * (pos - 1.0f);
        }
    }

    private void updateHeaderPositions() {
        int w = getWidth();
        if (w <= 0) {
            w = getResources().getDisplayMetrics().widthPixels;
        }
        if (stripTotalWidth <= 0f) {
            measureStripGeometry();
        }

        float stripX = getStripOffsetForPosition(scrollPosition, w);

        for (int i = 0; i < tabViews.length; i++) {
            tabViews[i].setTranslationX(stripX + tabLocalX[i]);
        }

        float c0 = tabLocalX[0] + tabWidths[0] * 0.5f;
        float c1 = tabLocalX[1] + tabWidths[1] * 0.5f;
        float c2 = tabLocalX[2] + tabWidths[2] * 0.5f;

        float dotCenterInStrip;
        if (scrollPosition <= 1.0f) {
            float t = Math.max(0f, scrollPosition);
            dotCenterInStrip = c0 + (c1 - c0) * t;
        } else {
            float t = Math.min(1f, scrollPosition - 1.0f);
            dotCenterInStrip = c1 + (c2 - c1) * t;
        }

        float dotHalf = 2.25f * density;
        dotIndicator.setTranslationX(stripX + dotCenterInStrip - dotHalf);
    }

    private void animateToTab(final int targetIndex) {
        if (snapAnimator != null && snapAnimator.isRunning()) {
            snapAnimator.cancel();
        }

        snapAnimator = ValueAnimator.ofFloat(scrollPosition, targetIndex);
        snapAnimator.setDuration(WEIGHTED_SETTLE_DURATION_MS);
        snapAnimator.setInterpolator(WEIGHTED_SPRING_INTERPOLATOR);
        snapAnimator.addUpdateListener(anim -> {
            scrollPosition = (float) anim.getAnimatedValue();
            updateHeaderPositions();
            if (listener != null) {
                listener.onScrollChanged(scrollPosition);
            }
        });
        snapAnimator.start();

        if (listener != null) {
            listener.onTabSettled(targetIndex);
        }
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        measureStripGeometry();
        updateHeaderPositions();
    }

    private void recycleVelocityTrackerSafely() {
        if (velocityTracker != null) {
            velocityTracker.recycle();
            velocityTracker = null;
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        int w = getWidth();
        if (w <= 0) return false;

        // 가볍게 휙휙 넘어가지 않도록 묵직한 드래그 저항 거리(w * 0.58f) 설정
        float weightedDragSpan = w * 0.58f;

        if (velocityTracker == null) {
            velocityTracker = VelocityTracker.obtain();
        }
        velocityTracker.addMovement(event);

        float tx = event.getX();
        float ty = event.getY();

        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (snapAnimator != null && snapAnimator.isRunning()) {
                    snapAnimator.cancel();
                }
                downX = tx;
                downY = ty;
                startScrollPos = scrollPosition;
                targetDragPosition = scrollPosition;
                isDragging = false;
                if (getParent() != null) {
                    getParent().requestDisallowInterceptTouchEvent(true);
                }
                return true;

            case MotionEvent.ACTION_MOVE:
                float dx = tx - downX;
                float dy = ty - downY;
                if (!isDragging && Math.abs(dx) > 5f * density && Math.abs(dx) > Math.abs(dy)) {
                    isDragging = true;
                }
                if (isDragging) {
                    float rawPos = startScrollPos - (dx / weightedDragSpan);
                    if (rawPos < 0f) {
                        rawPos = rawPos * 0.18f;
                    } else if (rawPos > TITLES.length - 1) {
                        float over = rawPos - (TITLES.length - 1);
                        rawPos = (TITLES.length - 1) + over * 0.18f;
                    }
                    targetDragPosition = rawPos;
                    // 손가락 떨림에 맥아리 없이 흔들리지 않도록 물리 관성 보간(Low-pass damping) 적용
                    scrollPosition = scrollPosition + (targetDragPosition - scrollPosition) * 0.72f;
                    updateHeaderPositions();
                    if (listener != null) {
                        listener.onScrollChanged(scrollPosition);
                    }
                }
                return true;

            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                float vx = 0f;
                if (velocityTracker != null) {
                    velocityTracker.computeCurrentVelocity(1000);
                    vx = velocityTracker.getXVelocity();
                }
                recycleVelocityTrackerSafely();

                int targetIndex = activeIndex;
                if (isDragging) {
                    if (Math.abs(vx) > 360f * density) {
                        targetIndex = (vx < 0) ? activeIndex + 1 : activeIndex - 1;
                    } else {
                        targetIndex = Math.round(targetDragPosition);
                    }
                } else {
                    for (int i = 0; i < tabViews.length; i++) {
                        float left = tabViews[i].getTranslationX() - 12f * density;
                        float right = left + tabWidths[i] + 24f * density;
                        if (tx >= left && tx <= right) {
                            targetIndex = i;
                            break;
                        }
                    }
                }

                targetIndex = Math.max(0, Math.min(TITLES.length - 1, targetIndex));
                activeIndex = targetIndex;
                isDragging = false;

                animateToTab(targetIndex);
                return true;
        }
        return super.onTouchEvent(event);
    }
}