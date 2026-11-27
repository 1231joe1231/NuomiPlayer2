package com.nuomi.shared;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import java.util.Random;

/**
 * 连着 Android Auto 时，让车机的 48 kHz 立体声媒体通道一直开着。
 *
 * Android Auto 给每个开始放声音的 App 选通道：媒体通道（48 kHz 立体声）已经开着，就跟着走媒体通道；
 * 没开着时，申请临时音频焦点的 App（比如 B站放视频）会被送进 16 kHz 单声道的语音通道，声音发干。
 *
 * 所以这里循环放一段 ±1 级的底噪（约 -90 dB）：人耳听不到，但不是全零，
 * 全零的数字静音 Android Auto 不传，媒体通道照样不开。
 * 光放声音还不够，Android Auto 只为持有音频焦点的播放打开媒体通道，所以还要拿着 AUDIOFOCUS_GAIN：
 * - 只在没人放的时候去要（{@link #reacquire()}），不会把正在放的 App 挤停；
 * - B站这类临时抢焦点的，糯米照放不误，B站一停焦点自动回来；
 * - 被音乐 App 永久拿走也不要紧，等大家都停了再要回来。
 */
final class StereoKeeper {
    private static final String TAG = "StereoKeeper";
    private static final int RATE = 48000;
    /** 一秒一循环，数据只有 192 KB，交给 AudioTrack 自己循环，不用起线程。 */
    private static final int LOOP_FRAMES = RATE;

    private final Context ctx;
    private AudioManager audioManager;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final AudioAttributes attributes = new AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build();
    private AudioTrack track;
    private AudioFocusRequest focusRequest;
    /** 焦点在糯米手上（被临时抢走也算，系统会还回来）。 */
    private boolean holdsFocus;

    /** Service 的字段初始化时还没有 Context，系统服务等 start() 时再取。 */
    StereoKeeper(Context ctx) {
        this.ctx = ctx;
    }

    /** 开始放底噪。焦点等 {@link #reacquire()} 确认没人在放再要。 */
    void start() {
        if (track != null) return;
        audioManager = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
        short[] pcm = new short[LOOP_FRAMES * 2];
        Random random = new Random(1);
        for (int i = 0; i < pcm.length; i++) {
            pcm[i] = (short) (random.nextInt(3) - 1);
        }
        try {
            AudioTrack t = new AudioTrack.Builder()
                    .setAudioAttributes(attributes)
                    .setAudioFormat(new AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                            .build())
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .setBufferSizeInBytes(pcm.length * 2)
                    .build();
            t.write(pcm, 0, pcm.length);
            t.setLoopPoints(0, LOOP_FRAMES, -1);
            t.play();
            track = t;
            Log.i(TAG, "开始放底噪，撑住 Android Auto 的 48 kHz 立体声媒体通道");
        } catch (Exception e) {
            Log.w(TAG, "底噪放不起来", e);
        }
    }

    /** 没人在放的时候调用：焦点不在手上就要回来。 */
    void reacquire() {
        if (track == null || holdsFocus || audioManager == null) return;
        if (focusRequest == null) {
            focusRequest = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(attributes)
                    .setWillPauseWhenDucked(false)
                    .setOnAudioFocusChangeListener(this::onFocusChange, handler)
                    .build();
        }
        holdsFocus = audioManager.requestAudioFocus(focusRequest) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
        Log.i(TAG, "要音频焦点: " + (holdsFocus ? "拿到了" : "没给"));
    }

    private void onFocusChange(int change) {
        // 临时失去（B站放视频）不管，继续放；系统会在对方放完后还回来
        if (change == AudioManager.AUDIOFOCUS_LOSS) {
            holdsFocus = false;
            Log.i(TAG, "焦点被别的播放器拿走，等没人放了再要回来");
        } else if (change == AudioManager.AUDIOFOCUS_GAIN) {
            holdsFocus = true;
        }
    }

    /**
     * 让糯米重新成为"最近开始出声的 App"。
     *
     * 系统选媒体按键会话（蓝牙 AVRCP 的歌名、歌词就跟着它走）时，按各 App 最近一次开始出声的先后排。
     * 底噪从连上 Android Auto 起一直在放，网易云每次开始播放或切歌都会排到它前面，
     * 车上就变回网易云自己的蓝牙信息。暂停再马上继续播放底噪，就能把糯米重新排到最前。
     */
    void bump() {
        if (track == null) return;
        try {
            track.pause();
            track.play();
            Log.i(TAG, "底噪重新开始，抢回媒体按键会话");
        } catch (Exception e) {
            Log.w(TAG, "底噪重新开始失败", e);
        }
    }

    void stop() {
        if (focusRequest != null && audioManager != null) {
            audioManager.abandonAudioFocusRequest(focusRequest);
        }
        holdsFocus = false;
        if (track == null) return;
        try {
            track.stop();
        } catch (Exception ignored) {
        }
        track.release();
        track = null;
        Log.i(TAG, "停止底噪");
    }
}
