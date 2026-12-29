package com.ricardosaraujo.parkedminigamediagnostic;

import android.app.Activity;
import android.app.UiModeManager;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Locale;
import java.util.Random;

/**
 * Honest parked mini-game diagnostic: "Target Rush".
 *
 * A real game (moving target, timer, score, combo, levels, best score),
 * declared as android:appCategory="game" with a CAR_LAUNCHER entry and
 * deliberately WITHOUT distractionOptimized, so a car system should
 * block or suspend it while driving. Contains no video, no web view
 * and no internet permission. Pauses itself in onPause().
 */
public class MainActivity extends Activity {
    private GameView game;
    private TextView status;
    private Button startPause;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.rgb(12, 14, 18));
        int pad = dp(16);
        root.setPadding(pad, pad, pad, pad);

        root.addView(text("Parked Mini Game: Target Rush", 24, Color.WHITE));
        root.addView(text(
                "PARKED USE ONLY. Declared appCategory=game, CAR_LAUNCHER, "
                        + "not distraction-optimized. Tap the moving target as "
                        + "many times as you can in 30 seconds. Hits shrink and "
                        + "speed up the target; misses cost 3 points.",
                15, Color.rgb(255, 205, 92)));
        root.addView(text(diagnostics(), 13, Color.rgb(178, 190, 205)));

        game = new GameView();
        LinearLayout.LayoutParams gameParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        gameParams.topMargin = dp(10);
        gameParams.bottomMargin = dp(10);
        root.addView(game, gameParams);

        LinearLayout controls = new LinearLayout(this);
        controls.setOrientation(LinearLayout.HORIZONTAL);
        controls.setGravity(Gravity.CENTER);
        startPause = button("Start", v -> game.toggle());
        controls.addView(startPause, weightParams());
        controls.addView(button("Restart", v -> game.restart()), weightParams());
        root.addView(controls);

        status = text("Press Start (parked only).", 14, Color.WHITE);
        root.addView(status);
        setContentView(root);
    }

    @Override
    protected void onPause() {
        if (game != null) game.pauseGame("Paused: app left the foreground "
                + "(for example, driving restrictions). Resume when parked.");
        super.onPause();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (!hasFocus && game != null) game.pauseGame("Paused: window lost focus.");
    }

    private String diagnostics() {
        ApplicationInfo info = getApplicationInfo();
        String category = info.category == ApplicationInfo.CATEGORY_GAME
                ? "game (" + info.category + ")" : String.valueOf(info.category);
        boolean automotive = getPackageManager()
                .hasSystemFeature(PackageManager.FEATURE_AUTOMOTIVE);
        UiModeManager uiMode = (UiModeManager) getSystemService(UI_MODE_SERVICE);
        boolean carMode = uiMode != null
                && uiMode.getCurrentModeType() == Configuration.UI_MODE_TYPE_CAR;
        DisplayMetrics metrics = getResources().getDisplayMetrics();
        return "package=" + getPackageName()
                + "\nappCategory=" + category
                + "  FEATURE_AUTOMOTIVE=" + automotive
                + "  UI_MODE_TYPE_CAR=" + carMode
                + "\ndevice=" + Build.MANUFACTURER + " " + Build.MODEL
                + " (" + Build.DEVICE + "), Android SDK " + Build.VERSION.SDK_INT
                + "\ndisplay=" + metrics.widthPixels + "x" + metrics.heightPixels
                + " @" + String.format(Locale.US, "%.2f", metrics.density) + "x";
    }

    private TextView text(String value, int sp, int color) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(sp);
        view.setTextColor(color);
        view.setPadding(0, dp(4), 0, dp(4));
        return view;
    }

    private Button button(String label, View.OnClickListener listener) {
        Button button = new Button(this);
        button.setText(label);
        button.setTextSize(16);
        button.setOnClickListener(listener);
        return button;
    }

    private LinearLayout.LayoutParams weightParams() {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        params.setMargins(dp(4), 0, dp(4), 0);
        return params;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    /** The game itself: a bouncing target, 30-second rounds. */
    private class GameView extends View {
        private static final long ROUND_MS = 30_000L;
        private final Handler handler = new Handler(Looper.getMainLooper());
        private final Random random = new Random();
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final SharedPreferences prefs =
                getSharedPreferences("target-rush", MODE_PRIVATE);

        private boolean running = false;
        private boolean finished = false;
        private int score = 0;
        private int hits = 0;
        private int misses = 0;
        private int combo = 0;
        private int best = prefs.getInt("best", 0);
        private float x = -1f, y = -1f;
        private float vx = 260f, vy = 190f; // px per second, scaled on start
        private float radius = 90f;
        private long remainingMs = ROUND_MS;
        private long endAtMs = 0L;
        private long lastTickMs = 0L;

        private final Runnable tick = new Runnable() {
            @Override public void run() {
                if (!running) return;
                long now = SystemClock.uptimeMillis();
                float dt = Math.min(0.05f, (now - lastTickMs) / 1000f);
                lastTickMs = now;
                remainingMs = Math.max(0L, endAtMs - now);
                move(dt);
                if (remainingMs <= 0L) {
                    finishRound();
                } else {
                    invalidate();
                    handler.postDelayed(this, 16L);
                }
            }
        };

        GameView() {
            super(MainActivity.this);
            setBackgroundColor(Color.rgb(20, 26, 36));
            setFocusable(true);
        }

        void toggle() {
            if (running) {
                pauseGame("Paused at " + secondsLeft() + "s. Press Resume when parked.");
            } else {
                startRound(finished || remainingMs <= 0L);
            }
        }

        void restart() {
            startRound(true);
        }

        private void startRound(boolean reset) {
            if (reset) {
                score = 0; hits = 0; misses = 0; combo = 0;
                remainingMs = ROUND_MS;
                radius = dp(52);
                float speed = dp(150);
                double angle = random.nextDouble() * Math.PI * 2;
                vx = (float) (Math.cos(angle) * speed);
                vy = (float) (Math.sin(angle) * speed);
                placeTargetRandomly();
            }
            finished = false;
            running = true;
            endAtMs = SystemClock.uptimeMillis() + remainingMs;
            lastTickMs = SystemClock.uptimeMillis();
            startPause.setText("Pause");
            status.setText("Go! Tap the target.");
            handler.removeCallbacks(tick);
            handler.post(tick);
            invalidate();
        }

        void pauseGame(String message) {
            if (!running) return;
            running = false;
            remainingMs = Math.max(0L, endAtMs - SystemClock.uptimeMillis());
            handler.removeCallbacks(tick);
            startPause.setText("Resume");
            status.setText(message);
            invalidate();
        }

        private void finishRound() {
            running = false;
            finished = true;
            handler.removeCallbacks(tick);
            if (score > best) {
                best = score;
                prefs.edit().putInt("best", best).apply();
            }
            startPause.setText("Play again");
            status.setText("Time! Score " + score + " (" + hits + " hits, "
                    + misses + " misses). Best " + best + ".");
            invalidate();
        }

        private void move(float dt) {
            if (x < 0) placeTargetRandomly();
            x += vx * dt;
            y += vy * dt;
            if (x < radius) { x = radius; vx = Math.abs(vx); }
            if (x > getWidth() - radius) { x = getWidth() - radius; vx = -Math.abs(vx); }
            if (y < radius) { y = radius; vy = Math.abs(vy); }
            if (y > getHeight() - radius) { y = getHeight() - radius; vy = -Math.abs(vy); }
        }

        private void placeTargetRandomly() {
            float w = Math.max(getWidth(), (int) (radius * 2 + 1));
            float h = Math.max(getHeight(), (int) (radius * 2 + 1));
            x = radius + random.nextFloat() * Math.max(1f, w - radius * 2);
            y = radius + random.nextFloat() * Math.max(1f, h - radius * 2);
        }

        private int secondsLeft() {
            return (int) Math.ceil(remainingMs / 1000.0);
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            if (event.getAction() != MotionEvent.ACTION_DOWN) return true;
            if (!running) {
                toggle();
                return true;
            }
            float dx = event.getX() - x;
            float dy = event.getY() - y;
            if (dx * dx + dy * dy <= radius * radius) {
                hits++;
                combo++;
                int gained = 10 + Math.min(20, combo);
                score += gained;
                radius = Math.max(dp(26), radius * 0.96f);
                vx *= 1.05f;
                vy *= 1.05f;
                placeTargetRandomly();
                status.setText("Hit! +" + gained + "  combo x" + combo);
            } else {
                misses++;
                combo = 0;
                score = Math.max(0, score - 3);
                status.setText("Miss! -3");
            }
            invalidate();
            return true;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            if (x < 0) placeTargetRandomly();
            // Target rings.
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Color.rgb(226, 54, 54));
            canvas.drawCircle(x, y, radius, paint);
            paint.setColor(Color.WHITE);
            canvas.drawCircle(x, y, radius * 0.68f, paint);
            paint.setColor(Color.rgb(226, 54, 54));
            canvas.drawCircle(x, y, radius * 0.42f, paint);
            paint.setColor(Color.WHITE);
            canvas.drawCircle(x, y, radius * 0.16f, paint);
            // HUD.
            paint.setColor(Color.WHITE);
            paint.setTextSize(dp(20));
            canvas.drawText("Score " + score, dp(14), dp(30), paint);
            String time = "Time " + secondsLeft() + "s";
            canvas.drawText(time, getWidth() - paint.measureText(time) - dp(14), dp(30), paint);
            paint.setTextSize(dp(15));
            paint.setColor(Color.rgb(178, 190, 205));
            canvas.drawText("Hits " + hits + "  Misses " + misses
                    + "  Combo x" + combo + "  Best " + best, dp(14), dp(56), paint);
            if (!running) {
                paint.setColor(Color.argb(170, 0, 0, 0));
                canvas.drawRect(0, 0, getWidth(), getHeight(), paint);
                paint.setColor(Color.WHITE);
                paint.setTextSize(dp(26));
                String message = finished ? "Time! Score " + score
                        : (remainingMs < ROUND_MS ? "Paused" : "Tap to start");
                canvas.drawText(message,
                        (getWidth() - paint.measureText(message)) / 2f,
                        getHeight() / 2f, paint);
            }
        }

        @Override
        protected void onDetachedFromWindow() {
            handler.removeCallbacks(tick);
            super.onDetachedFromWindow();
        }
    }
}
