package com.huanchengfly.tieba.post.ui.widgets.edittext.widget;

import androidx.annotation.NonNull;
import android.view.inputmethod.InputConnectionWrapper;
import android.view.inputmethod.InputConnection;
import android.view.inputmethod.EditorInfo;
import android.text.style.ReplacementSpan;
import android.text.Editable;
import android.content.Context;
import android.os.Bundle;
import android.os.Parcelable;
import android.util.AttributeSet;
import android.view.ActionMode;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;

import androidx.appcompat.widget.AppCompatEditText;
import androidx.core.widget.TextViewCompat;

import com.huanchengfly.tieba.post.R;
import com.huanchengfly.tieba.post.utils.Mentions;
import com.huanchengfly.tieba.post.ui.widgets.edittext.OperationManager;

public class UndoableEditText extends AppCompatEditText {
    private static final String KEY_SUPER = "KEY_SUPER";
    private static final String KEY_OPT = OperationManager.class.getCanonicalName();
    private final OperationManager mgr = new OperationManager(this);
    // No initial values: the constructor of the superclass already sets the text
    private boolean isChangedByApp;
    private boolean isMentionTyped;
    private Runnable onMentionTyped;

    public UndoableEditText(Context context) {
        super(context);
        init();
    }

    public UndoableEditText(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public UndoableEditText(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    public OperationManager getMgr() {
        return mgr;
    }

    public boolean canUndo() {
        return mgr.canUndo();
    }

    public boolean canRedo() {
        return mgr.canRedo();
    }

    public boolean undo() {
        isChangedByApp = true;
        boolean result = mgr.undo();
        isChangedByApp = false;
        return result;
    }

    public boolean redo() {
        isChangedByApp = true;
        boolean result = mgr.redo();
        isChangedByApp = false;
        return result;
    }

    public void setOnMentionTypedListener(Runnable listener) {
        onMentionTyped = listener;
    }

    /** The last thing that was typed is an @. */
    public boolean isMentionTyped() {
        return isMentionTyped;
    }

    /** Removes the typed @, as the chosen user brings their own. */
    public void removeTypedMention() {
        Editable text = getText();
        int end = getSelectionStart();
        if (isMentionTyped && text != null && end > 0 && end == getSelectionEnd()
                && Mentions.isAt(text.charAt(end - 1))) {
            text.delete(end - 1, end);
        }
        isMentionTyped = false;
    }

    @Override
    public void setText(CharSequence text, BufferType type) {
        isChangedByApp = true;
        super.setText(text, type);
        isChangedByApp = false;
    }

    @Override
    protected void onTextChanged(CharSequence text, int start, int before, int count) {
        super.onTextChanged(text, start, before, count);
        if (isChangedByApp) {
            isMentionTyped = false;
        } else if (Mentions.isTyped(text, start, before, count)) {
            isMentionTyped = true;
            // The keyboard is still in the middle of its change
            if (onMentionTyped != null) post(onMentionTyped);
        } else if (before != count) {
            // Keyboards may replace the text with itself when they finish a word
            isMentionTyped = false;
        }
    }

    private void init() {
        TextViewCompat.setCustomSelectionActionModeCallback(this, new ActionMode.Callback() {
            @Override
            public boolean onCreateActionMode(ActionMode mode, Menu menu) {
                MenuInflater menuInflater = mode.getMenuInflater();
                menuInflater.inflate(R.menu.menu_undoable_edit_text, menu);
                return true;
            }

            @Override
            public boolean onPrepareActionMode(ActionMode mode, Menu menu) {
                return false;
            }

            @Override
            public boolean onActionItemClicked(ActionMode mode, MenuItem item) {
                return false;
            }

            @Override
            public void onDestroyActionMode(ActionMode mode) {
            }
        });
        addTextChangedListener(mgr);
    }

    @Override
    public InputConnection onCreateInputConnection(@NonNull EditorInfo outAttrs) {
        InputConnection connection = super.onCreateInputConnection(outAttrs);
        if (connection == null) return null;
        return new InputConnectionWrapper(connection, false) {
            @Override
            public boolean deleteSurroundingText(int beforeLength, int afterLength) {
                return deleteReplacedText(beforeLength, afterLength)
                        || super.deleteSurroundingText(beforeLength, afterLength);
            }

            @Override
            public boolean deleteSurroundingTextInCodePoints(int beforeLength, int afterLength) {
                return deleteReplacedText(beforeLength, afterLength)
                        || super.deleteSurroundingTextInCodePoints(beforeLength, afterLength);
            }
        };
    }

    /**
     * Some keyboards delete a single character, which would leave half of an emoticon or of a
     * mentioned user behind.
     */
    private boolean deleteReplacedText(int beforeLength, int afterLength) {
        Editable text = getText();
        int end = getSelectionStart();
        if (beforeLength != 1 || afterLength != 0 || text == null || end <= 0
                || end != getSelectionEnd()) {
            return false;
        }
        int start = end;
        for (ReplacementSpan span : text.getSpans(end, end, ReplacementSpan.class)) {
            if (text.getSpanEnd(span) == end) start = Math.min(start, text.getSpanStart(span));
        }
        if (start == end) return false;
        text.delete(start, end);
        return true;
    }

    @Override
    public Parcelable onSaveInstanceState() {
        Bundle bundle = new Bundle();
        bundle.putParcelable(KEY_SUPER, super.onSaveInstanceState());
        bundle.putBundle(KEY_OPT, mgr.exportState());
        return bundle;
    }

    @Override
    public void onRestoreInstanceState(Parcelable state) {
        Bundle bundle = (Bundle) state;
        Parcelable superState = bundle.getParcelable(KEY_SUPER);

        mgr.disable();
        super.onRestoreInstanceState(superState);
        mgr.enable();

        mgr.importState(bundle.getBundle(KEY_OPT));
    }
}