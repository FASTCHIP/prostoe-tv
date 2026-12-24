package ru.simpletv;

import android.app.Dialog;
import android.content.*;
import android.os.Bundle;
import android.text.*;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.Future;

/** A source is only made active after parsing and saving its own verified snapshot. */
public class SettingsActivity extends Tv {
  private static final int CATALOG = 32;
  private List<Playlists.Source> sources;
  private Playlists.Source editing;
  private EditText name, address;
  private TextView message, submit;
  private boolean form, busy;
  private int generation;
  private Future<?> job;
  private Dialog menu;

  @Override
  protected void onCreate(Bundle b) {
    super.onCreate(b);
    overview(-1);
  }

  private void overview(int focus) {
    form = false;
    layout("Плейлисты");
    railLabel("НАСТРОЙКИ");
    TextView add = action("+  Добавить плейлист", v -> editor(null));
    action(
        "Каталог провайдеров",
        v -> startActivityForResult(new Intent(this, PlaylistPickerActivity.class), CATALOG));
    action("К каналам", v -> finish());
    railBottom("Простое ТВ   /   1.1\nВ списке: обновление раз в 30 мин");
    sources = store.sources();
    String active = store.active().id;
    caption.setText("Всего: " + sources.size());
    list.setAdapter(
        new Rows() {
          public int getCount() {
            return sources.size();
          }

          public Playlists.Source getItem(int i) {
            return sources.get(i);
          }

          void bind(Row r, int p) {
            Playlists.Source s = getItem(p);
            boolean on = s.id.equals(active);
            r.set("", s.name, on ? "Выбран" : (s.builtin() ? "Встроенный" : s.host()), 22);
            r.name.setSingleLine(false);
            r.name.setMaxLines(2);
            r.setMinimumHeight(dp(72));
            r.extra.setTextColor(on ? MINT : MUTED);
          }
        });
    list.setOnItemClickListener((parent, v, i, id) -> options(i));
    message = foot;
    message.setText("→   К списку        ОК   Действия        Назад   К каналам");
    if (focus < 0) add.requestFocus();
    else focusList(focus);
  }

  private void options(int i) {
    Playlists.Source s = sources.get(i);
    boolean active = store.active().id.equals(s.id);
    menu = new Dialog(this);
    menu.requestWindowFeature(Window.FEATURE_NO_TITLE);
    LinearLayout l = line(true);
    l.setPadding(dp(24), dp(24), dp(24), dp(18));
    l.setBackground(shape(NAVY, 18));
    l.addView(note(s.name, 24, PAPER, 2), W, H);
    gap(l, 8);
    l.addView(note((s.builtin() ? "Встроенный   ·   " : "") + s.host(), 16, MUTED, 1), W, H);
    gap(l, 22);
    TextView use =
        button(
            active ? "К каналам" : "Выбрать",
            v -> {
              menu.dismiss();
              choose(s);
            });
    l.addView(use, W, H);
    if (!s.builtin()) {
      gap(l, 10);
      l.addView(
          button(
              "Изменить",
              v -> {
                menu.dismiss();
                editor(s);
              }),
          W,
          H);
      gap(l, 10);
      l.addView(
          button(
              "Удалить",
              v -> {
                menu.dismiss();
                confirm(s);
              }),
          W,
          H);
    }
    gap(l, 10);
    l.addView(button("Отмена", v -> menu.dismiss()), W, H);
    displayMenu(l);
    use.requestFocus();
  }

