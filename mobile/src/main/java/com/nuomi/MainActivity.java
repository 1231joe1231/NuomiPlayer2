package com.nuomi;

import android.content.ActivityNotFoundException;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.provider.Settings;
import android.support.v4.media.MediaMetadataCompat;
import android.support.v4.media.session.MediaControllerCompat;
import android.support.v4.media.session.MediaSessionCompat;
import android.support.v4.media.session.PlaybackStateCompat;
import android.util.Log;
import android.view.MenuItem;
import android.view.View;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.view.ContextThemeWrapper;
import androidx.appcompat.widget.PopupMenu;
import androidx.appcompat.widget.SwitchCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.OnApplyWindowInsetsListener;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;
import androidx.localbroadcastmanager.content.LocalBroadcastManager;
import com.google.android.material.appbar.MaterialToolbar;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;

/* loaded from: classes2.dex */
public class MainActivity extends AppCompatActivity {
    private static final String ACTION_CONTROLLER = "com.nuomi.ACTION_CONTROLLER";
    private static final String ACTION_SELECTION_CHANGED = "com.nuomi.ACTION_SELECTION_CHANGED";
    private static final String PREF_FAVORITE_APPS = "favorite_apps";
    private static final String SRC_NCM = "NCM";
    private static final String SRC_QQ = "QQ";
    private Runnable progressRunnable;
    private MediaControllerCompat qqCtrl;
    private Runnable tickerRunnable;
    private TextView titleTv;
    private BroadcastReceiver tokenReceiver;
    private final Handler progressHandler = new Handler();
    private Handler tickerHandler = new Handler();
    private long currentPositionMs = 0;
    private String activeSource = SRC_QQ;
    private boolean suppressLyricsToggle = false;
    private boolean suppressFavoriteToggle = false;
    private BroadcastReceiver selectionChangedRx = new BroadcastReceiver() { // from class: com.nuomi.MainActivity.1
        @Override // android.content.BroadcastReceiver
        public void onReceive(Context context, Intent intent) {
            MainActivity.this.refreshOpenButtonLabel((Button) MainActivity.this.findViewById(R.id.btn_open_app));
            SwitchCompat switchCompat = (SwitchCompat) MainActivity.this.findViewById(R.id.switch_lyrics_mode);
            boolean z = MainActivity.this.getSharedPreferences("settings", 0).getBoolean("autoLyrics", false);
            String string = MainActivity.this.getSharedPreferences("session_pref", 0).getString("last_pkg", null);
            boolean z2 = "com.tencent.qqmusic".equals(string) || "com.netease.cloudmusic".equals(string);
            MainActivity.this.suppressLyricsToggle = true;
            switchCompat.setChecked(z && z2);
            MainActivity.this.suppressLyricsToggle = false;
            MainActivity.this.refreshFavoriteSwitch();
        }
    };
    private final MediaControllerCompat.Callback cb = new MediaControllerCompat.Callback() { // from class: com.nuomi.MainActivity.3
        @Override // android.support.v4.media.session.MediaControllerCompat.Callback
        public void onMetadataChanged(MediaMetadataCompat mediaMetadataCompat) {
            if (mediaMetadataCompat != null) {
                String string = mediaMetadataCompat.getString("android.media.metadata.TITLE");
                Log.i("QqSniffer", "歌曲标题更新为：" + string);
                Fragment findFragmentById = MainActivity.this.getSupportFragmentManager().findFragmentById(R.id.playbackControlsFragment);
                if (findFragmentById instanceof PlaybackControlsFragment) {
                    ((PlaybackControlsFragment) findFragmentById).updateTitle(string);
                }
                Bitmap bitmap = mediaMetadataCompat.getBitmap("android.media.metadata.ALBUM_ART");
                if (bitmap == null) {
                    bitmap = mediaMetadataCompat.getBitmap("android.media.metadata.DISPLAY_ICON");
                }
                if (bitmap == null) {
                    bitmap = mediaMetadataCompat.getBitmap("android.media.metadata.ART");
                }
                if (bitmap != null) {
                    AlbumCoverFragment albumCoverFragment = (AlbumCoverFragment) MainActivity.this.getSupportFragmentManager().findFragmentById(R.id.playerAlbumCoverFragment);
                    if (albumCoverFragment != null) {
                        albumCoverFragment.updateCover(bitmap);
                    } else {
                        Log.w("QqSniffer", "封面Fragment未初始化");
                    }
                } else {
                    Log.w("QqSniffer", "未获取到封面图");
                }
                String string2 = mediaMetadataCompat.getString("android.media.metadata.ARTIST");
                PlaybackControlsFragment playbackControlsFragment = (PlaybackControlsFragment) MainActivity.this.getSupportFragmentManager().findFragmentById(R.id.playbackControlsFragment);
                if (playbackControlsFragment != null) {
                    playbackControlsFragment.updateTitle(string);
                    playbackControlsFragment.updateArtist(string2);
                }
                long j = mediaMetadataCompat.getLong("android.media.metadata.DURATION");
                PlaybackControlsFragment playbackControlsFragment2 = (PlaybackControlsFragment) MainActivity.this.getSupportFragmentManager().findFragmentById(R.id.playbackControlsFragment);
                if (playbackControlsFragment2 != null) {
                    playbackControlsFragment2.updateTotalTime(j);
                }
            }
            PlaybackStateCompat playbackState = MainActivity.this.qqCtrl.getPlaybackState();
            if (playbackState != null) {
                onPlaybackStateChanged(playbackState);
            }
        }

        @Override // android.support.v4.media.session.MediaControllerCompat.Callback
        public void onPlaybackStateChanged(PlaybackStateCompat playbackStateCompat) {
            long position = playbackStateCompat.getPosition();
            Log.i("QqSniffer", "State → " + playbackStateCompat.getState() + " | position = " + position);
            PlaybackControlsFragment playbackControlsFragment = (PlaybackControlsFragment) MainActivity.this.getSupportFragmentManager().findFragmentById(R.id.playbackControlsFragment);
            if (playbackControlsFragment != null) {
                playbackControlsFragment.updateProgressTime(position);
                playbackControlsFragment.updatePlayPauseButton(playbackStateCompat.getState());
            }
            if (playbackStateCompat.getState() == 3) {
                MainActivity.this.startProgressTicker(position);
            } else {
                MainActivity.this.stopProgressTicker();
            }
        }
    };

