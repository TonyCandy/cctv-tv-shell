package com.scnet.cctvshell;

/** 片库筛选选项：对齐央视网 yxg 页面上的「类型 / 地区 / 年份 / 频道」四组条件。 */
public class Filters {

    static final String[] TYPES_DSJ = {"谍战", "悬疑", "刑侦", "历史", "古装", "武侠", "军旅", "战争",
            "喜剧", "青春", "言情", "偶像", "家庭", "年代", "革命", "农村", "都市", "其他"};
    static final String[] AREAS_DSJ = {"内地（大陆）", "港澳台", "欧美", "其他"};

    static final String[] TYPES_DHP = {"亲子", "搞笑", "冒险", "动作", "宠物", "体育", "益智", "历史",
            "教育", "校园", "言情", "武侠", "经典", "未来", "古代", "神话", "真人", "励志", "热血",
            "奇幻", "童话", "剧情", "夺宝", "其他"};
    static final String[] AREAS_DHP = {"内地（大陆）", "港澳台", "欧美"};

    static final String[] TYPES_JLP = {"人文历史", "人物", "军事", "探索", "社会", "自然", "时政",
            "经济", "科技"};
    static final String[] AREAS_JLP = {"内地（大陆）", "港澳台", "欧美", "其他"};

    static final String[] TYPES_TBJM = {"新闻", "经济", "综艺", "体育", "军事", "影视", "科教", "戏曲",
            "青少", "音乐", "社会", "文化", "公益", "其他"};
    static final String[] AREAS_TBJM = {"内地（大陆）", "港澳台", "欧美", "其他"};

    /** 纪录片 / 特别节目的频道条件，接口 channel= 精确匹配，不能带空格。 */
    static final String[] CHANNELS_JLP = {"CCTV-1综合", "CCTV-1高清", "CCTV-1综合高清", "CCTV-2财经",
            "CCTV-2高清", "CCTV-2财经高清", "CCTV-3综艺", "CCTV-3综艺高清", "CCTV-4中文国际", "CCTV-4高清",
            "CCTV-4中文国际(亚)高清", "CCTV-5体育", "CCTV-5体育高清", "CCTV-6电影", "CCTV-6电影高清",
            "CCTV-7军事农业", "CCTV-7军事农业高清", "CCTV-7国防军事高清", "CCTV-9纪录", "CCTV-9高清",
            "CCTV-9纪录高清", "CCTV-10科教", "CCTV-10高清", "CCTV-10科教高清", "CCTV-11戏曲",
            "CCTV-12社会与法", "CCTV-12社会与法高清", "CCTV-13新闻", "CCTV-14少儿", "CCTV-14少儿高清",
            "CCTV-15音乐", "CCTV-15音乐高清", "CCTV-17农业农村高清"};

    static final String[] CHANNELS_TBJM = {"CCTV-1综合", "CCTV-1高清", "CCTV-1综合高清", "CCTV-2财经",
            "CCTV-2高清", "CCTV-2财经高清", "CCTV-3综艺", "CCTV-3高清", "CCTV-3综艺高清", "CCTV-4中文国际",
            "CCTV-4高清", "CCTV-4中文国际(亚)高清", "CCTV-4中文国际(亚)", "CCTV-5体育", "CCTV-5高清",
            "CCTV-5体育高清", "CCTV-6电影", "CCTV-6高清", "CCTV-6电影高清", "CCTV-7军事农业", "CCTV-7高清",
            "CCTV-7军事农业高清", "CCTV-7国防军事高清", "CCTV-8电视剧", "CCTV-8高清", "CCTV-8电视剧高清",
            "CCTV-9纪录", "CCTV-9高清", "CCTV-9纪录高清", "CCTV-10科教", "CCTV-10高清", "CCTV-10科教高清",
            "CCTV-11戏曲", "CCTV-11高清", "CCTV-11戏曲高清", "CCTV-12社会与法", "CCTV-12高清",
            "CCTV-12社会与法高清", "CCTV-13新闻", "CCTV-13高清", "CCTV-13新闻高清", "CCTV-14少儿",
            "CCTV-14高清", "CCTV-14少儿高清", "CCTV-15音乐", "CCTV-15高清", "CCTV-15音乐高清",
            "CCTV-17农业农村高清"};

    public static String[] types(String colId) {
        if ("dhp".equals(colId)) return TYPES_DHP;
        if ("jlp".equals(colId)) return TYPES_JLP;
        if ("tbjm".equals(colId)) return TYPES_TBJM;
        return TYPES_DSJ;
    }

    public static String[] areas(String colId) {
        if ("dhp".equals(colId)) return AREAS_DHP;
        if ("jlp".equals(colId)) return AREAS_JLP;
        if ("tbjm".equals(colId)) return AREAS_TBJM;
        return AREAS_DSJ;
    }

    public static String[] channels(String colId) {
        if ("jlp".equals(colId)) return CHANNELS_JLP;
        if ("tbjm".equals(colId)) return CHANNELS_TBJM;
        return null;
    }

    public static String[] years() {
        int y = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR);
        int n = y - 1998 + 1;
        String[] out = new String[n];
        for (int i = 0; i < n; i++) out[i] = String.valueOf(y - i);
        return out;
    }

    /** 带「全部」前缀的完整候选，值是接口参数，空串代表不过滤。 */
    static String[] withAll(String[] src) {
        String[] out = new String[src.length + 1];
        out[0] = "";
        System.arraycopy(src, 0, out, 1, src.length);
        return out;
    }

    public static String[] options(String group, String colId) {
        if ("类型".equals(group)) return withAll(types(colId));
        if ("地区".equals(group)) return withAll(areas(colId));
        if ("年份".equals(group)) return withAll(years());
        if ("频道".equals(group)) {
            String[] c = channels(colId);
            return c == null ? new String[]{""} : withAll(c);
        }
        return new String[]{""};
    }
}
