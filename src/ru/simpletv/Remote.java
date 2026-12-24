package ru.simpletv;

import android.view.KeyEvent;

final class Remote {
  static boolean ok(int k) {
    return k == KeyEvent.KEYCODE_DPAD_CENTER
        || k == KeyEvent.KEYCODE_ENTER
        || k == KeyEvent.KEYCODE_NUMPAD_ENTER;
  }

  static int digit(int k) {
    if (k >= KeyEvent.KEYCODE_0 && k <= KeyEvent.KEYCODE_9) return k - KeyEvent.KEYCODE_0;
    if (k >= KeyEvent.KEYCODE_NUMPAD_0 && k <= KeyEvent.KEYCODE_NUMPAD_9)
      return k - KeyEvent.KEYCODE_NUMPAD_0;
    return -1;
  }

  // Preserve the directions observed on this Vontar / G10 layout.
  static int step(int k) {
    switch (k) {
      case KeyEvent.KEYCODE_CHANNEL_UP:
      case KeyEvent.KEYCODE_MEDIA_PREVIOUS:
      case KeyEvent.KEYCODE_PAGE_DOWN:
        return 1;
      case KeyEvent.KEYCODE_CHANNEL_DOWN:
      case KeyEvent.KEYCODE_MEDIA_NEXT:
      case KeyEvent.KEYCODE_PAGE_UP:
        return -1;
      default:
        return 0;
    }
  }
}
