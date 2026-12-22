package com.chatroux.saute;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.Choreographer;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.Random;

public class GameView extends View {
    private static final String PREFERENCES_NAME = "chat_roux_game";
    private static final String RECORD_KEY = "record_meters";

    private static final int STATE_READY = 0;
    private static final int STATE_RUNNING = 1;
    private static final int STATE_PAUSED = 2;
    private static final int STATE_GAME_OVER = 3;

    private static final int TYPE_BUSH = 0;
    private static final int TYPE_PIGEON = 1;

    private static final float CAT_X = 28f;
    private static final float CAT_WIDTH = 42f;
    private static final float CAT_HEIGHT = 36f;
    private static final float GRAVITY = 1450f;
    private static final float JUMP_VELOCITY = -610f;
    private static final float INITIAL_SPEED = 165f;
    private static final float MAX_SPEED = 390f;
    private static final float DP_PER_METER = 30f;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Random random = new Random();
    private final ArrayList<Obstacle> obstacles = new ArrayList<>();
    private final SharedPreferences preferences;

    private float density;
    private float logicalWidth;
    private float logicalHeight;
    private float groundY;
    private float catY;
    private float catVelocityY;
    private boolean catOnGround = true;
    private float distanceMeters;
    private float speed = INITIAL_SPEED;
    private float nextObstacleInMeters = 10f;
    private float animationTime;
    private int recordMeters;
    private int state = STATE_READY;
    private long lastFrameTimeNanos;
    private boolean frameCallbackPosted;

    private final Choreographer.FrameCallback frameCallback = new Choreographer.FrameCallback() {
        @Override
        public void doFrame(long frameTimeNanos) {
            frameCallbackPosted = false;
            if (state != STATE_RUNNING || !isAttachedToWindow()) {
                return;
            }
            if (lastFrameTimeNanos == 0L) {
                lastFrameTimeNanos = frameTimeNanos;
            }
            float deltaSeconds = (frameTimeNanos - lastFrameTimeNanos) / 1000000000f;
            lastFrameTimeNanos = frameTimeNanos;
            if (deltaSeconds < 0f) {
                deltaSeconds = 0f;
            }
            if (deltaSeconds > 0.035f) {
                deltaSeconds = 0.035f;
            }
            updateGame(deltaSeconds);
            invalidate();
            if (state == STATE_RUNNING) {
                scheduleFrame();
            }
        }
    };

