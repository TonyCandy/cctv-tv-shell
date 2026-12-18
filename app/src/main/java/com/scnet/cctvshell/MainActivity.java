package com.scnet.cctvshell;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.pm.ActivityInfo;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.WindowManager;
import android.webkit.CookieManager;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 央视网片库 TV 版：原生网格 + 遥控器焦点导航；播放交给官方页面里的播放器（它才解得开流的编码）。
 */
public class MainActivity extends Activity {

    private static final int BG = 0xFF101014;
    private static final int CARD = 0xFF1B1B22;
    private static final int ACCENT = 0xFFE5342B;
    private static final int TXT = 0xFFFFFFFF;
    private static final int SUB = 0xFF9A9AA5;

    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ExecutorService pool = Executors.newFixedThreadPool(3);

    private ViewGroup root;
    private LinearLayout listView;
    private GridView albumGrid;
    private TextView statusText;

    private LinearLayout detailView;
    private ImageView posterView;
    private TextView detailTitle, detailMeta, detailBrief, epCount;
    private GridView epGrid;

    private FrameLayout playView;
    private WebView web;
    private TextView playTitle;
    private FrameLayout playBar;
    private LinearLayout barChips;
    private ProgressBar playProg;
    private TextView playTime, btnPlay, btnBack15, btnNext;
    private final java.util.List<TextView> qChips = new java.util.ArrayList<TextView>();
    private String curQuality = "";

    private LinearLayout filterRow;
    private final TextView[] filterChips = new TextView[4];
    private final String[] filterVals = new String[]{"", "", "", ""};
    private LinearLayout filterSheet;
    private TextView sheetTitle;
    private LinearLayout sheetRow;
    private int sheetGroup = -1;

    private LinearLayout mineView;
    private FrameLayout pageView;
    private WebView pageWeb;
    private TextView pageTitle;
    private boolean loginPage = false;

    private final List<CctvApi.Column> columns = new ArrayList<CctvApi.Column>();
    private final List<CctvApi.Album> albums = new ArrayList<CctvApi.Album>();
    private final List<CctvApi.Ep> eps = new ArrayList<CctvApi.Ep>();

    private CctvApi.Column curCol;
    private int page = 0;
    private boolean loading = false;
    private boolean hasMore = true;
    private CctvApi.Album curAlbum;

    private AlbumAdapter albumAdapter;
    private EpAdapter epAdapter;

    // 本机海报墙：观看历史 / 我的收藏
    private LinearLayout shelfView;
    private GridView shelfGrid;
    private TextView shelfHead, shelfEmpty, favBtn;
    private final List<CctvApi.Album> shelfAlbums = new ArrayList<CctvApi.Album>();
    private AlbumAdapter shelfAdapter;
    private int shelfMode = 0;
    private int shelfKind = 0;
    private TextView mineStatus, mineLoginTitle, mineLoginDesc;
    private int mineToken = 0;
    private boolean mineLogged = false;
    private boolean detailFromShelf = false;
    private boolean shelfCloud = false;
    private int shelfToken = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        immersive();

        for (CctvApi.Column c : CctvApi.COLUMNS) columns.add(c);

