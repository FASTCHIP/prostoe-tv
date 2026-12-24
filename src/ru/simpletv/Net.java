package ru.simpletv;

import java.io.*;
import java.net.*;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

/** Only playlist documents go through this loader, never media playback. */
public final class Net {
  public static final String UA = "IpTvPlayer/50.2";
  static final int LIMIT = 8 * 1024 * 1024;

  static class Problem extends IOException {
    Problem(String text) {
      super(text);
    }
  }

  static final class Document {
    final String base;
    final byte[] bytes;

    Document(String base, byte[] bytes) {
      this.base = base;
      this.bytes = bytes;
    }
  }

  static String message(Exception e) {
    if (e instanceof Problem) return e.getMessage();
    if (e instanceof SocketTimeoutException) return "Сервер не ответил вовремя. Повторите попытку.";
    if (e instanceof javax.net.ssl.SSLException)
      return "Не удалось установить защищённое соединение.";
    return "Не удалось загрузить список. Проверьте адрес и сеть.";
  }

  static URL url(String raw) throws Problem {
    try {
      if (raw == null || raw.length() > 8192 || raw.indexOf('\\') >= 0)
        throw new MalformedURLException();
      for (int i = 0; i < raw.length(); ++i)
        if (raw.charAt(i) <= 32) throw new MalformedURLException();
      if (!raw.regionMatches(true, 0, "https://", 0, 8)
          && !raw.regionMatches(true, 0, "http://", 0, 7)) throw new MalformedURLException();
      URL u = new URL(raw);
      if (u.getHost().isEmpty()
          || u.getUserInfo() != null
          || u.getPort() > 65535
          || u.getPort() == 0) throw new MalformedURLException();
      return u;
    } catch (MalformedURLException e) {
      throw new Problem("Введите ссылку, начинающуюся с http:// или https://");
    }
  }

  static byte[] read(InputStream is, long deadline) throws IOException {
    try (InputStream in = is;
        ByteArrayOutputStream buf = new ByteArrayOutputStream()) {
      byte[] chunk = new byte[16384];
      int n;
      while ((n = in.read(chunk)) != -1) {
        if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException();
        if (deadline != 0 && System.nanoTime() - deadline > 0) throw new SocketTimeoutException();
        if (buf.size() + n > LIMIT)
          throw new Problem("Плейлист больше 8 МБ. Выберите меньший список.");
        buf.write(chunk, 0, n);
      }
      return buf.toByteArray();
    }
  }

  static Document fetch(String address) throws IOException {
    URL current = url(address);
    final long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(25);
    for (int i = 0; i <= 5; ++i) {
      if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException();
      if (System.nanoTime() - deadline > 0) throw new SocketTimeoutException();
      HttpURLConnection c = (HttpURLConnection) current.openConnection();
      try {
        c.setUseCaches(false);
        c.setInstanceFollowRedirects(false);
        c.setRequestProperty("User-Agent", UA);
        c.setConnectTimeout(8000);
        c.setReadTimeout(10000);
        int code = c.getResponseCode();
        if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
          String target = c.getHeaderField("Location");
          if (target == null) throw new Problem("Пустой адрес перенаправления.");
          URL next = url(new URL(current, target).toString());
          if (current.getProtocol().equals("https") && !next.getProtocol().equals("https"))
            throw new Problem("Сервер перенаправляет с HTTPS на HTTP.");
          current = next;
          continue;
        }
        if (code != 200) throw new Problem("Сервер вернул HTTP " + code + ". Проверьте ссылку.");
        if (c.getContentLength() > LIMIT) throw new Problem("Плейлист больше 8 МБ.");
        String type = String.valueOf(c.getContentType()).toLowerCase(Locale.ROOT);
        if (type.startsWith("video/")
            || (type.startsWith("audio/") && !type.contains("mpegurl") && !type.contains("m3u")))
          throw new Problem("Это медиапоток. Нужна ссылка на список каналов.");
        return new Document(current.toString(), read(c.getInputStream(), deadline));
      } finally {
        c.disconnect();
      }
    }
    throw new Problem("Слишком много перенаправлений.");
  }
}
