package com.iris.pachilevel;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Bundle;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

/** 1台分の水平器画面。撮影ボタンで その台・今日の日付 の X / Y を記録する。 */
public class LevelActivity extends Activity implements SensorEventListener {

    private SensorManager sm;
    private Sensor accel;
    private DataStore ds;
    private DataStore.Store store;
    private DataStore.Machine machine;
    private String unit;

    private LevelView level;
    private TextView xText, yText, status, hist;

    private float gx, gy, gz;
    private boolean hasData = false;
    private static final float ALPHA = 0.12f;

    private float curX, curY;
    private boolean wasLevel = false;
    private boolean capturing = false;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        Ui.window(this);

        ds = DataStore.get(this);
        store = ds.findStore(getIntent().getStringExtra("store"));
        unit = getIntent().getStringExtra("unit");
        if (store == null || unit == null) {
            finish();
            return;
        }
        machine = ds.findMachine(store, unit);
        sm = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
        accel = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.BG);

        // 上部：戻る＋台情報
        root.addView(Ui.topBar(this, unit + "番台", null));
        TextView name = Ui.text(this, (machine == null || machine.name.isEmpty() ? "" : machine.name + "　") + "／ " + store.name, 14, Ui.SUB);
        name.setGravity(Gravity.CENTER);
        name.setSingleLine(true);
        name.setPadding(Ui.dp(this, 12), 0, Ui.dp(this, 12), 0);
        root.addView(name);

        LinearLayout header = new LinearLayout(this);
        header.setPadding(Ui.dp(this, 12), Ui.dp(this, 8), Ui.dp(this, 12), 0);
        xText = angleText();
        yText = angleText();
        header.addView(xText, new LinearLayout.LayoutParams(0, -2, 1));
        header.addView(yText, new LinearLayout.LayoutParams(0, -2, 1));
        root.addView(header);

        status = Ui.text(this, "", 14, 0xFF9AA3AB);
        status.setGravity(Gravity.CENTER);
        root.addView(status);

        level = new LevelView(this);
        root.addView(level, new LinearLayout.LayoutParams(-1, 0, 1));

        hist = Ui.text(this, "", 14, 0xFFCFD6DC);
        hist.setGravity(Gravity.CENTER);
        hist.setPadding(Ui.dp(this, 12), Ui.dp(this, 4), Ui.dp(this, 12), Ui.dp(this, 4));
        hist.setOnClickListener(v -> showHistory());
        root.addView(hist);

        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(Ui.dp(this, 16), Ui.dp(this, 6), Ui.dp(this, 16), Ui.dp(this, 18));
        Button calib = Ui.button(this, "校正");
        calib.setOnClickListener(v -> showCalibration());
        Button next = Ui.button(this, "次の台 →");
        next.setOnClickListener(v -> goNext());
        View shutter = shutter();
        shutter.setOnClickListener(v -> capture());
        bar.addView(calib, new LinearLayout.LayoutParams(0, Ui.dp(this, 52), 1));
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(Ui.dp(this, 84), Ui.dp(this, 84));
        sp.leftMargin = Ui.dp(this, 16);
        sp.rightMargin = Ui.dp(this, 16);
        bar.addView(shutter, sp);
        bar.addView(next, new LinearLayout.LayoutParams(0, Ui.dp(this, 52), 1));
        root.addView(bar);

        setContentView(root);
        updateTexts();
        updateHistory();
        if (accel == null) status.setText("この端末には加速度センサーがありません");
    }

    private TextView angleText() {
        TextView t = new TextView(this);
        t.setGravity(Gravity.CENTER);
        t.setTextColor(Color.WHITE);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 34);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return t;
    }

    private View shutter() {
        TextView v = new TextView(this);
        v.setText("撮影");
        v.setGravity(Gravity.CENTER);
        v.setTextColor(Ui.BG);
        v.setTextSize(16);
        v.setTypeface(Typeface.DEFAULT_BOLD);
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(Color.WHITE);
        bg.setStroke(Ui.dp(this, 5), Ui.ACCENT);
        v.setBackground(bg);
        v.setClickable(true);
        v.setElevation(Ui.dp(this, 4));
        return v;
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (accel != null) sm.registerListener(this, accel, SensorManager.SENSOR_DELAY_GAME);
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (sm != null) sm.unregisterListener(this);
    }

    @Override
    public void onSensorChanged(SensorEvent e) {
        if (!hasData) {
            gx = e.values[0];
            gy = e.values[1];
            gz = e.values[2];
            hasData = true;
        } else {
            gx += ALPHA * (e.values[0] - gx);
            gy += ALPHA * (e.values[1] - gy);
            gz += ALPHA * (e.values[2] - gz);
        }
        if (capturing) return;
        float rawX = (float) Math.toDegrees(Math.atan2(gx, Math.sqrt(gy * gy + gz * gz)));
        float rawY = (float) Math.toDegrees(Math.atan2(gy, Math.sqrt(gx * gx + gz * gz)));
        curX = rawX - ds.offsetX;
        curY = rawY - ds.offsetY;
        level.setAngles(curX, curY);
        updateTexts();
        boolean isLevel = Math.abs(curX) <= LevelView.LEVEL_THRESHOLD && Math.abs(curY) <= LevelView.LEVEL_THRESHOLD;
        if (isLevel && !wasLevel && ds.vibrate) vibrate(40);
        wasLevel = isLevel;
    }

    @Override
    public void onAccuracyChanged(Sensor s, int a) {
    }

    private void updateTexts() {
        xText.setText("X  " + DataStore.fmt(curX) + "°");
        yText.setText("Y  " + DataStore.fmt(curY) + "°");
        boolean okX = Math.abs(curX) <= LevelView.LEVEL_THRESHOLD;
        boolean okY = Math.abs(curY) <= LevelView.LEVEL_THRESHOLD;
        xText.setTextColor(okX ? Ui.OK : Color.WHITE);
        yText.setTextColor(okY ? Ui.OK : Color.WHITE);
        if (!capturing && accel != null) status.setText(okX && okY ? "水平です" : "撮影ボタンで記録");
    }

    private void updateHistory() {
        List<DataStore.Record> list = ds.recordsOf(store, unit);
        if (list.isEmpty()) {
            hist.setText("この台の記録はまだありません");
        } else {
            DataStore.Record r = list.get(0);
            boolean today = r.date.equals(DataStore.today());
            hist.setText((today ? "今日記録済み " : "前回 ") + r.timeText() + "　" + r.angleText()
                    + "　（記録" + list.size() + "件 ▶）");
            hist.setTextColor(today ? Ui.OK : 0xFFCFD6DC);
        }
    }

    private void vibrate(long ms) {
        try {
            Vibrator v = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
            if (v != null && v.hasVibrator()) v.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE));
        } catch (Exception ignored) {
        }
    }

    private void capture() {
        if (capturing || !hasData) return;
        capturing = true;
        final double sx = DataStore.round1(curX);
        final double sy = DataStore.round1(curY);
        level.setFrozen(true);
        level.flash();
        vibrate(30);
        status.setText("撮影しました");

        String today = DataStore.today();
        String md = today.substring(5).replace('-', '/');
        StringBuilder msg = new StringBuilder();
        msg.append(md).append("　").append(unit).append("番台");
        if (machine != null && !machine.name.isEmpty()) msg.append("\n").append(machine.name);
        msg.append("\n\nX = ").append(DataStore.fmt(sx)).append("°\nY = ").append(DataStore.fmt(sy)).append("°");
        List<DataStore.Record> list = ds.recordsOf(store, unit);
        if (!list.isEmpty() && list.get(0).date.equals(today)) {
            msg.append("\n\n※今日はすでに記録があります。Excelには新しい方が入ります。");
        }

        AlertDialog dlg = new AlertDialog.Builder(this)
                .setTitle("この角度を記録しますか？")
                .setMessage(msg.toString())
                .setPositiveButton("記録", (d, w) -> {
                    ds.addRecord(store, unit, sx, sy);
                    Toast.makeText(this, unit + "番台を記録しました", Toast.LENGTH_SHORT).show();
                    finish();
                })
                .setNeutralButton("記録して次の台", (d, w) -> {
                    ds.addRecord(store, unit, sx, sy);
                    Toast.makeText(this, unit + "番台を記録しました", Toast.LENGTH_SHORT).show();
                    goNext();
                })
                .setNegativeButton("撮り直し", null)
                .create();
        dlg.setOnDismissListener(d -> {
            capturing = false;
            level.setFrozen(false);
            updateHistory();
        });
        dlg.show();
    }

    /** 台リストで次の台番号へ */
    private void goNext() {
        int idx = -1;
        for (int i = 0; i < store.machines.size(); i++) {
            if (store.machines.get(i).unit.equals(unit)) {
                idx = i;
                break;
            }
        }
        if (idx < 0 || idx + 1 >= store.machines.size()) {
            Toast.makeText(this, "最後の台です", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }
        Intent i = new Intent(this, LevelActivity.class);
        i.putExtra("store", store.id);
        i.putExtra("unit", store.machines.get(idx + 1).unit);
        startActivity(i);
        overridePendingTransition(0, 0);
        finish();
    }

    private void showHistory() {
        final List<DataStore.Record> list = ds.recordsOf(store, unit);
        if (list.isEmpty()) return;
        String[] items = new String[list.size()];
        for (int i = 0; i < list.size(); i++) {
            DataStore.Record r = list.get(i);
            items[i] = r.date + "  " + r.angleText();
        }
        new AlertDialog.Builder(this)
                .setTitle(unit + "番台の記録（タップで削除）")
                .setItems(items, (d, w) -> {
                    DataStore.Record r = list.get(w);
                    new AlertDialog.Builder(this)
                            .setMessage(r.date + "  " + r.angleText() + " を削除しますか？")
                            .setPositiveButton("削除", (d2, w2) -> {
                                ds.deleteRecord(r);
                                updateHistory();
                            })
                            .setNegativeButton("キャンセル", null)
                            .show();
                })
                .setNegativeButton("閉じる", null)
                .show();
    }

    private void showCalibration() {
        String vib = ds.vibrate ? "水平時の振動：オン → オフにする" : "水平時の振動：オフ → オンにする";
        String[] items = {"今の向きを 0° にする（校正）", "校正をリセット", vib};
        new AlertDialog.Builder(this)
                .setTitle("校正・設定")
                .setItems(items, (d, w) -> {
                    if (w == 0) {
                        ds.offsetX += curX;
                        ds.offsetY += curY;
                        Toast.makeText(this, "校正しました", Toast.LENGTH_SHORT).show();
                    } else if (w == 1) {
                        ds.offsetX = 0;
                        ds.offsetY = 0;
                        Toast.makeText(this, "校正をリセットしました", Toast.LENGTH_SHORT).show();
                    } else {
                        ds.vibrate = !ds.vibrate;
                    }
                    ds.save();
                })
                .setNegativeButton("閉じる", null)
                .show();
    }
}
