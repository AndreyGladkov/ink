# Ink Notes

A reader for an [Obsidian](https://obsidian.md) vault on Android phones with e-ink screens, built for the Hisense A9 and made to look and behave like [Ink Phone](../ink-phone/README.md), [Ink Messages](../ink-messages/README.md), [Ink Clock](../ink-clock/README.md), [Ink Calculator](../ink-calculator/README.md), [Ink Launcher](../ink-launcher/README.md), [Ink Weather](../ink-weather/README.md), [Ink Gallery](../ink-gallery/README.md), [Ink Tasks](../ink-tasks/README.md) and [Ink Calendar](../ink-calendar/README.md). It reads the vault folder as it is, so whatever Obsidian Sync, Syncthing or Git brings to the phone is there.

Every pixel is pure black or white, with no antialiasing and no animations.

[Русская версия ниже](#ink-notes-1)

## Features

- The vault folder is chosen once in the system folder picker. Folders starting with a dot, like `.obsidian` and `.trash`, are left out.
- Two tabs: Folders, with folders first and then notes in natural order, and Recent, the last changed notes with their folder and when.
- A note is laid out in pages instead of scrolling. The right side of the page, volume down or a swipe up turns forward; the left side, volume up or a swipe down turns back; «3 / 12» shows where you are. Each note opens again where it was left, and the last open note comes back on launch.
- Markdown and Obsidian syntax: headings, emphasis, ~~strikethrough~~, ==highlights== as inverted text, lists, quotes, callouts in a frame with their title, code in a frame, tables, which become rows of «column: value» when too wide, and images in greys, full screen on a tap. Frontmatter is hidden and its tags are shown on top; math and diagrams are shown as their code.
- Links work as in Obsidian: `[[Note]]`, aliases, `#Heading` and `#^block`, found by path or by the nearest note of that name. A missing note is underlined dotted; web links are marked ↗ and open the browser; links to other files open them in an app.
- Search by note name and text, with the matching line. A tag, or a search for `#tag`, lists its notes, nested tags included. «Linked from» at the end of a note lists the notes that link to it.
- A tap on a checkbox ticks it in the file, changing that one character; if the line changed meanwhile, nothing is written. Otherwise the vault is only read.
- Text size and line spacing for notes in Settings. Settings for font weight, button corners, colors, lists and vibration are shared with the other Ink apps.

Ink Notes does not use the internet and asks for no permissions. See [PRIVACY.md](PRIVACY.md).

## Installation

Requires Android 11 or newer.

- **GitHub:** download `InkNotes-<version>-release.apk` from [Releases](https://github.com/AndreyGladkov/ink/releases).
- **[Obtainium](https://github.com/ImranR98/Obtainium):** add `https://github.com/AndreyGladkov/ink` as an app and set "Filter release titles by regular expression" to `^Ink Notes `, because the repository also publishes other apps.

Signing certificate SHA-256: `2A:B5:52:0E:CC:9D:3B:48:6B:A0:AA:DE:52:26:34:9D:9A:C7:B1:5E:B7:CD:5C:D7:B6:49:63:E6:37:69:3C:73`.

## Building

```
./gradlew :ink-notes:testDebugUnitTest :ink-notes:lintRelease :ink-notes:assembleRelease
```

Release signing is read from `local.properties` (`signing.notes.storeFile`, `signing.notes.storePassword`, `signing.notes.keyAlias`, `signing.notes.keyPassword`); without these keys the release APK is built unsigned.

## License

Ink Notes is free software under the [GNU General Public License v3](LICENSE).

Bundled components: commonmark-java (BSD 2-Clause License), Noto Emoji font (SIL Open Font License 1.1) and Material icons (Apache License 2.0). Their license texts are in `ink-notes/src/main/assets/licenses` and `ink-ui/src/main/assets/licenses`, and in the app under Settings → About.

---

## Ink Notes

Читалка хранилища [Obsidian](https://obsidian.md) для Android-телефонов с e-ink экраном, сделана под Hisense A9 и выглядит и ведёт себя как [Ink Phone](../ink-phone/README.md#ink-phone-1), [Ink Messages](../ink-messages/README.md#ink-messages-1), [Ink Clock](../ink-clock/README.md#ink-clock-1), [Ink Calculator](../ink-calculator/README.md#ink-calculator-1), [Ink Launcher](../ink-launcher/README.md#ink-launcher-1), [Ink Weather](../ink-weather/README.md#ink-weather-1), [Ink Gallery](../ink-gallery/README.md#ink-gallery-1), [Ink Tasks](../ink-tasks/README.md#ink-tasks-1) и [Ink Calendar](../ink-calendar/README.md#ink-calendar-1). Она читает папку хранилища как есть, поэтому всё, что приносят на телефон Obsidian Sync, Syncthing или Git, сразу на месте.

Каждый пиксель чисто чёрный или белый, без сглаживания и анимаций.

- Папка хранилища выбирается один раз в системном выборе папок. Папки, которые начинаются с точки, например `.obsidian` и `.trash`, не показываются.
- Две вкладки: «Папки» — сначала папки, потом заметки, в естественном порядке — и «Недавние» — последние изменённые заметки с папкой и временем.
- Заметка разбита на страницы, без прокрутки. Правая часть страницы, громкость вниз или свайп вверх листают вперёд; левая часть, громкость вверх или свайп вниз — назад; «3 / 12» показывает, где вы. Каждая заметка открывается там, где её оставили, а последняя открытая возвращается при запуске.
- Markdown и синтаксис Obsidian: заголовки, выделение, ~~зачёркивание~~, ==подсветка== инверсией, списки, цитаты, callout в рамке с заголовком, код в рамке, таблицы — слишком широкие превращаются в строки «колонка: значение» — и картинки в оттенках серого, по нажатию на весь экран. Frontmatter скрыт, его теги показаны сверху; формулы и диаграммы показаны своим кодом.
- Ссылки работают как в Obsidian: `[[Заметка]]`, псевдонимы, `#Заголовок` и `#^блок` — по пути или по ближайшей заметке с таким именем. Ссылка на несуществующую заметку подчёркнута пунктиром; ссылки на сайты отмечены ↗ и открывают браузер; ссылки на другие файлы открывают их в приложении.
- Поиск по названию и тексту заметок, с найденной строкой. Тег или поиск `#тег` показывает его заметки, вложенные теги тоже. «Ссылаются» в конце заметки — заметки, которые на неё ссылаются.
- Нажатие на галочку отмечает её в файле, меняя один этот символ; если строка за это время изменилась, ничего не записывается. В остальном хранилище только читается.
- Размер текста и межстрочный интервал заметок — в настройках. Настройки толщины шрифта, скругления кнопок, цветов, списков и вибрации — общие с другими приложениями Ink.

Ink Notes не ходит в интернет и не просит никаких разрешений. Подробнее — в [PRIVACY.md](PRIVACY.md).

### Установка

Нужен Android 11 или новее.

- **GitHub:** скачайте `InkNotes-<версия>-release.apk` в [Releases](https://github.com/AndreyGladkov/ink/releases).
- **[Obtainium](https://github.com/ImranR98/Obtainium):** добавьте `https://github.com/AndreyGladkov/ink` и в поле «Filter release titles by regular expression» укажите `^Ink Notes ` — в репозитории публикуются и другие приложения.

SHA-256 сертификата подписи: `2A:B5:52:0E:CC:9D:3B:48:6B:A0:AA:DE:52:26:34:9D:9A:C7:B1:5E:B7:CD:5C:D7:B6:49:63:E6:37:69:3C:73`.
