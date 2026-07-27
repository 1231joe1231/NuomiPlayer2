package com.nuomi;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.provider.Settings;
import android.service.notification.NotificationListenerService;
import android.text.TextUtils;
import android.util.Log;

public class NotifAccessHelper {
    public static boolean isEnabled(Context context) {
        String string = Settings.Secure.getString(context.getContentResolver(), "enabled_notification_listeners");
        if (TextUtils.isEmpty(string)) {
            return false;
        }
        return string.contains(new ComponentName(context, MusicSessionSniffer.class).flattenToString());
    }

    public static void openSettings(Context context) {
        Intent intent = new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS");
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        context.startActivity(intent);
    }

    public static void requestRebind(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            try {
                Log.i("NotifAccess", "请求重新绑定 NotificationListenerService");
                NotificationListenerService.requestRebind(new ComponentName(context, MusicSessionSniffer.class));
            } catch (Exception e) {
                Log.e("NotifAccess", "Failed to requestRebind", e);
            }
        }
    }
}
