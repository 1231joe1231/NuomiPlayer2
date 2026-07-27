package com.nuomi;

import android.content.ComponentName;
import android.content.Context;
import android.graphics.Bitmap;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.os.Bundle;
import android.support.v4.media.MediaDescriptionCompat;
import android.support.v4.media.MediaMetadataCompat;
import android.support.v4.media.RatingCompat;
import android.support.v4.media.session.MediaControllerCompat;
import android.support.v4.media.session.MediaSessionCompat;
import android.support.v4.media.session.PlaybackStateCompat;
import android.util.Log;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;

/* loaded from: classes2.dex */
public final class SessionDump {
    private static final Set<String> STANDARD_KEYS;
    private static final String TAG = "NuomiMetaDump";

    private SessionDump() {
    }

    public static void dumpFromPicker(Context context, String str, String str2) {
        MediaControllerCompat mediaControllerCompat;
        try {
            List<MediaController> activeSessions = ((MediaSessionManager) context.getSystemService("media_session")).getActiveSessions(new ComponentName(context, (Class<?>) MusicSessionSniffer.class));
            Iterator<MediaController> it = activeSessions.iterator();
            while (true) {
                if (!it.hasNext()) {
                    mediaControllerCompat = null;
                    break;
                }
                MediaController next = it.next();
                if (str.equals(next.getPackageName())) {
                    mediaControllerCompat = new MediaControllerCompat(context, MediaSessionCompat.Token.fromToken(next.getSessionToken()));
                    break;
                }
            }
            if (mediaControllerCompat != null) {
                dumpMetadataFields(mediaControllerCompat, str2 + ":" + str);
                dumpPlaybackCapabilities(mediaControllerCompat, str2 + ":" + str);
                dumpQueuePeek(mediaControllerCompat, 5);
                return;
            }
            Log.i(TAG, "dump[" + str2 + "] no controller for pkg=" + str + ", active=" + (activeSessions == null ? 0 : activeSessions.size()));
        } catch (SecurityException e) {
            Log.w(TAG, "Notification access not granted for MusicSessionSniffer. " + e);
        } catch (Throwable th) {
            Log.e(TAG, "dumpFromPicker error", th);
        }
    }

    private static CharSequence ellipsis(CharSequence charSequence, int i) {
        if (charSequence == null) {
            return "null";
        }
        String obj = charSequence.toString();
        return obj.length() > i ? obj.substring(0, i) + "…" : obj;
    }

    private static String bool(boolean z) {
        return z ? "Y" : "N";
    }

