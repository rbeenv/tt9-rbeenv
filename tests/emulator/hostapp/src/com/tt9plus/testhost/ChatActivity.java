package com.tt9plus.testhost;

import android.app.Activity;
import android.os.Bundle;
import android.os.LocaleList;
import android.os.SystemClock;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.inputmethod.BaseInputConnection;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.TextView;

import java.util.ArrayList;

/** A chat-like screen: a message box, a second field and a "send" button that clears the message. */
public class ChatActivity extends Activity {
	static volatile ChatActivity current;
	static int instances = 0;
	/** {uptimeMillis, text, start and end of the underlined part} of every change in the message box; main thread only */
	static final ArrayList<Object[]> changes = new ArrayList<>();

	EditText input;
	EditText second;

	@Override
	protected void onCreate(Bundle state) {
		super.onCreate(state);
		setContentView(R.layout.chat);
		input = findViewById(R.id.input);
		second = findViewById(R.id.second);
		TextView messages = findViewById(R.id.messages);

		findViewById(R.id.send).setOnClickListener(v -> {
			messages.append("\n" + input.getText());
			input.setText("");
		});

		// some apps tell the keyboard which language they expect
		String locale = getIntent().getStringExtra("locale");
		if (locale != null) {
			input.setImeHintLocales(LocaleList.forLanguageTags(locale));
		}

		if (state == null) {
			String text = getIntent().getStringExtra("text");
			String text2 = getIntent().getStringExtra("text2");
			if (text != null) {
				input.setText(text);
				input.setSelection(input.length());
			}
			if (text2 != null) {
				second.setText(text2);
				second.setSelection(second.length());
			}
		}

		input.addTextChangedListener(new TextWatcher() {
			@Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
			@Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
			@Override public void afterTextChanged(Editable s) {
				changes.add(new Object[] {
					SystemClock.uptimeMillis(), s.toString(),
					BaseInputConnection.getComposingSpanStart(s), BaseInputConnection.getComposingSpanEnd(s)
				});
			}
		});

		focus("second".equals(getIntent().getStringExtra("field")) ? second : input);
		instances++;
		current = this;
	}

	void focus(EditText field) {
		field.requestFocus();
		showKeyboard(field, 15);
	}

	/** Until the window has the focus (it takes a while after a rotation), Android ignores the request. */
	private void showKeyboard(EditText field, int attempts) {
		field.postDelayed(() -> {
			boolean accepted = getSystemService(InputMethodManager.class).showSoftInput(field, 0);
			if (!accepted && attempts > 1 && field.isFocused() && !isDestroyed()) {
				showKeyboard(field, attempts - 1);
			}
		}, 200);
	}
}
