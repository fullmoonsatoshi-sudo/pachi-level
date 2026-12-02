package com.iris.pachilevel;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;

/** 店舗・台リスト・角度記録を端末内（JSONファイル）に保存する。 */
public class DataStore {

    public static class Machine {
        public String unit;   // 台番号
        public String name;   // 機種名

        public Machine(String u, String n) {
            unit = u;
            name = n;
        }
    }

    public static class Store {
        public String id;
        public String name;
        public String info = "";
        public List<Machine> machines = new ArrayList<>();
    }

    public static class Record {
        public String storeId;
        public String unit;
        public String date;   // yyyy-MM-dd
        public double x;
        public double y;
        public long time;
        public String grade = ""; // "" = 未選択（斜線）, A / B / C / D / X

        public String gradeText() {
            return grade == null || grade.isEmpty() ? "／" : grade;
        }

        public String timeText() {
            return new SimpleDateFormat("M/d HH:mm", Locale.JAPAN).format(new Date(time));
        }

        public String angleText() {
            return "x=" + fmt(x) + "°  y=" + fmt(y) + "°";
        }
    }

    /** 判定の選択肢（"" は未選択＝斜線） */
    public static final String[] GRADES = {"", "A", "B", "C", "D", "X"};
    public static final String[] GRADE_LABELS = {
            "／　未選択", "A　超いい台", "B　いい台", "C　プラマイゼロ", "D　ダメな台", "X　判定不明"};

    public static int gradeIndex(String g) {
        for (int i = 0; i < GRADES.length; i++) if (GRADES[i].equals(g == null ? "" : g)) return i;
        return 0;
    }

    private static DataStore instance;

    public final List<Store> stores = new ArrayList<>();
    public final List<Record> records = new ArrayList<>();
    public float offsetX = 0f, offsetY = 0f;
    public boolean vibrate = true;
    private int presetVersion = 0;

    private final File file;
    private final Context app;

    public static synchronized DataStore get(Context c) {
        if (instance == null) instance = new DataStore(c.getApplicationContext());
        return instance;
    }

    private DataStore(Context c) {
        app = c;
        file = new File(c.getFilesDir(), "data.json");
        load();
        mergePresets();
    }

    // ---------- 共通 ----------

    public static String fmt(double v) {
        if (Math.abs(v) < 0.05) v = 0;
        return String.format(Locale.US, "%.1f", v);
    }

    public static double round1(double v) {
        return Math.round(v * 10.0) / 10.0;
    }

