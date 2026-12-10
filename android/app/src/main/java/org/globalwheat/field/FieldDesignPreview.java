package org.globalwheat.field;

import android.app.Dialog;
import android.app.DialogFragment;
import android.os.Bundle;
import android.view.ViewGroup;
import android.view.Window;
import android.webkit.WebView;
import android.widget.LinearLayout;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import static org.globalwheat.field.FieldActivity.*;

/** Full-screen, offline field map. Imported identifiers cross into the page only as JSON data. */
public final class FieldDesignPreview extends DialogFragment {
    private static final String TAG="field-design-preview";
    private WebView map;

    static void open(MainActivity a,long session) {
        if(a.isFinishing() || a.getFragmentManager().isStateSaved() || a.getFragmentManager().findFragmentByTag(TAG)!=null)return;
        Bundle args=new Bundle();
        args.putLong("session",session);
        args.putString("name",a.db.sessions(a.project).get(session));
        FieldDesignPreview preview=new FieldDesignPreview();
        preview.setArguments(args);
        preview.show(a.getFragmentManager(),TAG);
    }

    @Override public Dialog onCreateDialog(Bundle state) {
        MainActivity a=(MainActivity)getActivity();
        Dialog dialog=new Dialog(a,android.R.style.Theme_Material_Light_NoActionBar);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout root=a.column();
        root.setBackgroundColor(WHITE);
        ViewCompat.setOnApplyWindowInsetsListener(root,(v,insets)->{
            var bars=insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout()
                    | WindowInsetsCompat.Type.ime());
            v.setPadding(bars.left,bars.top,bars.right,bars.bottom);
            return insets;
        });
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(dialog.getWindow(),false);
        LinearLayout bar=a.row();
        a.pad(bar,12,4);
        a.flex(bar,a.text(a.s("Field design","田间设计")+" · "+getArguments().getString("name",""),18,INK,true));
        bar.addView(a.button(a.s("Close","关闭"),GREEN,MINT,this::dismiss));
        root.addView(bar);
        map=new WebView(a);
        map.setTag(TAG);
        map.getSettings().setJavaScriptEnabled(true);
        map.getSettings().setAllowFileAccess(false);
        map.getSettings().setAllowContentAccess(false);
        map.getSettings().setBlockNetworkLoads(true);
        map.setWebViewClient(new FieldMapAssets(a.getAssets(),a.db,getArguments().getLong("session")));
        root.addView(map,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,0,1));
        dialog.setContentView(root);
        map.loadUrl(FieldMapAssets.ORIGIN+"/index.html?lang="+(a.chinese?"zh":"en"));
        return dialog;
    }

    @Override public void onDestroyView() {
        if(map!=null) {
            ((ViewGroup)map.getParent()).removeView(map);
            map.destroy();
            map=null;
        }
        super.onDestroyView();
    }
}
