package com.pocketforge.ide.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.Editable;
import android.text.InputType;
import android.text.Layout;
import android.text.TextPaint;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Plain-EditText code editor: line numbers, current line highlight, auto indent,
 * bracket/quote completion, tab = 4 spaces, simple undo and syntax colouring.
 */
public class CodeEditText extends androidx.appcompat.widget.AppCompatEditText {

    private final Paint gutterPaint = new Paint();
    private final TextPaint numberPaint = new TextPaint();
    private final Paint linePaint = new Paint();
    private final Handler handler = new Handler(Looper.getMainLooper());

    private final Deque<String> undoStack = new ArrayDeque<String>();
    private String lastSnapshot = "";
    private long lastSnapshotAt;

    private boolean showLineNumbers = true;
    private boolean autoIndent = true;
    private boolean autoClose = true;
    private boolean internalEdit;
    private boolean ready;
    private int gutterWidth;
    private int gutterPad;
    private SyntaxHighlighter.Lang lang = SyntaxHighlighter.Lang.JAVA;

    private final Runnable highlighter = new Runnable() {
        @Override
        public void run() {
            Editable e = getText();
            if (e != null) {
                SyntaxHighlighter.highlight(e, lang);
            }
        }
    };

    public CodeEditText(Context c) {
        this(c, null);
    }

    public CodeEditText(Context c, AttributeSet attrs) {
        super(c, attrs);
        init();
    }

