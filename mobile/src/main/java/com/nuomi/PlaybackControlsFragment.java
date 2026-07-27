package com.nuomi;

import android.content.Intent;
import android.os.Bundle;
import android.support.v4.media.session.MediaControllerCompat;
import android.support.v4.media.session.PlaybackStateCompat;
import android.util.Log;
import android.view.View;
import android.widget.Toast;
import androidx.fragment.app.Fragment;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.android.material.textview.MaterialTextView;
import com.nuomi.MusicSlider;

/* loaded from: classes2.dex */
public class PlaybackControlsFragment extends Fragment {
    private MaterialButton nextButton;
    private FloatingActionButton playPauseButton;
    private MaterialButton previousButton;
    private MusicSlider progressSlider;
    private MaterialTextView songCurrentProgress;
    private MaterialTextView songTotalTime;
    private MaterialTextView textView;
    private MaterialTextView titleTv;

    /* JADX INFO: Access modifiers changed from: private */
    /* loaded from: classes2.dex */
    public interface SafeControllerAction {
        void run(MediaControllerCompat mediaControllerCompat);
    }

    public PlaybackControlsFragment() {
        super(R.layout.fragment_m3_player_playback_controls);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void safeWithController(SafeControllerAction safeControllerAction) {
        try {
            MediaControllerCompat mediaController = MediaControllerCompat.getMediaController(requireActivity());
            if (mediaController == null) {
                Toast.makeText(requireContext(), "未发现可控制的播放器", 0).show();
            } else {
                mediaController.getTransportControls();
                safeControllerAction.run(mediaController);
            }
        } catch (RuntimeException e) {
            if (String.valueOf(e).contains("DeadObjectException")) {
                Log.e("PlaybackControlsFragment", "Remote session dead → request rebind", e);
                requireContext().sendBroadcast(new Intent("com.nuomi.ACTION_REBIND_ACTIVE_SESSION"));
                Toast.makeText(requireContext(), "播放器断开，正在重新连接…", 0).show();
                return;
            }
            Log.e("PlaybackControlsFragment", "Controller call failed", e);
        }
    }

    @Override // androidx.fragment.app.Fragment
    public void onViewCreated(View view, Bundle bundle) {
        MaterialTextView materialTextView = (MaterialTextView) view.findViewById(R.id.title);
        this.titleTv = materialTextView;
        materialTextView.setText("请先打开音乐App播放任意歌曲");
        this.textView = (MaterialTextView) view.findViewById(R.id.text);
        this.songCurrentProgress = (MaterialTextView) view.findViewById(R.id.songCurrentProgress);
        this.songTotalTime = (MaterialTextView) view.findViewById(R.id.songTotalTime);
        MusicSlider musicSlider = (MusicSlider) view.findViewById(R.id.progressSlider);
        this.progressSlider = musicSlider;
        musicSlider.setValueFrom(0);
        this.progressSlider.setValueTo(1000);
        this.progressSlider.setValue(0);
        this.previousButton = (MaterialButton) view.findViewById(R.id.previousButton);
        this.playPauseButton = (FloatingActionButton) view.findViewById(R.id.playPauseButton);
        this.nextButton = (MaterialButton) view.findViewById(R.id.nextButton);
        this.previousButton.setOnClickListener(new View.OnClickListener() { // from class: com.nuomi.PlaybackControlsFragment$$ExternalSyntheticLambda0
            @Override // android.view.View.OnClickListener
            public final void onClick(View view2) {
                PlaybackControlsFragment.this.lambda$onViewCreated$0(view2);
            }
        });
        this.playPauseButton.setOnClickListener(new View.OnClickListener() { // from class: com.nuomi.PlaybackControlsFragment$$ExternalSyntheticLambda1
            @Override // android.view.View.OnClickListener
            public final void onClick(View view2) {
                PlaybackControlsFragment.this.lambda$onViewCreated$1(view2);
            }
        });
        this.nextButton.setOnClickListener(new View.OnClickListener() { // from class: com.nuomi.PlaybackControlsFragment$$ExternalSyntheticLambda2
            @Override // android.view.View.OnClickListener
            public final void onClick(View view2) {
                PlaybackControlsFragment.this.lambda$onViewCreated$2(view2);
            }
        });
        this.progressSlider.setListener(new MusicSlider.Listener() { // from class: com.nuomi.PlaybackControlsFragment.4
            @Override // com.nuomi.MusicSlider.Listener
            public void onProgressChanged(MusicSlider musicSlider2, int i, boolean z) {
            }

            @Override // com.nuomi.MusicSlider.Listener
            public void onStartTrackingTouch(MusicSlider musicSlider2) {
            }

            @Override // com.nuomi.MusicSlider.Listener
            public void onStopTrackingTouch(final MusicSlider musicSlider2) {
                PlaybackControlsFragment.this.safeWithController(new SafeControllerAction() { // from class: com.nuomi.PlaybackControlsFragment.4.1
                    @Override // com.nuomi.PlaybackControlsFragment.SafeControllerAction
                    public void run(MediaControllerCompat mediaControllerCompat) {
                        mediaControllerCompat.getTransportControls().seekTo(musicSlider2.getValue());
                    }
                });
            }
        });
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onViewCreated$0(View view) {
        safeWithController(new SafeControllerAction() { // from class: com.nuomi.PlaybackControlsFragment.1
            @Override // com.nuomi.PlaybackControlsFragment.SafeControllerAction
            public void run(MediaControllerCompat mediaControllerCompat) {
                mediaControllerCompat.getTransportControls().skipToPrevious();
            }
        });
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onViewCreated$1(View view) {
        safeWithController(new SafeControllerAction() { // from class: com.nuomi.PlaybackControlsFragment.2
            @Override // com.nuomi.PlaybackControlsFragment.SafeControllerAction
            public void run(MediaControllerCompat mediaControllerCompat) {
                PlaybackStateCompat playbackState = mediaControllerCompat.getPlaybackState();
                if (playbackState != null && playbackState.getState() == 3) {
                    mediaControllerCompat.getTransportControls().pause();
                } else {
                    mediaControllerCompat.getTransportControls().play();
                }
            }
        });
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onViewCreated$2(View view) {
        safeWithController(new SafeControllerAction() { // from class: com.nuomi.PlaybackControlsFragment.3
            @Override // com.nuomi.PlaybackControlsFragment.SafeControllerAction
            public void run(MediaControllerCompat mediaControllerCompat) {
                mediaControllerCompat.getTransportControls().skipToNext();
            }
        });
    }

    public void updateTitle(String str) {
        MaterialTextView materialTextView = this.titleTv;
        if (materialTextView != null) {
            materialTextView.setText(str);
        }
    }

    public void updateArtist(String str) {
        MaterialTextView materialTextView = this.textView;
        if (materialTextView == null || str == null) {
            return;
        }
        materialTextView.setText(str);
    }

    public void updateProgressTime(long j) {
        MaterialTextView materialTextView = this.songCurrentProgress;
        if (materialTextView != null) {
            materialTextView.setText(formatTime(j));
        }
        MusicSlider musicSlider = this.progressSlider;
        if (musicSlider == null || musicSlider.isTrackingTouch()) {
            return;
        }
        this.progressSlider.setValue((int) j);
    }

    public void updateTotalTime(long j) {
        MaterialTextView materialTextView = this.songTotalTime;
        if (materialTextView != null) {
            materialTextView.setText(formatTime(j));
        }
        MusicSlider musicSlider = this.progressSlider;
        if (musicSlider != null) {
            musicSlider.setValueTo((int) Math.max(j, 1L));
        }
    }

    private String formatTime(long j) {
        if (j < 0) {
            j = 0;
        }
        long j2 = j / 1000;
        return String.format("%02d:%02d", Long.valueOf(j2 / 60), Long.valueOf(j2 % 60));
    }

    public void updatePlayPauseButton(int i) {
        FloatingActionButton floatingActionButton = this.playPauseButton;
        if (floatingActionButton == null) {
            return;
        }
        if (i == 3) {
            floatingActionButton.setImageResource(R.drawable.ic_pause_m3_24dp);
        } else {
            floatingActionButton.setImageResource(R.drawable.ic_play_m3_24dp);
        }
    }
}
