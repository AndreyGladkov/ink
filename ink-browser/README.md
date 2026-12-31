# Ink Browser

A web browser for Android phones with e-ink screens, built for the Hisense A9 and made to look and behave like [Ink Phone](../ink-phone/README.md), [Ink Messages](../ink-messages/README.md), [Ink Clock](../ink-clock/README.md), [Ink Calculator](../ink-calculator/README.md), [Ink Launcher](../ink-launcher/README.md), [Ink Weather](../ink-weather/README.md), [Ink Gallery](../ink-gallery/README.md), [Ink Tasks](../ink-tasks/README.md), [Ink Calendar](../ink-calendar/README.md), [Ink Notes](../ink-notes/README.md) and [Ink Music](../ink-music/README.md). Sites are shown black on white and turned a page at a time instead of scrolling.

It runs on [GeckoView](https://mozilla.github.io/geckoview/), the engine of Firefox, with the [Ink Display](https://github.com/AndreyGladkov/ink-display) extension built in. It is not affiliated with Mozilla.

[Русская версия ниже](#ink-browser-1)

## Features

- Pages instead of scrolling: the buttons in the bottom row, the volume keys or a swipe turn a site by a screen, and «3 / 12» shows the place in it.
- Black text on a white background, without animations; a single site can be shown in its own colors, and black and white can be turned off for all.
- Tabs, bookmarks, history and downloads. Addresses are suggested from bookmarks and history alone.
- Private tabs: what is opened there stays out of the history, and cookies and site data go when the last of them is closed.
- A lock by the page number shows whether the connection to the site is secure, and the menu names the site.
- Trackers and part of the ads are blocked by the lists of the engine; uBlock Origin can be added in the settings to block the rest. Trackers can be let through on a single site.
- The last closed tabs can be opened again.
- Names and passwords are filled in by the password manager chosen in Android, such as KeePassDX.
- Search with DuckDuckGo, Google or Yandex, find on the page, text of sites from 100 to 175 %, desktop version of a site, sharing.
- Lists, dates, colors, files and questions of sites are answered in blocks made for e-ink, long lists with a search.
- Video on the full screen. The sound goes on with the phone locked, with pause on the lock screen, while the picture is not drawn.
- Camera, microphone and location for sites, each only after you allow it. A call goes on with the phone locked, and a notification turns the camera and microphone off.
- Links that open other apps; a link to an app that is not installed opens the page the site offers instead.
- Settings for text size, font weight, button corners, colors, lists, tab labels and vibration are shared with the other Ink apps.

The browser keeps no passwords itself, has no sync and takes no extensions other than uBlock Origin.

See [PRIVACY.md](PRIVACY.md) for what is kept and sent where.

## Installation

Requires Android 11 or newer and a 64-bit ARM phone.

- **GitHub:** download `InkBrowser-<version>-release.apk` from [Releases](https://github.com/AndreyGladkov/ink/releases).
- **[Obtainium](https://github.com/ImranR98/Obtainium):** add `https://github.com/AndreyGladkov/ink` as an app and set "Filter release titles by regular expression" to `^Ink Browser `, because the repository also publishes other apps.

Signing certificate SHA-256: `64:DE:30:33:67:9A:AF:6C:6D:C1:C6:CB:48:0A:E6:76:A0:05:70:30:A1:7C:DA:61:33:BA:6E:52:D6:67:36:9B`.

## Building

1. Clone [Ink Display](https://github.com/AndreyGladkov/ink-display) at the commit named in [ci.yml](../.github/workflows/ci.yml) and put it into the app. It needs Node.js 24 and Yarn 1:

   ```
   yarn --cwd <ink-display> install --frozen-lockfile
   sh ink-browser/ink-display.sh <ink-display>
   ```
2. Build the app:

   ```
   ./gradlew :ink-browser:testDebugUnitTest :ink-browser:lintRelease :ink-browser:assembleRelease
   ```

Release signing is read from `local.properties` (`signing.browser.storeFile`, `signing.browser.storePassword`, `signing.browser.keyAlias`, `signing.browser.keyPassword`); without these keys the release APK is built unsigned.

## License

Ink Browser is free software under the [GNU General Public License v3](LICENSE).

Bundled components: GeckoView (Mozilla Public License 2.0), Ink Display (MIT License), AndroidX Core (Apache License 2.0), Noto Emoji font (SIL Open Font License 1.1) and Material icons (Apache License 2.0).

---

## Ink Browser

Браузер для Android-телефонов с e-ink экраном, сделан под Hisense A9 и выглядит и ведёт себя как [Ink Phone](../ink-phone/README.md#ink-phone-1), [Ink Messages](../ink-messages/README.md#ink-messages-1), [Ink Clock](../ink-clock/README.md#ink-clock-1), [Ink Calculator](../ink-calculator/README.md#ink-calculator-1), [Ink Launcher](../ink-launcher/README.md#ink-launcher-1), [Ink Weather](../ink-weather/README.md#ink-weather-1), [Ink Gallery](../ink-gallery/README.md#ink-gallery-1), [Ink Tasks](../ink-tasks/README.md#ink-tasks-1), [Ink Calendar](../ink-calendar/README.md#ink-calendar-1), [Ink Notes](../ink-notes/README.md#ink-notes-1) и [Ink Music](../ink-music/README.md#ink-music-1). Сайты показываются чёрным по белому и листаются страницами, без прокрутки.

Он работает на [GeckoView](https://mozilla.github.io/geckoview/), движке Firefox, со встроенным расширением [Ink Display](https://github.com/AndreyGladkov/ink-display). С Mozilla он не связан.

- Страницы вместо прокрутки: кнопки в нижнем ряду, клавиши громкости или свайп листают сайт на экран, а «3 / 12» показывает место на нём.
- Чёрный текст на белом фоне, без анимаций; отдельный сайт можно показать в его цветах, а чёрно-белый режим выключить для всех.
- Вкладки, закладки, история и загрузки. Адреса подсказываются только из закладок и истории.
- Приватные вкладки: открытое в них не попадает в историю, а cookies и данные сайтов удаляются, когда закрывается последняя из них.
- Замок у номера страницы показывает, защищено ли соединение с сайтом, а меню называет сам сайт.
- Трекеры и часть рекламы блокируются по спискам движка; для остальной рекламы в настройках добавляется uBlock Origin. На отдельном сайте трекеры можно пропустить.
- Последние закрытые вкладки можно открыть снова.
- Имена и пароли подставляет менеджер паролей, выбранный в Android, например KeePassDX.
- Поиск в DuckDuckGo, Google или Яндексе, поиск по странице, текст сайтов от 100 до 175 %, версия сайта для компьютера, «Поделиться».
- Списки, даты, цвета, файлы и вопросы сайтов открываются блоками, сделанными под e-ink, в длинных списках есть поиск.
- Видео на весь экран. С заблокированным телефоном звук идёт дальше, пауза есть на экране блокировки, а картинка не рисуется.
- Камера, микрофон и геопозиция для сайтов, каждое только с вашего разрешения. Звонок продолжается с заблокированным телефоном, а уведомление выключает камеру и микрофон.
- Ссылки, которые открывают приложения; если приложения нет, открывается страница, которую сайт предлагает взамен.
- Настройки размера и толщины текста, углов кнопок, цветов, списков, подписей вкладок и вибрации общие с другими приложениями Ink.

Сам браузер пароли не хранит, синхронизации нет, из других расширений доступен только uBlock Origin.

Что хранится и куда отправляется, описано в [PRIVACY.md](PRIVACY.md). Нужен Android 11 или новее и 64-битный ARM-телефон. APK лежит в [Releases](https://github.com/AndreyGladkov/ink/releases); в Obtainium добавьте `https://github.com/AndreyGladkov/ink` и поставьте фильтр названий релизов `^Ink Browser `.
