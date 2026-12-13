package cz.darkwest.ellie;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Ulozeni zaznamu v telefonu (jednoduchy JSON). */
public class Store {
    private final SharedPreferences prefs;

    public Store(Context context) {
        prefs = context.getSharedPreferences("entries", Context.MODE_PRIVATE);
    }

    public List<Entry> load() {
        List<Entry> list = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(prefs.getString("list", "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                list.add(new Entry(o.getLong("t"), o.getInt("k"), o.optString("x", "")));
            }
        } catch (Exception ignored) {
        }
        Collections.sort(list, (a, b) -> Long.compare(a.time, b.time));
        return list;
    }

    public void save(List<Entry> list) {
        JSONArray arr = new JSONArray();
        try {
            for (Entry e : list) {
                JSONObject o = new JSONObject();
                o.put("t", e.time);
                o.put("k", e.type);
                o.put("x", e.text);
                arr.put(o);
            }
        } catch (Exception ignored) {
        }
        prefs.edit().putString("list", arr.toString()).apply();
    }
}
