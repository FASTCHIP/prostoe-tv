package ru.simpletv;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.AtomicFile;
import java.io.*;
import java.util.*;
import org.json.*;

/** Only explicit user actions change the active ID. Network completions never select a source. */
final class Playlists {
  static final String CATALOG = "http://borpas.info/iptv/list";
  static final Source BUILTIN =
      new Source("default", "Российское ТВ и радио", "http://borpas.info/iptv/webtv.m3u");
  static final long AGE = 30 * 60 * 1000L;

  static final class Source {
    final String id, name, url;

    Source(String id, String name, String url) {
      this.id = id;
      this.name = name;
      this.url = url;
    }

    boolean builtin() {
      return id.equals(BUILTIN.id);
    }

    String host() {
      try {
        return Net.url(url).getHost();
      } catch (IOException e) {
        return "Плейлист";
      }
    }
  }

  static final class Snapshot {
    final Source source;
    final List<Channel> channels;
    final long updated;

    Snapshot(Source s, Net.Document doc, long time) throws IOException {
      source = s;
      updated = time;
      channels =
          Collections.unmodifiableList(M3uParser.parse(M3uParser.decode(doc.bytes), doc.base));
    }

    boolean fresh() {
      long elapsed = System.currentTimeMillis() - updated;
      return elapsed >= 0 && elapsed < AGE;
    }
  }

  // In-process handoff, never put URLs or a serialized playlist in an Activity Intent.
  static Snapshot playing;
  private final Context app;
  private final SharedPreferences prefs;

  Playlists(Context context) {
    app = context.getApplicationContext();
    prefs = app.getSharedPreferences("iptv", Context.MODE_PRIVATE);
    if (!prefs.contains("sources_v2")) {
      String url = prefs.getString("playlist_url", BUILTIN.url);
      List<Source> all = new ArrayList<>();
      Source src = BUILTIN;
      if (!BUILTIN.url.equals(url)) {
        src =
            new Source(
                UUID.randomUUID().toString(),
                prefs.getString("playlist_name", "Мой плейлист"),
                url);
        all.add(src);
      }
      save(all, src.id)
          .putInt("pos_" + src.id, prefs.getInt("last_index", 0))
          .remove("playlist_url")
          .remove("playlist_name")
          .remove("last_updated")
          .remove("last_index")
          .apply();
    }
  }

  List<Source> sources() {
    List<Source> result = new ArrayList<>();
    result.add(BUILTIN);
    try {
      JSONArray a = new JSONArray(prefs.getString("sources_v2", "[]"));
      for (int i = 0; i < a.length(); i++) {
        JSONObject v = a.getJSONObject(i);
        String id = UUID.fromString(v.getString("id")).toString();
        result.add(new Source(id, v.getString("name"), v.getString("url")));
      }
    } catch (JSONException | IllegalArgumentException ignored) {
      /* Built-in remains available. */
    }
    return result;
  }

  private SharedPreferences.Editor save(List<Source> all, String active) {
    JSONArray data = new JSONArray();
    try {
      for (Source s : all)
        if (!s.builtin())
          data.put(new JSONObject().put("name", s.name).put("url", s.url).put("id", s.id));
    } catch (JSONException e) {
      throw new IllegalStateException(e);
    }
    return prefs.edit().putString("sources_v2", data.toString()).putString("active_v2", active);
  }

  Source active() {
    String id = prefs.getString("active_v2", BUILTIN.id);
    for (Source s : sources()) if (id.equals(s.id)) return s;
    return BUILTIN;
  }

  int last(Source s) {
    return prefs.getInt("pos_" + s.id, 0);
  }

  void remember(Source s, int index) {
    prefs.edit().putInt("pos_" + s.id, index).apply();
  }

  void select(Source s) {
    prefs.edit().putString("active_v2", s.id).apply();
  }

  Source existing(String url) {
    for (Source s : sources()) if (s.url.equals(url)) return s;
    return null;
  }

  void replace(Source old, Source next) {
    List<Source> all = sources();
    int at = all.size();
    String active = active().id;
    if (old != null) {
      if (old.builtin()) return;
      for (int i = 1; i < all.size(); i++)
        if (all.get(i).id.equals(old.id)) {
          at = i;
          all.remove(i);
          break;
        }
    }
    if (next != null) {
      all.add(at, next);
      active = next.id;
    } else if (old != null && active.equals(old.id)) active = BUILTIN.id;
    SharedPreferences.Editor e = save(all, active);
    boolean forget = old != null && (next == null || !old.id.equals(next.id));
    if (forget) {
      e.remove("pos_" + old.id);
      if (playing != null && old.id.equals(playing.source.id)) playing = null;
    }
    e.apply();
    if (forget) Tv.IO.execute(() -> removeFile(old));
  }

  private AtomicFile file(Source s) {
    return new AtomicFile(new File(app.getFilesDir(), "channels_" + s.id + ".bin"));
  }

  void discard(Source s) {
    if (!s.builtin()) Tv.IO.execute(() -> removeFile(s));
  }

  private void removeFile(Source s) {
    synchronized (Playlists.class) {
      file(s).delete();
    }
  }

  Snapshot cached(Source s) throws IOException {
    try {
      Net.Document doc;
      long when;
      synchronized (Playlists.class) {
        try (DataInputStream d = new DataInputStream(new BufferedInputStream(file(s).openRead()))) {
          when = d.readLong();
          String address = d.readUTF();
          int size = d.readInt();
          if (size <= 0 || size > Net.LIMIT) throw new IOException();
          byte[] data = new byte[size];
          d.readFully(data);
          doc = new Net.Document(address, data);
        }
      }
      return new Snapshot(s, doc, when);
    } catch (IOException missing) {
      if (!s.builtin()) throw missing;
      return new Snapshot(
          s, new Net.Document(s.url, Net.read(app.getAssets().open("webtv.m3u"), 0)), 0);
    }
  }

  Snapshot download(Source s) throws IOException {
    Net.Document doc = Net.fetch(s.url);
    Snapshot snapshot = new Snapshot(s, doc, System.currentTimeMillis());
    synchronized (Playlists.class) {
      if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException();
      AtomicFile f = file(s);
      FileOutputStream stream = null;
      try {
        stream = f.startWrite();
        DataOutputStream d = new DataOutputStream(new BufferedOutputStream(stream));
        d.writeLong(snapshot.updated);
        d.writeUTF(doc.base);
        d.writeInt(doc.bytes.length);
        d.write(doc.bytes);
        d.flush();
        f.finishWrite(stream);
      } catch (IOException e) {
        if (stream != null) f.failWrite(stream);
        throw new Net.Problem("Не удалось записать список на приставку.");
      }
    }
    return snapshot;
  }
}
