package com.example.swatchtag;

import android.view.View;
import android.view.ViewGroup;
import androidx.annotation.NonNull;
import androidx.viewpager2.widget.ViewPager2;

public class StripeTiltTransformer implements ViewPager2.PageTransformer {

    @Override
    public void transformPage(@NonNull View page, float position) {
        float density = page.getResources().getDisplayMetrics().density;
        // 이전(4500f)과 직전(3600f)의 정중앙 카메라 원근 거리
        page.setCameraDistance(4050f * density);

        float absPos = Math.abs(position);

        if (absPos >= 2.2f) {
            page.setAlpha(0f);
            return;
        }

        float pageW = page.getWidth() > 0 ? page.getWidth() : (170f * density);
        page.setPivotX(pageW * 0.5f);
        page.setPivotY(63f * density);

        float clampedPos = Math.max(-1.25f, Math.min(1.25f, position));

        // 1. 행 간 비틀림 방지를 위해 X축 회전은 0으로 고정
        page.setRotationX(0f);

        // 2. 아치 접선 기울기: 이전(12도)과 직전(20도)의 정중앙인 ±16도
        page.setRotation(clampedPos * 16f);

        // 3. 3D Y축 원근 회전: 이전(-32도)과 직전(-40도)의 정중앙인 ±36도
        page.setRotationY(clampedPos * -36f);

        // 4. 아치 상하 깊이감: 이전(13dp)과 직전(32dp)의 정중앙 타협점인 22dp 낙차
        float archCurve = (float) Math.pow(Math.min(1.25f, absPos), 1.6f);
        float arcDropY = (-2f + (archCurve * 22f)) * density;
        page.setTranslationY(arcDropY);

        // 5. 스케일: 이전(0.82)과 직전(0.80)의 중간인 0.81
        float scale = 1.0f - (Math.min(1f, absPos) * 0.19f);
        page.setScaleX(scale);
        page.setScaleY(scale);

        // 6. 수평 간격: 이전(0.25)과 직전(0.28)의 중간인 0.265
        float horizontalPull = -position * (pageW * 0.265f);
        page.setTranslationX(horizontalPull);

        // 7. 레이어 우선순위 및 투명도
        page.setTranslationZ((1f - absPos) * 13f);
        page.setAlpha(1.0f - (Math.min(1f, absPos) * 0.33f));

        // 8. 프리베이킹 고속 블러 유지 & 중앙 카드만 하단 라벨 노출
        if (page instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) page;
            if (group.getChildCount() >= 2) {
                View swatchChild = group.getChildAt(0);
                View labelChild = group.getChildAt(1);

                if (swatchChild instanceof PinkingSwatchView) {
                    PinkingSwatchView swatch = (PinkingSwatchView) swatchChild;
                    float blurStrength = (float) Math.pow(Math.min(1f, absPos), 0.75);
                    swatch.setFocusBlur(blurStrength);
                }

                labelChild.setAlpha(Math.max(0f, 1.0f - (absPos * 2.5f)));
            }
        }
    }
}