  private void displayMenu(LinearLayout l) {
    menu.setContentView(l);
    menu.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0));
    menu.getWindow().setDimAmount(.70f);
    menu.show();
    menu.getWindow().setLayout(dp(Math.min(490, sw() - 48)), H);
  }

  private void confirm(Playlists.Source s) {
    menu = new Dialog(this);
    menu.requestWindowFeature(Window.FEATURE_NO_TITLE);
    LinearLayout l = line(true);
    l.setPadding(dp(24), dp(24), dp(24), dp(20));
    l.setBackground(shape(NAVY, 18));
    l.addView(note("Удалить «" + s.name + "»?", 24, PAPER, 3), W, H);
    gap(l, 12);
    if (s.id.equals(store.active().id)) {
      l.addView(note("Будет выбран встроенный список.", 18, MUTED, 2), W, H);
      gap(l, 16);
    }
    TextView cancel = button("Отмена", v -> menu.dismiss());
    l.addView(cancel, W, H);
    gap(l, 10);
    l.addView(
        button(
            "Удалить",
            v -> {
              menu.dismiss();
              store.replace(s, null);
              overview(-1);
              toast("Плейлист удалён");
            }),
        W,
        H);
    displayMenu(l);
    cancel.requestFocus();
  }

  private EditText input(String label, String text, String hint, boolean url) {
    EditText v = new EditText(this);
    v.setId(View.generateViewId());
    v.setContentDescription(label);
    v.setTextSize(21);
    v.setSingleLine(true);
    v.setSaveEnabled(false);
    v.setBackground(field(true));
    v.setTextColor(PAPER);
    v.setHintTextColor(0xFF91A4BD);
    v.setPadding(dp(15), 0, dp(15), 0);
    v.setMinHeight(dp(58));
    v.setHint(hint);
    v.setInputType(
        InputType.TYPE_CLASS_TEXT
            | (url
                ? InputType.TYPE_TEXT_VARIATION_URI | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                : InputType.TYPE_TEXT_FLAG_CAP_SENTENCES));
    v.setImeOptions(
        EditorInfo.IME_FLAG_NO_EXTRACT_UI
            | EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
            | (url ? EditorInfo.IME_ACTION_DONE : EditorInfo.IME_ACTION_NEXT));
    v.setFilters(new InputFilter[] {new InputFilter.LengthFilter(url ? 8193 : 64)});
    v.setText(text);
    v.setSelection(v.length());
    v.setOnClickListener(
        x -> ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).showSoftInput(v, 0));
    return v;
  }

  private void hideKeyboard() {
    if (address != null)
      ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE))
          .hideSoftInputFromWindow(address.getWindowToken(), 0);
  }

  private void editor(Playlists.Source old) {
    form = true;
    editing = old;
    layout(old == null ? "Новый плейлист" : "Изменить плейлист");
    body.removeView(list);
    list = null;
    body.removeView(foot);
    railLabel("НАСТРОЙКИ");
    rail.addView(note("Ссылка на список каналов", 24, PAPER, 2), W, H);
    gap(rail, 16);
    rail.addView(
        note(
            "Подойдёт адрес M3U или M3U8 от провайдера. Сначала проверим список, затем переключим"
                + " каналы.",
            18,
            MUTED,
            6),
        W,
        H);
    railBottom("Назад   ·   Отмена");
    ScrollView scroll = new ScrollView(this);
    LinearLayout l = line(true);
    scroll.addView(l, W, H);
    body.addView(scroll, stretch());
    l.addView(text("Название", 18, MUTED, true), W, H);
    gap(l, 8);
    name = input("Название", old == null ? "" : old.name, "Необязательно", false);
    l.addView(name, W, H);
    gap(l, 22);
    l.addView(text("Ссылка на плейлист", 18, MUTED, true), W, H);
    gap(l, 8);
    address =
        input("Ссылка на плейлист", old == null ? "" : old.url, "https://example.org/tv.m3u", true);
    l.addView(address, W, H);
    gap(l, 24);
    LinearLayout bar = line(false);
    submit = button("Проверить и выбрать", v -> saveForm());
    bar.addView(submit, H, H);
    bar.addView(new View(this), dp(12), 1);
    bar.addView(button("Отмена", v -> cancelForm()), H, H);
    l.addView(bar, W, H);
    gap(l, 20);
    message = note("ОК   Клавиатура      ↓   Дальше      Назад   Скрыть клавиатуру", 17, MUTED, 3);
    l.addView(message, W, H);
    name.setNextFocusDownId(address.getId());
    address.setNextFocusDownId(submit.getId());
    submit.setNextFocusUpId(address.getId());
    name.setOnEditorActionListener(
        (v, a, e) -> {
          if (a == EditorInfo.IME_ACTION_NEXT) {
            address.requestFocus();
            return true;
          }
          return false;
        });
    address.setOnEditorActionListener(
        (v, a, e) -> {
          if (a == EditorInfo.IME_ACTION_DONE) {
            hideKeyboard();
            submit.requestFocus();
            return true;
          }
          return false;
        });
    name.requestFocus();
  }

  private void cancelForm() {
    cancelJob();
    hideKeyboard();
    overview(editing == null ? -1 : sources.indexOf(editing));
  }

  private void saveForm() {
    if (busy) return;
    hideKeyboard();
    String url = address.getText().toString().trim();
    String label = name.getText().toString().trim();
    try {
      String host = Net.url(url).getHost();
      if (label.isEmpty()) label = host;
    } catch (Exception e) {
      failure(Net.message(e));
      address.requestFocus();
      return;
    }
    Playlists.Source other = store.existing(url);
    if (other != null && (editing == null || !other.id.equals(editing.id))) {
      failure("Этот адрес уже есть: «" + other.name + "».");
      address.requestFocus();
      return;
    }
    boolean same = editing != null && url.equals(editing.url);
    Playlists.Source next =
        new Playlists.Source(same ? editing.id : UUID.randomUUID().toString(), label, url);
    if (same) {
      store.replace(editing, next);
      finish();
    } else check(editing, next);
  }

  private void choose(Playlists.Source s) {
    store.select(s);
    finish();
  }

  private void failure(String text) {
    message.setTextColor(WARNING);
    message.setText(text);
  }

  private void check(Playlists.Source old, Playlists.Source next) {
    if (busy) return;
    busy = true;
    int token = ++generation;
    message.setTextColor(MINT);
    message.setText("Проверка плейлиста…   Назад — отменить");
    job =
        IO.submit(
            () -> {
              try {
                Playlists.Snapshot checked = store.download(next);
                ui.post(
                    () -> {
                      if (!alive() || token != generation) {
                        store.discard(next);
                        return;
                      }
                      busy = false;
                      store.replace(old, next);
                      toast("Плейлист выбран. Каналов: " + checked.channels.size());
                      finish();
                    });
              } catch (Exception e) {
                ui.post(
                    () -> {
                      if (token == generation && alive()) {
                        busy = false;
                        failure(Net.message(e));
                      }
                    });
              }
            });
  }

  @Override
  protected void onActivityResult(int request, int result, Intent data) {
    super.onActivityResult(request, result, data);
    if (request == CATALOG && result == RESULT_OK && data != null) {
      String url = data.getStringExtra("url");
      Playlists.Source known = store.existing(url);
      if (known != null) choose(known);
      else
        check(
            null,
            new Playlists.Source(UUID.randomUUID().toString(), data.getStringExtra("name"), url));
    }
  }

  private void cancelJob() {
    generation++;
    if (job != null) job.cancel(true);
    busy = false;
  }

  @Override
  public boolean dispatchKeyEvent(KeyEvent e) {
    int key = e.getKeyCode();
    if (busy || (form && key == KeyEvent.KEYCODE_BACK)) {
      if (key == KeyEvent.KEYCODE_BACK && e.getAction() == KeyEvent.ACTION_UP) onBackPressed();
      if (key != KeyEvent.KEYCODE_VOLUME_UP
          && key != KeyEvent.KEYCODE_VOLUME_DOWN
          && key != KeyEvent.KEYCODE_VOLUME_MUTE) return true;
    }
    return super.dispatchKeyEvent(e);
  }

  @Override
  public void onBackPressed() {
    if (busy) {
      cancelJob();
      message.setTextColor(MUTED);
      message.setText("Проверка отменена");
    } else if (form) cancelForm();
    else super.onBackPressed();
  }

  @Override
  protected void onDestroy() {
    cancelJob();
    if (menu != null) menu.dismiss();
    super.onDestroy();
  }
}
