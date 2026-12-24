package ru.simpletv;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import java.util.concurrent.*;

/** Shared TV layout. The list owns focus; rows have no independent focus targets. */
abstract class Tv extends Activity {
  static final ExecutorService IO = Executors.newFixedThreadPool(3);
  static final int PAPER = 0xFFF4F8FF,
      MUTED = 0xFFAFBED6,
      MINT = 0xFF6BF5DA,
      NAVY = 0xFF0A1426,
      PANEL = 0xFF16263F,
      BLUE = 0xFF2756CA,
      WARNING = 0xFFFFB295;
  static final int W = -1, H = -2;
  final Handler ui = new Handler(Looper.getMainLooper());
  Playlists store;
  LinearLayout rail, body;
  FrameLayout root;
  TextView title, caption, foot;
  ListView list;
  View railEntry;

  int dp(int px) {
    return Math.round(px * getResources().getDisplayMetrics().density);
  }

  int sw() {
    return getResources().getConfiguration().screenWidthDp;
  }

  LinearLayout line(boolean vertical) {
    LinearLayout l = new LinearLayout(this);
    l.setOrientation(vertical ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
    if (!vertical) l.setGravity(Gravity.CENTER_VERTICAL);
    return l;
  }

  LinearLayout.LayoutParams weight() {
    return new LinearLayout.LayoutParams(0, H, 1);
  }

  LinearLayout.LayoutParams stretch() {
    return new LinearLayout.LayoutParams(W, 0, 1);
  }

  void gap(LinearLayout l, int n) {
    l.addView(new View(this), W, dp(n));
  }

  TextView text(String s, int size, int color, boolean bold) {
    TextView v = new TextView(this);
    v.setTextSize(size);
    v.setTextColor(color);
    v.setText(s);
    v.setTypeface(Typeface.create(bold ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL));
    v.setGravity(Gravity.CENTER_VERTICAL);
    v.setSingleLine(true);
    v.setEllipsize(TextUtils.TruncateAt.END);
    v.setIncludeFontPadding(false);
    return v;
  }

  TextView note(String s, int size, int color, int lines) {
    TextView v = text(s, size, color, false);
    v.setSingleLine(false);
    v.setMaxLines(lines);
    return v;
  }

  GradientDrawable shape(int color, int r) {
    GradientDrawable b = new GradientDrawable();
    b.setColor(color);
    b.setCornerRadius(dp(r));
    return b;
  }

  GradientDrawable glaze(int from, int to, int r) {
    GradientDrawable b =
        new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[] {from, to});
    b.setCornerRadius(dp(r));
    return b;
  }

  StateListDrawable field(boolean input) {
    StateListDrawable b = new StateListDrawable();
    GradientDrawable focus = shape(input ? PANEL : MINT, 12);
    if (input) focus.setStroke(dp(2), MINT);
    b.addState(new int[] {android.R.attr.state_pressed}, shape(0xFFA8FFFF, 12));
    b.addState(new int[] {android.R.attr.state_focused}, focus);
    b.addState(new int[] {}, shape(input ? 0xFF101E34 : PANEL, 12));
    return b;
  }

  TextView button(String s, View.OnClickListener action) {
    TextView v = text(s, 20, PAPER, true);
    v.setId(View.generateViewId());
    v.setBackground(field(false));
    v.setFocusable(true);
    v.setTextColor(
        new ColorStateList(
            new int[][] {{android.R.attr.state_focused}, {android.R.attr.state_pressed}, {}},
            new int[] {NAVY, NAVY, PAPER}));
    v.setPadding(dp(18), 0, dp(18), 0);
    v.setMinHeight(dp(54));
    v.setOnClickListener(action);
    return v;
  }

  TextView action(String label, View.OnClickListener click) {
    TextView b = button(label, click);
    rail.addView(b, W, H);
    gap(rail, 10);
    if (railEntry == null) railEntry = b;
    if (list != null) b.setNextFocusRightId(list.getId());
    return b;
  }

  @Override
  protected void onCreate(Bundle b) {
    super.onCreate(b);
    store = new Playlists(this);
  }

  void layout(String heading) {
    railEntry = null;
    root = new FrameLayout(this);
    root.setBackgroundColor(0xFF090F1D);
    LinearLayout shell = line(false);
    shell.setBaselineAligned(false);
    root.addView(shell, W, W);
    rail = line(true);
    int railWidth = Math.max(266, Math.min(390, Math.round(sw() * .31f)));
    rail.setBackground(glaze(0xFF172F54, 0xFF0E1730, 0));
    rail.setPadding(dp(30), dp(28), dp(24), dp(26));
    shell.addView(rail, dp(railWidth), W);
    LinearLayout brand = line(false);
    ImageView img = new ImageView(this);
    img.setImageResource(R.drawable.brand);
    brand.addView(img, dp(51), dp(51));
    TextView name = text("Простое ТВ", sw() < 960 ? 24 : 28, PAPER, true);
    name.setPadding(dp(10), 0, 0, 0);
    brand.addView(name, weight());
    rail.addView(brand, W, H);
    gap(rail, 32);
    body = line(true);
    body.setPadding(dp(30), dp(26), dp(36), dp(19));
    shell.addView(body, new LinearLayout.LayoutParams(0, W, 1));
    LinearLayout header = line(false);
    title = text(heading, 30, PAPER, true);
    header.addView(title, weight());
    caption = text("", 18, MINT, true);
    header.addView(caption, H, H);
    body.addView(header, W, dp(54));
    gap(body, 12);
    list = new ListView(this);
    list.setId(View.generateViewId());
    list.setDivider(new ColorDrawable(Color.TRANSPARENT));
    list.setDividerHeight(dp(4));
    list.setSelector(new ColorDrawable(Color.TRANSPARENT));
    list.setItemsCanFocus(false);
    list.setDrawSelectorOnTop(false);
    list.setVerticalScrollBarEnabled(false);
    list.setOverScrollMode(View.OVER_SCROLL_NEVER);
    list.setCacheColorHint(Color.TRANSPARENT);
    body.addView(list, stretch());
    foot = note("", 17, MUTED, 2);
    foot.setPadding(0, dp(10), 0, 0);
    body.addView(foot, W, H);
    setContentView(root);
  }