    private static void dumpMetadataFields(MediaControllerCompat mediaControllerCompat, String str) {
        String str2;
        String str3;
        Log.i(TAG, "----- dumpMetadataFields [" + str + "] -----");
        if (mediaControllerCompat == null) {
            Log.i(TAG, "controller=null");
            return;
        }
        MediaMetadataCompat metadata = mediaControllerCompat.getMetadata();
        Log.i(TAG, "package=" + mediaControllerCompat.getPackageName() + " | hasMetadata=" + bool(metadata != null));
        if (metadata == null) {
            return;
        }
        Log.i(TAG, "TITLE       : " + ((Object) ellipsis(metadata.getText("android.media.metadata.TITLE"), 60)));
        Log.i(TAG, "ARTIST      : " + ((Object) ellipsis(metadata.getText("android.media.metadata.ARTIST"), 60)));
        Log.i(TAG, "ALBUM       : " + ((Object) ellipsis(metadata.getText("android.media.metadata.ALBUM"), 60)));
        Log.i(TAG, "MEDIA_ID    : " + metadata.getString("android.media.metadata.MEDIA_ID"));
        Log.i(TAG, "ALBUM_ARTIST: " + ((Object) ellipsis(metadata.getText("android.media.metadata.ALBUM_ARTIST"), 60)));
        Log.i(TAG, "COMPOSER    : " + ((Object) ellipsis(metadata.getText("android.media.metadata.COMPOSER"), 60)));
        Log.i(TAG, "GENRE       : " + ((Object) ellipsis(metadata.getText("android.media.metadata.GENRE"), 60)));
        Log.i(TAG, "DISPLAY_TIT : " + ((Object) ellipsis(metadata.getText("android.media.metadata.DISPLAY_TITLE"), 60)));
        Log.i(TAG, "DISPLAY_SUB : " + ((Object) ellipsis(metadata.getText("android.media.metadata.DISPLAY_SUBTITLE"), 60)));
        Log.i(TAG, "DISPLAY_DESC: " + ((Object) ellipsis(metadata.getText("android.media.metadata.DISPLAY_DESCRIPTION"), 60)));
        long j = metadata.getLong("android.media.metadata.DURATION");
        long j2 = metadata.getLong("android.media.metadata.TRACK_NUMBER");
        long j3 = metadata.getLong("android.media.metadata.NUM_TRACKS");
        long j4 = metadata.getLong("android.media.metadata.DISC_NUMBER");
        Log.i(TAG, "DURATION_MS : " + j);
        Log.i(TAG, "TRACK_NO    : " + j2 + " / NUM_TRACKS=" + j3 + " | DISC_NO=" + j4);
        Bitmap bitmap = metadata.getBitmap("android.media.metadata.ART");
        Bitmap bitmap2 = metadata.getBitmap("android.media.metadata.ALBUM_ART");
        Bitmap bitmap3 = metadata.getBitmap("android.media.metadata.DISPLAY_ICON");
        String string = metadata.getString("android.media.metadata.ART_URI");
        String string2 = metadata.getString("android.media.metadata.ALBUM_ART_URI");
        String string3 = metadata.getString("android.media.metadata.DISPLAY_ICON_URI");
        StringBuilder sb = new StringBuilder("ART_BITMAP  : ");
        if (bitmap != null) {
            str2 = "android.media.metadata.DISPLAY_ICON";
            str3 = bitmap.getWidth() + "x" + bitmap.getHeight();
        } else {
            str2 = "android.media.metadata.DISPLAY_ICON";
            str3 = "null";
        }
        Log.i(TAG, sb.append(str3).toString());
        Log.i(TAG, "ALBUM_ARTBM : " + (bitmap2 != null ? bitmap2.getWidth() + "x" + bitmap2.getHeight() : "null"));
        Log.i(TAG, "ICON_BITMAP : " + (bitmap3 != null ? bitmap3.getWidth() + "x" + bitmap3.getHeight() : "null"));
        Log.i(TAG, "ART_URI     : " + string);
        Log.i(TAG, "ALBUM_ARTURI: " + string2);
        Log.i(TAG, "ICON_URI    : " + string3);
        RatingCompat rating = metadata.getRating("android.media.metadata.RATING");
        RatingCompat rating2 = metadata.getRating("android.media.metadata.USER_RATING");
        Log.i(TAG, "RATING      : " + (rating != null ? rating.toString() : "null"));
        Log.i(TAG, "USER_RATING : " + (rating2 != null ? rating2.toString() : "null"));
        String[] strArr = {"android.media.metadata.TITLE", "android.media.metadata.ARTIST", "android.media.metadata.ALBUM", "android.media.metadata.ALBUM_ARTIST", "android.media.metadata.DURATION", "android.media.metadata.MEDIA_ID", "android.media.metadata.ART", "android.media.metadata.ALBUM_ART", "android.media.metadata.ART_URI", "android.media.metadata.ALBUM_ART_URI", "android.media.metadata.DISPLAY_TITLE", "android.media.metadata.DISPLAY_SUBTITLE", "android.media.metadata.DISPLAY_DESCRIPTION", str2, "android.media.metadata.DISPLAY_ICON_URI"};
        StringBuilder sb2 = new StringBuilder();
        for (int i = 0; i < 15; i++) {
            String str4 = strArr[i];
            if (metadata.containsKey(str4)) {
                sb2.append(str4.substring(str4.lastIndexOf(95) + 1)).append(", ");
            }
        }
        if (sb2.length() > 2) {
            sb2.setLength(sb2.length() - 2);
        }
        Log.i(TAG, "PRESENT_KEYS: [" + ((Object) sb2) + "]");
        dumpExtrasKeys(metadata);
    }