        root = new FrameLayout(this);
        root.setBackgroundColor(BG);
        root.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View v) { }
            @Override public void onViewDetachedFromWindow(View v) { /* 根视图不会 detach */ }
        });
        setContentView(root);

        buildListView();
        buildDetailView();
        buildPlayView();

        // 全局焦点守护：播放页里任何一次焦点丢失都立刻还给 WebView
        root.getViewTreeObserver().addOnGlobalFocusChangeListener(
                new ViewTreeObserver.OnGlobalFocusChangeListener() {
                    @Override public void onGlobalFocusChanged(View oldFocus, View newFocus) {
                        if (playView.getVisibility() != View.VISIBLE || web == null) return;
                        if (newFocus == web) return;
                        if (newFocus != null && isInBar(newFocus)) return;
                        restorePlayFocusSoon(60);
                    }
                });

        showList();
        selectColumn(0);
    }

    /* ================= 列表页 ================= */

    private void buildListView() {
        listView = new LinearLayout(this);
        listView.setOrientation(LinearLayout.VERTICAL);
        root.addView(listView, full());

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(28), dp(14), dp(28), dp(10));

        TextView brand = new TextView(this);
        brand.setText("央视网片库");
        brand.setTextColor(TXT);
        brand.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        brand.setTypeface(null, android.graphics.Typeface.BOLD);
        brand.setPadding(0, 0, dp(24), 0);
        header.addView(brand);

        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setFocusable(false);
        noDefaultFocusRing(hs);
        LinearLayout tabs = new LinearLayout(this);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < columns.size(); i++) {
            final int idx = i;
            TextView t = new TextView(this);
            t.setText(columns.get(i).name);
            t.setTextColor(SUB);
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
            t.setPadding(dp(18), dp(10), dp(18), dp(10));
            t.setFocusable(true);
            t.setFocusableInTouchMode(true);
            t.setBackgroundColor(0x00000000);
            t.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { selectColumn(idx); }
            });
            t.setOnFocusChangeListener(new View.OnFocusChangeListener() {
                @Override public void onFocusChange(View v, boolean has) {
                    v.setBackgroundColor(has ? ACCENT : 0x00000000);
                    ((TextView) v).setTextColor(has ? Color.WHITE : SUB);
                    if (has) v.animate().scaleX(1.06f).scaleY(1.06f).setDuration(120).start();
                    else v.animate().scaleX(1f).scaleY(1f).setDuration(120).start();
                }
            });
            tabs.addView(t);
        }
        hs.addView(tabs);
        header.addView(hs, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        // 我的：登录 / 观看历史 / 我的收藏
        TextView mineTab = new TextView(this);
        mineTab.setText("我的");
        mineTab.setTextColor(SUB);
        mineTab.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        mineTab.setPadding(dp(18), dp(10), dp(18), dp(10));
        mineTab.setFocusable(true);
        mineTab.setFocusableInTouchMode(true);
        mineTab.setBackgroundColor(0x00000000);
        noDefaultFocusRing(mineTab);
        mineTab.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showMine(); }
        });
        mineTab.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override public void onFocusChange(View v, boolean has) {
                v.setBackgroundColor(has ? ACCENT : 0x00000000);
                ((TextView) v).setTextColor(has ? Color.WHITE : SUB);
            }
        });
        header.addView(mineTab);
        listView.addView(header);

        statusText = new TextView(this);
        statusText.setTextColor(SUB);
        statusText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        statusText.setPadding(dp(28), dp(6), dp(28), dp(6));
        listView.addView(statusText);

        // 筛选条：默认只占一行，点开才展开在底部，不遮海报墙
        HorizontalScrollView fhs = new HorizontalScrollView(this);
        fhs.setHorizontalScrollBarEnabled(false);
        fhs.setFocusable(false);
        noDefaultFocusRing(fhs);
        filterRow = new LinearLayout(this);
        filterRow.setOrientation(LinearLayout.HORIZONTAL);
        filterRow.setPadding(dp(24), 0, dp(24), dp(6));
        fhs.addView(filterRow);
        listView.addView(fhs);

        albumGrid = new GridView(this);
        albumGrid.setNumColumns(5);
        albumGrid.setHorizontalSpacing(dp(14));
        albumGrid.setVerticalSpacing(dp(16));
        albumGrid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        albumGrid.setPadding(dp(24), dp(6), dp(24), dp(24));
        albumGrid.setClipToPadding(false);
        albumGrid.setSelector(new android.graphics.drawable.ColorDrawable(0x00000000));
        albumAdapter = new AlbumAdapter(albums);
        albumGrid.setAdapter(albumAdapter);
        albumGrid.setOnItemClickListener(new android.widget.AdapterView.OnItemClickListener() {
            @Override public void onItemClick(android.widget.AdapterView<?> p, View v, int pos, long id) {
                detailFromShelf = false;
                openDetail(albums.get(pos));
            }
        });
        albumGrid.setOnScrollListener(new GridView.OnScrollListener() {
            @Override public void onScrollStateChanged(android.widget.AbsListView view, int state) {}
            @Override public void onScroll(android.widget.AbsListView view, int first, int visible, int total) {
                if (total > 0 && first + visible >= total - 5) loadMore();
            }
        });
        listView.addView(albumGrid, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // 筛选面板：底部弹出一条，不糊满屏
        filterSheet = new LinearLayout(this);
        filterSheet.setOrientation(LinearLayout.VERTICAL);
        filterSheet.setBackgroundColor(0xF214141A);
        filterSheet.setPadding(dp(24), dp(12), dp(24), dp(14));
        filterSheet.setVisibility(View.GONE);
        sheetTitle = new TextView(this);
        sheetTitle.setTextColor(SUB);
        sheetTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        filterSheet.addView(sheetTitle);
        HorizontalScrollView shs = new HorizontalScrollView(this);
        shs.setHorizontalScrollBarEnabled(false);
        shs.setFocusable(false);
        noDefaultFocusRing(shs);
        sheetRow = new LinearLayout(this);
        sheetRow.setOrientation(LinearLayout.HORIZONTAL);
        sheetRow.setPadding(0, dp(10), 0, 0);
        shs.addView(sheetRow);
        filterSheet.addView(shs);
        FrameLayout.LayoutParams flp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        flp.gravity = Gravity.BOTTOM;
        root.addView(filterSheet, flp);
    }

    /**
     * 焦点自愈：每枚方向键按下前检查一次。当前可见视图下，焦点为空、或焦点视图已从窗口脱离（detach）、
     * 或焦点视图不可见/不可聚焦时，按当前页面强制把焦点交给目标视图，不再只依赖延迟回调。
     */
    private void focusSelfHeal() {
        View cur = getCurrentFocus();
        // GridView 等容器自己握焦点、没有任何子项有焦点时，方向键/OK 全部落空，必须救
        if (isDeadContainerFocus(cur)) { healContainerFocus(); return; }
        if (isAttachedFocusable(cur)) return;
        ensureFocus();
        // ensureFocus 之后再校验一次，仍空则兜底到当前可见的主要容器
        View after = getCurrentFocus();
        if (!isAttachedFocusable(after)) {
            if (playView != null && playView.getVisibility() == View.VISIBLE) restorePlayFocus();
            else if (albumGrid != null && albumGrid.getVisibility() == View.VISIBLE
                    && albumGrid.getChildCount() > 0) albumGrid.getChildAt(0).requestFocus();
        }
    }

    private boolean isAttachedFocusable(View v) {
        if (v == null) return false;
        if (v.getParent() == null || v.getWindowToken() == null) return false;
        if (!v.isShown()) return false;
        return v.isFocusable();
    }

    /**
     * 焦点落在 AdapterView 容器本身（没有任何子项握焦点）等于丢焦点：
     * 触摸模式（点过鼠标/触摸屏）下从筛选条按↓，焦点会落到 GridView 容器上。
     */
    private boolean isDeadContainerFocus(View v) {
        if (!(v instanceof AdapterView)) return false;
        AdapterView<?> g = (AdapterView<?>) v;
        if (g.getVisibility() != View.VISIBLE || g.getChildCount() == 0) return false;
        for (int i = 0; i < g.getChildCount(); i++) if (g.getChildAt(i).hasFocus()) return false;
        View sel = g.getSelectedView();
        return sel == null || !sel.hasFocus();
    }

    /** 把焦点从容器本身推回第一个可见的子卡片上。 */
    private void healContainerFocus() {
        View cur = getCurrentFocus();
        if (!isDeadContainerFocus(cur)) return;
        AdapterView<?> g = (AdapterView<?>) cur;
        int idx = g.getSelectedItemPosition();
        if (idx < g.getFirstVisiblePosition() || idx > g.getLastVisiblePosition())
            idx = g.getFirstVisiblePosition();
        View c = g.getChildAt(idx - g.getFirstVisiblePosition());
        if (c == null && g.getChildCount() > 0) c = g.getChildAt(0);
        if (c != null) {
            Log.i("TVSHELF", "heal: container focus -> child @" + g.getPositionForView(c));
            c.requestFocus();
        }
    }

    private boolean barHasFocus() {
        return playBar != null && barChips != null && barChips.hasFocus();
    }

    /** 播放页焦点归属统一收口：控制条握着焦点时留在控制条，否则交回 WebView。 */
    private void restorePlayFocus() {
        if (web == null || playView == null || playView.getVisibility() != View.VISIBLE) return;
        if (barHasFocus()) return;
        if (!web.hasFocus()) web.requestFocus();
    }

    private void restorePlayFocusSoon(int delayMs) {
        ui.removeCallbacks(restorePlayFocusRunnable);
        ui.postDelayed(restorePlayFocusRunnable, delayMs);
    }

    private final Runnable restorePlayFocusRunnable = new Runnable() {
        @Override public void run() { restorePlayFocus(); }
    };

    private boolean isInBar(View v) {
        if (playBar == null || v == null) return false;        View p = v;
        while (p != null) {
            if (p == playBar) return true;
            p = (p.getParent() instanceof View) ? (View) p.getParent() : null;
        }
        return false;
    }

    /** 焦点落到卡片时，把它滚进可视区（GridView 自己不会跟焦点滚）。 */
    private void scrollIntoView(View anchor, View cell) {
        if (anchor == null || cell == null) return;
        View p = anchor;
        ViewGroup scroll = null;
        while (p != null) {
            if (p instanceof GridView || p instanceof HorizontalScrollView) {
                scroll = (ViewGroup) p;
                break;
            }
            p = (p.getParent() instanceof View) ? (View) p.getParent() : null;
        }
        if (scroll == null) return;
        final ViewGroup sv = scroll;
        final View c = cell;
        // 延迟一帧再算：焦点刚变时子项还在重新布局，立刻滚会被内部 layout 吃掉
        sv.post(new Runnable() {
            @Override public void run() {
                try {
                    if (c.getParent() == null) return;
                    View q = c;
                    boolean ok = false;
                    while (q != null) {
                        if (q == sv) { ok = true; break; }
                        q = (q.getParent() instanceof View) ? (View) q.getParent() : null;
                    }
                    if (!ok) return;
                    android.graphics.Rect r = new android.graphics.Rect();
                    c.getDrawingRect(r);
                    sv.offsetDescendantRectToMyCoords(c, r);
                    int top = sv.getPaddingTop();
                    int bottom = sv.getHeight() - sv.getPaddingBottom();
                    int dy = 0;
                    if (r.bottom > bottom) dy = r.bottom - bottom + dp(4);
                    else if (r.top < top) dy = r.top - top - dp(4);
                    if (dy == 0) return;
                    if (sv instanceof GridView) ((GridView) sv).smoothScrollBy(dy, 150);
                    else ((HorizontalScrollView) sv).smoothScrollBy(dy, 150);
                } catch (Exception ignored) { }
            }
        });
    }

    /** 焦点在首/末行时接管 ↑↓：先 setSelection 让 GridView 生成新行，再把焦点交给目标格子。 */
    private boolean gridArrow(final GridView g, int code, int size) {
        if (g == null || g.getVisibility() != View.VISIBLE || size == 0) return false;
        if (code != KeyEvent.KEYCODE_DPAD_DOWN && code != KeyEvent.KEYCODE_DPAD_UP) return false;
        View f = getCurrentFocus();
        if (f == null || !isInside(g, f)) return false;
        int cols = g.getNumColumns();
        if (cols <= 0) cols = 1;
        int pos = g.getPositionForView(f);
        if (pos < 0) return false;
        int first = g.getFirstVisiblePosition();
        int last = g.getLastVisiblePosition();
        int target;
        if (code == KeyEvent.KEYCODE_DPAD_DOWN) {
            if (pos < last - cols + 1) return false;   // 不是最后一行，交给系统
            target = pos + cols;
            if (target >= size) {
                if (hasMore) { loadMore(); focusCellLater(g, target, 8); }
                return true;                            // 吃掉按键，别把焦点弄丢
            }
        } else {
            if (pos > first + cols - 1) return false;  // 不是第一行
            target = pos - cols;
            if (target < 0) return false;              // 放它上去到筛选条
        }
        g.setSelection(target);
        focusCellLater(g, target, 6);
        return true;
    }

    private void focusCellLater(final GridView g, final int pos, final int tries) {
        g.postDelayed(new Runnable() {
            @Override public void run() {
                int idx = pos - g.getFirstVisiblePosition();
                View c = (idx >= 0 && idx < g.getChildCount()) ? g.getChildAt(idx) : null;
                if (c != null) {
                    if (!c.hasFocus()) c.requestFocus();
                    return;
                }
                if (tries > 0) focusCellLater(g, pos, tries - 1);
            }
        }, 90);
    }

    private boolean isInside(View parent, View child) {
        View p = child;
        while (p != null) {
            if (p == parent) return true;
            p = (p.getParent() instanceof View) ? (View) p.getParent() : null;
        }
        return false;
    }

    /* ================= 我的（登录 / 历史 / 收藏） ================= */

    private void buildMineView() {
        mineView = new LinearLayout(this);
        mineView.setOrientation(LinearLayout.VERTICAL);
        mineView.setBackgroundColor(BG);
        mineView.setVisibility(View.GONE);
        mineView.setPadding(dp(40), dp(28), dp(40), dp(24));
        root.addView(mineView, full());

        TextView h = new TextView(this);
        h.setText("我的");
        h.setTextColor(TXT);
        h.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24);
        h.setTypeface(null, android.graphics.Typeface.BOLD);
        h.setPadding(0, 0, 0, dp(6));
        mineView.addView(h);

        mineStatus = new TextView(this);
        mineStatus.setText("央视账号：正在检查登录状态…");
        mineStatus.setTextColor(SUB);
        mineStatus.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        mineStatus.setPadding(0, 0, 0, dp(18));
        mineView.addView(mineStatus);

        TextView[] keep = new TextView[2];
        mineView.addView(mineRow("微信扫码登录", "扫码成功后本页状态会变成「已登录」", new Runnable() {
            @Override public void run() { openPage(URL_LOGIN, "微信扫码登录", true); }
        }, keep));
        mineLoginTitle = keep[0];
        mineLoginDesc = keep[1];
        mineView.addView(mineRow("观看历史 · 本机", "本机播放记录 · 不登录也能看（最多 80 条）", new Runnable() {
            @Override public void run() { showShelf(0); }
        }));
        mineView.addView(mineRow("我的收藏 · 本机", "本机收藏 · 不登录也能用（详情页按「收藏」）", new Runnable() {
            @Override public void run() { showShelf(1); }
        }));
        mineView.addView(mineRow("观看历史 · 云端", "读央视账号云端观看记录 · 需登录", new Runnable() {
            @Override public void run() { showShelf(2); }
        }));
        mineView.addView(mineRow("我的收藏 · 云端", "读央视账号云端收藏 · 需登录", new Runnable() {
            @Override public void run() { showShelf(3); }
        }));

        TextView tip = new TextView(this);
        tip.setText("返回键退出");
        tip.setTextColor(0xFF6A6A78);
        tip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        tip.setPadding(0, dp(18), 0, 0);
        mineView.addView(tip);
    }

    /** 查一次登录态，直接把结果写在「我的」页顶部：已登录 / 未登录 / 网络异常 */
    private void refreshMineStatus() {
        final int token = ++mineToken;
        if (mineStatus != null) {
            mineStatus.setText("央视账号：正在检查登录状态…");
            mineStatus.setTextColor(SUB);
        }
        pool.execute(new Runnable() {
            @Override public void run() {
                final int code;
                try {
                    code = CloudShelf.ping();
                } catch (Throwable t) {
                    ui.post(new Runnable() {
                        @Override public void run() {
                            if (token == mineToken) applyMineStatus(CloudShelf.FAIL);
                        }
                    });
                    return;
                }
                ui.post(new Runnable() {
                    @Override public void run() {
                        if (token != mineToken) return;
                        applyMineStatus(code);
                    }
                });
            }
        });
    }

    private void applyMineStatus(int code) {
        if (mineStatus == null) return;
        if (code == CloudShelf.OK) {
            mineLogged = true;
            mineStatus.setText("央视账号：已登录　·　云端观看历史 / 收藏可读");
            mineStatus.setTextColor(0xFF4CC38A);
            if (mineLoginTitle != null) mineLoginTitle.setText("已登录央视账号 · 点此重新扫码");
            if (mineLoginDesc != null) mineLoginDesc.setText("云端记录已可用；换账号重新扫码即可");
        } else if (code == CloudShelf.NOT_LOGIN) {
            mineLogged = false;
            mineStatus.setText("央视账号：未登录　·　现在只看本机记录，扫码后可读云端记录");
            mineStatus.setTextColor(0xFFE5A03B);
            if (mineLoginTitle != null) mineLoginTitle.setText("微信扫码登录");
            if (mineLoginDesc != null) mineLoginDesc.setText("扫码成功后这里会变成「已登录」");
        } else {
            mineLogged = false;
            mineStatus.setText("央视账号：状态未知（网络异常）　·　本机记录仍可用，重进本页会再查一次");
            mineStatus.setTextColor(0xFFE5A03B);
            if (mineLoginTitle != null) mineLoginTitle.setText("微信扫码登录");
            if (mineLoginDesc != null) mineLoginDesc.setText("网络恢复后扫码即可读云端记录");
        }
    }

    /* ================= 海报墙：观看历史 / 我的收藏 ================= */

    private void buildShelfView() {
        shelfView = new LinearLayout(this);
        shelfView.setOrientation(LinearLayout.VERTICAL);
        shelfView.setBackgroundColor(BG);
        shelfView.setFocusable(true);
        shelfView.setVisibility(View.GONE);
        shelfView.setPadding(dp(40), dp(28), dp(40), dp(20));
        root.addView(shelfView, full());

        shelfHead = new TextView(this);
        shelfHead.setTextColor(TXT);
        shelfHead.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26);
        shelfHead.setTypeface(null, android.graphics.Typeface.BOLD);
        shelfView.addView(shelfHead);

        shelfEmpty = new TextView(this);
        shelfEmpty.setTextColor(SUB);
        shelfEmpty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        shelfEmpty.setPadding(0, dp(6), 0, dp(16));
        shelfView.addView(shelfEmpty);

        shelfGrid = new GridView(this);
        shelfGrid.setNumColumns(6);
        shelfGrid.setHorizontalSpacing(dp(14));
        shelfGrid.setVerticalSpacing(dp(18));
        shelfGrid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        shelfGrid.setVerticalScrollBarEnabled(false);
        shelfGrid.setClipToPadding(false);
        shelfGrid.setSelector(new android.graphics.drawable.ColorDrawable(0x00000000));
        shelfAdapter = new AlbumAdapter(shelfAlbums);
        shelfGrid.setAdapter(shelfAdapter);
        shelfGrid.setOnItemClickListener(new android.widget.AdapterView.OnItemClickListener() {
            @Override public void onItemClick(android.widget.AdapterView<?> p, View v, int pos, long id) {
                if (pos < 0 || pos >= shelfAlbums.size()) return;
                CctvApi.Album a = shelfAlbums.get(pos);
                if (a.single) { playSingle(a); return; }
                detailFromShelf = true;
                openDetail(a);
            }
        });
        shelfView.addView(shelfGrid, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
    }

    /** mode: 0=观看历史·本机 1=我的收藏·本机 2=观看历史·云端 3=我的收藏·云端 */
    private void showShelf(int mode) {
        if (shelfView == null) buildShelfView();
        shelfMode = mode;
        shelfKind = mode % 2;
        shelfCloud = mode >= 2;
        shelfToken++;
        shelfAlbums.clear();
        if (!shelfCloud) {
            shelfAlbums.addAll(shelfKind == 0 ? Store.history(this) : Store.favorites(this));
        }
        shelfAdapter.notifyDataSetChanged();
        shelfHead.setText(shelfTitleText());
        if (shelfCloud) {
            shelfEmpty.setText(shelfKind == 0 ? "正在读取央视账号云端观看记录…" : "正在读取央视账号云端收藏…");
        } else {
            shelfEmpty.setText(shelfAlbums.isEmpty()
                    ? (shelfKind == 0
                        ? "本机还没有播放记录 · 播放任意一集就会记在这里"
                        : "本机还没有收藏 · 进详情页按「收藏」加入")
                    : (shelfAlbums.size() + " 条本机记录 · 方向键选择 · OK 播放 · 返回键回主界面"));
        }
        listView.setVisibility(View.GONE);
        detailView.setVisibility(View.GONE);
        playView.setVisibility(View.GONE);
        if (pageView != null) pageView.setVisibility(View.GONE);
        if (mineView != null) mineView.setVisibility(View.GONE);
        shelfView.setVisibility(View.VISIBLE);
        shelfGrid.setVisibility(shelfAlbums.isEmpty() ? View.GONE : View.VISIBLE);
        focusShelfFirst();
        if (shelfCloud) loadCloudShelf(shelfKind);
    }

    private String shelfTitleText() {
        return (shelfKind == 0 ? "观看历史 · " : "我的收藏 · ") + (shelfCloud ? "云端" : "本机");
    }

    /** 海报墙第一格拿焦点；空列表时让容器兜住焦点，方向键不至于丢 */
    private void focusShelfFirst() {
        if (shelfAlbums.isEmpty()) { shelfView.requestFocus(); return; }
        shelfGrid.setSelection(0);
        shelfGrid.requestFocus();
        shelfGrid.postDelayed(new Runnable() {
            @Override public void run() {
                if (shelfGrid.getChildCount() > 0) shelfGrid.getChildAt(0).requestFocus();
            }
        }, 80);
    }

    /** 云端墙只读央视账号，不混本机；未登录 / 失败就在这面墙上说清楚 */
    private void loadCloudShelf(final int kind) {
        final int token = shelfToken;
        pool.execute(new Runnable() {
            @Override public void run() {
                CloudShelf.Result r;
                try {
                    r = CloudShelf.fetch(kind);
                } catch (Throwable t) {
                    r = new CloudShelf.Result();
                    r.code = CloudShelf.FAIL;
                    r.msg = t.getClass().getSimpleName();
                }
                final CloudShelf.Result rr = r;
                ui.post(new Runnable() {
                    @Override public void run() {
                        if (token != shelfToken || shelfKind != kind || !shelfCloud
                                || shelfView == null || shelfView.getVisibility() != View.VISIBLE) return;
                        String what = kind == 0 ? "观看记录" : "收藏";
                        if (rr.code == CloudShelf.OK && !rr.items.isEmpty()) {
                            shelfAlbums.clear();
                            shelfAlbums.addAll(rr.items);
                            shelfAdapter.notifyDataSetChanged();
                            shelfEmpty.setText(shelfAlbums.size()
                                    + " 条 · 已与央视账号同步 · 方向键选择 · OK 播放 · 返回键回主界面");
                            shelfGrid.setVisibility(View.VISIBLE);
                            focusShelfFirst();
                        } else if (rr.code == CloudShelf.OK) {
                            shelfAlbums.clear();
                            shelfAdapter.notifyDataSetChanged();
                            shelfGrid.setVisibility(View.GONE);
                            shelfEmpty.setText("央视账号里还没有云端" + what
                                    + " · 在央视网看过 / 收藏过就会同步过来");
                        } else if (rr.code == CloudShelf.NOT_LOGIN) {
                            shelfEmpty.setText("未登录央视账号 · 回「我的」点「微信扫码登录」，"
                                    + "登录后这里就是云端" + what);
                        } else {
                            shelfEmpty.setText("云端读取失败（"
                                    + (rr.msg == null || rr.msg.length() == 0 ? "网络" : rr.msg)
                                    + "）· 返回重试，或先看本机");
                        }
                    }
                });
            }
        });
    }

    /** 云端一条记录 = 一个可播页面，直接进播放页 */
    private void playSingle(CctvApi.Album a) {
        if (a == null) return;
        curAlbum = a;
        String page = a.url == null ? "" : a.url;
        if (page.length() == 0) {
            Toast.makeText(this, "这条云端记录没有可播页面地址（央视网只存了标题），"
                    + "回央视网重新打开一次再同步", Toast.LENGTH_LONG).show();
            return;
        }
        android.util.Log.i("TVSHELF", "playSingle id=" + a.id + " title=" + a.title + " url=" + page);
        eps.clear();
        CctvApi.Ep e = new CctvApi.Ep();
        e.title = nz(a.title);
        e.url = page;
        e.guid = nz(a.id);
        eps.add(e);
        epAdapter.notifyDataSetChanged();
        playEp(0);
    }

    private View mineRow(String title, String desc, final Runnable action) {
        return mineRow(title, desc, action, null);
    }

    private View mineRow(String title, String desc, final Runnable action, TextView[] keep) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(10), dp(20), dp(10));
        box.setBackgroundColor(CARD);
        box.setFocusable(true);
        box.setFocusableInTouchMode(true);
        noDefaultFocusRing(box);
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextColor(TXT);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        box.addView(t);
        TextView d = new TextView(this);
        d.setText(desc);
        d.setTextColor(SUB);
        d.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        d.setPadding(0, dp(2), 0, 0);
        box.addView(d);
        if (keep != null && keep.length >= 2) { keep[0] = t; keep[1] = d; }
        box.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { action.run(); }
        });
        box.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override public void onFocusChange(View v, boolean has) {
                v.setBackgroundColor(has ? ACCENT : CARD);
                v.animate().scaleX(has ? 1.01f : 1f).scaleY(has ? 1.01f : 1f).setDuration(120).start();
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(8);
        box.setLayoutParams(lp);
        return box;
    }

    private void showMine() {
        if (mineView == null) buildMineView();
        listView.setVisibility(View.GONE);
        detailView.setVisibility(View.GONE);
        playView.setVisibility(View.GONE);
        if (pageView != null) pageView.setVisibility(View.GONE);
        mineView.setVisibility(View.VISIBLE);
        mineView.setFocusable(true);
        refreshMineStatus();
        mineView.post(new Runnable() {
            @Override public void run() {
                if (mineView.getChildCount() > 2) {
                    View v = mineView.getChildAt(2);
                    v.requestFocus();
                }
            }
        });
    }

    /* ================= 内嵌网页（登录 / 历史 / 收藏） ================= */

    @SuppressLint("SetJavaScriptEnabled")
    private void buildPageView() {
        pageView = new FrameLayout(this);
        pageView.setBackgroundColor(Color.BLACK);
        pageView.setVisibility(View.GONE);
        root.addView(pageView, full());

        pageWeb = new WebView(this);
        pageWeb.setBackgroundColor(Color.BLACK);
        pageWeb.setFocusable(true);
        pageWeb.setFocusableInTouchMode(true);
        pageWeb.setOverScrollMode(View.OVER_SCROLL_NEVER);
        noDefaultFocusRing(pageWeb);
        pageView.addView(pageWeb, full());

        WebSettings s = pageWeb.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        // 登录态用 Cookie 保持：允许第一方/第三方 Cookie
        CookieManager.getInstance().setAcceptCookie(true);
        if (Build.VERSION.SDK_INT >= 21)
            CookieManager.getInstance().setAcceptThirdPartyCookies(pageWeb, true);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        s.setTextZoom(140);
        s.setUserAgentString(CctvApi.UA);
        if (android.os.Build.VERSION.SDK_INT >= 21)
            s.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);

        pageWeb.setWebViewClient(new WebViewClient() {
            @Override public void onPageFinished(WebView v, String url) {
                injectPage();
                // 扫码完成会回到 user.cctv.com：此时登录态已在 Cookie 里，直接回主界面
                if (loginPage && url != null && url.startsWith("https://user.cctv.com")) {
                    loginPage = false;
                    CookieManager.getInstance().flush();
                    Toast.makeText(MainActivity.this, "登录成功，登录状态已保留", Toast.LENGTH_SHORT).show();
                    ui.postDelayed(new Runnable() {
                        @Override public void run() {
                            if (pageView != null) pageView.setVisibility(View.GONE);
                            showMine();
                        }
                    }, 1200);
                }
            }
        });

        pageTitle = new TextView(this);
        pageTitle.setTextColor(TXT);
        pageTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        pageTitle.setPadding(dp(28), dp(14), dp(28), dp(14));
        pageTitle.setBackgroundColor(0xFF0A0A0E);
        FrameLayout.LayoutParams tlp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.gravity = Gravity.TOP;
        pageView.addView(pageTitle, tlp);
    }

    private static final String URL_LOGIN =
            "https://reg.cctv.com/openapi/v2/user/oauth/weChat?appid=dgtGyfXwN9Gcr7ow&methodl=login"
                    + "&backurl=https%3A%2F%2Fuser.cctv.com%2F";

    private void openPage(String url, String title, boolean login) {
        if (pageView == null) buildPageView();
        loginPage = login;
        pageTitle.setText(title + (login ? "　·　扫码成功自动回主界面　·　返回键退出" : "　·　返回键退出"));
        listView.setVisibility(View.GONE);
        detailView.setVisibility(View.GONE);
        mineView.setVisibility(View.GONE);
        if (shelfView != null) shelfView.setVisibility(View.GONE);
        pageView.setVisibility(View.VISIBLE);
        pageWeb.loadUrl(url);
        pageWeb.requestFocus();
    }

    private void injectPage() {
        if (pageWeb == null) return;
        String url = pageWeb.getUrl() == null ? "" : pageWeb.getUrl();
        if (url.contains("open.weixin.qq.com")) return;   // 微信扫码页别乱改样式
        String[] js = new String[]{
                "(function(){try{",
                "if(!window.__pg){window.__pg=1;",
                "var st=document.createElement('style');st.id='__pg_css';",
                "st.textContent='html,body{background:#0f0f14!important}'",
                "+'.header,.nav,.footer,.top-bar,#topNav,.crumbs,.share{display:none!important}'",
                "+'.disanfangLogin{display:block!important}'",
                "+'*:focus{outline:3px solid #e5342b!important}';",
                "document.head.appendChild(st);",
                "document.addEventListener('keydown',function(e){",
                "if(e.keyCode===38||e.keyCode===40){var f=document.activeElement;",
                "if(f&&f.scrollIntoView)f.scrollIntoView({block:'center',behavior:'smooth'})}},true);",
                "}",
                "if(" + (loginPage ? "true" : "false") + "){__login();}",
                "}catch(e){}",
                "// 登录：先点「登录」打开弹窗，再点 .disanfangLogin 里的微信按钮（#2019WX）切到扫码",
                "function __login(){var n=0;var t=setInterval(function(){",
                "n++;if(n>80){clearInterval(t);return}",
                "var wx=document.querySelector('#2019WX')||document.querySelector('.disanfangLogin .weixin');",
                "if(wx){if(wx.offsetWidth>0&&wx.offsetHeight>0){wx.click();clearInterval(t)}return}",
                "var all=document.querySelectorAll('a,span,div'),a=null;",
                "for(var i=0;i<all.length;i++){var x=all[i];",
                "if((x.textContent||'').trim()==='登录'&&x.offsetWidth>0&&x.offsetHeight>0){a=x;break}}",
                "if(a)a.click()},500)}",
                "try{__login()}catch(e){}})();"
        };
        StringBuilder sb = new StringBuilder();
        for (String s : js) sb.append(s);
        if (pageWeb != null) pageWeb.evaluateJavascript(sb.toString(), null);
    }

    private void selectColumn(int idx) {
        curCol = columns.get(idx);
        filterVals[0] = "";
        filterVals[1] = "";
        filterVals[2] = "";
        filterVals[3] = "";
        rebuildFilterChips();
        albums.clear();
        page = 0;
        hasMore = true;
        albumAdapter.notifyDataSetChanged();
        loadMore();
        albumGrid.requestFocus();
    }

    /* ================= 筛选 ================= */

    private void rebuildFilterChips() {
        if (filterRow == null || curCol == null) return;
        filterRow.removeAllViews();
        String[] groups = new String[]{"类型", "地区", "年份", "频道"};
        boolean hasChannel = Filters.channels(curCol.id) != null;
        for (int i = 0; i < groups.length; i++) {
            filterChips[i] = null;
            if (i == 3 && !hasChannel) { filterVals[3] = ""; continue; }
            final int gi = i;
            TextView chip = new TextView(this);
            chip.setText(groups[i] + "：" + (filterVals[i].length() == 0 ? "全部" : filterVals[i]) + "  ▾");
            chip.setTextColor(SUB);
            chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            chip.setPadding(dp(14), dp(7), dp(14), dp(7));
            chip.setBackground(filterChipBg(false));
            chip.setFocusable(true);
            chip.setFocusableInTouchMode(true);
            noDefaultFocusRing(chip);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { openFilterSheet(gi); }
            });
            chip.setOnFocusChangeListener(new View.OnFocusChangeListener() {
                @Override public void onFocusChange(View v, boolean has) {
                    v.setBackground(filterChipBg(has));
                    ((TextView) v).setTextColor(has ? Color.WHITE : SUB);
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = dp(10);
            filterRow.addView(chip, lp);
            filterChips[i] = chip;
        }

        // 有任一筛选生效时，末尾给一个「一键清除」
        boolean any = false;
        for (int i = 0; i < filterVals.length; i++) {
            if (filterVals[i] != null && filterVals[i].length() > 0) any = true;
        }
        if (any) {
            TextView clr = new TextView(this);
            clr.setText("✕ 清除筛选");
            clr.setTextColor(0xFFFFD8D2);
            clr.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
            clr.setPadding(dp(16), dp(9), dp(16), dp(9));
            clr.setFocusable(true);
            clr.setFocusableInTouchMode(true);
            noDefaultFocusRing(clr);
            clr.setBackground(clearChipBg(false));
            clr.setOnFocusChangeListener(new View.OnFocusChangeListener() {
                @Override public void onFocusChange(View v, boolean has) {
                    v.setBackground(clearChipBg(has));
                }
            });
            clr.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { clearFilters(); }
            });
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            clp.rightMargin = dp(10);
            filterRow.addView(clr, clp);
        }
    }

    private void clearFilters() {
        if (curCol == null) return;
        for (int i = 0; i < filterVals.length; i++) filterVals[i] = "";
        rebuildFilterChips();
        albums.clear();
        albumAdapter.notifyDataSetChanged();
        page = 0;
        hasMore = true;
        loading = false;
        statusText.setText(curCol.name + " · 共 0 部");
        loadMore();
        if (filterChips[0] != null) filterChips[0].requestFocus();
    }

    private GradientDrawable clearChipBg(boolean focused) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(focused ? 0xFF6B1F1A : 0xFF2A1A1A);
        d.setCornerRadius(dp(8));
        d.setStroke(dp(2), focused ? 0xFFFF8A80 : 0xFF5A2A24);
        return d;
    }

    private GradientDrawable filterChipBg(boolean focused) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(focused ? ACCENT : 0xFF20202A);
        d.setCornerRadius(dp(8));
        if (focused) d.setStroke(dp(2), 0xFFFF8A80);
        return d;
    }

    private void openFilterSheet(int gi) {
        if (curCol == null || filterSheet == null) return;
        final String[] groups = new String[]{"类型", "地区", "年份", "频道"};
        sheetGroup = gi;
        sheetTitle.setText("选择" + groups[gi] + "（返回键取消）");
        sheetRow.removeAllViews();
        String[] opts = Filters.options(groups[gi], curCol.id);
        String cur = filterVals[gi];
        for (int i = 0; i < opts.length; i++) {
            final String val = opts[i];
            final TextView c = new TextView(this);
            c.setText(val.length() == 0 ? "全部" : val);
            boolean sel = val.equals(cur);
            c.setTextColor(sel ? Color.WHITE : 0xFFD6D6DE);
            c.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
            c.setPadding(dp(16), dp(9), dp(16), dp(9));
            c.setBackground(sheetChipBg(sel, false));
            c.setFocusable(true);
            c.setFocusableInTouchMode(true);
            noDefaultFocusRing(c);
            c.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { applyFilter(val); }
            });
            c.setOnFocusChangeListener(new View.OnFocusChangeListener() {
                @Override public void onFocusChange(View v, boolean has) {
                    v.setBackground(sheetChipBg(val.equals(filterVals[sheetGroup]), has));
                    if (has) scrollIntoView(sheetRow, v);
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = dp(10);
            sheetRow.addView(c, lp);
            if (sel) c.post(new Runnable() { @Override public void run() { c.requestFocus(); } });
        }
        filterSheet.setVisibility(View.VISIBLE);
    }

    private GradientDrawable sheetChipBg(boolean selected, boolean focused) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(focused ? ACCENT : (selected ? 0xFF3A3A46 : 0xFF20202A));
        d.setCornerRadius(dp(9));
        if (selected) d.setStroke(dp(2), focused ? 0xFFFF8A80 : 0xFFE5342B);
        return d;
    }

    private void applyFilter(String val) {
        if (sheetGroup < 0) return;
        filterVals[sheetGroup] = val;
        int gi = sheetGroup;
        filterSheet.setVisibility(View.GONE);
        sheetGroup = -1;
        rebuildFilterChips();
        albums.clear();
        page = 0;
        hasMore = true;
        albumAdapter.notifyDataSetChanged();
        loadMore();
        if (filterChips[gi] != null) filterChips[gi].requestFocus();
    }

    private String filterSummary() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < filterVals.length; i++) {
            if (filterVals[i].length() > 0) {
                if (sb.length() > 0) sb.append(" · ");
                sb.append(filterVals[i]);
            }
        }
        return sb.toString();
    }

    private void loadMore() {
        if (loading || !hasMore || curCol == null) return;
        loading = true;
        statusText.setText("加载中…");
        final int next = page + 1;
        final CctvApi.Column col = curCol;
        final String f0 = filterVals[0], f1 = filterVals[1], f2 = filterVals[2], f3 = filterVals[3];
        pool.execute(new Runnable() {
            @Override public void run() {
                try {
                    final List<CctvApi.Album> got = CctvApi.list(col, next, 30, f0, f1, f2, f3);
                    ui.post(new Runnable() {
                        @Override public void run() {
                            loading = false;
                            page = next;
                            if (got.isEmpty()) hasMore = false;
                            albums.addAll(got);
                            albumAdapter.notifyDataSetChanged();
                            String fs = filterSummary();
                            statusText.setText(col.name + (fs.length() > 0 ? " · " + fs : "")
                                    + " · 共 " + albums.size() + " 部" + (hasMore ? "" : "（已到末尾）"));
                            ensureFocus();
                        }
                    });
                } catch (final Exception e) {
                    ui.post(new Runnable() {
                        @Override public void run() {
                            loading = false;
                            statusText.setText("加载失败：" + e.getClass().getSimpleName()
                                    + "（按返回可重试）");
                        }
                    });
                }
            }
        });
    }

    /* ================= 详情页 ================= */

    private void buildDetailView() {
        detailView = new LinearLayout(this);
        detailView.setOrientation(LinearLayout.HORIZONTAL);
        detailView.setPadding(dp(36), dp(28), dp(36), dp(24));
        detailView.setVisibility(View.GONE);
        root.addView(detailView, full());

        posterView = new ImageView(this);
        posterView.setScaleType(ImageView.ScaleType.CENTER_CROP);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(dp(300), dp(420));
        plp.rightMargin = dp(28);
        detailView.addView(posterView, plp);

        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        detailView.addView(right, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.MATCH_PARENT, 1f));

        detailTitle = new TextView(this);
        detailTitle.setTextColor(TXT);
        detailTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26);
        detailTitle.setTypeface(null, android.graphics.Typeface.BOLD);
        right.addView(detailTitle);

        detailMeta = new TextView(this);
        detailMeta.setTextColor(SUB);
        detailMeta.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        detailMeta.setPadding(0, dp(8), 0, dp(8));
        right.addView(detailMeta);

        detailBrief = new TextView(this);
        detailBrief.setTextColor(0xFFCFCFD6);
        detailBrief.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        detailBrief.setMaxLines(5);
        detailBrief.setEllipsize(TextUtils.TruncateAt.END);
        right.addView(detailBrief);

        favBtn = new TextView(this);
        favBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        favBtn.setPadding(dp(18), dp(9), dp(18), dp(9));
        favBtn.setFocusable(true);
        favBtn.setFocusableInTouchMode(true);
        noDefaultFocusRing(favBtn);
        favBtn.setTextColor(TXT);
        LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        flp.topMargin = dp(14);
        right.addView(favBtn, flp);
        favBtn.setBackground(favChipBg(false));
        favBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (curAlbum == null) return;
                boolean now = Store.toggleFav(MainActivity.this, curAlbum);
                updateFavBtn(curAlbum);
                Toast.makeText(MainActivity.this,
                        now ? "已加入我的收藏" : "已取消收藏", Toast.LENGTH_SHORT).show();
                if (shelfView != null && shelfView.getVisibility() == View.VISIBLE
                        && shelfMode == 1) showShelf(1);
            }
        });
        favBtn.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override public void onFocusChange(View v, boolean has) {
                v.setBackground(favChipBg(has));
            }
        });

        LinearLayout epHead = new LinearLayout(this);
        epHead.setOrientation(LinearLayout.HORIZONTAL);
        epHead.setGravity(Gravity.CENTER_VERTICAL);
        epHead.setPadding(0, dp(20), 0, dp(10));

        TextView epLabel = new TextView(this);
        epLabel.setText("选集");
        epLabel.setTextColor(TXT);
        epLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        epLabel.setTypeface(null, android.graphics.Typeface.BOLD);
        epHead.addView(epLabel);

        epCount = new TextView(this);
        epCount.setTextColor(SUB);
        epCount.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        epCount.setPadding(dp(12), 0, 0, 0);
        epHead.addView(epCount);

        right.addView(epHead);

        epGrid = new GridView(this);
        epGrid.setNumColumns(6);
        epGrid.setHorizontalSpacing(dp(10));
        epGrid.setVerticalSpacing(dp(10));
        epGrid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        epGrid.setVerticalScrollBarEnabled(false);
        epGrid.setPadding(0, 0, 0, 0);
        epGrid.setClipToPadding(false);
        epGrid.setSelector(new android.graphics.drawable.ColorDrawable(0x00000000));
        epAdapter = new EpAdapter();
        epGrid.setAdapter(epAdapter);
        epGrid.setOnItemClickListener(new android.widget.AdapterView.OnItemClickListener() {
            @Override public void onItemClick(android.widget.AdapterView<?> p, View v, int pos, long id) {
                playEp(pos);
            }
        });
        right.addView(epGrid, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
    }

    private void updateFavBtn(CctvApi.Album a) {
        if (favBtn == null) return;
        boolean fav = Store.isFav(this, a == null ? "" : a.id);
        favBtn.setText(fav ? "★ 已收藏（OK 取消）" : "☆ 收藏");
        favBtn.setBackground(favChipBg(fav || favBtn.hasFocus()));
    }

    private GradientDrawable favChipBg(boolean hot) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(hot ? ACCENT : 0xFF20202A);
        d.setCornerRadius(dp(8));
        d.setStroke(dp(2), hot ? 0xFFFF8A80 : 0xFF3A3A46);
        return d;
    }

    private static String nz(String v) { return v == null ? "" : v; }

    private void openDetail(final CctvApi.Album a) {
        if (a == null) return;
        curAlbum = a;
        detailTitle.setText(nz(a.title));
        detailMeta.setText((nz(a.year).length() > 0 ? a.year + " · " : "")
                + (nz(a.area).length() > 0 ? a.area + " · " : "")
                + (a.count > 0 ? ("共 " + a.count + " 集") : ""));
        detailBrief.setText(nz(a.brief));
        updateFavBtn(a);
        epCount.setText("加载中…");
        ImageLoader.load(posterView, a.img);
        eps.clear();
        epAdapter.notifyDataSetChanged();
        showDetail();
        epGrid.setFocusable(false);

        pool.execute(new Runnable() {
            @Override public void run() {
                try {
                    final List<CctvApi.Ep> got = CctvApi.episodes(a.id);
                    ui.post(new Runnable() {
                        @Override public void run() {
                            eps.clear();
                            eps.addAll(got);
                            epAdapter.notifyDataSetChanged();
                            detailMeta.setText((nz(a.year).length() > 0 ? a.year + " · " : "")
                                    + (nz(a.area).length() > 0 ? a.area + " · " : "")
                                    + "共 " + eps.size() + " 集");
                            epCount.setText("共 " + eps.size() + " 集");
                            epGrid.setFocusable(true);
                            epGrid.requestFocus();
                            if (!eps.isEmpty()) {
                                epGrid.setSelection(0);
                                epGrid.postDelayed(new Runnable() {
                                    @Override public void run() {
                                        if (epGrid.getChildCount() > 0) epGrid.getChildAt(0).requestFocus();
                                    }
                                }, 120);
                            }
                        }
                    });
                } catch (final Exception e) {
                    ui.post(new Runnable() {
                        @Override public void run() {
                            detailMeta.setText("分集加载失败：" + e.getClass().getSimpleName());
                        }
                    });
                }
            }
        });
    }

    /* ================= 播放页 ================= */

    @SuppressLint("SetJavaScriptEnabled")
    private void buildPlayView() {
        playView = new FrameLayout(this);
        playView.setBackgroundColor(Color.BLACK);
        playView.setVisibility(View.GONE);
        root.addView(playView, full());

        web = new WebView(this);
        web.setBackgroundColor(Color.BLACK);
        // 让 WebView 始终能拿到焦点：方向键才不会用着用着就丢了
        web.setFocusable(true);
        web.setFocusableInTouchMode(true);
        web.setOverScrollMode(View.OVER_SCROLL_NEVER);
        noDefaultFocusRing(web);
        // 随 attach/detach 管理焦点：重载、切集、视图重新挂载时把焦点重新交回 WebView
        web.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View v) {
                ui.postDelayed(new Runnable() {
                    @Override public void run() {
                        if (playView != null && playView.getVisibility() == View.VISIBLE && web != null
                                && !barHasFocus() && !web.hasFocus()) web.requestFocus();
                    }
                }, 40);
            }
            @Override public void onViewDetachedFromWindow(View v) { }
        });
        web.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override public void onFocusChange(View v, boolean has) {
                if (has) return;
                // 焦点归属统一交给 restorePlayFocus()，不在回调里各自抢
                ui.postDelayed(new Runnable() {
                    @Override public void run() { restorePlayFocus(); }
                }, 40);
            }
        });
        playView.addView(web, full());

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        s.setUserAgentString(CctvApi.UA);
        if (android.os.Build.VERSION.SDK_INT >= 21) {
            s.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
        }
        WebView.setWebContentsDebuggingEnabled(true);

        web.setWebViewClient(new WebViewClient() {
            @Override public void onPageFinished(WebView v, String url) { injectPlayer(); }
        });
        web.setWebChromeClient(new WebChromeClient() {
            /* 不用系统全屏：全屏交给注入的 CSS，系统全屏会把按键焦点交给另一个窗口 */
            @Override public void onShowCustomView(View view, CustomViewCallback callback) {
                if (callback != null) callback.onCustomViewHidden();
                restorePlayFocusSoon(30);
            }

            @Override public void onHideCustomView() {
                restorePlayFocus();
                tvJs("window.__tv&&window.__tv.vfocus()");
            }
        });

        // 底部控制条：进度 / 时长 / 暂停 / 快退快进 / 下一集 / 清晰度
        playBar = new FrameLayout(this);
        playBar.setBackgroundColor(0xE60A0A0E);
        playBar.setVisibility(View.GONE);
        playBar.setPadding(dp(28), dp(14), dp(28), dp(14));
        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.gravity = Gravity.BOTTOM;
        playView.addView(playBar, blp);

        LinearLayout barBox = new LinearLayout(this);
        barBox.setOrientation(LinearLayout.VERTICAL);
        playBar.addView(barBox, full());

        LinearLayout row1 = new LinearLayout(this);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        row1.setGravity(Gravity.CENTER_VERTICAL);
        barBox.addView(row1);

        playTitle = new TextView(this);
        playTitle.setTextColor(TXT);
        playTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        row1.addView(playTitle, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        playTime = new TextView(this);
        playTime.setTextColor(0xFFD0D0D8);
        playTime.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        row1.addView(playTime);

        playProg = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        playProg.setMax(1000);
        playProg.setProgress(0);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(6));
        plp.topMargin = dp(10);
        plp.bottomMargin = dp(10);
        barBox.addView(playProg, plp);

        HorizontalScrollView bhs = new HorizontalScrollView(this);
        bhs.setHorizontalScrollBarEnabled(false);
        bhs.setFocusable(false);
        noDefaultFocusRing(bhs);
        barChips = new LinearLayout(this);
        barChips.setOrientation(LinearLayout.HORIZONTAL);
        bhs.addView(barChips);
        barBox.addView(bhs);

        btnPlay = barChip("暂　停", new Runnable() {
            @Override public void run() { tvJs("window.__tv.toggle()"); ui.postDelayed(statsTick, 400); }
        });
        btnBack15 = barChip("−15 秒", new Runnable() {
            @Override public void run() { tvJs("window.__tv.seek(-15)"); ui.postDelayed(statsTick, 400); }
        });
        TextView fwd = barChip("+15 秒", new Runnable() {
            @Override public void run() { tvJs("window.__tv.seek(15)"); ui.postDelayed(statsTick, 400); }
        });
        btnNext = barChip("下一集", new Runnable() {
            @Override public void run() { playEp(playingIdx + 1); }
        });

        TextView qlabel = new TextView(this);
        qlabel.setText("　清晰度");
        qlabel.setTextColor(SUB);
        qlabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        barChips.addView(qlabel);
    }

    private TextView barChip(String text, final Runnable action) {
        final TextView t = new TextView(this);
        t.setText(text);
        t.setTextColor(0xFFE6E6EC);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        t.setPadding(dp(14), dp(8), dp(14), dp(8));
        t.setBackground(barChipBg(false, false));
        t.setFocusable(true);
        t.setFocusableInTouchMode(true);
        noDefaultFocusRing(t);
        if (action != null) t.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { action.run(); }
        });
        t.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override public void onFocusChange(View v, boolean has) {
                v.setBackground(barChipBg(has, false));
                if (has) scrollIntoView(barChips, v);
            }
        });
        t.setOnKeyListener(new View.OnKeyListener() {
            @Override public boolean onKey(View v, int code, KeyEvent ev) {
                if (ev.getAction() == KeyEvent.ACTION_DOWN
                        && (code == KeyEvent.KEYCODE_DPAD_DOWN || code == KeyEvent.KEYCODE_DPAD_UP)) {
                    hideBarNow();
                    restorePlayFocus();
                    return true;
                }
                return false;
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = dp(8);
        barChips.addView(t, lp);
        return t;
    }

    private GradientDrawable barChipBg(boolean focused, boolean selected) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(focused ? ACCENT : (selected ? 0xFF35353F : 0xFF23232B));
        d.setCornerRadius(dp(9));
        if (selected && !focused) d.setStroke(dp(2), ACCENT);
        return d;
    }

    private void setQualityChips(String list, String cur) {
        if (barChips == null) return;
        // 清掉上一次的清晰度按钮（保留前面的控制按钮和标签）
        for (int i = barChips.getChildCount() - 1; i >= 0; i--) {
            View v = barChips.getChildAt(i);
            if (Boolean.TRUE.equals(v.getTag(0x7f0f0001))) barChips.removeViewAt(i);
        }
        qChips.clear();
        if (list == null || list.length() == 0) return;
        String[] parts = list.split("[|,]");
        for (int i = 0; i < parts.length; i++) {
            final String q = parts[i].trim();
            if (q.length() == 0) continue;
            final TextView c = new TextView(this);
            c.setText(q);
            c.setTag(0x7f0f0001, Boolean.TRUE);
            c.setTag(0x7f0f0002, i);
            refreshQualityChip(c, q);
            c.setFocusable(true);
            c.setFocusableInTouchMode(true);
            noDefaultFocusRing(c);
            c.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { applyQuality(q); }
            });
            c.setOnFocusChangeListener(new View.OnFocusChangeListener() {
                @Override public void onFocusChange(View v, boolean has) {
                    refreshQualityChip(c, q);
                    if (has) scrollIntoView(barChips, v);
                }
            });
            c.setOnKeyListener(new View.OnKeyListener() {
                @Override public boolean onKey(View v, int code, KeyEvent ev) {
                    if (ev.getAction() != KeyEvent.ACTION_DOWN) return false;
                    // 左右在清晰度档之间切换；确定直接选当前档；上下收回控制条回到播放
                    if (code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_RIGHT) {
                        stepQuality(c, code == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : -1);
                        return true;
                    }
                    if (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER) {
                        applyQuality(q);
                        return true;
                    }
                    if (code == KeyEvent.KEYCODE_DPAD_DOWN || code == KeyEvent.KEYCODE_DPAD_UP) {
                        hideBarNow();
                        restorePlayFocus();
                        return true;
                    }
                    return false;
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = dp(8);
            barChips.addView(c, lp);
            qChips.add(c);
        }
    }

    private void refreshQualityChip(TextView c, String q) {
        boolean sel = q.equals(curQuality);
        c.setTextColor(sel ? Color.WHITE : 0xFFD6D6DE);
        c.setBackground(barChipBg(c.hasFocus(), sel));
    }

    /** 左右方向键在已有清晰度档之间循环移动焦点并选中。 */
    private void stepQuality(TextView from, int dir) {
        if (qChips.isEmpty()) return;
        int n = qChips.size();
        int idx = qChips.indexOf(from);
        if (idx < 0) idx = 0;
        int next = (idx + dir + n) % n;
        TextView target = qChips.get(next);
        target.requestFocus();
        applyQuality(target.getText().toString().trim());
    }

    private void applyQuality(String q) {
        if (q == null || q.length() == 0) return;
        curQuality = q;
        tvJs("window.__tv.setQ('" + q + "')");
        for (TextView c : qChips) refreshQualityChip(c, c.getText().toString().trim());
        ui.postDelayed(new Runnable() {
            @Override public void run() { refreshStats(); }
        }, 600);
    }

    /** 播放进度 / 时长 / 暂停状态 / 清晰度列表，从页面里取回来。 */
    private void refreshStats() {
        if (web == null || playBar == null || playBar.getVisibility() != View.VISIBLE) return;
        web.evaluateJavascript(
                "(function(){try{var v=document.querySelector('video');"
                        + "if(!v)return '';return Math.round(v.currentTime)+'|'+Math.round(v.duration||0)"
                        + "+'|'+(v.paused?1:0)+'|'+(window.__tv?(window.__tv.qnow?window.__tv.qnow():''):'')"
                        + "+'|'+(window.__tv&&window.__tv.qlist?window.__tv.qlist():'')}catch(e){return ''}})()",
                new android.webkit.ValueCallback<String>() {
                    @Override public void onReceiveValue(String v) {
                        if (v == null || v.length() < 2) return;
                        String s = v;
                        if (s.startsWith("\"") && s.endsWith("\"")) s = s.substring(1, s.length() - 1);
                        String[] p = s.split("\\|", -1);
                        if (p.length < 3) return;
                        try {
                            int t = (int) Double.parseDouble(p[0]);
                            int d = (int) Double.parseDouble(p[1]);
                            boolean paused = "1".equals(p[2]);
                            if (d > 0) {
                                playProg.setProgress((int) (t * 1000L / d));
                                playTime.setText(fmt(t) + " / " + fmt(d));
                            } else {
                                playTime.setText(fmt(t) + " / --:--");
                            }
                            btnPlay.setText(paused ? "播　放" : "暂　停");
                            if (p.length >= 5) {
                                String q = p[3];
                                String list = p[4];
                                if (list.length() > 0) {
                                    // 页面档位列表可能与已渲染的不一致（video.js 菜单项是逐步补齐的），
                                    // 内容有差异就整体重建，否则 chips 永远卡在第一次取到的那一档
                                    StringBuilder have = new StringBuilder();
                                    for (TextView c : qChips) {
                                        if (have.length() > 0) have.append(',');
                                        have.append(c.getText().toString().trim());
                                    }
                                    if (!list.equals(have.toString()) || !q.equals(curQuality)) {
                                        Log.i("TVSHELF", "qchips rebuild: " + have + " -> " + list);
                                        curQuality = q;
                                        setQualityChips(list, q);
                                    } else {
                                        // 列表已存在：只刷新高亮，避免选中后显示旧档
                                        curQuality = q;
                                        for (TextView c : qChips) refreshQualityChip(c, c.getText().toString().trim());
                                    }
                                }
                            }
                        } catch (Exception ignored) { }
                    }
                });
    }

    private static String fmt(int sec) {
        if (sec < 0) sec = 0;
        int h = sec / 3600, m = (sec % 3600) / 60, s = sec % 60;
        if (h > 0) return String.format("%d:%02d:%02d", h, m, s);
        return String.format("%02d:%02d", m, s);
    }

    private final Runnable statsTick = new Runnable() {
        @Override public void run() {
            if (playBar == null || playBar.getVisibility() != View.VISIBLE) return;
            refreshStats();
            ui.postDelayed(this, 800);
        }
    };

    private int playingIdx = 0;

    /** tv.cctv.cn 的详情页还是 flash 播放器壳（没有 <video>），统一走 tv.cctv.com 的 H5 播放器 */
    private static String fixPlayUrl(String u) {
        if (u == null) return "";
        if (u.indexOf("//tv.cctv.cn/") >= 0) return u.replace("//tv.cctv.cn/", "//tv.cctv.com/");
        if (u.startsWith("https://tv.cctv.cn")) return "https://tv.cctv.com" + u.substring(18);
        if (u.startsWith("http://tv.cctv.cn")) return "https://tv.cctv.com" + u.substring(17);
        return u;
    }

    private int playerFixTries = 0;
    private String playerLastUrl = "";

    /** 页面 6 秒还没生出 <video>：多半又是 flash 壳，换 .com 域名重载一次，最多两次 */
    private final Runnable playerGuard = new Runnable() {
        @Override public void run() {
            if (web == null || playView == null || playView.getVisibility() != View.VISIBLE) return;
            web.evaluateJavascript("document.querySelectorAll('video').length",
                    new android.webkit.ValueCallback<String>() {
                        @Override public void onReceiveValue(String val) {
                            if (val == null || val.trim().equals("0")) {
                                if (playerFixTries >= 2) return;
                                playerFixTries++;
                                String cur = web.getUrl();
                                String nxt = fixPlayUrl(cur);
                                if (nxt == null || nxt.length() == 0) return;
                                if (nxt.equals(cur)) {
                                    // 已经是 .com 还没播放器：换成无 ?from 的干净地址再试
                                    int q = nxt.indexOf('?');
                                    if (q > 0) nxt = nxt.substring(0, q);
                                }
                                if (nxt.equals(cur)) return;
                                android.util.Log.i("TVSHELF", "playerGuard reload " + nxt);
                                playerLastUrl = nxt;
                                web.loadUrl(nxt);
                                ui.postDelayed(playerGuard, 6000);
                            }
                        }
                    });
        }
    };

    private void playEp(int idx) {
        if (idx < 0 || idx >= eps.size()) return;
        android.util.Log.i("TVSHELF", "playEp idx=" + idx + " title=" + eps.get(idx).title + " url=" + eps.get(idx).url);
        playingIdx = idx;
        CctvApi.Ep e = eps.get(idx);        playTitle.setText(e.title);
        Store.addHistory(this, curAlbum, e.title, e.url);
        curQuality = "";
        setQualityChips("", "");
        showPlay();
        final String target = fixPlayUrl(e.url);
        web.loadUrl(target);
        restorePlayFocus();
        playerFixTries = 0;
        ui.removeCallbacks(playerGuard);
        ui.postDelayed(playerGuard, 6000);
    }

    private void injectPlayer() {
        String[] js = new String[]{
                "(function(){",
                "if(window.__tv&&window.__tv.refresh){window.__tv.refresh();return}",
                // 播放页下方和浮动层里的评论 / 分享 / 收藏 / 搜索条全部隐藏
                "var HIDE='#comment_iframe,#comment_iframe1,.XUQIU18897_pinglun,.comment,.ind_pinlun,.pl_box,'+",
                "'.md_0724,.ind_footersearch2_xq18058,.ind_footersearch2_xq18058_cemg,'+",
                "'iframe[src*=\"2019pl\"],iframe[src*=\"comment\"]';",
                // 顶部导航 / logo / 悬浮条：整块干掉，避免盖住播放区
                "var TOP='header,nav,.header,#header,.topbar,.top_bar,.top-nav,.top_nav,'+",
                "'.ind_nav,.nav_box,.channel_nav,.cctv_nav,.cctv-logo,.logo,.md_header,'+",
                "'.index_header,.searchbar,.search_bar,.crumbs,.md_breadcrumb';",
                "var css='html,body{margin:0!important;padding:0!important;height:100%!important;'+",
                "'overflow:hidden!important;background:#000!important}'+",
                "'*:focus{outline:0!important}'+",
                "'video{position:fixed!important;left:0!important;top:0!important;width:100vw!important;'+",
                "'height:100vh!important;object-fit:contain!important;background:#000!important;'+",
                "'z-index:2147483000!important}'+",
                "HIDE+'{display:none!important;height:0!important;visibility:hidden!important}'+",
                "TOP+'{display:none!important;visibility:hidden!important;height:0!important}';",
                "function apply(){var st=document.getElementById('__tv_css');",
                "if(!st){st=document.createElement('style');st.id='__tv_css';",
                "(document.head||document.documentElement).appendChild(st)}",
                "if(st.textContent!==css)st.textContent=css}",
                "function kill(root){var l=(root||document).querySelectorAll(HIDE);",
                "for(var i=0;i<l.length;i++){var n=l[i];if(!n)continue;",
                "n.style.setProperty('display','none','important');",
                "n.style.setProperty('visibility','hidden','important');",
                "n.style.setProperty('height','0','important')}}",
                "window.__tv={};",
                "window.__tv.v=function(){return document.querySelector('video')};",
                "window.__tv.play=function(){var v=window.__tv.v();if(!v)return;v.muted=false;",
                "var p=v.play();if(p&&p.catch)p.catch(function(){})};",
                "window.__tv.toggle=function(){var v=window.__tv.v();if(!v)return;",
                "if(v.paused){window.__tv.play()}else{v.pause()}};",
                "window.__tv.seek=function(d){var v=window.__tv.v();if(!v)return;",
                "var t=(v.currentTime||0)+d;if(t<0)t=0;if(v.duration&&t>v.duration)t=v.duration;v.currentTime=t};",
                // video 自己带 tabindex，页面内焦点才有落点
                "window.__tv.vfocus=function(){var v=window.__tv.v();if(!v)return;",
                "if(!v.getAttribute('tabindex'))v.setAttribute('tabindex','0');try{v.focus()}catch(e){}};",
                // 顶部内容兜底清理：屏幕最上方 2/10 的导航条一律隐藏（视频及其祖先除外）
                "function topoff(){var v=window.__tv.v();var vh=window.innerHeight||1080;",
                "var l=document.querySelectorAll('[class*=header],[id*=header],[class*=nav],'+",
                "'[id*=nav],[class*=top],[class*=bar]');",
                "for(var i=0;i<l.length;i++){var e=l[i];if(!e||e.tagName==='VIDEO')continue;",
                "if(v&&(e.contains(v)||v.contains(e)))continue;",
                "var r=e.getBoundingClientRect();if(!r||r.width<60||r.height<12)continue;",
                "if(r.top<=10&&r.bottom<=vh*0.55){e.style.setProperty('display','none','important');",
                "e.style.setProperty('visibility','hidden','important')}}}",
                "window.__tv.topoff=topoff;",
                "window.__tv.refresh=function(){apply();kill();topoff();window.__tv.vfocus()};",
                // 清晰度：video.js 的菜单项，默认挑最高一档（超清 > 高清 > 标清 > 流畅）
                "window.__tv.qitems=function(){var o=[],l=document.querySelectorAll('.vjs-playback-quality .vjs-menu-item');",
                "for(var i=0;i<l.length;i++){var t=(l[i].textContent||'').replace(/,.*$/,'').trim();",
                "if(t&&o.indexOf(t)<0)o.push(t)}return o};",
                "window.__tv.qlist=function(){return window.__tv.qitems().join(',')};",
                "window.__tv.qnow=function(){var e=document.querySelector('.vjs-playback-quality-value');",
                "return e?(e.textContent||'').replace(/,.*$/,'').trim():''};",
                "window.__tv.setQ=function(n){var l=document.querySelectorAll('.vjs-playback-quality .vjs-menu-item');",
                "for(var i=0;i<l.length;i++){var t=(l[i].textContent||'').replace(/,.*$/,'').trim();",
                "if(t===n){var a=l[i].querySelector('a')||l[i];try{a.click()}catch(e){l[i].click()}return 'ok'}}return 'no'};",
                "if(!window.__tv.qpicked){window.__tv.qpicked=1;var qt=setInterval(function(){",
                "var q=window.__tv.qitems(),cur=window.__tv.qnow(),v=window.__tv.v();",
                "if(!q.length)return;clearInterval(qt);",
                "if(!cur)return;if(q[0]!==cur&&(!v||v.currentTime<20)){window.__tv.setQ(q[0])}},2000)};",
                // 焦点守护：页面自己把焦点弄丢时抢回来
                "var last=null;",
                "document.addEventListener('focusin',function(e){last=e.target},true);",
                "function pick(){return document.querySelector('video,[tabindex=\"0\"],.tv-focusable,button,a')}",
                "function rescue(){var a=document.activeElement;",
                "if(!a||a===document.body||a===document.documentElement){",
                "var t=(last&&document.contains(last))?last:pick();",
                "if(t){try{t.focus()}catch(e){}}}}",
                "document.addEventListener('focusout',function(){setTimeout(rescue,50)},true);",
                "setInterval(rescue,2000);",
                // DOM 变了（集数列表/评论重新插入）就重新套一次
                "setInterval(function(){apply();kill();topoff()},1500);",
                "var mo=window.MutationObserver?new MutationObserver(function(ms){",
                "for(var i=0;i<ms.length;i++){var an=ms[i].addedNodes;",
                "for(var j=0;j<an.length;j++){var n=an[j];if(n.nodeType!==1)continue;",
                "if(n.matches&&n.matches(HIDE)){n.style.setProperty('display','none','important')}",
                "else if(n.querySelector&&n.querySelector(HIDE)){kill(n)}}}}):null;",
                "if(mo)mo.observe(document.documentElement,{childList:true,subtree:true});",
                "var n=0;var t=setInterval(function(){var v=window.__tv.v();",
                "if(v){window.__tv.play();window.__tv.vfocus();clearInterval(t)}else if(++n>40){",
                "clearInterval(t);var b=document.querySelector('.btn-play,.play-btn,[class*=bigplay],[class*=play]');",
                "if(b)b.click()}},400);",
                "apply();kill();topoff();",
                "})();"
        };
        StringBuilder sb = new StringBuilder();
        for (String s : js) sb.append(s);
        web.evaluateJavascript(sb.toString(), null);
    }

    private void tvJs(String expr) {
        if (web != null) web.evaluateJavascript("window.__tv&&" + expr, null);
    }

    /* ================= 视图切换 ================= */

    private void showList() {
        listView.setVisibility(View.VISIBLE);
        detailView.setVisibility(View.GONE);
        if (shelfView != null) shelfView.setVisibility(View.GONE);
        if (pageView != null) pageView.setVisibility(View.GONE);
        if (mineView != null) mineView.setVisibility(View.GONE);
        if (filterSheet != null) filterSheet.setVisibility(View.GONE);
        stopPlay();
        playView.setVisibility(View.GONE);
        albumGrid.requestFocus();
        ensureFocus();
    }

    private void showDetail() {
        listView.setVisibility(View.GONE);
        playView.setVisibility(View.GONE);
        if (shelfView != null) shelfView.setVisibility(View.GONE);
        detailView.setVisibility(View.VISIBLE);
        ensureFocus();
    }

    private void showPlay() {
        listView.setVisibility(View.GONE);
        detailView.setVisibility(View.GONE);
        if (shelfView != null) shelfView.setVisibility(View.GONE);
        if (mineView != null) mineView.setVisibility(View.GONE);
        if (pageView != null) pageView.setVisibility(View.GONE);
        if (filterSheet != null) filterSheet.setVisibility(View.GONE);
        playView.setVisibility(View.VISIBLE);
        curQuality = "";
        setQualityChips("", "");
        restorePlayFocus();
        showOverlay();
    }

    private void hideBarNow() {
        if (playBar == null) return;
        playBar.setVisibility(View.GONE);
        ui.removeCallbacks(hideOverlay);
        ui.removeCallbacks(statsTick);
        // 控制条收起后，焦点统一回到 WebView
        restorePlayFocus();
    }

    private final Runnable hideOverlay = new Runnable() {
        @Override public void run() {
            if (playBar == null) return;
            if (barChips != null && barChips.hasFocus()) return; // 正在操作不自动收
            hideBarNow();
        }
    };

    private void stopPlay() {
        hideBarNow();
        if (web != null) {
            web.loadUrl("about:blank");
        }
    }

    /* ================= 按键 ================= */

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        if (e.getAction() == KeyEvent.ACTION_DOWN) {
            focusSelfHeal();
            // GridView 在触摸模式下不会跟着焦点滚，最后一行按↓会直接丢焦点；这里手动接管
            if (gridArrow(albumGrid, e.getKeyCode(), albums.size())) return true;
            if (shelfView != null && shelfView.getVisibility() == View.VISIBLE
                    && gridArrow(shelfGrid, e.getKeyCode(), shelfAlbums.size())) return true;
            if (gridArrow(epGrid, e.getKeyCode(), eps.size())) return true;
        }
        if (playView.getVisibility() == View.VISIBLE) {
            boolean barOn = barHasFocus();
            if (!barOn) {
                // 按键前先确认 WebView 还握着焦点，抖一下也能自动抢回来
                restorePlayFocus();
                boolean down = e.getAction() == KeyEvent.ACTION_DOWN;
                switch (e.getKeyCode()) {
                    case KeyEvent.KEYCODE_DPAD_CENTER:
                    case KeyEvent.KEYCODE_ENTER:
                    case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:
                        if (down) { tvJs("window.__tv.toggle()"); showOverlay(); }
                        return true;
                    case KeyEvent.KEYCODE_DPAD_LEFT:
                    case KeyEvent.KEYCODE_MEDIA_REWIND:
                        if (down) { tvJs("window.__tv.seek(-15)"); showOverlay(); }
                        return true;
                    case KeyEvent.KEYCODE_DPAD_RIGHT:
                    case KeyEvent.KEYCODE_MEDIA_FAST_FORWARD:
                        if (down) { tvJs("window.__tv.seek(15)"); showOverlay(); }
                        return true;
                    case KeyEvent.KEYCODE_MEDIA_NEXT:
                        if (down) playEp(playingIdx + 1);
                        return true;
                    case KeyEvent.KEYCODE_DPAD_UP:
                    case KeyEvent.KEYCODE_DPAD_DOWN:
                    case KeyEvent.KEYCODE_MENU:
                        // 只抬出底部控制条；页面顶部那层导航永远不给它冒出来
                        if (down) { showBarFocus(); tvJs("window.__tv.topoff&&window.__tv.topoff()"); }
                        return true;
                    default:
                        break;
                }
            }
        }
        boolean ret = super.dispatchKeyEvent(e);
        // 这一枚按键可能刚把焦点推进了空容器（触控模式下的 GridView），当场救回
        if (e.getAction() == KeyEvent.ACTION_DOWN) healContainerFocus();
        return ret;
    }

    private void showOverlay() {
        if (playBar == null) return;
        playBar.setVisibility(View.VISIBLE);
        ui.removeCallbacks(hideOverlay);
        ui.postDelayed(hideOverlay, 6000);
        ui.removeCallbacks(statsTick);
        ui.post(statsTick);
        tvJs("window.__tv.topoff&&window.__tv.topoff()");
    }

    private void showBarFocus() {
        showOverlay();
        if (barChips != null && barChips.getChildCount() > 0) {
            barChips.getChildAt(0).requestFocus();
            ui.postDelayed(new Runnable() {
                @Override public void run() { refreshStats(); }
            }, 200);
        }
    }

    @Override
    public void onBackPressed() {
        if (pageView != null && pageView.getVisibility() == View.VISIBLE) {
            CookieManager.getInstance().flush();
            pageView.setVisibility(View.GONE);
            showMine();
            return;
        }
        if (shelfView != null && shelfView.getVisibility() == View.VISIBLE) {
            shelfView.setVisibility(View.GONE);
            showMine();
            return;
        }
        if (mineView != null && mineView.getVisibility() == View.VISIBLE) {
            mineView.setVisibility(View.GONE);
            listView.setVisibility(View.VISIBLE);
            ensureFocus();
            return;
        }
        if (filterSheet != null && filterSheet.getVisibility() == View.VISIBLE) {
            int gi = sheetGroup;
            filterSheet.setVisibility(View.GONE);
            sheetGroup = -1;
            if (gi >= 0 && filterChips[gi] != null) filterChips[gi].requestFocus();
            return;
        }
        if (playView.getVisibility() == View.VISIBLE) {
            hideBarNow();
            stopPlay();
            playView.setVisibility(View.GONE);
            if (curAlbum != null && curAlbum.single) {
                // 云端单条记录没有分集页，直接回海报墙
                if (detailFromShelf) showShelf(shelfMode); else showList();
                return;
            }
            detailView.setVisibility(View.VISIBLE);
            epGrid.setSelection(playingIdx);
            epGrid.requestFocus();
            ensureFocus();
            return;
        }
        if (detailView.getVisibility() == View.VISIBLE) {
            if (detailFromShelf) { showShelf(shelfMode); return; }
            showList();
            return;
        }
        super.onBackPressed();
    }

    @Override
    protected void onPause() {
        super.onPause();
        CookieManager.getInstance().flush();   // 把登录 Cookie 落盘
        if (web != null) { web.onPause(); web.pauseTimers(); }
    }

    @Override
    protected void onResume() {
        super.onResume();
        immersive();
        if (web != null) { web.resumeTimers(); web.onResume(); }
        focusSelfHeal();
        if (web != null && playView.getVisibility() == View.VISIBLE) restorePlayFocusSoon(80);
    }

    @Override
    protected void onDestroy() {
        if (web != null) {
            playView.removeView(web);
            web.destroy();
            web = null;
        }
        pool.shutdownNow();
        super.onDestroy();
    }

    /* ================= 适配器 ================= */

    private class AlbumAdapter extends BaseAdapter {
        private final List<CctvApi.Album> data;
        AlbumAdapter(List<CctvApi.Album> data) { this.data = data; }
        @Override public int getCount() { return data.size(); }
        @Override public Object getItem(int i) { return data.get(i); }
        @Override public long getItemId(int i) { return i; }

        @Override public View getView(int pos, View reuse, ViewGroup parent) {
            FrameLayout box;
            ImageView img;
            TextView tv;
            if (reuse == null) {
                box = new FrameLayout(MainActivity.this);
                box.setFocusable(true);
                box.setFocusableInTouchMode(true);
                noDefaultFocusRing(box);
                box.setBackgroundColor(CARD);

                img = new ImageView(MainActivity.this);
                img.setScaleType(ImageView.ScaleType.CENTER_CROP);
                box.addView(img, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, dp(150)));

                tv = new TextView(MainActivity.this);
                tv.setTextColor(TXT);
                tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
                tv.setMaxLines(2);
                tv.setEllipsize(TextUtils.TruncateAt.END);
                tv.setPadding(dp(8), dp(4), dp(8), dp(6));
                FrameLayout.LayoutParams tlp = new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                tlp.gravity = Gravity.BOTTOM;
                tlp.topMargin = dp(150);
                box.addView(tv, tlp);

                box.setTag(new Object[]{img, tv});
                box.setOnFocusChangeListener(focusFx);
            } else {
                box = (FrameLayout) reuse;
                Object[] tags = (Object[]) box.getTag();
                img = (ImageView) tags[0];
                tv = (TextView) tags[1];
            }
            CctvApi.Album a = data.get(pos);
            tv.setText(a.title);
            ImageLoader.load(img, a.img);
            // 重绑时把焦点底色补回来，否则滚动后高亮会被擦掉
            box.setBackgroundColor(box.isFocused() ? ACCENT : CARD);
            // 子 View 可聚焦时会吃掉点击，必须直接挂监听，否则遥控器 Enter 无效
            final int p = pos;
            box.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if (p < 0 || p >= data.size()) return;
                    CctvApi.Album it = data.get(p);
                    if (it == null) return;
                    if (it.single) playSingle(it); else openDetail(it);
                }
            });
            return box;
        }
    }

    private final View.OnFocusChangeListener focusFx = new View.OnFocusChangeListener() {
        @Override public void onFocusChange(View v, boolean has) {
            v.setBackgroundColor(has ? ACCENT : CARD);
            v.animate().scaleX(has ? 1.07f : 1f).scaleY(has ? 1.07f : 1f)
                    .setDuration(130).start();
            if (has) {
                v.setElevation(dp(10));
            } else v.setElevation(0);
        }
    };

    private class EpAdapter extends BaseAdapter {
        @Override public int getCount() { return eps.size(); }
        @Override public Object getItem(int i) { return eps.get(i); }
        @Override public long getItemId(int i) { return i; }

        @Override public View getView(int pos, View reuse, ViewGroup parent) {
            LinearLayout box;
            TextView num, sub;
            if (reuse == null) {
                box = new LinearLayout(MainActivity.this);
                box.setOrientation(LinearLayout.VERTICAL);
                box.setGravity(Gravity.CENTER);
                box.setFocusable(true);
                box.setFocusableInTouchMode(true);
                box.setPadding(dp(2), dp(4), dp(2), dp(4));

                num = new TextView(MainActivity.this);
                num.setGravity(Gravity.CENTER);
                num.setSingleLine(true);
                num.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
                num.setTypeface(null, android.graphics.Typeface.BOLD);
                box.addView(num, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

                sub = new TextView(MainActivity.this);
                sub.setGravity(Gravity.CENTER);
                sub.setSingleLine(true);
                sub.setEllipsize(TextUtils.TruncateAt.END);
                sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
                LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                slp.topMargin = dp(1);
                box.addView(sub, slp);

                box.setTag(new Object[]{num, sub});
                box.setOnFocusChangeListener(epFocusFx);
                noDefaultFocusRing(box);
                box.setLayoutParams(new GridView.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, dp(56)));
            } else {
                box = (LinearLayout) reuse;
                Object[] tags = (Object[]) box.getTag();
                num = (TextView) tags[0];
                sub = (TextView) tags[1];
            }

            CctvApi.Ep e = eps.get(pos);
            String title = e.title == null ? "" : e.title.trim();
            int cut = title.indexOf("》");
            if (cut > 0) title = title.substring(cut + 1).trim();
            num.setText(String.valueOf(epNumber(title, pos + 1)));
            if (title.matches("(?s).*第\\s*\\d+\\s*集.*")) {
                title = title.replaceAll("第\\s*\\d+\\s*集", "").trim();
            }
            if (title.equals("《")) title = "";
            sub.setText(title);
            paintEp(box, box.isFocused());

            final int p = pos;
            box.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { playEp(p); }
            });
            return box;
        }
    }

    private int epNumber(String title, int fallback) {
        if (title != null) {
            java.util.regex.Matcher m = java.util.regex.Pattern
                    .compile("第\\s*(\\d+)\\s*集").matcher(title);
            if (m.find()) {
                try { return Integer.parseInt(m.group(1)); } catch (Exception ignored) { }
            }
        }
        return fallback;
    }

    private GradientDrawable epBg(boolean focused) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setCornerRadius(dp(8));
        d.setColor(focused ? ACCENT : CARD);
        d.setStroke(dp(1), focused ? 0xFFFF7A6E : 0xFF2C2C36);
        return d;
    }

    private void paintEp(View box, boolean focused) {
        box.setBackground(epBg(focused));
        Object tag = box.getTag();
        if (tag instanceof Object[]) {
            TextView num = (TextView) ((Object[]) tag)[0];
            TextView sub = (TextView) ((Object[]) tag)[1];
            num.setTextColor(focused ? Color.WHITE : 0xFFECECF1);
            sub.setTextColor(focused ? 0xFFFFD9D5 : SUB);
        }
    }

    private final View.OnFocusChangeListener epFocusFx = new View.OnFocusChangeListener() {
        @Override public void onFocusChange(View v, boolean has) {
            paintEp(v, has);
            v.animate().scaleX(has ? 1.06f : 1f).scaleY(has ? 1.06f : 1f)
                    .setDuration(120).start();
            v.setElevation(has ? dp(8) : 0);
        }
    };

    /* ================= 工具 ================= */

    /** 焦点跑丢了就把它接回来（遥控器“按着按着就失效”的根因） */
    private void ensureFocus() {
        if (playView.getVisibility() == View.VISIBLE) {
            if (barHasFocus()) return;
            restorePlayFocus();
            return;
        }
        if (pageView != null && pageView.getVisibility() == View.VISIBLE) {
            if (pageWeb != null) pageWeb.requestFocus();
            return;
        }
        if (shelfView != null && shelfView.getVisibility() == View.VISIBLE) {
            if (getCurrentFocus() == null && shelfGrid.getChildCount() > 0)
                shelfGrid.getChildAt(0).requestFocus();
            return;
        }
        if (mineView != null && mineView.getVisibility() == View.VISIBLE) {
            if (getCurrentFocus() == null && mineView.getChildCount() > 3)
                mineView.getChildAt(2).requestFocus();
            return;
        }
        if (detailView.getVisibility() == View.VISIBLE) {
            if (epGrid.getChildCount() > 0) {
                View sel = epGrid.getSelectedView() != null
                        ? epGrid.getSelectedView() : epGrid.getChildAt(0);
                if (sel != null) sel.requestFocus();
            }
            return;
        }
        albumGrid.post(new Runnable() {
            @Override public void run() {
                if (albumGrid.getChildCount() == 0) return;
                // 表格里 selected 位置在触控模式下可能是无效值，只补“完全没焦点”的情况
                if (getCurrentFocus() != null) return;
                View sel = albumGrid.getSelectedView();
                if (sel == null) {
                    albumGrid.setSelection(0);
                    sel = albumGrid.getChildAt(0);
                }
                if (sel != null && !sel.hasFocus()) sel.requestFocus();
            }
        });
    }

    private FrameLayout.LayoutParams full() {
        return new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
    }

    private static void noDefaultFocusRing(View v) {
        if (Build.VERSION.SDK_INT >= 26) v.setDefaultFocusHighlightEnabled(false);
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    private void immersive() {
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }
}
