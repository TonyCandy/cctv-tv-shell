package com.scnet.cctvshell;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;

/** 央视网片库数据源：列表 / 分集，直接打官方接口，不依赖电脑。 */
public class CctvApi {

    static final String UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";

    public static class Album {
        public String id, title, img, brief, year, area;
        public int count;
        // 仅本机历史 / 收藏使用：上次看到哪一集
        public String lastEp, lastUrl;
        public long ts;
        // 云端历史 / 收藏：一条记录就是一个可播页面
        public String url;
        public boolean single;
    }

    public static class Ep {
        public String title, url, guid, img, length;
    }

    public static class Column {
        public final String id, name, channelId;
        public Column(String id, String name, String channelId) {
            this.id = id; this.name = name; this.channelId = channelId;
        }
    }

    public static final Column[] COLUMNS = new Column[]{
            new Column("dsj", "电视剧", "CHAL1460955853485115"),
            new Column("dhp", "动画片", "CHAL1460955899450127"),
            new Column("jlp", "纪录片", "CHAL1460955924871139"),
            new Column("tbjm", "特别节目", "CHAL1460955953877151")
    };

    static String get(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(20000);
        c.setRequestProperty("User-Agent", UA);
        c.setRequestProperty("Referer", "https://tv.cctv.com/yxg/");
        c.setRequestProperty("Accept", "*/*");
        try {
            InputStream in = c.getInputStream();
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            in.close();
            return new String(bo.toByteArray(), "UTF-8");
        } finally {
            c.disconnect();
        }
    }

    public static List<Album> list(Column col, int page, int size) throws Exception {
        return list(col, page, size, "", "", "", "");
    }

    /** type=sc, area=area, year=year, channel=channel */
    public static List<Album> list(Column col, int page, int size,
                                  String type, String area, String year, String channel) throws Exception {
        StringBuilder u = new StringBuilder("https://api.cntv.cn/List/getVideoAlbumList?channelid=" + col.channelId
                + "&fc=" + URLEncoder.encode(col.name, "UTF-8")
                + "&p=" + page + "&n=" + size + "&serviceId=tvcctv&topv=1");
        if (channel != null && channel.length() > 0)
            u.append("&channel=").append(URLEncoder.encode(channel, "UTF-8"));
        if (type != null && type.length() > 0)
            u.append("&sc=").append(URLEncoder.encode(type, "UTF-8"));
        if (area != null && area.length() > 0)
            u.append("&area=").append(URLEncoder.encode(area, "UTF-8"));
        if (year != null && year.length() > 0)
            u.append("&year=").append(URLEncoder.encode(year, "UTF-8"));
        JSONObject j = new JSONObject(get(u.toString()));
        JSONArray arr = j.getJSONObject("data").getJSONArray("list");
        List<Album> out = new ArrayList<Album>();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.getJSONObject(i);
            Album a = new Album();
            a.id = o.optString("id");
            a.title = o.optString("title");
            a.img = o.optString("image");
            a.brief = o.optString("brief");
            a.year = o.optString("year");
            a.area = o.optString("area");
            a.count = parseInt(o.optString("count"));
            if (a.id.length() > 0) out.add(a);
        }
        return out;
    }

    static int parseInt(String s) {
        try { return Integer.parseInt(s.trim()); } catch (Exception e) { return 0; }
    }

    /**
     * 取全部分集：mode=0（正片）/ mode=1（看点/花絮/短片）各取一次。
     * 实测两种 mode 的内容口径：
     *  - mode=0：电视剧正片，标题「第N集」；部分动画/纪录片在 mode=0 为空，正片挂在 mode=1。
     *  - mode=1：电视剧为剧情看点短片（标题是剧情描述，不是集数，时长多为 1~2 分钟）；
     *    动画/纪录片/特别节目里则常是正片。
     * 选型优先看「长片（>5 分钟，300 秒）」数量：长片基本是正片，短片基本是看点；
     * 长片数打平时再用「第N集」标题正则与条目数兜底。纯看点/预告关键词继续剔除。
     */
    public static List<Ep> episodes(String albumId) throws Exception {
        List<Ep> m0 = eps(albumId, "0");
        List<Ep> m1 = eps(albumId, "1");
        List<Ep> best = score(m1) > score(m0) ? m1 : m0;
        // 官方列表里常混着「第N集精彩看点/预告」，只保留正片；全是花絮的专辑就原样返回
        List<Ep> clean = new ArrayList<Ep>();
        for (Ep e : best) {
            String t = e.title == null ? "" : e.title;
            if (t.contains("看点") || t.contains("预告") || t.contains("片花")
                    || t.contains("花絮") || t.contains("速览")) continue;
            clean.add(e);
        }
        return clean.size() >= 1 ? clean : best;
    }

    /** 正片打分：长片（>5 分钟）计数为主（×10），标题含「第N集」次之；空组得 0。 */
    static int score(List<Ep> l) {
        if (l == null || l.isEmpty()) return 0;
        int longCnt = 0, epCnt = 0;
        for (Ep e : l) {
            if (e.length != null && e.length.length() >= 5 && toSec(e.length) > 300) longCnt++;
            if (e.title != null && e.title.matches(".*第\\s*\\d+\\s*集.*")) epCnt++;
        }
        return longCnt * 10 + epCnt;
    }

    /** mm:ss 或 hh:mm:ss 转秒；解析失败返回 0。 */
    static int toSec(String len) {
        try {
            String[] p = len.trim().split(":");
            if (p.length == 2) return parseInt(p[0]) * 60 + parseInt(p[1]);
            if (p.length == 3) return parseInt(p[0]) * 3600 + parseInt(p[1]) * 60 + parseInt(p[2]);
        } catch (Exception ignored) { }
        return 0;
    }

    static List<Ep> eps(String albumId, String mode) throws Exception {
        List<Ep> out = new ArrayList<Ep>();
        for (int p = 1; p <= 6; p++) {
            String u = "https://api.cntv.cn/NewVideo/getVideoListByAlbumIdNew?id=" + albumId
                    + "&serviceId=tvcctv&p=" + p + "&n=100&sort=asc&mode=" + mode;
            JSONObject j = new JSONObject(get(u));
            JSONObject data = j.optJSONObject("data");
            if (data == null) break;
            JSONArray arr = data.optJSONArray("list");
            if (arr == null || arr.length() == 0) break;
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                Ep e = new Ep();
                e.title = o.optString("title");
                e.url = o.optString("url");
                e.guid = o.optString("guid");
                e.img = o.optString("image");
                e.length = o.optString("length");
                if (e.url.startsWith("http")) out.add(e);
            }
            if (arr.length() < 100) break;
        }
        return out;
    }
}
