package com.iris.pachilevel;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** 店舗の台一覧。台番号をタップすると水平器へ。 */
public class MachineListActivity extends Activity {

    private static final int REQ_EXPORT = 1;
    private static final int REQ_IMPORT = 2;

    private DataStore ds;
    private DataStore.Store store;
    private final List<DataStore.Machine> shown = new ArrayList<>();
    private Map<String, DataStore.Record> latest;
    private String today;

    private EditText search;
    private TextView info, count, empty;
    private Button onlyTodo;
    private boolean todoOnly = false;
    private Adapter adapter;

    private boolean exportCsv = false;
    private boolean exportRecordedOnly = false;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.window(this);
        ds = DataStore.get(this);
        store = ds.findStore(getIntent().getStringExtra("store"));
        if (store == null) {
            finish();
            return;
        }

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.BG);

        Button export = Ui.accentButton(this, "Excel出力");
        export.setOnClickListener(v -> showExport());
        root.addView(Ui.topBar(this, store.name, export));

        info = Ui.text(this, "", 13, Ui.SUB);
        info.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 16), Ui.dp(this, 4));
        info.setOnClickListener(v -> editInfo());
        root.addView(info);

        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Ui.dp(this, 12), 0, Ui.dp(this, 12), 0);
        search = new EditText(this);
        search.setHint("台番号・機種名で検索");
        search.setHintTextColor(0xFF7A838B);
        search.setTextColor(Color.WHITE);
        search.setSingleLine(true);
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int c, int d) { }
            public void onTextChanged(CharSequence s, int a, int c, int d) { }
            public void afterTextChanged(Editable s) { refresh(); }
        });
        row.addView(search, new LinearLayout.LayoutParams(0, -2, 1));
        onlyTodo = Ui.button(this, "");
        onlyTodo.setOnClickListener(v -> {
            todoOnly = !todoOnly;
            refresh();
        });
        row.addView(onlyTodo, new LinearLayout.LayoutParams(-2, Ui.dp(this, 40)));
        Button more = Ui.button(this, "その他");
        more.setOnClickListener(v -> showMenu());
        LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(-2, Ui.dp(this, 40));
        mp.leftMargin = Ui.dp(this, 6);
        row.addView(more, mp);
        root.addView(row);

        count = Ui.text(this, "", 13, Ui.SUB);
        count.setPadding(Ui.dp(this, 16), Ui.dp(this, 2), Ui.dp(this, 16), Ui.dp(this, 4));
        root.addView(count);

        empty = Ui.text(this, "", 15, 0xFFFFC266);
        empty.setGravity(Gravity.CENTER);
        empty.setPadding(Ui.dp(this, 24), Ui.dp(this, 40), Ui.dp(this, 24), 0);
        empty.setOnClickListener(v -> pickImport());
        root.addView(empty);

        ListView lv = new ListView(this);
        lv.setDivider(null);
        lv.setPadding(Ui.dp(this, 10), 0, Ui.dp(this, 10), Ui.dp(this, 10));
        lv.setClipToPadding(false);
        lv.setFastScrollEnabled(true);
        adapter = new Adapter();
        lv.setAdapter(adapter);
        lv.setOnItemClickListener((p, v, pos, id) -> openLevel(shown.get(pos)));
        lv.setOnItemLongClickListener((p, v, pos, id) -> {
            machineMenu(shown.get(pos));
            return true;
        });
        root.addView(lv, new LinearLayout.LayoutParams(-1, 0, 1));

        TextView hint = Ui.text(this, "タップで水平器／長押しで記録・判定、台の編集", 12, 0xFF6A737B);
        hint.setGravity(Gravity.CENTER);
        hint.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 10));
        root.addView(hint);

        Ui.fitSystemBars(root);
        setContentView(root);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (store != null) refresh();
    }

    private void refresh() {
        today = DataStore.today();
        latest = ds.latestByUnit(store);
        info.setText(store.info.isEmpty() ? "店舗情報：タップして入力" : store.info.replace('\n', '　'));
        String q = search.getText().toString().trim().toLowerCase();
        shown.clear();
        int doneToday = 0;
        for (DataStore.Machine m : store.machines) {
            DataStore.Record r = latest.get(m.unit);
            boolean done = r != null && r.date.equals(today);
            if (done) doneToday++;
            if (todoOnly && done) continue;
            if (!q.isEmpty() && !m.unit.contains(q) && !m.name.toLowerCase().contains(q)) continue;
            shown.add(m);
        }
        onlyTodo.setText(todoOnly ? "未記録のみ" : "全台");
        count.setText("表示 " + shown.size() + "台 ／ 全" + store.machines.size() + "台　・　今日の記録 " + doneToday + "台");
        if (store.machines.isEmpty()) {
            empty.setText("台リストがまだありません。\nここをタップして daidata scraper の Excel（回転率）や CSV を読み込むか、「その他」→「台を追加」で登録してください。");
            empty.setVisibility(View.VISIBLE);
        } else {
            empty.setVisibility(View.GONE);
        }
        adapter.notifyDataSetChanged();
    }

    private void openLevel(DataStore.Machine m) {
        Intent i = new Intent(this, LevelActivity.class);
        i.putExtra("store", store.id);
        i.putExtra("unit", m.unit);
        startActivity(i);
    }

    // ---------- メニュー ----------

    private void showMenu() {
        String[] items = {"台を追加", "台リストを読み込む（Excel・CSV）", "店舗情報を編集", "Excel / CSV で出力"};
        new AlertDialog.Builder(this)
                .setItems(items, (d, w) -> {
                    if (w == 0) editMachine(null);
                    else if (w == 1) pickImport();
                    else if (w == 2) editInfo();
                    else showExport();
                })
                .show();
    }

    private void editInfo() {
        LinearLayout box = Ui.dialogBox(this);
        EditText name = Ui.field(this, box, "店舗名", store.name, false);
        EditText inf = Ui.field(this, box, "店舗情報（住所・メモなど）", store.info, true);
        new AlertDialog.Builder(this)
                .setTitle("店舗情報")
                .setView(box)
                .setPositiveButton("保存", (d, w) -> {
                    String n = name.getText().toString().trim();
                    if (!n.isEmpty()) store.name = n;
                    store.info = inf.getText().toString().trim();
                    ds.save();
                    recreate();
                })
                .setNegativeButton("キャンセル", null)
                .show();
    }

    private void machineMenu(DataStore.Machine m) {
        new AlertDialog.Builder(this)
                .setTitle(m.unit + "番台　" + m.name)
                .setItems(new String[]{"記録を見る・判定をつける", "台番号・機種名を編集", "この台を削除"}, (d, w) -> {
                    if (w == 0) RecordsDialog.show(this, store, m.unit, this::refresh);
                    else if (w == 1) editMachine(m);
                    else {
                        new AlertDialog.Builder(this)
                                .setMessage(m.unit + "番台を台リストから削除しますか？（記録は残ります）")
                                .setPositiveButton("削除", (d2, w2) -> {
                                    store.machines.remove(m);
                                    ds.save();
                                    refresh();
                                })
                                .setNegativeButton("キャンセル", null)
                                .show();
                    }
                })
                .show();
    }

    private void editMachine(DataStore.Machine m) {
        LinearLayout box = Ui.dialogBox(this);
        EditText unit = Ui.field(this, box, "台番号", m == null ? "" : m.unit, false);
        unit.setInputType(InputType.TYPE_CLASS_NUMBER);
        EditText name = Ui.field(this, box, "機種名（台の名前）", m == null ? "" : m.name, false);
        final AlertDialog dlg = new AlertDialog.Builder(this)
                .setTitle(m == null ? "台を追加" : "台を編集")
                .setView(box)
                .setPositiveButton("保存", null)
                .setNegativeButton("キャンセル", null)
                .create();
        dlg.setOnShowListener(d -> dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String u = unit.getText().toString().trim();
            String n = name.getText().toString().trim();
            if (u.isEmpty()) {
                unit.setError("台番号を入力してください");
                return;
            }
            DataStore.Machine same = ds.findMachine(store, u);
            if (same != null && same != m) {
                unit.setError("この台番号はすでにあります");
                return;
            }
            if (m == null) store.machines.add(new DataStore.Machine(u, n));
            else {
                m.unit = u;
                m.name = n;
            }
            ds.sortMachines(store);
            ds.save();
            dlg.dismiss();
            refresh();
        }));
        dlg.show();
    }

    // ---------- 読み込み ----------

    private void pickImport() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                "text/csv", "text/comma-separated-values", "text/plain", "application/octet-stream"});
        try {
            startActivityForResult(i, REQ_IMPORT);
        } catch (Exception e) {
            Toast.makeText(this, "ファイルを選ぶ画面を開けませんでした", Toast.LENGTH_LONG).show();
        }
    }

    private void doImport(Uri uri) {
        try {
            InputStream in = getContentResolver().openInputStream(uri);
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            in.close();
            byte[] data = bo.toByteArray();
            boolean isZip = data.length > 2 && data[0] == 'P' && data[1] == 'K';
            List<List<String>> table = isZip
                    ? ExcelIO.readXlsx(new java.io.ByteArrayInputStream(data))
                    : ExcelIO.readCsv(data);
            final List<DataStore.Machine> ms = ExcelIO.machinesFromTable(table);
            if (ms.isEmpty()) {
                new AlertDialog.Builder(this)
                        .setMessage("台番号と機種名が見つかりませんでした。\n1行目に「unit / machine_name」または「台番号 / 機種名」がある表を選んでください。")
                        .setPositiveButton("OK", null).show();
                return;
            }
            String msg = ms.size() + "台を見つけました（例：" + ms.get(0).unit + "番 " + ms.get(0).name + "）";
            if (store.machines.isEmpty()) {
                ds.importMachines(store, ms, true);
                Toast.makeText(this, ms.size() + "台を読み込みました", Toast.LENGTH_LONG).show();
                refresh();
                return;
            }
            new AlertDialog.Builder(this)
                    .setTitle("台リストの読み込み")
                    .setMessage(msg + "\n\n今の台リスト（" + store.machines.size() + "台）をどうしますか？\n※記録は消えません")
                    .setPositiveButton("置き換える", (d, w) -> {
                        ds.importMachines(store, ms, true);
                        refresh();
                    })
                    .setNeutralButton("追加・更新", (d, w) -> {
                        ds.importMachines(store, ms, false);
                        refresh();
                    })
                    .setNegativeButton("キャンセル", null)
                    .show();
        } catch (Exception e) {
            Toast.makeText(this, "読み込みに失敗しました：" + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    // ---------- 書き出し ----------

    private void showExport() {
        if (ds.datesOf(store).isEmpty()) {
            Toast.makeText(this, "まだ記録がありません", Toast.LENGTH_SHORT).show();
            return;
        }
        String[] items = {
                "Excel（.xlsx）・記録した台だけ",
                "Excel（.xlsx）・全台",
                "CSV・記録した台だけ",
                "CSV・全台"};
        new AlertDialog.Builder(this)
                .setTitle("出力する形式")
                .setItems(items, (d, w) -> {
                    exportCsv = w >= 2;
                    exportRecordedOnly = (w % 2 == 0);
                    String name = store.name.replaceAll("[\\\\/:*?\"<>|\\s]", "") + "_水平_" + DataStore.today()
                            + (exportCsv ? ".csv" : ".xlsx");
                    Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                    i.addCategory(Intent.CATEGORY_OPENABLE);
                    i.setType(exportCsv ? "text/csv" : "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
                    i.putExtra(Intent.EXTRA_TITLE, name);
                    try {
                        startActivityForResult(i, REQ_EXPORT);
                    } catch (Exception e) {
                        Toast.makeText(this, "保存先を選ぶ画面を開けませんでした", Toast.LENGTH_LONG).show();
                    }
                })
                .show();
    }

    private void doExport(Uri uri) {
        try {
            List<String> dates = ds.datesOf(store);
            Map<String, DataStore.Record> table = ds.dailyTable(store);
            List<ExcelIO.Row> rows = new ArrayList<>();
            java.util.HashSet<String> listed = new java.util.HashSet<>();
            List<DataStore.Machine> machines = new ArrayList<>(store.machines);
            // 台リストから消した台でも、記録があれば出力する
            for (DataStore.Record r : ds.records) {
                if (r.storeId.equals(store.id) && ds.findMachine(store, r.unit) == null && !listed.contains(r.unit)) {
                    machines.add(new DataStore.Machine(r.unit, ""));
                    listed.add(r.unit);
                }
            }
            java.util.Collections.sort(machines, (a, b) -> DataStore.compareUnit(a.unit, b.unit));
            for (DataStore.Machine m : machines) {
                ExcelIO.Row row = new ExcelIO.Row();
                row.unit = m.unit;
                row.name = m.name;
                row.xs = new Double[dates.size()];
                row.ys = new Double[dates.size()];
                row.gs = new String[dates.size()];
                boolean any = false;
                for (int i = 0; i < dates.size(); i++) {
                    DataStore.Record r = table.get(m.unit + "|" + dates.get(i));
                    if (r != null) {
                        row.xs[i] = r.x;
                        row.ys[i] = r.y;
                        row.gs[i] = r.gradeText();
                        any = true;
                    }
                }
                if (exportRecordedOnly && !any) continue;
                rows.add(row);
            }
            OutputStream out = getContentResolver().openOutputStream(uri, "wt");
            if (exportCsv) ExcelIO.writeCsv(out, dates, rows);
            else ExcelIO.writeXlsx(out, store.name, dates, rows);
            out.close();

            final String mime = exportCsv ? "text/csv" : "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
            new AlertDialog.Builder(this)
                    .setTitle("保存しました")
                    .setMessage(rows.size() + "台 × " + dates.size() + "日分を保存しました。")
                    .setPositiveButton("開く", (d, w) -> {
                        Intent v = new Intent(Intent.ACTION_VIEW);
                        v.setDataAndType(uri, mime);
                        v.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        try {
                            startActivity(v);
                        } catch (Exception e) {
                            Toast.makeText(this, "開けるアプリがありません", Toast.LENGTH_SHORT).show();
                        }
                    })
                    .setNeutralButton("共有", (d, w) -> {
                        Intent s = new Intent(Intent.ACTION_SEND);
                        s.setType(mime);
                        s.putExtra(Intent.EXTRA_STREAM, uri);
                        s.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        startActivity(Intent.createChooser(s, "共有"));
                    })
                    .setNegativeButton("閉じる", null)
                    .show();
        } catch (Exception e) {
            Toast.makeText(this, "保存に失敗しました：" + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null || data.getData() == null) return;
        if (req == REQ_EXPORT) doExport(data.getData());
        else if (req == REQ_IMPORT) doImport(data.getData());
    }

    // ---------- 一覧 ----------

    private class Adapter extends BaseAdapter {
        public int getCount() { return shown.size(); }
        public Object getItem(int p) { return shown.get(p); }
        public long getItemId(int p) { return p; }

        public View getView(int pos, View convert, ViewGroup parent) {
            if (convert == null) {
                LinearLayout card = new LinearLayout(MachineListActivity.this);
                card.setOrientation(LinearLayout.HORIZONTAL);
                card.setGravity(Gravity.CENTER_VERTICAL);
                card.setPadding(Ui.dp(MachineListActivity.this, 14), Ui.dp(MachineListActivity.this, 10),
                        Ui.dp(MachineListActivity.this, 14), Ui.dp(MachineListActivity.this, 10));
                card.setBackground(Ui.round(Ui.CARD, Ui.dp(MachineListActivity.this, 12)));

                TextView unit = Ui.text(MachineListActivity.this, "", 22, Ui.ACCENT);
                unit.setTypeface(Typeface.DEFAULT_BOLD);
                unit.setMinWidth(Ui.dp(MachineListActivity.this, 70));

                LinearLayout col = new LinearLayout(MachineListActivity.this);
                col.setOrientation(LinearLayout.VERTICAL);
                TextView name = Ui.text(MachineListActivity.this, "", 15, Color.WHITE);
                name.setSingleLine(true);
                TextView last = Ui.text(MachineListActivity.this, "", 13, Ui.SUB);
                col.addView(name);
                col.addView(last);

                TextView mark = Ui.text(MachineListActivity.this, "", 20, Ui.OK);
                mark.setPadding(Ui.dp(MachineListActivity.this, 8), 0, 0, 0);

                card.addView(unit);
                card.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
                card.addView(mark);

                LinearLayout wrap = new LinearLayout(MachineListActivity.this);
                wrap.setPadding(0, Ui.dp(MachineListActivity.this, 3), 0, Ui.dp(MachineListActivity.this, 3));
                wrap.addView(card, new LinearLayout.LayoutParams(-1, -2));
                wrap.setTag(new TextView[]{unit, name, last, mark});
                convert = wrap;
            }
            TextView[] tv = (TextView[]) convert.getTag();
            DataStore.Machine m = shown.get(pos);
            DataStore.Record r = latest.get(m.unit);
            tv[0].setText(m.unit);
            tv[1].setText(m.name.isEmpty() ? "（機種名なし）" : m.name);
            if (r == null) {
                tv[2].setText("記録なし");
                tv[2].setTextColor(Ui.SUB);
                tv[3].setText("");
            } else {
                boolean done = r.date.equals(today);
                tv[2].setText((done ? "今日 " : "") + r.timeText() + "　" + r.angleText() + "　判定 " + r.gradeText());
                tv[2].setTextColor(done ? Ui.OK : Ui.SUB);
                tv[3].setText(done ? "✓" : "");
            }
            return convert;
        }
    }
}
