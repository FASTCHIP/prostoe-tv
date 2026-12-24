# Сторонние компоненты «Простого ТВ» 1.1

Здесь перечислены внешние компоненты и их исходники. Файлы в [docs/licenses](docs/licenses/) относятся к указанным компонентам. Отдельная лицензия на собственный код приложения в этом снимке не назначена.

| Компонент / автор | Назначение | Исходники и условия |
| --- | --- | --- |
| AndroidX Media3 1.9.0 · Android Open Source Project | ExoPlayer, HLS, контейнеры, извлечение дорожек, источники и интерфейсы декодеров | [AndroidX Media](https://github.com/androidx/media/tree/7cc1056f840ce226598d3b990d4a6f7cd17e2831) · [Apache 2.0](docs/licenses/Apache-2.0.txt) |
| AndroidX Annotation 1.3.0, Collection 1.2.0, Concurrent Futures 1.1.0 · Android Open Source Project | Аннотации, коллекции и асинхронные операции | [AndroidX](https://android.googlesource.com/platform/frameworks/support/) · [Apache 2.0](docs/licenses/Apache-2.0.txt) |
| Guava 33.4.0-android, failureaccess 1.0.2 · Google | Вспомогательные классы Media3 | [Guava](https://github.com/google/guava/tree/v33.4.0) · [Apache 2.0](docs/licenses/Apache-2.0.txt) |
| media3-ffmpeg-decoder 1.9.0+1 · проект Jellyfin, Max Rumpf, Niels van Velzen | Готовый AAR расширения FFmpeg, включая JNI для ARMv7 и ARM64 | [Проект сборки](https://github.com/jellyfin/jellyfin-androidx-media/tree/af9ee4e26b2045e3ea6f2ebf4a18ac8ebfeae396) · [POM](https://repo.maven.apache.org/maven2/org/jellyfin/media3/media3-ffmpeg-decoder/1.9.0%2B1/media3-ffmpeg-decoder-1.9.0%2B1.pom) указывает [GPLv3](docs/licenses/GPL-3.0.txt) |
| FFmpeg · разработчики FFmpeg | Программное декодирование аудио в составе модуля Jellyfin | [Исходники указанной ревизии](https://github.com/FFmpeg/FFmpeg/tree/37c90f55d8b6c3948c79449b04755527b4ae1351) · [условия проекта](https://github.com/FFmpeg/FFmpeg/blob/37c90f55d8b6c3948c79449b04755527b4ae1351/LICENSE.md) · [LGPL 2.1](docs/licenses/LGPL-2.1.txt) |

## Воспроизведение сборки зависимостей

Список точных файлов и SHA-256: [dependencies.lock](dependencies.lock). Java-классы преобразуются D8, ресурсы обрабатываются AAPT2. Готовые `libffmpegJNI.so` для `arm64-v8a` и `armeabi-v7a` переносятся из указанного AAR без редактирования. Исходники Java/JNI и C доступны по ссылкам в таблице. Сценарий подготовки FFmpeg и набор декодеров: [build.sh Jellyfin](https://github.com/jellyfin/jellyfin-androidx-media/blob/af9ee4e26b2045e3ea6f2ebf4a18ac8ebfeae396/build.sh). Для получения связанных исходников вместе с подмодулями:

```text
git clone --recurse-submodules --branch v1.9.0+1 https://github.com/jellyfin/jellyfin-androidx-media.git
```

## Инструменты и данные

- Android SDK (Google / AOSP): `android.jar`, AAPT2, D8, zipalign и apksigner; JDK 17: javac, java и keytool; Python (Python Software Foundation): сценарий сборки. Сами инструменты в APK не входят.
- [Pillow](https://github.com/python-pillow/Pillow) и системный шрифт Segoe UI Bold (Microsoft) нужны только для генератора оформления под Windows. В репозитории есть готовые PNG, файлов шрифтов нет.
- Встроенная копия `assets/webtv.m3u` и каталог основаны на списках сервиса BorPas / IP-TV Player (`borpas.info`). Права на материалы каналов принадлежат их владельцам. Видео, звук передач, настольный проигрыватель и его установщик в проект не включены.
