package ru.simpletv;

public final class Channel {
  public final int number;
  public final String name;
  public final String url;
  public final String group;

  public final boolean hls;

  public Channel(int number, String name, String url, String group, boolean hls) {
    this.hls = hls;
    this.number = number;
    this.name = name;
    this.url = url;
    this.group = group;
  }

  public boolean playable() {
    return url != null && (url.startsWith("http://") || url.startsWith("https://"));
  }
}
