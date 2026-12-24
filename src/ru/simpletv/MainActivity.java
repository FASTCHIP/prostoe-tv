package ru.simpletv;

import android.content.Intent;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.Future;

public class MainActivity extends Tv {
  private Playlists.Source current;
  private Playlists.Snapshot shown;
  private TextView sourceName, status, digitBox, settings;
  private Rows rows;
  private int cursor, generation;
  private boolean returning, foreground, firstLoad = true;
  private String digits = "";
  private Future<?> job;
  private final Runnable tune = this::tuneNumber;
  private final Runnable due = () -> load(false);

  @Override
  protected void onCreate(Bundle b) {
    super.onCreate(b);
    layout("Каналы");
    railLabel("ПЛЕЙЛИСТ");
    sourceName = note("", 24, PAPER, 2);
    rail.addView(sourceName, W, H);
    gap(rail, 10);
    status = note("", 17, MUTED, 3);
    rail.addView(status, W, H);
    gap(rail, 26);
    settings = action("Настройки", v -> settings());
    action("Обновить список", v -> load(false));
    railBottom("Меню   ·   Настройки\n0 – 9      ·   Номер канала");
    foot.setText("↑ ↓   Выбор        ОК   Смотреть        ←   Настройки");
    rows =
        new Rows() {
          public int getCount() {
            return shown == null ? 0 : shown.channels.size();
          }

          public Channel getItem(int i) {
            return shown.channels.get(i);
          }

          void bind(Row r, int p) {
            Channel c = getItem(p);
            String label = !c.playable() ? "Нет потока" : c.group;
            r.set(String.format(Locale.ROOT, "%02d", c.number), c.name, label, 26);
          }
        };
    list.setAdapter(rows);
    list.setOnItemClickListener((a, v, i, id) -> open(i));
    list.setOnItemSelectedListener(
        new AdapterView.OnItemSelectedListener() {
          public void onItemSelected(AdapterView<?> a, View v, int i, long id) {
            if (i >= 0 && list.hasFocus()) cursor = i;
          }

          public void onNothingSelected(AdapterView<?> a) {}
        });
    digitBox = text("", 40, PAPER, true);
    digitBox.setBackground(shape(0xF0173152, 18));
    digitBox.setPadding(dp(24), dp(14), dp(24), dp(14));
    digitBox.setVisibility(View.GONE);
    root.addView(digitBox, new FrameLayout.LayoutParams(H, H, Gravity.CENTER));
  }

  private void settings() {
    cancelDigits();
    startActivity(new Intent(this, SettingsActivity.class));
  }

  @Override
  protected void onStart() {
    super.onStart();
    foreground = true;
    Playlists.Source next = store.active();
    boolean changed = current == null || !next.id.equals(current.id);
    current = next;
    sourceName.setText(next.name);
    if (changed || shown == null) {
      shown = null;
      rows.notifyDataSetChanged();
      caption.setText("");
      cursor = store.last(next);
      load(true);
    } else {
      if (returning) {
        cursor = store.last(next);
        focusList(cursor);
      }
      if (!shown.fresh()) load(false);
      else {
        updated();
        schedule();
      }
    }
    returning = false;
    Playlists.playing = null;
  }

  private void schedule() {
    ui.removeCallbacks(due);
    if (foreground && shown != null) {
      long elapsed = Math.max(0, System.currentTimeMillis() - shown.updated);
      ui.postDelayed(due, elapsed >= Playlists.AGE ? Playlists.AGE : Playlists.AGE - elapsed);
    }
  }

  private void updated() {
    status.setTextColor(MUTED);
    status.setText(
        shown.updated == 0
            ? "Встроенный список"
            : "Обновлено в "
                + new SimpleDateFormat("HH:mm", Locale.getDefault())
                    .format(new Date(shown.updated)));
  }

