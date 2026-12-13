# Ink Music

A music and audiobook player for Android phones with e-ink screens, built for the Hisense A9 and made to look and behave like [Ink Phone](../ink-phone/README.md), [Ink Messages](../ink-messages/README.md), [Ink Clock](../ink-clock/README.md), [Ink Calculator](../ink-calculator/README.md), [Ink Launcher](../ink-launcher/README.md), [Ink Weather](../ink-weather/README.md), [Ink Gallery](../ink-gallery/README.md), [Ink Tasks](../ink-tasks/README.md), [Ink Calendar](../ink-calendar/README.md) and [Ink Notes](../ink-notes/README.md). It plays the files of the folders you choose, so whatever Syncthing or a USB cable brings to the phone is there.

Every pixel is pure black or white, with no antialiasing and no animations. Titles, figures and icons are drawn in square pixels, like an old game screen; the plain look is one switch away in the settings.

[Русская версия ниже](#ink-music-1)

## Features

- A music folder and an optional audiobooks folder, each chosen once in the system folder picker. Subfolders are read too; MP3, M4A, M4B, AAC, FLAC, OGG, Opus, WAV, MKA and AMR files play.
- Four tabs: Folders, with folders first, then `.m3u` playlists, then tracks in natural order; Artists, then their albums; Albums, with the album artist or «Various artists»; and Books. The last tab comes back on launch.
- The folders are walked once and remembered, so even a large library opens at once after a restart; «Read the library again» in the settings walks them again after files are added or removed. The tags are read once and then only from changed files; «Reading tags… 340 / 1200» shows the first run, and Folders works at once. Junk that download sites add to tags, like `Artist [site.ru]`, is left out.
- Search across tracks, albums and artists.
- A tap on a track plays its folder, album or playlist from it; the play and shuffle icons at the top of a folder, album or playlist play the whole list.
- Playback goes on with the screen off and is controlled from the notification, the lock screen and headset or Bluetooth buttons. It pauses when headphones are pulled out and when another app takes the sound. A file that cannot be played is skipped.
- The «now playing» line at the bottom of the library pauses the music, turns shuffle on and off and opens the player: the cover in black and white, from the tags or `cover.jpg` / `folder.jpg`, the title, «artist · album» and «1:23 / 4:56» with a thin bar. Time and bar move once a second only while the player is on screen and playing; a tap on the bar seeks there. Previous, play/pause and next at the bottom; shuffle, repeat, the equalizer and the queue at the top.
- An equalizer for music with the phone's own bands and presets and a bass boost; a tap above or below a band's level moves it by 1 dB. Audiobooks always play flat.
- Audiobooks: each subfolder of the books folder, or a single file such as `.m4b`, is a book; its files are its chapters, in natural order. The list shows «ch. 3 of 12 · 45 %», «not started» or «finished», and a tap resumes the book where it was left.
- The book player has chapter back and forward, −30 and +30 seconds, speed 1×, 1.25×, 1.5×, 1.75× and 2×, kept for each book, and a sleep timer of 15, 30, 45 or 60 minutes or to the end of the chapter.
- The music queue and the place in it, and the chapter, position and speed of each book, survive closing the app and a reboot.
- Settings for the pixel style, text size, font weight, button corners, colors, lists, tab labels and vibration are shared with the other Ink apps.

Ink Music does not use the internet, asks for no permissions and never writes to your folders. See [PRIVACY.md](PRIVACY.md).

## Installation

Requires Android 11 or newer.

- **GitHub:** download `InkMusic-<version>-release.apk` from [Releases](https://github.com/AndreyGladkov/ink/releases).
- **[Obtainium](https://github.com/ImranR98/Obtainium):** add `https://github.com/AndreyGladkov/ink` as an app and set "Filter release titles by regular expression" to `^Ink Music `, because the repository also publishes other apps.

Signing certificate SHA-256: `A9:EF:2A:C5:CE:68:75:59:C7:F9:F6:D2:B0:52:6F:EE:60:A3:75:81:1B:6D:C6:77:35:46:CE:67:05:82:D1:D4`.

## Building

```
./gradlew :ink-music:testDebugUnitTest :ink-music:lintRelease :ink-music:assembleRelease
```

Release signing is read from `local.properties` (`signing.music.storeFile`, `signing.music.storePassword`, `signing.music.keyAlias`, `signing.music.keyPassword`); without these keys the release APK is built unsigned.

## License

Ink Music is free software under the [GNU General Public License v3](LICENSE).

Bundled components: AndroidX Media3 (Apache License 2.0), Noto Emoji and Press Start 2P fonts (SIL Open Font License 1.1) and Material icons (Apache License 2.0). Their license texts are in `ink-ui/src/main/assets/licenses`, and in the app under Settings → About.

---

## Ink Music

Плеер музыки и аудиокниг для Android-телефонов с e-ink экраном, сделан под Hisense A9 и выглядит и ведёт себя как [Ink Phone](../ink-phone/README.md#ink-phone-1), [Ink Messages](../ink-messages/README.md#ink-messages-1), [Ink Clock](../ink-clock/README.md#ink-clock-1), [Ink Calculator](../ink-calculator/README.md#ink-calculator-1), [Ink Launcher](../ink-launcher/README.md#ink-launcher-1), [Ink Weather](../ink-weather/README.md#ink-weather-1), [Ink Gallery](../ink-gallery/README.md#ink-gallery-1), [Ink Tasks](../ink-tasks/README.md#ink-tasks-1), [Ink Calendar](../ink-calendar/README.md#ink-calendar-1) и [Ink Notes](../ink-notes/README.md#ink-notes-1). Он играет файлы из выбранных папок, поэтому всё, что приносят на телефон Syncthing или USB-кабель, сразу на месте.

Каждый пиксель чисто чёрный или белый, без сглаживания и анимаций. Заголовки, цифры и значки нарисованы квадратными пикселями, как на экране старой игры; обычный вид включается одним переключателем в настройках.

- Папка с музыкой и, по желанию, папка с аудиокнигами выбираются один раз в системном выборе папок. Подпапки тоже читаются; играют файлы MP3, M4A, M4B, AAC, FLAC, OGG, Opus, WAV, MKA и AMR.
- Четыре вкладки: «Папки» — сначала папки, потом плейлисты `.m3u`, потом треки в естественном порядке; «Исполнители», а в них альбомы; «Альбомы» — с исполнителем альбома или «Разные исполнители»; и «Книги». При запуске открывается последняя вкладка.
- Папки обходятся один раз и запоминаются, поэтому даже большая библиотека после перезапуска открывается сразу; «Перечитать библиотеку» в настройках обходит их заново, когда файлы добавились или пропали. Теги читаются один раз, а потом только из изменённых файлов; при первом запуске видно «Читаю теги… 340 / 1200», а «Папки» работают сразу. Мусор, который сайты дописывают в теги, вроде `Исполнитель [site.ru]`, убирается.
- Поиск по трекам, альбомам и исполнителям.
- Нажатие на трек играет его папку, альбом или плейлист с него; значки «играть» и «перемешать» вверху папки, альбома или плейлиста играют весь список.
- Музыка играет с выключенным экраном и управляется из уведомления, с экрана блокировки и кнопками проводной или Bluetooth-гарнитуры. Она встаёт на паузу, когда выдёргивают наушники и когда звук забирает другое приложение. Файл, который не воспроизводится, пропускается.
- Строка «Сейчас играет» внизу библиотеки ставит на паузу, включает и выключает перемешивание и открывает плеер: обложка в чёрно-белом — из тегов или `cover.jpg` / `folder.jpg`, — название, «исполнитель · альбом» и «1:23 / 4:56» с тонкой полоской. Время и полоска идут раз в секунду, только пока плеер на экране и играет; нажатие на полоску перематывает туда. Внизу предыдущий, пауза и следующий; сверху перемешивание, повтор, эквалайзер и очередь.
- Эквалайзер для музыки с полосами и пресетами самого телефона и усилением баса; нажатие выше или ниже уровня полосы сдвигает его на 1 дБ. Аудиокниги всегда играют без эквалайзера.
- Аудиокниги: каждая подпапка папки с книгами или один файл вроде `.m4b` — это книга, её файлы — главы в естественном порядке. В списке видно «гл. 3 из 12 · 45 %», «не начата» или «прослушана», нажатие продолжает книгу с того места, где её оставили.
- В плеере книги — глава назад и вперёд, −30 и +30 секунд, скорость 1×, 1,25×, 1,5×, 1,75× и 2× — своя у каждой книги — и таймер сна на 15, 30, 45 или 60 минут или до конца главы.
- Очередь музыки и место в ней, а у каждой книги глава, позиция и скорость переживают закрытие приложения и перезагрузку.
- Настройки пиксельного стиля, размера текста, толщины шрифта, скругления кнопок, цветов, списков, подписей вкладок и вибрации — общие с другими приложениями Ink.

Ink Music не ходит в интернет, не просит разрешений и никогда не пишет в ваши папки. Подробнее — в [PRIVACY.md](PRIVACY.md).

### Установка

Нужен Android 11 или новее.

- **GitHub:** скачайте `InkMusic-<версия>-release.apk` в [Releases](https://github.com/AndreyGladkov/ink/releases).
- **[Obtainium](https://github.com/ImranR98/Obtainium):** добавьте `https://github.com/AndreyGladkov/ink` и в поле «Filter release titles by regular expression» укажите `^Ink Music ` — в репозитории публикуются и другие приложения.

SHA-256 сертификата подписи: `A9:EF:2A:C5:CE:68:75:59:C7:F9:F6:D2:B0:52:6F:EE:60:A3:75:81:1B:6D:C6:77:35:46:CE:67:05:82:D1:D4`.
