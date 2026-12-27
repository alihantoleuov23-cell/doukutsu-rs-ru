package io.github.doukutsu_rs;

import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.Build;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import org.libsdl.app.SDLActivity;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class TouchControlsView extends View {
    private static final String PREFS = "cs_touch_prefs";
    private static final Typeface TF_BOLD = Typeface.create("sans-serif-medium", Typeface.BOLD);

    private static class TouchBtn {
        final String id;
        final String label;
        final String hint;
        final int keyCode;
        final float defNx, defNy, defScale;
        final boolean isPill;
        final boolean isSpecialEdit;
        final boolean isSpecialGear;

        float nx, ny, scale;
        int pid = -1;
        final RectF rect = new RectF();

        TouchBtn(String id, String label, String hint, int keyCode,
                 float nx, float ny, float scale, boolean isPill,
                 boolean isSpecialEdit, boolean isSpecialGear) {
            this.id = id;
            this.label = label;
            this.hint = hint;
            this.keyCode = keyCode;
            this.defNx = nx;
            this.defNy = ny;
            this.defScale = scale;
            this.nx = nx;
            this.ny = ny;
            this.scale = scale;
            this.isPill = isPill;
            this.isSpecialEdit = isSpecialEdit;
            this.isSpecialGear = isSpecialGear;
        }
    }

    private final GameActivity activity;
    private final SharedPreferences prefs;
    private final Vibrator vibrator;

    private final List<TouchBtn> buttons = new ArrayList<>();
    private final Map<Integer, Integer> keyRefCount = new HashMap<>();

    // Левый блок: крестовина или стик
    private float padNx = 0.145f, padNy = 0.72f;
    private float padScale = 1.0f;
    private boolean stickMode = false;
    private int padPid = -1;
    private float stickDx = 0f, stickDy = 0f;
    private boolean dirL = false, dirR = false, dirU = false, dirD = false;

    // Настройки (в стиле brc-android-port-touch)
    private boolean editMode = false;
    private boolean overlayVisible = true;
    private boolean showHints = true;
    private int uiAlphaPct = 100;
    private int vibeStrength = 45;
    private float globalScale = 1.0f;

    // Перетаскивание в Edit Mode
    private int dragPid = -1;
    private TouchBtn dragBtn = null;
    private boolean dragPad = false;
    private float dragOffX = 0f, dragOffY = 0f;

    // Цвета и кисти (brc-android-port-touch M3 style)
    private int m3Primary = 0xFFC9C4FF;
    private final Paint btnBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint btnActivePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint btnStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint editStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint knobPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint knobRingPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint badgeBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint badgeTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint padBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint padActivePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint padStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path arrowPath = new Path();

    private int viewW = 1, viewH = 1;
    private float unit = 100f;

    public TouchControlsView(GameActivity activity) {
        super(activity);
        this.activity = activity;
        this.prefs = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        this.vibrator = (Vibrator) activity.getSystemService(Context.VIBRATOR_SERVICE);
        setFocusable(false);
        setFocusableInTouchMode(false);
        setClickable(false);

        m3Primary = resolvePrimaryColor(activity);
        initButtons();
        loadPrefs();
        initPaints();
    }

    private static int resolvePrimaryColor(Context ctx) {
        if (Build.VERSION.SDK_INT >= 31) {
            try {
                int id = ctx.getResources().getIdentifier("system_accent1_200", "color", "android");
                if (id != 0) {
                    int c = ctx.getColor(id);
                    int r = Color.red(c), g = Color.green(c), b = Color.blue(c);
                    double lum = 0.299 * r + 0.587 * g + 0.114 * b;
                    if (lum >= 135.0) return 0xFF000000 | (c & 0x00FFFFFF);
                }
            } catch (Throwable ignored) {}
        }
        return 0xFFC9C4FF;
    }

    private void initButtons() {
        buttons.clear();
        // Правая дуга под большой палец
        buttons.add(new TouchBtn("jump", "ПРЫЖ", "Z", KeyEvent.KEYCODE_Z, 0.875f, 0.785f, 1.18f, false, false, false));
        buttons.add(new TouchBtn("fire", "ОГОНЬ", "X", KeyEvent.KEYCODE_X, 0.765f, 0.655f, 1.12f, false, false, false));
        buttons.add(new TouchBtn("w_prev", "◀", "A", KeyEvent.KEYCODE_A, 0.760f, 0.855f, 0.74f, false, false, false));
        buttons.add(new TouchBtn("w_next", "▶", "S", KeyEvent.KEYCODE_S, 0.895f, 0.560f, 0.74f, false, false, false));

        // Верхняя панель (компактные пилюли)
        buttons.add(new TouchBtn("pause", "❚❚", "", KeyEvent.KEYCODE_ESCAPE, 0.060f, 0.085f, 0.90f, true, false, false));
        buttons.add(new TouchBtn("inv", "ИНВ", "Q", KeyEvent.KEYCODE_Q, 0.735f, 0.085f, 0.95f, true, false, false));
        buttons.add(new TouchBtn("map", "КАРТА", "W", KeyEvent.KEYCODE_W, 0.825f, 0.085f, 0.95f, true, false, false));
        buttons.add(new TouchBtn("edit", "✎", "", -1, 0.900f, 0.085f, 0.85f, true, true, false));
        buttons.add(new TouchBtn("gear", "⚙", "", -1, 0.955f, 0.085f, 0.85f, true, false, true));
    }

    private void initPaints() {
        btnBgPaint.setStyle(Paint.Style.FILL);
        btnActivePaint.setStyle(Paint.Style.FILL);
        btnStrokePaint.setStyle(Paint.Style.STROKE);
        editStrokePaint.setStyle(Paint.Style.STROKE);
        editStrokePaint.setPathEffect(new DashPathEffect(new float[]{10f, 8f}, 0f));
        knobPaint.setStyle(Paint.Style.FILL);
        knobRingPaint.setStyle(Paint.Style.STROKE);
        textPaint.setTypeface(TF_BOLD);
        textPaint.setTextAlign(Paint.Align.CENTER);
        badgeBgPaint.setStyle(Paint.Style.FILL);
        badgeTextPaint.setTypeface(TF_BOLD);
        badgeTextPaint.setTextAlign(Paint.Align.CENTER);
        padBgPaint.setStyle(Paint.Style.FILL);
        padActivePaint.setStyle(Paint.Style.FILL);
        padStrokePaint.setStyle(Paint.Style.STROKE);
        applyStyle();
    }

    private void applyStyle() {
        float a = clampInt(uiAlphaPct, 20, 100) / 100f;
        int accentRgb = m3Primary & 0x00FFFFFF;

        btnBgPaint.setColor((Math.round(0x52 * a) << 24) | 0x1D1B24);
        btnActivePaint.setColor((Math.round(0xA4 * a) << 24) | 0x6D66CC);
        btnStrokePaint.setColor((Math.round(0x90 * a) << 24) | 0xE4DFF6);
        editStrokePaint.setColor((0xE0 << 24) | accentRgb);
        knobPaint.setColor((Math.round(0xAD * a) << 24) | 0xEFEBFF);
        knobRingPaint.setColor((Math.round(0xE0 * a) << 24) | 0xFFFFFF);
        textPaint.setColor((Math.round(0xF2 * a) << 24) | 0xF5F2FC);
        badgeBgPaint.setColor((Math.round(0xDA * a) << 24) | 0x262431);
        badgeTextPaint.setColor((Math.round(0xEE * a) << 24) | 0xEDE8FA);
        padBgPaint.setColor((Math.round(0x46 * a) << 24) | 0x1D1B24);
        padActivePaint.setColor((Math.round(0x96 * a) << 24) | 0x6D66CC);
        padStrokePaint.setColor((Math.round(0x7E * a) << 24) | 0xE4DFF6);

        float dp = getResources().getDisplayMetrics().density;
        btnStrokePaint.setStrokeWidth(Math.max(1.5f, 1.4f * dp));
        padStrokePaint.setStrokeWidth(Math.max(1.5f, 1.3f * dp));
        editStrokePaint.setStrokeWidth(Math.max(2f, 1.8f * dp));
        knobRingPaint.setStrokeWidth(Math.max(2f, 1.6f * dp));
        invalidate();
    }

    private void loadPrefs() {
        stickMode = prefs.getBoolean("stick_mode", false);
        showHints = prefs.getBoolean("show_hints", true);
        overlayVisible = prefs.getBoolean("visible", true);
        uiAlphaPct = clampInt(prefs.getInt("alpha", 100), 20, 100);
        vibeStrength = clampInt(prefs.getInt("vibe", 45), 0, 100);
        globalScale = clamp(prefs.getFloat("scale", 1.0f), 0.65f, 1.40f);
        padNx = prefs.getFloat("pad_nx", 0.145f);
        padNy = prefs.getFloat("pad_ny", 0.72f);
        padScale = prefs.getFloat("pad_scale", 1.0f);
        for (TouchBtn b : buttons) {
            b.nx = prefs.getFloat("b_" + b.id + "_nx", b.defNx);
            b.ny = prefs.getFloat("b_" + b.id + "_ny", b.defNy);
            b.scale = prefs.getFloat("b_" + b.id + "_sc", b.defScale);
        }
    }

    private void savePrefs() {
        SharedPreferences.Editor e = prefs.edit();
        e.putBoolean("stick_mode", stickMode);
        e.putBoolean("show_hints", showHints);
        e.putBoolean("visible", overlayVisible);
        e.putInt("alpha", uiAlphaPct);
        e.putInt("vibe", vibeStrength);
        e.putFloat("scale", globalScale);
        e.putFloat("pad_nx", padNx);
        e.putFloat("pad_ny", padNy);
        e.putFloat("pad_scale", padScale);
        for (TouchBtn b : buttons) {
            e.putFloat("b_" + b.id + "_nx", b.nx);
            e.putFloat("b_" + b.id + "_ny", b.ny);
            e.putFloat("b_" + b.id + "_sc", b.scale);
        }
        e.apply();
    }

    private void resetLayout() {
        padNx = 0.145f;
        padNy = 0.72f;
        padScale = 1.0f;
        globalScale = 1.0f;
        for (TouchBtn b : buttons) {
            b.nx = b.defNx;
            b.ny = b.defNy;
            b.scale = b.defScale;
        }
        savePrefs();
        invalidate();
    }

    private void vibrateBtn(int str) {
        if (str <= 0 || vibrator == null) return;
        try {
            if (!vibrator.hasVibrator()) return;
            long d = Math.max(8L, Math.round(6f + str * 0.28f));
            if (Build.VERSION.SDK_INT >= 26) {
                int amp = vibrator.hasAmplitudeControl() ? clampInt((str * 255) / 100, 1, 255) : VibrationEffect.DEFAULT_AMPLITUDE;
                vibrator.vibrate(VibrationEffect.createOneShot(d, amp));
            } else {
                vibrator.vibrate(d);
            }
        } catch (Throwable ignored) {}
    }

    private void setKey(int keyCode, boolean down) {
        if (keyCode <= 0) return;
        int cur = keyRefCount.containsKey(keyCode) ? keyRefCount.get(keyCode) : 0;
        if (down) {
            keyRefCount.put(keyCode, cur + 1);
            if (cur == 0) {
                try { SDLActivity.onNativeKeyDown(keyCode); } catch (Throwable ignored) {}
            }
        } else {
            if (cur <= 1) {
                keyRefCount.remove(keyCode);
                if (cur > 0) {
                    try { SDLActivity.onNativeKeyUp(keyCode); } catch (Throwable ignored) {}
                }
            } else {
                keyRefCount.put(keyCode, cur - 1);
            }
        }
    }

    public void releaseAll() {
        for (TouchBtn b : buttons) b.pid = -1;
        padPid = -1;
        stickDx = 0f;
        stickDy = 0f;
        dirL = dirR = dirU = dirD = false;
        for (Integer code : new ArrayList<>(keyRefCount.keySet())) {
            try { SDLActivity.onNativeKeyUp(code); } catch (Throwable ignored) {}
        }
        keyRefCount.clear();
        invalidate();
    }

    private float padRadius() {
        return unit * 1.18f * padScale * globalScale;
    }

    private float padCx() { return padNx * viewW; }
    private float padCy() { return padNy * viewH; }

    private void updateBtnRect(TouchBtn b) {
        float cx = b.nx * viewW;
        float cy = b.ny * viewH;
        if (b.isPill) {
            float halfH = unit * 0.25f * b.scale;
            float halfW = (b.label.length() <= 2 ? unit * 0.30f : unit * (0.20f + b.label.length() * 0.088f)) * b.scale;
            b.rect.set(cx - halfW, cy - halfH, cx + halfW, cy + halfH);
        } else {
            float r = unit * 0.56f * b.scale * globalScale;
            b.rect.set(cx - r, cy - r, cx + r, cy + r);
        }
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        viewW = Math.max(1, w);
        viewH = Math.max(1, h);
        unit = Math.min(viewW, viewH) * 0.145f;
        applyStyle();
    }

    @Override
    protected void onDraw(Canvas c) {
        super.onDraw(c);
        if (viewW <= 1 || viewH <= 1) return;

        for (TouchBtn b : buttons) updateBtnRect(b);

        if (overlayVisible || editMode) {
            drawLeftPad(c);
        }

        for (TouchBtn b : buttons) {
            if (!overlayVisible && !editMode && !b.isSpecialGear && !b.isSpecialEdit) continue;
            drawBtn(c, b);
        }
    }

    private void drawLeftPad(Canvas c) {
        float cx = padCx(), cy = padCy(), R = padRadius();
        if (stickMode) {
            c.drawCircle(cx, cy, R, padBgPaint);
            c.drawCircle(cx, cy, R, editMode ? editStrokePaint : padStrokePaint);
            float maxOff = R * 0.52f;
            float kx = cx + stickDx * maxOff;
            float ky = cy + stickDy * maxOff;
            float kr = R * 0.42f;
            c.drawCircle(kx, ky, kr, padPid != -1 ? padActivePaint : knobPaint);
            c.drawCircle(kx, ky, kr, knobRingPaint);
        } else {
            // Современная 4-сегментная крестовина (мягкие скруглённые лепестки)
            c.drawCircle(cx, cy, R * 1.03f, padBgPaint);
            c.drawCircle(cx, cy, R * 1.03f, editMode ? editStrokePaint : padStrokePaint);

            float armLen = R * 0.56f;
            float armHalf = R * 0.30f;
            float gap = R * 0.18f;

            drawDpadArm(c, cx, cy - gap - armLen * 0.5f, armHalf, armLen * 0.5f, dirU, 0);
            drawDpadArm(c, cx, cy + gap + armLen * 0.5f, armHalf, armLen * 0.5f, dirD, 180);
            drawDpadArm(c, cx - gap - armLen * 0.5f, cy, armLen * 0.5f, armHalf, dirL, -90);
            drawDpadArm(c, cx + gap + armLen * 0.5f, cy, armLen * 0.5f, armHalf, dirR, 90);
        }
    }

    private void drawDpadArm(Canvas c, float cx, float cy, float hw, float hh, boolean active, float deg) {
        RectF r = new RectF(cx - hw, cy - hh, cx + hw, cy + hh);
        float rad = Math.min(hw, hh) * 0.55f;
        c.drawRoundRect(r, rad, rad, active ? padActivePaint : btnBgPaint);
        c.drawRoundRect(r, rad, rad, btnStrokePaint);

        c.save();
        c.translate(cx, cy);
        c.rotate(deg);
        float s = Math.min(hw, hh) * 0.36f;
        arrowPath.reset();
        arrowPath.moveTo(0f, -s * 0.9f);
        arrowPath.lineTo(-s, s * 0.7f);
        arrowPath.lineTo(s, s * 0.7f);
        arrowPath.close();
        c.drawPath(arrowPath, textPaint);
        c.restore();
    }

    private void drawBtn(Canvas c, TouchBtn b) {
        boolean pressed = b.pid != -1 || (b.isSpecialEdit && editMode);
        float cx = b.rect.centerX(), cy = b.rect.centerY();

        c.save();
        if (pressed && !editMode) {
            c.scale(0.93f, 0.93f, cx, cy);
        }

        if (b.isPill) {
            float rad = b.rect.height() * 0.5f;
            c.drawRoundRect(b.rect, rad, rad, pressed ? btnActivePaint : btnBgPaint);
            c.drawRoundRect(b.rect, rad, rad, editMode ? editStrokePaint : btnStrokePaint);
            textPaint.setTextSize(b.rect.height() * 0.44f);
            float ty = cy - (textPaint.descent() + textPaint.ascent()) * 0.5f;
            c.drawText(b.label, cx, ty, textPaint);
        } else {
            float r = b.rect.width() * 0.5f;
            c.drawCircle(cx, cy, r, pressed ? btnActivePaint : btnBgPaint);
            c.drawCircle(cx, cy, r, editMode ? editStrokePaint : btnStrokePaint);

            float ts = b.label.length() <= 1 ? r * 0.78f : (b.label.length() <= 4 ? r * 0.42f : r * 0.36f);
            textPaint.setTextSize(ts);
            float ty = cy - (textPaint.descent() + textPaint.ascent()) * 0.5f;
            c.drawText(b.label, cx, ty, textPaint);

            if (showHints && b.hint != null && !b.hint.isEmpty()) {
                float br = r * 0.28f;
                float bx = cx + r * 0.68f;
                float by = cy - r * 0.68f;
                c.drawCircle(bx, by, br, badgeBgPaint);
                c.drawCircle(bx, by, br, btnStrokePaint);
                badgeTextPaint.setTextSize(br * 1.15f);
                float bty = by - (badgeTextPaint.descent() + badgeTextPaint.ascent()) * 0.5f;
                c.drawText(b.hint, bx, bty, badgeTextPaint);
            }
        }
        c.restore();
    }

    private TouchBtn findBtn(float x, float y) {
        // Сначала верхние пилюли, затем игровые кнопки
        for (int i = buttons.size() - 1; i >= 0; i--) {
            TouchBtn b = buttons.get(i);
            if (!overlayVisible && !editMode && !b.isSpecialGear && !b.isSpecialEdit) continue;
            updateBtnRect(b);
            if (b.isPill) {
                float pad = unit * 0.08f;
                if (x >= b.rect.left - pad && x <= b.rect.right + pad &&
                    y >= b.rect.top - pad && y <= b.rect.bottom + pad) return b;
            } else {
                float dx = x - b.rect.centerX(), dy = y - b.rect.centerY();
                float hitR = b.rect.width() * 0.56f;
                if (dx * dx + dy * dy <= hitR * hitR) return b;
            }
        }
        return null;
    }

    private boolean isInPad(float x, float y) {
        if (!overlayVisible && !editMode) return false;
        float dx = x - padCx(), dy = y - padCy();
        float hitR = padRadius() * 1.18f;
        return dx * dx + dy * dy <= hitR * hitR;
    }

    private void updatePadDirs(float x, float y, boolean isFirstDown) {
        float dx = x - padCx();
        float dy = y - padCy();
        float R = padRadius();
        float dist = (float) Math.hypot(dx, dy);
        float maxOff = R * 0.52f;
        if (dist > 0.001f) {
            float cl = Math.min(dist, maxOff) / dist;
            stickDx = (dx * cl) / maxOff;
            stickDy = (dy * cl) / maxOff;
        } else {
            stickDx = 0f;
            stickDy = 0f;
        }

        float dead = R * 0.22f;
        boolean nl = false, nr = false, nu = false, nd = false;
        if (dist > dead) {
            float ang = (float) Math.toDegrees(Math.atan2(dy, dx)); // -180..180
            // Щедрые 8-направленные сектора для удобных диагоналей в Cave Story
            if (ang >= -67.5f && ang <= 67.5f) nr = true;
            if (ang >= 112.5f || ang <= -112.5f) nl = true;
            if (ang >= -157.5f && ang <= -22.5f) nu = true;
            if (ang >= 22.5f && ang <= 157.5f) nd = true;
        }

        boolean changed = (nl != dirL) || (nr != dirR) || (nu != dirU) || (nd != dirD);
        if (nl != dirL) { setKey(KeyEvent.KEYCODE_DPAD_LEFT, nl); dirL = nl; }
        if (nr != dirR) { setKey(KeyEvent.KEYCODE_DPAD_RIGHT, nr); dirR = nr; }
        if (nu != dirU) { setKey(KeyEvent.KEYCODE_DPAD_UP, nu); dirU = nu; }
        if (nd != dirD) { setKey(KeyEvent.KEYCODE_DPAD_DOWN, nd); dirD = nd; }

        if (isFirstDown && changed) {
            vibrateBtn(Math.round(vibeStrength * 0.85f));
        } else if (changed && (nl || nr || nu || nd)) {
            vibrateBtn(Math.round(vibeStrength * 0.48f));
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        int action = e.getActionMasked();
        int idx = e.getActionIndex();
        int pid = e.getPointerId(idx);

        if (editMode) {
            if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN) {
                float x = e.getX(idx), y = e.getY(idx);
                TouchBtn b = findBtn(x, y);
                if (b != null && b.isSpecialEdit) {
                    editMode = false;
                    savePrefs();
                    vibrateBtn(vibeStrength);
                    invalidate();
                    return true;
                }
                if (b != null && b.isSpecialGear) {
                    vibrateBtn(vibeStrength);
                    showSettingsDialog();
                    return true;
                }
                if (b != null) {
                    dragPid = pid;
                    dragBtn = b;
                    dragPad = false;
                    dragOffX = x - b.nx * viewW;
                    dragOffY = y - b.ny * viewH;
                    vibrateBtn(Math.round(vibeStrength * 0.6f));
                    return true;
                }
                if (isInPad(x, y)) {
                    dragPid = pid;
                    dragPad = true;
                    dragBtn = null;
                    dragOffX = x - padCx();
                    dragOffY = y - padCy();
                    vibrateBtn(Math.round(vibeStrength * 0.6f));
                    return true;
                }
                return true;
            } else if (action == MotionEvent.ACTION_MOVE && dragPid != -1) {
                int pi = e.findPointerIndex(dragPid);
                if (pi >= 0) {
                    float nx = clamp((e.getX(pi) - dragOffX) / viewW, 0.04f, 0.96f);
                    float ny = clamp((e.getY(pi) - dragOffY) / viewH, 0.06f, 0.94f);
                    if (dragBtn != null) {
                        dragBtn.nx = nx;
                        dragBtn.ny = ny;
                    } else if (dragPad) {
                        padNx = nx;
                        padNy = ny;
                    }
                    invalidate();
                }
                return true;
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL
                    || (action == MotionEvent.ACTION_POINTER_UP && pid == dragPid)) {
                dragPid = -1;
                dragBtn = null;
                dragPad = false;
                savePrefs();
                return true;
            }
            return true;
        }

        switch (action) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_POINTER_DOWN: {
                float x = e.getX(idx), y = e.getY(idx);
                TouchBtn b = findBtn(x, y);
                if (b != null) {
                    if (b.isSpecialEdit) {
                        releaseAll();
                        editMode = true;
                        vibrateBtn(vibeStrength);
                        invalidate();
                        return true;
                    }
                    if (b.isSpecialGear) {
                        vibrateBtn(vibeStrength);
                        showSettingsDialog();
                        return true;
                    }
                    b.pid = pid;
                    setKey(b.keyCode, true);
                    vibrateBtn(vibeStrength);
                    invalidate();
                    return true;
                }
                if (padPid == -1 && isInPad(x, y)) {
                    padPid = pid;
                    updatePadDirs(x, y, true);
                    invalidate();
                    return true;
                }
                return false;
            }
            case MotionEvent.ACTION_MOVE: {
                boolean handled = false;
                if (padPid != -1) {
                    int pi = e.findPointerIndex(padPid);
                    if (pi >= 0) {
                        updatePadDirs(e.getX(pi), e.getY(pi), false);
                        handled = true;
                    }
                }
                if (handled) invalidate();
                return handled;
            }
            case MotionEvent.ACTION_POINTER_UP:
            case MotionEvent.ACTION_UP: {
                boolean handled = false;
                if (pid == padPid) {
                    padPid = -1;
                    stickDx = 0f;
                    stickDy = 0f;
                    if (dirL) { setKey(KeyEvent.KEYCODE_DPAD_LEFT, false); dirL = false; }
                    if (dirR) { setKey(KeyEvent.KEYCODE_DPAD_RIGHT, false); dirR = false; }
                    if (dirU) { setKey(KeyEvent.KEYCODE_DPAD_UP, false); dirU = false; }
                    if (dirD) { setKey(KeyEvent.KEYCODE_DPAD_DOWN, false); dirD = false; }
                    handled = true;
                }
                for (TouchBtn b : buttons) {
                    if (b.pid == pid) {
                        b.pid = -1;
                        setKey(b.keyCode, false);
                        handled = true;
                    }
                }
                if (action == MotionEvent.ACTION_UP) {
                    // Страховка от залипших кнопок
                    if (padPid != -1) {
                        padPid = -1;
                        stickDx = 0f;
                        stickDy = 0f;
                        if (dirL) { setKey(KeyEvent.KEYCODE_DPAD_LEFT, false); dirL = false; }
                        if (dirR) { setKey(KeyEvent.KEYCODE_DPAD_RIGHT, false); dirR = false; }
                        if (dirU) { setKey(KeyEvent.KEYCODE_DPAD_UP, false); dirU = false; }
                        if (dirD) { setKey(KeyEvent.KEYCODE_DPAD_DOWN, false); dirD = false; }
                    }
                    for (TouchBtn b : buttons) {
                        if (b.pid != -1) {
                            b.pid = -1;
                            setKey(b.keyCode, false);
                        }
                    }
                }
                if (handled) invalidate();
                return handled;
            }
            case MotionEvent.ACTION_CANCEL:
                releaseAll();
                return true;
            default:
                return false;
        }
    }

    private void showSettingsDialog() {
        releaseAll();
        float dp = getResources().getDisplayMetrics().density;
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(Math.round(20 * dp), Math.round(14 * dp), Math.round(20 * dp), Math.round(10 * dp));

        TextView vibeLbl = makeLabel("Сила вибрации: " + vibeStrength + "%");
        SeekBar vibeBar = new SeekBar(activity);
        vibeBar.setMax(100);
        vibeBar.setProgress(vibeStrength);
        vibeBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int p, boolean user) {
                vibeStrength = p;
                vibeLbl.setText("Сила вибрации: " + p + "%");
                if (user && p > 0) vibrateBtn(p);
            }
            public void onStartTrackingTouch(SeekBar s) {}
            public void onStopTrackingTouch(SeekBar s) { savePrefs(); }
        });

        TextView scaleLbl = makeLabel("Размер кнопок: " + Math.round(globalScale * 100) + "%");
        SeekBar scaleBar = new SeekBar(activity);
        scaleBar.setMax(75);
        scaleBar.setProgress(Math.round((globalScale - 0.65f) * 100));
        scaleBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int p, boolean user) {
                globalScale = 0.65f + p / 100f;
                scaleLbl.setText("Размер кнопок: " + Math.round(globalScale * 100) + "%");
                invalidate();
            }
            public void onStartTrackingTouch(SeekBar s) {}
            public void onStopTrackingTouch(SeekBar s) { savePrefs(); }
        });

        TextView alphaLbl = makeLabel("Прозрачность: " + uiAlphaPct + "%");
        SeekBar alphaBar = new SeekBar(activity);
        alphaBar.setMax(80);
        alphaBar.setProgress(uiAlphaPct - 20);
        alphaBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int p, boolean user) {
                uiAlphaPct = 20 + p;
                alphaLbl.setText("Прозрачность: " + uiAlphaPct + "%");
                applyStyle();
            }
            public void onStartTrackingTouch(SeekBar s) {}
            public void onStopTrackingTouch(SeekBar s) { savePrefs(); }
        });

        Switch swStick = new Switch(activity);
        swStick.setText("Аналоговый стик вместо крестовины");
        swStick.setChecked(stickMode);
        swStick.setPadding(0, Math.round(10 * dp), 0, Math.round(6 * dp));
        swStick.setOnCheckedChangeListener((btn, checked) -> {
            stickMode = checked;
            savePrefs();
            invalidate();
        });

        Switch swHints = new Switch(activity);
        swHints.setText("Подсказки клавиш (Z / X / A / S)");
        swHints.setChecked(showHints);
        swHints.setPadding(0, Math.round(6 * dp), 0, Math.round(6 * dp));
        swHints.setOnCheckedChangeListener((btn, checked) -> {
            showHints = checked;
            savePrefs();
            invalidate();
        });

        Switch swVis = new Switch(activity);
        swVis.setText("Показывать управление");
        swVis.setChecked(overlayVisible);
        swVis.setPadding(0, Math.round(6 * dp), 0, Math.round(6 * dp));
        swVis.setOnCheckedChangeListener((btn, checked) -> {
            overlayVisible = checked;
            savePrefs();
            invalidate();
        });

        root.addView(vibeLbl);
        root.addView(vibeBar);
        root.addView(scaleLbl);
        root.addView(scaleBar);
        root.addView(alphaLbl);
        root.addView(alphaBar);
        root.addView(swStick);
        root.addView(swHints);
        root.addView(swVis);

        ScrollView scroll = new ScrollView(activity);
        scroll.addView(root);

        new AlertDialog.Builder(activity)
                .setTitle("Настройки управления")
                .setView(scroll)
                .setPositiveButton("Готово", (d, w) -> savePrefs())
                .setNeutralButton("Двигать кнопки", (d, w) -> {
                    editMode = true;
                    invalidate();
                })
                .setNegativeButton("Сбросить", (d, w) -> resetLayout())
                .show();
    }

    private TextView makeLabel(String text) {
        TextView tv = new TextView(activity);
        tv.setText(text);
        tv.setTypeface(TF_BOLD);
        tv.setGravity(Gravity.START);
        int p = Math.round(6 * getResources().getDisplayMetrics().density);
        tv.setPadding(0, p, 0, p / 2);
        return tv;
    }

    private static float clamp(float v, float lo, float hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    private static int clampInt(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
