# Ink Chats

An unofficial Telegram client for Android phones with e-ink screens, built for the Hisense A9 and made to look and behave like [Ink Phone](../ink-phone/README.md), [Ink Messages](../ink-messages/README.md), [Ink Clock](../ink-clock/README.md), [Ink Calculator](../ink-calculator/README.md), [Ink Launcher](../ink-launcher/README.md), [Ink Weather](../ink-weather/README.md), [Ink Gallery](../ink-gallery/README.md), [Ink Tasks](../ink-tasks/README.md), [Ink Calendar](../ink-calendar/README.md), [Ink Notes](../ink-notes/README.md) and [Ink Music](../ink-music/README.md). It shows chats a page at a time and uses the Telegram API through [TDLib](https://github.com/tdlib/td), Telegram's own library. It is not affiliated with Telegram.

Every pixel is pure black or white, with no antialiasing and no animations.

[Русская версия ниже](#ink-chats-1)

## Features

- Private chats, groups and channels. A chat opens on its first unread message, and only the messages shown are marked as read.
- Tabs: All, Favorites, Private, Groups, Channels and your Telegram folders. A new tab with chosen chats is a folder, so it appears on your other devices too; favorites stay on the phone. Tabs can be reordered and hidden; the app opens on the first one. An icon chosen for a folder is shown on its tab and shared with your other devices.
- Text messages, replies, copying, deleting one message or the whole conversation, drafts shared with other devices, «sent» and «read» marks.
- Buttons under messages: links, proxies and answers to bots. A bot's own keyboard stands above the message field. Games, payments and mini apps do not open.
- Stickers as still black and white pictures. Photos in black and white, full screen with zoom. Files such as PDF are downloaded, opened in another app or saved to Downloads. Videos open in another app.
- Voice messages: listening at 1×, 1.5× and 2×, and recording.
- Search across your chats, messages, and public groups and channels, which can be joined from their page; and search within a chat.
- Proxies: MTProto, SOCKS5 and HTTP, set before logging in or later, from a `tg://` or `t.me` link or by hand. While a proxy is on, the app connects to Telegram only through it, and a shield on the main screen shows whether it works.
- Notifications without Google services, over a connection the app keeps open itself.
- Settings for text size, font weight, button corners, colors, lists, tab labels and vibration are shared with the other Ink apps.

There are no calls, stories, secret chats or moving pictures, and stickers cannot be sent. A new account can only be created in the official app.

Telegram shows sponsored messages in channels and obliges every client to show them; Ink Chats puts one below the last post. I get nothing from them, and the app has no ads or payments of its own.

See [PRIVACY.md](PRIVACY.md) for what is kept and sent where.

## Installation

The app is still in development and has no release yet: until then it can only be built from source. Requires Android 11 or newer and a 64-bit ARM phone.

- **GitHub:** download `InkChats-<version>-release.apk` from [Releases](https://github.com/AndreyGladkov/ink/releases).
- **[Obtainium](https://github.com/ImranR98/Obtainium):** add `https://github.com/AndreyGladkov/ink` as an app and set "Filter release titles by regular expression" to `^Ink Chats `, because the repository also publishes other apps.

Signing certificate SHA-256: `33:28:3D:E5:06:0D:BD:AC:D0:9C:DD:9B:C2:B7:ED:EE:FD:42:76:84:8F:C3:33:A8:85:30:78:95:67:F5:5E:C7`.

## Building

1. Build TDLib from its pinned commit. It needs the Android NDK 28.0.13004108, CMake, Ninja, gperf, PHP, Perl and a JDK:

   ```
   ANDROID_HOME=<Android SDK> ink-chats/tdlib/build.sh
   ```

   The script applies [no-connections-around-proxy.patch](tdlib/no-connections-around-proxy.patch): without it, TDLib tries to reach Telegram directly when a proxy does not answer.
2. Get your own `api_id` and `api_hash` at [my.telegram.org](https://my.telegram.org) and put them into `local.properties` as `telegram.apiId` and `telegram.apiHash`. Without them the app builds but cannot log in.
3. Build the app:

   ```
   ./gradlew :ink-chats:testDebugUnitTest :ink-chats:lintRelease :ink-chats:assembleRelease
   ```

Release signing is read from `local.properties` (`signing.chats.storeFile`, `signing.chats.storePassword`, `signing.chats.keyAlias`, `signing.chats.keyPassword`); without these keys the release APK is built unsigned.

## License

Ink Chats is free software under the [GNU General Public License v3](LICENSE).

Bundled components: TDLib (Boost Software License 1.0), OpenSSL 3 (Apache License 2.0), AndroidX Core (Apache License 2.0), Noto Emoji font (SIL Open Font License 1.1) and Material icons (Apache License 2.0).

---

## Ink Chats

Неофициальный клиент Telegram для Android-телефонов с e-ink экраном, сделан под Hisense A9 и выглядит и ведёт себя как [Ink Phone](../ink-phone/README.md#ink-phone-1), [Ink Messages](../ink-messages/README.md#ink-messages-1), [Ink Clock](../ink-clock/README.md#ink-clock-1), [Ink Calculator](../ink-calculator/README.md#ink-calculator-1), [Ink Launcher](../ink-launcher/README.md#ink-launcher-1), [Ink Weather](../ink-weather/README.md#ink-weather-1), [Ink Gallery](../ink-gallery/README.md#ink-gallery-1), [Ink Tasks](../ink-tasks/README.md#ink-tasks-1), [Ink Calendar](../ink-calendar/README.md#ink-calendar-1), [Ink Notes](../ink-notes/README.md#ink-notes-1) и [Ink Music](../ink-music/README.md#ink-music-1). Показывает чаты страницами и использует Telegram API через [TDLib](https://github.com/tdlib/td), библиотеку самого Telegram. С Telegram не связан.

Каждый пиксель чисто чёрный или белый, без сглаживания и анимаций.

- Личные чаты, группы и каналы. Чат открывается на первом непрочитанном сообщении, прочитанными отмечаются только показанные.
- Вкладки: «Все», «Избранное», «Личные», «Группы», «Каналы» и ваши папки Telegram. Новая вкладка с выбранными чатами — это папка, она появится и на других устройствах; избранное хранится на телефоне. Порядок вкладок можно менять, лишние скрыть; приложение открывается на первой. Значок, выбранный для папки, виден на вкладке и на других устройствах.
- Текстовые сообщения, ответы, копирование, удаление сообщения или всей переписки, общие с другими устройствами черновики, отметки «отправлено» и «прочитано».
- Кнопки под сообщениями: ссылки, прокси и ответы ботам. Клавиатура бота стоит над полем сообщения. Игры, оплата и мини-приложения не открываются.
- Стикеры неподвижными чёрно-белыми картинками. Фото в чёрно-белом, на весь экран и с увеличением. Файлы, например PDF, скачиваются, открываются в другом приложении или сохраняются в «Загрузки». Видео открываются в другом приложении.
- Голосовые: слушать на 1×, 1,5× и 2× и записывать.
- Поиск по своим чатам, сообщениям и публичным группам и каналам, куда можно вступить прямо с их страницы, и поиск внутри чата.
- Прокси MTProto, SOCKS5 и HTTP: до входа или потом, по ссылке `tg://` и `t.me` или вручную. Пока прокси включён, приложение подключается к Telegram только через него, а щит на главном экране показывает, есть ли связь.
- Уведомления без сервисов Google: приложение само держит соединение.
- Настройки размера текста, толщины шрифта, скругления кнопок, цветов, списков, подписей вкладок и вибрации — общие с другими приложениями Ink.

Нет звонков, историй, секретных чатов и движущихся картинок, стикеры нельзя отправлять. Новый аккаунт можно создать только в официальном приложении.

Telegram показывает в каналах рекламу и обязывает все клиенты её показывать; Ink Chats ставит одно объявление под последним постом. Я ничего с неё не получаю, своей рекламы и платежей в приложении нет.

Что хранится и куда отправляется — в [PRIVACY.md](PRIVACY.md).

### Установка

Приложение ещё в разработке, релиза нет: пока его можно только собрать из исходников. Нужен Android 11 или новее и 64-битный ARM-телефон.

- **GitHub:** скачайте `InkChats-<версия>-release.apk` в [Releases](https://github.com/AndreyGladkov/ink/releases).
- **[Obtainium](https://github.com/ImranR98/Obtainium):** добавьте `https://github.com/AndreyGladkov/ink` и в поле «Filter release titles by regular expression» укажите `^Ink Chats ` — в репозитории публикуются и другие приложения.

SHA-256 сертификата подписи: `33:28:3D:E5:06:0D:BD:AC:D0:9C:DD:9B:C2:B7:ED:EE:FD:42:76:84:8F:C3:33:A8:85:30:78:95:67:F5:5E:C7`.
