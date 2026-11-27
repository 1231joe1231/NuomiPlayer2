package com.nuomi.shared;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.support.v4.media.MediaBrowserCompat;
import android.support.v4.media.MediaDescriptionCompat;
import android.support.v4.media.MediaMetadataCompat;
import android.support.v4.media.session.MediaControllerCompat;
import android.support.v4.media.session.MediaSessionCompat;
import android.support.v4.media.session.PlaybackStateCompat;
import android.util.Log;
import android.util.Pair;
import androidx.core.app.NotificationCompat;
import androidx.localbroadcastmanager.content.LocalBroadcastManager;
import androidx.media.MediaBrowserServiceCompat;
import com.nuomi.shared.LyricFetcher;
import com.nuomi.shared.MyMusicService;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/* loaded from: classes2.dex */
public class MyMusicService extends MediaBrowserServiceCompat {
    private static final String ACTION_CONTROLLER = "com.nuomi.ACTION_CONTROLLER";
    private static final String ACTION_TOGGLE_LYRICS_MODE = "com.nuomi.ACTION_TOGGLE_LYRICS_MODE";
    private static final String CHANNEL_ID = "nuomi_launch";
    private static final String CUSTOM_ACTION_REPEAT_MODE = "com.nuomi.REPEAT_MODE";
    private static final String CUSTOM_ACTION_SHOW_LYRICS = "com.nuomi.SHOW_LYRICS";
    private static final String PKG_NCM = "com.netease.cloudmusic";
    private static final String PKG_QQ = "com.tencent.qqmusic";
    private static final String PKG_ANDROID_AUTO = "com.google.android.projection.gearhead";
    private static final String TAG = "Mirror";
    // 连着 Android Auto 时撑住 48 kHz 立体声媒体通道，并在 B站开始放时暂停音乐
    private final StereoKeeper stereoKeeper = new StereoKeeper(this);
    private final VideoPauser videoPauser = new VideoPauser(this, this.stereoKeeper::reacquire);
    // 连上 Android Auto 后自动续播选中的播放器，每次连接只播一次（服务随 Android Auto 断开而销毁）
    private boolean autoPlayWanted = false;
    private boolean autoPlayDone = false;
    private MediaSessionCompat mSession;
    private MediaControllerCompat remoteCtrl;
    private final AutoBinder autoBinder = new AutoBinder(this, new AutoBinder.Sink() {
        @Override
        public void onSession(String pkg, MediaSessionCompat.Token token, String how) {
            if (MyMusicService.this.remoteCtrl != null && token.equals(MyMusicService.this.remoteCtrl.getSessionToken())) {
                return;
            }
            Log.i(MyMusicService.TAG, "自动连接 " + pkg + "（" + how + "）");
            // 走和通知嗅探一样的入口，歌词模式等状态会一起设置好
            Intent intent = new Intent(MyMusicService.ACTION_CONTROLLER);
            intent.putExtra("pkg", pkg);
            intent.putExtra("binder", token);
            MyMusicService.this.tokenRx.onReceive(MyMusicService.this, intent);
        }

        @Override
        public void onGiveUp(String pkg) {
            if (MyMusicService.this.remoteCtrl == null) {
                MyMusicService.this.launchOrNotify(pkg, MyMusicService.this.getSharedPreferences("session_pref", 0).getString("last_label", pkg));
            }
        }
    });
    private final MediaControllerCompat.Callback remoteCb = new RemoteCallback();
    private List<Pair<Long, String>> parsedLyrics = new ArrayList();
    private boolean isLyricsMode = false;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private int lastPlayMode = 0;
    private MediaMetadataCompat lastRemoteMeta = null;
    private PlaybackStateCompat lastRemoteState = null;
    private boolean suppressRemoteState = false;
    private final Runnable clearSuppression = new Runnable() { // from class: com.nuomi.shared.MyMusicService$$ExternalSyntheticLambda0
        @Override // java.lang.Runnable
        public final void run() {
            MyMusicService.this.lambda$new$0();
        }
    };
    private long basePosMs = 0;
    private long baseUpdateElapsed = 0;
    private float baseSpeed = 0.0f;
    private int baseState = 0;
    private long durationMs = 0;
    private String lastLyricsRaw = null;
    private boolean isNcmMode = false;
    private boolean isNcmSource = false;
    private String lastNcmMediaId = null;
    private String ncmFetchedLyrics = null;
    // 网易云翻译歌词（移植自 charlottejas/NuomiPlayer#13）：日语等非中英文歌词时上面显示翻译、下面显示原文
    private String ncmFetchedTranslation = null;
    private String lastTranslationRaw = null;
    private List<Pair<Long, String>> parsedTranslation = new ArrayList();
    private final Runnable lyricsUpdater = new Runnable() { // from class: com.nuomi.shared.MyMusicService.1
        @Override // java.lang.Runnable
        public void run() {
            if (MyMusicService.this.lyricsSupported() && MyMusicService.this.isLyricsMode && MyMusicService.this.remoteCtrl != null) {
                if (MyMusicService.this.baseState == 3) {
                    MyMusicService myMusicService = MyMusicService.this;
                    myMusicService.applyLyricsOverlay(myMusicService.lastRemoteMeta);
                }
                MyMusicService.this.handler.postDelayed(this, MyMusicService.this.delayToNextLine());
            }
        }
    };

