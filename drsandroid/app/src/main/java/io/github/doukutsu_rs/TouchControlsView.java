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
    private static final float BTN_MIN = 0.50f, BTN_MAX = 2.00f, PAD_MIN = 0.55f, PAD_MAX = 1.90f;

    private static class TouchBtn {
        final String id, label, hint, desc;
        final int keyCode;
        final float defNx, defNy, defScale;
        final boolean defEnabled, isPill, isEdit, isGear;
        float nx, ny, scale;
        boolean enabled;
        int pid = -1;
        final RectF rect = new RectF();
        TouchBtn(String id, String label, String hint, String desc, int keyCode,
                 float nx, float ny, float scale, boolean defEn,
                 boolean isPill, boolean isEdit, boolean isGear) {
            this.id = id; this.label = label; this.hint = hint; this.desc = desc;
            this.keyCode = keyCode; this.defNx = nx; this.defNy = ny; this.defScale = scale;
            this.nx = nx; this.ny = ny; this.scale = scale;
            this.defEnabled = defEn; this.enabled = defEn;
            this.isPill = isPill; this.isEdit = isEdit; this.isGear = isGear;
        }
    }

    private final GameActivity activity;
    private final SharedPreferences prefs;
    private final Vibrator vibrator;
    private final List<TouchBtn> buttons = new ArrayList<>();
    private final Map<Integer, Integer> keyRef = new HashMap<>();

    private float padNx = 0.145f, padNy = 0.72f, padScale = 1.0f;
    private boolean stickMode = false;
    private int padPid = -1;
    private float stickDx = 0f, stickDy = 0f;
    private boolean dirL, dirR, dirU, dirD;

    private boolean editMode = false, overlayVisible = true, showHints = true;
    private int uiAlphaPct = 100, vibeStrength = 45;
    private float globalScale = 1.0f;

    private TouchBtn selBtn = null, dragBtn = null;
    private boolean selPad = false, dragPad = false, dragSlider = false, pinchActive = false;
    private int dragPid = -1;
    private float dragOffX, dragOffY, pinchDist = 1f, pinchScale = 1f;

    private final RectF barRect = new RectF(), barHide = new RectF(), barAdd = new RectF();
    private final RectF barDone = new RectF(), barMinus = new RectF(), barPlus = new RectF(), barSlider = new RectF();

    private int m3Primary = 0xFFC9C4FF;
    private final Paint btnBg = new Paint(Paint.ANTI_ALIAS_FLAG), btnAct = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint btnStr = new Paint(Paint.ANTI_ALIAS_FLAG), editStr = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint selStr = new Paint(Paint.ANTI_ALIAS_FLAG), selGlow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint knobP = new Paint(Paint.ANTI_ALIAS_FLAG), knobRing = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint txtP = new Paint(Paint.ANTI_ALIAS_FLAG), badgeBg = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint badgeTxt = new Paint(Paint.ANTI_ALIAS_FLAG), padBg = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint padAct = new Paint(Paint.ANTI_ALIAS_FLAG), padStr = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint barBg = new Paint(Paint.ANTI_ALIAS_FLAG), barPill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint barDoneP = new Paint(Paint.ANTI_ALIAS_FLAG), barDel = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint barTrk = new Paint(Paint.ANTI_ALIAS_FLAG), barFill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint barTxt = new Paint(Paint.ANTI_ALIAS_FLAG), barTitle = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path arrow = new Path();
    private int viewW = 1, viewH = 1;
    private float unit = 100f;

    public TouchControlsView(GameActivity activity) {
        super(activity);
        this.activity = activity;
        this.prefs = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        this.vibrator = (Vibrator) activity.getSystemService(Context.VIBRATOR_SERVICE);
        setFocusable(false); setFocusableInTouchMode(false); setClickable(false);
        m3Primary = resolvePrimary(activity);
        initButtons(); loadPrefs(); initPaints();
    }

    private static int resolvePrimary(Context ctx) {
        if (Build.VERSION.SDK_INT >= 31) {
            try {
                int id = ctx.getResources().getIdentifier("system_accent1_200", "color", "android");
                if (id != 0) {
                    int c = ctx.getColor(id);
                    double lum = 0.299 * Color.red(c) + 0.587 * Color.green(c) + 0.114 * Color.blue(c);
                    if (lum >= 135.0) return 0xFF000000 | (c & 0x00FFFFFF);
                }
            } catch (Throwable ignored) {}
        }
        return 0xFFC9C4FF;
    }

    private void initButtons() {
        buttons.clear();
        buttons.add(new TouchBtn("jump", "ПРЫЖ", "Z", "ПРЫЖ (Z) — прыжок / ОК / диалог", KeyEvent.KEYCODE_Z, 0.875f, 0.785f, 1.18f, true, false, false, false));
        buttons.add(new TouchBtn("fire", "ОГОНЬ", "X", "ОГОНЬ (X) — стрельба / отмена", KeyEvent.KEYCODE_X, 0.765f, 0.655f, 1.12f, true, false, false, false));
        buttons.add(new TouchBtn("w_prev", "◀", "A", "Пред. оружие (A)", KeyEvent.KEYCODE_A, 0.760f, 0.855f, 0.74f, true, false, false, false));
        buttons.add(new TouchBtn("w_next", "▶", "S", "След. оружие (S)", KeyEvent.KEYCODE_S, 0.895f, 0.560f, 0.74f, true, false, false, false));
        buttons.add(new TouchBtn("pause", "❚❚", "Esc", "Пауза / меню (Esc)", KeyEvent.KEYCODE_ESCAPE, 0.060f, 0.085f, 0.90f, true, true, false, false));
        buttons.add(new TouchBtn("inv", "ИНВ", "Q", "Инвентарь / пропуск (Q)", KeyEvent.KEYCODE_Q, 0.735f, 0.085f, 0.95f, true, true, false, false));
        buttons.add(new TouchBtn("map", "КАРТА", "W", "Карта (W)", KeyEvent.KEYCODE_W, 0.825f, 0.085f, 0.95f, true, true, false, false));
        buttons.add(new TouchBtn("strafe", "СТРЕЙФ", "⇧", "СТРЕЙФ (LShift) — фиксация прицела", KeyEvent.KEYCODE_SHIFT_LEFT, 0.665f, 0.805f, 0.86f, false, false, false, false));
        buttons.add(new TouchBtn("down", "ВНИЗ", "↓", "ВНИЗ (↓) — двери / осмотр / диалог", KeyEvent.KEYCODE_DPAD_DOWN, 0.655f, 0.610f, 0.82f, false, false, false, false));
        buttons.add(new TouchBtn("up", "ВВЕРХ", "↑", "ВВЕРХ (↑) — прицел вверх", KeyEvent.KEYCODE_DPAD_UP, 0.655f, 0.435f, 0.80f, false, false, false, false));
        buttons.add(new TouchBtn("left", "ВЛЕВО", "←", "ВЛЕВО (←) — шаг влево", KeyEvent.KEYCODE_DPAD_LEFT, 0.255f, 0.860f, 0.78f, false, false, false, false));
        buttons.add(new TouchBtn("right", "ВПРАВО", "→", "ВПРАВО (→) — шаг вправо", KeyEvent.KEYCODE_DPAD_RIGHT, 0.365f, 0.860f, 0.78f, false, false, false, false));
        buttons.add(new TouchBtn("enter", "ВВОД", "↵", "ВВОД (Enter) — подтвердить / меню", KeyEvent.KEYCODE_ENTER, 0.560f, 0.860f, 0.84f, false, true, false, false));
        buttons.add(new TouchBtn("skip", "ПРОП", "Q", "ПРОПУСК катсцен (Q, удержание)", KeyEvent.KEYCODE_Q, 0.625f, 0.085f, 0.90f, false, true, false, false));
        buttons.add(new TouchBtn("fps", "FPS", "F11", "FPS / pacing (F11)", KeyEvent.KEYCODE_F11, 0.160f, 0.085f, 0.85f, false, true, false, false));
        buttons.add(new TouchBtn("god", "GOD", "F3", "Бессмертие (F3, debug)", KeyEvent.KEYCODE_F3, 0.255f, 0.085f, 0.85f, false, true, false, false));
        buttons.add(new TouchBtn("infb", "БУСТ", "F4", "Беск. бустер (F4, debug)", KeyEvent.KEYCODE_F4, 0.350f, 0.085f, 0.85f, false, true, false, false));
        buttons.add(new TouchBtn("spd_dn", "-СКР", "F8", "Скорость -0.1x (F8, debug)", KeyEvent.KEYCODE_F8, 0.310f, 0.185f, 0.82f, false, true, false, false));
        buttons.add(new TouchBtn("spd_1x", "1x", "F7", "Скорость 1.0x (F7, debug)", KeyEvent.KEYCODE_F7, 0.405f, 0.185f, 0.82f, false, true, false, false));
        buttons.add(new TouchBtn("spd_up", "+СКР", "F9", "Скорость +0.1x (F9, debug)", KeyEvent.KEYCODE_F9, 0.500f, 0.185f, 0.82f, false, true, false, false));
        buttons.add(new TouchBtn("hitbox", "ХИТ", "F10", "Хитбоксы (F10, debug)", KeyEvent.KEYCODE_F10, 0.445f, 0.085f, 0.85f, false, true, false, false));
        buttons.add(new TouchBtn("dbg", "DBG", "F12", "Отладчик (F12, debug)", KeyEvent.KEYCODE_F12, 0.535f, 0.085f, 0.85f, false, true, false, false));
        buttons.add(new TouchBtn("edit", "✎", "", "Настройка", -1, 0.900f, 0.085f, 0.85f, true, true, true, false));
        buttons.add(new TouchBtn("gear", "⚙", "", "Меню", -1, 0.955f, 0.085f, 0.85f, true, true, false, true));
    }

    private void initPaints() {
        btnStr.setStyle(Paint.Style.STROKE); editStr.setStyle(Paint.Style.STROKE);
        editStr.setPathEffect(new DashPathEffect(new float[]{10f, 8f}, 0f));
        selStr.setStyle(Paint.Style.STROKE); knobRing.setStyle(Paint.Style.STROKE);
        padStr.setStyle(Paint.Style.STROKE);
        txtP.setTypeface(TF_BOLD); txtP.setTextAlign(Paint.Align.CENTER);
        badgeTxt.setTypeface(TF_BOLD); badgeTxt.setTextAlign(Paint.Align.CENTER);
        barTxt.setTypeface(TF_BOLD); barTxt.setTextAlign(Paint.Align.CENTER);
        barTitle.setTypeface(TF_BOLD); barTitle.setTextAlign(Paint.Align.LEFT);
        applyStyle();
    }

    private void applyStyle() {
        float a = clampInt(uiAlphaPct, 20, 100) / 100f;
        int acc = m3Primary & 0x00FFFFFF;
        btnBg.setColor((Math.round(0x52 * a) << 24) | 0x1D1B24);
        btnAct.setColor((Math.round(0xA4 * a) << 24) | 0x6D66CC);
        btnStr.setColor((Math.round(0x90 * a) << 24) | 0xE4DFF6);
        editStr.setColor((0xD8 << 24) | acc);
        selStr.setColor(0xFF000000 | acc);
        selGlow.setColor((0x38 << 24) | acc);
        knobP.setColor((Math.round(0xAD * a) << 24) | 0xEFEBFF);
        knobRing.setColor((Math.round(0xE0 * a) << 24) | 0xFFFFFF);
        txtP.setColor((Math.round(0xF2 * a) << 24) | 0xF5F2FC);
        badgeBg.setColor((Math.round(0xDA * a) << 24) | 0x262431);
        badgeTxt.setColor((Math.round(0xEE * a) << 24) | 0xEDE8FA);
        padBg.setColor((Math.round(0x46 * a) << 24) | 0x1D1B24);
        padAct.setColor((Math.round(0x96 * a) << 24) | 0x6D66CC);
        padStr.setColor((Math.round(0x7E * a) << 24) | 0xE4DFF6);
        barBg.setColor(0xEA1D1B24); barPill.setColor(0xFF332F42);
        barDoneP.setColor(0xFF6D66CC); barDel.setColor(0xFF7A3548);
        barTrk.setColor(0xFF3D3950); barFill.setColor(0xFF000000 | acc);
        barTxt.setColor(0xFFF5F2FC); barTitle.setColor(0xFFF5F2FC);
        float dp = getResources().getDisplayMetrics().density;
        btnStr.setStrokeWidth(Math.max(1.5f, 1.4f * dp));
        padStr.setStrokeWidth(Math.max(1.5f, 1.3f * dp));
        editStr.setStrokeWidth(Math.max(2f, 1.8f * dp));
        selStr.setStrokeWidth(Math.max(2.6f, 2.5f * dp));
        knobRing.setStrokeWidth(Math.max(2f, 1.6f * dp));
        invalidate();
    }

    private void loadPrefs() {
        stickMode = prefs.getBoolean("stick_mode", false);
        showHints = prefs.getBoolean("show_hints", true);
        overlayVisible = prefs.getBoolean("visible", true);
        uiAlphaPct = clampInt(prefs.getInt("alpha", 100), 20, 100);
        vibeStrength = clampInt(prefs.getInt("vibe", 45), 0, 100);
        globalScale = clamp(prefs.getFloat("scale", 1.0f), 0.60f, 1.60f);
        padNx = prefs.getFloat("pad_nx", 0.145f);
        padNy = prefs.getFloat("pad_ny", 0.72f);
        padScale = clamp(prefs.getFloat("pad_scale", 1.0f), PAD_MIN, PAD_MAX);
        for (TouchBtn b : buttons) {
            b.nx = prefs.getFloat("b_" + b.id + "_nx", b.defNx);
            b.ny = prefs.getFloat("b_" + b.id + "_ny", b.defNy);
            b.scale = clamp(prefs.getFloat("b_" + b.id + "_sc", b.defScale), BTN_MIN, BTN_MAX);
            b.enabled = (b.isEdit || b.isGear) || prefs.getBoolean("b_" + b.id + "_en", b.defEnabled);
        }
    }

    private void savePrefs() {
        SharedPreferences.Editor e = prefs.edit();
        e.putBoolean("stick_mode", stickMode).putBoolean("show_hints", showHints)
         .putBoolean("visible", overlayVisible).putInt("alpha", uiAlphaPct)
         .putInt("vibe", vibeStrength).putFloat("scale", globalScale)
         .putFloat("pad_nx", padNx).putFloat("pad_ny", padNy).putFloat("pad_scale", padScale);
        for (TouchBtn b : buttons) {
            e.putFloat("b_" + b.id + "_nx", b.nx).putFloat("b_" + b.id + "_ny", b.ny)
             .putFloat("b_" + b.id + "_sc", b.scale).putBoolean("b_" + b.id + "_en", b.enabled);
        }
        e.apply();
    }

    private void resetLayout() {
        padNx = 0.145f; padNy = 0.72f; padScale = 1.0f; globalScale = 1.0f;
        selBtn = null; selPad = false;
        for (TouchBtn b : buttons) {
            b.nx = b.defNx; b.ny = b.defNy; b.scale = b.defScale;
            b.enabled = b.isEdit || b.isGear || b.defEnabled;
        }
        savePrefs(); invalidate();
    }

    private void ensureSel() {
        if (selPad || (selBtn != null && selBtn.enabled)) return;
        for (TouchBtn b : buttons) {
            if (b.enabled && !b.isEdit && !b.isGear) { selBtn = b; selPad = false; return; }
        }
        selBtn = null; selPad = true;
    }

    private float selScale() { return selPad ? padScale : (selBtn != null ? selBtn.scale : 1f); }
    private float selMin() { return selPad ? PAD_MIN : BTN_MIN; }
    private float selMax() { return selPad ? PAD_MAX : BTN_MAX; }
    private void setSelScale(float v) {
        if (selPad) padScale = clamp(v, PAD_MIN, PAD_MAX);
        else if (selBtn != null) selBtn.scale = clamp(v, BTN_MIN, BTN_MAX);
        invalidate();
    }
    private boolean canHideSel() { return !selPad && selBtn != null && !selBtn.isEdit && !selBtn.isGear; }

    private void vibrateBtn(int str) {
        if (str <= 0 || vibrator == null) return;
        try {
            if (!vibrator.hasVibrator()) return;
            long d = Math.max(8L, Math.round(6f + str * 0.28f));
            if (Build.VERSION.SDK_INT >= 26) {
                int amp = vibrator.hasAmplitudeControl() ? clampInt((str * 255) / 100, 1, 255) : VibrationEffect.DEFAULT_AMPLITUDE;
                vibrator.vibrate(VibrationEffect.createOneShot(d, amp));
            } else vibrator.vibrate(d);
        } catch (Throwable ignored) {}
    }

    private void setKey(int keyCode, boolean down) {
        if (keyCode <= 0) return;
        int cur = keyRef.containsKey(keyCode) ? keyRef.get(keyCode) : 0;
        if (down) {
            keyRef.put(keyCode, cur + 1);
            if (cur == 0) try { SDLActivity.onNativeKeyDown(keyCode); } catch (Throwable ignored) {}
        } else if (cur <= 1) {
            keyRef.remove(keyCode);
            if (cur > 0) try { SDLActivity.onNativeKeyUp(keyCode); } catch (Throwable ignored) {}
        } else keyRef.put(keyCode, cur - 1);
    }

    public void releaseAll() {
        for (TouchBtn b : buttons) b.pid = -1;
        padPid = -1; stickDx = 0f; stickDy = 0f; dirL = dirR = dirU = dirD = false;
        for (Integer c : new ArrayList<>(keyRef.keySet())) try { SDLActivity.onNativeKeyUp(c); } catch (Throwable ignored) {}
        keyRef.clear(); invalidate();
    }

    private float padR() { return unit * 1.18f * padScale * globalScale; }
    private float padCx() { return padNx * viewW; }
    private float padCy() { return padNy * viewH; }

    private void updateRect(TouchBtn b) {
        float cx = b.nx * viewW, cy = b.ny * viewH;
        if (b.isPill) {
            float gs = clamp(globalScale, 0.75f, 1.35f);
            float hh = unit * 0.25f * b.scale * gs;
            float hw = (b.label.length() <= 2 ? unit * 0.30f : unit * (0.20f + b.label.length() * 0.088f)) * b.scale * gs;
            b.rect.set(cx - hw, cy - hh, cx + hw, cy + hh);
        } else {
            float r = unit * 0.56f * b.scale * globalScale;
            b.rect.set(cx - r, cy - r, cx + r, cy + r);
        }
    }

    private void updateBarRects() {
        ensureSel();
        float bw = Math.min(viewW * 0.80f, unit * 4.55f), bh = unit * 0.96f;
        float selNy = selPad ? padNy : (selBtn != null ? selBtn.ny : 0.7f);
        float bx = (viewW - bw) * 0.5f, by = selNy < 0.45f ? viewH - bh - unit * 0.16f : unit * 0.14f;
        barRect.set(bx, by, bx + bw, by + bh);
        float p = unit * 0.10f, top = by + p, rh = (bh - p * 3f) * 0.5f, r = bx + bw - p;
        barDone.set(r - unit * 0.56f, top, r, top + rh); r = barDone.left - p * 0.7f;
        barAdd.set(r - unit * 0.74f, top, r, top + rh); r = barAdd.left - p * 0.7f;
        barHide.set(r - unit * 0.46f, top, r, top + rh);
        float bot = top + rh + p, sw = unit * 0.52f;
        barMinus.set(bx + p, bot, bx + p + sw, bot + rh);
        barPlus.set(bx + bw - p - sw, bot, bx + bw - p, bot + rh);
        barSlider.set(barMinus.right + p, bot, barPlus.left - p, bot + rh);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        viewW = Math.max(1, w); viewH = Math.max(1, h);
        unit = Math.min(viewW, viewH) * 0.145f;
        applyStyle();
    }

    @Override
    protected void onDraw(Canvas c) {
        super.onDraw(c);
        if (viewW <= 1 || viewH <= 1) return;
        for (TouchBtn b : buttons) if (b.enabled) updateRect(b);
        if (overlayVisible || editMode) drawPad(c);
        for (TouchBtn b : buttons) {
            if (!b.enabled) continue;
            if (!overlayVisible && !editMode && !b.isGear && !b.isEdit) continue;
            drawBtn(c, b);
        }
        if (editMode) drawBar(c);
    }

    private void drawPad(Canvas c) {
        float cx = padCx(), cy = padCy(), R = padR();
        boolean isSel = editMode && selPad;
        if (isSel) c.drawCircle(cx, cy, R * 1.12f, selGlow);
        Paint st = isSel ? selStr : (editMode ? editStr : padStr);
        if (stickMode) {
            c.drawCircle(cx, cy, R, padBg); c.drawCircle(cx, cy, R, st);
            float mo = R * 0.52f, kx = cx + stickDx * mo, ky = cy + stickDy * mo, kr = R * 0.42f;
            c.drawCircle(kx, ky, kr, padPid != -1 ? padAct : knobP); c.drawCircle(kx, ky, kr, knobRing);
        } else {
            c.drawCircle(cx, cy, R * 1.03f, padBg); c.drawCircle(cx, cy, R * 1.03f, st);
            float al = R * 0.56f, ah = R * 0.30f, g = R * 0.18f;
            drawArm(c, cx, cy - g - al * 0.5f, ah, al * 0.5f, dirU, 0);
            drawArm(c, cx, cy + g + al * 0.5f, ah, al * 0.5f, dirD, 180);
            drawArm(c, cx - g - al * 0.5f, cy, al * 0.5f, ah, dirL, -90);
            drawArm(c, cx + g + al * 0.5f, cy, al * 0.5f, ah, dirR, 90);
        }
    }

    private void drawArm(Canvas c, float cx, float cy, float hw, float hh, boolean act, float deg) {
        RectF r = new RectF(cx - hw, cy - hh, cx + hw, cy + hh);
        float rad = Math.min(hw, hh) * 0.55f;
        c.drawRoundRect(r, rad, rad, act ? padAct : btnBg);
        c.drawRoundRect(r, rad, rad, btnStr);
        c.save(); c.translate(cx, cy); c.rotate(deg);
        float s = Math.min(hw, hh) * 0.36f;
        arrow.reset(); arrow.moveTo(0f, -s * 0.9f); arrow.lineTo(-s, s * 0.7f); arrow.lineTo(s, s * 0.7f); arrow.close();
        c.drawPath(arrow, txtP); c.restore();
    }

    private void drawBtn(Canvas c, TouchBtn b) {
        boolean pr = b.pid != -1 || (b.isEdit && editMode);
        boolean isSel = editMode && !selPad && selBtn == b;
        float cx = b.rect.centerX(), cy = b.rect.centerY();
        c.save();
        if (pr && !editMode) c.scale(0.93f, 0.93f, cx, cy);
        Paint st = isSel ? selStr : (editMode ? editStr : btnStr);
        if (b.isPill) {
            float rad = b.rect.height() * 0.5f;
            if (isSel) {
                float g = unit * 0.05f;
                c.drawRoundRect(new RectF(b.rect.left - g, b.rect.top - g, b.rect.right + g, b.rect.bottom + g), rad + g, rad + g, selGlow);
            }
            c.drawRoundRect(b.rect, rad, rad, pr ? btnAct : btnBg);
            c.drawRoundRect(b.rect, rad, rad, st);
            txtP.setTextSize(b.rect.height() * (b.label.length() <= 2 ? 0.46f : 0.40f));
            drawCtr(c, b.label, b.rect, txtP);
        } else {
            float r = b.rect.width() * 0.5f;
            if (isSel) c.drawCircle(cx, cy, r * 1.13f, selGlow);
            c.drawCircle(cx, cy, r, pr ? btnAct : btnBg);
            c.drawCircle(cx, cy, r, st);
            int l = b.label.length();
            txtP.setTextSize(r * (l <= 1 ? 0.78f : l <= 2 ? 0.58f : l <= 4 ? 0.40f : l <= 5 ? 0.34f : 0.28f));
            drawCtr(c, b.label, b.rect, txtP);
            if (showHints && b.hint != null && !b.hint.isEmpty()) {
                float br = r * 0.26f, bx = cx + r * 0.68f, by = cy - r * 0.68f;
                c.drawCircle(bx, by, br, badgeBg); c.drawCircle(bx, by, br, btnStr);
                badgeTxt.setTextSize(br * (b.hint.length() >= 3 ? 0.78f : 1.10f));
                c.drawText(b.hint, bx, by - (badgeTxt.descent() + badgeTxt.ascent()) * 0.5f, badgeTxt);
            }
        }
        c.restore();
    }

    private void drawBar(Canvas c) {
        updateBarRects();
        float rad = unit * 0.22f;
        c.drawRoundRect(barRect, rad, rad, barBg); c.drawRoundRect(barRect, rad, rad, selStr);
        String t = (selPad ? (stickMode ? "СТИК" : "КРЕСТ") : (selBtn != null ? selBtn.label : "—")) + "  " + Math.round(selScale() * 100f) + "%";
        barTitle.setTextSize(unit * 0.22f);
        c.drawText(t, barRect.left + unit * 0.16f, barDone.centerY() - (barTitle.descent() + barTitle.ascent()) * 0.5f, barTitle);
        float pr = barDone.height() * 0.45f;
        barTxt.setTextSize(unit * 0.20f);
        c.drawRoundRect(barHide, pr, pr, canHideSel() ? barDel : barTrk); drawCtr(c, "×", barHide, barTxt);
        c.drawRoundRect(barAdd, pr, pr, barPill); drawCtr(c, "+Кн", barAdd, barTxt);
        c.drawRoundRect(barDone, pr, pr, barDoneP); drawCtr(c, "✓", barDone, barTxt);
        float sr = barMinus.height() * 0.45f;
        barTxt.setTextSize(unit * 0.26f);
        c.drawRoundRect(barMinus, sr, sr, barPill); drawCtr(c, "−", barMinus, barTxt);
        c.drawRoundRect(barPlus, sr, sr, barPill); drawCtr(c, "+", barPlus, barTxt);
        float th = Math.max(6f, unit * 0.08f), sy = barSlider.centerY();
        c.drawRoundRect(new RectF(barSlider.left, sy - th * 0.5f, barSlider.right, sy + th * 0.5f), th * 0.5f, th * 0.5f, barTrk);
        float f = clamp((selScale() - selMin()) / (selMax() - selMin()), 0f, 1f), kx = barSlider.left + f * barSlider.width();
        c.drawRoundRect(new RectF(barSlider.left, sy - th * 0.5f, kx, sy + th * 0.5f), th * 0.5f, th * 0.5f, barFill);
        c.drawCircle(kx, sy, unit * 0.145f, barFill); c.drawCircle(kx, sy, unit * 0.145f, btnStr);
    }

    private void drawCtr(Canvas c, String s, RectF r, Paint p) {
        c.drawText(s, r.centerX(), r.centerY() - (p.descent() + p.ascent()) * 0.5f, p);
    }

    private TouchBtn findBtn(float x, float y) {
        for (int i = buttons.size() - 1; i >= 0; i--) {
            TouchBtn b = buttons.get(i);
            if (!b.enabled || (!overlayVisible && !editMode && !b.isGear && !b.isEdit)) continue;
            updateRect(b);
            if (b.isPill) {
                float p = unit * 0.08f;
                if (x >= b.rect.left - p && x <= b.rect.right + p && y >= b.rect.top - p && y <= b.rect.bottom + p) return b;
            } else {
                float dx = x - b.rect.centerX(), dy = y - b.rect.centerY(), hr = b.rect.width() * 0.56f;
                if (dx * dx + dy * dy <= hr * hr) return b;
            }
        }
        return null;
    }

    private boolean isInPad(float x, float y) {
        if (!overlayVisible && !editMode) return false;
        float dx = x - padCx(), dy = y - padCy(), hr = padR() * 1.18f;
        return dx * dx + dy * dy <= hr * hr;
    }

    private void updatePadDirs(float x, float y, boolean first) {
        float dx = x - padCx(), dy = y - padCy(), R = padR(), dist = (float) Math.hypot(dx, dy), mo = R * 0.52f;
        if (dist > 0.001f) { float cl = Math.min(dist, mo) / dist; stickDx = (dx * cl) / mo; stickDy = (dy * cl) / mo; }
        else { stickDx = 0f; stickDy = 0f; }
        boolean nl = false, nr = false, nu = false, nd = false;
        if (dist > R * 0.22f) {
            float ang = (float) Math.toDegrees(Math.atan2(dy, dx));
            if (ang >= -67.5f && ang <= 67.5f) nr = true;
            if (ang >= 112.5f || ang <= -112.5f) nl = true;
            if (ang >= -157.5f && ang <= -22.5f) nu = true;
            if (ang >= 22.5f && ang <= 157.5f) nd = true;
        }
        boolean ch = nl != dirL || nr != dirR || nu != dirU || nd != dirD;
        if (nl != dirL) { setKey(KeyEvent.KEYCODE_DPAD_LEFT, nl); dirL = nl; }
        if (nr != dirR) { setKey(KeyEvent.KEYCODE_DPAD_RIGHT, nr); dirR = nr; }
        if (nu != dirU) { setKey(KeyEvent.KEYCODE_DPAD_UP, nu); dirU = nu; }
        if (nd != dirD) { setKey(KeyEvent.KEYCODE_DPAD_DOWN, nd); dirD = nd; }
        if (first && ch) vibrateBtn(Math.round(vibeStrength * 0.85f));
        else if (ch && (nl || nr || nu || nd)) vibrateBtn(Math.round(vibeStrength * 0.48f));
    }

    private float fDist(MotionEvent e) {
        return e.getPointerCount() < 2 ? 1f : Math.max(1f, (float) Math.hypot(e.getX(0) - e.getX(1), e.getY(0) - e.getY(1)));
    }

    private boolean handleEdit(MotionEvent e, int act, int idx, int pid) {
        updateBarRects();
        if (act == MotionEvent.ACTION_DOWN) {
            float x = e.getX(idx), y = e.getY(idx);
            pinchActive = false; dragSlider = false;
            if (barDone.contains(x, y)) { editMode = false; savePrefs(); vibrateBtn(vibeStrength); invalidate(); return true; }
            if (barAdd.contains(x, y)) { vibrateBtn(vibeStrength); showAddDialog(); return true; }
            if (barHide.contains(x, y)) {
                if (canHideSel() && selBtn != null) { selBtn.enabled = false; selBtn = null; ensureSel(); savePrefs(); vibrateBtn(vibeStrength); invalidate(); }
                return true;
            }
            if (barMinus.contains(x, y)) { setSelScale(selScale() - 0.05f); savePrefs(); vibrateBtn(Math.round(vibeStrength * 0.5f)); return true; }
            if (barPlus.contains(x, y)) { setSelScale(selScale() + 0.05f); savePrefs(); vibrateBtn(Math.round(vibeStrength * 0.5f)); return true; }
            if (x >= barSlider.left - unit * 0.14f && x <= barSlider.right + unit * 0.14f && y >= barSlider.top - unit * 0.08f && y <= barSlider.bottom + unit * 0.08f) {
                dragPid = pid; dragSlider = true;
                setSelScale(selMin() + clamp((x - barSlider.left) / Math.max(1f, barSlider.width()), 0f, 1f) * (selMax() - selMin()));
                vibrateBtn(Math.round(vibeStrength * 0.4f)); return true;
            }
            if (barRect.contains(x, y)) return true;
            TouchBtn b = findBtn(x, y);
            if (b != null && b.isEdit) { editMode = false; savePrefs(); vibrateBtn(vibeStrength); invalidate(); return true; }
            if (b != null && b.isGear) { vibrateBtn(vibeStrength); showSettings(); return true; }
            if (b != null) { selBtn = b; selPad = false; dragPid = pid; dragBtn = b; dragPad = false; dragOffX = x - b.nx * viewW; dragOffY = y - b.ny * viewH; vibrateBtn(Math.round(vibeStrength * 0.6f)); invalidate(); return true; }
            if (isInPad(x, y)) { selBtn = null; selPad = true; dragPid = pid; dragPad = true; dragBtn = null; dragOffX = x - padCx(); dragOffY = y - padCy(); vibrateBtn(Math.round(vibeStrength * 0.6f)); invalidate(); return true; }
            return true;
        } else if (act == MotionEvent.ACTION_POINTER_DOWN && e.getPointerCount() >= 2 && !dragSlider) {
            pinchActive = true; pinchDist = fDist(e); pinchScale = selScale(); dragBtn = null; dragPad = false; return true;
        } else if (act == MotionEvent.ACTION_MOVE) {
            if (pinchActive && e.getPointerCount() >= 2) { setSelScale(pinchScale * (fDist(e) / pinchDist)); return true; }
            if (dragPid != -1) {
                int pi = e.findPointerIndex(dragPid);
                if (pi >= 0) {
                    if (dragSlider) setSelScale(selMin() + clamp((e.getX(pi) - barSlider.left) / Math.max(1f, barSlider.width()), 0f, 1f) * (selMax() - selMin()));
                    else {
                        float nx = clamp((e.getX(pi) - dragOffX) / viewW, 0.04f, 0.96f), ny = clamp((e.getY(pi) - dragOffY) / viewH, 0.06f, 0.94f);
                        if (dragBtn != null) { dragBtn.nx = nx; dragBtn.ny = ny; } else if (dragPad) { padNx = nx; padNy = ny; }
                        invalidate();
                    }
                }
            }
            return true;
        } else if (act == MotionEvent.ACTION_POINTER_UP || act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL) {
            if (act == MotionEvent.ACTION_POINTER_UP && e.getPointerCount() <= 2) pinchActive = false;
            if (act != MotionEvent.ACTION_POINTER_UP) pinchActive = false;
            if (pid == dragPid || act != MotionEvent.ACTION_POINTER_UP) { dragPid = -1; dragBtn = null; dragPad = false; dragSlider = false; }
            savePrefs(); return true;
        }
        return true;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        int act = e.getActionMasked(), idx = e.getActionIndex(), pid = e.getPointerId(idx);
        if (editMode) return handleEdit(e, act, idx, pid);
        switch (act) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_POINTER_DOWN: {
                float x = e.getX(idx), y = e.getY(idx);
                TouchBtn b = findBtn(x, y);
                if (b != null) {
                    if (b.isEdit) { releaseAll(); editMode = true; ensureSel(); vibrateBtn(vibeStrength); invalidate(); return true; }
                    if (b.isGear) { vibrateBtn(vibeStrength); showSettings(); return true; }
                    if (b.pid == -1) { b.pid = pid; setKey(b.keyCode, true); vibrateBtn(vibeStrength); invalidate(); }
                    return true;
                }
                if (padPid == -1 && isInPad(x, y)) { padPid = pid; updatePadDirs(x, y, true); invalidate(); return true; }
                return false;
            }
            case MotionEvent.ACTION_MOVE:
                if (padPid != -1) { int pi = e.findPointerIndex(padPid); if (pi >= 0) { updatePadDirs(e.getX(pi), e.getY(pi), false); invalidate(); return true; } }
                return false;
            case MotionEvent.ACTION_POINTER_UP:
            case MotionEvent.ACTION_UP: {
                boolean h = false;
                if (pid == padPid) {
                    padPid = -1; stickDx = 0f; stickDy = 0f;
                    if (dirL) { setKey(KeyEvent.KEYCODE_DPAD_LEFT, false); dirL = false; }
                    if (dirR) { setKey(KeyEvent.KEYCODE_DPAD_RIGHT, false); dirR = false; }
                    if (dirU) { setKey(KeyEvent.KEYCODE_DPAD_UP, false); dirU = false; }
                    if (dirD) { setKey(KeyEvent.KEYCODE_DPAD_DOWN, false); dirD = false; }
                    h = true;
                }
                for (TouchBtn b : buttons) if (b.pid == pid) { b.pid = -1; setKey(b.keyCode, false); h = true; }
                if (act == MotionEvent.ACTION_UP) releaseAll();
                if (h) invalidate();
                return h;
            }
            case MotionEvent.ACTION_CANCEL: releaseAll(); return true;
            default: return false;
        }
    }

    private void showAddDialog() {
        releaseAll();
        final List<TouchBtn> list = new ArrayList<>();
        for (TouchBtn b : buttons) if (!b.isEdit && !b.isGear) list.add(b);
        String[] names = new String[list.size()];
        boolean[] chk = new boolean[list.size()];
        for (int i = 0; i < list.size(); i++) { names[i] = list.get(i).desc; chk[i] = list.get(i).enabled; }
        new AlertDialog.Builder(activity)
                .setTitle("Кнопки игры (добавить / убрать)")
                .setMultiChoiceItems(names, chk, (d, w, on) -> {
                    TouchBtn b = list.get(w); b.enabled = on;
                    if (on) { selBtn = b; selPad = false; } else if (selBtn == b) { selBtn = null; ensureSel(); }
                    savePrefs(); invalidate();
                })
                .setPositiveButton("Готово", (d, w) -> { savePrefs(); invalidate(); })
                .setNeutralButton("Двигать / размер", (d, w) -> { savePrefs(); editMode = true; ensureSel(); invalidate(); })
                .show();
    }

    private void showSettings() {
        releaseAll();
        float dp = getResources().getDisplayMetrics().density;
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(Math.round(20 * dp), Math.round(14 * dp), Math.round(20 * dp), Math.round(10 * dp));

        TextView vl = mkLbl("Сила вибрации: " + vibeStrength + "%");
        SeekBar vb = mkBar(100, vibeStrength, (p, u) -> { vibeStrength = p; vl.setText("Сила вибрации: " + p + "%"); if (u && p > 0) vibrateBtn(p); });
        TextView sl = mkLbl("Общий размер кнопок: " + Math.round(globalScale * 100) + "%");
        SeekBar sb = mkBar(100, Math.round((globalScale - 0.60f) * 100), (p, u) -> { globalScale = 0.60f + p / 100f; sl.setText("Общий размер кнопок: " + Math.round(globalScale * 100) + "%"); invalidate(); });
        TextView pl = mkLbl("Размер стика / крестовины: " + Math.round(padScale * 100) + "%");
        SeekBar pb = mkBar(Math.round((PAD_MAX - PAD_MIN) * 100), Math.round((padScale - PAD_MIN) * 100), (p, u) -> { padScale = PAD_MIN + p / 100f; pl.setText("Размер стика / крестовины: " + Math.round(padScale * 100) + "%"); invalidate(); });
        TextView al = mkLbl("Прозрачность: " + uiAlphaPct + "%");
        SeekBar ab = mkBar(80, uiAlphaPct - 20, (p, u) -> { uiAlphaPct = 20 + p; al.setText("Прозрачность: " + uiAlphaPct + "%"); applyStyle(); });

        root.addView(vl); root.addView(vb); root.addView(sl); root.addView(sb);
        root.addView(pl); root.addView(pb); root.addView(al); root.addView(ab);
        root.addView(mkSw("Аналоговый стик вместо крестовины", stickMode, on -> { stickMode = on; savePrefs(); invalidate(); }));
        root.addView(mkSw("Подсказки клавиш (Z / X / A / S)", showHints, on -> { showHints = on; savePrefs(); invalidate(); }));
        root.addView(mkSw("Показывать управление", overlayVisible, on -> { overlayVisible = on; savePrefs(); invalidate(); }));

        ScrollView sv = new ScrollView(activity); sv.addView(root);
        new AlertDialog.Builder(activity)
                .setTitle("Настройки управления").setView(sv)
                .setPositiveButton("Двигать / размер", (d, w) -> { savePrefs(); editMode = true; ensureSel(); invalidate(); })
                .setNeutralButton("Добавить кнопки", (d, w) -> showAddDialog())
                .setNegativeButton("Сбросить", (d, w) -> resetLayout()).show();
    }

    private interface IntCb { void run(int p, boolean u); }
    private interface BoolCb { void run(boolean on); }

    private SeekBar mkBar(int max, int val, IntCb cb) {
        SeekBar b = new SeekBar(activity); b.setMax(max); b.setProgress(val);
        b.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int p, boolean u) { cb.run(p, u); }
            public void onStartTrackingTouch(SeekBar s) {}
            public void onStopTrackingTouch(SeekBar s) { savePrefs(); }
        });
        return b;
    }

    private Switch mkSw(String text, boolean checked, BoolCb cb) {
        Switch sw = new Switch(activity); sw.setText(text); sw.setChecked(checked);
        int p = Math.round(6 * getResources().getDisplayMetrics().density);
        sw.setPadding(0, p, 0, p);
        sw.setOnCheckedChangeListener((b, on) -> cb.run(on));
        return sw;
    }

    private TextView mkLbl(String text) {
        TextView tv = new TextView(activity); tv.setText(text); tv.setTypeface(TF_BOLD); tv.setGravity(Gravity.START);
        int p = Math.round(6 * getResources().getDisplayMetrics().density);
        tv.setPadding(0, p, 0, p / 2); return tv;
    }

    private static float clamp(float v, float lo, float hi) { return Math.max(lo, Math.min(hi, v)); }
    private static int clampInt(int v, int lo, int hi) { return Math.max(lo, Math.min(hi, v)); }
}
