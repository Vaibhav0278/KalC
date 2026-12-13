package com.flickcalc.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.AdapterView;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.math.BigDecimal;
import java.math.MathContext;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

public final class MainActivity extends Activity implements FlickKey.Listener {

    private static final int SCIENTIFIC = 0, MATRIX = 1, CONVERT = 2;
    private static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    private static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;
    private static final float[] FLICK_DISTANCE = {14, 21, 30};
    private static final long PREVIEW_MILLIS = 200, EQUALS_MILLIS = 4000;
    /** Typing pause before the preview is worked out. */
    private static final long PREVIEW_DELAY = 80;
    /** "=" waits this long on the screen thread, so quick answers appear at once. */
    private static final long QUICK_MILLIS = 60;
    private static final String[] TOOLS = {"BMI", "Discount", "Unit price"};
    private static final String[][] TOOL_FIELDS = {
        {"Weight (kg)", "Height (cm)"},
        {"Price", "Discount (%)"},
        {"Price A", "Amount A", "Price B", "Amount B"},
    };
    private static final String[] NAMES = {"A", "B", "C", "D"};

    private SharedPreferences prefs;
    private Palette palette;
    private Haptics haptics;
    private float density;
    private int mode, themeChoice, flickChoice, category, fromUnit, toUnit, field;
    private boolean degrees, polar;

    private LinearLayout content, display;
    private FrameLayout keypadHolder;
    private FlickPopup popup;
    private final TextView[] tabs = new TextView[3];
    private LinearLayout tabBar;

    // calculator
    private EditText expression;
    private TextView preview, hint, saveAs;
    private ScrollView resultScroll;
    private String expressionText = "";
    private int cursor;
    private boolean justEvaluated;
    private Object ans = Num.ZERO;
    private Object shown;          // what the result area holds after "="
    private String resultText = "", copyable = "";
    private final Matrix[] matrices = new Matrix[4];

    // calculations run here, one at a time, so that typing never waits for them
    private final ExecutorService worker = Executors.newSingleThreadExecutor(
            new java.util.concurrent.ThreadFactory() {
                @Override public Thread newThread(Runnable r) {
                    // As much stack as deeply nested expressions had on the screen thread.
                    return new Thread(null, r, "calculator", 8L << 20);
                }
            });
    private final Handler main = new Handler(Looper.getMainLooper());
    private Engine.Env running;    // the newest calculation, so that it can be abandoned
    private int generation;        // a result is only shown if nothing newer was asked for
    private Runnable waiting;      // preview not yet started

    // matrix editor
    private int editing = -1, editRows, editCols, cell;
    private final String[][] cells = new String[Matrix.MAX][Matrix.MAX];
    private TextView[] cellViews;

    // converter
    private final String[] fields = {"", "", "", ""};
    private final TextView[] fieldViews = new TextView[4];
    private TextView output;

    @Override
    protected void onCreate(Bundle state) {
        prefs = getSharedPreferences("flickcalc", MODE_PRIVATE);
        load();
        boolean systemDark = (getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        palette = themeChoice == 1 ? Palette.LIGHT
                : themeChoice == 2 ? Palette.DARK
                : themeChoice == 3 ? Palette.BLACK
                : systemDark ? Palette.DARK : Palette.LIGHT;
        setTheme(palette.light ? android.R.style.Theme_Material_Light_NoActionBar
                : android.R.style.Theme_Material_NoActionBar);
        super.onCreate(state);

        density = getResources().getDisplayMetrics().density;
        haptics = new Haptics(this);
        haptics.level = prefs.getInt("haptic", Haptics.MEDIUM);
        buildScreen();
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);

        if (!prefs.getBoolean("tipSeen2", false)) {
            new AlertDialog.Builder(this)
                    .setTitle("Flick to input")
                    .setMessage("Tap a key for its main symbol. Swipe from a key toward a small label "
                            + "to type that instead: flick sin upward for asin.\n\n"
                            + "Hold a key to see its choices. Swipe back to the middle before "
                            + "lifting to type the main symbol.\n\n"
                            + "For calculus, type the function of x, then commas and limits. "
                            + "A guide appears above the expression.")
                    .setPositiveButton("Got it", null)
                    .show();
            prefs.edit().putBoolean("tipSeen2", true).apply();
        }
    }

    private void load() {
        mode = prefs.getInt("tab", SCIENTIFIC);
        themeChoice = prefs.getInt("theme", 0);
        flickChoice = prefs.getInt("flick", 1);
        degrees = prefs.getBoolean("degrees", true);
        polar = prefs.getBoolean("polar", false);
        expressionText = prefs.getString("expression", "");
        cursor = Math.min(prefs.getInt("cursor", expressionText.length()), expressionText.length());
        justEvaluated = false;
        resultText = prefs.getString("resultText", "");
        String stored = prefs.getString("ans", "0");
        try {
            if (stored.startsWith("[")) {
                ans = Engine.evaluate(stored, new Engine.Env(1000));
            } else {
                String[] parts = stored.split("\\|");
                ans = Num.of(new BigDecimal(parts[0]),
                        parts.length > 1 ? new BigDecimal(parts[1]) : BigDecimal.ZERO);
            }
        } catch (RuntimeException e) {
            ans = Num.ZERO;
        }
        for (int i = 0; i < matrices.length; i++) matrices[i] = storedMatrix(i);
        category = Math.min(prefs.getInt("category", 0), Units.ALL.length + TOOLS.length - 1);
        if (isTool()) {
            fromUnit = toUnit = 0;
        } else {
            fromUnit = Math.min(prefs.getInt("from", Units.ALL[category].from), Units.ALL[category].units.length - 1);
            toUnit = Math.min(prefs.getInt("to", Units.ALL[category].to), Units.ALL[category].units.length - 1);
        }
        for (int i = 0; i < fields.length; i++) fields[i] = prefs.getString("field" + i, "");
    }

