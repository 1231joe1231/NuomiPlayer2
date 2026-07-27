package com.nuomi;

import android.app.Notification;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Bitmap;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Bundle;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.support.v4.media.session.MediaSessionCompat;
import android.util.Log;
import androidx.core.app.NotificationCompat;
import androidx.localbroadcastmanager.content.LocalBroadcastManager;
import java.util.Iterator;
import java.util.List;
import java.util.Set;

/* loaded from: classes2.dex */
public class MusicSessionSniffer extends NotificationListenerService {
    private static final String ACTION_CONTROLLER = "com.nuomi.ACTION_CONTROLLER";
    private static final String ACTION_REQ_TOKEN = "com.nuomi.REQUEST_TOKEN";
    private final BroadcastReceiver reqTokenRx = new BroadcastReceiver() { // from class: com.nuomi.MusicSessionSniffer.1
        @Override // android.content.BroadcastReceiver
        public void onReceive(Context context, Intent intent) {
            Log.i("Sniffer", "📨 收到立即重发 Token 请求");
            MusicSessionSniffer.this.refreshSelectedController();
            MusicSessionSniffer.this.sendTokenIfAny();
        }
    };
    private MediaController selectedCtrl;
    private String selectedPkg;

    @Override // android.app.Service
    public void onCreate() {
        super.onCreate();
        Log.i("Sniffer", "🚀 MusicSessionSniffer 启动");
        LocalBroadcastManager.getInstance(this).registerReceiver(this.reqTokenRx, new IntentFilter(ACTION_REQ_TOKEN));
    }

    @Override // android.service.notification.NotificationListenerService, android.app.Service
    public void onDestroy() {
        LocalBroadcastManager.getInstance(this).unregisterReceiver(this.reqTokenRx);
        Log.i("Sniffer", "🛑 MusicSessionSniffer 已销毁");
        super.onDestroy();
    }

    @Override // android.service.notification.NotificationListenerService
    public void onListenerConnected() {
        Log.i("Sniffer", "🔌 已连接到通知监听服务");
        refreshSelectedController();
        sendTokenIfAny();
    }

    @Override // android.service.notification.NotificationListenerService
    public void onListenerDisconnected() {
        Log.w("Sniffer", "⚠️ 通知监听服务已断开，请求重新绑定");
        NotifAccessHelper.requestRebind(this);
        super.onListenerDisconnected();
    }

    @Override // android.service.notification.NotificationListenerService
    public void onNotificationPosted(StatusBarNotification statusBarNotification) {
        String packageName = statusBarNotification.getPackageName();
        String readChosenPkg = readChosenPkg();
        if (readChosenPkg != null && readChosenPkg.equals(packageName)) {
            Log.i("Sniffer", "🔔 收到来自已选中应用的通知: " + packageName);
            dumpNotification(statusBarNotification);
            refreshSelectedController();
            sendTokenIfAny();
        }
    }

    private void dumpNotification(StatusBarNotification statusBarNotification) {
        String sb;
        Notification notification = statusBarNotification.getNotification();
        if (notification == null) {
            return;
        }
        Log.i("NotifWatch", "===== " + statusBarNotification.getPackageName() + " 通知内容 =====");
        Log.i("NotifWatch", "  tickerText = " + ((Object) notification.tickerText));
        Log.i("NotifWatch", "  category   = " + notification.category);
        Bundle bundle = notification.extras;
        if (bundle == null) {
            Log.i("NotifWatch", "  (extras=null)");
            return;
        }
        CharSequence charSequence = bundle.getCharSequence(NotificationCompat.EXTRA_TITLE);
        CharSequence charSequence2 = bundle.getCharSequence(NotificationCompat.EXTRA_TEXT);
        CharSequence charSequence3 = bundle.getCharSequence(NotificationCompat.EXTRA_SUB_TEXT);
        CharSequence charSequence4 = bundle.getCharSequence(NotificationCompat.EXTRA_BIG_TEXT);
        CharSequence charSequence5 = bundle.getCharSequence(NotificationCompat.EXTRA_INFO_TEXT);
        CharSequence charSequence6 = bundle.getCharSequence(NotificationCompat.EXTRA_SUMMARY_TEXT);
        CharSequence charSequence7 = bundle.getCharSequence(NotificationCompat.EXTRA_TITLE_BIG);
        Log.i("NotifWatch", "  EXTRA_TITLE       = " + ((Object) charSequence));
        Log.i("NotifWatch", "  EXTRA_TEXT        = " + ((Object) charSequence2));
        Log.i("NotifWatch", "  EXTRA_SUB_TEXT    = " + ((Object) charSequence3));
        Log.i("NotifWatch", "  EXTRA_BIG_TEXT    = " + ((Object) charSequence4));
        Log.i("NotifWatch", "  EXTRA_INFO_TEXT   = " + ((Object) charSequence5));
        Log.i("NotifWatch", "  EXTRA_SUMMARY_TEXT= " + ((Object) charSequence6));
        Log.i("NotifWatch", "  EXTRA_TITLE_BIG   = " + ((Object) charSequence7));
        Log.i("NotifWatch", "  --- 全部 extras key (" + bundle.keySet().size() + ") ---");
        for (String str : bundle.keySet()) {
            Object obj = bundle.get(str);
            if (obj == null) {
                sb = "null";
            } else if (obj instanceof CharSequence) {
                sb = obj.toString();
                if (sb.length() > 150) {
                    sb = "[len=" + sb.length() + "] " + sb.substring(0, 120) + "...";
                }
            } else if (obj instanceof Bitmap) {
                Bitmap bitmap = (Bitmap) obj;
                sb = "[Bitmap " + bitmap.getWidth() + "x" + bitmap.getHeight() + "]";
            } else {
                String obj2 = obj.toString();
                StringBuilder append = new StringBuilder("[").append(obj.getClass().getSimpleName()).append("] ");
                if (obj2.length() > 100) {
                    obj2 = obj2.substring(0, 100) + "...";
                }
                sb = append.append(obj2).toString();
            }
            Log.i("NotifWatch", "    " + str + " = " + sb);
        }
    }

