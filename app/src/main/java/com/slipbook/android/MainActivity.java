package com.slipbook.android;

import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;
import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.database.sqlite.SQLiteException;
import android.graphics.Bitmap;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;

import java.io.IOException;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class MainActivity extends Activity {
    private static final int PICK_IMAGE = 101;
    private static final int PAPER = 0xfff5f3eb;
    private static final int SURFACE = 0xfffffdf6;
    private static final int INK = 0xff1c2b22;
    private static final int MUTED = 0xff516456;
    private static final int GREEN = 0xff214334;
    private static final int LIME = 0xffe3f0aa;
    private static final int BORDER = 0xffd8ddd0;
    private static final int ERROR = 0xff862e27;
    private static final String SAMPLE = "sample";
    private static final String SCAN_FAILED = "Couldn’t read the receipt. Enter the details or try another photo.";
    private static final String[] CATEGORIES = {
            "Groceries", "Dining", "Transport", "Shopping", "Bills", "Other"
    };

    private final NumberFormat dollars = NumberFormat.getCurrencyInstance(Locale.US);
    private final ExecutorService imageReader = Executors.newSingleThreadExecutor();
    private ReceiptStore store;
    private TextRecognizer recognizer;
    private LinearLayout frame;
    private LinearLayout page;
    private String filter;
    private String scanSource;
    private long scanGeneration;

    private boolean editing;
    private long receiptId;
    private String date;
    private String category;
    private String scanText;
    private String scanWarning;
    private EditText merchantField;
    private EditText amountField;
    private EditText notesField;
    private TextView dateButton;
    private TextView categoryButton;

    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        store = new ReceiptStore(this);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        WindowInsetsControllerCompat bars =
                WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        bars.setAppearanceLightStatusBars(true);
        bars.setAppearanceLightNavigationBars(true);

        frame = column();
        frame.setBackgroundColor(PAPER);
        setContentView(frame);
        ViewCompat.setOnApplyWindowInsetsListener(frame, (view, windowInsets) -> {
            Insets safe = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout() | WindowInsetsCompat.Type.ime());
            view.setPadding(safe.left, safe.top, safe.right, safe.bottom);
            return windowInsets;
        });
        ViewCompat.requestApplyInsets(frame);

        if (state != null) {
            filter = state.getString("filter");
            if (state.getBoolean("editing")) {
                showEditor(state.getLong("id"), state.getString("merchant", ""),
                        state.getString("amount", ""), state.getString("category", "Other"),
                        state.getString("date"), state.getString("notes", ""),
                        state.getString("scanText", ""), state.getString("scanWarning"));
                return;
            }
            String source = state.getString("scanSource");
            if (source != null) {
                scan(source);
                return;
            }
        }
        showLedger();
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putString("filter", filter);
        state.putString("scanSource", scanSource);
        state.putBoolean("editing", editing);
        if (editing) {
            state.putLong("id", receiptId);
            state.putString("merchant", value(merchantField));
            state.putString("amount", value(amountField));
            state.putString("category", category);
            state.putString("date", date);
            state.putString("notes", value(notesField));
            state.putString("scanText", scanText);
            state.putString("scanWarning", scanWarning);
        }
    }

    @Override
    protected void onDestroy() {
        scanGeneration++;
        imageReader.shutdownNow();
        if (recognizer != null) recognizer.close();
        store.close();
        super.onDestroy();
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (editing) {
            closeEditor();
        } else if (scanSource != null) {
            cancelScan();
        } else {
            super.onBackPressed();
        }
    }

    private void showLedger() {
        editing = false;
        resetPage();
        LinearLayout masthead = row();
        ImageView mark = new ImageView(this);
        mark.setImageResource(R.drawable.ic_slipbook);
        masthead.addView(mark, new LinearLayout.LayoutParams(dp(36), dp(36)));
        TextView brand = text("Slipbook", 19, INK, "sans-serif-medium");
        LinearLayout.LayoutParams brandPosition = new LinearLayout.LayoutParams(0, WRAP_CONTENT, 1);
        brandPosition.setMarginStart(dp(10));
        masthead.addView(brand, brandPosition);
        put(page, masthead, 0);
        put(page, heading("Receipt ledger"), 18);

        List<ReceiptStore.Receipt> receipts;
        try {
            receipts = store.list(filter);
        } catch (SQLiteException failure) {
            put(page, text("Couldn’t open the receipt ledger.", 16, ERROR, "sans-serif"), 20);
            put(page, button("Try again", INK, SURFACE, BORDER, view -> showLedger()), 12);
            return;
        }
        long sum = 0;
        for (ReceiptStore.Receipt receipt : receipts) sum += receipt.cents();
        put(page, summary(sum, receipts.size()), 16);

        LinearLayout actions = row();
        addAction(actions, button("Scan photo", LIME, GREEN, 0, view -> pickImage()), 0);
        addAction(actions, button("Add manually", INK, SURFACE, BORDER, view -> newEntry()), 8);
        put(page, actions, 12);

        TextView section = text("Saved receipts", 21, INK, "sans-serif-medium");
        section.setAccessibilityHeading(true);
        put(page, section, 23);
        put(page, filters(), 6);

        if (receipts.isEmpty()) {
            LinearLayout empty = card(SURFACE, BORDER, 17);
            boolean unfiltered = filter == null;
            put(empty, text(unfiltered ? "Your ledger is empty" : "No receipts in " + filter,
                    18, INK, "sans-serif-medium"), 0);
            put(empty, text(unfiltered ? "Scan a receipt photo or add an expense by hand."
                    : "Choose another category to see more receipts.", 14, MUTED, "sans-serif"), 5);
            Button action = unfiltered
                    ? button("Try a sample receipt", GREEN, LIME, 0, view -> scan(SAMPLE))
                    : button("Show all receipts", GREEN, LIME, 0, view -> selectFilter(null));
            put(empty, action, 12);
            put(page, empty, 10);
        } else {
            for (ReceiptStore.Receipt receipt : receipts) put(page, receiptCard(receipt), 9);
        }
    }

    private LinearLayout summary(long cents, int count) {
        LinearLayout summary = card(GREEN, 0, 19);
        put(summary, text(filter == null ? "TOTAL SPENT" : filter.toUpperCase(Locale.US) + " SPENDING",
                11, LIME, "sans-serif-medium"), 0);
        TextView amount = text(dollars.format(BigDecimal.valueOf(cents, 2)), 37, SURFACE, "serif");
        amount.setContentDescription(amount.getText() + " spent");
        put(summary, amount, 3);
        put(summary, text(count + (count == 1 ? " receipt" : " receipts"), 14,
                0xffe7ecde, "sans-serif"), 5);
        return summary;
    }

    private View filters() {
        HorizontalScrollView scroll = new HorizontalScrollView(this);
        scroll.setHorizontalScrollBarEnabled(false);
        LinearLayout choices = row();
        addFilter(choices, "All", null);
        for (String choice : CATEGORIES) addFilter(choices, choice, choice);
        scroll.addView(choices);
        if (filter != null) scroll.post(() -> {
            for (int index = 0; index < choices.getChildCount(); index++) {
                View chip = choices.getChildAt(index);
                if (chip.isSelected()) scroll.scrollTo(chip.getLeft(), 0);
            }
        });
        return scroll;
    }

    private void addFilter(LinearLayout choices, String label, String choice) {
        boolean active = choice == null ? filter == null : choice.equals(filter);
        Button chip = button(label, active ? GREEN : MUTED, active ? LIME : SURFACE,
                active ? 0 : BORDER, view -> selectFilter(choice));
        chip.setSelected(active);
        LinearLayout.LayoutParams space = new LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT);
        space.setMarginEnd(dp(6));
        choices.addView(chip, space);
    }

    private void selectFilter(String choice) {
        filter = choice;
        showLedger();
    }

    private View receiptCard(ReceiptStore.Receipt receipt) {
        LinearLayout card = card(SURFACE, BORDER, 14);
        LinearLayout line = row();
        TextView title = text(receipt.merchant(), 17, INK, "sans-serif-medium");
        title.setMaxLines(2);
        title.setEllipsize(TextUtils.TruncateAt.END);
        line.addView(title, new LinearLayout.LayoutParams(0, WRAP_CONTENT, 1));
        TextView amount = text(dollars.format(BigDecimal.valueOf(receipt.cents(), 2)), 18, GREEN, "serif");
        LinearLayout.LayoutParams amountPosition = new LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT);
        amountPosition.setMarginStart(dp(12));
        line.addView(amount, amountPosition);
        put(card, line, 0);
        String details = receipt.category() + "  ·  " + formatDate(receipt.date());
        put(card, text(details, 13, MUTED, "sans-serif"), 4);
        card.setBackground(touchSurface(SURFACE, BORDER));
        card.setFocusable(true);
        card.setContentDescription("Edit " + receipt.merchant() + ", " + amount.getText() + ", " + details);
        card.setOnClickListener(view -> showEditor(receipt.id(), receipt.merchant(),
                ReceiptParser.decimal(receipt.cents()), receipt.category(), receipt.date(),
                receipt.notes(), receipt.scanText(), null));
        return card;
    }

    @SuppressWarnings("deprecation")
    private void pickImage() {
        Intent request = new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType("image/*");
        try {
            startActivityForResult(request, PICK_IMAGE);
        } catch (ActivityNotFoundException failure) {
            notifyUser("No photo picker is available. You can add an expense manually.");
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    protected void onActivityResult(int requestCode, int resultCode, Intent result) {
        super.onActivityResult(requestCode, resultCode, result);
        if (requestCode == PICK_IMAGE && resultCode == RESULT_OK) {
            if (result != null && result.getData() != null) {
                scan(result.getData().toString());
            } else {
                notifyUser("No photo was selected. Pick a photo or add the receipt by hand.");
            }
        }
    }

    private void scan(String source) {
        editing = false;
        scanSource = source;
        long generation = ++scanGeneration;
        resetPage();
        put(page, heading("Reading receipt"), 10);
        put(page, text("Finding text in the receipt photo…", 16, MUTED, "sans-serif"), 8);
        ProgressBar progress = new ProgressBar(this);
        progress.setContentDescription("Reading receipt photo");
        LinearLayout.LayoutParams progressSize = new LinearLayout.LayoutParams(dp(40), dp(40));
        progressSize.topMargin = dp(23);
        page.addView(progress, progressSize);
        put(page, button("Cancel", INK, SURFACE, BORDER, view -> cancelScan()), 20);

        imageReader.execute(() -> {
            try {
                Bitmap photo = SAMPLE.equals(source) ? ReceiptImages.sample()
                        : ReceiptImages.open(getContentResolver(), Uri.parse(source));
                InputImage image = InputImage.fromBitmap(photo, 0);
                runOnUiThread(() -> recognize(image, generation));
            } catch (IOException | RuntimeException failure) {
                runOnUiThread(() -> finishScan(generation, "",
                        "Couldn’t open the photo. Enter the details or choose a different photo."));
            }
        });
    }

    private void recognize(InputImage image, long generation) {
        if (!isCurrentScan(generation)) return;
        try {
            if (recognizer == null) {
                recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
            }
            recognizer.process(image)
                    .addOnSuccessListener(result -> finishScan(generation, result.getText(), null))
                    .addOnFailureListener(failure -> finishScan(generation, "", SCAN_FAILED));
        } catch (RuntimeException failure) {
            finishScan(generation, "", SCAN_FAILED);
        }
    }

    private boolean isCurrentScan(long generation) {
        return !isFinishing() && generation == scanGeneration;
    }

    private void finishScan(long generation, String result, String warning) {
        if (!isCurrentScan(generation)) return;
        scanSource = null;
        String recognized = result.trim();
        if (recognized.isEmpty() && warning == null) {
            warning = "No text found. Enter the details or try a clearer photo.";
        }
        ReceiptParser.Suggestion suggestion = ReceiptParser.suggest(recognized);
        showEditor(0, suggestion.merchant(), suggestion.cents() == null ? ""
                : ReceiptParser.decimal(suggestion.cents()), null, LocalDate.now().toString(),
                "", recognized, warning);
    }

    private void cancelScan() {
        // The recognizer can still finish after the user leaves the scan screen.
        scanGeneration++;
        scanSource = null;
        showLedger();
    }

    private void newEntry() {
        showEditor(0, "", "", null, LocalDate.now().toString(), "", "", null);
    }

    private void showEditor(long id, String merchant, String amount, String currentCategory,
                            String currentDate, String notes, String recognized, String warning) {
        editing = true;
        receiptId = id;
        category = currentCategory == null ? (filter == null ? "Other" : filter) : currentCategory;
        date = currentDate;
        scanText = recognized;
        scanWarning = warning;
        resetPage();
        put(page, button("‹  Receipt ledger", GREEN, SURFACE, BORDER, view -> closeEditor()), 0);
        String title = id != 0 ? "Edit receipt" : recognized.isEmpty() ? "Add receipt" : "Review receipt";
        put(page, heading(title), 12);
        if (warning != null) {
            LinearLayout notice = card(0xfff5e7dc, 0, 14);
            TextView message = text(warning, 14, ERROR, "sans-serif");
            message.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
            put(notice, message, 0);
            put(page, notice, 10);
            put(page, button("Choose another photo", INK, SURFACE, BORDER, view -> pickImage()), 8);
        } else if (!recognized.isEmpty() && id == 0) {
            put(page, text("Check the suggested details before saving.", 15, MUTED, "sans-serif"), 5);
        }

        LinearLayout fields = card(SURFACE, BORDER, 16);
        merchantField = field(fields, "Merchant", merchant, "Store or business name",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS, 100, 0);
        amountField = field(fields, "Amount (USD)", amount, "0.00",
                InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL, 12, 12);
        categoryButton = button(category, INK, PAPER, BORDER, view -> chooseCategory());
        addSelector(fields, "Category", categoryButton);
        dateButton = button(formatDate(date), INK, PAPER, BORDER, view -> chooseDate());
        addSelector(fields, "Purchase date", dateButton);
        notesField = field(fields, "Notes (optional)", notes, "What was this for?",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                        | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES, 1000, 12);
        put(page, fields, 15);
        if (!recognized.isEmpty()) {
            put(page, button("View scanned text", GREEN, SURFACE, BORDER, view -> showScanText()), 10);
        }
        put(page, button(id == 0 ? "Save receipt" : "Save changes", LIME, GREEN, 0, view -> save()), 12);
        if (id != 0) {
            put(page, button("Delete receipt", ERROR, SURFACE, BORDER, view -> confirmDelete()), 8);
        }
        page.setFocusableInTouchMode(true);
        page.requestFocus();
    }

    private void addSelector(LinearLayout parent, String name, TextView selector) {
        selector.setId(View.generateViewId());
        TextView label = text(name, 13, MUTED, "sans-serif-medium");
        label.setLabelFor(selector.getId());
        put(parent, label, 12);
        put(parent, selector, 4);
    }

    private void chooseCategory() {
        new AlertDialog.Builder(this).setTitle("Choose category")
                .setItems(CATEGORIES, (dialog, choice) -> {
                    category = CATEGORIES[choice];
                    categoryButton.setText(category);
                }).setNegativeButton("Cancel", null).show();
    }

    private void chooseDate() {
        LocalDate selected = LocalDate.parse(date);
        new DatePickerDialog(this, (picker, year, month, day) -> {
            date = LocalDate.of(year, month + 1, day).toString();
            dateButton.setText(formatDate(date));
        }, selected.getYear(), selected.getMonthValue() - 1, selected.getDayOfMonth()).show();
    }

    private void showScanText() {
        new AlertDialog.Builder(this).setTitle("Scanned text")
                .setMessage(scanText).setPositiveButton("Done", null).show();
    }

    private void save() {
        String merchant = value(merchantField).trim();
        if (merchant.isEmpty()) {
            merchantField.setError("Enter a merchant name");
            merchantField.requestFocus();
            return;
        }
        Long cents = ReceiptParser.parseCents(value(amountField));
        if (cents == null) {
            amountField.setError("Enter an amount from 0.01 to 999,999.99");
            amountField.requestFocus();
            return;
        }
        try {
            store.save(new ReceiptStore.Receipt(receiptId, merchant, cents, category,
                    date, value(notesField).trim(), scanText));
            if (filter != null && !filter.equals(category)) filter = null;
            closeEditor();
            notifyUser("Receipt saved.");
        } catch (SQLiteException | IllegalStateException failure) {
            notifyUser("Couldn’t save this receipt. Your changes are still in the form.");
        }
    }

    private void confirmDelete() {
        new AlertDialog.Builder(this).setTitle("Delete receipt?")
                .setMessage("Remove " + value(merchantField).trim() + " from your ledger?")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Delete", (dialog, action) -> {
                    try {
                        store.delete(receiptId);
                        closeEditor();
                        notifyUser("Receipt deleted.");
                    } catch (SQLiteException failure) {
                        notifyUser("Couldn’t delete this receipt. Try again.");
                    }
                }).show();
    }

    private void closeEditor() {
        WindowCompat.getInsetsController(getWindow(), frame).hide(WindowInsetsCompat.Type.ime());
        showLedger();
    }

    private void notifyUser(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }

    private String formatDate(String isoDate) {
        return LocalDate.parse(isoDate).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM));
    }

    private void resetPage() {
        frame.removeAllViews();
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        frame.addView(scroll, new LinearLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT));
        LinearLayout viewport = column();
        viewport.setGravity(Gravity.CENTER_HORIZONTAL);
        scroll.addView(viewport, new ScrollView.LayoutParams(MATCH_PARENT, WRAP_CONTENT));
        page = column();
        page.setPadding(dp(20), dp(12), dp(20), dp(26));
        int maxWidth = Math.min(getResources().getConfiguration().screenWidthDp, 620);
        viewport.addView(page, new LinearLayout.LayoutParams(dp(maxWidth), WRAP_CONTENT));
    }

    private TextView heading(String label) {
        TextView heading = text(label, 36, INK, "serif");
        heading.setAccessibilityHeading(true);
        return heading;
    }

    private LinearLayout column() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    private LinearLayout row() {
        LinearLayout layout = new LinearLayout(this);
        layout.setGravity(Gravity.CENTER_VERTICAL);
        return layout;
    }

    private LinearLayout card(int color, int stroke, int padding) {
        LinearLayout card = column();
        card.setBackground(shape(color, stroke));
        card.setPadding(dp(padding), dp(padding), dp(padding), dp(padding));
        return card;
    }

    private GradientDrawable shape(int color, int stroke) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(14));
        if (stroke != 0) shape.setStroke(dp(1), stroke);
        return shape;
    }

    private RippleDrawable touchSurface(int color, int stroke) {
        return new RippleDrawable(ColorStateList.valueOf(0x24566e54), shape(color, stroke), null);
    }

    private TextView text(String value, int size, int color, String family) {
        TextView label = new TextView(this);
        label.setText(value);
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, size);
        label.setTextColor(color);
        label.setTypeface(Typeface.create(family, Typeface.NORMAL));
        return label;
    }

    private Button button(String label, int ink, int fill, int stroke, View.OnClickListener action) {
        Button button = new Button(this);
        button.setAllCaps(false);
        button.setText(label);
        button.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        button.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        button.setTextColor(ink);
        button.setLetterSpacing(0);
        button.setMinHeight(dp(48));
        button.setPadding(dp(13), dp(8), dp(13), dp(8));
        button.setStateListAnimator(null);
        button.setBackground(touchSurface(fill, stroke));
        button.setOnClickListener(action);
        return button;
    }

    private EditText field(LinearLayout parent, String label, String initial, String hint,
                           int type, int limit, int gap) {
        EditText field = new EditText(this);
        field.setId(View.generateViewId());
        field.setSingleLine((type & InputType.TYPE_TEXT_FLAG_MULTI_LINE) == 0);
        field.setInputType(type);
        field.setGravity(Gravity.TOP | Gravity.START);
        field.setMinHeight(dp(49));
        field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(limit)});
        field.setText(initial);
        field.setHint(hint);
        field.setTextColor(INK);
        field.setHintTextColor(MUTED);
        field.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        field.setPadding(dp(12), dp(12), dp(12), dp(12));
        field.setBackground(shape(PAPER, BORDER));
        TextView caption = text(label, 13, MUTED, "sans-serif-medium");
        caption.setLabelFor(field.getId());
        put(parent, caption, gap);
        put(parent, field, 4);
        return field;
    }

    private String value(EditText field) {
        return field.getText().toString();
    }

    private void put(LinearLayout parent, View child, int gap) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT);
        params.topMargin = dp(gap);
        parent.addView(child, params);
    }

    private void addAction(LinearLayout actions, View child, int margin) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, WRAP_CONTENT, 1);
        params.setMarginStart(dp(margin));
        actions.addView(child, params);
    }

    private int dp(int units) {
        return Math.round(units * getResources().getDisplayMetrics().density);
    }
}