    static {
        HashSet hashSet = new HashSet();
        STANDARD_KEYS = hashSet;
        hashSet.add("android.media.metadata.TITLE");
        hashSet.add("android.media.metadata.ARTIST");
        hashSet.add("android.media.metadata.ALBUM");
        hashSet.add("android.media.metadata.ALBUM_ARTIST");
        hashSet.add("android.media.metadata.COMPOSER");
        hashSet.add("android.media.metadata.GENRE");
        hashSet.add("android.media.metadata.DURATION");
        hashSet.add("android.media.metadata.MEDIA_ID");
        hashSet.add("android.media.metadata.TRACK_NUMBER");
        hashSet.add("android.media.metadata.NUM_TRACKS");
        hashSet.add("android.media.metadata.DISC_NUMBER");
        hashSet.add("android.media.metadata.ART");
        hashSet.add("android.media.metadata.ALBUM_ART");
        hashSet.add("android.media.metadata.ART_URI");
        hashSet.add("android.media.metadata.ALBUM_ART_URI");
        hashSet.add("android.media.metadata.DISPLAY_TITLE");
        hashSet.add("android.media.metadata.DISPLAY_SUBTITLE");
        hashSet.add("android.media.metadata.DISPLAY_DESCRIPTION");
        hashSet.add("android.media.metadata.DISPLAY_ICON");
        hashSet.add("android.media.metadata.DISPLAY_ICON_URI");
        hashSet.add("android.media.metadata.RATING");
        hashSet.add("android.media.metadata.USER_RATING");
    }

    private static void dumpExtrasKeys(MediaMetadataCompat mediaMetadataCompat) {
        String obj;
        Bundle bundle = mediaMetadataCompat.getBundle();
        if (bundle == null) {
            Log.i(TAG, "EXTRAS: bundle=null");
            return;
        }
        Set<String> keySet = bundle.keySet();
        StringBuilder sb = new StringBuilder();
        Log.i(TAG, "----- 扩展/私有字段 -----");
        int i = 0;
        for (String str : keySet) {
            if (!STANDARD_KEYS.contains(str)) {
                i++;
                sb.append(str).append(", ");
                Object obj2 = bundle.get(str);
                if (obj2 == null) {
                    obj = "null";
                } else if (obj2 instanceof String) {
                    String str2 = (String) obj2;
                    obj = str2.length() > 200 ? "[String len=" + str2.length() + "] " + ((Object) ellipsis(str2, 120)) : str2;
                } else if ((obj2 instanceof Long) || (obj2 instanceof Integer)) {
                    obj = obj2.toString();
                } else if (obj2 instanceof Bitmap) {
                    Bitmap bitmap = (Bitmap) obj2;
                    obj = "[Bitmap " + bitmap.getWidth() + "x" + bitmap.getHeight() + "]";
                } else {
                    obj = "[" + obj2.getClass().getSimpleName() + "] " + ((Object) ellipsis(obj2.toString(), 100));
                }
                Log.i(TAG, "  EXT " + str + " = " + obj);
            }
        }
        if (i == 0) {
            Log.i(TAG, "  (无扩展字段)");
            return;
        }
        if (sb.length() > 2) {
            sb.setLength(sb.length() - 2);
        }
        Log.i(TAG, "EXTRA_KEYS(" + i + "): [" + ((Object) sb) + "]");
    }