  private void load(boolean local) {
    if (!foreground) return;
    ui.removeCallbacks(due);
    if (job != null) job.cancel(true);
    int token = ++generation;
    Playlists.Source s = current;
    boolean launch = firstLoad;
    firstLoad = false;
    status.setTextColor(MUTED);
    status.setText(local ? "Загрузка…" : "Обновление…");
    job =
        IO.submit(
            () -> {
              if (local) {
                try {
                  Playlists.Snapshot cache = store.cached(s);
                  ui.post(
                      () -> {
                        if (token == generation) {
                          publish(cache);
                          if (launch || !cache.fresh()) status.setText("Обновление…");
                        }
                      });
                  if (!launch && cache.fresh()) return;
                } catch (Exception ignored) {
                  /* No valid snapshot: fetch the selected source. */
                }
              }
              try {
                Playlists.Snapshot next = store.download(s);
                ui.post(
                    () -> {
                      if (token == generation) publish(next);
                    });
              } catch (Exception e) {
                String error = Net.message(e);
                ui.post(
                    () -> {
                      if (token != generation) return;
                      status.setTextColor(WARNING);
                      status.setText(
                          shown == null ? error : "Нет обновления. Показан сохранённый список.");
                      if (shown == null) settings.requestFocus();
                      else toast(error);
                      ui.removeCallbacks(due);
                      ui.postDelayed(due, Playlists.AGE);
                    });
              }
            });
  }

  private void publish(Playlists.Snapshot data) {
    boolean take = shown == null || list.hasFocus();
    if (shown != null && cursor < shown.channels.size()) {
      Channel old = shown.channels.get(cursor);
      for (int i = 0; i < data.channels.size(); i++)
        if (data.channels.get(i).url.equals(old.url)
            && data.channels.get(i).name.equals(old.name)) {
          cursor = i;
          break;
        }
    }
    shown = data;
    cursor = Math.min(Math.max(0, cursor), rows.getCount() - 1);
    rows.notifyDataSetChanged();
    caption.setText("Всего: " + rows.getCount());
    updated();
    schedule();
    if (take) focusList(cursor);
  }

  private void open(int pos) {
    if (!foreground || returning || pos < 0 || pos >= rows.getCount()) return;
    cancelDigits();
    cursor = pos;
    store.remember(current, cursor);
    Playlists.playing = shown;
    returning = true;
    startActivity(
        new Intent(this, PlayerActivity.class)
            .putExtra("index", pos)
            .putExtra("source", current.id));
  }

  private void cancelDigits() {
    ui.removeCallbacks(tune);
    digits = "";
    digitBox.setVisibility(View.GONE);
  }

  private void tuneNumber() {
    if (digits.isEmpty()) return;
    int i = Integer.parseInt(digits) - 1;
    cancelDigits();
    if (i >= 0 && i < rows.getCount()) open(i);
    else toast("Такого номера нет");
  }

  @Override
  public boolean dispatchKeyEvent(KeyEvent e) {
    int k = e.getKeyCode(), d = Remote.digit(k), delta = Remote.step(k);
    boolean down = e.getAction() == KeyEvent.ACTION_DOWN;
    if (k == KeyEvent.KEYCODE_MENU) {
      if (down && e.getRepeatCount() == 0) settings();
      return true;
    }
    if (d >= 0 && rows.getCount() > 0) {
      if (down && e.getRepeatCount() == 0) {
        if (digits.length() == 5) digits = "";
        digits += d;
        digitBox.setText(digits);
        digitBox.setVisibility(View.VISIBLE);
        ui.removeCallbacks(tune);
        ui.postDelayed(tune, 1500);
      }
      return true;
    }
    if (!digits.isEmpty() && Remote.ok(k)) {
      if (down) tuneNumber();
      return true;
    }
    if (!digits.isEmpty() && k == KeyEvent.KEYCODE_BACK) {
      if (down) cancelDigits();
      return true;
    }
    if (down && (delta != 0 || k >= KeyEvent.KEYCODE_DPAD_UP && k <= KeyEvent.KEYCODE_DPAD_RIGHT))
      cancelDigits();
    if (delta != 0 && rows.getCount() > 0) {
      if (down) {
        cursor = Math.max(0, Math.min(rows.getCount() - 1, cursor + delta));
        focusList(cursor);
      }
      return true;
    }
    if (k == KeyEvent.KEYCODE_DPAD_RIGHT && rail.hasFocus() && rows.getCount() > 0) {
      if (down) focusList(cursor);
      return true;
    }
    return super.dispatchKeyEvent(e);
  }

  @Override
  protected void onStop() {
    foreground = false;
    generation++;
    if (job != null) job.cancel(true);
    cancelDigits();
    ui.removeCallbacks(due);
    super.onStop();
  }
}
