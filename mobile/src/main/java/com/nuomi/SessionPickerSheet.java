package com.nuomi;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.ImageView;
import android.widget.ListAdapter;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.localbroadcastmanager.content.LocalBroadcastManager;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.nuomi.shared.SessionInfo;
import com.nuomi.shared.SessionRepo;
import java.util.ArrayList;
import java.util.List;

/* loaded from: classes2.dex */
public class SessionPickerSheet extends BottomSheetDialogFragment {
    private BaseAdapter adapter;
    private final List<SessionInfo> items = new ArrayList();

    @Override // androidx.fragment.app.Fragment
    public View onCreateView(final LayoutInflater layoutInflater, ViewGroup viewGroup, Bundle bundle) {
        View inflate = layoutInflater.inflate(R.layout.sheet_session_picker, viewGroup, false);
        ListView listView = (ListView) inflate.findViewById(R.id.list);
        final Context requireContext = requireContext();
        this.items.clear();
        this.items.addAll(SessionRepo.loadActiveSessions(requireContext));
        BaseAdapter baseAdapter = new BaseAdapter() { // from class: com.nuomi.SessionPickerSheet.1
            @Override // android.widget.Adapter
            public long getItemId(int i) {
                return i;
            }

            @Override // android.widget.Adapter
            public int getCount() {
                return SessionPickerSheet.this.items.size();
            }

            @Override // android.widget.Adapter
            public Object getItem(int i) {
                return SessionPickerSheet.this.items.get(i);
            }

            @Override // android.widget.Adapter
            public View getView(int i, View view, ViewGroup viewGroup2) {
                if (view == null) {
                    view = layoutInflater.inflate(R.layout.row_session_item, viewGroup2, false);
                }
                ImageView imageView = (ImageView) view.findViewById(R.id.icon);
                TextView textView = (TextView) view.findViewById(R.id.title);
                TextView textView2 = (TextView) view.findViewById(R.id.sub);
                SessionInfo sessionInfo = (SessionInfo) SessionPickerSheet.this.items.get(i);
                imageView.setImageDrawable(sessionInfo.appIcon);
                textView.setText(sessionInfo.appLabel);
                textView2.setText(sessionInfo.nowPlaying != null ? sessionInfo.nowPlaying : sessionInfo.packageName);
                return view;
            }
        };
        this.adapter = baseAdapter;
        listView.setAdapter((ListAdapter) baseAdapter);
        listView.setOnItemClickListener(new AdapterView.OnItemClickListener() { // from class: com.nuomi.SessionPickerSheet$$ExternalSyntheticLambda0
            @Override // android.widget.AdapterView.OnItemClickListener
            public final void onItemClick(AdapterView adapterView, View view, int i, long j) {
                SessionPickerSheet.this.lambda$onCreateView$0(requireContext, adapterView, view, i, j);
            }
        });
        inflate.findViewById(R.id.btn_refresh).setOnClickListener(new View.OnClickListener() { // from class: com.nuomi.SessionPickerSheet$$ExternalSyntheticLambda1
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                SessionPickerSheet.this.lambda$onCreateView$1(requireContext, view);
            }
        });
        return inflate;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onCreateView$0(Context context, AdapterView adapterView, View view, int i, long j) {
        SessionInfo sessionInfo = this.items.get(i);
        requireContext().getSharedPreferences("session_pref", 0).edit().putString("last_pkg", sessionInfo.packageName).putString("last_label", sessionInfo.appLabel).apply();
        LocalBroadcastManager.getInstance(requireContext()).sendBroadcast(new Intent("com.nuomi.REQUEST_TOKEN"));
        LocalBroadcastManager.getInstance(requireContext()).sendBroadcast(new Intent("com.nuomi.ACTION_SELECTION_CHANGED").putExtra("pkg", sessionInfo.packageName).putExtra("label", sessionInfo.appLabel));
        SessionDump.dumpFromPicker(requireContext(), sessionInfo.packageName, sessionInfo.appLabel);
        Toast.makeText(context, "选择了：" + sessionInfo.appLabel + " (" + sessionInfo.packageName + ")", 0).show();
        dismiss();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onCreateView$1(Context context, View view) {
        this.items.clear();
        this.items.addAll(SessionRepo.loadActiveSessions(context));
        this.adapter.notifyDataSetChanged();
    }
}
