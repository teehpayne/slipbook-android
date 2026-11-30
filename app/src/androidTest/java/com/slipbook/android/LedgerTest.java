package com.slipbook.android;

import android.app.Activity;
import android.graphics.Bitmap;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

@RunWith(AndroidJUnit4.class)
public class LedgerTest {
    @Test
    public void scansSampleAndManagesExpense() throws Exception {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            // The test expects a clean emulator so it cannot modify an existing ledger.
            scenario.onActivity(activity -> tap(activity, "Try a sample receipt"));
            waitForText(scenario, "Review receipt");
            scenario.onActivity(activity -> {
                List<EditText> inputs = inputs(activity);
                assertEquals("MAPLE CORNER", inputs.get(0).getText().toString());
                assertEquals("15.12", inputs.get(1).getText().toString());
                inputs.get(1).setText("0");
                tap(activity, "Save receipt");
                assertNotNull(inputs.get(1).getError());
                inputs.get(1).setText("15.12");
                inputs.get(2).setText("Lunch during the trip");
                tap(activity, "Save receipt");
            });
            scenario.recreate();
            scenario.onActivity(activity -> {
                assertNotNull(find(root(activity), "MAPLE CORNER"));
                assertNotNull(find(root(activity), "1 receipt"));
                tap(activity, "Other");
                assertNotNull(find(root(activity), "OTHER SPENDING"));
                assertNotNull(find(root(activity), "$15.12"));
            });
            captureLedger();

            scenario.onActivity(activity -> {
                View merchant = find(root(activity), "MAPLE CORNER");
                assertNotNull(merchant);
                View card = (View) merchant.getParent().getParent();
                assertTrue(card.performClick());
                List<EditText> inputs = inputs(activity);
                assertEquals("Lunch during the trip", inputs.get(2).getText().toString());
                inputs.get(1).setText("16.12");
                tap(activity, "Save changes");
                assertNotNull(find(root(activity), "$16.12"));

                merchant = find(root(activity), "MAPLE CORNER");
                assertNotNull(merchant);
                assertTrue(((View) merchant.getParent().getParent()).performClick());
                tap(activity, "Delete receipt");
            });

            // Dialog buttons live in a separate window from the activity.
            var instrumentation = InstrumentationRegistry.getInstrumentation();
            var automation = instrumentation.getUiAutomation();
            instrumentation.waitForIdleSync();
            automation.waitForIdle(100, 5_000);
            var dialog = automation.getRootInActiveWindow();
            assertNotNull(dialog);
            var buttons = dialog.findAccessibilityNodeInfosByText("Delete");
            assertTrue(buttons.stream().anyMatch(button -> "Delete".equals(button.getText())
                    && button.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK)));
            waitForText(scenario, "No receipts in Other");
        }
    }

    private void captureLedger() throws Exception {
        var instrumentation = InstrumentationRegistry.getInstrumentation();
        instrumentation.waitForIdleSync();
        Bitmap image = instrumentation.getUiAutomation().takeScreenshot();
        assertNotNull(image);
        File output = new File(instrumentation.getTargetContext().getCacheDir(), "ledger-preview.png");
        try (FileOutputStream stream = new FileOutputStream(output)) {
            assertTrue(image.compress(Bitmap.CompressFormat.PNG, 100, stream));
        } finally {
            image.recycle();
        }
    }

    private void waitForText(ActivityScenario<MainActivity> scenario, String label) throws Exception {
        long deadline = android.os.SystemClock.elapsedRealtime() + 30_000;
        AtomicBoolean found = new AtomicBoolean();
        while (android.os.SystemClock.elapsedRealtime() < deadline) {
            scenario.onActivity(activity -> found.set(find(root(activity), label) != null));
            if (found.get()) return;
            Thread.sleep(150);
        }
        throw new AssertionError("Timed out waiting for " + label);
    }

    private void tap(Activity activity, String label) {
        View view = find(root(activity), label);
        assertNotNull("Missing control " + label, view);
        assertTrue("Control did not handle click " + label, view.performClick());
    }

    private View root(Activity activity) {
        return activity.getWindow().getDecorView();
    }

    private View find(View view, String text) {
        if (view instanceof TextView label && text.contentEquals(label.getText())) return label;
        if (view instanceof ViewGroup group) {
            for (int index = 0; index < group.getChildCount(); index++) {
                View match = find(group.getChildAt(index), text);
                if (match != null) return match;
            }
        }
        return null;
    }

    private List<EditText> inputs(Activity activity) {
        List<EditText> fields = new ArrayList<>();
        collectInputs(root(activity), fields);
        return fields;
    }

    private void collectInputs(View view, List<EditText> fields) {
        if (view instanceof EditText field) fields.add(field);
        if (view instanceof ViewGroup group) {
            for (int index = 0; index < group.getChildCount(); index++) {
                collectInputs(group.getChildAt(index), fields);
            }
        }
    }
}