    private Intent buildLaunchIntent(String str) {
        PackageManager packageManager = getPackageManager();
        Intent intent = new Intent("android.intent.action.MAIN");
        intent.addCategory("android.intent.category.LAUNCHER");
        intent.setPackage(str);
        List<ResolveInfo> queryIntentActivities = packageManager.queryIntentActivities(intent, 0);
        if (queryIntentActivities != null && !queryIntentActivities.isEmpty()) {
            ResolveInfo resolveInfo = queryIntentActivities.get(0);
            Intent intent2 = new Intent("android.intent.action.MAIN");
            intent2.addCategory("android.intent.category.LAUNCHER");
            intent2.setClassName(resolveInfo.activityInfo.packageName, resolveInfo.activityInfo.name);
            intent2.addFlags(268435456);
            return intent2;
        }
        Intent launchIntentForPackage = packageManager.getLaunchIntentForPackage(str);
        if (launchIntentForPackage == null) {
            return null;
        }
        launchIntentForPackage.addFlags(268435456);
        return launchIntentForPackage;
    }

    private void openMarketOrToast(String str, String str2) {
        try {
            Intent intent = new Intent("android.intent.action.VIEW", Uri.parse("market://details?id=" + str));
            intent.addFlags(268435456);
            startActivity(intent);
        } catch (ActivityNotFoundException unused) {
            Toast.makeText(this, "未检测到 " + str2 + "，请先安装。", 0).show();
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void refreshOpenButtonLabel(Button button) {
        SharedPreferences sharedPreferences = getSharedPreferences("session_pref", 0);
        String string = sharedPreferences.getString("last_label", null);
        String string2 = sharedPreferences.getString("last_pkg", null);
        if (string != null && string2 != null) {
            button.setText("打开 " + string);
        } else {
            button.setText("打开 App");
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void refreshFavoriteSwitch() {
        boolean z;
        SwitchCompat switchCompat = (SwitchCompat) findViewById(R.id.switch_favorite);
        String string = getSharedPreferences("session_pref", 0).getString("last_pkg", null);
        if (string == null) {
            switchCompat.setEnabled(false);
            this.suppressFavoriteToggle = true;
            switchCompat.setChecked(false);
            this.suppressFavoriteToggle = false;
            return;
        }
        switchCompat.setEnabled(true);
        Iterator<String> it = getSharedPreferences("favorites", 0).getStringSet(PREF_FAVORITE_APPS, new HashSet()).iterator();
        while (true) {
            if (!it.hasNext()) {
                z = false;
                break;
            } else if (it.next().startsWith(string + "|")) {
                z = true;
                break;
            }
        }
        this.suppressFavoriteToggle = true;
        switchCompat.setChecked(z);
        this.suppressFavoriteToggle = false;
    }

    private void showUsageGuide() {
        new AlertDialog.Builder(this).setTitle("🎵 糯米播放器 — 使用指南").setMessage("糯米播放器可以把手机里正在播放的音乐同步到 Android Auto 车机显示。\n\n⚠️ 注意：歌词显示目前只支持 QQ 音乐和网易云音乐，其他音乐 App 只能同步歌曲信息和播放控制。\n\n📱 快速上手\n\n1. 首次使用请先授权「通知使用权」\n\n2. 打开 QQ 音乐、网易云音乐或其他音乐 App，并播放歌曲\n\n3. 回到糯米播放器，点击「选择播放器」→「刷新」→ 选择正在播放的 App\n\n4. 手机界面显示歌名、歌手或封面，表示连接成功\n\n🎶 常用功能\n\n📝「默认显示歌词」\n连接成功后，车机自动显示歌词\n仅支持 QQ 音乐和网易云音乐\n\n⭐「加入偏好」\n把当前播放器加入车机端「我的偏好」列表，方便下次快速选择。\n如果没有手动添加，默认会显示 QQ 音乐和网易云音乐。\n\n🚀「打开 XX」\n打开当前选择的音乐 App\n\n🔄「选择播放器」\n重新选择要同步到车机的音乐 App\n\n🚗 Android Auto 车机端\n\n首次使用前，请在 Android Auto 中开启开发者模式，并允许未知来源应用。\n\n车机浏览页有两个标签：\n\n⭐「我的偏好」：常用播放器\n📂「更多」：当前检测到的音乐 App\n\n点击 App 即可切换播放器；如果 App 没有运行，会尝试在手机上打开。\n\n播放界面点击「歌词」按钮，可以开启或关闭歌词显示。").setPositiveButton("我知道了", new DialogInterface.OnClickListener() { // from class: com.nuomi.MainActivity$$ExternalSyntheticLambda2
            @Override // android.content.DialogInterface.OnClickListener
            public final void onClick(DialogInterface dialogInterface, int i) {
                MainActivity.this.lambda$showUsageGuide$0(dialogInterface, i);
            }
        }).setCancelable(false).show();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$showUsageGuide$0(DialogInterface dialogInterface, int i) {
        getSharedPreferences("settings", 0).edit().putBoolean("guideShown", true).apply();
        dialogInterface.dismiss();
    }

    private void setupMainMenu() {
        final MaterialToolbar materialToolbar = (MaterialToolbar) findViewById(R.id.playerToolbar);
        materialToolbar.setNavigationOnClickListener(new View.OnClickListener() { // from class: com.nuomi.MainActivity$$ExternalSyntheticLambda8
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                MainActivity.this.lambda$setupMainMenu$2(materialToolbar, view);
            }
        });
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$setupMainMenu$2(MaterialToolbar materialToolbar, View view) {
        PopupMenu popupMenu = new PopupMenu(this, materialToolbar);
        popupMenu.getMenuInflater().inflate(R.menu.main_toolbar_menu, popupMenu.getMenu());
        popupMenu.setOnMenuItemClickListener(new PopupMenu.OnMenuItemClickListener() { // from class: com.nuomi.MainActivity$$ExternalSyntheticLambda9
            @Override // androidx.appcompat.widget.PopupMenu.OnMenuItemClickListener
            public final boolean onMenuItemClick(MenuItem menuItem) {
                boolean lambda$setupMainMenu$1;
                lambda$setupMainMenu$1 = MainActivity.this.lambda$setupMainMenu$1(menuItem);
                return lambda$setupMainMenu$1;
            }
        });
        popupMenu.show();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ boolean lambda$setupMainMenu$1(MenuItem menuItem) {
        if (menuItem.getItemId() != R.id.menu_view_guide) {
            return false;
        }
        showUsageGuide();
        return true;
    }

    /* JADX INFO: Access modifiers changed from: protected */
    @Override // androidx.fragment.app.FragmentActivity, androidx.activity.ComponentActivity, androidx.core.app.ComponentActivity, android.app.Activity
    public void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        if (!isNlEnabled()) {
            promptForNlPermission();
        }
        LocalBroadcastManager.getInstance(this).registerReceiver(this.selectionChangedRx, new IntentFilter(ACTION_SELECTION_CHANGED));
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);
        setupMainMenu();
        boolean z = false;
        if (!getSharedPreferences("settings", 0).getBoolean("guideShown", false)) {
            showUsageGuide();
        }
        ((Button) findViewById(R.id.btn_pick_session)).setOnClickListener(new View.OnClickListener() { // from class: com.nuomi.MainActivity$$ExternalSyntheticLambda3
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                MainActivity.this.lambda$onCreate$3(view);
            }
        });
        Button button = (Button) findViewById(R.id.btn_open_app);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), new OnApplyWindowInsetsListener() { // from class: com.nuomi.MainActivity$$ExternalSyntheticLambda4
            @Override // androidx.core.view.OnApplyWindowInsetsListener
            public final WindowInsetsCompat onApplyWindowInsets(View view, WindowInsetsCompat windowInsetsCompat) {
                return MainActivity.lambda$onCreate$4(view, windowInsetsCompat);
            }
        });
        final SharedPreferences sharedPreferences = getSharedPreferences("settings", 0);
        boolean z2 = sharedPreferences.getBoolean("autoLyrics", false);
        String str = SRC_QQ;
        if (SRC_NCM.equals(sharedPreferences.getString("activeSource", SRC_QQ))) {
            str = SRC_NCM;
        }
        this.activeSource = str;
        final SwitchCompat switchCompat = (SwitchCompat) findViewById(R.id.switch_lyrics_mode);
        String string = getSharedPreferences("session_pref", 0).getString("last_pkg", null);
        boolean z3 = "com.tencent.qqmusic".equals(string) || "com.netease.cloudmusic".equals(string);
        if (z2 && z3) {
            z = true;
        }
        switchCompat.setChecked(z);
        switchCompat.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() { // from class: com.nuomi.MainActivity$$ExternalSyntheticLambda5
            @Override // android.widget.CompoundButton.OnCheckedChangeListener
            public final void onCheckedChanged(CompoundButton compoundButton, boolean z4) {
                MainActivity.this.lambda$onCreate$5(switchCompat, sharedPreferences, compoundButton, z4);
            }
        });
        final SwitchCompat switchCompat2 = (SwitchCompat) findViewById(R.id.switch_favorite);
        refreshFavoriteSwitch();
        switchCompat2.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() { // from class: com.nuomi.MainActivity$$ExternalSyntheticLambda6
            @Override // android.widget.CompoundButton.OnCheckedChangeListener
            public final void onCheckedChanged(CompoundButton compoundButton, boolean z4) {
                MainActivity.this.lambda$onCreate$6(switchCompat2, compoundButton, z4);
            }
        });
        this.tokenReceiver = new BroadcastReceiver() { // from class: com.nuomi.MainActivity.2
            @Override // android.content.BroadcastReceiver
            public void onReceive(Context context, Intent intent) {
                String stringExtra;
                String string2;
                MediaSessionCompat.Token token;
                if (!MainActivity.ACTION_CONTROLLER.equals(intent.getAction()) || (stringExtra = intent.getStringExtra("pkg")) == null || (string2 = MainActivity.this.getSharedPreferences("session_pref", 0).getString("last_pkg", null)) == null || !string2.equals(stringExtra) || (token = (MediaSessionCompat.Token) intent.getParcelableExtra("binder")) == null) {
                    return;
                }
                if (MainActivity.this.qqCtrl != null) {
                    MainActivity.this.qqCtrl.unregisterCallback(MainActivity.this.cb);
                }
                try {
                    MainActivity.this.qqCtrl = new MediaControllerCompat(MainActivity.this, token);
                    MainActivity.this.qqCtrl.registerCallback(MainActivity.this.cb, null);
                    MainActivity mainActivity = MainActivity.this;
                    MediaControllerCompat.setMediaController(mainActivity, mainActivity.qqCtrl);
                    MediaMetadataCompat metadata = MainActivity.this.qqCtrl.getMetadata();
                    if (metadata != null) {
                        MainActivity.this.cb.onMetadataChanged(metadata);
                    }
                } catch (Exception e) {
                    Log.e("QqSniffer", "设置控制器失败", e);
                }
            }
        };
        LocalBroadcastManager.getInstance(this).registerReceiver(this.tokenReceiver, new IntentFilter(ACTION_CONTROLLER));
        refreshOpenButtonLabel(button);
        button.setOnClickListener(new View.OnClickListener() { // from class: com.nuomi.MainActivity$$ExternalSyntheticLambda7
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                MainActivity.this.lambda$onCreate$7(view);
            }
        });
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onCreate$3(View view) {
        if (!NotifAccessHelper.isEnabled(this)) {
            Toast.makeText(this, "请先开启“通知使用权”，再返回此页", 1).show();
            NotifAccessHelper.openSettings(this);
        } else {
            new SessionPickerSheet().show(getSupportFragmentManager(), "session_picker");
        }
    }

    /* JADX INFO: Access modifiers changed from: package-private */
    public static /* synthetic */ WindowInsetsCompat lambda$onCreate$4(View view, WindowInsetsCompat windowInsetsCompat) {
        Insets insets = windowInsetsCompat.getInsets(WindowInsetsCompat.Type.systemBars());
        view.setPadding(insets.left, insets.top, insets.right, insets.bottom);
        return windowInsetsCompat;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onCreate$5(SwitchCompat switchCompat, SharedPreferences sharedPreferences, CompoundButton compoundButton, boolean z) {
        if (this.suppressLyricsToggle) {
            return;
        }
        String string = getSharedPreferences("session_pref", 0).getString("last_pkg", null);
        if (!"com.tencent.qqmusic".equals(string) && !"com.netease.cloudmusic".equals(string) && z) {
            this.suppressLyricsToggle = true;
            switchCompat.setChecked(false);
            this.suppressLyricsToggle = false;
            Toast.makeText(this, "当前 App 不支持歌词模式（仅 QQ 音乐/网易云音乐）", 0).show();
            sharedPreferences.edit().putBoolean("autoLyrics", false).apply();
            return;
        }
        sharedPreferences.edit().putBoolean("autoLyrics", z).apply();
        if (z) {
            LocalBroadcastManager.getInstance(this).sendBroadcast(new Intent("com.nuomi.ACTION_TOGGLE_LYRICS_MODE"));
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onCreate$6(SwitchCompat switchCompat, CompoundButton compoundButton, boolean z) {
        if (this.suppressFavoriteToggle) {
            return;
        }
        SharedPreferences sharedPreferences = getSharedPreferences("session_pref", 0);
        String str = null;
        String string = sharedPreferences.getString("last_pkg", null);
        String string2 = sharedPreferences.getString("last_label", null);
        if (string == null) {
            Toast.makeText(this, "请先选择一个播放器", 0).show();
            this.suppressFavoriteToggle = true;
            switchCompat.setChecked(false);
            this.suppressFavoriteToggle = false;
            return;
        }
        SharedPreferences sharedPreferences2 = getSharedPreferences("favorites", 0);
        HashSet hashSet = new HashSet(sharedPreferences2.getStringSet(PREF_FAVORITE_APPS, new HashSet()));
        if (z) {
            StringBuilder append = new StringBuilder().append(string).append("|");
            if (string2 != null) {
                string = string2;
            }
            hashSet.add(append.append(string).toString());
            Toast.makeText(this, "已加入偏好", 0).show();
        } else {
            Iterator<String> it = hashSet.iterator();
            while (true) {
                if (!it.hasNext()) {
                    break;
                }
                String next = it.next();
                if (next.startsWith(string + "|")) {
                    str = next;
                    break;
                }
            }
            if (str != null) {
                hashSet.remove(str);
            }
            Toast.makeText(this, "已从偏好移除", 0).show();
        }
        sharedPreferences2.edit().putStringSet(PREF_FAVORITE_APPS, hashSet).apply();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onCreate$7(View view) {
        SharedPreferences sharedPreferences = getSharedPreferences("session_pref", 0);
        String string = sharedPreferences.getString("last_pkg", null);
        String string2 = sharedPreferences.getString("last_label", "所选应用");
        if (string == null) {
            Toast.makeText(this, "请先选择一个 App", 0).show();
            return;
        }
        Intent launchIntentForPackage = getPackageManager().getLaunchIntentForPackage(string);
        if (launchIntentForPackage != null) {
            launchIntentForPackage.addFlags(268435456);
            startActivity(launchIntentForPackage);
        } else {
            Toast.makeText(this, "未找到 " + string2, 0).show();
        }
    }

    /* JADX INFO: Access modifiers changed from: protected */
    @Override // androidx.appcompat.app.AppCompatActivity, androidx.fragment.app.FragmentActivity, android.app.Activity
    public void onDestroy() {
        MediaControllerCompat mediaControllerCompat = this.qqCtrl;
        if (mediaControllerCompat != null) {
            mediaControllerCompat.unregisterCallback(this.cb);
        }
        LocalBroadcastManager.getInstance(this).unregisterReceiver(this.tokenReceiver);
        this.progressHandler.removeCallbacksAndMessages(null);
        LocalBroadcastManager.getInstance(this).unregisterReceiver(this.selectionChangedRx);
        super.onDestroy();
    }

    private boolean isNlEnabled() {
        String string = Settings.Secure.getString(getContentResolver(), "enabled_notification_listeners");
        if (string == null) {
            return false;
        }
        return string.contains(new ComponentName(getPackageName(), MusicSessionSniffer.class.getName()).flattenToString());
    }

    private void promptForNlPermission() {
        new AlertDialog.Builder(this).setTitle("启用通知读取权限").setMessage("请在接下来的页面中勾选本应用，否则将无法获取正在播放的歌曲信息。").setPositiveButton("去授权", new DialogInterface.OnClickListener() { // from class: com.nuomi.MainActivity$$ExternalSyntheticLambda0
            @Override // android.content.DialogInterface.OnClickListener
            public final void onClick(DialogInterface dialogInterface, int i) {
                MainActivity.this.lambda$promptForNlPermission$8(dialogInterface, i);
            }
        }).setNegativeButton("取消", (DialogInterface.OnClickListener) null).show();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$promptForNlPermission$8(DialogInterface dialogInterface, int i) {
        startActivity(new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"));
    }

    private void promptForPostNotificationsPermission() {
        new AlertDialog.Builder(this).setTitle("允许通知权限").setMessage("为了保证糯米播放器在后台正常运行，本应用需要在状态栏权限🎵。\n\n在 Android 13 及以上系统，如果不允许通知权限，应用可能会被系统限制后台运行。").setPositiveButton("去允许", new DialogInterface.OnClickListener() { // from class: com.nuomi.MainActivity$$ExternalSyntheticLambda1
            @Override // android.content.DialogInterface.OnClickListener
            public final void onClick(DialogInterface dialogInterface, int i) {
                MainActivity.this.lambda$promptForPostNotificationsPermission$9(dialogInterface, i);
            }
        }).setNegativeButton("取消", (DialogInterface.OnClickListener) null).show();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$promptForPostNotificationsPermission$9(DialogInterface dialogInterface, int i) {
        requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1001);
    }

    /* JADX INFO: Access modifiers changed from: protected */
    @Override // androidx.fragment.app.FragmentActivity, android.app.Activity
    public void onResume() {
        super.onResume();
        if (NotifAccessHelper.isEnabled(this)) {
            NotifAccessHelper.requestRebind(this);
            LocalBroadcastManager.getInstance(this).sendBroadcast(new Intent("com.nuomi.REQUEST_TOKEN"));
        }
        refreshOpenButtonLabel((Button) findViewById(R.id.btn_open_app));
        refreshFavoriteSwitch();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void startProgressTicker(long j) {
        this.currentPositionMs = j;
        stopProgressTicker();
        Runnable runnable = new Runnable() { // from class: com.nuomi.MainActivity.4
            @Override // java.lang.Runnable
            public void run() {
                MainActivity.this.currentPositionMs += 1000;
                PlaybackControlsFragment playbackControlsFragment = (PlaybackControlsFragment) MainActivity.this.getSupportFragmentManager().findFragmentById(R.id.playbackControlsFragment);
                if (playbackControlsFragment != null) {
                    playbackControlsFragment.updateProgressTime(MainActivity.this.currentPositionMs);
                }
                MainActivity.this.tickerHandler.postDelayed(this, 1000L);
            }
        };
        this.tickerRunnable = runnable;
        this.tickerHandler.postDelayed(runnable, 1000L);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void stopProgressTicker() {
        this.tickerHandler.removeCallbacksAndMessages(null);
    }
}
