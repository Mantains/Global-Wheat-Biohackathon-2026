package org.globalwheat.field;

import android.app.AlertDialog;
import android.text.*;
import android.widget.*;
import java.util.Map;

/** Collect the local display name, field identifier and optional position in one step. */
final class StudyDialog {
    static void open(MainActivity a, boolean project, long id, String initial) {
        open(a,project,id,initial,null);
    }

    static void open(MainActivity a, boolean project, long id, String initial, Runnable afterSave) {
        boolean create = id == 0;
        boolean initialSetup = afterSave!=null;
        boolean suggestId = create || initialSetup;
        LinearLayout panel = a.column();
        a.pad(panel,20,10);
        Map<Long,String> names = project ? a.db.projects() : a.db.sessions(a.project);
        EditText name = a.field(panel,project ? a.s("Project name","项目名称") : a.s("Session name","批次名称"),
                initial,InputType.TYPE_CLASS_TEXT);
        String existing = create ? "" : project ? a.db.projectCode(id) : a.db.sessionCode(id);
        EditText code = a.field(panel,project ? a.s("Experiment ID","试验 ID") : a.s("Session ID","批次 ID"),
                existing,InputType.TYPE_CLASS_TEXT);
        if (suggestId) {
            code.setHint(initial.trim().isEmpty() ? a.s("Suggested from the name","根据名称生成") : TraceIds.suggest(initial));
            panel.addView(a.text(a.s("Enter your existing ID, or use the suggested ID.","可输入已有 ID，也可使用建议的 ID。"),14,FieldActivity.GRAY,false));
            name.addTextChangedListener(new TextWatcher() {
                public void beforeTextChanged(CharSequence s,int start,int count,int after) {}
                public void onTextChanged(CharSequence s,int start,int before,int count) {
                    if (s.length()>0) code.setHint(TraceIds.suggest(s.toString()));
                }
                public void afterTextChanged(Editable s) {}
            });
        } else code.setEnabled(project ? !a.db.projectCodeLocked(id) : !a.db.sessionCodeLocked(id));
        EditText firstSession = project && suggestId
                ? a.field(panel,a.s("First session ID","首个采集批次 ID"),
                    initialSetup?a.db.sessionCode(a.library.session):"",InputType.TYPE_CLASS_TEXT) : null;
        if(firstSession!=null && !initialSetup) firstSession.setHint(TraceIds.suggest("Session-1"));
        FieldSite site = create ? null : project ? a.db.projectSite(id) : a.db.sessionSite(id);
        a.gap(panel,8);
        SiteInputs coordinates = new SiteInputs(a,panel,a.chinese,site==null?"":String.valueOf(site.latitude()),
                site==null?"":String.valueOf(site.longitude()),false);
        if (!project) panel.addView(a.text(a.s("Leave the coordinates empty to use the project location.",
                "坐标留空时使用项目位置。"),14,FieldActivity.GRAY,false));
        ScrollView scroll = new ScrollView(a); scroll.addView(panel);
        String title = project ? (create?a.s("New project","新建项目"):a.s("Project details","项目详情"))
                : (create?a.s("New session","新建批次"):a.s("Session details","批次详情"));
        AlertDialog dialog = new AlertDialog.Builder(a).setTitle(title).setView(scroll)
                .setNegativeButton(android.R.string.cancel,null).setPositiveButton(a.s("Save","保存"),null).show();
        dialog.getButton(-1).setOnClickListener(v -> {
            String label=name.getText().toString().trim();
            if(label.isEmpty() || names.entrySet().stream().anyMatch(e -> e.getKey()!=id &&
                    (project?a.displayName(e.getValue()):e.getValue()).equalsIgnoreCase(label))) {
                name.setError(a.s("Enter a unique name.","请输入不重复的名称。")); return;
            }
            FieldSite point;
            try { point=coordinates.read(a.chinese); } catch(IllegalArgumentException invalid) { return; }
            String identifier = code.getText().toString().trim();
            try {
                if(identifier.isEmpty() && suggestId) identifier=code.getHint().toString();
                String sessionCode=firstSession==null?null:firstSession.getText().toString().trim();
                if(firstSession!=null && sessionCode.isEmpty() && firstSession.getHint()!=null) sessionCode=firstSession.getHint().toString();
                long saved = project ? a.db.project(id,label,identifier,point,sessionCode)
                        : a.db.session(a.project,id,label,identifier,point);
                dialog.dismiss();
                if(project) a.prefs.edit().putBoolean("studySetup."+saved,true).apply();
                if (project) a.switchTo(saved); else a.library.choose(saved);
                if (afterSave!=null) afterSave.run();
            } catch (IllegalArgumentException | android.database.sqlite.SQLiteConstraintException invalid) {
                code.setError(a.s("Choose a valid, unique ID.","请输入有效且不重复的 ID。"));
            }
        });
    }
}
