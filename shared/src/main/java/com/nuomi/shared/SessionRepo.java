package com.nuomi.shared;

import android.content.ComponentName;
import android.content.Context;
import android.graphics.drawable.Drawable;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.text.TextUtils;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

public class SessionRepo {
    public static List<SessionInfo> loadActiveSessions(Context context) {
        MediaSessionManager mediaSessionManager = (MediaSessionManager) context.getSystemService("media_session");
        if (mediaSessionManager == null) {
            return new ArrayList<>();
        }
        try {
            List<MediaController> activeSessions = mediaSessionManager.getActiveSessions(new ComponentName(context.getPackageName(), context.getPackageName() + ".MusicSessionSniffer"));
            if (activeSessions == null) {
                return new ArrayList<>();
            }
            String myPkg = context.getPackageName();
            LinkedHashMap<String, MediaController> map = new LinkedHashMap<>();
            for (MediaController controller : activeSessions) {
                String pkg = controller.getPackageName();
                if (pkg != null && !pkg.equals(myPkg) && !map.containsKey(pkg)) {
                    map.put(pkg, controller);
                }
            }
            ArrayList<SessionInfo> result = new ArrayList<>();
            for (MediaController controller : map.values()) {
                String pkg = controller.getPackageName();
                String appLabel = pkg;
                Drawable appIcon = null;
                try {
                    appLabel = context.getPackageManager().getApplicationLabel(context.getPackageManager().getApplicationInfo(pkg, 0)).toString();
                    appIcon = context.getPackageManager().getApplicationIcon(pkg);
                } catch (Exception ignored) {
                }
                String nowPlaying = null;
                MediaMetadata metadata = controller.getMetadata();
                if (metadata != null) {
                    CharSequence title = metadata.getText(MediaMetadata.METADATA_KEY_TITLE);
                    if (!TextUtils.isEmpty(title)) {
                        nowPlaying = title.toString();
                    }
                }
                result.add(new SessionInfo(pkg, appLabel, appIcon, nowPlaying));
            }
            return result;
        } catch (SecurityException e) {
            return new ArrayList<>();
        }
    }
}