    private static void dumpPlaybackCapabilities(MediaControllerCompat mediaControllerCompat, String str) {
        String str2;
        Log.i(TAG, "----- 播放能力 [" + str + "] -----");
        if (mediaControllerCompat == null) {
            Log.i(TAG, "controller=null");
            return;
        }
        PlaybackStateCompat playbackState = mediaControllerCompat.getPlaybackState();
        if (playbackState == null) {
            Log.i(TAG, "PlaybackState=null");
            return;
        }
        int state = playbackState.getState();
        if (state == 0) {
            str2 = "NONE";
        } else if (state == 1) {
            str2 = "STOPPED";
        } else if (state == 2) {
            str2 = "PAUSED";
        } else if (state == 3) {
            str2 = "PLAYING";
        } else if (state == 6) {
            str2 = "BUFFERING";
        } else {
            str2 = "CODE_" + state;
        }
        Log.i(TAG, "STATE: " + str2 + " | position=" + playbackState.getPosition() + "ms | speed=" + playbackState.getPlaybackSpeed());
        long actions = playbackState.getActions();
        StringBuilder sb = new StringBuilder();
        if ((4 & actions) != 0) {
            sb.append("PLAY, ");
        }
        if ((2 & actions) != 0) {
            sb.append("PAUSE, ");
        }
        if ((512 & actions) != 0) {
            sb.append("PLAY_PAUSE, ");
        }
        if ((1 & actions) != 0) {
            sb.append("STOP, ");
        }
        if ((32 & actions) != 0) {
            sb.append("NEXT, ");
        }
        if ((16 & actions) != 0) {
            sb.append("PREV, ");
        }
        if ((256 & actions) != 0) {
            sb.append("SEEK, ");
        }
        if ((128 & actions) != 0) {
            sb.append("RATING, ");
        }
        if ((2097152 & actions) != 0) {
            sb.append("SHUFFLE, ");
        }
        if ((262144 & actions) != 0) {
            sb.append("REPEAT, ");
        }
        if (sb.length() > 2) {
            sb.setLength(sb.length() - 2);
        }
        Log.i(TAG, "ACTIONS: [" + ((Object) sb) + "] (raw=" + actions + ")");
        List<PlaybackStateCompat.CustomAction> customActions = playbackState.getCustomActions();
        if (customActions == null || customActions.isEmpty()) {
            Log.i(TAG, "CUSTOM_ACTIONS: (无)");
        } else {
            Log.i(TAG, "CUSTOM_ACTIONS(" + customActions.size() + "):");
            for (PlaybackStateCompat.CustomAction customAction : customActions) {
                Bundle extras = customAction.getExtras();
                Log.i(TAG, "  → action=" + customAction.getAction() + " | name=" + ((Object) customAction.getName()) + " | icon=" + customAction.getIcon() + ((extras == null || extras.isEmpty()) ? "" : " extras=" + extras.keySet()));
            }
        }
        Bundle extras2 = playbackState.getExtras();
        if (extras2 == null || extras2.isEmpty()) {
            return;
        }
        Log.i(TAG, "STATE_EXTRAS:");
        for (String str3 : extras2.keySet()) {
            Object obj = extras2.get(str3);
            Log.i(TAG, "  " + str3 + " = " + (obj != null ? ellipsis(obj.toString(), 100) : "null"));
        }
    }

    private static void dumpQueuePeek(MediaControllerCompat mediaControllerCompat, int i) {
        if (mediaControllerCompat == null) {
            return;
        }
        List<MediaSessionCompat.QueueItem> queue = mediaControllerCompat.getQueue();
        if (queue == null || queue.isEmpty()) {
            Log.i(TAG, "QUEUE: empty");
            return;
        }
        Log.i(TAG, "QUEUE: size=" + queue.size());
        for (int i2 = 0; i2 < Math.min(i, queue.size()); i2++) {
            MediaDescriptionCompat description = queue.get(i2).getDescription();
            Object obj = "null";
            StringBuilder append = new StringBuilder("  #").append(i2).append(" title=").append((Object) (description.getTitle() == null ? "null" : ellipsis(description.getTitle(), 50))).append(" | sub=");
            if (description.getSubtitle() != null) {
                obj = ellipsis(description.getSubtitle(), 50);
            }
            Log.i(TAG, append.append(obj).append(" | mediaId=").append(description.getMediaId()).append(" | iconUri=").append(description.getIconUri()).append(" | mediaUri=").append(description.getMediaUri()).toString());
        }
    }
}
