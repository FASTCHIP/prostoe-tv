package ru.simpletv;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class M3uParser {

  /** Decode playlist bytes: BOM/UTF-8 when valid, otherwise windows-1251 (borpas.info default). */
  public static String decode(byte[] data) {
    int off = 0;
    if (data.length >= 3
        && (data[0] & 0xFF) == 0xEF
        && (data[1] & 0xFF) == 0xBB
        && (data[2] & 0xFF) == 0xBF) off = 3;
    try {
      return StandardCharsets.UTF_8
          .newDecoder()
          .onMalformedInput(CodingErrorAction.REPORT)
          .onUnmappableCharacter(CodingErrorAction.REPORT)
          .decode(ByteBuffer.wrap(data, off, data.length - off))
          .toString();
    } catch (CharacterCodingException e) {
      return new String(data, off, data.length - off, Charset.forName("windows-1251"));
    }
  }

  private static final Pattern GROUP = Pattern.compile("(?i)group-title\\s*=\\s*\"([^\"]*)\"");

  private static int separator(String line) {
    boolean quoted = false;
    for (int i = 0; i < line.length(); i++) {
      char ch = line.charAt(i);
      if (ch == '"') quoted = !quoted;
      if (ch == ',' && !quoted) return i;
    }
    return -1;
  }

  public static List<Channel> parseM3u(String text) {
    try {
      return parse(text, null);
    } catch (java.io.IOException e) {
      return new ArrayList<>();
    }
  }

  static List<Channel> parse(String text, String base) throws java.io.IOException {
    java.net.URL root = base == null ? null : Net.url(base);
    List<Channel> out = new ArrayList<>();
    String name = null, group = "";
    int playable = 0;
    boolean header = false;
    try (java.io.BufferedReader lines =
        new java.io.BufferedReader(new java.io.StringReader(text))) {
      String raw;
      while ((raw = lines.readLine()) != null) {
        if (Thread.currentThread().isInterrupted()) throw new java.io.InterruptedIOException();
        String s = raw.trim();
        if (s.isEmpty()) continue;
        if (s.length() > 32768) throw new Net.Problem("Слишком длинная строка в плейлисте.");
        if (s.regionMatches(true, 0, "#EXT-X-", 0, 7))
          throw new Net.Problem("Это HLS одного канала. Нужен плейлист с перечнем каналов.");
        if (s.regionMatches(true, 0, "#EXTM3U", 0, 7)) {
          header = true;
          continue;
        }
        if (s.regionMatches(true, 0, "#EXTINF:", 0, 8)) {
          int k = separator(s);
          name = k >= 0 ? s.substring(k + 1).trim() : "";
          Matcher match = GROUP.matcher(k >= 0 ? s.substring(0, k) : s);
          group = match.find() ? match.group(1).trim() : "";
          continue;
        }
        if (s.regionMatches(true, 0, "#EXTGRP:", 0, 8)) {
          group = s.substring(8).trim();
          continue;
        }
        if (s.startsWith("#") || s.startsWith(";")) continue;
        if (!header && name == null && s.startsWith("<"))
          throw new Net.Problem("Вместо плейлиста открылась страница сайта.");
        boolean forced = s.regionMatches(true, 0, "hls:", 0, 4);
        if (forced) s = s.substring(4).trim();
        boolean absolute =
            s.regionMatches(true, 0, "http://", 0, 7) || s.regionMatches(true, 0, "https://", 0, 8);
        if (name == null && !absolute) continue;
        String url = "";
        try {
          if (!absolute
              && root != null
              && (header || name != null)
              && !s.startsWith("<")
              && !s.matches("^[a-zA-Z][a-zA-Z0-9+.-]*:.*"))
            s = new java.net.URL(root, s).toString();
          url = Net.url(s).toString();
          playable++;
        } catch (java.io.IOException unsupported) {
          /* Keep original numbers for web-only entries. */
        }
        if (name == null || name.isEmpty()) name = "Канал " + (out.size() + 1);
        if (out.size() >= 20000) throw new Net.Problem("В списке больше 20 000 каналов.");
        out.add(
            new Channel(
                out.size() + 1,
                name.substring(0, Math.min(256, name.length())),
                url,
                group.substring(0, Math.min(128, group.length())),
                forced));
        name = null;
        group = "";
      }
    }
    if (playable == 0) throw new Net.Problem("В плейлисте нет каналов с адресами HTTP или HTTPS.");
    if (out.size() <= 2 && out.get(0).name.contains("Установите IP-TV Player"))
      throw new Net.Problem("Провайдер вернул заглушку вместо списка.");
    return out;
  }

  /** Parse borpas.info playlist catalog: pairs of Nname="..." / Num3u="...". */
  public static List<String[]> parsePlaylistList(String text) {
    Pattern pName = Pattern.compile("(\\d+)name=\"([^\"]*)\"");
    Pattern pUrl = Pattern.compile("(\\d+)um3u=\"([^\"]*)\"");
    TreeMap<Integer, String> names = new TreeMap<>();
    TreeMap<Integer, String> urls = new TreeMap<>();
    for (String raw : text.split("\n")) {
      String line = raw.trim();
      if (line.startsWith(";")) continue; // commented entries
      Matcher m = pName.matcher(line);
      if (m.find()) names.put(Integer.parseInt(m.group(1)), m.group(2));
      m = pUrl.matcher(line);
      if (m.find()) urls.put(Integer.parseInt(m.group(1)), m.group(2));
    }
    List<String[]> out = new ArrayList<>();
    for (java.util.Map.Entry<Integer, String> e : urls.entrySet()) {
      String n = names.get(e.getKey());
      out.add(new String[] {n != null ? n : ("Список " + e.getKey()), e.getValue()});
    }
    return out;
  }
}
