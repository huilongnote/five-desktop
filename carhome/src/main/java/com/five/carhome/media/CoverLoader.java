package com.five.carhome.media;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;

import com.five.carhome.core.LogX;

import java.io.ByteArrayOutputStream;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** 封面加载：支持 content://（聚合器缓存）、file://、网络 URL；带内存缓存与尺寸压缩。 */
public final class CoverLoader {
    public interface Cb {
        void onCover(String url, Bitmap bmp);
    }

    private static final LruCache<String, Bitmap> CACHE = new LruCache<>(16);
    private static final ExecutorService EXEC = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final int MAX_BYTES = 6 * 1024 * 1024;

    private CoverLoader() {
    }

    public static void load(Context ctx, final String url, final Cb cb) {
        if (url == null || url.isEmpty() || "null".equals(url)) {
            cb.onCover(url, null);
            return;
        }
        Bitmap cached = CACHE.get(url);
        if (cached != null) {
            cb.onCover(url, cached);
            return;
        }
        final Context app = ctx.getApplicationContext();
        EXEC.execute(new Runnable() {
            @Override
            public void run() {
                Bitmap bmp = null;
                try {
                    bmp = decode(app, url);
                } catch (Throwable t) {
                    LogX.w("Cover", "decode fail url=" + url + " err=" + t);
                }
                if (bmp != null) CACHE.put(url, bmp);
                final Bitmap out = bmp;
                MAIN.post(new Runnable() {
                    @Override
                    public void run() {
                        cb.onCover(url, out);
                    }
                });
            }
        });
    }

    private static Bitmap decode(Context ctx, String url) throws IOException {
        InputStream in;
        if (url.startsWith("content://")) {
            in = ctx.getContentResolver().openInputStream(Uri.parse(url));
        } else if (url.startsWith("file://")) {
            String path = Uri.parse(url).getPath();
            in = path == null ? null : new FileInputStream(path);
        } else if (url.startsWith("/")) {
            in = new FileInputStream(url);
        } else if (url.startsWith("http://") || url.startsWith("https://")) {
            HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
            c.setConnectTimeout(4000);
            c.setReadTimeout(6000);
            c.setInstanceFollowRedirects(true);
            in = c.getInputStream();
        } else {
            in = null;
        }
        if (in == null) return null;
        try {
            byte[] data = readAll(in);
            if (data == null || data.length == 0) return null;
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(data, 0, data.length, o);
            int sample = 1;
            if (o.outWidth > 0) {
                while (o.outWidth / sample > 512) sample *= 2;
            }
            o.inJustDecodeBounds = false;
            o.inSampleSize = sample;
            return BitmapFactory.decodeByteArray(data, 0, data.length, o);
        } finally {
            try {
                in.close();
            } catch (Throwable ignored) {
            }
        }
    }

    private static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        int total = 0;
        while ((n = in.read(buf)) > 0) {
            total += n;
            if (total > MAX_BYTES) break;
            bos.write(buf, 0, n);
        }
        return bos.toByteArray();
    }
}
