package com.nuomi.shared;

import android.content.ComponentName;
import android.content.Context;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 盯着手机上所有的播放会话（糯米自己除外）：
 * - 视频 App（B站）开始放的时候，把还在放的音乐暂停掉。网易云不理会音频焦点，不暂停的话两个声音会叠在一起。
 * - 谁都没在放的时候通知 {@link #onIdle}，让 {@link StereoKeeper} 把音频焦点要回来。
 */
final class VideoPauser {
    private static final String TAG = "VideoPauser";
    private static final Set<String> VIDEO_PKGS = new HashSet<>(Arrays.asList("tv.danmaku.bili"));

    private final Context ctx;
    private final Runnable onIdle;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Map<MediaController, MediaController.Callback> watched = new HashMap<>();
    private MediaSessionManager.OnActiveSessionsChangedListener listener;

    VideoPauser(Context ctx, Runnable onIdle) {
        this.ctx = ctx;
        this.onIdle = onIdle;
    }

    void start() {
        if (listener != null) return;
        MediaSessionManager msm = sessionManager();
        if (msm == null) return;
        listener = this::watch;
        try {
            msm.addOnActiveSessionsChangedListener(listener, snifferComponent(), handler);
            Log.i(TAG, "开始盯播放会话，视频 App: " + VIDEO_PKGS);
            watch(msm.getActiveSessions(snifferComponent()));
        } catch (SecurityException e) {
            // 没有通知使用权时拿不到会话列表，只好直接要焦点
            Log.w(TAG, "无法监听会话列表（通知使用权没开？）", e);
            listener = null;
            onIdle.run();
        }
    }

    void stop() {
        MediaSessionManager msm = sessionManager();
        if (listener != null && msm != null) {
            try {
                msm.removeOnActiveSessionsChangedListener(listener);
            } catch (Exception ignored) {
            }
        }
        listener = null;
        for (Map.Entry<MediaController, MediaController.Callback> e : watched.entrySet()) {
            e.getKey().unregisterCallback(e.getValue());
        }
        watched.clear();
    }

    private void watch(List<MediaController> controllers) {
        if (controllers == null) return;
        // 已经消失的会话不再盯
        watched.entrySet().removeIf(e -> {
            boolean gone = true;
            for (MediaController mc : controllers) {
                if (mc.getSessionToken().equals(e.getKey().getSessionToken())) {
                    gone = false;
                    break;
                }
            }
            if (gone) e.getKey().unregisterCallback(e.getValue());
            return gone;
        });
        for (MediaController mc : controllers) {
            if (ctx.getPackageName().equals(mc.getPackageName()) || isWatched(mc)) continue;
            MediaController.Callback cb = new MediaController.Callback() {
                @Override
                public void onPlaybackStateChanged(PlaybackState state) {
                    if (isPlaying(state) && VIDEO_PKGS.contains(mc.getPackageName())) {
                        pauseMusic(mc.getPackageName());
                    }
                    checkIdle();
                }

                @Override
                public void onSessionDestroyed() {
                    checkIdle();
                }
            };
            mc.registerCallback(cb, handler);
            watched.put(mc, cb);
            if (isPlaying(mc.getPlaybackState()) && VIDEO_PKGS.contains(mc.getPackageName())) {
                pauseMusic(mc.getPackageName());
            }
        }
        checkIdle();
    }

    private boolean isWatched(MediaController mc) {
        for (MediaController w : watched.keySet()) {
            if (w.getSessionToken().equals(mc.getSessionToken())) return true;
        }
        return false;
    }

    /** Android Auto 断开时调用：所有还在放的都暂停，下车后不会在手机上外放。 */
    void pauseAll() {
        for (MediaController mc : watched.keySet()) {
            if (isPlaying(mc.getPlaybackState())) {
                Log.i(TAG, "Android Auto 断开，暂停 " + mc.getPackageName());
                mc.getTransportControls().pause();
            }
        }
    }

    /** 有视频 App 正在放。 */
    boolean videoPlaying() {
        for (MediaController mc : watched.keySet()) {
            if (VIDEO_PKGS.contains(mc.getPackageName()) && isPlaying(mc.getPlaybackState())) return true;
        }
        return false;
    }

    private static boolean isPlaying(PlaybackState s) {
        return s != null && s.getState() == PlaybackState.STATE_PLAYING;
    }

    private void checkIdle() {
        for (MediaController mc : watched.keySet()) {
            if (isPlaying(mc.getPlaybackState())) return;
        }
        onIdle.run();
    }

    private void pauseMusic(String videoPkg) {
        for (MediaController mc : watched.keySet()) {
            String pkg = mc.getPackageName();
            if (VIDEO_PKGS.contains(pkg)) continue;
            if (isPlaying(mc.getPlaybackState())) {
                Log.i(TAG, videoPkg + " 开始放了，暂停 " + pkg);
                mc.getTransportControls().pause();
            }
        }
    }

    private MediaSessionManager sessionManager() {
        return (MediaSessionManager) ctx.getSystemService(Context.MEDIA_SESSION_SERVICE);
    }

    private ComponentName snifferComponent() {
        return new ComponentName(ctx.getPackageName(), ctx.getPackageName() + ".MusicSessionSniffer");
    }
}
