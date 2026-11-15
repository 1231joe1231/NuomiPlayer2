package com.nuomi.shared;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ResolveInfo;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.os.Handler;
import android.os.Looper;
import android.support.v4.media.MediaBrowserCompat;
import android.support.v4.media.session.MediaSessionCompat;
import android.util.Log;
import java.util.List;

/**
 * 上车后自动连上上次选的播放器（比如网易云），不用再在车机上手动点一次。
 *
 * 1. 播放器已经有播放会话：直接连。
 * 2. 一直监听系统的播放会话列表：选中的播放器的会话一出现（或者换了新会话）就连上。
 * 3. 播放器没在运行：像 Android Auto 那样连它的媒体浏览服务，把它在后台叫醒并拿到会话。
 * 4. 播放器拒绝连接：交给调用方兜底（发"点击打开"通知）。
 */
final class AutoBinder {
    interface Sink {
        /** 拿到了选中播放器的会话。 */
        void onSession(String pkg, MediaSessionCompat.Token token, String how);

        /** 所有自动方法都失败了。 */
        void onGiveUp(String pkg);
    }

    private static final String TAG = "AutoBinder";
    private static final String BROWSER_ACTION = "android.media.browse.MediaBrowserService";

    private final Context ctx;
    private final Sink sink;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private String pkg;
    private MediaSessionManager.OnActiveSessionsChangedListener listener;
    private MediaBrowserCompat browser;

    AutoBinder(Context ctx, Sink sink) {
        this.ctx = ctx;
        this.sink = sink;
    }

    void start(String targetPkg) {
        stop();
        if (targetPkg == null) return;
        pkg = targetPkg;
        Log.i(TAG, "开始自动连接 " + pkg);
        listenForSessions();
        if (!bindActiveSession("已有会话")) {
            connectBrowser();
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
        if (browser != null) {
            try {
                browser.disconnect();
            } catch (Exception ignored) {
            }
            browser = null;
        }
        pkg = null;
    }

    private MediaSessionManager sessionManager() {
        return (MediaSessionManager) ctx.getSystemService(Context.MEDIA_SESSION_SERVICE);
    }

    private ComponentName snifferComponent() {
        return new ComponentName(ctx.getPackageName(), ctx.getPackageName() + ".MusicSessionSniffer");
    }

    private void listenForSessions() {
        MediaSessionManager msm = sessionManager();
        if (msm == null) return;
        listener = controllers -> {
            if (pkg != null) bindFrom(controllers, "会话出现");
        };
        try {
            msm.addOnActiveSessionsChangedListener(listener, snifferComponent(), handler);
        } catch (SecurityException e) {
            // 没有通知使用权时拿不到会话列表
            Log.w(TAG, "无法监听会话列表（通知使用权没开？）", e);
            listener = null;
        }
    }

    private boolean bindActiveSession(String how) {
        MediaSessionManager msm = sessionManager();
        if (msm == null) return false;
        try {
            return bindFrom(msm.getActiveSessions(snifferComponent()), how);
        } catch (SecurityException e) {
            Log.w(TAG, "读取会话列表失败", e);
            return false;
        }
    }

    private boolean bindFrom(List<MediaController> controllers, String how) {
        if (controllers == null) return false;
        for (MediaController mc : controllers) {
            if (pkg.equals(mc.getPackageName())) {
                sink.onSession(pkg, MediaSessionCompat.Token.fromToken(mc.getSessionToken()), how);
                return true;
            }
        }
        return false;
    }

    private void connectBrowser() {
        Intent intent = new Intent(BROWSER_ACTION).setPackage(pkg);
        List<ResolveInfo> services = ctx.getPackageManager().queryIntentServices(intent, 0);
        if (services == null || services.isEmpty() || services.get(0).serviceInfo == null) {
            Log.w(TAG, pkg + " 没有媒体浏览服务");
            sink.onGiveUp(pkg);
            return;
        }
        ComponentName service = new ComponentName(pkg, services.get(0).serviceInfo.name);
        final String target = pkg;
        Log.i(TAG, "通过媒体浏览服务叫醒 " + service.flattenToShortString());
        browser = new MediaBrowserCompat(ctx, service, new MediaBrowserCompat.ConnectionCallback() {
            @Override
            public void onConnected() {
                if (browser == null || !target.equals(pkg)) return;
                Log.i(TAG, "媒体浏览服务已连接: " + target);
                // 播放器被叫醒后通常会马上登记会话，优先用系统列表里的那个
                if (!bindActiveSession("叫醒后")) {
                    sink.onSession(target, browser.getSessionToken(), "媒体浏览服务");
                }
            }

            @Override
            public void onConnectionFailed() {
                Log.w(TAG, "媒体浏览服务拒绝连接: " + target);
                browser = null;
                if (target.equals(pkg) && !bindActiveSession("拒绝后重查")) {
                    sink.onGiveUp(target);
                }
            }

            @Override
            public void onConnectionSuspended() {
                Log.w(TAG, "媒体浏览服务断开: " + target);
            }
        }, null);
        try {
            browser.connect();
        } catch (Exception e) {
            Log.w(TAG, "连接媒体浏览服务出错", e);
            browser = null;
            sink.onGiveUp(target);
        }
    }
}
