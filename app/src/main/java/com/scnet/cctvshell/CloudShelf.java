package com.scnet.cctvshell;

import android.webkit.CookieManager;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 央视账号云端：观看历史 / 我的收藏。
 * 接口来自 user.cctv.com 自己的页面脚本：
 *   历史  GET https://i.cctv.com/openapi/v2/video/records?timestamp=&appid=&page_no=&page_size=
 *   收藏  GET https://i.cctv.com/openapi/v2/collect/records?timestamp=&appid=&page_no=&page_size=&source_type=
 * 未登录返回 {"code":"-10001","message":"user.login"}，此时由调用方退回本机记录。
 */
public class CloudShelf {

    static final int OK = 0;
    static final int NOT_LOGIN = -10001;
    static final int FAIL = -1;

    static final String APPID = "dgtGyfXwN9Gcr7ow";
    static final String UA =
            "Mozilla/5.0 (Linux; Android 9) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36";

    public static class Result {
        public int code = FAIL;
        public String msg = "";
        public final List<CctvApi.Album> items = new ArrayList<CctvApi.Album>();
    }

    static String cookieFor(String url) {
        try {
            String c = CookieManager.getInstance().getCookie(url);
            return c == null ? "" : c;
        } catch (Throwable t) {
            return "";
        }
    }

    static String verifycode(String cookie) {
        Matcher m = Pattern.compile("(?:^|;\\s*)verifycode=([^;]+)").matcher(cookie);
        return m.find() ? m.group(1) : "";
    }

    static String get(String url, String referer, String cookie) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(12000);
        c.setReadTimeout(15000);
        c.setRequestProperty("User-Agent", UA);
        c.setRequestProperty("Referer", referer);
        c.setRequestProperty("Accept", "application/json, text/javascript, */*; q=0.01");
        if (cookie.length() > 0) {
            c.setRequestProperty("Cookie", cookie);
            String vc = verifycode(cookie);
            if (vc.length() > 0) c.setRequestProperty("verifycode", vc);
        }
        InputStream in = c.getInputStream();
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
        in.close();
        c.disconnect();
        return new String(bo.toByteArray(), "UTF-8");
    }

    static String pick(JSONObject o, String... keys) {
        for (String k : keys) {
            String v = o.optString(k, "");
            if (v != null && v.length() > 0 && !"null".equals(v)) return v;
        }
        return "";
    }

    static String guidOf(String s) {
        Matcher m = Pattern.compile("VIDE[A-Za-z0-9]{6,}").matcher(s == null ? "" : s);
        return m.find() ? m.group(0) : "";
    }

    /** 把一行云端记录转成海报墙条目；不可播放的返回 null。 */
    static CctvApi.Album toAlbum(JSONObject o) {
        String url = pick(o, "video_page_url", "source_url", "page_url", "album_url", "url");
        String id = pick(o, "video_id", "album_id", "source_id", "id");
        String guid = guidOf(id);
        if (guid.length() == 0) guid = guidOf(url);
        String pageUrl = url;
        if (pageUrl.length() == 0 && guid.length() > 0) pageUrl = "";
        if (guid.length() == 0 && pageUrl.length() == 0) return null;
        CctvApi.Album a = new CctvApi.Album();
        a.id = guid.length() > 0 ? guid : id;
        a.title = pick(o, "video_title", "source_title", "album_title", "title", "name");
        a.img = pick(o, "video_image", "source_logo", "album_img", "image", "img", "cover", "pic");
        a.brief = pick(o, "video_brief", "brief", "description", "desc");
        a.year = pick(o, "video_year", "year");
        a.area = pick(o, "video_area", "area");
        a.url = pageUrl;
        a.single = true;
        if (a.title.length() == 0) a.title = a.id;
        return a;
    }

    static int mergeRows(Result r, String body, Map<String, CctvApi.Album> seen) {
        try {
            JSONObject o = new JSONObject(body);
            String code = o.optString("code", "");
            if ("-10001".equals(code)) return NOT_LOGIN;
            if (!"0".equals(code)) {
                r.msg = o.optString("message", code);
                return FAIL;
            }
            JSONObject data = o.optJSONObject("data");
            if (data == null) return OK;
            JSONArray rows = data.optJSONArray("rows");
            if (rows == null) return OK;
            for (int i = 0; i < rows.length(); i++) {
                JSONObject row = rows.optJSONObject(i);
                if (row == null) continue;
                CctvApi.Album a = toAlbum(row);
                if (a == null) continue;
                String key = a.id + "|" + a.title;
                if (!seen.containsKey(key)) {
                    seen.put(key, a);
                    r.items.add(a);
                }
            }
            return OK;
        } catch (Throwable t) {
            r.msg = t.getClass().getSimpleName();
            return FAIL;
        }
    }

    /** 只查登录态：读一条历史记录即可，几 KB 流量；「我的」页用它显示账号状态 */
    public static int ping() {
        String cookie = cookieFor("https://i.cctv.com");
        if (cookie.length() == 0) cookie = cookieFor("https://user.cctv.com");
        if (cookie.length() == 0) return NOT_LOGIN;
        long ts = System.currentTimeMillis() / 1000L;
        try {
            String u = "https://i.cctv.com/openapi/v2/video/records?timestamp=" + ts
                    + "&appid=" + APPID + "&page_no=1&page_size=1";
            JSONObject o = new JSONObject(get(u, "https://user.cctv.com/history/index.shtml", cookie));
            String code = o.optString("code", "");
            if ("-10001".equals(code)) return NOT_LOGIN;
            if ("0".equals(code)) return OK;
            return FAIL;
        } catch (Throwable t) {
            return FAIL;
        }
    }

    /** mode: 0=观看历史 1=我的收藏 */
    public static Result fetch(int mode) {
        Result r = new Result();
        String cookie = cookieFor("https://i.cctv.com");
        if (cookie.length() == 0) cookie = cookieFor("https://user.cctv.com");
        long ts = System.currentTimeMillis() / 1000L;
        Map<String, CctvApi.Album> seen = new LinkedHashMap<String, CctvApi.Album>();
        int last = OK;
        try {
            if (mode == 0) {
                String u = "https://i.cctv.com/openapi/v2/video/records?timestamp=" + ts
                        + "&appid=" + APPID + "&page_no=1&page_size=100";
                last = mergeRows(r, get(u, "https://user.cctv.com/history/index.shtml", cookie), seen);
            } else {
                // 1=视频 2=专辑 3=频道 4=回看 5=图文 6=图集；这里只要能看到/能播的
                int[] types = new int[]{1, 2};
                for (int t : types) {
                    String u = "https://i.cctv.com/openapi/v2/collect/records?timestamp=" + ts
                            + "&appid=" + APPID + "&page_no=1&page_size=100&source_type=" + t;
                    int c = mergeRows(r, get(u, "https://user.cctv.com/collection/index.shtml", cookie), seen);
                    if (c == NOT_LOGIN) { last = NOT_LOGIN; break; }
                    if (c == OK) last = OK;
                }
            }
        } catch (Throwable e) {
            r.msg = e.getClass().getSimpleName();
            if (r.items.isEmpty()) {
                r.code = FAIL;
                return r;
            }
        }
        if (r.items.isEmpty() && last == NOT_LOGIN) {
            r.code = NOT_LOGIN;
            return r;
        }
        r.code = r.items.isEmpty() ? last : OK;
        return r;
    }
}
