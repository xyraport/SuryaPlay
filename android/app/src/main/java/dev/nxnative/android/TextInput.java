package dev.nxnative.android;
import android.app.Activity;
import android.app.AlertDialog;
import android.text.InputFilter;
import android.widget.EditText;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicReference;
final class TextInput {
    private final Activity activity;
    TextInput(Activity a) { activity = a; }
    public String onTextInput(String title, String initial, int maxChars) {
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<String> result = new AtomicReference<>(null);
        activity.runOnUiThread(() -> {
            EditText edit = new EditText(activity);
            edit.setText(initial == null ? "" : initial);
            edit.setSelection(edit.getText().length());
            if (maxChars > 0) edit.setFilters(new InputFilter[]{new InputFilter.LengthFilter(maxChars)});
            new AlertDialog.Builder(activity)
                .setTitle(title == null || title.isEmpty() ? "Text" : title)
                .setView(edit)
                .setPositiveButton("OK", (d, w) -> { result.set(edit.getText().toString()); latch.countDown(); })
                .setNegativeButton("Cancel", (d, w) -> latch.countDown())
                .setOnCancelListener(d -> latch.countDown())
                .show();
            edit.requestFocus();
        });
        try { latch.await(); } catch (InterruptedException e) { return null; }
        return result.get();
    }
}