    /** 到下一句歌词开始还有多久：准点换句，而不是每秒查一次（那样平均晚半秒）。 */
    long delayToNextLine() {
        if (this.baseState != 3 || this.parsedLyrics.isEmpty()) return 1000L;
        long now = clockPosition();
        long next = -1;
        for (Pair<Long, String> line : this.parsedLyrics) {
            if (line.first > now) { next = line.first; break; }
        }
        if (next < 0) return 1000L;
        // 多等 20 ms，确保到点时已经跨进下一句
        return Math.max(30L, Math.min(1000L, next - now + 20L));
    }
    private final BroadcastReceiver autoLyricsReceiver = new BroadcastReceiver() { // from class: com.nuomi.shared.MyMusicService.2
        @Override // android.content.BroadcastReceiver
        public void onReceive(Context context, Intent intent) {
            Log.i(MyMusicService.TAG, "received auto-lyrics request");
            if (!MyMusicService.this.lyricsSupported()) {
                Log.i(MyMusicService.TAG, "current source does not support lyrics, ignoring");
                return;
            }
            if (MyMusicService.this.isLyricsMode) {
                return;
            }
            MyMusicService.this.isLyricsMode = true;
            Log.i(MyMusicService.TAG, "lyrics mode enabled");
            if (MyMusicService.this.lastRemoteState != null) {
                MyMusicService myMusicService = MyMusicService.this;
                myMusicService.basePosMs = myMusicService.lastRemoteState.getPosition();
                MyMusicService myMusicService2 = MyMusicService.this;
                myMusicService2.baseSpeed = myMusicService2.lastRemoteState.getPlaybackSpeed();
                MyMusicService myMusicService3 = MyMusicService.this;
                myMusicService3.baseState = myMusicService3.lastRemoteState.getState();
                MyMusicService.this.baseUpdateElapsed = SystemClock.elapsedRealtime();
            }
            MyMusicService.this.handler.post(MyMusicService.this.lyricsUpdater);
            if (MyMusicService.this.remoteCtrl != null) {
                MyMusicService myMusicService4 = MyMusicService.this;
                myMusicService4.applyLyricsOverlay(myMusicService4.lastRemoteMeta);
                MyMusicService myMusicService5 = MyMusicService.this;
                myMusicService5.mirror(myMusicService5.remoteCtrl.getMetadata(), MyMusicService.this.remoteCtrl.getPlaybackState());
            }
        }
    };
    private final BroadcastReceiver tokenRx = new BroadcastReceiver() { // from class: com.nuomi.shared.MyMusicService.3
        @Override // android.content.BroadcastReceiver
        public void onReceive(Context context, Intent intent) {
            if (MyMusicService.ACTION_CONTROLLER.equals(intent.getAction())) {
                String stringExtra = intent.getStringExtra("pkg");
                if (stringExtra == null) {
                    Log.w(MyMusicService.TAG, "received controller broadcast without pkg");
                    return;
                }
                String string = MyMusicService.this.getSharedPreferences("session_pref", 0).getString("last_pkg", null);
                if (string == null || !string.equals(stringExtra)) {
                    Log.i(MyMusicService.TAG, "ignoring broadcast from=" + stringExtra + ", chosen=" + string);
                    return;
                }
                boolean z = !MyMusicService.PKG_QQ.equals(stringExtra);
                boolean equals = MyMusicService.PKG_NCM.equals(stringExtra);
                if (z != MyMusicService.this.isNcmMode || equals != MyMusicService.this.isNcmSource) {
                    MyMusicService.this.isNcmMode = z;
                    MyMusicService.this.isNcmSource = equals;
                    MyMusicService.this.ncmFetchedLyrics = null;
                    MyMusicService.this.lastNcmMediaId = null;
                    MyMusicService.this.lastLyricsRaw = null;
                    MyMusicService.this.clearTranslation();
                    MyMusicService.this.parsedLyrics.clear();
                    if (MyMusicService.this.isNcmMode && !MyMusicService.this.isNcmSource) {
                        Log.i(MyMusicService.TAG, "switched to unsupported source=" + stringExtra + ", disabling lyrics");
                        if (MyMusicService.this.isLyricsMode) {
                            MyMusicService.this.isLyricsMode = false;
                            MyMusicService.this.handler.removeCallbacks(MyMusicService.this.lyricsUpdater);
                            MyMusicService.this.suppressRemoteState = false;
                        }
                    } else if (MyMusicService.this.isNcmSource) {
                        Log.i(MyMusicService.TAG, "switched to NCM mode (API lyrics available)");
                    } else {
                        Log.i(MyMusicService.TAG, "switched to QQ mode (metadata lyrics available)");
                    }
                }
                MyMusicService.this.updateSessionActive("sourceChanged:" + stringExtra);
                MediaSessionCompat.Token token = (MediaSessionCompat.Token) intent.getParcelableExtra("binder");
                if (token == null) {
                    Log.w(MyMusicService.TAG, "broadcast missing binder Token");
                    return;
                }
                try {
                    if (MyMusicService.this.remoteCtrl != null) {
                        MyMusicService.this.remoteCtrl.unregisterCallback(MyMusicService.this.remoteCb);
                    }
                    MyMusicService.this.remoteCtrl = new MediaControllerCompat(MyMusicService.this, token);
                    MyMusicService.this.remoteCtrl.registerCallback(MyMusicService.this.remoteCb);
                    Log.i(MyMusicService.TAG, "bound remote controller pkg=" + stringExtra);
                    MyMusicService myMusicService = MyMusicService.this;
                    myMusicService.mirror(myMusicService.remoteCtrl.getMetadata(), MyMusicService.this.remoteCtrl.getPlaybackState());
                    MyMusicService.this.updateSessionActive("autoLyricsOnStartup");
                    MyMusicService.this.notifyChildrenChanged("__default__");
                    MyMusicService.this.notifyChildrenChanged("__active__");
                    MyMusicService.this.maybeAutoPlay();
                } catch (Exception e) {
                    Log.e(MyMusicService.TAG, "failed to bind controller", e);
                }
            }
        }
    };

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$new$0() {
        this.suppressRemoteState = false;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public boolean lyricsSupported() {
        return !this.isNcmMode || this.isNcmSource;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void updateSessionActive(String str) {
        boolean z = lyricsSupported() && this.isLyricsMode;
        if (this.mSession.isActive() != z) {
            this.mSession.setActive(z);
            Log.i(TAG, "setActive=" + z + " reason=" + str);
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public PlaybackStateCompat buildMinimalState(int i, long j, float f) {
        return new PlaybackStateCompat.Builder().setState(i, j, f, SystemClock.elapsedRealtime()).setActions(822L).build();
    }

    private long clockPosition() {
        if (this.baseState == 3) {
            long elapsedRealtime = (long) (this.basePosMs + (((float) (SystemClock.elapsedRealtime() - this.baseUpdateElapsed)) * this.baseSpeed));
            long j = this.durationMs;
            if (j > 0) {
                elapsedRealtime = Math.min(elapsedRealtime, j);
            }
            return Math.max(0L, elapsedRealtime);
        }
        return this.basePosMs;
    }

    /* JADX INFO: Access modifiers changed from: private */
    /* loaded from: classes2.dex */
    public class RemoteCallback extends MediaControllerCompat.Callback {
        private RemoteCallback() {
        }

        @Override // android.support.v4.media.session.MediaControllerCompat.Callback
        public void onMetadataChanged(MediaMetadataCompat mediaMetadataCompat) {
            String string;
            MyMusicService.this.lastRemoteMeta = mediaMetadataCompat;
            if (MyMusicService.this.isNcmSource && mediaMetadataCompat != null && (string = mediaMetadataCompat.getString("android.media.metadata.MEDIA_ID")) != null && !string.equals(MyMusicService.this.lastNcmMediaId)) {
                MyMusicService.this.lastNcmMediaId = string;
                MyMusicService.this.ncmFetchedLyrics = null;
                MyMusicService.this.lastLyricsRaw = null;
                MyMusicService.this.parsedLyrics.clear();
                MyMusicService.this.clearTranslation();
                Log.i(MyMusicService.TAG, "NCM song changed, fetching lyrics for mediaId=" + string);
                MyMusicService.this.scheduleBump("切歌");
                LyricFetcher.fetch(string, new LyricFetcher.Callback() { // from class: com.nuomi.shared.MyMusicService$RemoteCallback$$ExternalSyntheticLambda0
                    @Override // com.nuomi.shared.LyricFetcher.Callback
                    public final void onLyricResult(String str, String str2, String translation) {
                        MyMusicService.RemoteCallback.this.lambda$onMetadataChanged$0(str, str2, translation);
                    }
                });
            }
            MyMusicService.this.mirror(mediaMetadataCompat, null);
        }

        /* JADX INFO: Access modifiers changed from: private */
        public /* synthetic */ void lambda$onMetadataChanged$0(String str, String str2, String translation) {
            if (str == null || !str.equals(MyMusicService.this.lastNcmMediaId)) {
                return;
            }
            MyMusicService.this.ncmFetchedLyrics = str2;
            MyMusicService.this.ncmFetchedTranslation = translation;
            Log.i(MyMusicService.TAG, "NCM lyrics fetched: " + (str2 != null ? "len=" + str2.length() : "null"));
            if (!MyMusicService.this.isLyricsMode || str2 == null) {
                return;
            }
            MyMusicService myMusicService = MyMusicService.this;
            myMusicService.applyLyricsOverlay(myMusicService.lastRemoteMeta);
        }

        @Override // android.support.v4.media.session.MediaControllerCompat.Callback
        public void onPlaybackStateChanged(PlaybackStateCompat playbackStateCompat) {
            PlaybackStateCompat previous = MyMusicService.this.lastRemoteState;
            boolean wasPlaying = previous != null && previous.getState() == PlaybackStateCompat.STATE_PLAYING;
            boolean nowPlaying = playbackStateCompat != null && playbackStateCompat.getState() == PlaybackStateCompat.STATE_PLAYING;
            if (nowPlaying && !wasPlaying) MyMusicService.this.scheduleBump("开始播放");
            MyMusicService.this.lastRemoteState = playbackStateCompat;
            MyMusicService.this.mirror(null, playbackStateCompat);
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void mirror(MediaMetadataCompat mediaMetadataCompat, PlaybackStateCompat playbackStateCompat) {
        Bitmap bitmap;
        if (mediaMetadataCompat != null) {
            if (lyricsSupported() && this.isLyricsMode) {
                applyLyricsOverlay(mediaMetadataCompat);
            } else {
                MediaMetadataCompat.Builder builder = new MediaMetadataCompat.Builder();
                String string = mediaMetadataCompat.getString("android.media.metadata.TITLE");
                String string2 = mediaMetadataCompat.getString("android.media.metadata.ARTIST");
                long j = mediaMetadataCompat.getLong("android.media.metadata.DURATION");
                long j2 = mediaMetadataCompat.getLong("ucar.media.metadata.PLAY_MODE");
                if (j2 != 0 || !this.isNcmMode) {
                    this.lastPlayMode = (int) j2;
                }
                builder.putString("android.media.metadata.TITLE", string);
                builder.putString("android.media.metadata.ARTIST", string2);
                if (j > 0) {
                    builder.putLong("android.media.metadata.DURATION", j);
                }
                if (this.isNcmMode) {
                    bitmap = mediaMetadataCompat.getBitmap("android.media.metadata.ALBUM_ART");
                    if (bitmap == null) {
                        bitmap = mediaMetadataCompat.getBitmap("android.media.metadata.DISPLAY_ICON");
                    }
                    if (bitmap == null) {
                        bitmap = mediaMetadataCompat.getBitmap("android.media.metadata.ART");
                    }
                } else {
                    bitmap = mediaMetadataCompat.getBitmap("android.media.metadata.ALBUM_ART");
                }
                if (bitmap != null) {
                    builder.putBitmap("android.media.metadata.ALBUM_ART", bitmap);
                }
                this.mSession.setMetadata(builder.build());
            }
        }
        if (playbackStateCompat != null) {
            if (lyricsSupported() && this.isLyricsMode) {
                if (!this.suppressRemoteState) {
                    this.basePosMs = playbackStateCompat.getPosition();
                    this.baseSpeed = playbackStateCompat.getPlaybackSpeed();
                    this.baseState = playbackStateCompat.getState();
                    this.baseUpdateElapsed = SystemClock.elapsedRealtime();
                }
                int state = playbackStateCompat.getState();
                if (state == 0 || state == 1) {
                    state = 2;
                }
                PlaybackStateCompat.Builder builder2 = new PlaybackStateCompat.Builder();
                long clockPosition = clockPosition();
                float f = this.baseSpeed;
                if (f == 0.0f) {
                    f = 1.0f;
                }
                PlaybackStateCompat.Builder actions = builder2.setState(state, clockPosition, f).setActions(822L);
                addLyricsButton(actions);
                addRepeatButton(actions, this.lastRemoteMeta);
                this.mSession.setPlaybackState(actions.build());
                return;
            }
            int state2 = playbackStateCompat.getState();
            if (state2 == 0 || state2 == 1) {
                return;
            }
            PlaybackStateCompat.Builder actions2 = new PlaybackStateCompat.Builder().setState(state2, playbackStateCompat.getPosition(), playbackStateCompat.getPlaybackSpeed()).setActions(822L);
            if (lyricsSupported()) {
                addLyricsButton(actions2);
                addRepeatButton(actions2, mediaMetadataCompat);
            }
            this.mSession.setPlaybackState(actions2.build());
        }
    }

    private void addLyricsButton(PlaybackStateCompat.Builder builder) {
        builder.addCustomAction(new PlaybackStateCompat.CustomAction.Builder(CUSTOM_ACTION_SHOW_LYRICS, "歌词", this.isLyricsMode ? R.drawable.ic_lyrics_24dp : R.drawable.ic_lyrics_outline_24dp).build());
    }

    private void addRepeatButton(PlaybackStateCompat.Builder builder, MediaMetadataCompat mediaMetadataCompat) {
        int i;
        int i2 = R.drawable.ic_repeat_24dp;
        if (mediaMetadataCompat != null) {
            long j = mediaMetadataCompat.getLong("ucar.media.metadata.PLAY_MODE");
            if (j != 0 || !this.isNcmMode) {
                this.lastPlayMode = (int) j;
            }
        }
        int i3 = this.lastPlayMode;
        if (i3 == 0) {
            i = R.drawable.ic_shuffle_24dp;
        } else if (i3 == 1) {
            i = R.drawable.ic_repeat_one_24dp;
        } else {
            i = R.drawable.ic_repeat_24dp;
        }
        builder.addCustomAction(new PlaybackStateCompat.CustomAction.Builder(CUSTOM_ACTION_REPEAT_MODE, "循环", i).build());
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void applyLyricsOverlay(MediaMetadataCompat mediaMetadataCompat) {
        String str;
        String str2;
        String str3;
        if (lyricsSupported() && this.isLyricsMode && mediaMetadataCompat != null) {
            long j = mediaMetadataCompat.getLong("ucar.media.metadata.PLAY_MODE");
            if (j != 0 || !this.isNcmMode) {
                this.lastPlayMode = (int) j;
            }
            long j2 = mediaMetadataCompat.getLong("android.media.metadata.DURATION");
            if (j2 > 0) {
                this.durationMs = j2;
            }
            if (!this.isNcmMode) {
                str = mediaMetadataCompat.getString("ucar.media.metadata.LYRICS_WHOLE");
            } else {
                str = this.isNcmSource ? this.ncmFetchedLyrics : null;
            }
            if (str != null && !str.equals(this.lastLyricsRaw)) {
                this.lastLyricsRaw = str;
                parseLyrics(str);
            }
            String translationRaw = this.isNcmSource ? this.ncmFetchedTranslation : null;
            if (translationRaw != null && !translationRaw.equals(this.lastTranslationRaw)) {
                this.lastTranslationRaw = translationRaw;
                this.parsedTranslation = parseLrc(translationRaw);
                Log.i(TAG, "parsed " + this.parsedTranslation.size() + " translation lines");
            }
            long clockPosition = clockPosition();
            str2 = "";
            String prevLine = null;
            String afterNextLine = null;
            if (this.parsedLyrics.isEmpty()) {
                str3 = "";
            } else {
                int size = this.parsedLyrics.size() - 1;
                int i = 0;
                int i2 = -1;
                while (i <= size) {
                    int i3 = (i + size) >>> 1;
                    if (((Long) this.parsedLyrics.get(i3).first).longValue() <= clockPosition) {
                        i = i3 + 1;
                        i2 = i3;
                    } else {
                        size = i3 - 1;
                    }
                }
                String str4 = i2 >= 0 ? (String) this.parsedLyrics.get(i2).second : "";
                int i4 = i2 + 1;
                str2 = str4;
                str3 = i4 < this.parsedLyrics.size() ? (String) this.parsedLyrics.get(i4).second : "";
                prevLine = i2 >= 1 ? (String) this.parsedLyrics.get(i2 - 1).second : "";
                afterNextLine = i2 + 2 < this.parsedLyrics.size() ? (String) this.parsedLyrics.get(i2 + 2).second : "";
                String translatedLine = i2 >= 0 && !isChineseOrEnglish(str4) ? lineAt(this.parsedTranslation, clockPosition) : null;
                if (translatedLine != null) {
                    str2 = translatedLine;
                    str3 = str4;
                }
            }
            MediaMetadataCompat.Builder builder = new MediaMetadataCompat.Builder();
            builder.putString("android.media.metadata.TITLE", str2);
            builder.putString("android.media.metadata.ARTIST", str3);
            String songTitle = mediaMetadataCompat.getString("android.media.metadata.TITLE");
            String songArtist = mediaMetadataCompat.getString("android.media.metadata.ARTIST");
            String songAlbum = mediaMetadataCompat.getString("android.media.metadata.ALBUM");
            String songLine = songTitle != null && songArtist != null ? songTitle + " - " + songArtist : songTitle;
            // 车上的 a4lyr 在全角竖线（U+FF5C）处拆专辑字段：歌名 - 歌手｜专辑｜上一句｜下下句。
            // 有歌词时发四段，仪表用歌词列布局；没歌词时只发两段，仪表用居中卡片。
            if (songLine != null && prevLine != null) {
                builder.putString("android.media.metadata.ALBUM", songLine + "｜" + (songAlbum != null ? songAlbum : "")
                        + "｜" + prevLine.replace('｜', '|') + "｜" + afterNextLine.replace('｜', '|'));
            } else if (songLine != null && songAlbum != null && !songAlbum.isEmpty()) {
                builder.putString("android.media.metadata.ALBUM", songLine + "｜" + songAlbum);
            } else if (songLine != null) {
                builder.putString("android.media.metadata.ALBUM", songLine);
            }
            Bitmap bitmap = mediaMetadataCompat.getBitmap("android.media.metadata.ALBUM_ART");
            if (bitmap == null && this.isNcmSource && (bitmap = mediaMetadataCompat.getBitmap("android.media.metadata.DISPLAY_ICON")) == null) {
                bitmap = mediaMetadataCompat.getBitmap("android.media.metadata.ART");
            }
            if (bitmap != null) {
                builder.putBitmap("android.media.metadata.ALBUM_ART", bitmap);
            }
            long j3 = this.durationMs;
            if (j3 > 0) {
                builder.putLong("android.media.metadata.DURATION", j3);
            }
            this.mSession.setMetadata(builder.build());
            int i5 = this.baseState;
            if (i5 == 0 || i5 == 1) {
                i5 = 2;
            }
            PlaybackStateCompat.Builder builder2 = new PlaybackStateCompat.Builder();
            long clockPosition2 = clockPosition();
            float f = this.baseSpeed;
            if (f == 0.0f) {
                f = 1.0f;
            }
            PlaybackStateCompat.Builder actions = builder2.setState(i5, clockPosition2, f).setActions(822L);
            addLyricsButton(actions);
            addRepeatButton(actions, this.lastRemoteMeta);
            this.mSession.setPlaybackState(actions.build());
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void clearTranslation() {
        this.ncmFetchedTranslation = null;
        this.lastTranslationRaw = null;
        this.parsedTranslation = new ArrayList();
    }

    private static List<Pair<Long, String>> parseLrc(String raw) {
        List<Pair<Long, String>> out = new ArrayList();
        Pattern compile = Pattern.compile("\\[(\\d{1,2}):(\\d{2}(?:\\.\\d{1,3})?)\\](.*)");
        for (String line : raw.split("\n")) {
            Matcher matcher = compile.matcher(line);
            if (matcher.find()) {
                long t = (long) (((Integer.parseInt(matcher.group(1)) * 60) + Float.parseFloat(matcher.group(2))) * 1000.0f);
                String text = matcher.group(3).trim();
                if (!text.isEmpty()) {
                    out.add(new Pair<>(Long.valueOf(t), text));
                }
            }
        }
        return out;
    }

    /** 取 timeMs 时刻正在唱的那一行；没有就返回 null。 */
    private static String lineAt(List<Pair<Long, String>> lines, long timeMs) {
        int lo = 0;
        int hi = lines.size() - 1;
        int ans = -1;
        while (lo <= hi) {
            int mid = (lo + hi) >>> 1;
            if (((Long) lines.get(mid).first).longValue() <= timeMs) {
                ans = mid;
                lo = mid + 1;
            } else {
                hi = mid - 1;
            }
        }
        return ans >= 0 ? (String) lines.get(ans).second : null;
    }

    /** 含日文假名就不是中英文；有汉字算中文；80% 以上是 ASCII 算英文。 */
    private static boolean isChineseOrEnglish(String text) {
        if (text == null || text.isEmpty()) {
            return true;
        }
        for (int i = 0; i < text.length(); i++) {
            Character.UnicodeBlock block = Character.UnicodeBlock.of(text.charAt(i));
            if (block == Character.UnicodeBlock.HIRAGANA || block == Character.UnicodeBlock.KATAKANA) {
                return false;
            }
        }
        int ascii = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (Character.UnicodeBlock.of(c) == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS) {
                return true;
            }
            if (c >= ' ' && c <= '~') {
                ascii++;
            }
        }
        return ascii > text.length() * 0.8;
    }

    private void parseLyrics(String str) {
        this.parsedLyrics.clear();
        Pattern compile = Pattern.compile("\\[(\\d{1,2}):(\\d{2}(?:\\.\\d{2,3})?)\\](.*)");
        for (String str2 : str.split("\n")) {
            Matcher matcher = compile.matcher(str2);
            if (matcher.find()) {
                long parseInt = (long) (((Integer.parseInt(matcher.group(1)) * 60) + Float.parseFloat(matcher.group(2))) * 1000.0f);
                String trim = matcher.group(3).trim();
                if (!trim.isEmpty()) {
                    this.parsedLyrics.add(new Pair<>(Long.valueOf(parseInt), trim));
                }
            }
        }
        Log.i(TAG, "parsed " + this.parsedLyrics.size() + " lyric lines");
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void launchOrNotify(String str, String str2) {
        Intent launchIntentForPackage = getPackageManager().getLaunchIntentForPackage(str);
        if (launchIntentForPackage == null) {
            Log.w(TAG, "No launch intent for " + str);
            return;
        }
        launchIntentForPackage.addFlags(268566528);
        try {
            startActivity(launchIntentForPackage);
            Log.i(TAG, "Launched " + str + " directly");
        } catch (Exception unused) {
            Log.i(TAG, "Direct launch blocked, sending notification for " + str);
            NotificationManager notificationManager = (NotificationManager) getSystemService("notification");
            if (notificationManager == null) {
                return;
            }
            NotificationChannel notificationChannel = new NotificationChannel(CHANNEL_ID, "启动播放器", 4);
            notificationChannel.setDescription("点击打开音乐 App");
            notificationManager.createNotificationChannel(notificationChannel);
            notificationManager.notify(1001, new NotificationCompat.Builder(this, CHANNEL_ID).setSmallIcon(android.R.drawable.ic_media_play).setContentTitle("点击打开 " + str2).setContentText("在手机上播放音乐后自动连接").setContentIntent(PendingIntent.getActivity(this, str.hashCode(), launchIntentForPackage, 201326592)).setAutoCancel(true).setPriority(1).build());
        }
    }

    @Override // androidx.media.MediaBrowserServiceCompat, android.app.Service
    public void onCreate() {
        super.onCreate();
        MediaSessionCompat mediaSessionCompat = new MediaSessionCompat(this, "MirrorSession");
        this.mSession = mediaSessionCompat;
        mediaSessionCompat.setFlags(1);
        setSessionToken(this.mSession.getSessionToken());
        this.mSession.setPlaybackState(buildMinimalState(0, 0L, 0.0f));
        updateSessionActive("onCreate");
        this.mSession.setCallback(new AnonymousClass4());
        LocalBroadcastManager localBroadcastManager = LocalBroadcastManager.getInstance(this);
        localBroadcastManager.registerReceiver(this.tokenRx, new IntentFilter(ACTION_CONTROLLER));
        localBroadcastManager.registerReceiver(this.autoLyricsReceiver, new IntentFilter(ACTION_TOGGLE_LYRICS_MODE));
        localBroadcastManager.sendBroadcast(new Intent("com.nuomi.REQUEST_TOKEN"));
        // 自动连上上次选的播放器：已有会话就直接连，没在运行就在后台叫醒它
        String lastPkg = getSharedPreferences("session_pref", 0).getString("last_pkg", null);
        if (this.remoteCtrl == null && lastPkg != null) {
            this.autoBinder.start(lastPkg);
        }
        boolean z = getSharedPreferences("settings", 0).getBoolean("autoLyrics", false);
        Log.i(TAG, "autoLyrics=" + z);
        if (z && lyricsSupported() && !this.isLyricsMode) {
            this.isLyricsMode = true;
            PlaybackStateCompat playbackStateCompat = this.lastRemoteState;
            if (playbackStateCompat != null) {
                this.basePosMs = playbackStateCompat.getPosition();
                this.baseSpeed = this.lastRemoteState.getPlaybackSpeed();
                this.baseState = this.lastRemoteState.getState();
                this.baseUpdateElapsed = SystemClock.elapsedRealtime();
            }
            this.handler.post(this.lyricsUpdater);
            if (this.remoteCtrl != null) {
                applyLyricsOverlay(this.lastRemoteMeta);
                mirror(this.remoteCtrl.getMetadata(), this.remoteCtrl.getPlaybackState());
            }
        }
    }

    /* JADX INFO: Access modifiers changed from: package-private */
    /* renamed from: com.nuomi.shared.MyMusicService$4, reason: invalid class name */
    /* loaded from: classes2.dex */
    public class AnonymousClass4 extends MediaSessionCompat.Callback {
        AnonymousClass4() {
        }

        @Override // android.support.v4.media.session.MediaSessionCompat.Callback
        public void onPlay() {
            if (MyMusicService.this.remoteCtrl != null) {
                MyMusicService.this.remoteCtrl.getTransportControls().play();
            }
        }

        @Override // android.support.v4.media.session.MediaSessionCompat.Callback
        public void onPause() {
            if (MyMusicService.this.remoteCtrl != null) {
                MyMusicService.this.remoteCtrl.getTransportControls().pause();
            }
        }

        @Override // android.support.v4.media.session.MediaSessionCompat.Callback
        public void onSkipToNext() {
            if (MyMusicService.this.remoteCtrl != null) {
                MyMusicService.this.remoteCtrl.getTransportControls().skipToNext();
            }
        }

        @Override // android.support.v4.media.session.MediaSessionCompat.Callback
        public void onSkipToPrevious() {
            if (MyMusicService.this.remoteCtrl != null) {
                MyMusicService.this.remoteCtrl.getTransportControls().skipToPrevious();
            }
        }

        @Override // android.support.v4.media.session.MediaSessionCompat.Callback
        public void onPlayFromMediaId(String str, Bundle bundle) {
            String str2;
            if (str == null) {
                return;
            }
            Log.i(MyMusicService.TAG, "onPlayFromMediaId: " + str);
            try {
                str2 = MyMusicService.this.getPackageManager().getApplicationLabel(MyMusicService.this.getPackageManager().getApplicationInfo(str, 0)).toString();
            } catch (Exception unused) {
                str2 = str;
            }
            MyMusicService.this.getSharedPreferences("session_pref", 0).edit().putString("last_pkg", str).putString("last_label", str2).apply();
            LocalBroadcastManager localBroadcastManager = LocalBroadcastManager.getInstance(MyMusicService.this);
            localBroadcastManager.sendBroadcast(new Intent("com.nuomi.ACTION_SELECTION_CHANGED").putExtra("pkg", str).putExtra("label", str2));
            localBroadcastManager.sendBroadcast(new Intent("com.nuomi.REQUEST_TOKEN"));
            try {
                Iterator<SessionInfo> it = SessionRepo.loadActiveSessions(MyMusicService.this).iterator();
                while (it.hasNext()) {
                    if (str.equals(it.next().packageName)) {
                        break;
                    }
                }
            } catch (Exception unused2) {
            }
            MyMusicService.this.mSession.setMetadata(new MediaMetadataCompat.Builder().putString("android.media.metadata.TITLE", "已选择: " + str2).putString("android.media.metadata.ARTIST", "请在手机上播放音乐").putLong("android.media.metadata.DURATION", 0L).build());
            MyMusicService.this.mSession.setPlaybackState(MyMusicService.this.buildMinimalState(2, 0L, 0.0f));
            MyMusicService.this.updateSessionActive("playFromMediaId");
            MyMusicService.this.notifyChildrenChanged("root");
            // 先试着在后台叫醒并连上（连上后会覆盖上面的占位信息）；不行再打开 App 或发通知
            MyMusicService.this.autoBinder.start(str);
        }

        @Override // android.support.v4.media.session.MediaSessionCompat.Callback
        public void onSeekTo(long j) {
            if (MyMusicService.this.remoteCtrl != null) {
                MyMusicService.this.remoteCtrl.getTransportControls().seekTo(j);
            }
            if (MyMusicService.this.lyricsSupported() && MyMusicService.this.isLyricsMode) {
                MyMusicService.this.suppressRemoteState = true;
                MyMusicService.this.handler.removeCallbacks(MyMusicService.this.clearSuppression);
                MyMusicService.this.handler.postDelayed(MyMusicService.this.clearSuppression, 1200L);
                long elapsedRealtime = SystemClock.elapsedRealtime();
                PlaybackStateCompat playbackStateCompat = MyMusicService.this.lastRemoteState;
                MyMusicService.this.baseState = playbackStateCompat != null ? playbackStateCompat.getState() : 3;
                MyMusicService.this.baseSpeed = playbackStateCompat != null ? playbackStateCompat.getPlaybackSpeed() : 1.0f;
                MyMusicService.this.basePosMs = j;
                MyMusicService.this.baseUpdateElapsed = elapsedRealtime;
                MyMusicService myMusicService = MyMusicService.this;
                myMusicService.applyLyricsOverlay(myMusicService.lastRemoteMeta);
                return;
            }
            PlaybackStateCompat playbackState = MyMusicService.this.remoteCtrl != null ? MyMusicService.this.remoteCtrl.getPlaybackState() : null;
            if (playbackState != null) {
                MyMusicService.this.mSession.setPlaybackState(playbackState);
            }
            MyMusicService.this.updateSessionActive("seekTo");
        }

        @Override // android.support.v4.media.session.MediaSessionCompat.Callback
        public void onCustomAction(String str, Bundle bundle) {
            if (MyMusicService.this.lyricsSupported()) {
                if (MyMusicService.CUSTOM_ACTION_SHOW_LYRICS.equals(str)) {
                    MyMusicService.this.isLyricsMode = !MyMusicService.this.isLyricsMode;
                    if (MyMusicService.this.isLyricsMode) {
                        if (MyMusicService.this.lastRemoteState != null) {
                            MyMusicService myMusicService = MyMusicService.this;
                            myMusicService.basePosMs = myMusicService.lastRemoteState.getPosition();
                            MyMusicService myMusicService2 = MyMusicService.this;
                            myMusicService2.baseSpeed = myMusicService2.lastRemoteState.getPlaybackSpeed();
                            MyMusicService myMusicService3 = MyMusicService.this;
                            myMusicService3.baseState = myMusicService3.lastRemoteState.getState();
                            MyMusicService.this.baseUpdateElapsed = SystemClock.elapsedRealtime();
                        }
                        MyMusicService.this.handler.post(MyMusicService.this.lyricsUpdater);
                        MyMusicService myMusicService4 = MyMusicService.this;
                        myMusicService4.applyLyricsOverlay(myMusicService4.lastRemoteMeta);
                    } else {
                        MyMusicService.this.handler.removeCallbacks(MyMusicService.this.lyricsUpdater);
                        MyMusicService.this.suppressRemoteState = false;
                    }
                    if (MyMusicService.this.remoteCtrl != null) {
                        MediaMetadataCompat metadata = MyMusicService.this.remoteCtrl.getMetadata();
                        if (metadata == null) {
                            metadata = MyMusicService.this.lastRemoteMeta;
                        }
                        MyMusicService myMusicService5 = MyMusicService.this;
                        myMusicService5.mirror(metadata, myMusicService5.remoteCtrl.getPlaybackState());
                    }
                    MyMusicService.this.updateSessionActive("toggleLyrics=" + MyMusicService.this.isLyricsMode);
                    return;
                }
                if (MyMusicService.CUSTOM_ACTION_REPEAT_MODE.equals(str)) {
                    if (!MyMusicService.this.isNcmMode) {
                        Intent intent = new Intent("com.tencent.qqmusic.ACTION_SERVICE_PLAY_MODE_WIDGET.QQMusicPhone");
                        intent.setPackage(MyMusicService.PKG_QQ);
                        MyMusicService.this.sendBroadcast(intent);
                    } else if (MyMusicService.this.isNcmSource && MyMusicService.this.remoteCtrl != null) {
                        MyMusicService.this.remoteCtrl.getTransportControls().sendCustomAction("ucar.media.action.PLAY_MODE", (Bundle) null);
                    }
                    MyMusicService.this.handler.postDelayed(new Runnable() { // from class: com.nuomi.shared.MyMusicService$4$$ExternalSyntheticLambda0
                        @Override // java.lang.Runnable
                        public final void run() {
                            MyMusicService.AnonymousClass4.this.lambda$onCustomAction$0();
                        }
                    }, 500L);
                }
            }
        }

        /* JADX INFO: Access modifiers changed from: private */
        public /* synthetic */ void lambda$onCustomAction$0() {
            if (MyMusicService.this.remoteCtrl != null) {
                MyMusicService myMusicService = MyMusicService.this;
                myMusicService.mirror(myMusicService.remoteCtrl.getMetadata(), MyMusicService.this.remoteCtrl.getPlaybackState());
            }
        }
    }

    @Override // androidx.media.MediaBrowserServiceCompat, android.app.Service
    public void onDestroy() {
        // 只有 Android Auto 会连这个服务，走到这里就是 Android Auto 断开了
        this.videoPauser.pauseAll();
        this.stereoKeeper.stop();
        this.videoPauser.stop();
        this.handler.removeCallbacks(this.lyricsUpdater);
        this.handler.removeCallbacks(this.bumpRunnable);
        unwatchMediaKeySession();
        this.autoBinder.stop();
        MediaControllerCompat mediaControllerCompat = this.remoteCtrl;
        if (mediaControllerCompat != null) {
            mediaControllerCompat.unregisterCallback(this.remoteCb);
        }
        LocalBroadcastManager localBroadcastManager = LocalBroadcastManager.getInstance(this);
        localBroadcastManager.unregisterReceiver(this.tokenRx);
        localBroadcastManager.unregisterReceiver(this.autoLyricsReceiver);
        this.mSession.release();
        super.onDestroy();
    }

    @Override // androidx.media.MediaBrowserServiceCompat
    public MediaBrowserServiceCompat.BrowserRoot onGetRoot(String str, int i, Bundle bundle) {
        // 只有 Android Auto 会连这个服务；它一断开，服务就销毁，onDestroy 里会停掉
        if (PKG_ANDROID_AUTO.equals(str)) {
            this.stereoKeeper.start();
            if (this.keySessionListener == null && this.playbackWatcher == null) watchMediaKeySession();
            this.videoPauser.start();
            if (!this.autoPlayDone) {
                this.autoPlayWanted = true;
                maybeAutoPlay();
            }
        }
        return new MediaBrowserServiceCompat.BrowserRoot("root", null);
    }

    /**
     * 连上 Android Auto 后让选中的播放器（网易云）接着放，不用再在车机上点一下。
     * 播放器的会话可能要等 AutoBinder 叫醒后才拿到，所以连上会话时也会再调一次。
     * 已经在放、或者 B站正在放视频时不动。
     */
    // 播放器开始出声后等一会儿再抢回媒体按键会话，让它的播放先登记上
    private final Runnable bumpRunnable = new Runnable() {
        @Override
        public void run() {
            if (MyMusicService.this.lyricsSupported() && MyMusicService.this.isLyricsMode) {
                MyMusicService.this.lastBumpAt = android.os.SystemClock.elapsedRealtime();
                MyMusicService.this.stereoKeeper.bump();
            }
        }
    };

    void scheduleBump(String why) {
        scheduleBump(why, 1000);
    }

    void scheduleBump(String why, long delayMs) {
        Log.i(TAG, "稍后抢回媒体按键会话: " + why);
        this.handler.removeCallbacks(this.bumpRunnable);
        this.handler.postDelayed(this.bumpRunnable, delayMs);
    }

    /*
     * 蓝牙（AVRCP）的歌名、歌词跟着系统的媒体按键会话走。网易云放歌途中也会新开播放通道
     * （预加载下一首等），每次都会把会话抢走，只在开始播放、切歌时抢回来不够。
     * 首选：系统通知媒体按键会话换人（Android 13+，需要通知使用权）就马上抢回。
     * 兜底：拿不到这个通知时，任何 App 的播放状态一变就抢；自己抢完 2 秒内的变化不理，免得自己触发自己。
     */
    private android.media.session.MediaSessionManager.OnMediaKeyEventSessionChangedListener keySessionListener;
    private android.media.AudioManager.AudioPlaybackCallback playbackWatcher;
    private long lastBumpAt;

    private void watchMediaKeySession() {
        android.media.session.MediaSessionManager msm =
                (android.media.session.MediaSessionManager) getSystemService(MEDIA_SESSION_SERVICE);
        if (android.os.Build.VERSION.SDK_INT >= 33 && msm != null) {
            try {
                this.keySessionListener = (pkg, token) -> {
                    if (pkg != null && !getPackageName().equals(pkg)) {
                        scheduleBump("媒体按键会话被 " + pkg + " 拿走", 300);
                    }
                };
                msm.addOnMediaKeyEventSessionChangedListener(getMainExecutor(), this.keySessionListener);
                Log.i(TAG, "监听媒体按键会话变化");
                return;
            } catch (Exception e) {
                this.keySessionListener = null;
                Log.w(TAG, "不能监听媒体按键会话，改为监听播放变化", e);
            }
        }
        android.media.AudioManager am = (android.media.AudioManager) getSystemService(AUDIO_SERVICE);
        if (am == null) return;
        this.playbackWatcher = new android.media.AudioManager.AudioPlaybackCallback() {
            @Override
            public void onPlaybackConfigChanged(java.util.List<android.media.AudioPlaybackConfiguration> configs) {
                if (android.os.SystemClock.elapsedRealtime() - MyMusicService.this.lastBumpAt < 2000) return;
                scheduleBump("播放状态变化", 500);
            }
        };
        am.registerAudioPlaybackCallback(this.playbackWatcher, this.handler);
    }

    private void unwatchMediaKeySession() {
        try {
            if (this.keySessionListener != null && android.os.Build.VERSION.SDK_INT >= 33) {
                ((android.media.session.MediaSessionManager) getSystemService(MEDIA_SESSION_SERVICE))
                        .removeOnMediaKeyEventSessionChangedListener(this.keySessionListener);
            }
            if (this.playbackWatcher != null) {
                ((android.media.AudioManager) getSystemService(AUDIO_SERVICE)).unregisterAudioPlaybackCallback(this.playbackWatcher);
            }
        } catch (Exception ignored) {
        }
        this.keySessionListener = null;
        this.playbackWatcher = null;
    }

    private void maybeAutoPlay() {
        if (!this.autoPlayWanted || this.remoteCtrl == null) return;
        this.autoPlayWanted = false;
        this.autoPlayDone = true;
        PlaybackStateCompat state = this.remoteCtrl.getPlaybackState();
        if (state != null && state.getState() == PlaybackStateCompat.STATE_PLAYING) {
            Log.i(TAG, "连上 Android Auto：播放器已经在放");
            return;
        }
        if (this.videoPauser.videoPlaying()) {
            Log.i(TAG, "连上 Android Auto：B站正在放，不自动续播");
            return;
        }
        Log.i(TAG, "连上 Android Auto：自动续播");
        this.remoteCtrl.getTransportControls().play();
    }

    private Bitmap drawableToBitmap(Drawable drawable) {
        if (drawable instanceof BitmapDrawable) {
            return ((BitmapDrawable) drawable).getBitmap();
        }
        Bitmap createBitmap = Bitmap.createBitmap(drawable.getIntrinsicWidth(), drawable.getIntrinsicHeight(), Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(createBitmap);
        drawable.setBounds(0, 0, canvas.getWidth(), canvas.getHeight());
        drawable.draw(canvas);
        return createBitmap;
    }

    private Bitmap getAppIcon(String str) {
        try {
            return drawableToBitmap(getPackageManager().getApplicationIcon(str));
        } catch (Exception unused) {
            return null;
        }
    }

    @Override // androidx.media.MediaBrowserServiceCompat
    public void onLoadChildren(String str, MediaBrowserServiceCompat.Result<List<MediaBrowserCompat.MediaItem>> result) {
        String str2;
        String str3;
        ArrayList arrayList = new ArrayList();
        if ("root".equals(str)) {
            arrayList.add(new MediaBrowserCompat.MediaItem(new MediaDescriptionCompat.Builder().setMediaId("__default__").setTitle("我的偏好").build(), 1));
            arrayList.add(new MediaBrowserCompat.MediaItem(new MediaDescriptionCompat.Builder().setMediaId("__active__").setTitle("更多").build(), 1));
        } else if ("__default__".equals(str)) {
            Set<String> stringSet = getSharedPreferences("favorites", 0).getStringSet("favorite_apps", new HashSet());
            HashMap hashMap = new HashMap();
            try {
                for (SessionInfo sessionInfo : SessionRepo.loadActiveSessions(this)) {
                    if (sessionInfo.nowPlaying != null) {
                        hashMap.put(sessionInfo.packageName, sessionInfo.nowPlaying);
                    }
                }
            } catch (Exception e) {
                Log.w(TAG, "Failed to load active sessions", e);
            }
            if (stringSet.isEmpty()) {
                stringSet = new HashSet<>();
                stringSet.add("com.tencent.qqmusic|QQ音乐");
                stringSet.add("com.netease.cloudmusic|网易云音乐");
            }
            Iterator<String> it = stringSet.iterator();
            while (it.hasNext()) {
                String[] split = it.next().split("\\|", 2);
                if (split.length >= 2) {
                    String str4 = split[0];
                    String str5 = split[1];
                    if (hashMap.containsKey(str4)) {
                        str3 = "正在播放: " + ((String) hashMap.get(str4));
                    } else {
                        str3 = "点击选择";
                    }
                    MediaDescriptionCompat.Builder subtitle = new MediaDescriptionCompat.Builder().setMediaId(str4).setTitle(str5).setSubtitle(str3);
                    Bitmap appIcon = getAppIcon(str4);
                    if (appIcon != null) {
                        subtitle.setIconBitmap(appIcon);
                    }
                    arrayList.add(new MediaBrowserCompat.MediaItem(subtitle.build(), 2));
                }
            }
        } else if ("__active__".equals(str)) {
            try {
                for (SessionInfo sessionInfo2 : SessionRepo.loadActiveSessions(this)) {
                    if (sessionInfo2.nowPlaying != null) {
                        str2 = "正在播放: " + sessionInfo2.nowPlaying;
                    } else {
                        str2 = sessionInfo2.packageName;
                    }
                    MediaDescriptionCompat.Builder subtitle2 = new MediaDescriptionCompat.Builder().setMediaId(sessionInfo2.packageName).setTitle(sessionInfo2.appLabel).setSubtitle(str2);
                    Bitmap appIcon2 = getAppIcon(sessionInfo2.packageName);
                    if (appIcon2 != null) {
                        subtitle2.setIconBitmap(appIcon2);
                    }
                    arrayList.add(new MediaBrowserCompat.MediaItem(subtitle2.build(), 2));
                }
            } catch (Exception e2) {
                Log.w(TAG, "Failed to load active sessions", e2);
            }
        }
        result.sendResult(arrayList);
    }
}
