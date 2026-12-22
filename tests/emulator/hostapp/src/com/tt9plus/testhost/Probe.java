package com.tt9plus.testhost;

import android.accessibilityservice.AccessibilityServiceInfo;
import android.app.Instrumentation;
import android.app.UiAutomation;
import android.graphics.Rect;
import android.net.LocalServerSocket;
import android.net.LocalSocket;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.Log;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.WindowInsets;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;
import android.view.inputmethod.BaseInputConnection;
import android.widget.EditText;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * A long-running instrumentation the test driver talks to over "adb forward", with one JSON object
 * per line. Unlike "uiautomator dump" (2-3 s per call, waits for idle) it lists the nodes of all
 * windows, the keyboard included, in some milliseconds, and it injects touches at exact times.
 */
public class Probe extends Instrumentation {
	private static final String TAG = "tt9probe";
	private UiAutomation ui;

	@Override
	public void onCreate(Bundle arguments) {
		super.onCreate(arguments);
		start();
	}

	@Override
	public void onStart() {
		super.onStart();
		ui = getUiAutomation();
		AccessibilityServiceInfo info = ui.getServiceInfo();
		info.flags |= AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
			| AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS
			| AccessibilityServiceInfo.FLAG_INCLUDE_NOT_IMPORTANT_VIEWS;
		ui.setServiceInfo(info);

		try (LocalServerSocket server = new LocalServerSocket(TAG)) {
			Log.i(TAG, "listening");
			while (true) {
				try (LocalSocket socket = server.accept()) {
					serve(socket);
				} catch (Exception e) {
					Log.w(TAG, "connection ended", e);
				}
			}
		} catch (Exception e) {
			Log.e(TAG, "server failed", e);
			finish(1, new Bundle());
		}
	}

	private void serve(LocalSocket socket) throws Exception {
		BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
		OutputStream out = socket.getOutputStream();
		String line;
		while ((line = in.readLine()) != null) {
			JSONObject response;
			try {
				response = handle(new JSONObject(line));
			} catch (Throwable e) {
				Log.w(TAG, "command failed: " + line, e);
				response = new JSONObject().put("error", e.toString());
			}
			out.write((response + "\n").getBytes(StandardCharsets.UTF_8));
			out.flush();
		}
	}

	private JSONObject handle(JSONObject r) throws Exception {
		switch (r.getString("cmd")) {
			case "ping": return new JSONObject().put("ok", true);
			case "dump": return dump();
			case "taps": return taps(r);
			case "swipe": return swipe(r);
			case "state": return state(r.optBoolean("clear"));
			case "set": return set(r);
			case "focus": return focus(r.getString("field"));
			case "rotate": return new JSONObject().put("ok", ui.setRotation(r.getInt("rotation")));
			case "back": return new JSONObject().put("ok", ui.performGlobalAction(1));
			default: throw new IllegalArgumentException("unknown command");
		}
	}

	// ---- reading the screen ----

	private JSONObject dump() throws Exception {
		ui.clearCache();
		JSONArray windows = new JSONArray();
		for (AccessibilityWindowInfo window : ui.getWindows()) {
			AccessibilityNodeInfo root = window.getRoot();
			JSONArray nodes = new JSONArray();
			String pkg = root != null ? String.valueOf(root.getPackageName()) : "";
			if (root != null && !pkg.equals("com.android.systemui")) {
				collect(root, nodes);
			}
			windows.put(new JSONObject()
				.put("type", window.getType())
				.put("title", String.valueOf(window.getTitle()))
				.put("pkg", pkg)
				.put("nodes", nodes));
		}
		return new JSONObject().put("t", SystemClock.uptimeMillis()).put("windows", windows);
	}

	private void collect(AccessibilityNodeInfo node, JSONArray out) throws Exception {
		Rect b = new Rect();
		node.getBoundsInScreen(b);
		String id = node.getViewIdResourceName();
		CharSequence cls = node.getClassName();
		out.put(new JSONObject()
			.put("id", id == null ? "" : id.substring(id.indexOf('/') + 1))
			.put("text", node.getText() == null ? "" : node.getText().toString())
			.put("desc", node.getContentDescription() == null ? "" : node.getContentDescription().toString())
			.put("cls", cls == null ? "" : cls.toString().replaceFirst(".*\\.", ""))
			.put("b", new JSONArray(new int[] { b.left, b.top, b.right, b.bottom }))
			.put("visible", node.isVisibleToUser())
			.put("enabled", node.isEnabled())
			.put("checked", node.isChecked())
			.put("selected", node.isSelected()));
		for (int i = 0; i < node.getChildCount(); i++) {
			AccessibilityNodeInfo child = node.getChild(i);
			if (child != null) {
				collect(child, out);
			}
		}
	}

