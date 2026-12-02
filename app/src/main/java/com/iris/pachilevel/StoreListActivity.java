package com.iris.pachilevel;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/** 最初の画面：店舗一覧 */
public class StoreListActivity extends Activity {

    private DataStore ds;
    private LinearLayout list;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.window(this);
        ds = DataStore.get(this);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.BG);

        TextView title = Ui.title(this, "パチンコ水平器");
        title.setTextSize(22);
        title.setPadding(0, Ui.dp(this, 18), 0, Ui.dp(this, 2));
        root.addView(title);
        TextView sub = Ui.text(this, "店舗を選んでください", 14, Ui.SUB);
        sub.setGravity(Gravity.CENTER);
        sub.setPadding(0, 0, 0, Ui.dp(this, 10));
        root.addView(sub);

        ScrollView sv = new ScrollView(this);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(Ui.dp(this, 14), 0, Ui.dp(this, 14), Ui.dp(this, 10));
        sv.addView(list);
        root.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout bar = new LinearLayout(this);
        bar.setPadding(Ui.dp(this, 16), Ui.dp(this, 6), Ui.dp(this, 16), Ui.dp(this, 18));
        Button add = Ui.button(this, "＋ 店舗を追加");
        add.setOnClickListener(v -> editStore(null));
        Button backup = Ui.button(this, "バックアップ・復元");
        backup.setOnClickListener(v -> backupMenu());
        bar.addView(add, new LinearLayout.LayoutParams(0, Ui.dp(this, 50), 1));
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(0, Ui.dp(this, 50), 1);
        bp.leftMargin = Ui.dp(this, 10);
        bar.addView(backup, bp);
        root.addView(bar);

        Ui.fitSystemBars(root);
        setContentView(root);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    private void refresh() {
        list.removeAllViews();
        String today = DataStore.today();
        for (DataStore.Store s : ds.stores) {
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(Ui.dp(this, 18), Ui.dp(this, 16), Ui.dp(this, 18), Ui.dp(this, 16));
            card.setBackground(Ui.round(Ui.CARD, Ui.dp(this, 14)));

            TextView name = Ui.text(this, s.name, 20, Color.WHITE);
            name.setTypeface(Typeface.DEFAULT_BOLD);
            card.addView(name);
            if (!s.info.isEmpty()) {
                TextView info = Ui.text(this, s.info, 13, Ui.SUB);
                info.setPadding(0, Ui.dp(this, 4), 0, 0);
                card.addView(info);
            }
            String stat = s.machines.isEmpty() ? "台リスト未登録（タップして読み込み）"
                    : s.machines.size() + "台　・　今日の記録 " + ds.countOn(s, today) + "台";
            TextView st = Ui.text(this, stat, 14, s.machines.isEmpty() ? 0xFFFFC266 : Ui.ACCENT);
            st.setPadding(0, Ui.dp(this, 8), 0, 0);
            card.addView(st);

            card.setOnClickListener(v -> {
                Intent i = new Intent(this, MachineListActivity.class);
                i.putExtra("store", s.id);
                startActivity(i);
            });
            card.setOnLongClickListener(v -> {
                storeMenu(s);
                return true;
            });

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.setMargins(0, Ui.dp(this, 6), 0, Ui.dp(this, 6));
            list.addView(card, lp);
        }
        TextView hint = Ui.text(this, "長押しで店舗情報の編集・削除", 12, 0xFF6A737B);
        hint.setGravity(Gravity.CENTER);
        hint.setPadding(0, Ui.dp(this, 8), 0, 0);
        list.addView(hint);
    }

    private static final int REQ_BACKUP = 11;
    private static final int REQ_RESTORE = 12;

    private void backupMenu() {
        new AlertDialog.Builder(this)
                .setTitle("バックアップ・復元")
                .setMessage("アプリを入れ直す前にバックアップを保存しておけば、入れ直したあとに「復元」で記録・判定・店舗をすべて戻せます。")
                .setPositiveButton("バックアップを保存", (d, w) -> {
                    Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                    i.addCategory(Intent.CATEGORY_OPENABLE);
                    i.setType("application/json");
                    i.putExtra(Intent.EXTRA_TITLE, "パチンコ水平器_バックアップ_" + DataStore.today() + ".json");
                    startActivityForResult(i, REQ_BACKUP);
                })
                .setNeutralButton("復元", (d, w) -> {
                    Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                    i.addCategory(Intent.CATEGORY_OPENABLE);
                    i.setType("*/*");
                    startActivityForResult(i, REQ_RESTORE);
                })
                .setNegativeButton("閉じる", null)
                .show();
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null || data.getData() == null) return;
        try {
            if (req == REQ_BACKUP) {
                java.io.OutputStream out = getContentResolver().openOutputStream(data.getData(), "wt");
                out.write(ds.exportJson().getBytes(java.nio.charset.StandardCharsets.UTF_8));
                out.close();
                Toast.makeText(this, "バックアップを保存しました", Toast.LENGTH_LONG).show();
            } else if (req == REQ_RESTORE) {
                java.io.InputStream in = getContentResolver().openInputStream(data.getData());
                java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
                byte[] buf = new byte[16384];
                int n;
                while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
                in.close();
                final String json = new String(bo.toByteArray(), java.nio.charset.StandardCharsets.UTF_8);
                new AlertDialog.Builder(this)
                        .setMessage("今のデータをバックアップの内容に置き換えます。よろしいですか？")
                        .setPositiveButton("復元する", (d, w) -> {
                            try {
                                ds.importJson(json);
                                Toast.makeText(this, "復元しました", Toast.LENGTH_LONG).show();
                                refresh();
                            } catch (Exception e) {
                                Toast.makeText(this, "復元できませんでした：" + e.getMessage(), Toast.LENGTH_LONG).show();
                            }
                        })
                        .setNegativeButton("キャンセル", null)
                        .show();
            }
        } catch (Exception e) {
            Toast.makeText(this, "失敗しました：" + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void storeMenu(DataStore.Store s) {
        new AlertDialog.Builder(this)
                .setTitle(s.name)
                .setItems(new String[]{"店舗情報を編集", "店舗を削除"}, (d, w) -> {
                    if (w == 0) editStore(s);
                    else {
                        new AlertDialog.Builder(this)
                                .setMessage(s.name + " と、その記録をすべて削除します。元に戻せません。よろしいですか？")
                                .setPositiveButton("削除", (d2, w2) -> {
                                    ds.deleteStore(s);
                                    refresh();
                                })
                                .setNegativeButton("キャンセル", null)
                                .show();
                    }
                })
                .show();
    }

    private void editStore(DataStore.Store s) {
        LinearLayout box = Ui.dialogBox(this);
        EditText name = Ui.field(this, box, "店舗名", s == null ? "" : s.name, false);
        EditText info = Ui.field(this, box, "店舗情報（住所・メモなど）", s == null ? "" : s.info, true);
        final AlertDialog dlg = new AlertDialog.Builder(this)
                .setTitle(s == null ? "店舗を追加" : "店舗情報を編集")
                .setView(box)
                .setPositiveButton("保存", null)
                .setNegativeButton("キャンセル", null)
                .create();
        dlg.setOnShowListener(d -> dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String n = name.getText().toString().trim();
            if (n.isEmpty()) {
                name.setError("店舗名を入力してください");
                return;
            }
            if (s == null) {
                ds.addStore(n, info.getText().toString().trim());
                Toast.makeText(this, "追加しました。店舗をタップして台リストを読み込めます", Toast.LENGTH_LONG).show();
            } else {
                s.name = n;
                s.info = info.getText().toString().trim();
                ds.save();
            }
            dlg.dismiss();
            refresh();
        }));
        dlg.show();
    }
}