  void railLabel(String s) {
    TextView v = text(s, 15, MINT, true);
    v.setLetterSpacing(.10f);
    rail.addView(v, W, H);
    gap(rail, 10);
  }

  void railBottom(String s) {
    rail.addView(new View(this), stretch());
    rail.addView(note(s, 16, MUTED, 3), W, H);
  }

  void focusList(int pos) {
    if (list == null || list.getCount() == 0) return;
    int p = Math.max(0, Math.min(list.getCount() - 1, pos));
    list.requestFocus();
    int a = list.getFirstVisiblePosition(), b = list.getLastVisiblePosition();
    View child = p >= a && p <= b ? list.getChildAt(p - a) : null;
    if (child != null && list.getHeight() > 0) {
      int visibleTop = Math.max(0, Math.min(child.getTop(), list.getHeight() - child.getHeight()));
      list.setSelectionFromTop(p, visibleTop);
    } else list.setSelectionFromTop(p, p > 2 ? dp(128) : 0);
  }

  abstract class Rows extends BaseAdapter {
    @Override
    public long getItemId(int i) {
      return i;
    }

    public View getView(int i, View old, ViewGroup parent) {
      Row row = old == null ? new Row() : (Row) old;
      bind(row, i);
      return row;
    }

    abstract void bind(Row r, int position);
  }

  final class Row extends LinearLayout {
    final TextView num, name, extra;

    Row() {
      super(Tv.this);
      setGravity(Gravity.CENTER_VERTICAL);
      setOrientation(HORIZONTAL);
      setFocusable(false);
      setClickable(false);
      setBackgroundResource(R.drawable.list_item_bg);
      setMinimumHeight(dp(60));
      setPadding(dp(17), dp(8), dp(20), dp(8));
      num = text("", 19, MUTED, true);
      name = text("", 26, PAPER, true);
      extra = text("", 16, MUTED, false);
      num.setDuplicateParentStateEnabled(true);
      extra.setDuplicateParentStateEnabled(true);
      ColorStateList accent =
          new ColorStateList(
              new int[][] {{android.R.attr.state_selected}, {}}, new int[] {0xFFE0FFFC, MUTED});
      num.setTextColor(accent);
      extra.setTextColor(accent);
      extra.setMaxWidth(dp(Math.min(240, sw() / 6)));
      extra.setPadding(dp(10), 0, 0, 0);
      addView(num, dp(65), H);
      addView(name, weight());
      addView(extra, H, H);
    }

    void set(String n, String main, String right, int sp) {
      num.setVisibility(n.isEmpty() ? GONE : VISIBLE);
      num.setText(n);
      name.setText(main);
      name.setTextSize(sp);
      extra.setText(right);
      extra.setVisibility(right.isEmpty() ? GONE : VISIBLE);
    }
  }

  @Override
  public boolean dispatchKeyEvent(KeyEvent e) {
    if (list != null && list.getParent() != null && list.hasWindowFocus()) {
      int k = e.getKeyCode();
      boolean down = e.getAction() == KeyEvent.ACTION_DOWN;
      if (list.hasFocus() && Remote.ok(k)) {
        int p = list.getSelectedItemPosition();
        if (down && e.getRepeatCount() == 0 && p >= 0 && p < list.getCount())
          list.performItemClick(list.getSelectedView(), p, list.getItemIdAtPosition(p));
        return true;
      }
      if (list.hasFocus() && k == KeyEvent.KEYCODE_DPAD_LEFT && railEntry != null) {
        if (down) railEntry.requestFocus();
        return true;
      }
      if (rail.hasFocus() && k == KeyEvent.KEYCODE_DPAD_RIGHT && list.getCount() > 0) {
        if (down)
          focusList(Math.max(list.getFirstVisiblePosition(), list.getSelectedItemPosition()));
        return true;
      }
    }
    return super.dispatchKeyEvent(e);
  }

  boolean alive() {
    return !isFinishing() && !isDestroyed();
  }

  void toast(String msg) {
    Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
  }

  @Override
  protected void onDestroy() {
    ui.removeCallbacksAndMessages(null);
    super.onDestroy();
  }
}
