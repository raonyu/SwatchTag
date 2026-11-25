package com.example.swatchtag;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.util.LruCache;
import androidx.appcompat.widget.AppCompatImageView;

public class PinkingSwatchView extends AppCompatImageView {

    // 선명한 원단 카드와 블러 처리된 원단 카드를 재사용하는 고속 메모리 캐시
    private static final LruCache<String, Bitmap> CARD_BITMAP_CACHE = new LruCache<>(60);

    private final Paint drawPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF dstRect = new RectF();

    private int swatchColor = Color.parseColor("#8FA8B2");
    private float blurRatio = 0f;
    private Bitmap rawTextureBitmap = null;

    private Bitmap cachedSharpCard = null;
    private Bitmap cachedBlurredCard = null;

    public PinkingSwatchView(Context context, AttributeSet attrs) {
        super(context, attrs);
        setScaleType(ScaleType.CENTER_CROP);
    }

    public void setSwatchColor(int color) {
        if (this.swatchColor != color) {
            this.swatchColor = color;
            rebuildCardBitmaps(getWidth(), getHeight());
            invalidate();
        }
    }

    public void setTextureBitmap(Bitmap bmp) {
        if (this.rawTextureBitmap != bmp) {
            this.rawTextureBitmap = bmp;
            rebuildCardBitmaps(getWidth(), getHeight());
            invalidate();
        }
    }

    // 슬라이더 이동 시 비트맵 재생성 없이 투명도 비율만 즉시 변경 (렉 제로)
    public void setFocusBlur(float ratio) {
        float clamped = Math.max(0f, Math.min(1f, ratio));
        if (Math.abs(this.blurRatio - clamped) > 0.01f) {
            this.blurRatio = clamped;
            invalidate();
        }
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        dstRect.set(0, 0, w, h);
        rebuildCardBitmaps(w, h);
    }

    private void rebuildCardBitmaps(int w, int h) {
        if (w <= 0 || h <= 0) return;

        int texId = (rawTextureBitmap != null) ? rawTextureBitmap.hashCode() : 0;
        String sharpKey = "S_" + swatchColor + "_" + texId + "_" + w + "x" + h;
        String blurKey = "B_" + swatchColor + "_" + texId + "_" + w + "x" + h;

        cachedSharpCard = CARD_BITMAP_CACHE.get(sharpKey);
        cachedBlurredCard = CARD_BITMAP_CACHE.get(blurKey);

        if (cachedSharpCard != null && cachedBlurredCard != null) {
            return;
        }

        Path zigzag = createPinkingPath(w, h, 11f);
        Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        fillPaint.setStyle(Paint.Style.FILL);

        if (rawTextureBitmap != null) {
            BitmapShader shader = new BitmapShader(rawTextureBitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            Matrix m = new Matrix();
            m.setScale(w / (float) rawTextureBitmap.getWidth(), h / (float) rawTextureBitmap.getHeight());
            shader.setLocalMatrix(m);
            fillPaint.setShader(shader);
        } else {
            fillPaint.setColor(swatchColor);
        }

        // 1. 중앙 포커스용 선명한 원단 카드 비트맵 구워두기
        if (cachedSharpCard == null) {
            cachedSharpCard = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(cachedSharpCard);

            Paint shadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            shadowPaint.setColor(Color.WHITE);
            shadowPaint.setShadowLayer(4.5f, 0f, 2f, Color.parseColor("#1A000000"));
            c.drawPath(zigzag, shadowPaint);
            c.drawPath(zigzag, fillPaint);

            CARD_BITMAP_CACHE.put(sharpKey, cachedSharpCard);
        }

        // 2. 양옆 비선택 카드용 애플식 가우시안 블러 원단 비트맵 구워두기 (최초 1회만 생성 후 영구 재사용)
        if (cachedBlurredCard == null) {
            Bitmap temp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            Canvas tc = new Canvas(temp);

            float density = getResources().getDisplayMetrics().density;
            Paint blurFillPaint = new Paint(fillPaint);
            blurFillPaint.setMaskFilter(new BlurMaskFilter(6.5f * density, BlurMaskFilter.Blur.NORMAL));
            tc.drawPath(zigzag, blurFillPaint);

            // 다운스케일 후 바이리니어 업스케일을 결합해 내부 텍스처와 외곽선 모두 포근하게 블러 처리
            int smallW = Math.max(16, w / 5);
            int smallH = Math.max(16, h / 5);
            Bitmap downscaled = Bitmap.createScaledBitmap(temp, smallW, smallH, true);
            cachedBlurredCard = Bitmap.createScaledBitmap(downscaled, w, h, true);

            CARD_BITMAP_CACHE.put(blurKey, cachedBlurredCard);
        }
    }

    private Path createPinkingPath(int w, int h, float pad) {
        Path path = new Path();
        float toothSize = 7.5f;
        float toothDepth = 3.5f;

        float left = pad, top = pad, right = w - pad, bottom = h - pad;
        path.moveTo(left, top);

        for (float x = left; x < right; x += toothSize) {
            path.lineTo(Math.min(x + toothSize / 2, right), top + toothDepth);
            path.lineTo(Math.min(x + toothSize, right), top);
        }
        for (float y = top; y < bottom; y += toothSize) {
            path.lineTo(right - toothDepth, Math.min(y + toothSize / 2, bottom));
            path.lineTo(right, Math.min(y + toothSize, bottom));
        }
        for (float x = right; x > left; x -= toothSize) {
            path.lineTo(Math.max(x - toothSize / 2, left), bottom - toothDepth);
            path.lineTo(Math.max(x - toothSize, left), bottom);
        }
        for (float y = bottom; y > top; y -= toothSize) {
            path.lineTo(left + toothDepth, Math.max(y - toothSize / 2, top));
            path.lineTo(left, Math.max(y - toothSize, top));
        }
        path.close();
        return path;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (cachedSharpCard == null || cachedBlurredCard == null) {
            rebuildCardBitmaps(getWidth(), getHeight());
        }
        if (cachedSharpCard == null) return;

        // 오직 캐싱된 비트맵만 그리므로 스와이프 시 지연 시간 0ms 보장
        if (blurRatio <= 0.03f) {
            drawPaint.setAlpha(255);
            canvas.drawBitmap(cachedSharpCard, null, dstRect, drawPaint);
        } else if (blurRatio >= 0.92f) {
            drawPaint.setAlpha(255);
            canvas.drawBitmap(cachedBlurredCard, null, dstRect, drawPaint);
        } else {
            drawPaint.setAlpha((int) ((1f - blurRatio) * 255));
            canvas.drawBitmap(cachedSharpCard, null, dstRect, drawPaint);
            drawPaint.setAlpha((int) (blurRatio * 255));
            canvas.drawBitmap(cachedBlurredCard, null, dstRect, drawPaint);
        }
    }
}