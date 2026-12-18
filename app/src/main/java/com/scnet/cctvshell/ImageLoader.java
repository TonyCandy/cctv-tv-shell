package com.scnet.cctvshell;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.widget.ImageView;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** 极简图片加载：内存缓存 + 4 线程 + tag 校验防错位。 */
public class ImageLoader {

    private static final LruCache<String, Bitmap> CACHE = new LruCache<String, Bitmap>(48 * 1024 * 1024) {
        @Override
        protected int sizeOf(String key, Bitmap value) {
            return value.getByteCount();
        }
    };
    private static final ExecutorService POOL = Executors.newFixedThreadPool(4);
    private static final Handler UI = new Handler(Looper.getMainLooper());

    public static void load(final ImageView iv, final String url) {
        if (iv == null) return;
        iv.setTag(url);
        if (url == null || url.length() == 0) { iv.setImageDrawable(null); return; }
        Bitmap hit = CACHE.get(url);
        if (hit != null) { iv.setImageBitmap(hit); return; }
        iv.setImageDrawable(null);
        POOL.execute(new Runnable() {
            @Override
            public void run() {
                Bitmap bm = null;
                try {
                    HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
                    c.setConnectTimeout(12000);
                    c.setReadTimeout(15000);
                    c.setRequestProperty("User-Agent", CctvApi.UA);
                    c.setRequestProperty("Referer", "https://tv.cctv.com/");
                    InputStream in = c.getInputStream();
                    bm = BitmapFactory.decodeStream(in);
                    in.close();
                    c.disconnect();
                    if (bm != null) CACHE.put(url, bm);
                } catch (Exception ignored) {
                }
                final Bitmap fb = bm;
                UI.post(new Runnable() {
                    @Override
                    public void run() {
                        if (url.equals(iv.getTag()) && fb != null) iv.setImageBitmap(fb);
                    }
                });
            }
        });
    }
}