	// ---- touching ----

	private void touch(int action, long down, float x, float y, boolean sync) {
		MotionEvent event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, x, y, 0);
		event.setSource(InputDevice.SOURCE_TOUCHSCREEN);
		if (!ui.injectInputEvent(event, sync)) {
			Log.w(TAG, "event not injected: " + event);
		}
		event.recycle();
	}

	/** points: [[x, y], ...]; gap: ms from one finger-down to the next; hold: ms the finger stays */
	private JSONObject taps(JSONObject r) throws Exception {
		JSONArray points = r.getJSONArray("points");
		int hold = r.optInt("hold", 40);
		int gap = r.optInt("gap", 120);
		JSONArray downs = new JSONArray();
		long start = SystemClock.uptimeMillis();
		for (int i = 0; i < points.length(); i++) {
			SystemClock.sleep(Math.max(0, start + (long) i * gap - SystemClock.uptimeMillis()));
			float x = (float) points.getJSONArray(i).getDouble(0);
			float y = (float) points.getJSONArray(i).getDouble(1);
			long down = SystemClock.uptimeMillis();
			downs.put(down);
			touch(MotionEvent.ACTION_DOWN, down, x, y, false);
			SystemClock.sleep(hold);
			touch(MotionEvent.ACTION_UP, down, x, y, i == points.length() - 1);
		}
		return new JSONObject().put("downs", downs).put("hold", hold);
	}

	private JSONObject swipe(JSONObject r) throws Exception {
		float x1 = (float) r.getDouble("x1"), y1 = (float) r.getDouble("y1");
		float x2 = (float) r.getDouble("x2"), y2 = (float) r.getDouble("y2");
		int steps = Math.max(2, r.optInt("ms", 200) / 10);
		long down = SystemClock.uptimeMillis();
		touch(MotionEvent.ACTION_DOWN, down, x1, y1, true);
		for (int i = 1; i <= steps; i++) {
			SystemClock.sleep(10);
			touch(MotionEvent.ACTION_MOVE, down, x1 + (x2 - x1) * i / steps, y1 + (y2 - y1) * i / steps, true);
		}
		touch(MotionEvent.ACTION_UP, down, x2, y2, true);
		return new JSONObject().put("ok", true);
	}

	// ---- the text fields ----

	private JSONObject describe(EditText field) throws Exception {
		return new JSONObject()
			.put("text", field.getText().toString())
			.put("sel", new JSONArray(new int[] { field.getSelectionStart(), field.getSelectionEnd() }))
			.put("comp", new JSONArray(new int[] {
				BaseInputConnection.getComposingSpanStart(field.getText()),
				BaseInputConnection.getComposingSpanEnd(field.getText())
			}));
	}

	private interface Job { void run(ChatActivity activity, JSONObject out) throws Exception; }

	private JSONObject onMain(Job job) throws Exception {
		ChatActivity activity = ChatActivity.current;
		if (activity == null) {
			throw new IllegalStateException("the chat activity is not running");
		}
		JSONObject out = new JSONObject();
		Exception[] error = new Exception[1];
		runOnMainSync(() -> {
			try {
				job.run(activity, out);
			} catch (Exception e) {
				error[0] = e;
			}
		});
		if (error[0] != null) {
			throw error[0];
		}
		return out;
	}

	private JSONObject state(boolean clear) throws Exception {
		return onMain((activity, out) -> {
			JSONArray changes = new JSONArray();
			for (Object[] change : ChatActivity.changes) {
				changes.put(new JSONArray().put(change[0]).put(change[1]));
			}
			if (clear) {
				ChatActivity.changes.clear();
			}
			WindowInsets insets = activity.input.getRootWindowInsets();
			out.put("input", describe(activity.input))
				.put("second", describe(activity.second))
				.put("focus", activity.second.hasFocus() ? "second" : "input")
				.put("instance", ChatActivity.instances)
				.put("ime", activity.hasWindowFocus() && insets != null && insets.isVisible(WindowInsets.Type.ime()))
				.put("changes", changes);
		});
	}

	private JSONObject set(JSONObject r) throws Exception {
		return onMain((activity, out) -> {
			EditText field = "second".equals(r.optString("field")) ? activity.second : activity.input;
			field.setText(r.getString("text"));
			field.setSelection(field.length());
			out.put("ok", true);
		});
	}

	private JSONObject focus(String name) throws Exception {
		return onMain((activity, out) -> {
			activity.focus("second".equals(name) ? activity.second : activity.input);
			out.put("ok", true);
		});
	}
}
