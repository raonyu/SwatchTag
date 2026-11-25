package com.example.swatchtag;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.CornerPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public class SplashPhysicsView extends View {

    private static final int SHAPE_SQUIRCLE = 0;       // 1. 둥근 모서리 정사각형 (1.5배)
    private static final int SHAPE_CIRCLE = 1;         // 2. 둥근 원 (1.25배)
    private static final int SHAPE_PINKING_CIRCLE = 2; // 3. 부드러운 핑킹 가위 원 (2개, 1.25배)
    private static final int SHAPE_FLOWER_CIRCLE = 3;  // 4. 꽃잎 모양 원 (1.25배)
    private static final int SHAPE_QUARTER_CIRCLE = 4; // 5. 1/4원 (아담한 크기)
    private static final int SHAPE_WORD_BLOCK = 5;     // 6. 'SWATCH', 'TAG' 48sp Bold 물리 블록

    // 메인 화면과 동일한 #FAF9F6 배경색 적용
    private static final int BG_MAIN  = Color.parseColor("#FAF9F6");
    private static final int COL_NAVY = Color.parseColor("#384289");
    private static final int COL_LIME = Color.parseColor("#CDD325");
    private static final int COL_PINK = Color.parseColor("#DA5380");
    private static final int COL_INK  = Color.parseColor("#111111");

    private static class PhysicsBody {
        int shapeType;
        float x, y;
        float vx, vy;
        float radius;
        float halfSeg;
        float angle;
        float angularVel;
        float mass;
        int color;
        String wordText;
        boolean hasEnteredScreen = false;
        Path shapePath;

        PhysicsBody(int shapeType, float x, float y, float radius, int color, float startAngle) {
            this.shapeType = shapeType;
            this.x = x;
            this.y = y;
            this.radius = radius;
            this.halfSeg = 0f;
            this.color = color;
            this.angle = startAngle;
            this.mass = radius * radius * 0.025f;
            buildShapeGeometry();
        }

        PhysicsBody(String wordText, float x, float y, float wordWidth, float wordHeight, int color, float startAngle) {
            this.shapeType = SHAPE_WORD_BLOCK;
            this.wordText = wordText;
            this.x = x;
            this.y = y;
            this.radius = wordHeight * 0.52f;
            this.halfSeg = Math.max(0f, (wordWidth - wordHeight) * 0.48f);
            this.color = color;
            this.angle = startAngle;
            this.mass = wordWidth * wordHeight * 0.022f;
        }

        private void buildShapeGeometry() {
            shapePath = new Path();

            if (shapeType == SHAPE_SQUIRCLE) {
                float halfSide = radius * 0.88f;
                float cornerRadius = radius * 0.34f;
                RectF rect = new RectF(-halfSide, -halfSide, halfSide, halfSide);
                shapePath.addRoundRect(rect, cornerRadius, cornerRadius, Path.Direction.CW);

            } else if (shapeType == SHAPE_CIRCLE) {
                shapePath.addCircle(0, 0, radius, Path.Direction.CW);

            } else if (shapeType == SHAPE_PINKING_CIRCLE) {
                int teeth = 28;
                int totalPoints = teeth * 2;
                float outerR = radius * 1.0f;
                float innerR = radius * 0.915f;
                for (int i = 0; i < totalPoints; i++) {
                    float r = (i % 2 == 0) ? outerR : innerR;
                    double theta = (Math.PI * 2.0 * i) / totalPoints;
                    float px = (float) (Math.cos(theta) * r);
                    float py = (float) (Math.sin(theta) * r);
                    if (i == 0) shapePath.moveTo(px, py);
                    else shapePath.lineTo(px, py);
                }
                shapePath.close();

            } else if (shapeType == SHAPE_FLOWER_CIRCLE) {
                int petals = 12;
                float ringR = radius * 0.70f;
                float lobeR = radius * 0.31f;
                shapePath.addCircle(0, 0, radius * 0.84f, Path.Direction.CW);

                Path lobePath = new Path();
                for (int i = 0; i < petals; i++) {
                    double theta = (Math.PI * 2.0 * i) / petals;
                    float cx = (float) (Math.cos(theta) * ringR);
                    float cy = (float) (Math.sin(theta) * ringR);
                    lobePath.reset();
                    lobePath.addCircle(cx, cy, lobeR, Path.Direction.CW);
                    shapePath.op(lobePath, Path.Op.UNION);
                }

            } else if (shapeType == SHAPE_QUARTER_CIRCLE) {
                float wedgeR = radius * 1.42f;
                float cx = -wedgeR * 0.42f;
                float cy = -wedgeR * 0.42f;
                RectF arcRect = new RectF(cx - wedgeR, cy - wedgeR, cx + wedgeR, cy + wedgeR);
                shapePath.moveTo(cx, cy);
                shapePath.lineTo(cx + wedgeR, cy);
                shapePath.arcTo(arcRect, 0f, 90f, false);
                shapePath.close();
            }
        }
    }

    private final List<PhysicsBody> bodies = new ArrayList<>();
    private final Paint shapePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pinkingPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint wordPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private VelocityTracker velocityTracker;
    private PhysicsBody grabbedBody = null;
    private boolean touchedAnyShape = false;
    private boolean isExiting = false;
    private float downX, downY;
    private float lastTouchX, lastTouchY;
    private boolean initialized = false;
    private float density = 1f;

    private final Runnable onEmptySpaceTap;

    public SplashPhysicsView(Context context, Typeface zoomFont, Runnable onEmptySpaceTap) {
        super(context);
        this.onEmptySpaceTap = onEmptySpaceTap;
        this.density = getResources().getDisplayMetrics().density;
        float scaledDensity = getResources().getDisplayMetrics().scaledDensity;

        setBackgroundColor(BG_MAIN);

        shapePaint.setStyle(Paint.Style.FILL);

        pinkingPaint.setStyle(Paint.Style.FILL);
        pinkingPaint.setPathEffect(new CornerPathEffect(3.0f * density));

        wordPaint.setColor(COL_INK);
        wordPaint.setTextAlign(Paint.Align.CENTER);
        wordPaint.setTextSize(48f * scaledDensity);
        if (zoomFont != null) {
            wordPaint.setTypeface(Typeface.create(zoomFont, Typeface.BOLD));
        } else {
            wordPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        }
        wordPaint.setFakeBoldText(true);
    }

    public void triggerExitScatter() {
        isExiting = true;
        float centerX = getWidth() * 0.5f;
        float centerY = getHeight() * 0.55f;
        for (PhysicsBody b : bodies) {
            float dx = b.x - centerX;
            float dy = b.y - centerY;
            float dist = Math.max(40f, (float) Math.hypot(dx, dy));
            b.vx += (dx / dist) * 14f * density;
            b.vy += (dy / dist) * 10f * density - 4f * density;
        }
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (!initialized && w > 0 && h > 0) {
            initialized = true;
            spawnHeavyObjects(w, h);
        }
    }

    private void spawnHeavyObjects(int w, int h) {
        bodies.clear();
        Random rnd = new Random();

        float baseRadius = w * 0.18f;
        float mainRadius = baseRadius * 1.25f;     // 1.25배
        float squircleRadius = baseRadius * 1.50f; // 1.50배
        float quarterRadius = w * 0.135f;          // 1/4원

        float wordHeight = 45f * density;
        float swatchWidth = wordPaint.measureText("SWATCH") + 10f * density;
        float tagWidth = wordPaint.measureText("TAG") + 10f * density;

        bodies.add(new PhysicsBody(
                SHAPE_CIRCLE, w * 0.26f, -mainRadius * 0.6f,
                mainRadius, COL_LIME, 0f
        ));

        bodies.add(new PhysicsBody(
                SHAPE_PINKING_CIRCLE, w * 0.72f, -mainRadius * 1.9f,
                mainRadius, COL_PINK, 8f
        ));

        bodies.add(new PhysicsBody(
                "TAG", w * 0.66f, -mainRadius * 3.0f,
                tagWidth, wordHeight, COL_INK, -5f
        ));

        bodies.add(new PhysicsBody(
                SHAPE_PINKING_CIRCLE, w * 0.26f, -mainRadius * 4.1f,
                mainRadius, COL_NAVY, -10f
        ));

        bodies.add(new PhysicsBody(
                SHAPE_FLOWER_CIRCLE, w * 0.66f, -mainRadius * 5.4f,
                mainRadius, COL_PINK, 12f
        ));

        bodies.add(new PhysicsBody(
                "SWATCH", w * 0.35f, -mainRadius * 6.5f,
                swatchWidth, wordHeight, COL_INK, 4f
        ));

        bodies.add(new PhysicsBody(
                SHAPE_QUARTER_CIRCLE, w * 0.18f, -mainRadius * 7.5f,
                quarterRadius, COL_LIME, -20f
        ));

        bodies.add(new PhysicsBody(
                SHAPE_SQUIRCLE, w * 0.68f, -mainRadius * 8.8f,
                squircleRadius, COL_NAVY, 24f
        ));

        for (PhysicsBody b : bodies) {
            b.vx = (rnd.nextFloat() - 0.5f) * 2.5f * density;
            b.vy = (3.5f + rnd.nextFloat() * 2.0f) * density;
            b.angularVel = (rnd.nextFloat() - 0.5f) * 0.45f;
        }
    }

    private void stepPhysics(int w, int h) {
        final int subSteps = 6;
        final float gravity = (0.92f * density) / subSteps;
        final float restitution = 0.42f;
        final float surfaceFriction = 0.88f;
        final float floorY = h - 6f * density;

        for (int step = 0; step < subSteps; step++) {
            for (int i = 0; i < bodies.size(); i++) {
                PhysicsBody b = bodies.get(i);
                if (b == grabbedBody) continue;

                b.vy += gravity;
                b.x += b.vx / subSteps;
                b.y += b.vy / subSteps;
                b.angle += b.angularVel / subSteps;

                b.vx *= 0.997f;
                b.angularVel *= 0.965f;
                b.angularVel = Math.max(-1.8f, Math.min(1.8f, b.angularVel));

                float extent = b.halfSeg + b.radius;
                if (b.y - extent > 0) {
                    b.hasEnteredScreen = true;
                }

                if (isExiting) continue;

                double rad = Math.toRadians(b.angle);
                float cos = (float) Math.cos(rad);
                float sin = (float) Math.sin(rad);

                float x1 = b.x - cos * b.halfSeg;
                float y1 = b.y - sin * b.halfSeg;
                float x2 = b.x + cos * b.halfSeg;
                float y2 = b.y + sin * b.halfSeg;

                float minX = Math.min(x1, x2) - b.radius;
                if (minX < 0) {
                    b.x -= minX;
                    b.vx = Math.abs(b.vx) * restitution;
                    b.angularVel *= 0.7f;
                }

                float maxX = Math.max(x1, x2) + b.radius;
                if (maxX > w) {
                    b.x -= (maxX - w);
                    b.vx = -Math.abs(b.vx) * restitution;
                    b.angularVel *= 0.7f;
                }

                float minY = Math.min(y1, y2) - b.radius;
                if (b.hasEnteredScreen && minY < 0) {
                    b.y -= minY;
                    b.vy = Math.abs(b.vy) * restitution;
                }

                float maxY = Math.max(y1, y2) + b.radius;
                if (maxY > floorY) {
                    b.y -= (maxY - floorY);
                    if (Math.abs(b.vy) > 1.8f * density) {
                        b.vy = -Math.abs(b.vy) * restitution;
                    } else {
                        b.vy = 0f;
                    }
                    b.vx *= surfaceFriction;
                    b.angularVel *= 0.75f;

                    if (b.halfSeg > 0f) {
                        b.angularVel -= (y2 - y1) * 0.008f;
                    } else {
                        b.angularVel += (b.vx / b.radius) * 1.2f;
                    }
                }
            }

            for (int i = 0; i < bodies.size(); i++) {
                PhysicsBody a = bodies.get(i);
                for (int j = i + 1; j < bodies.size(); j++) {
                    PhysicsBody b = bodies.get(j);
                    resolveCapsuleCollision(a, b, restitution);
                }
            }
        }
    }

    private void resolveCapsuleCollision(PhysicsBody a, PhysicsBody b, float restitution) {
        double radA = Math.toRadians(a.angle);
        float ax1 = a.x - (float) Math.cos(radA) * a.halfSeg;
        float ay1 = a.y - (float) Math.sin(radA) * a.halfSeg;
        float ax2 = a.x + (float) Math.cos(radA) * a.halfSeg;
        float ay2 = a.y + (float) Math.sin(radA) * a.halfSeg;

        double radB = Math.toRadians(b.angle);
        float bx1 = b.x - (float) Math.cos(radB) * b.halfSeg;
        float by1 = b.y - (float) Math.sin(radB) * b.halfSeg;
        float bx2 = b.x + (float) Math.cos(radB) * b.halfSeg;
        float by2 = b.y + (float) Math.sin(radB) * b.halfSeg;

        float[] ptA = closestPointOnSegment(ax1, ay1, ax2, ay2, b.x, b.y);
        float[] ptB = closestPointOnSegment(bx1, by1, bx2, by2, ptA[0], ptA[1]);
        ptA = closestPointOnSegment(ax1, ay1, ax2, ay2, ptB[0], ptB[1]);

        float dx = ptB[0] - ptA[0];
        float dy = ptB[1] - ptA[1];
        float distSq = dx * dx + dy * dy;
        float minDist = (a.radius + b.radius) * 0.93f;

        if (distSq > 0.0001f && distSq < minDist * minDist) {
            float dist = (float) Math.sqrt(distSq);
            float nx = dx / dist;
            float ny = dy / dist;
            float overlap = minDist - dist;

            if (a == grabbedBody) {
                b.x += nx * overlap;
                b.y += ny * overlap;
            } else if (b == grabbedBody) {
                a.x -= nx * overlap;
                a.y -= ny * overlap;
            } else {
                float totalMass = a.mass + b.mass;
                a.x -= nx * overlap * (b.mass / totalMass);
                a.y -= ny * overlap * (b.mass / totalMass);
                b.x += nx * overlap * (a.mass / totalMass);
                b.y += ny * overlap * (a.mass / totalMass);
            }

            float rvx = b.vx - a.vx;
            float rvy = b.vy - a.vy;
            float velAlongNormal = rvx * nx + rvy * ny;

            if (velAlongNormal < 0) {
                float impulse = -(1f + restitution) * velAlongNormal;
                impulse /= (1f / a.mass + 1f / b.mass);

                float ix = impulse * nx;
                float iy = impulse * ny;

                if (a != grabbedBody) {
                    a.vx -= ix / a.mass;
                    a.vy -= iy / a.mass;
                    a.angularVel -= (nx * rvy - ny * rvx) * 0.008f;
                    a.angularVel *= 0.88f;
                }
                if (b != grabbedBody) {
                    b.vx += ix / b.mass;
                    b.vy += iy / b.mass;
                    b.angularVel += (nx * rvy - ny * rvx) * 0.008f;
                    b.angularVel *= 0.88f;
                }
            }
        }
    }

    private float[] closestPointOnSegment(float x1, float y1, float x2, float y2, float px, float py) {
        float dx = x2 - x1;
        float dy = y2 - y1;
        float lenSq = dx * dx + dy * dy;
        if (lenSq < 0.0001f) return new float[]{x1, y1};
        float t = ((px - x1) * dx + (py - y1) * dy) / lenSq;
        t = Math.max(0f, Math.min(1f, t));
        return new float[]{x1 + t * dx, y1 + t * dy};
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        stepPhysics(w, h);

        Paint.FontMetrics fm = wordPaint.getFontMetrics();
        float textCenterOffset = -(fm.ascent + fm.descent) * 0.5f;

        for (PhysicsBody b : bodies) {
            canvas.save();
            canvas.translate(b.x, b.y);
            canvas.rotate(b.angle);

            if (b.shapeType == SHAPE_WORD_BLOCK) {
                wordPaint.setColor(b.color);
                canvas.drawText(b.wordText, 0, textCenterOffset, wordPaint);
            } else if (b.shapeType == SHAPE_PINKING_CIRCLE || b.shapeType == SHAPE_QUARTER_CIRCLE) {
                pinkingPaint.setColor(b.color);
                canvas.drawPath(b.shapePath, pinkingPaint);
            } else {
                shapePaint.setColor(b.color);
                canvas.drawPath(b.shapePath, shapePaint);
            }

            canvas.restore();
        }

        postInvalidateOnAnimation();
    }

    private PhysicsBody findBodyAt(float tx, float ty) {
        for (int i = bodies.size() - 1; i >= 0; i--) {
            PhysicsBody b = bodies.get(i);
            double rad = Math.toRadians(b.angle);
            float x1 = b.x - (float) Math.cos(rad) * b.halfSeg;
            float y1 = b.y - (float) Math.sin(rad) * b.halfSeg;
            float x2 = b.x + (float) Math.cos(rad) * b.halfSeg;
            float y2 = b.y + (float) Math.sin(rad) * b.halfSeg;

            float[] closest = closestPointOnSegment(x1, y1, x2, y2, tx, ty);
            float dx = tx - closest[0];
            float dy = ty - closest[1];
            if (dx * dx + dy * dy <= b.radius * b.radius * 1.15f) {
                return b;
            }
        }
        return null;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (isExiting) return true;
        float tx = event.getX();
        float ty = event.getY();

        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = tx;
                downY = ty;
                lastTouchX = tx;
                lastTouchY = ty;

                if (velocityTracker == null) velocityTracker = VelocityTracker.obtain();
                else velocityTracker.clear();
                velocityTracker.addMovement(event);

                grabbedBody = findBodyAt(tx, ty);
                touchedAnyShape = (grabbedBody != null);

                if (grabbedBody != null) {
                    grabbedBody.vx = 0f;
                    grabbedBody.vy = 0f;
                    grabbedBody.angularVel *= 0.3f;
                }
                return true;

            case MotionEvent.ACTION_MOVE:
                if (velocityTracker != null) velocityTracker.addMovement(event);
                float moveDx = tx - lastTouchX;
                float moveDy = ty - lastTouchY;

                if (grabbedBody != null) {
                    grabbedBody.x = tx;
                    grabbedBody.y = ty;
                    grabbedBody.vx = moveDx * 0.75f;
                    grabbedBody.vy = moveDy * 0.75f;
                    grabbedBody.angularVel = Math.max(-1.2f, Math.min(1.2f, moveDx * 0.04f));
                } else {
                    PhysicsBody hit = findBodyAt(tx, ty);
                    if (hit != null) {
                        touchedAnyShape = true;
                        hit.vx += moveDx * 0.95f;
                        hit.vy += moveDy * 0.95f - (2.5f * density);
                        hit.angularVel += Math.max(-1.0f, Math.min(1.0f, moveDx * 0.03f));
                    }
                }

                lastTouchX = tx;
                lastTouchY = ty;
                return true;

            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (velocityTracker != null) {
                    velocityTracker.addMovement(event);
                    velocityTracker.computeCurrentVelocity(16);
                }

                if (grabbedBody != null && velocityTracker != null) {
                    grabbedBody.vx = velocityTracker.getXVelocity() * 0.95f;
                    grabbedBody.vy = velocityTracker.getYVelocity() * 0.95f;
                    grabbedBody.angularVel = Math.max(-1.5f, Math.min(1.5f, grabbedBody.vx * 0.03f));
                    grabbedBody = null;
                } else if (!touchedAnyShape) {
                    float totalMove = (float) Math.hypot(tx - downX, ty - downY);
                    if (totalMove < 24f * density && onEmptySpaceTap != null) {
                        onEmptySpaceTap.run();
                    }
                }

                if (velocityTracker != null) {
                    velocityTracker.recycle();
                    velocityTracker = null;
                }
                return true;
        }
        return super.onTouchEvent(event);
    }
}