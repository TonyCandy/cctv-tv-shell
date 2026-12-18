package com.scnet.cctvshell;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** 本机的观看历史 / 我的收藏：存 SharedPreferences，重启、返回主界面都不丢。 */
public class Store {

    private static final String PREF = "shelf_v2";
    private static final String K_HIST = "history";
    private static final String K_FAV = "favorites";
    private static final int MAX = 80;

    private static SharedPreferences sp(Context c) {
        return c.getApplicationContext().getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    public static List<CctvApi.Album> history(Context c) {
        return read(c, K_HIST);
    }

    public static List<CctvApi.Album> favorites(Context c) {
        return read(c, K_FAV);
    }

    public static boolean isFav(Context c, String id) {
        if (id == null || id.length() == 0) return false;
        for (CctvApi.Album a : favorites(c)) {
            if (id.equals(a.id)) return true;
        }
        return false;
    }

    /** 播放一集就记一条，同一个剧只保留最新一次（连同上次看到哪一集）。 */
    public static void addHistory(Context c, CctvApi.Album a, String epTitle, String epUrl) {
        if (a == null || a.id == null || a.id.length() == 0) return;
        JSONArray arr = readArr(c, K_HIST);
        JSONArray out = new JSONArray();
        try {
            out.put(toJson(a, epTitle, epUrl, System.currentTimeMillis()));
            for (int i = 0; i < arr.length() && out.length() < MAX; i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                if (a.id.equals(o.optString("id"))) continue;
                out.put(o);
            }
        } catch (Exception ignored) {
        }
        sp(c).edit().putString(K_HIST, out.toString()).apply();
    }

    /** 收藏 / 取消收藏，返回操作后是否处于收藏状态。 */
    public static boolean toggleFav(Context c, CctvApi.Album a) {
        if (a == null || a.id == null || a.id.length() == 0) return false;
        JSONArray arr = readArr(c, K_FAV);
        JSONArray out = new JSONArray();
        boolean nowFav = true;
        try {
            boolean existed = false;
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o != null && a.id.equals(o.optString("id"))) {
                    existed = true;
                    break;
                }
            }
            if (existed) {
                nowFav = false;
                for (int i = 0; i < arr.length() && out.length() < MAX; i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o == null) continue;
                    if (a.id.equals(o.optString("id"))) continue;
                    out.put(o);
                }
            } else {
                out.put(toJson(a, a.lastEp, a.lastUrl, System.currentTimeMillis()));
                for (int i = 0; i < arr.length() && out.length() < MAX; i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o != null) out.put(o);
                }
            }
        } catch (Exception ignored) {
        }
        sp(c).edit().putString(K_FAV, out.toString()).apply();
        return nowFav;
    }

    public static void clear(Context c, boolean history) {
        sp(c).edit().remove(history ? K_HIST : K_FAV).apply();
    }

    private static JSONArray readArr(Context c, String key) {
        try {
            return new JSONArray(sp(c).getString(key, "[]"));
        } catch (Exception e) {
            return new JSONArray();
        }
    }

    private static List<CctvApi.Album> read(Context c, String key) {
        List<CctvApi.Album> out = new ArrayList<CctvApi.Album>();
        JSONArray arr = readArr(c, key);
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            String id = o.optString("id");
            if (id == null || id.length() == 0) continue;
            CctvApi.Album a = new CctvApi.Album();
            a.id = id;
            a.title = o.optString("title");
            a.img = o.optString("img");
            a.brief = o.optString("brief");
            a.year = o.optString("year");
            a.area = o.optString("area");
            a.count = o.optInt("count");
            a.lastEp = o.optString("lastEp");
            a.lastUrl = o.optString("lastUrl");
            a.ts = o.optLong("ts");
            out.add(a);
        }
        return out;
    }

    private static JSONObject toJson(CctvApi.Album a, String epTitle, String epUrl, long ts) {
        JSONObject o = new JSONObject();
        try {
            o.put("id", a.id);
            o.put("title", a.title == null ? "" : a.title);
            o.put("img", a.img == null ? "" : a.img);
            o.put("brief", a.brief == null ? "" : a.brief);
            o.put("year", a.year == null ? "" : a.year);
            o.put("area", a.area == null ? "" : a.area);
            o.put("count", a.count);
            o.put("lastEp", epTitle == null ? "" : epTitle);
            o.put("lastUrl", epUrl == null ? "" : epUrl);
            o.put("ts", ts);
        } catch (Exception ignored) {
        }
        return o;
    }
}
