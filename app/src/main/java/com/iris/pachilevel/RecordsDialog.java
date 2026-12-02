package com.iris.pachilevel;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;

import java.util.List;

/** 「○番台の記録」一覧。各記録の横のプルダウンで判定（／・A・B・C・D・X）を選ぶ。 */
public class RecordsDialog {

    public static void show(Activity a, DataStore.Store store, String unit, Runnable onChange) {
        DataStore ds = DataStore.get(a);
        List<DataStore.Record> list = ds.recordsOf(store, unit);
        if (list.isEmpty()) {
            new AlertDialog.Builder(a).setMessage(unit + "番台の記録はまだありません").setPositiveButton("OK", null).show();
            return;
        }

        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(Ui.dp(a, 16), Ui.dp(a, 4), Ui.dp(a, 16), Ui.dp(a, 4));

        TextView guide = new TextView(a);
        guide.setText("A 超いい台 ／ B いい台 ／ C プラマイゼロ ／ D ダメな台 ／ X 判定不明");
        guide.setTextSize(12);
        guide.setPadding(0, 0, 0, Ui.dp(a, 6));
        box.addView(guide);

        final AlertDialog[] holder = new AlertDialog[1];

        for (DataStore.Record r : list) {
            LinearLayout row = new LinearLayout(a);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, Ui.dp(a, 6), 0, Ui.dp(a, 6));

            LinearLayout col = new LinearLayout(a);
            col.setOrientation(LinearLayout.VERTICAL);
            TextView date = new TextView(a);
            date.setText(r.date.replace('-', '/') + "  " + r.timeText().substring(r.timeText().indexOf(' ') + 1));
            date.setTextSize(13);
            TextView ang = new TextView(a);
            ang.setText(r.angleText());
            ang.setTextSize(17);
            ang.setTypeface(Typeface.DEFAULT_BOLD);
            col.addView(date);
            col.addView(ang);
            row.addView(col, new LinearLayout.LayoutParams(0, -2, 1));

            Spinner sp = new Spinner(a, Spinner.MODE_DROPDOWN);
            ArrayAdapter<String> ad = new ArrayAdapter<String>(a, android.R.layout.simple_spinner_item, DataStore.GRADE_LABELS) {
                @Override
                public View getView(int pos, View cv, ViewGroup parent) {
                    // 閉じているときは記号だけ大きく表示
                    TextView t = (TextView) super.getView(pos, cv, parent);
                    String g = DataStore.GRADES[pos];
                    t.setText(g.isEmpty() ? "／" : g);
                    t.setTextSize(22);
                    t.setTypeface(Typeface.DEFAULT_BOLD);
                    t.setGravity(Gravity.CENTER);
                    t.setTextColor(gradeColor(g));
                    return t;
                }
            };
            ad.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
            sp.setAdapter(ad);
            sp.setSelection(DataStore.gradeIndex(r.grade), false);
            sp.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
                public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                    String g = DataStore.GRADES[pos];
                    if (!g.equals(r.grade == null ? "" : r.grade)) {
                        r.grade = g;
                        ds.save();
                        if (onChange != null) onChange.run();
                    }
                }

                public void onNothingSelected(AdapterView<?> p) { }
            });
            row.addView(sp, new LinearLayout.LayoutParams(Ui.dp(a, 92), -2));

            row.setOnLongClickListener(v -> {
                new AlertDialog.Builder(a)
                        .setMessage(r.date + "  " + r.angleText() + " を削除しますか？")
                        .setPositiveButton("削除", (d, w) -> {
                            ds.deleteRecord(r);
                            if (onChange != null) onChange.run();
                            if (holder[0] != null) holder[0].dismiss();
                            show(a, store, unit, onChange);
                        })
                        .setNegativeButton("キャンセル", null)
                        .show();
                return true;
            });
            box.addView(row);
        }

        TextView hint = new TextView(a);
        hint.setText("右のプルダウンで判定を選択／行を長押しで記録を削除");
        hint.setTextSize(12);
        hint.setPadding(0, Ui.dp(a, 8), 0, 0);
        box.addView(hint);

        ScrollView sv = new ScrollView(a);
        sv.addView(box);
        holder[0] = new AlertDialog.Builder(a)
                .setTitle(unit + "番台の記録")
                .setView(sv)
                .setPositiveButton("閉じる", null)
                .show();
    }

    public static int gradeColor(String g) {
        if (g == null) g = "";
        switch (g) {
            case "A": return 0xFFE53935;
            case "B": return 0xFFFB8C00;
            case "C": return 0xFF43A047;
            case "D": return 0xFF1E88E5;
            case "X": return 0xFF8E24AA;
            default: return Color.GRAY;
        }
    }
}