    @Override
    protected void onPause() {
        super.onPause();
        readCursor();
        SharedPreferences.Editor e = prefs.edit();
        e.putInt("tab", mode).putBoolean("degrees", degrees).putBoolean("polar", polar)
                .putString("expression", expressionText).putInt("cursor", cursor)
                .putString("resultText", resultText)
                .putInt("category", category).putInt("from", fromUnit).putInt("to", toUnit);
        if (ans instanceof Num) {
            e.putString("ans", ((Num) ans).re.toString() + "|" + ((Num) ans).im.toString());
        } else if (ans instanceof Matrix) {
            e.putString("ans", ans.toString());
        }
        for (int i = 0; i < fields.length; i++) e.putString("field" + i, fields[i]);
        e.apply();
    }

    @Override
    protected void onDestroy() {
        abandon();
        worker.shutdown();
        super.onDestroy();
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (editing >= 0) closeEditor();
        else super.onBackPressed();
    }

    // ---------------------------------------------------------------- screen

    private void buildScreen() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(palette.background);

        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setFitsSystemWindows(true);
        root.addView(content, new FrameLayout.LayoutParams(MATCH, MATCH));

        popup = new FlickPopup(this, palette);
        root.addView(popup, new FrameLayout.LayoutParams(MATCH, MATCH));