    private String readChosenPkg() {
        return getSharedPreferences("session_pref", 0).getString("last_pkg", null);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void refreshSelectedController() {
        List<MediaController> list;
        MediaController mediaController;
        String readChosenPkg = readChosenPkg();
        this.selectedPkg = readChosenPkg;
        if (readChosenPkg == null) {
            this.selectedCtrl = null;
            Log.w("Sniffer", "⚠️ 当前没有用户选中的应用");
            return;
        }
        MediaSessionManager mediaSessionManager = (MediaSessionManager) getSystemService("media_session");
        if (mediaSessionManager == null) {
            Log.w("Sniffer", "❌ 无法获取 MediaSessionManager");
            return;
        }
        try {
            list = mediaSessionManager.getActiveSessions(new ComponentName(this, (Class<?>) MusicSessionSniffer.class));
        } catch (SecurityException unused) {
            list = null;
        }
        if (list == null || list.isEmpty()) {
            try {
                list = mediaSessionManager.getActiveSessions(null);
            } catch (Throwable unused2) {
            }
        }
        Log.i("Sniffer", "📊 活跃会话数量 = " + (list == null ? 0 : list.size()));
        if (list == null) {
            this.selectedCtrl = null;
            return;
        }
        Iterator<MediaController> it = list.iterator();
        while (true) {
            if (!it.hasNext()) {
                mediaController = null;
                break;
            } else {
                mediaController = it.next();
                if (this.selectedPkg.equals(mediaController.getPackageName())) {
                    break;
                }
            }
        }
        if (mediaController == null) {
            Log.w("Sniffer", "⚠️ 当前选中的应用没有活跃会话: " + this.selectedPkg);
            this.selectedCtrl = null;
            return;
        }
        MediaController mediaController2 = this.selectedCtrl;
        if (mediaController2 == null || !mediaController2.getSessionToken().equals(mediaController.getSessionToken())) {
            this.selectedCtrl = mediaController;
            Log.i("Sniffer", "🎶 绑定到新会话: " + this.selectedPkg);
            dumpCapabilities(this.selectedCtrl);
            this.selectedCtrl.registerCallback(new MediaController.Callback() { // from class: com.nuomi.MusicSessionSniffer.2
                @Override // android.media.session.MediaController.Callback
                public void onMetadataChanged(MediaMetadata mediaMetadata) {
                    MusicSessionSniffer musicSessionSniffer = MusicSessionSniffer.this;
                    musicSessionSniffer.dumpMeta(musicSessionSniffer.selectedPkg, mediaMetadata);
                    MusicSessionSniffer musicSessionSniffer2 = MusicSessionSniffer.this;
                    musicSessionSniffer2.dumpMetaFull(musicSessionSniffer2.selectedPkg, mediaMetadata);
                }

                @Override // android.media.session.MediaController.Callback
                public void onPlaybackStateChanged(PlaybackState playbackState) {
                    MusicSessionSniffer musicSessionSniffer = MusicSessionSniffer.this;
                    musicSessionSniffer.dumpState(musicSessionSniffer.selectedPkg, playbackState);
                }
            });
            dumpMeta(this.selectedPkg, this.selectedCtrl.getMetadata());
            dumpState(this.selectedPkg, this.selectedCtrl.getPlaybackState());
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void sendTokenIfAny() {
        MediaController mediaController = this.selectedCtrl;
        if (mediaController == null || this.selectedPkg == null) {
            return;
        }
        MediaSessionCompat.Token fromToken = MediaSessionCompat.Token.fromToken(mediaController.getSessionToken());
        Intent intent = new Intent(ACTION_CONTROLLER);
        intent.putExtra("pkg", this.selectedPkg);
        intent.putExtra("binder", fromToken);
        LocalBroadcastManager.getInstance(this).sendBroadcast(intent);
        Log.i("Sniffer", "📡 已发送 Token 给应用: " + this.selectedPkg);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void dumpMeta(String str, MediaMetadata mediaMetadata) {
        if (mediaMetadata == null) {
            return;
        }
        Log.i("Sniffer", str + " 元数据 → 歌曲: " + mediaMetadata.getString("android.media.metadata.TITLE") + " | 歌手: " + mediaMetadata.getString("android.media.metadata.ARTIST") + " | 时长: " + mediaMetadata.getLong("android.media.metadata.DURATION") + "ms");
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void dumpState(String str, PlaybackState playbackState) {
        String valueOf;
        if (playbackState == null) {
            return;
        }
        if (playbackState.getState() == 3) {
            valueOf = "播放中";
        } else {
            valueOf = playbackState.getState() == 2 ? "已暂停" : String.valueOf(playbackState.getState());
        }
        Log.i("Sniffer", str + " 播放状态 → " + valueOf + " | 位置=" + playbackState.getPosition() + "ms");
    }

    private void dumpCapabilities(MediaController mediaController) {
        PlaybackState playbackState = mediaController.getPlaybackState();
        Log.i("Sniffer", "可用操作=" + (playbackState != null ? playbackState.getActions() : 0L) + " | 包名=" + mediaController.getPackageName());
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void dumpMetaFull(String str, MediaMetadata mediaMetadata) {
        String str2;
        if (mediaMetadata == null) {
            return;
        }
        Log.i("MetaWatch", "===== " + str + " metadata 变化 =====");
        String string = mediaMetadata.getString("android.media.metadata.TITLE");
        String string2 = mediaMetadata.getString("android.media.metadata.ARTIST");
        String string3 = mediaMetadata.getString("android.media.metadata.DISPLAY_TITLE");
        String string4 = mediaMetadata.getString("android.media.metadata.DISPLAY_SUBTITLE");
        String string5 = mediaMetadata.getString("android.media.metadata.DISPLAY_DESCRIPTION");
        long j = mediaMetadata.getLong("android.media.metadata.DURATION");
        Log.i("MetaWatch", "  TITLE        = " + string);
        Log.i("MetaWatch", "  ARTIST       = " + string2);
        Log.i("MetaWatch", "  DISPLAY_TIT  = " + string3);
        Log.i("MetaWatch", "  DISPLAY_SUB  = " + string4);
        Log.i("MetaWatch", "  DISPLAY_DESC = " + string5);
        Log.i("MetaWatch", "  DURATION     = " + j + "ms");
        Set<String> keySet = mediaMetadata.keySet();
        if (keySet == null || keySet.isEmpty()) {
            Log.i("MetaWatch", "  (keySet 为空)");
            return;
        }
        Log.i("MetaWatch", "  --- 全部 key (" + keySet.size() + ") ---");
        for (String str3 : keySet) {
            CharSequence text = mediaMetadata.getText(str3);
            if (text != null) {
                str2 = text.toString();
                if (str2.length() > 150) {
                    str2 = "[String len=" + str2.length() + "] " + str2.substring(0, 120) + "...";
                }
            } else {
                long j2 = mediaMetadata.getLong(str3);
                if (j2 != 0) {
                    str2 = String.valueOf(j2);
                } else {
                    Bitmap bitmap = mediaMetadata.getBitmap(str3);
                    if (bitmap != null) {
                        str2 = "[Bitmap " + bitmap.getWidth() + "x" + bitmap.getHeight() + "]";
                    } else {
                        str2 = "(empty/0)";
                    }
                }
            }
            Log.i("MetaWatch", "  " + str3 + " = " + str2);
        }
    }
}
