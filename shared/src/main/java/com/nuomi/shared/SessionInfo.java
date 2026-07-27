package com.nuomi.shared;

import android.graphics.drawable.Drawable;

/* loaded from: classes2.dex */
public class SessionInfo {
    public final Drawable appIcon;
    public final String appLabel;
    public final String nowPlaying;
    public final String packageName;

    public SessionInfo(String str, String str2, Drawable drawable, String str3) {
        this.packageName = str;
        this.appLabel = str2;
        this.appIcon = drawable;
        this.nowPlaying = str3;
    }
}