    public static String today() {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.JAPAN).format(new Date());
    }

    /** 台番号の並び順（数字として比較できれば数字で） */
    public static int compareUnit(String a, String b) {
        try {
            return Long.compare(Long.parseLong(a.trim()), Long.parseLong(b.trim()));
        } catch (Exception e) {
            return a.compareTo(b);
        }
    }

    // ---------- 読み書き ----------

    private static String readAll(InputStream in) throws Exception {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
        in.close();
        return new String(bo.toByteArray(), StandardCharsets.UTF_8);
    }

    private static Store storeFromJson(JSONObject o) {
        Store s = new Store();
        s.id = o.optString("id");
        s.name = o.optString("name");
        s.info = o.optString("info", "");
        JSONArray ms = o.optJSONArray("machines");
        if (ms != null) {
            for (int j = 0; j < ms.length(); j++) {
                JSONObject m = ms.optJSONObject(j);
                if (m != null) s.machines.add(new Machine(m.optString("u"), m.optString("n")));
            }
        }
        return s;
    }

    private void load() {
        if (!file.exists()) return;
        try {
            loadJson(readAll(new FileInputStream(file)));
        } catch (Exception ignored) {
        }
    }

    private void loadJson(String json) throws Exception {
        {
            JSONObject root = new JSONObject(json);
            presetVersion = root.optInt("presetVersion", 0);
            offsetX = (float) root.optDouble("offX", 0);
            offsetY = (float) root.optDouble("offY", 0);
            vibrate = root.optBoolean("vib", true);
            JSONArray ss = root.optJSONArray("stores");
            if (ss != null) for (int i = 0; i < ss.length(); i++) stores.add(storeFromJson(ss.getJSONObject(i)));
            JSONArray rs = root.optJSONArray("records");
            if (rs != null) {
                for (int i = 0; i < rs.length(); i++) {
                    JSONObject o = rs.getJSONObject(i);
                    Record r = new Record();
                    r.storeId = o.optString("s");
                    r.unit = o.optString("u");
                    r.date = o.optString("d");
                    r.x = o.optDouble("x");
                    r.y = o.optDouble("y");
                    r.time = o.optLong("t");
                    r.grade = o.optString("g", "");
                    records.add(r);
                }
            }
        }
    }

    /** バックアップ用：全データをJSON文字列で返す */
    public synchronized String exportJson() {
        return toJson();
    }

    /** バックアップから復元（今のデータは置き換え） */
    public synchronized void importJson(String json) throws Exception {
        new JSONObject(json); // 形式チェック
        if (!json.contains("\"stores\"")) throw new Exception("このアプリのバックアップではありません");
        stores.clear();
        records.clear();
        loadJson(json);
        save();
    }

    /** アプリに同梱した店舗（assets/stores.json）を追加・補完する。 */
    private void mergePresets() {
        try {
            JSONObject root = new JSONObject(readAll(app.getAssets().open("stores.json")));
            int v = root.optInt("version", 1);
            if (v <= presetVersion) return;
            JSONArray ss = root.getJSONArray("stores");
            for (int i = 0; i < ss.length(); i++) {
                Store p = storeFromJson(ss.getJSONObject(i));
                Store cur = findStore(p.id);
                if (cur == null) {
                    stores.add(p);
                } else if (cur.machines.isEmpty() && !p.machines.isEmpty()) {
                    cur.machines.addAll(p.machines);
                }
            }
            presetVersion = v;
            save();
        } catch (Exception ignored) {
        }
    }

    public synchronized void save() {
        try {
            String text = toJson();
            File tmp = new File(file.getPath() + ".tmp");
            FileOutputStream fo = new FileOutputStream(tmp);
            fo.write(text.getBytes(StandardCharsets.UTF_8));
            fo.close();
            if (!tmp.renameTo(file)) {
                fo = new FileOutputStream(file);
                fo.write(text.getBytes(StandardCharsets.UTF_8));
                fo.close();
            }
        } catch (Exception ignored) {
        }
    }

    private String toJson() {
        try {
            JSONObject root = new JSONObject();
            root.put("presetVersion", presetVersion);
            root.put("offX", offsetX);
            root.put("offY", offsetY);
            root.put("vib", vibrate);
            JSONArray ss = new JSONArray();
            for (Store s : stores) {
                JSONObject o = new JSONObject();
                o.put("id", s.id);
                o.put("name", s.name);
                o.put("info", s.info);
                JSONArray ms = new JSONArray();
                for (Machine m : s.machines) {
                    JSONObject mo = new JSONObject();
                    mo.put("u", m.unit);
                    mo.put("n", m.name);
                    ms.put(mo);
                }
                o.put("machines", ms);
                ss.put(o);
            }
            root.put("stores", ss);
            JSONArray rs = new JSONArray();
            for (Record r : records) {
                JSONObject o = new JSONObject();
                o.put("s", r.storeId);
                o.put("u", r.unit);
                o.put("d", r.date);
                o.put("x", r.x);
                o.put("y", r.y);
                o.put("t", r.time);
                o.put("g", r.grade == null ? "" : r.grade);
                rs.put(o);
            }
            root.put("records", rs);
            return root.toString();
        } catch (Exception e) {
            return "{}";
        }
    }

    // ---------- 店舗・台 ----------

    public Store findStore(String id) {
        for (Store s : stores) if (s.id.equals(id)) return s;
        return null;
    }

    public Store addStore(String name, String info) {
        Store s = new Store();
        s.id = "s" + System.currentTimeMillis();
        s.name = name;
        s.info = info;
        stores.add(s);
        save();
        return s;
    }

    public void deleteStore(Store s) {
        stores.remove(s);
        for (int i = records.size() - 1; i >= 0; i--) {
            if (records.get(i).storeId.equals(s.id)) records.remove(i);
        }
        save();
    }

    public Machine findMachine(Store s, String unit) {
        for (Machine m : s.machines) if (m.unit.equals(unit)) return m;
        return null;
    }

    public void sortMachines(Store s) {
        Collections.sort(s.machines, (a, b) -> compareUnit(a.unit, b.unit));
    }

    /** 台リストを読み込む（同じ台番号は機種名を上書き）。追加・更新した台数を返す。 */
    public int importMachines(Store s, List<Machine> list, boolean replaceAll) {
        if (replaceAll) s.machines.clear();
        int n = 0;
        for (Machine m : list) {
            Machine cur = findMachine(s, m.unit);
            if (cur == null) s.machines.add(new Machine(m.unit, m.name));
            else cur.name = m.name;
            n++;
        }
        sortMachines(s);
        save();
        return n;
    }

    // ---------- 記録 ----------

    public Record addRecord(Store s, String unit, double x, double y) {
        Record r = new Record();
        r.storeId = s.id;
        r.unit = unit;
        r.date = today();
        r.x = round1(x);
        r.y = round1(y);
        r.time = System.currentTimeMillis();
        records.add(r);
        save();
        return r;
    }

    public void deleteRecord(Record r) {
        records.remove(r);
        save();
    }

    /** 店舗の「台番号 → 最新の記録」 */
    public Map<String, Record> latestByUnit(Store s) {
        Map<String, Record> map = new HashMap<>();
        for (Record r : records) {
            if (!r.storeId.equals(s.id)) continue;
            Record cur = map.get(r.unit);
            if (cur == null || r.time > cur.time) map.put(r.unit, r);
        }
        return map;
    }

    /** ある台の記録（新しい順） */
    public List<Record> recordsOf(Store s, String unit) {
        List<Record> list = new ArrayList<>();
        for (Record r : records) if (r.storeId.equals(s.id) && r.unit.equals(unit)) list.add(r);
        Collections.sort(list, (a, b) -> Long.compare(b.time, a.time));
        return list;
    }

    /** 店舗の記録がある日付（古い順） */
    public List<String> datesOf(Store s) {
        TreeSet<String> set = new TreeSet<>();
        for (Record r : records) if (r.storeId.equals(s.id)) set.add(r.date);
        return new ArrayList<>(set);
    }

    /** 店舗の「台番号|日付 → その日の最後の記録」 */
    public Map<String, Record> dailyTable(Store s) {
        Map<String, Record> map = new HashMap<>();
        for (Record r : records) {
            if (!r.storeId.equals(s.id)) continue;
            String k = r.unit + "|" + r.date;
            Record cur = map.get(k);
            if (cur == null || r.time > cur.time) map.put(k, r);
        }
        return map;
    }

    public int countOn(Store s, String date) {
        TreeSet<String> units = new TreeSet<>();
        for (Record r : records) if (r.storeId.equals(s.id) && r.date.equals(date)) units.add(r.unit);
        return units.size();
    }
}
