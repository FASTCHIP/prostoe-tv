package ru.simpletv;

import android.app.AlertDialog;
import android.content.Context;
import android.os.*;
import android.util.Log;
import android.view.*;
import android.widget.*;
import androidx.media3.common.*;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.decoder.ffmpeg.FfmpegAudioRenderer;
import androidx.media3.exoplayer.*;
import androidx.media3.exoplayer.analytics.AnalyticsListener;
import androidx.media3.exoplayer.audio.AudioRendererEventListener;
import androidx.media3.exoplayer.audio.AudioSink;
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;
import java.util.ArrayList;
import java.util.concurrent.Future;

public class PlayerActivity extends Tv {
  private static final String TAG = "SimpleTV";
  private Playlists.Snapshot data;
  private int index;
  private SurfaceView video;
  private TextView overlay;
  private ExoPlayer player;
  private String digits = "";
  private Future<?> job;
  private int generation;
  private AlertDialog dialog;
  private final Runnable tune = this::tuneNumber;
  private final Runnable hide = () -> overlay.setVisibility(View.GONE);

  @Override
  protected void onCreate(Bundle b) {
    super.onCreate(b);
    getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    index = b != null ? b.getInt("index") : getIntent().getIntExtra("index", 0);
    root = new FrameLayout(this);
    root.setBackgroundColor(0xFF000000);
    video = new SurfaceView(this);
    root.addView(video, new FrameLayout.LayoutParams(W, W, Gravity.CENTER));
    overlay = note("", 23, PAPER, 2);
    overlay.setBackground(shape(0xEC101E34, 13));
    overlay.setPadding(dp(20), dp(13), dp(20), dp(13));
    FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(H, H, Gravity.LEFT | Gravity.BOTTOM);
    p.setMargins(dp(36), 0, dp(36), dp(30));
    root.addView(overlay, p);
    setContentView(root);
    root.addOnLayoutChangeListener(
        (v, l, t, r, bot, ol, ot, or, ob) -> {
          if (player != null) fit(player.getVideoSize());
        });
  }

  @Override
  protected void onStart() {
    super.onStart();
    Playlists.Source s = store.active();
    if (!s.id.equals(getIntent().getStringExtra("source"))) {
      finish();
      return;
    }
    if (data == null && Playlists.playing != null && s.id.equals(Playlists.playing.source.id))
      data = Playlists.playing;
    if (data != null) {
      startPlayer();
      return;
    }
    final int token = ++generation;
    job =
        IO.submit(
            () -> {
              try {
                Playlists.Snapshot cached = store.cached(s);
                ui.post(
                    () -> {
                      if (token == generation && alive()) {
                        data = cached;
                        index = store.last(s);
                        startPlayer();
                      }
                    });
              } catch (Exception e) {
                ui.post(
                    () -> {
                      if (token == generation && alive()) finish();
                    });
              }
            });
  }

  private void startPlayer() {
    DefaultRenderersFactory renderers =
        new DefaultRenderersFactory(this) {
          @Override
          protected void buildAudioRenderers(
              Context context,
              int mode,
              MediaCodecSelector selector,
              boolean fallback,
              AudioSink sink,
              Handler handler,
              AudioRendererEventListener listener,
              ArrayList<Renderer> output) {
            // Prefer FFmpeg for codecs compiled into the bundled extension; retain platform
            // fallback.
            output.add(new FfmpegAudioRenderer(handler, listener, sink));
            super.buildAudioRenderers(
                context, mode, selector, fallback, sink, handler, listener, output);
          }
        };
    DefaultHttpDataSource.Factory http = new DefaultHttpDataSource.Factory().setUserAgent(Net.UA);
    player =
        new ExoPlayer.Builder(this)
            .setRenderersFactory(renderers)
            .setMediaSourceFactory(new DefaultMediaSourceFactory(http))
            .build();
    player.setVideoSurfaceView(video);
    player.setAudioAttributes(
        new AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build(),
        true);
    player.addAnalyticsListener(
        new AnalyticsListener() {
          @Override
          public void onAudioDecoderInitialized(
              EventTime t, String decoder, long timestamp, long duration) {
            Log.i(TAG, "audio=" + decoder);
          }

          @Override
          public void onAudioTrackInitialized(EventTime t, AudioSink.AudioTrackConfig c) {
            Log.i(TAG, "pcm rate=" + c.sampleRate + " mask=" + c.channelConfig);
          }
        });
    player.addListener(
        new Player.Listener() {
          @Override
          public void onPlayerError(PlaybackException ex) {
            Log.w(TAG, "playback code=" + ex.errorCode);
            show(label() + "   ·   Ошибка потока. ОК — повторить", false);
          }

          @Override
          public void onVideoSizeChanged(VideoSize size) {
            fit(size);
          }

          @Override
          public void onIsPlayingChanged(boolean next) {
            if (next) Log.i(TAG, "playing channel=" + (index + 1));
          }

          @Override
          public void onRenderedFirstFrame() {
            Log.i(TAG, "first frame channel=" + (index + 1));
          }
        });
    play(index);
  }

