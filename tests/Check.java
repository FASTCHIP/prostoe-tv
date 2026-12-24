package ru.simpletv;

import java.io.*;
import java.nio.file.*;
import java.util.*;

public class Check {
  static int n;

  static void ok(boolean b) {
    if (!b) throw new AssertionError("case " + (n + 1));
    n++;
  }

  public static void main(String[] args) throws Exception {
    String base = "https://example.org/tv/list.m3u";
    List<Channel> c =
        M3uParser.parse(M3uParser.decode(Files.readAllBytes(Paths.get("assets/webtv.m3u"))), base);
    ok(c.size() == 38);
    ok(c.stream().filter(Channel::playable).count() == 37);
    ok(c.get(0).name.equals("Первый канал"));
    ok(c.get(0).hls);
    ok(!c.get(31).playable());
    ok(c.get(37).number == 38);
    String text =
        "#EXTM3U\r\n"
            + "#EXTINF:-1 group-title=\"А, Б\",Кино, ТВ\r\n"
            + "../tv.m3u8?x=5&y=3\n"
            + "#EXTINF:-1,Второй\n"
            + "hls:https://example.org/live";
    for (String enc : new String[] {"windows-1251", "UTF-8"}) {
      c =
          M3uParser.parse(
              M3uParser.decode((enc.equals("UTF-8") ? "\ufeff" + text : text).getBytes(enc)), base);
      ok(c.size() == 2);
      ok(c.get(0).name.equals("Кино, ТВ"));
      ok(c.get(0).group.equals("А, Б"));
      ok(c.get(0).url.equals("https://example.org/tv.m3u8?x=5&y=3"));
      ok(c.get(1).hls);
    }
    for (String u :
        new String[] {
          "",
          "file:///x",
          "http://",
          "https://bad host",
          "ftp://example.org/a",
          "http://example.org:90000"
        }) {
      try {
        Net.url(u);
        ok(false);
      } catch (Net.Problem e) {
        ok(true);
      }
    }
    for (String s :
        new String[] {
          "<html>no</html>",
          "#EXTM3U\n#EXT-X-TARGETDURATION:5\n#EXTINF:5,\npart.ts",
          "#EXTM3U\n#EXTINF:-1,Web\njavascript:no",
          "#EXTM3U\n#EXTINF:-1,Установите IP-TV Player\nhttp://example.com/a.jpg",
          "#EXTM3U"
        }) {
      try {
        M3uParser.parse(s, base);
        ok(false);
      } catch (Net.Problem e) {
        ok(true);
      }
    }
    ok(M3uParser.parse("https://example.org/live\nhttps://example.org/live2", base).size() == 2);
    try {
      Net.read(new ByteArrayInputStream(new byte[Net.LIMIT + 1]), 0);
      ok(false);
    } catch (Net.Problem e) {
      ok(true);
    }
    ok(Remote.step(88) == 1 && Remote.step(87) == -1);
    ok(Remote.step(166) == 1 && Remote.step(167) == -1);
    ok(Remote.step(24) == 0 && Remote.step(25) == 0);
    ok(Remote.ok(23) && Remote.ok(66));
    StringBuilder big = new StringBuilder("#EXTM3U\n");
    for (int i = 1; i <= 10000; i++)
      big.append("#EXTINF:-1,ТВ " + i + "\nhttps://example.org/" + i + ".m3u8\n");
    ok(M3uParser.parse(big.toString(), base).size() == 10000);
    System.out.println(
        "PASS: "
            + n
            + " checks incl. 10,000 channels; default playlist 38 rows / 37 HTTP(S) links");
  }
}
