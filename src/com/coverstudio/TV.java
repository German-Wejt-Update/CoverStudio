package com.coverstudio;

import android.content.Context;
import android.widget.TextView;

/** A text view that shows its text in the interface language. */
public class TV extends TextView {
    public TV(Context c) { super(c); }

    @Override
    public void setText(CharSequence text, BufferType type) { super.setText(L.t(text), type); }
}