  private void fit(VideoSize s) {
    int w = root.getWidth(), h = root.getHeight();
    if (w == 0 || h == 0 || s.width <= 0 || s.height <= 0) return;
    float aspect = s.width * s.pixelWidthHeightRatio / s.height;
    int vw = Math.min(w, Math.round(h * aspect)), vh = Math.min(h, Math.round(w / aspect));
    if (vw > 0
        && vh > 0
        && (video.getLayoutParams().width != vw || video.getLayoutParams().height != vh))
      video.setLayoutParams(new FrameLayout.LayoutParams(vw, vh, Gravity.CENTER));
  }

  private String label() {
    Channel c = data.channels.get(index);
    return c.number + "    " + c.name;
  }

  private void play(int pos) {
    clearDigits();
    int n = data.channels.size();
    index = (pos % n + n) % n;
    Channel c = data.channels.get(index);
    store.remember(data.source, index);
    if (!c.playable()) {
      player.stop();
      player.clearMediaItems();
      show(label() + "   ·   Нет прямой ссылки", false);
      return;
    }
    show(label(), true);
    MediaItem.Builder media = new MediaItem.Builder().setUri(c.url);
    if (c.hls) media.setMimeType(MimeTypes.APPLICATION_M3U8);
    player.setMediaItem(media.build());
    player.prepare();
    player.play();
  }

  private void show(String value, boolean temporary) {
    overlay.setText(value);
    overlay.setVisibility(View.VISIBLE);
    ui.removeCallbacks(hide);
    if (temporary) ui.postDelayed(hide, 3500);
  }

  private void clearDigits() {
    digits = "";
    ui.removeCallbacks(tune);
  }

  private void tuneNumber() {
    if (digits.isEmpty() || player == null) return;
    int n = Integer.parseInt(digits);
    clearDigits();
    if (n > 0 && n <= data.channels.size()) play(n - 1);
    else show("Такого номера нет", true);
  }

  private void menu() {
    String[] names = new String[data.channels.size()];
    for (int i = 0; i < names.length; i++) {
      Channel c = data.channels.get(i);
      names[i] = c.number + ".  " + c.name;
    }
    dialog =
        new AlertDialog.Builder(this)
            .setTitle("Каналы")
            .setSingleChoiceItems(
                names,
                index,
                (d, which) -> {
                  d.dismiss();
                  play(which);
                })
            .create();
    dialog.show();
    dialog.getListView().setSelection(index);
  }

  @Override
  public boolean dispatchKeyEvent(KeyEvent e) {
    if (player == null) return super.dispatchKeyEvent(e);
    int k = e.getKeyCode(), d = Remote.digit(k), delta = Remote.step(k);
    if (k == KeyEvent.KEYCODE_DPAD_UP) delta = -1;
    if (k == KeyEvent.KEYCODE_DPAD_DOWN) delta = 1;
    if (d < 0 && delta == 0 && !Remote.ok(k) && k != KeyEvent.KEYCODE_MENU)
      return super.dispatchKeyEvent(e);
    if (e.getAction() != KeyEvent.ACTION_DOWN || e.getRepeatCount() != 0) return true;
    if (delta != 0) {
      play(index + delta);
      return true;
    }
    if (d >= 0) {
      if (digits.length() == 5) digits = "";
      digits += d;
      show("Канал: " + digits, true);
      ui.removeCallbacks(tune);
      ui.postDelayed(tune, 1500);
      return true;
    }
    if (k == KeyEvent.KEYCODE_MENU) {
      clearDigits();
      menu();
      return true;
    }
    if (!digits.isEmpty()) tuneNumber();
    else if (player.getPlayerError() != null) play(index);
    else if (overlay.getVisibility() == View.VISIBLE) overlay.setVisibility(View.GONE);
    else show(label(), true);
    return true;
  }

  @Override
  protected void onSaveInstanceState(Bundle out) {
    out.putInt("index", index);
    super.onSaveInstanceState(out);
  }

  @Override
  protected void onStop() {
    ++generation;
    if (job != null) job.cancel(true);
    clearDigits();
    ui.removeCallbacks(hide);
    if (dialog != null) dialog.dismiss();
    if (player != null) {
      ExoPlayer old = player;
      player = null;
      old.release();
    }
    super.onStop();
  }
}
