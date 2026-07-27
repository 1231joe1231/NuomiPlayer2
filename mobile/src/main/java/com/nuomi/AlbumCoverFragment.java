package com.nuomi;

import android.graphics.Bitmap;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import androidx.fragment.app.Fragment;

/* loaded from: classes2.dex */
public class AlbumCoverFragment extends Fragment {
    private ImageView playerImage;

    public AlbumCoverFragment() {
        super(R.layout.fragment_album_cover_m3);
    }

    @Override // androidx.fragment.app.Fragment
    public void onViewCreated(View view, Bundle bundle) {
        this.playerImage = (ImageView) view.findViewById(R.id.player_image);
    }

    public void updateCover(Bitmap bitmap) {
        ImageView imageView = this.playerImage;
        if (imageView == null || bitmap == null) {
            return;
        }
        imageView.setImageBitmap(bitmap);
    }
}
