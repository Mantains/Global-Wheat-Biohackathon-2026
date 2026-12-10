package org.globalwheat.field;

import android.app.AlertDialog;
import android.text.InputType;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Settings shows key status. Only the separate protected window accepts credentials. */
final class TeamKeySetting {
    private final MainActivity activity;
    private final TextView status;
    private String pending = "";

    TeamKeySetting(MainActivity a, LinearLayout panel, boolean configured) {
        activity = a;
        status = a.text(a.s("Team key  /  ", "团队密钥  /  ") + (configured
                ? a.s("Configured", "已配置") : a.s("Not set", "未设置")), 14, MainActivity.INK, true);
        panel.addView(status);
        panel.addView(a.button(configured ? a.s("Change team key", "更改团队密钥")
                : a.s("Set team key", "设置团队密钥"), MainActivity.GREEN, MainActivity.MINT, this::edit));
        panel.addView(a.text(a.s("Enter the key on your phone. The key editor is hidden during screen sharing.",
                "请在手机上输入密钥。共享屏幕时，密钥输入窗口将被隐藏。"), 14, MainActivity.GRAY, false));
    }

    String replacement() { return pending; }
    void discard() { pending = ""; }

    private void edit() {
        MainActivity a = activity;
        LinearLayout panel = a.column();
        a.pad(panel, 22, 10);
        EditText key = new EditText(a);
        key.setSingleLine();
        key.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        key.setImeOptions(EditorInfo.IME_ACTION_DONE | EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        key.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        key.setSaveEnabled(false);
        key.setHint(a.s("Enter X-API-Key", "输入 X-API-Key"));
        panel.addView(key);
        AlertDialog editor = new AlertDialog.Builder(a).setTitle(a.s("Team key", "团队密钥"))
                .setView(panel).setNegativeButton(a.s("Cancel", "取消"), null)
                .setPositiveButton(a.s("Apply", "应用"), null).create();
        // Set this before the first frame. Never put the secret into the shareable parent.
        editor.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        editor.setOnDismissListener(d -> key.getText().clear());
        editor.show();
        editor.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String value = key.getText().toString().trim();
            if (!value.matches("[!-~]+")) {
                key.setError(a.s("Enter only the key value.", "请只输入密钥值。"));
                return;
            }
            pending = value;
            status.setText(a.s("Team key  /  Change ready to save", "团队密钥  /  更改待保存"));
            editor.dismiss();
        });
    }
}
