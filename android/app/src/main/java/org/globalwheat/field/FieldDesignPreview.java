package org.globalwheat.field;

import android.app.AlertDialog;
import android.app.Dialog;
import android.app.DialogFragment;
import android.database.sqlite.SQLiteDatabase;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import java.util.List;
import static org.globalwheat.field.FieldActivity.*;

/** Read-only view of the selected session's saved field design. */
public final class FieldDesignPreview extends DialogFragment {
    private static final String TAG="field-design-preview";
    private TextView summary;
    private ListView plots;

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
        LinearLayout panel=a.column();
        a.pad(panel,12,8);
        summary=a.text(a.s("Loading field design…","正在读取田间设计…"),14,GRAY,false);
        panel.addView(summary);
        plots=new ListView(a);
        plots.setDivider(null);
        plots.setSelector(android.R.color.transparent);
        panel.addView(plots,ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.WRAP_CONTENT);
        return new AlertDialog.Builder(a).setTitle(a.s("Field design","田间设计")+" · "+getArguments().getString("name","")).setView(panel)
                .setPositiveButton(a.s("Close","关闭"),null).create();
    }

    @Override public void onStart() {
        super.onStart();
        MainActivity a=(MainActivity)getActivity();
        long session=getArguments().getLong("session");
        int cellWidth=a.dp(92*Math.max(1,a.getResources().getConfiguration().fontScale));
        ListView list=plots;
        list.post(()->{
            int columns=Math.max(1,Math.min(8,list.getWidth()/cellWidth));
            MainActivity.io.execute(()->{
                try {
                    SQLiteDatabase db=a.db.getReadableDatabase();
                    List<FieldRoute.Stop> stops;
                    String current;
                    db.beginTransactionNonExclusive();
                    try {
                        current=FieldRoute.current(db,session).plot();
                        stops=FieldRoute.stops(db,session);
                        db.setTransactionSuccessful();
                    } finally { db.endTransaction(); }
                    FieldDesignLayout layout=FieldDesignLayout.build(stops,current,columns);
                    a.runOnUiThread(()->{
                        if(!isAdded() || list!=plots)return;
                        summary.setText(layout.total()==0?a.s("No plots in this session.","此批次没有小区。"):
                                layout.complete()+"/"+layout.total()+a.s(" plots complete · Photos saved / target"," 个小区已完成 · 已采集 / 目标照片数"));
                        list.setAdapter(new Bands(a,layout));
                    });
                } catch(Exception failure) {
                    a.runOnUiThread(()->{if(isAdded() && list==plots)summary.setText(a.s("Could not read the field design.","未能读取田间设计。"));});
                }
            });
        });
    }

    @Override public void onDestroyView() {
        plots=null;
        summary=null;
        super.onDestroyView();
    }

    private static final class Bands extends BaseAdapter {
        private final MainActivity a;
        private final FieldDesignLayout layout;
        Bands(MainActivity a,FieldDesignLayout layout) { this.a=a;this.layout=layout; }
        public int getCount() { return layout.bands().size(); }
        public FieldDesignLayout.Band getItem(int i) { return layout.bands().get(i); }
        public long getItemId(int i) { return i; }
        public boolean areAllItemsEnabled() { return false; }
        public boolean isEnabled(int position) { return false; }

        public View getView(int i,View recycled,ViewGroup parent) {
            FieldDesignLayout.Band band=getItem(i);
            FieldDesignLayout.Block block=band.block();
            LinearLayout panel=recycled==null?a.column():(LinearLayout)recycled;
            panel.removeAllViews();
            if(band.first()) {
                String title=block.name().isEmpty()?a.s("Plots without a block","未指定区组的小区"):a.s("Block ","区组 ")+block.name();
                TextView heading=a.text(title+"  ·  "+block.complete()+"/"+block.total()+a.s(" complete"," 已完成"),17,INK,true);
                a.pad(heading,2,6);heading.setAccessibilityHeading(true);panel.addView(heading);
                if(!block.positioned())panel.addView(a.text(a.s("Sampling order","按采集顺序排列"),13,GRAY,false));
            }
            if(block.positioned()) {
                int last=band.tiles().length-1;
                while(band.tiles()[last]==null)last--;
                String range=last==0?"":"–"+(band.firstColumn()+last);
                panel.addView(a.text(a.s("Row ","行 ")+band.row()+a.s("  ·  Col ","  ·  列 ")+band.firstColumn()+range,13,GRAY,false));
            }
            LinearLayout row=a.row();
            row.setBaselineAligned(false);
            row.setGravity(Gravity.TOP);
            panel.addView(row);
            for(FieldDesignLayout.Tile cell:band.tiles()) {
                View tile=cell==null?new View(a):tile(cell);
                LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.MATCH_PARENT,1);
                lp.setMargins(a.dp(2),a.dp(3),a.dp(2),a.dp(3));
                row.addView(tile,lp);
            }
            return panel;
        }

        private View tile(FieldDesignLayout.Tile cell) {
            LinearLayout tile=a.column();
            a.pad(tile,8,7);
            a.round(tile,cell.complete()?MINT:PAPER,8);
            if(cell.current())a.mark(tile,true);
            tile.addView(a.text(cell.number(),16,INK,true));
            if(!cell.number().equals(cell.id()))tile.addView(a.text(cell.id(),12,GRAY,false));
            String count=cell.saved()+"/"+cell.target();
            tile.addView(a.text(count+(cell.complete()?"  ✓":""),14,cell.complete()?GREEN:INK,false));
            if(cell.current())tile.addView(a.text(a.s("Current","当前"),12,GREEN,true));
            tile.setScreenReaderFocusable(true);
            return tile;
        }
    }
}