    private void init() {
        setTypeface(Typeface.MONOSPACE);
        setGravity(Gravity.TOP | Gravity.START);
        setBackgroundColor(0xFF0B0E13);
        setTextColor(0xFFE6EDF3);
        setHintTextColor(0xFF4A5563);
        setHighlightColor(0xFF2B4C73);
        setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        setRawInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_FULLSCREEN
                | android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        setHorizontallyScrolling(true);
        setVerticalScrollBarEnabled(true);
        setOverScrollMode(OVER_SCROLL_NEVER);
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        setLineSpacing(0, 1.15f);
        if (android.os.Build.VERSION.SDK_INT >= 26) {
            setImportantForAutofill(IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
        }
        gutterPaint.setColor(0xFF0F1520);
        numberPaint.setColor(0xFF4E5C6B);
        numberPaint.setTextSize(getTextSize());
        numberPaint.setTypeface(Typeface.MONOSPACE);
        numberPaint.setTextAlign(Paint.Align.RIGHT);
        numberPaint.setAntiAlias(true);
        linePaint.setColor(0x18131B26);
        gutterPad = dp(8);
        ready = true;
    }

    private int dp(float v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    public void configure(int fontSizeSp, boolean lineNumbers, boolean autoIndentOn, SyntaxHighlighter.Lang lang) {
        this.showLineNumbers = lineNumbers;
        this.autoIndent = autoIndentOn;
        this.lang = lang;
        setTextSize(TypedValue.COMPLEX_UNIT_SP, fontSizeSp);
        numberPaint.setTextSize(getTextSize() * 0.86f);
        updateMetrics();
        scheduleHighlight();
    }

    public void setLanguage(SyntaxHighlighter.Lang lang) {
        this.lang = lang;
        scheduleHighlight();
    }

    private void updateMetrics() {
        if (!ready) {
            return;
        }
        int digits = 2;
        Layout layout = getLayout();
        if (layout != null) {
            digits = Math.max(2, String.valueOf(layout.getLineCount()).length());
        }
        CharSequence text = getText();
        if (text != null) {
            int lines = 1;
            for (int i = 0; i < Math.min(text.length(), 200000); i++) {
                if (text.charAt(i) == '\n') {
                    lines++;
                }
            }
            digits = Math.max(digits, String.valueOf(lines).length());
        }
        gutterWidth = showLineNumbers
                ? gutterPad + (int) numberPaint.measureText("0000000000".substring(0, digits)) + gutterPad
                : gutterPad;
        setPadding(gutterWidth + gutterPad / 2, dp(8), dp(12), dp(24));
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        updateMetrics();
    }

    @Override
    public void onTextChanged(CharSequence s, int start, int before, int count) {
        super.onTextChanged(s, start, before, count);
        if (!internalEdit && count == 1 && before == 0 && start < s.length()) {
            char c = s.charAt(start);
            if (c == '\n' && autoIndent) {
                applyAutoIndent(s, start);
            } else if (autoClose && "([{\"'".indexOf(c) >= 0) {
                applyAutoClose(s, start, c);
            }
        }
        snapshotForUndo(s);
        scheduleHighlight();
        if (showLineNumbers) {
            updateMetrics();
        }
    }

    private void applyAutoIndent(CharSequence s, int pos) {
        int lineStart = pos - 1;
        while (lineStart > 0 && s.charAt(lineStart - 1) != '\n') {
            lineStart--;
        }
        int lineEnd = lineStart;
        StringBuilder indent = new StringBuilder();
        while (lineEnd < pos && (s.charAt(lineEnd) == ' ' || s.charAt(lineEnd) == '\t')) {
            indent.append(' ');
            lineEnd++;
        }
        String prev = s.subSequence(lineStart, pos).toString().trim();
        if (prev.endsWith("{")) {
            indent.append("    ");
        }
        if (indent.length() == 0) {
            return;
        }
        internalEdit = true;
        try {
            getText().insert(pos + 1, indent.toString());
            setSelection(pos + 1 + indent.length());
        } finally {
            internalEdit = false;
        }
    }

    private void applyAutoClose(CharSequence s, int pos, char open) {
        char close = open == '(' ? ')' : open == '[' ? ']' : open == '{' ? '}' : open;
        boolean already = pos + 1 < s.length() && s.charAt(pos + 1) == close;
        internalEdit = true;
        try {
            if (already) {
                setSelection(pos + 2);
            } else {
                boolean nextIsWord = pos + 1 < s.length()
                        && Character.isLetterOrDigit(s.charAt(pos + 1));
                if (!nextIsWord) {
                    getText().insert(pos + 1, String.valueOf(close));
                    setSelection(pos + 1);
                }
            }
        } finally {
            internalEdit = false;
        }
    }

    private void snapshotForUndo(CharSequence s) {
        if (undoStack == null) {
            return;
        }
        long now = SystemClock.uptimeMillis();
        String current = s.toString();
        if (now - lastSnapshotAt > 900 && !TextUtils.equals(lastSnapshot, current)) {
            undoStack.addLast(lastSnapshot);
            while (undoStack.size() > 40) {
                undoStack.removeFirst();
            }
            lastSnapshotAt = now;
            lastSnapshot = current;
        } else if (undoStack.isEmpty()) {
            lastSnapshot = current;
        }
    }

    public boolean undo() {
        String prev = undoStack.pollLast();
        if (prev == null) {
            return false;
        }
        internalEdit = true;
        try {
            setText(prev);
            setSelection(prev.length());
            lastSnapshot = prev;
        } finally {
            internalEdit = false;
        }
        return true;
    }

    private void scheduleHighlight() {
        if (handler == null) {
            return;
        }
        handler.removeCallbacks(highlighter);
        handler.postDelayed(highlighter, 130);
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_TAB) {
            int s = Math.max(0, getSelectionStart());
            int e = Math.max(0, getSelectionEnd());
            if (s != e) {
                return super.onKeyDown(keyCode, event);
            }
            internalEdit = true;
            try {
                getText().insert(s, "    ");
                setSelection(s + 4);
            } finally {
                internalEdit = false;
            }
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (!ready) {
            super.onDraw(canvas);
            return;
        }
        Layout layout = getLayout();
        int sx = getScrollX();
        int sy = getScrollY();
        if (layout != null) {
            int sel = getSelectionStart();
            if (sel < 0) {
                sel = 0;
            }
            int line = layout.getLineForOffset(Math.min(sel, layout.getText().length()));
            int top = layout.getLineTop(line) + getPaddingTop();
            int bottom = layout.getLineBottom(line) + getPaddingTop();
            canvas.drawRect(sx + gutterWidth, sy + top, sx + getWidth() + sx, sy + bottom, linePaint);
        }
        super.onDraw(canvas);

        if (!showLineNumbers || layout == null) {
            return;
        }
        canvas.drawRect(sx, sy, sx + gutterWidth, sy + getHeight(), gutterPaint);
        int firstLine = layout.getLineForVertical(Math.max(0, sy - getPaddingTop()));
        int lastLine = layout.getLineForVertical(sy + getHeight() - getPaddingTop());
        int pad = gutterWidth - gutterPad;
        for (int i = firstLine; i <= lastLine && i < layout.getLineCount(); i++) {
            int baseline = layout.getLineBaseline(i) + getPaddingTop();
            canvas.drawText(String.valueOf(i + 1), sx + pad, sy + baseline, numberPaint);
        }
    }

    @Override
    public void setText(CharSequence text, BufferType type) {
        super.setText(text, type);
        if (ready) {
            updateMetrics();
        }
    }
}
