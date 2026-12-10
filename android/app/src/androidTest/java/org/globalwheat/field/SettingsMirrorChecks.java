package org.globalwheat.field;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.ParcelFileDescriptor;
import android.os.Build;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inspector.WindowInspector;
import android.widget.AdapterView;
import android.widget.EditText;
import android.widget.TextView;
import java.util.concurrent.FutureTask;

/** Exercise both real dialog windows with a synthetic value. Never save settings or open the vault. */
final class SettingsMirrorChecks {
    static void verify(Instrumentation test, boolean evidence) throws Exception {
        if (Build.VERSION.SDK_INT < 29) throw new IllegalStateException("Window inspection needs Android 10+");
        Instrumentation.ActivityMonitor monitor = test.addMonitor(MainActivity.class.getName(), null, false);
        MainActivity a;
        // Launch as a tester at the device, including on phones that block background app launches.
        try (ParcelFileDescriptor launch = test.getUiAutomation().executeShellCommand(
                "am start -W -n org.globalwheat.field/.MainActivity")) {
            a = (MainActivity) test.waitForMonitorWithTimeout(monitor, 10000);
        } finally {
            test.removeMonitor(monitor);
        }
        require(a != null, "Could not open the activity for the settings check");
        try {
            FutureTask<Void> check = new FutureTask<>(() -> {
                a.settings();
                String action = a.prefs.contains("secret") ? a.s("Change team key", "更改团队密钥")
                        : a.s("Set team key", "设置团队密钥");
                View settings = windowContaining(action);
                require(!secure(settings) && findEditor(settings) == null, "Settings must be shareable and contain no key field");
                findText(settings, action).performClick();
                View editor = windowContaining(a.s("Team key", "团队密钥"));
                EditText key = findEditor(editor);
                require(secure(editor) && key != null && key.length() == 0, "Key editor must be protected and initially empty");
                key.setText("synthetic-demo-key");
                editor.findViewById(android.R.id.button1).performClick();
                require(findText(settings, "synthetic-demo-key") == null && !secure(settings),
                        "Returning to Settings must not reveal the pending key");
                require(findText(settings, a.s("Team key  /  Change ready to save", "团队密钥  /  更改待保存")) != null,
                        "Only show the pending change status");
                settings.findViewById(android.R.id.button2).performClick();
                return null;
            });
            test.runOnMainSync(check);
            check.get();
            verifyExportPicker(test,a);
            PreflightChecks.verify(test, a, evidence);
            ReviewScreenChecks.verify(test, a, evidence);
        } finally {
            test.runOnMainSync(a::finish);
        }
    }

    /** Opening the export action requests one folder. Cancel it without reading or exporting field data. */
    private static void verifyExportPicker(Instrumentation test, MainActivity a) throws Exception {
        IntentFilter filter=new IntentFilter(Intent.ACTION_OPEN_DOCUMENT_TREE);
        Instrumentation.ActivityMonitor picker=test.addMonitor(filter,
                new Instrumentation.ActivityResult(Activity.RESULT_CANCELED,null),true);
        try {
            test.runOnMainSync(a.library::projectActions);
            test.waitForIdleSync();
            FutureTask<Void> open=new FutureTask<>(()->{
                String title=a.s("Export project","导出项目");
                View item=findText(windowContaining(title),title);
                View ancestor=(View)item.getParent();
                while(ancestor!=null && !(ancestor instanceof AdapterView<?>)) ancestor=(View)ancestor.getParent();
                require(ancestor!=null,"Missing project actions list");
                AdapterView<?> list=(AdapterView<?>)ancestor;
                int position=list.getPositionForView(item);
                require(list.performItemClick(item,position,list.getItemIdAtPosition(position)),
                        "Export project did not open the picker");
                return null;
            });
            test.runOnMainSync(open);
            open.get();
            test.waitForIdleSync();
            require(picker.getHits()==1 && a.exportProject==a.project,
                    "Library must export the selected project using the folder picker");
        } finally { test.removeMonitor(picker); }
    }

    /** Run against an isolated preference file. Changing a checkbox alone never persists it. */
    static void verifyModelSettings(Instrumentation test, MainActivity a) throws Exception {
        String model = "YOLO26";
        String id = "yolo26-ultralytics";
        int defaults = ModelPicker.visible(a.prefs).size();
        String header = "Models on Capture  ·  " + defaults + " / " + ModelCatalog.all().size() + "  ▾";
        uiStep(test,a::settings);
        uiStep(test,()->{
            View settings = windowContaining(header);
            findText(settings,header).performClick();
            findText(settings,model).performClick();
            require(!ModelPicker.visible(a.prefs).contains(id),"Model changes must be drafts before Save");
            settings.findViewById(android.R.id.button2).performClick();
        });
        require(!ModelPicker.visible(a.prefs).contains(id),"Cancel must discard model choices");

        uiStep(test,a::settings);
        String empty = "Models on Capture  ·  0 / " + ModelCatalog.all().size() + "  ▴";
        uiStep(test,()->{
            View settings = windowContaining(header);
            findText(settings,header).performClick();
            for (ModelCatalog.Spec spec : ModelCatalog.all()) {
                if (spec.visibleByDefault()) findText(settings,spec.title()).performClick();
            }
            require(findText(settings,empty)!=null,"All default models must be unchecked before Save");
            settings.findViewById(android.R.id.button1).performClick();
        });
        uiStep(test,()->{
            View settings = windowContaining(empty);
            TextView control = (TextView)findText(settings,empty);
            require("Select at least one model.".contentEquals(control.getError()==null ? "" : control.getError()),
                    "Empty selection must show the validation error in Settings");
            require(ModelPicker.visible(a.prefs).size()==defaults,"Invalid Save must preserve the previous model list");
            findText(settings,model).performClick();
            settings.findViewById(android.R.id.button1).performClick();
        });
        require(ModelPicker.visible(a.prefs).equals(java.util.Collections.singleton(id)),
                "One Save must persist the selection and update the Capture model");
        require(a.model().equals(id),"The selected Capture model must remain visible");
    }

    // Dialog attachment and button dismissal go through the main looper between user actions.
    private static void uiStep(Instrumentation test, Runnable action) throws Exception {
        FutureTask<Void> step = new FutureTask<>(action, null);
        test.runOnMainSync(step);
        step.get();
        test.waitForIdleSync();
    }

    private static View windowContaining(String label) {
        for (View root : WindowInspector.getGlobalWindowViews()) if (findText(root, label) != null) return root;
        throw new AssertionError("Expected dialog missing");
    }

    private static boolean secure(View root) {
        return (((WindowManager.LayoutParams) root.getLayoutParams()).flags & WindowManager.LayoutParams.FLAG_SECURE) != 0;
    }

    private static View findText(View view, String text) {
        if (view instanceof TextView t && text.contentEquals(t.getText())) return view;
        if (view instanceof ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) {
            View found = findText(group.getChildAt(i), text);
            if (found != null) return found;
        }
        return null;
    }

    private static EditText findEditor(View view) {
        if (view instanceof EditText edit) return edit;
        if (view instanceof ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) {
            EditText found = findEditor(group.getChildAt(i));
            if (found != null) return found;
        }
        return null;
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
