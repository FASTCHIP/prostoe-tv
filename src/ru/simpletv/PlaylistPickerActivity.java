package ru.simpletv;

import android.content.Intent;
import android.os.Bundle;
import java.util.*;
import java.util.concurrent.Future;

/** Returns a candidate only; Settings validates it before activation. */
public class PlaylistPickerActivity extends Tv {
  private final List<String[]> items = new ArrayList<>();
  private Future<?> job;

  @Override
  protected void onCreate(Bundle b) {
    super.onCreate(b);
    layout("Каталог");
    railLabel("ИСТОЧНИК");
    rail.addView(note("IP-TV Player", 22, PAPER, 2), W, H);
    gap(rail, 30);
    action("Назад", v -> finish());
    railBottom("Доступность зависит от сети вашего провайдера.");
    foot.setText("Загрузка каталога…");
    Rows rows =
        new Rows() {
          public int getCount() {
            return items.size();
          }

          public String[] getItem(int i) {
            return items.get(i);
          }

          void bind(Row r, int i) {
            r.set(String.valueOf(i + 1), items.get(i)[0], "", 22);
          }
        };
    list.setAdapter(rows);
    list.setOnItemClickListener(
        (parent, v, i, id) -> {
          String[] it = items.get(i);
          setResult(RESULT_OK, new Intent().putExtra("name", it[0]).putExtra("url", it[1]));
          finish();
        });
    job =
        IO.submit(
            () -> {
              try {
                List<String[]> data =
                    M3uParser.parsePlaylistList(
                        M3uParser.decode(Net.fetch(Playlists.CATALOG).bytes));
                ui.post(
                    () -> {
                      if (!alive()) return;
                      items.addAll(data);
                      rows.notifyDataSetChanged();
                      caption.setText("Всего: " + items.size());
                      foot.setText(
                          items.isEmpty()
                              ? "Каталог пуст"
                              : "ОК   Проверить и выбрать        Назад   Отмена");
                      String current = store.active().url;
                      int pos = 0;
                      for (int i = 0; i < items.size(); i++)
                        if (current.equals(items.get(i)[1])) {
                          pos = i;
                          break;
                        }
                      focusList(pos);
                    });
              } catch (Exception e) {
                ui.post(
                    () -> {
                      if (alive()) foot.setText(Net.message(e));
                    });
              }
            });
  }

  @Override
  protected void onDestroy() {
    if (job != null) job.cancel(true);
    super.onDestroy();
  }
}