        LinearLayout bar = row();
        String[] names = {"Scientific", "Matrix", "Convert"};
        for (int i = 0; i < 3; i++) {
            final int target = i;
            tabs[i] = text(names[i], 14, palette.muted);
            tabs[i].setGravity(Gravity.CENTER);
            tabs[i].setSingleLine(true);
            tabs[i].setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    haptics.tick();
                    if (mode == target) return;
                    readCursor();
                    mode = target;
                    showMode();
                }
            });
            bar.addView(tabs[i], new LinearLayout.LayoutParams(0, dp(40), 1));
        }
        bar.addView(icon(R.drawable.ic_history, "History", new View.OnClickListener() {
            @Override public void onClick(View v) { showHistory(); }
        }));
        bar.addView(icon(R.drawable.ic_settings, "Settings", new View.OnClickListener() {
            @Override public void onClick(View v) { showSettings(); }
        }));
        bar.setPadding(dp(8), dp(6), dp(8), dp(2));
        tabBar = bar;
        content.addView(bar, new LinearLayout.LayoutParams(MATCH, WRAP));

        display = new LinearLayout(this);
        display.setOrientation(LinearLayout.VERTICAL);
        display.setPadding(dp(18), dp(4), dp(18), dp(4));
        content.addView(display);

        keypadHolder = new FrameLayout(this);
        keypadHolder.setPadding(dp(5), 0, dp(5), dp(5));
        content.addView(keypadHolder);

        setContentView(root);

        // Dark status and navigation icons on the light theme.
        getWindow().setStatusBarColor(palette.background);
        getWindow().setNavigationBarColor(palette.background);
        if (palette.light) {
            getWindow().getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | 0x10 /* light navigation bar */);
        }
        showMode();
    }

    private void showMode() {
        for (int i = 0; i < 3; i++) {
            boolean selected = i == mode;
            tabs[i].setTextColor(selected ? palette.accentText : palette.muted);
            tabs[i].setBackground(selected ? rounded(palette.function, 12) : null);
        }
        tabBar.setVisibility(editing >= 0 ? View.GONE : View.VISIBLE);
        abandon();   // the views a pending result would go to are about to be replaced
        display.removeAllViews();
        keypadHolder.removeAllViews();
        expression = null;
        preview = null;
        hint = null;
        saveAs = null;
        output = null;

        float top = editing >= 0 || mode == CONVERT ? 5 : mode == MATRIX ? 3.8f : 3.2f;
        float bottom = editing >= 0 ? 4.4f : mode == CONVERT ? 4 : mode == MATRIX ? 6.2f : 6.8f;
        display.setLayoutParams(new LinearLayout.LayoutParams(MATCH, 0, top));
        keypadHolder.setLayoutParams(new LinearLayout.LayoutParams(MATCH, 0, bottom));

        Key[][] keys;
        if (editing >= 0) {
            buildEditor();
            keys = Keypads.cells();
        } else if (mode == CONVERT) {
            buildConverter();
            keys = Keypads.dialpad(isTool());
        } else {
            buildCalculator();
            keys = mode == SCIENTIFIC ? Keypads.scientific() : Keypads.matrix();
        }

        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        for (Key[] line : keys) {
            LinearLayout r = row();
            for (Key k : line) {
                r.addView(new FlickKey(this, k, palette, haptics, popup, FLICK_DISTANCE[flickChoice], this),
                        new LinearLayout.LayoutParams(0, MATCH, 1));
            }
            grid.addView(r, new LinearLayout.LayoutParams(MATCH, 0, 1));
        }
        keypadHolder.addView(grid, new FrameLayout.LayoutParams(MATCH, MATCH));
    }

    private TextView toggle(String value, String description) {
        TextView t = text(value, 13, palette.accentText);
        t.setPadding(dp(10), dp(5), dp(10), dp(5));
        t.setBackground(rounded(palette.number, 10));
        t.setContentDescription(description);
        return t;
    }

    private void buildCalculator() {
        LinearLayout header = row();
        final TextView angle = toggle(degrees ? "DEG" : "RAD", "Angle unit");
        angle.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                haptics.tick();
                degrees = !degrees;
                angle.setText(degrees ? "DEG" : "RAD");
                updatePreview();
            }
        });
        header.addView(angle);
        final TextView form = toggle(polar ? "r∠θ" : "a+bi", "Complex number form");
        form.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                haptics.tick();
                polar = !polar;
                form.setText(polar ? "r∠θ" : "a+bi");
                updatePreview();
            }
        });
        LinearLayout.LayoutParams gap = new LinearLayout.LayoutParams(WRAP, WRAP);
        gap.leftMargin = dp(6);
        header.addView(form, gap);
        hint = text("", 12, palette.muted);
        hint.setGravity(Gravity.END);
        hint.setPadding(dp(8), 0, 0, 0);
        header.addView(hint, new LinearLayout.LayoutParams(0, WRAP, 1));
        display.addView(header, new LinearLayout.LayoutParams(MATCH, WRAP));

        if (mode == MATRIX) {
            LinearLayout chips = row();
            for (int i = 0; i < matrices.length; i++) {
                final int index = i;
                TextView c = chip(NAMES[i] + (matrices[i] == null ? "  +" : "  " + matrices[i].size()));
                c.setSingleLine(true);
                c.setGravity(Gravity.CENTER);
                c.setContentDescription("Edit matrix " + NAMES[i]);
                c.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        haptics.tick();
                        openEditor(index);
                    }
                });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, WRAP, 1);
                lp.setMargins(dp(2), dp(4), dp(2), 0);
                chips.addView(c, lp);
            }
            display.addView(chips, new LinearLayout.LayoutParams(MATCH, WRAP));
        }

        expression = new EditText(this);
        expression.setBackground(null);
        expression.setTextColor(palette.text);
        expression.setHint("0");
        expression.setHintTextColor(palette.muted);
        expression.setTextSize(30);
        expression.setGravity(Gravity.BOTTOM | Gravity.END);
        expression.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        expression.setShowSoftInputOnFocus(false);
        expression.setPadding(0, 0, 0, 0);
        expression.setText(expressionText);
        expression.setSelection(cursor);
        expression.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) {
                expressionText = s.toString();
                updatePreview();
            }
        });
        display.addView(expression, new LinearLayout.LayoutParams(MATCH, 0, 1));
        expression.requestFocus();

        saveAs = toggle("Save as A–D", "Save this matrix");
        saveAs.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { saveResult(); }
        });
        display.addView(saveAs, new LinearLayout.LayoutParams(WRAP, WRAP));

        preview = text("", 22, palette.muted);
        preview.setGravity(Gravity.END);
        preview.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { copy(copyable); }
        });
        HorizontalScrollView sideways = new HorizontalScrollView(this);
        sideways.setFillViewport(true);
        sideways.addView(preview);
        resultScroll = new ScrollView(this);
        resultScroll.addView(sideways);
        display.addView(resultScroll, new LinearLayout.LayoutParams(MATCH, WRAP));
        updatePreview();
    }

    /** Puts a number, matrix or formula in the result area. */
    private void showResult(Object value, boolean finished) {
        boolean matrix = value instanceof Matrix, formula = value instanceof Formula;
        String body = "";
        copyable = "";
        preview.setTypeface(matrix ? Typeface.MONOSPACE : Typeface.DEFAULT);
        preview.setTextColor(finished ? palette.accentText : palette.muted);
        float size = 22;
        if (matrix) {
            body = ((Matrix) value).grid(polar, degrees);
            copyable = value.toString();
            int longest = 1;
            for (String line : body.split("\n")) longest = Math.max(longest, line.length());
            float width = getResources().getDisplayMetrics().widthPixels / density - 36;
            size = Math.max(11, Math.min(20, width / (longest * 0.62f)));
        } else if (formula) {
            body = value.toString();
            copyable = body;
            body = "= " + body;
        } else if (value instanceof Num) {
            Num n = (Num) value;
            body = polar && !n.isReal() ? n.polar(degrees, 12) : n.text(15);
            copyable = body;
        }
        preview.setTextSize(size);
        // Grids keep their shape and scroll sideways; everything else wraps to the screen.
        preview.setMaxWidth(matrix ? Integer.MAX_VALUE
                : getResources().getDisplayMetrics().widthPixels - dp(36));
        preview.setText(body);
        boolean tall = matrix && ((Matrix) value).rows > 2 || body.length() > 60;
        resultScroll.setLayoutParams(tall
                ? new LinearLayout.LayoutParams(MATCH, 0, 1.6f)
                : new LinearLayout.LayoutParams(MATCH, WRAP));
        saveAs.setVisibility(matrix && finished ? View.VISIBLE : View.GONE);
    }

    private void showError(String message) {
        haptics.error();
        showResult(null, false);
        preview.setTextColor(palette.danger);
        preview.setTextSize(18);
        preview.setText(message);
    }

    private void saveResult() {
        if (!(shown instanceof Matrix)) return;
        final Matrix m = (Matrix) shown;
        haptics.tick();
        new AlertDialog.Builder(this).setTitle("Save " + m.size() + " matrix as")
                .setItems(NAMES, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) {
                        haptics.tick();
                        String[][] values = new String[m.rows][m.cols];
                        for (int r = 0; r < m.rows; r++) {
                            for (int c = 0; c < m.cols; c++) values[r][c] = m.get(r, c).text(15);
                        }
                        storeMatrix(which, values);
                        Toast.makeText(MainActivity.this, "Saved as " + NAMES[which],
                                Toast.LENGTH_SHORT).show();
                        readCursor();
                        showMode();
                    }
                }).show();
    }

    // ---------------------------------------------------------- matrix editor

    private String[][] storedCells(int index) {
        try {
            JSONArray rows = new JSONArray(prefs.getString("matrix" + NAMES[index], "[]"));
            if (rows.length() == 0) return null;
            String[][] d = new String[rows.length()][];
            for (int r = 0; r < d.length; r++) {
                JSONArray row = rows.getJSONArray(r);
                d[r] = new String[row.length()];
                for (int c = 0; c < d[r].length; c++) d[r][c] = row.getString(c);
            }
            return d;
        } catch (JSONException e) {
            return null;
        }
    }

    private static String literal(String[][] d) {
        StringBuilder s = new StringBuilder("[");
        for (int r = 0; r < d.length; r++) {
            if (r > 0) s.append(';');
            for (int c = 0; c < d[r].length; c++) {
                if (c > 0) s.append(',');
                s.append(d[r][c].isEmpty() ? "0" : d[r][c]);
            }
        }
        return s.append(']').toString();
    }

    private Matrix storedMatrix(int index) {
        String[][] d = storedCells(index);
        if (d == null) return null;
        try {
            Engine.Env env = new Engine.Env(1000);
            env.degrees = degrees;
            return (Matrix) Engine.evaluate(literal(d), env);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private void storeMatrix(int index, String[][] values) {
        JSONArray rows = new JSONArray();
        for (String[] line : values) {
            JSONArray row = new JSONArray();
            for (String v : line) row.put(v);
            rows.put(row);
        }
        prefs.edit().putString("matrix" + NAMES[index], rows.toString()).apply();
        matrices[index] = storedMatrix(index);
    }

    private void openEditor(int index) {
        readCursor();
        editing = index;
        cell = 0;
        String[][] d = storedCells(index);
        editRows = d == null ? 2 : d.length;
        editCols = d == null ? 2 : d[0].length;
        for (int r = 0; r < Matrix.MAX; r++) {
            for (int c = 0; c < Matrix.MAX; c++) {
                cells[r][c] = d != null && r < d.length && c < d[r].length ? d[r][c] : "";
            }
        }
        showMode();
    }

    private void closeEditor() {
        editing = -1;
        showMode();
    }

    private void buildEditor() {
        LinearLayout title = row();
        title.addView(text("Matrix " + NAMES[editing], 18, palette.text),
                new LinearLayout.LayoutParams(0, WRAP, 1));
        TextView remove = toggle("Remove", "Remove this matrix");
        remove.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                haptics.tick();
                prefs.edit().remove("matrix" + NAMES[editing]).apply();
                matrices[editing] = null;
                closeEditor();
            }
        });
        title.addView(remove);
        TextView cancel = toggle("Cancel", "Cancel editing");
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                haptics.tick();
                closeEditor();
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(WRAP, WRAP);
        lp.leftMargin = dp(8);
        title.addView(cancel, lp);
        display.addView(title, new LinearLayout.LayoutParams(MATCH, WRAP));

        LinearLayout sizes = row();
        sizes.addView(stepper("Rows", true), new LinearLayout.LayoutParams(0, WRAP, 1));
        sizes.addView(stepper("Columns", false), new LinearLayout.LayoutParams(0, WRAP, 1));
        display.addView(sizes, new LinearLayout.LayoutParams(MATCH, WRAP));

        LinearLayout table = new LinearLayout(this);
        table.setOrientation(LinearLayout.VERTICAL);
        cellViews = new TextView[editRows * editCols];
        for (int r = 0; r < editRows; r++) {
            LinearLayout line = row();
            for (int c = 0; c < editCols; c++) {
                final int index = r * editCols + c;
                TextView t = text("", 18, palette.text);
                t.setGravity(Gravity.CENTER);
                t.setSingleLine(true);
                t.setMinWidth(dp(72));
                t.setPadding(dp(6), dp(8), dp(6), dp(8));
                t.setContentDescription("Row " + (r + 1) + " column " + (c + 1));
                t.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        haptics.tick();
                        cell = index;
                        updateCells();
                    }
                });
                cellViews[index] = t;
                LinearLayout.LayoutParams m = new LinearLayout.LayoutParams(WRAP, WRAP);
                m.setMargins(dp(2), dp(2), dp(2), dp(2));
                line.addView(t, m);
            }
            table.addView(line);
        }
        HorizontalScrollView sideways = new HorizontalScrollView(this);
        sideways.addView(table);
        ScrollView down = new ScrollView(this);
        down.addView(sideways);
        display.addView(down, new LinearLayout.LayoutParams(MATCH, 0, 1));
        updateCells();
    }

    private LinearLayout stepper(String label, final boolean rows) {
        LinearLayout box = row();
        box.addView(text(label, 14, palette.muted));
        for (int i = 0; i < 2; i++) {
            final int step = i == 0 ? -1 : 1;
            TextView b = toggle(i == 0 ? "−" : "+", (i == 0 ? "Fewer " : "More ") + label);
            b.setTextSize(18);
            b.setMinWidth(dp(36));
            b.setGravity(Gravity.CENTER);
            b.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    haptics.tick();
                    int value = Math.max(1, Math.min(Matrix.MAX, (rows ? editRows : editCols) + step));
                    if (rows) editRows = value;
                    else editCols = value;
                    cell = 0;
                    showMode();
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(WRAP, WRAP);
            lp.setMargins(dp(8), dp(4), 0, dp(4));
            box.addView(b, lp);
            if (i == 0) {
                TextView n = text(String.valueOf(rows ? editRows : editCols), 18, palette.text);
                LinearLayout.LayoutParams m = new LinearLayout.LayoutParams(WRAP, WRAP);
                m.leftMargin = dp(8);
                box.addView(n, m);
            }
        }
        return box;
    }

    private void updateCells() {
        for (int i = 0; i < cellViews.length; i++) {
            String v = cells[i / editCols][i % editCols];
            cellViews[i].setText(v.isEmpty() ? "0" : v);
            cellViews[i].setTextColor(i == cell ? palette.onAccent : v.isEmpty() ? palette.muted : palette.text);
            cellViews[i].setBackground(rounded(i == cell ? palette.accent : palette.number, 8));
        }
        cellViews[cell].requestRectangleOnScreen(new android.graphics.Rect(0, 0,
                cellViews[cell].getWidth(), cellViews[cell].getHeight()));
    }

    private void editorKey(String token) {
        int r = cell / editCols, c = cell % editCols, count = editRows * editCols;
        if (token.equals(Keypads.NEXT)) {
            cell = (cell + 1) % count;
        } else if (token.equals(Keypads.PREVIOUS)) {
            cell = (cell + count - 1) % count;
        } else if (token.equals(Keypads.DONE)) {
            finishMatrix();
            return;
        } else {
            Editor.State state = new Editor.State(cells[r][c], cells[r][c].length());
            if (token.equals(Keypads.CLEAR)) state = new Editor.State("", 0);
            else if (token.equals(Keypads.DELETE)) state = Editor.backspace(state);
            else if (token.equals(Keypads.SIGN)) state = Editor.toggleSign(state);
            else state = Editor.insert(state, token);
            cells[r][c] = state.text;
        }
        updateCells();
    }

    private void finishMatrix() {
        String[][] values = new String[editRows][editCols];
        for (int r = 0; r < editRows; r++) {
            for (int c = 0; c < editCols; c++) {
                values[r][c] = cells[r][c];
                if (values[r][c].isEmpty()) continue;
                try {
                    Engine.Env env = new Engine.Env(1000);
                    env.degrees = degrees;
                    if (!(Engine.evaluate(values[r][c], env) instanceof Num)) {
                        throw new CalcException("Cells must be numbers");
                    }
                } catch (CalcException e) {
                    haptics.error();
                    cell = r * editCols + c;
                    updateCells();
                    Toast.makeText(this, "Row " + (r + 1) + ", column " + (c + 1) + ": "
                            + e.getMessage(), Toast.LENGTH_SHORT).show();
                    return;
                }
            }
        }
        storeMatrix(editing, values);
        closeEditor();
    }

    private boolean isTool() {
        return category >= Units.ALL.length;
    }

    private String categoryName(int i) {
        return i < Units.ALL.length ? Units.ALL[i].name : TOOLS[i - Units.ALL.length];
    }

    private void buildConverter() {
        TextView picker = chip(categoryName(category) + "  ▾");
        picker.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { pickCategory(); }
        });
        display.addView(picker, new LinearLayout.LayoutParams(WRAP, WRAP));

        ScrollView scroll = new ScrollView(this);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list);
        display.addView(scroll, new LinearLayout.LayoutParams(MATCH, 0, 1));

        String[] labels = isTool() ? TOOL_FIELDS[category - Units.ALL.length]
                : new String[] {Units.ALL[category].units[fromUnit]};
        field = Math.min(field, labels.length - 1);
        for (int i = 0; i < labels.length; i++) {
            final int index = i;
            TextView label = isTool() ? text(labels[i], 13, palette.muted) : chip(labels[i] + "  ▾");
            if (!isTool()) {
                label.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { pickUnit(true); }
                });
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(WRAP, WRAP);
            lp.topMargin = dp(8);
            list.addView(label, lp);

            fieldViews[i] = text("", isTool() ? 24 : 34, palette.text);
            fieldViews[i].setGravity(Gravity.END);
            fieldViews[i].setPadding(dp(8), dp(2), dp(8), dp(2));
            fieldViews[i].setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    haptics.tick();
                    field = index;
                    updateConverter();
                }
            });
            list.addView(fieldViews[i], new LinearLayout.LayoutParams(MATCH, WRAP));
        }

        if (!isTool()) {
            TextView swap = chip("⇅  Swap");
            swap.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    haptics.tick();
                    swapUnits();
                }
            });
            list.addView(swap, new LinearLayout.LayoutParams(WRAP, WRAP));
            TextView to = chip(Units.ALL[category].units[toUnit] + "  ▾");
            to.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { pickUnit(false); }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(WRAP, WRAP);
            lp.topMargin = dp(8);
            list.addView(to, lp);
        }
        output = text("", isTool() ? 22 : 34, palette.accentText);
        output.setGravity(Gravity.END);
        output.setPadding(dp(8), dp(6), dp(8), dp(6));
        output.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { copy(output.getText().toString()); }
        });
        list.addView(output, new LinearLayout.LayoutParams(MATCH, WRAP));
        if (!isTool()) {
            TextView keep = chip("Save to history");
            keep.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { saveConversion(); }
            });
            list.addView(keep, new LinearLayout.LayoutParams(WRAP, WRAP));
        }
        updateConverter();
    }

    // ---------------------------------------------------------------- input

    @Override
    public void onKey(String token) {
        if (editing >= 0) editorKey(token);
        else if (mode == CONVERT) converterKey(token);
        else calculatorKey(token);
    }

    private void readCursor() {
        if (expression != null) {
            expressionText = expression.getText().toString();
            cursor = Math.max(0, expression.getSelectionEnd());
        }
    }

    private void calculatorKey(String token) {
        if (expression == null) return;
        readCursor();
        if (token.startsWith(Keypads.EDIT)) {
            openEditor(Integer.parseInt(token.substring(Keypads.EDIT.length())));
            return;
        }
        // Tapping an empty matrix name opens its editor.
        for (int i = 0; i < NAMES.length; i++) {
            if (mode == MATRIX && token.equals(NAMES[i]) && matrices[i] == null) {
                openEditor(i);
                return;
            }
        }
        int start = Math.max(0, expression.getSelectionStart());
        int low = Math.min(start, cursor), high = Math.max(start, cursor);

        if (token.equals(Keypads.EQUALS)) {
            equalsPressed();
            return;
        }
        Editor.State state;
        boolean atEnd = high == expressionText.length();
        if (token.equals(Keypads.CLEAR)) {
            state = new Editor.State("", 0);
            resultText = "";
        } else if (low != high) {
            state = new Editor.State(expressionText.substring(0, low) + expressionText.substring(high), low);
            if (token.equals(Keypads.SIGN)) state = Editor.toggleSign(state);
            else if (!token.equals(Keypads.DELETE)) state = Editor.insert(state, token);
        } else if (token.equals(Keypads.DELETE)) {
            state = Editor.backspace(new Editor.State(expressionText, cursor));
        } else if (token.equals(Keypads.SIGN)) {
            state = Editor.toggleSign(new Editor.State(expressionText, cursor));
        } else {
            Editor.State from = new Editor.State(expressionText, cursor);
            if (justEvaluated && atEnd) {
                boolean continues = Editor.continuesResult(token);
                // After a matrix, an operator carries on from Ans; after a number, from the number.
                if (shown instanceof Matrix && continues) from = new Editor.State("Ans", 3);
                else if (shown instanceof Formula && continues) {
                    String whole = Editor.close(expressionText);
                    from = new Editor.State(whole, whole.length());
                }
                else if (!continues) {
                    from = new Editor.State("", 0);
                    resultText = "";
                }
            }
            state = Editor.insert(from, token);
        }
        justEvaluated = false;
        setExpression(state.text, state.cursor);
    }

    private void setExpression(String text, int position) {
        cursor = position;
        expression.setText(text);
        expression.setSelection(Math.min(position, expression.length()));
        // The guide depends on where the cursor is, which is only now in place.
        if (hint != null) hint.setText(Editor.hint(text, position));
    }

    /** Lets a calculation continue from the unrounded value of the previous result. */
    private String exact(String text) {
        if (resultText.isEmpty() || !text.startsWith(resultText)) return text;
        if (text.length() > resultText.length()) {
            char next = text.charAt(resultText.length());
            if (Character.isDigit(next) || next == '.' || next == 'E') return text;
        }
        return "Ans" + text.substring(resultText.length());
    }

    private Engine.Env environment(long millis) {
        Engine.Env env = new Engine.Env(millis);
        env.degrees = degrees;
        env.ans = ans;
        System.arraycopy(matrices, 0, env.matrices, 0, matrices.length);
        return env;
    }

    /** Forgets any calculation still going on; its result will not be shown. */
    private void abandon() {
        generation++;
        if (running != null) running.cancel();
        running = null;
        if (waiting != null) main.removeCallbacks(waiting);
        waiting = null;
    }

    private interface Done {
        /** value is null when message says why there is none. */
        void with(Object value, String message);
    }

    /**
     * Works out the text on the worker thread and hands the answer to done on the screen thread,
     * unless something newer has been asked for by then.
     */
    private void calculate(final String text, long millis, long quick, final Done done) {
        final Engine.Env env = environment(millis);
        final int asked = generation;
        running = env;
        final FutureTask<Object> task = new FutureTask<>(new java.util.concurrent.Callable<Object>() {
            @Override public Object call() {
                return Engine.evaluate(text, env);
            }
        });
        final Runnable deliver = new Runnable() {
            @Override public void run() {
                if (asked != generation) return;
                running = null;
                try {
                    done.with(task.get(), null);
                } catch (ExecutionException e) {
                    Throwable cause = e.getCause();
                    done.with(null, cause instanceof CalcException ? cause.getMessage()
                            : "Can't work that out");
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
        };
        final boolean[] inline = {quick > 0};   // true: delivered here, not posted
        worker.execute(new Runnable() {
            @Override public void run() {
                task.run();
                synchronized (inline) {
                    if (!inline[0]) main.post(deliver);
                }
            }
        });
        if (quick <= 0) return;
        try {
            task.get(quick, TimeUnit.MILLISECONDS);
        } catch (ExecutionException e) {
            // reported by deliver
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (TimeoutException e) {
            synchronized (inline) {
                inline[0] = false;
                if (!task.isDone()) {
                    showWorking();
                    return;
                }
            }
        }
        deliver.run();
    }

    private void showWorking() {
        showResult(null, false);
        preview.setText("Working…");
    }

    private void equalsPressed() {
        if (expressionText.isEmpty()) return;
        abandon();
        final String typed = expressionText;
        calculate(exact(typed), EQUALS_MILLIS, QUICK_MILLIS, new Done() {
            @Override public void with(Object value, String message) {
                if (value == null) showError(message);
                else finish(typed, value);
            }
        });
    }

    private void finish(String typed, Object value) {
        shown = value;
        if (value instanceof Num) {
            Num n = (Num) value;
            // Brackets keep "2i" or "3+4i" together when an operator follows.
            String result = n.isReal() ? n.text(15) : "(" + n.text(15) + ")";
            ans = n;
            resultText = result;
            justEvaluated = true;
            setExpression(result, result.length());
            abandon();   // setting the text asked for a preview, which would cover the answer
            shown = value;
            if (polar && !n.isReal()) showResult(n, true);
            else showResult(null, true);
            if (!typed.equals(result)) addHistory(typed, result, "n");
        } else {
            if (value instanceof Matrix) ans = value;
            resultText = "";
            justEvaluated = true;
            showResult(value, true);
            addHistory(typed, value.toString(), value instanceof Matrix ? "m" : "f");
        }
    }

    private void updatePreview() {
        if (preview == null) return;
        String help = Editor.hint(expressionText, expression == null ? expressionText.length()
                : Math.max(0, expression.getSelectionEnd()));
        hint.setText(help);
        abandon();
        shown = null;
        if (expressionText.isEmpty()) {
            showResult(null, false);
            return;
        }
        // Until the new answer is ready, the last one stays on screen.
        final String typed = expressionText;
        saveAs.setVisibility(View.GONE);
        preview.setTextColor(palette.muted);
        waiting = new Runnable() {
            @Override public void run() {
                waiting = null;
                calculate(exact(typed), PREVIEW_MILLIS, 0, new Done() {
                    @Override public void with(Object result, String message) {
                        // Half typed: say nothing until "=" is pressed.
                        if (result instanceof Num) {
                            Num n = (Num) result;
                            boolean same = typed.equals(n.text(15))
                                    || typed.equals("(" + n.text(15) + ")");
                            if (same && !(polar && !n.isReal())) result = null;
                        }
                        showResult(result, false);
                    }
                });
            }
        };
        main.postDelayed(waiting, PREVIEW_DELAY);
    }

    private void converterKey(String token) {
        Editor.State state = new Editor.State(fields[field], fields[field].length());
        if (token.equals(Keypads.NEXT)) {
            if (isTool()) {
                field = (field + 1) % TOOL_FIELDS[category - Units.ALL.length].length;
                updateConverter();
            } else {
                swapUnits();
            }
            return;
        }
        if (token.equals(Keypads.CLEAR)) state = new Editor.State("", 0);
        else if (token.equals(Keypads.DELETE)) state = Editor.backspace(state);
        else if (token.equals(Keypads.SIGN)) state = Editor.toggleSign(state);
        else if (state.text.length() < 18) state = Editor.insert(state, token);
        fields[field] = state.text;
        updateConverter();
    }

    private void saveConversion() {
        if (fieldValue(0) == null) {
            haptics.error();
            return;
        }
        haptics.tick();
        Units.Category c = Units.ALL[category];
        addHistory(fields[0] + " " + c.units[fromUnit], output.getText() + " " + c.units[toUnit], "c");
        Toast.makeText(this, "Saved", Toast.LENGTH_SHORT).show();
    }

    private BigDecimal fieldValue(int i) {
        if (fields[i].isEmpty()) return null;
        try {
            Object v = Engine.evaluate(fields[i], new Engine.Env(PREVIEW_MILLIS));
            return v instanceof Num ? ((Num) v).re : null;
        } catch (CalcException e) {
            return null;
        }
    }

    private void updateConverter() {
        if (output == null) return;
        int count = isTool() ? TOOL_FIELDS[category - Units.ALL.length].length : 1;
        for (int i = 0; i < count; i++) {
            fieldViews[i].setText(fields[i].isEmpty() ? "0" : fields[i]);
            fieldViews[i].setTextColor(fields[i].isEmpty() ? palette.muted : palette.text);
            fieldViews[i].setBackground(i == field && count > 1 ? rounded(palette.number, 10) : null);
        }
        output.setText(isTool() ? toolResult(category - Units.ALL.length) : unitResult());
    }

    private String unitResult() {
        BigDecimal v = fieldValue(0);
        if (v == null) return "—";
        double r = Units.convert(Units.ALL[category], v.doubleValue(), fromUnit, toUnit);
        return number(r, 12);
    }

    private static String number(double d, int digits) {
        if (Double.isNaN(d) || Double.isInfinite(d)) return "—";
        return Num.format(new BigDecimal(d).round(new MathContext(digits)));
    }

    private String toolResult(int tool) {
        double[] x = new double[4];
        for (int i = 0; i < TOOL_FIELDS[tool].length; i++) {
            BigDecimal v = fieldValue(i);
            if (v == null) return "Fill in every field";
            x[i] = v.doubleValue();
        }
        if (tool == 0) {
            if (x[0] <= 0 || x[1] <= 0) return "Enter values above zero";
            double bmi = x[0] / Math.pow(x[1] / 100, 2);
            String band = bmi < 18.5 ? "Underweight" : bmi < 25 ? "Healthy range"
                    : bmi < 30 ? "Overweight" : "Obesity";
            return "BMI " + number(Math.round(bmi * 10) / 10.0, 12) + "\n" + band + " (adults)";
        }
        if (tool == 1) {
            double saved = x[0] * x[1] / 100;
            return "You pay " + money(x[0] - saved) + "\nYou save " + money(saved);
        }
        if (x[1] <= 0 || x[3] <= 0) return "Amounts must be above zero";
        double a = x[0] / x[1], b = x[2] / x[3];
        String best = Math.abs(a - b) <= 1e-9 * Math.max(Math.abs(a), Math.abs(b)) ? "Same price"
                : a < b ? "A is cheaper" : "B is cheaper";
        return "A: " + number(a, 4) + " per unit\nB: " + number(b, 4) + " per unit\n" + best;
    }

    private static String money(double d) {
        return new BigDecimal(d).setScale(2, java.math.RoundingMode.HALF_UP).toPlainString();
    }

    private void swapUnits() {
        if (isTool()) return;
        int t = fromUnit;
        fromUnit = toUnit;
        toUnit = t;
        showMode();
    }

    private void pickCategory() {
        haptics.tick();
        String[] names = new String[Units.ALL.length + TOOLS.length];
        for (int i = 0; i < names.length; i++) names[i] = categoryName(i);
        new AlertDialog.Builder(this).setTitle("Convert")
                .setItems(names, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) {
                        haptics.tick();
                        category = which;
                        field = 0;
                        for (int i = 0; i < fields.length; i++) fields[i] = "";
                        if (!isTool()) {
                            fromUnit = Units.ALL[which].from;
                            toUnit = Units.ALL[which].to;
                        }
                        showMode();
                    }
                }).show();
    }

    private void pickUnit(final boolean source) {
        haptics.tick();
        new AlertDialog.Builder(this).setTitle(source ? "From" : "To")
                .setItems(Units.ALL[category].units, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) {
                        haptics.tick();
                        if (source) fromUnit = which;
                        else toUnit = which;
                        showMode();
                    }
                }).show();
    }

    // ---------------------------------------------------------------- history

    private JSONArray history() {
        try {
            return new JSONArray(prefs.getString("history", "[]"));
        } catch (JSONException e) {
            return new JSONArray();
        }
    }

    /** type: n number, m matrix, f formula, c conversion. */
    private void addHistory(String question, String answer, String type) {
        try {
            JSONArray old = history(), next = new JSONArray();
            next.put(new JSONObject().put("q", question).put("a", answer).put("t", type));
            for (int i = 0; i < old.length() && next.length() < 100; i++) next.put(old.get(i));
            prefs.edit().putString("history", next.toString()).apply();
        } catch (JSONException e) {
            Toast.makeText(this, "Couldn't save to history", Toast.LENGTH_SHORT).show();
        }
    }

    private void showHistory() {
        haptics.tick();
        final JSONArray items = history();
        final String[] lines = new String[items.length()];
        for (int i = 0; i < lines.length; i++) {
            JSONObject o = items.optJSONObject(i);
            lines[i] = o.optString("q") + "\n= " + o.optString("a");
        }
        AlertDialog.Builder builder = new AlertDialog.Builder(this).setTitle("History")
                .setNegativeButton("Close", null);
        if (lines.length == 0) {
            builder.setMessage("Nothing yet. Results appear here when you press =.").show();
            return;
        }
        builder.setItems(lines, new DialogInterface.OnClickListener() {
            @Override public void onClick(DialogInterface d, int which) {
                haptics.tick();
                JSONObject o = items.optJSONObject(which);
                String type = o.optString("t", o.optBoolean("c") ? "c" : "n");
                if (type.equals("c") || mode == CONVERT || editing >= 0) {
                    copy(o.optString("a"));
                    return;
                }
                readCursor();
                // A formula can't be typed back, so it brings back the question instead.
                String value = o.optString(type.equals("f") ? "q" : "a");
                if (value.startsWith("-")) value = "(" + value + ")";
                String left = justEvaluated ? "" : expressionText.substring(0, cursor);
                String right = justEvaluated ? "" : expressionText.substring(cursor);
                // Keep two numbers from running together.
                if (!left.isEmpty()) {
                    char last = left.charAt(left.length() - 1);
                    if (Character.isDigit(last) || last == '.') left += "\u00d7";
                }
                justEvaluated = false;
                setExpression(left + value + right, left.length() + value.length());
            }
        });
        builder.setNeutralButton("Clear", new DialogInterface.OnClickListener() {
            @Override public void onClick(DialogInterface d, int which) {
                haptics.tick();
                prefs.edit().remove("history").apply();
            }
        });
        AlertDialog dialog = builder.create();
        dialog.show();
        dialog.getListView().setOnItemLongClickListener(new AdapterView.OnItemLongClickListener() {
            @Override public boolean onItemLongClick(AdapterView<?> parent, View view, int which, long id) {
                haptics.tick();
                copy(items.optJSONObject(which).optString("a"));
                return true;
            }
        });
    }

    private void copy(String value) {
        if (value.isEmpty() || value.equals("—")) return;
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        clipboard.setPrimaryClip(ClipData.newPlainText("result", value));
        haptics.tick();
        Toast.makeText(this, "Copied", Toast.LENGTH_SHORT).show();
    }

    // ---------------------------------------------------------------- settings

    private interface Choice {
        void pick(int index);
    }

    private void showSettings() {
        haptics.tick();
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(8), dp(20), dp(8));
        ScrollView scroll = new ScrollView(this);
        scroll.addView(box);
        final AlertDialog dialog = new AlertDialog.Builder(this).setTitle("Settings")
                .setView(scroll).setPositiveButton("Done", null).create();

        segmented(box, haptics.available() ? "Haptic strength" : "Haptics (no vibrator found)",
                new String[] {"Off", "Light", "Medium", "Strong"}, haptics.level, new Choice() {
                    @Override public void pick(int i) {
                        haptics.level = i;
                        prefs.edit().putInt("haptic", i).apply();
                        haptics.tap();
                    }
                });
        segmented(box, "Flick distance", new String[] {"Short", "Medium", "Long"}, flickChoice, new Choice() {
            @Override public void pick(int i) {
                haptics.tick();
                flickChoice = i;
                prefs.edit().putInt("flick", i).apply();
                readCursor();
                showMode();
            }
        });
        segmented(box, "Theme", new String[] {"System", "Light", "Dark", "Black"}, themeChoice, new Choice() {
            @Override public void pick(int i) {
                haptics.tick();
                if (i == themeChoice) return;
                themeChoice = i;
                prefs.edit().putInt("theme", i).apply();
                dialog.dismiss();
                recreate();
            }
        });
        dialog.show();
    }

    private void segmented(LinearLayout parent, String title, String[] options, int selected,
                           final Choice choice) {
        TextView heading = text(title, 14, palette.muted);
        heading.setPadding(0, dp(12), 0, dp(6));
        parent.addView(heading);
        LinearLayout r = row();
        final TextView[] cells = new TextView[options.length];
        for (int i = 0; i < options.length; i++) {
            final int index = i;
            cells[i] = text(options[i], 14, i == selected ? palette.onAccent : palette.text);
            cells[i].setGravity(Gravity.CENTER);
            cells[i].setSingleLine(true);
            cells[i].setBackground(rounded(i == selected ? palette.accent : palette.number, 10));
            cells[i].setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    for (int j = 0; j < cells.length; j++) {
                        cells[j].setTextColor(j == index ? palette.onAccent : palette.text);
                        cells[j].setBackground(rounded(j == index ? palette.accent : palette.number, 10));
                    }
                    choice.pick(index);
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(42), 1);
            lp.setMargins(dp(2), 0, dp(2), 0);
            r.addView(cells[i], lp);
        }
        parent.addView(r);
    }

    // ---------------------------------------------------------------- helpers

    private int dp(float value) {
        return Math.round(value * density);
    }

    private LinearLayout row() {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        // Keys are of equal height; baseline alignment would shift them.
        r.setBaselineAligned(false);
        return r;
    }

    private TextView text(String value, float size, int color) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(color);
        return t;
    }

    private TextView chip(String value) {
        TextView t = text(value, 14, palette.accentText);
        t.setPadding(dp(12), dp(8), dp(12), dp(8));
        t.setBackground(rounded(palette.number, 10));
        return t;
    }

    private GradientDrawable rounded(int color, float radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(radius * density);
        return d;
    }

    private ImageView icon(int drawable, String label, View.OnClickListener click) {
        ImageView v = new ImageView(this);
        v.setImageResource(drawable);
        v.setColorFilter(palette.text);
        v.setContentDescription(label);
        v.setPadding(dp(9), dp(9), dp(9), dp(9));
        v.setOnClickListener(click);
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(42), dp(42)));
        return v;
    }
}
