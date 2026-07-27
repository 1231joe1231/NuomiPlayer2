package com.nuomi.shared;

import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONObject;

public final class LyricFetcher {
    private static final String API_URL = "https://music.163.com/api/song/lyric?id=%s&lv=1";
    private static final String TAG = "LyricFetcher";
    private static final ExecutorService executor = Executors.newSingleThreadExecutor();
    private static final Handler mainHandler = new Handler(Looper.getMainLooper());
    private static final Map<String, String> lyricCache = new LinkedHashMap<String, String>(50, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, String> eldest) {
            return size() > 50;
        }
    };

    public interface Callback {
        void onLyricResult(String mediaId, String lyrics);
    }

    private LyricFetcher() {
    }

    public static void fetch(final String mediaId, final Callback callback) {
        if (mediaId == null || mediaId.isEmpty()) {
            Log.w(TAG, "mediaId 为空，跳过获取");
            mainHandler.post(new Runnable() {
                @Override
                public void run() {
                    callback.onLyricResult(mediaId, null);
                }
            });
        } else {
            executor.execute(new Runnable() {
                @Override
                public void run() {
                    final String lyrics = fetchSync(mediaId);
                    mainHandler.post(new Runnable() {
                        @Override
                        public void run() {
                            callback.onLyricResult(mediaId, lyrics);
                        }
                    });
                }
            });
        }
    }

    private static String fetchSync(String mediaId) {
        synchronized (lyricCache) {
            if (lyricCache.containsKey(mediaId)) {
                Log.i(TAG, "⚡ 从内存缓存中获取歌词 mediaId=" + mediaId);
                return lyricCache.get(mediaId);
            }
        }

        HttpURLConnection connection = null;
        try {
            URL url = new URL(String.format(API_URL, mediaId));
            connection = (HttpURLConnection) url.openConnection();
            connection.setRequestMethod("GET");
            connection.setConnectTimeout(5000);
            connection.setReadTimeout(5000);
            connection.setRequestProperty("User-Agent", "NuomiPlayer/1.0");

            int responseCode = connection.getResponseCode();
            if (responseCode != 200) {
                Log.w(TAG, "HTTP " + responseCode + " for mediaId=" + mediaId);
                return null;
            }

            BufferedReader reader = new BufferedReader(new InputStreamReader(connection.getInputStream(), "UTF-8"));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line);
            }
            reader.close();

            JSONObject jsonObject = new JSONObject(sb.toString());
            if (!jsonObject.has("lrc")) {
                Log.i(TAG, "API 返回无歌词 mediaId=" + mediaId);
                return null;
            }

            JSONObject lrcObj = jsonObject.getJSONObject("lrc");
            String optString = lrcObj.optString("lyric", null);
            if (optString == null || optString.isEmpty()) {
                Log.i(TAG, "API 返回无歌词 mediaId=" + mediaId);
                return null;
            }

            synchronized (lyricCache) {
                lyricCache.put(mediaId, optString);
            }

            Log.i(TAG, "获取歌词成功 mediaId=" + mediaId + " len=" + optString.length());
            return optString;
        } catch (Exception e) {
            Log.e(TAG, "获取歌词失败 mediaId=" + mediaId, e);
            return null;
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }
}