    public GameView(Context context) {
        super(context);
        density = getResources().getDisplayMetrics().density;
        preferences = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE);
        recordMeters = preferences.getInt(RECORD_KEY, 0);
        setFocusable(true);
        setClickable(true);
        setContentDescription("Jeu du chat roux qui saute par-dessus les buissons et les pigeons");
    }

    @Override
    protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        super.onSizeChanged(width, height, oldWidth, oldHeight);
        density = getResources().getDisplayMetrics().density;
        logicalWidth = width / density;
        logicalHeight = height / density;
        groundY = logicalHeight - 26f;
        resetGame();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (logicalWidth <= 0f || logicalHeight <= 0f) {
            return;
        }
        canvas.save();
        canvas.scale(density, density);
        drawBackground(canvas);
        for (Obstacle obstacle : obstacles) {
            if (obstacle.type == TYPE_BUSH) {
                drawBush(canvas, obstacle);
            } else {
                drawPigeon(canvas, obstacle);
            }
        }
        drawCat(canvas);
        drawOverlay(canvas);
        drawHud(canvas);
        canvas.restore();
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
            performClick();
            if (state == STATE_READY || state == STATE_GAME_OVER) {
                startGame();
            } else if (state == STATE_PAUSED) {
                resumeGame();
            } else if (state == STATE_RUNNING) {
                jump();
            }
            return true;
        }
        return super.onTouchEvent(event);
    }

    @Override
    public boolean performClick() {
        super.performClick();
        return true;
    }

    @Override
    protected void onDetachedFromWindow() {
        saveRecord();
        cancelFrameCallback();
        super.onDetachedFromWindow();
    }

    public void pauseGame() {
        if (state == STATE_RUNNING) {
            state = STATE_PAUSED;
            lastFrameTimeNanos = 0L;
            saveRecord();
            cancelFrameCallback();
            invalidate();
        }
    }

    private void resetGame() {
        cancelFrameCallback();
        obstacles.clear();
        distanceMeters = 0f;
        speed = INITIAL_SPEED;
        nextObstacleInMeters = 10f;
        catVelocityY = 0f;
        catOnGround = true;
        catY = groundY - CAT_HEIGHT;
        animationTime = 0f;
        lastFrameTimeNanos = 0L;
        state = STATE_READY;
    }

    private void startGame() {
        resetGame();
        state = STATE_RUNNING;
        scheduleFrame();
        invalidate();
    }

    private void resumeGame() {
        state = STATE_RUNNING;
        lastFrameTimeNanos = 0L;
        scheduleFrame();
        invalidate();
    }

    private void jump() {
        if (catOnGround) {
            catVelocityY = JUMP_VELOCITY;
            catOnGround = false;
        }
    }

    private void endGame() {
        state = STATE_GAME_OVER;
        int currentMeters = getCurrentMeters();
        if (currentMeters > recordMeters) {
            recordMeters = currentMeters;
        }
        saveRecord();
        cancelFrameCallback();
        invalidate();
    }

    private void updateGame(float deltaSeconds) {
        animationTime += deltaSeconds;
        float difficulty = getDifficulty();
        speed = INITIAL_SPEED + (MAX_SPEED - INITIAL_SPEED) * difficulty;
        float distanceDelta = speed * deltaSeconds / DP_PER_METER;
        distanceMeters += distanceDelta;
        int currentMeters = getCurrentMeters();
        if (currentMeters > recordMeters) {
            recordMeters = currentMeters;
        }

        float floorY = groundY - CAT_HEIGHT;
        if (!catOnGround) {
            catVelocityY += GRAVITY * deltaSeconds;
            catY += catVelocityY * deltaSeconds;
            if (catY >= floorY) {
                catY = floorY;
                catVelocityY = 0f;
                catOnGround = true;
            }
        } else {
            catY = floorY;
        }

        nextObstacleInMeters -= distanceDelta;
        if (nextObstacleInMeters <= 0f) {
            spawnObstacle();
            scheduleNextObstacle();
        }

        for (int index = obstacles.size() - 1; index >= 0; index--) {
            Obstacle obstacle = obstacles.get(index);
            obstacle.x -= speed * deltaSeconds;
            if (obstacle.type == TYPE_PIGEON) {
                obstacle.phase += deltaSeconds * 5f;
                obstacle.y = obstacle.baseY + (float) Math.sin(obstacle.phase) * 3f;
            }
            if (obstacle.x + obstacle.width < -12f) {
                obstacles.remove(index);
            }
        }

        for (Obstacle obstacle : obstacles) {
            if (collidesWithCat(obstacle)) {
                endGame();
                return;
            }
        }
    }

    private float getDifficulty() {
        return Math.min(1f, distanceMeters / 300f);
    }

    private void scheduleNextObstacle() {
        float difficulty = getDifficulty();
        float minimumGap = 15f - 7f * difficulty;
        float maximumGap = 24f - 11f * difficulty;
        nextObstacleInMeters = minimumGap + random.nextFloat() * (maximumGap - minimumGap);
    }

    private void spawnObstacle() {
        float difficulty = getDifficulty();
        boolean pigeon = distanceMeters >= 20f
                && random.nextFloat() < 0.12f + difficulty * 0.45f;
        if (pigeon) {
            spawnPigeon(difficulty);
        } else {
            spawnBush();
        }
    }

    private void spawnBush() {
        Obstacle obstacle = new Obstacle();
        obstacle.type = TYPE_BUSH;
        obstacle.width = 24f + random.nextFloat() * 12f;
        obstacle.height = 20f + random.nextFloat() * 14f;
        obstacle.x = logicalWidth + 12f;
        obstacle.y = groundY - obstacle.height;
        obstacle.baseY = obstacle.y;
        obstacles.add(obstacle);
    }

    private void spawnPigeon(float difficulty) {
        Obstacle obstacle = new Obstacle();
        obstacle.type = TYPE_PIGEON;
        obstacle.width = 30f;
        obstacle.height = 20f;
        obstacle.x = logicalWidth + 18f;
        float maximumFlightHeight = 72f - 25f * difficulty;
        float flightHeight = 28f + random.nextFloat() * Math.max(12f, maximumFlightHeight - 28f);
        obstacle.baseY = groundY - flightHeight;
        obstacle.y = obstacle.baseY;
        obstacle.phase = random.nextFloat() * 6.28f;
        obstacles.add(obstacle);
    }

    private boolean collidesWithCat(Obstacle obstacle) {
        float catLeft = CAT_X + 5f;
        float catRight = CAT_X + CAT_WIDTH - 5f;
        float catTop = catY + 4f;
        float catBottom = catY + CAT_HEIGHT - 2f;
        return catRight > obstacle.x + 3f
                && catLeft < obstacle.x + obstacle.width - 3f
                && catBottom > obstacle.y + 3f
                && catTop < obstacle.y + obstacle.height - 2f;
    }

    private int getCurrentMeters() {
        return (int) Math.floor(distanceMeters);
    }

    private void saveRecord() {
        preferences.edit().putInt(RECORD_KEY, recordMeters).apply();
    }

    private void scheduleFrame() {
        if (!frameCallbackPosted && isAttachedToWindow()) {
            Choreographer.getInstance().postFrameCallback(frameCallback);
            frameCallbackPosted = true;
        }
    }

    private void cancelFrameCallback() {
        if (frameCallbackPosted) {
            Choreographer.getInstance().removeFrameCallback(frameCallback);
            frameCallbackPosted = false;
        }
        lastFrameTimeNanos = 0L;
    }

    private void drawBackground(Canvas canvas) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.rgb(191, 232, 245));
        canvas.drawRect(0f, 0f, logicalWidth, logicalHeight, paint);

        paint.setColor(Color.rgb(255, 224, 130));
        canvas.drawCircle(logicalWidth - 42f, 92f, 22f, paint);

        drawCloud(canvas, 34f - (distanceMeters * 2f) % (logicalWidth + 120f), 100f, 1f);
        drawCloud(canvas, logicalWidth * 0.65f - (distanceMeters * 1.2f) % (logicalWidth + 160f), 142f, 0.75f);
        drawCloud(canvas, logicalWidth + 80f - (distanceMeters * 1.6f) % (logicalWidth + 180f), 76f, 0.6f);

        paint.setColor(Color.rgb(154, 205, 150));
        Path hills = new Path();
        hills.moveTo(0f, groundY);
        hills.lineTo(0f, groundY - 42f);
        hills.quadTo(logicalWidth * 0.18f, groundY - 92f, logicalWidth * 0.38f, groundY - 38f);
        hills.quadTo(logicalWidth * 0.62f, groundY - 100f, logicalWidth * 0.82f, groundY - 40f);
        hills.quadTo(logicalWidth * 0.94f, groundY - 70f, logicalWidth, groundY - 36f);
        hills.lineTo(logicalWidth, groundY);
        hills.close();
        canvas.drawPath(hills, paint);

        paint.setColor(Color.rgb(247, 231, 198));
        canvas.drawRect(0f, groundY, logicalWidth, logicalHeight - groundY, paint);
        paint.setColor(Color.rgb(126, 183, 104));
        canvas.drawRect(0f, groundY, logicalWidth, 5f, paint);

        paint.setStrokeWidth(2f);
        paint.setColor(Color.rgb(215, 190, 147));
        float offset = (distanceMeters * DP_PER_METER) % 42f;
        for (float x = -offset; x < logicalWidth; x += 42f) {
            canvas.drawLine(x, groundY + 19f, x + 18f, groundY + 19f, paint);
        }
        paint.setStrokeWidth(1f);
    }

    private void drawCloud(Canvas canvas, float x, float y, float scale) {
        paint.setColor(Color.rgb(244, 251, 252));
        canvas.drawCircle(x, y, 15f * scale, paint);
        canvas.drawCircle(x + 18f * scale, y - 7f * scale, 20f * scale, paint);
        canvas.drawCircle(x + 39f * scale, y, 14f * scale, paint);
        canvas.drawRect(x, y, x + 39f * scale, y + 14f * scale, paint);
    }

    private void drawCat(Canvas canvas) {
        float x = CAT_X;
        float y = catY;
        float tailSwing = (float) Math.sin(animationTime * 8f) * 3f;

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(5f);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setColor(Color.rgb(184, 55, 38));
        Path tail = new Path();
        tail.moveTo(x + 8f, y + 25f);
        tail.cubicTo(x - 10f, y + 22f + tailSwing, x - 9f, y + 3f, x + 3f, y + 8f);
        canvas.drawPath(tail, paint);

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.rgb(184, 55, 38));
        canvas.drawRoundRect(new RectF(x + 9f, y + 29f, x + 16f, y + 38f), 3f, 3f, paint);
        canvas.drawRoundRect(new RectF(x + 27f, y + 29f, x + 34f, y + 38f), 3f, 3f, paint);

        paint.setColor(Color.rgb(230, 74, 46));
        canvas.drawOval(new RectF(x + 5f, y + 12f, x + 36f, y + 34f), paint);

        paint.setColor(Color.rgb(245, 138, 101));
        canvas.drawOval(new RectF(x + 13f, y + 23f, x + 31f, y + 34f), paint);

        paint.setColor(Color.rgb(230, 74, 46));
        canvas.drawCircle(x + 30f, y + 12f, 13f, paint);

        paint.setColor(Color.rgb(184, 55, 38));
        Path leftEar = new Path();
        leftEar.moveTo(x + 20f, y + 5f);
        leftEar.lineTo(x + 21f, y - 7f);
        leftEar.lineTo(x + 29f, y + 2f);
        leftEar.close();
        canvas.drawPath(leftEar, paint);
        Path rightEar = new Path();
        rightEar.moveTo(x + 31f, y + 2f);
        rightEar.lineTo(x + 39f, y - 6f);
        rightEar.lineTo(x + 41f, y + 7f);
        rightEar.close();
        canvas.drawPath(rightEar, paint);

        paint.setColor(Color.rgb(245, 138, 101));
        Path leftInnerEar = new Path();
        leftInnerEar.moveTo(x + 23f, y + 2f);
        leftInnerEar.lineTo(x + 23f, y - 3f);
        leftInnerEar.lineTo(x + 27f, y + 2f);
        leftInnerEar.close();
        canvas.drawPath(leftInnerEar, paint);
        Path rightInnerEar = new Path();
        rightInnerEar.moveTo(x + 34f, y + 2f);
        rightInnerEar.lineTo(x + 38f, y - 2f);
        rightInnerEar.lineTo(x + 38f, y + 4f);
        rightInnerEar.close();
        canvas.drawPath(rightInnerEar, paint);

        paint.setColor(Color.rgb(184, 55, 38));
        canvas.drawLine(x + 10f, y + 17f, x + 17f, y + 15f, paint);
        canvas.drawLine(x + 9f, y + 22f, x + 16f, y + 20f, paint);

        paint.setColor(Color.WHITE);
        canvas.drawCircle(x + 26f, y + 10f, 3.2f, paint);
        canvas.drawCircle(x + 35f, y + 10f, 3.2f, paint);
        paint.setColor(Color.rgb(40, 40, 40));
        canvas.drawCircle(x + 27f, y + 10f, 1.5f, paint);
        canvas.drawCircle(x + 36f, y + 10f, 1.5f, paint);

        paint.setColor(Color.rgb(255, 190, 174));
        Path nose = new Path();
        nose.moveTo(x + 29f, y + 15f);
        nose.lineTo(x + 33f, y + 15f);
        nose.lineTo(x + 31f, y + 18f);
        nose.close();
        canvas.drawPath(nose, paint);

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1f);
        paint.setColor(Color.rgb(125, 60, 50));
        canvas.drawLine(x + 30f, y + 18f, x + 20f, y + 16f, paint);
        canvas.drawLine(x + 30f, y + 19f, x + 19f, y + 21f, paint);
        canvas.drawLine(x + 33f, y + 18f, x + 43f, y + 15f, paint);
        canvas.drawLine(x + 33f, y + 19f, x + 44f, y + 22f, paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setStrokeCap(Paint.Cap.BUTT);
    }

    private void drawBush(Canvas canvas, Obstacle obstacle) {
        float x = obstacle.x;
        float y = obstacle.y;
        float width = obstacle.width;
        float height = obstacle.height;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.rgb(90, 140, 70));
        canvas.drawRoundRect(new RectF(x + 2f, y + height - 8f, x + width - 2f, y + height), 3f, 3f, paint);
        paint.setColor(Color.rgb(60, 145, 70));
        canvas.drawCircle(x + width * 0.28f, y + height * 0.58f, height * 0.34f, paint);
        canvas.drawCircle(x + width * 0.58f, y + height * 0.42f, height * 0.42f, paint);
        canvas.drawCircle(x + width * 0.82f, y + height * 0.62f, height * 0.3f, paint);
        paint.setColor(Color.rgb(70, 175, 90));
        canvas.drawCircle(x + width * 0.42f, y + height * 0.30f, height * 0.19f, paint);
        canvas.drawCircle(x + width * 0.72f, y + height * 0.48f, height * 0.16f, paint);
    }

    private void drawPigeon(Canvas canvas, Obstacle obstacle) {
        float x = obstacle.x;
        float y = obstacle.y;
        float wing = (float) Math.sin(obstacle.phase * 1.7f) * 5f;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.rgb(125, 145, 165));
        canvas.drawOval(new RectF(x + 5f, y + 6f, x + 28f, y + 19f), paint);

        paint.setColor(Color.rgb(90, 110, 135));
        Path wingPath = new Path();
        wingPath.moveTo(x + 13f, y + 10f);
        wingPath.quadTo(x + 20f, y - 5f + wing, x + 26f, y + 10f);
        wingPath.quadTo(x + 20f, y + 17f, x + 13f, y + 10f);
        wingPath.close();
        canvas.drawPath(wingPath, paint);

        paint.setColor(Color.rgb(145, 165, 180));
        canvas.drawCircle(x + 7f, y + 7f, 6f, paint);
        paint.setColor(Color.rgb(230, 155, 60));
        Path beak = new Path();
        beak.moveTo(x + 2f, y + 6f);
        beak.lineTo(x - 4f, y + 8f);
        beak.lineTo(x + 2f, y + 10f);
        beak.close();
        canvas.drawPath(beak, paint);
        paint.setColor(Color.WHITE);
        canvas.drawCircle(x + 5f, y + 5f, 2f, paint);
        paint.setColor(Color.BLACK);
        canvas.drawCircle(x + 4.5f, y + 5f, 1f, paint);
        paint.setStrokeWidth(1.5f);
        paint.setColor(Color.rgb(210, 130, 70));
        canvas.drawLine(x + 15f, y + 18f, x + 13f, y + 23f, paint);
        canvas.drawLine(x + 21f, y + 18f, x + 23f, y + 23f, paint);
    }

    private void drawOverlay(Canvas canvas) {
        if (state == STATE_RUNNING) {
            return;
        }
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0x99152A38);
        canvas.drawRect(0f, 0f, logicalWidth, logicalHeight, paint);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setFakeBoldText(true);
        float centerY = logicalHeight * 0.43f;
        if (state == STATE_READY) {
            paint.setColor(Color.WHITE);
            paint.setTextSize(30f);
            canvas.drawText("CHAT ROUX", logicalWidth / 2f, centerY - 48f, paint);
            paint.setColor(Color.rgb(255, 183, 108));
            paint.setTextSize(24f);
            canvas.drawText("SAUT", logicalWidth / 2f, centerY - 16f, paint);
            paint.setFakeBoldText(false);
            paint.setColor(Color.WHITE);
            paint.setTextSize(16f);
            canvas.drawText("Esquive les buissons et les pigeons", logicalWidth / 2f, centerY + 24f, paint);
            paint.setTextSize(14f);
            canvas.drawText("Touchez l'écran pour sauter", logicalWidth / 2f, centerY + 52f, paint);
            paint.setColor(Color.rgb(255, 183, 108));
            paint.setFakeBoldText(true);
            paint.setTextSize(18f);
            canvas.drawText("Touchez pour commencer", logicalWidth / 2f, centerY + 94f, paint);
        } else if (state == STATE_PAUSED) {
            paint.setColor(Color.WHITE);
            paint.setTextSize(30f);
            canvas.drawText("PAUSE", logicalWidth / 2f, centerY, paint);
            paint.setFakeBoldText(false);
            paint.setTextSize(17f);
            canvas.drawText("Touchez pour reprendre", logicalWidth / 2f, centerY + 38f, paint);
        } else {
            paint.setColor(Color.WHITE);
            paint.setTextSize(25f);
            canvas.drawText("PARTIE TERMINÉE", logicalWidth / 2f, centerY - 50f, paint);
            paint.setFakeBoldText(false);
            paint.setTextSize(19f);
            canvas.drawText("Distance : " + getCurrentMeters() + " m", logicalWidth / 2f, centerY - 10f, paint);
            paint.setColor(Color.rgb(255, 183, 108));
            canvas.drawText("Record : " + recordMeters + " m", logicalWidth / 2f, centerY + 22f, paint);
            paint.setFakeBoldText(true);
            paint.setTextSize(18f);
            canvas.drawText("Touchez pour rejouer", logicalWidth / 2f, centerY + 70f, paint);
        }
        paint.setFakeBoldText(false);
        paint.setTextAlign(Paint.Align.LEFT);
    }

    private void drawHud(Canvas canvas) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xEFFFFFFF);
        canvas.drawRoundRect(new RectF(12f, 10f, logicalWidth - 12f, 62f), 14f, 14f, paint);
        paint.setFakeBoldText(true);
        paint.setTextSize(12f);
        paint.setColor(Color.rgb(100, 110, 120));
        paint.setTextAlign(Paint.Align.LEFT);
        canvas.drawText("DISTANCE", 26f, 29f, paint);
        paint.setTextAlign(Paint.Align.RIGHT);
        canvas.drawText("RECORD", logicalWidth - 26f, 29f, paint);
        paint.setTextSize(22f);
        paint.setColor(Color.rgb(230, 74, 46));
        paint.setTextAlign(Paint.Align.LEFT);
        canvas.drawText(getCurrentMeters() + " m", 26f, 53f, paint);
        paint.setColor(Color.rgb(40, 110, 70));
        paint.setTextAlign(Paint.Align.RIGHT);
        canvas.drawText(recordMeters + " m", logicalWidth - 26f, 53f, paint);
        paint.setFakeBoldText(false);
        paint.setTextAlign(Paint.Align.LEFT);
    }

    private static final class Obstacle {
        int type;
        float x;
        float y;
        float baseY;
        float width;
        float height;
        float phase;
    }
}
