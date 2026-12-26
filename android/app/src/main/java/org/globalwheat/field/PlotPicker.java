package org.globalwheat.field;

import android.app.AlertDialog;
import android.widget.ArrayAdapter;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.SearchView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;

/** Filter a snapshot of the walking order. List positions change when the user searches. */
final class PlotPicker {
    static void open(MainActivity a, long session) {
        String revision = a.field.current(session).revision();
        LinearLayout panel = a.column();
        SearchView search = new SearchView(a);
        search.setIconifiedByDefault(false);
        search.setQueryHint(a.s("Plot, block or accession", "小区、区组或材料"));
        search.setTag("plot-search");
        panel.addView(search);
        TextView empty = a.text(a.s("Loading plots…", "正在加载小区…"), 15, FieldActivity.GRAY, false);
        a.pad(empty, 16, 16);
        panel.addView(empty);
        ListView list = new ListView(a);
        list.setTag("plot-results");
        list.setEmptyView(empty);
        panel.addView(list);
        AlertDialog dialog = new AlertDialog.Builder(a).setTitle(a.s("Choose plot", "选择小区"))
                .setView(panel).setNegativeButton(android.R.string.cancel, null).show();
        search.clearFocus();
        boolean chinese = a.chinese;
        Store store = a.db;
        MainActivity.io.execute(() -> {
            List<PlotChoice> choices = new ArrayList<>();
            for (FieldRoute.Stop stop : FieldRoute.stops(store.getReadableDatabase(), session)) {
                choices.add(PlotChoice.from(choices.size(), stop, chinese));
            }
            a.runOnUiThread(() -> {
                if (a.isDestroyed() || !dialog.isShowing()) return;
                empty.setText(a.s("No matching plot", "没有匹配的小区"));
                search.setOnQueryTextListener(new SearchView.OnQueryTextListener() {
                    @Override public boolean onQueryTextSubmit(String text) {
                        search.clearFocus();
                        return true;
                    }
                    @Override public boolean onQueryTextChange(String text) {
                        filter(choices, search, list, dialog);
                        return true;
                    }
                });
                filter(choices, search, list, dialog);
                list.setOnItemClickListener((parent, view, position, id) -> {
                    PlotChoice selected = (PlotChoice) parent.getItemAtPosition(position);
                    dialog.dismiss();
                    if (a.library.session != session || !FieldRoute.seek(store.getWritableDatabase(),
                            session, revision, selected.routeIndex())) {
                        a.toast(a.s("Field design changed. Choose the plot again.", "田间设计已变更，请重新选择小区。"));
                    }
                    a.draw(true);
                });
            });
        });
    }

    private static void filter(List<PlotChoice> choices, SearchView search, ListView list, AlertDialog dialog) {
        String query = search.getQuery().toString();
        list.setEnabled(false);
        MainActivity.io.execute(() -> {
            List<PlotChoice> hits = new ArrayList<>();
            for (PlotChoice choice : choices) if (choice.matches(query)) hits.add(choice);
            list.post(() -> {
                if (!dialog.isShowing() || !query.contentEquals(search.getQuery())) return;
                list.setAdapter(new ArrayAdapter<>(list.getContext(), android.R.layout.simple_list_item_1, hits));
                list.setEnabled(true);
            });
        });
    }
}
