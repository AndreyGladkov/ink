# /// script
# requires-python = ">=3.10"
# dependencies = ["pillow>=10"]
# ///
import argparse
import importlib.util
import json
import math
import re
import subprocess
import tempfile
import time
from pathlib import Path
from xml.sax.saxutils import escape, unescape

from PIL import Image, ImageDraw

HERE = Path(__file__).resolve().parent
PHONE_SCREENSHOTS = HERE.parents[2] / "ink-phone" / "fastlane" / "screenshots"
METADATA = HERE.parent / "metadata" / "android"
PACKAGE = "io.github.andreygladkov.inkmusic.debug"
ACTIVITY = f"{PACKAGE}/io.github.andreygladkov.inkmusic.MainActivity"
PREFS = "shared_prefs/ink_music.xml"
ENTITIES = {"&quot;": '"', "&apos;": "'", "&#10;": "\n"}
MUSIC_DIR, BOOKS_DIR = "Music", "Audiobooks"

# Public-domain works only, so no real record or edition is shown. Each album is
# (folder, artist, album, cover, tracks as (title, seconds)); its cover is drawn by draw_cover.
# Each book is (folder or file, author, chapter title pattern, chapter minutes, place), where place is
# None for a new book, "finished", or (chapter number, minutes into it, speed).
LOCALES = {
    "en": dict(
        folder="en-US", app_locale="en-US", choose="Choose folder…", sleep="Sleep: off", search="Search",
        query="Allegro", found="Spring: I. Allegro", settings="Settings", play="Play", books="Books", albums="Albums", album="Goldberg Variations", track="Variatio 3",
        book="The Time Machine",
        albums_list=[
            ("Bach", "Johann Sebastian Bach", "Goldberg Variations", "rings",
             [("Aria", 232), ("Variatio 1", 118), ("Variatio 2", 101), ("Variatio 3", 296), ("Variatio 4", 63),
              ("Variatio 5", 89), ("Variatio 6", 79), ("Variatio 7", 103)]),
            ("Beethoven", "Ludwig van Beethoven", "Piano Sonatas", "stripes",
             [("Moonlight Sonata: I. Adagio sostenuto", 362), ("Moonlight Sonata: II. Allegretto", 131),
              ("Moonlight Sonata: III. Presto agitato", 423), ("Pathétique: I. Grave – Allegro di molto", 528)]),
            ("Chopin", "Frédéric Chopin", "Nocturnes", "moon",
             [("Nocturne Op. 9 No. 1", 333), ("Nocturne Op. 9 No. 2", 271), ("Nocturne Op. 9 No. 3", 412),
              ("Nocturne Op. 15 No. 1", 263)]),
            ("Satie", "Erik Satie", "Gymnopédies", "grid",
             [("Gymnopédie No. 1", 205), ("Gymnopédie No. 2", 168), ("Gymnopédie No. 3", 152)]),
            ("Tchaikovsky", "Pyotr Ilyich Tchaikovsky", "The Nutcracker", "star",
             [("Overture", 207), ("March", 142), ("Dance of the Sugar Plum Fairy", 109), ("Russian Dance", 63),
              ("Waltz of the Flowers", 401)]),
            ("Vivaldi", "Antonio Vivaldi", "The Four Seasons", "sun",
             [("Spring: I. Allegro", 201), ("Spring: II. Largo", 158), ("Spring: III. Allegro", 247),
              ("Summer: I. Allegro non molto", 323), ("Summer: III. Presto", 172)]),
        ],
        playlist=("Evening", ["Chopin/02 Nocturne Op. 9 No. 2.mp3", "Satie/01 Gymnopédie No. 1.mp3",
                              "Bach/01 Aria.mp3"]),
        books_list=[
            ("Alice's Adventures in Wonderland.m4b", "Lewis Carroll", None, 74, None),
            ("Moby-Dick", "Herman Melville", "Chapter {}", 12, None),
            ("Pride and Prejudice", "Jane Austen", "Chapter {}", 9, (5, 4, 1.25)),
            ("The Adventures of Sherlock Holmes", "Arthur Conan Doyle", "Story {}", 10, "finished"),
            ("The Time Machine", "H. G. Wells", "Chapter {}", 11, (3, 6, 1.5)),
        ],
    ),
    "ru": dict(
        folder="ru", app_locale="ru-RU", choose="Выбрать папку…", sleep="Сон: выкл", search="Поиск",
        query="Allegro", found="Весна: I. Allegro", settings="Настройки", play="Играть", books="Книги", albums="Альбомы", album="Гольдберг-вариации", track="Вариация 3",
        book="Капитанская дочка",
        albums_list=[
            ("Бах", "Иоганн Себастьян Бах", "Гольдберг-вариации", "rings",
             [("Ария", 232), ("Вариация 1", 118), ("Вариация 2", 101), ("Вариация 3", 296), ("Вариация 4", 63),
              ("Вариация 5", 89), ("Вариация 6", 79), ("Вариация 7", 103)]),
            ("Бетховен", "Людвиг ван Бетховен", "Фортепианные сонаты", "stripes",
             [("Лунная соната: I. Adagio sostenuto", 362), ("Лунная соната: II. Allegretto", 131),
              ("Лунная соната: III. Presto agitato", 423), ("Патетическая: I. Grave – Allegro di molto", 528)]),
            ("Вивальди", "Антонио Вивальди", "Времена года", "sun",
             [("Весна: I. Allegro", 201), ("Весна: II. Largo", 158), ("Весна: III. Allegro", 247),
              ("Лето: I. Allegro non molto", 323), ("Лето: III. Presto", 172)]),
            ("Сати", "Эрик Сати", "Гимнопедии", "grid",
             [("Гимнопедия № 1", 205), ("Гимнопедия № 2", 168), ("Гимнопедия № 3", 152)]),
            ("Чайковский", "Пётр Ильич Чайковский", "Щелкунчик", "star",
             [("Увертюра", 207), ("Марш", 142), ("Танец Феи Драже", 109), ("Трепак", 63), ("Вальс цветов", 401)]),
            ("Шопен", "Фредерик Шопен", "Ноктюрны", "moon",
             [("Ноктюрн op. 9 № 1", 333), ("Ноктюрн op. 9 № 2", 271), ("Ноктюрн op. 9 № 3", 412),
              ("Ноктюрн op. 15 № 1", 263)]),
        ],
        playlist=("Вечер", ["Шопен/02 Ноктюрн op. 9 № 2.mp3", "Сати/01 Гимнопедия № 1.mp3", "Бах/01 Ария.mp3"]),
        books_list=[
            ("Герой нашего времени", "Михаил Лермонтов", "Глава {}", 14, "finished"),
            ("Записки охотника", "Иван Тургенев", "Рассказ {}", 10, None),
            ("Каштанка.m4b", "Антон Чехов", None, 58, None),
            ("Капитанская дочка", "Александр Пушкин", "Глава {}", 11, (3, 6, 1.5)),
            ("Мёртвые души", "Николай Гоголь", "Глава {}", 12, (5, 4, 1.25)),
        ],
    ),
}
CHAPTERS = 8
COVER_COLORS = {
    "rings": ("#1d3557", "#f1faee"), "stripes": ("#6d2e46", "#ecd5bb"), "moon": ("#14213d", "#fca311"),
    "grid": ("#e9edc9", "#344e41"), "star": ("#7f1d1d", "#fde68a"), "sun": ("#a7c957", "#bc4749"),
    "book": ("#3d405b", "#f4f1de"),
}


def track_file(number, title):
    """Shared storage refuses the characters FAT does not allow in a file name."""
    return f"{number:02d} {re.sub(r'[\\/:*?\"<>|]', ' -', title)}.mp3"


def chapter_files(book):
    folder, _, pattern, _, _ = book
    if pattern is None:
        return [folder]
    return [f"{folder}/{track_file(n, pattern.format(n))}" for n in range(1, CHAPTERS + 1)]


def book_title(book):
    return book[0].removesuffix(".m4b")


def book_places(books):
    """The app's book_places preference: where each book was left, keyed by its path in the books folder."""
    places = {}
    for book in books:
        place, files = book[4], chapter_files(book)
        if place == "finished":
            places[book[0]] = dict(chapter=files[-1], position_ms=0, speed=1.0, finished=True)
        elif place is not None:
            chapter, minutes, speed = place
            places[book[0]] = dict(chapter=files[chapter - 1], position_ms=minutes * 60_000, speed=speed, finished=False)
    return json.dumps(places, ensure_ascii=False, separators=(",", ":"))


def playlist_m3u(entries):
    return "#EXTM3U\n" + "".join(f"{entry}\n" for entry in entries)


def with_pref(xml, kind, name, value):
    """Sets one entry of a SharedPreferences file, replacing the one already there."""
    if kind == "string":
        entry = f'<string name="{name}">{escape(value)}</string>'
    else:
        entry = f'<{kind} name="{name}" value="{str(value).lower() if kind == "boolean" else value}" />'
    xml = re.sub(rf'\s*<(\w+) name="{re.escape(name)}"(?: value="[^"]*" />|>.*?</\1>)', "", xml, flags=re.S)
    return xml.replace("</map>", f"    {entry}\n</map>")


def draw_cover(style, path, size=600):
    background, ink = COVER_COLORS[style]
    image = Image.new("RGB", (size, size), background)
    draw = ImageDraw.Draw(image)
    middle = size // 2
    if style == "rings":
        for radius in range(40, middle, 40):
            draw.ellipse((middle - radius, middle - radius, middle + radius, middle + radius), outline=ink, width=12)
    elif style == "stripes":
        for x in range(-size, size, 60):
            draw.polygon([(x, size), (x + 30, size), (x + 30 + size, 0), (x + size, 0)], fill=ink)
    elif style == "moon":
        draw.ellipse((150, 120, 450, 420), fill=ink)
        draw.ellipse((220, 90, 520, 390), fill=background)
        for x, y in [(110, 480), (470, 470), (300, 520), (520, 160)]:
            draw.ellipse((x - 8, y - 8, x + 8, y + 8), fill=ink)
    elif style == "grid":
        for index in range(0, size, 100):
            draw.rectangle((index + 20, 20, index + 70, size - 20), fill=ink if index % 200 == 0 else background)
            draw.line((0, index + 50, size, index + 50), fill=ink, width=6)
    elif style == "star":
        points = [(middle + (230 if n % 2 == 0 else 95) * math.sin(n * math.pi / 5),
                   middle - (230 if n % 2 == 0 else 95) * math.cos(n * math.pi / 5)) for n in range(10)]
        draw.polygon(points, fill=ink)
    elif style == "sun":
        draw.ellipse((middle - 110, middle - 110, middle + 110, middle + 110), fill=ink)
        for n in range(12):
            angle = n * math.pi / 6
            draw.line((middle + 150 * math.cos(angle), middle + 150 * math.sin(angle),
                       middle + 260 * math.cos(angle), middle + 260 * math.sin(angle)), fill=ink, width=24)
    else:
        draw.rectangle((70, 70, size - 70, size - 70), outline=ink, width=14)
        for y in range(200, 420, 50):
            draw.line((150, y, size - 150, y), fill=ink, width=10)
    image.save(path)


def silent_audio(path, seconds, tags, cover=None):
    command = ["ffmpeg", "-loglevel", "error", "-y", "-f", "lavfi", "-i", "anullsrc=r=8000:cl=mono"]
    if cover is not None:
        command += ["-i", str(cover), "-map", "0:a", "-map", "1:v", "-c:v", "png" if path.suffix == ".mp3" else "mjpeg",
                    "-disposition:v", "attached_pic"]
    command += ["-t", str(seconds), "-b:a", "8k"]
    if path.suffix == ".mp3":
        command += ["-c:a", "libmp3lame", "-id3v2_version", "3"]
    else:
        command += ["-c:a", "aac", "-f", "mp4"]
    for key, value in tags.items():
        command += ["-metadata", f"{key}={value}"]
    path.parent.mkdir(parents=True, exist_ok=True)
    subprocess.run([*command, str(path)], check=True)


def build_library(texts, root):
    music, books = root / MUSIC_DIR, root / BOOKS_DIR
    for folder, artist, album, cover, tracks in texts["albums_list"]:
        picture = root / f"{cover}.png"
        draw_cover(cover, picture)
        for number, (title, seconds) in enumerate(tracks, start=1):
            tags = dict(title=title, artist=artist, album_artist=artist, album=album, track=number)
            silent_audio(music / folder / track_file(number, title), seconds, tags, picture)
    name, entries = texts["playlist"]
    (music / f"{name}.m3u").write_text(playlist_m3u(entries), encoding="utf-8")
    picture = root / "book.png"
    draw_cover("book", picture)
    for book in texts["books_list"]:
        _, author, pattern, minutes, _ = book
        files = chapter_files(book)
        for number, file in enumerate(files, start=1):
            title = book_title(book) if pattern is None else pattern.format(number)
            tags = dict(title=title, artist=author, album=book_title(book), track=number)
            silent_audio(books / file, minutes * 60, tags, picture)


def load_phone_script():
    """Ink Phone's script already drives the emulator and cleans the status bar."""
    spec = importlib.util.spec_from_file_location("phone_screenshots", PHONE_SCREENSHOTS / "make_screenshots.py")
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


phone = load_phone_script()


class Music(phone.Device):
    def prepare(self, app_locale):
        self.shell(f"pm clear {PACKAGE}")
        self.shell(f"cmd locale set-app-locales {PACKAGE} --locales {app_locale}")
        self.shell("settings put secure icon_blacklist satellite,location,rotate,mobile,wifi,airplane,ethernet,connected_display,vpn")

    def push_library(self, root):
        self.shell(f"rm -rf /sdcard/{MUSIC_DIR} /sdcard/{BOOKS_DIR}")
        for name in (MUSIC_DIR, BOOKS_DIR):
            self.adb("push", str(root / name), "/sdcard/")

    def nodes(self):
        found = []
        for node in re.findall(r"<node [^>]*>", self.ui()):
            bounds = tuple(map(int, re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', node).groups()))
            found += [(unescape(label, ENTITIES), bounds) for label in re.findall(r' (?:text|content-desc)="([^"]+)"', node)]
        return found

    def labels(self):
        return [label for label, _ in self.nodes()]

    def label_starting(self, prefix, seconds=60):
        """A row of two lines is one label, its lines joined by a newline."""
        for _ in range(seconds):
            found = next((label for label in self.labels() if label.startswith(prefix)), None)
            if found is not None:
                return found
            time.sleep(1)
        raise RuntimeError(f"nothing starting with {prefix!r} showed up")

    def tap_starting(self, prefix):
        self.label_starting(prefix)
        left, top, right, bottom = next(bounds for label, bounds in self.nodes() if label.startswith(prefix))
        self.shell(f"input tap {(left + right) // 2} {(top + bottom) // 2}")
        time.sleep(2)

    def choose_folder(self, name):
        """Drives the system folder picker, which opens in the folder chosen last."""
        self.label_starting("USE THIS FOLDER")
        if name not in self.labels():
            self.tap(text=re.search(r'text="([^"]+)" resource-id="[^"]*breadcrumb_text"', self.ui()).group(1))
        self.tap(text=name)
        self.tap(text="USE THIS FOLDER")
        self.tap(text="ALLOW")
        time.sleep(3)

    def set_prefs(self, *entries):
        self.shell(f"am force-stop {PACKAGE}")
        xml = self.shell(f"run-as {PACKAGE} cat {PREFS}")
        for kind, name, value in entries:
            xml = with_pref(xml, kind, name, value)
        path = self.push_text(xml, "ink_music.xml")
        self.shell(f"run-as {PACKAGE} sh -c 'cat {path} > {PREFS}'")

    def open_app(self):
        self.shell(f"am force-stop {PACKAGE}")
        self.shell(f"am start -W -n {ACTIVITY}")
        time.sleep(3)

    def pause(self):
        """The playing player ticks every second, so uiautomator never finds the screen idle to tap it."""
        time.sleep(3)
        self.shell("input keyevent KEYCODE_MEDIA_PAUSE")
        time.sleep(2)

    def hide_keyboard(self):
        if "mInputShown=true" in self.shell("dumpsys input_method"):
            self.back()

    def back(self):
        self.shell("input keyevent KEYCODE_BACK")
        time.sleep(2)


def shoot(device, locale):
    texts = LOCALES[locale]
    out = METADATA / texts["folder"] / "images" / "phoneScreenshots"
    out.mkdir(parents=True, exist_ok=True)
    light, dark = PHONE_SCREENSHOTS / "data" / "status-light.png", PHONE_SCREENSHOTS / "data" / "status-dark.png"

    def shot(number, reference=light):
        device.screenshot(out / f"{number}.png", reference)

    with tempfile.TemporaryDirectory() as root:
        build_library(texts, Path(root))
        device.prepare(texts["app_locale"])
        device.push_library(Path(root))

    device.open_app()
    device.tap(text=texts["choose"])
    device.choose_folder(MUSIC_DIR)
    device.tap(text=texts["books"])
    device.tap(text=texts["choose"])
    device.choose_folder(BOOKS_DIR)
    device.set_prefs(("string", "book_places", book_places(texts["books_list"])))

    device.open_app()
    device.label_starting(texts["book"])
    shot(5)
    device.tap_starting(texts["book"])
    device.pause()
    device.tap(text=texts["sleep"])
    device.tap_starting(texts["sleep"].split(":")[0] + ":")
    shot(6)

    device.back()
    device.tap(text=texts["albums"])
    device.tap_starting(texts["album"])
    device.tap_starting(texts["track"])
    device.pause()
    device.set_prefs(("long", "playback_position_ms", 83_000), ("string", "last_tab", "FOLDERS"))

    device.open_app()
    device.label_starting(texts["track"])
    shot(1)
    device.tap(text=texts["albums"])
    shot(2)
    device.tap_starting(texts["album"])
    shot(3)
    device.back()
    device.tap_starting(texts["track"])
    device.label_starting(texts["play"])
    shot(4)

    device.back()
    device.tap(desc=texts["search"])
    device.shell(f"input text {texts['query']}")
    device.label_starting(texts["found"])
    device.hide_keyboard()
    shot(7)

    device.open_app()
    device.tap(desc=texts["settings"])
    shot(8)

    device.set_prefs(("boolean", "style_inverted", True))
    device.open_app()
    device.tap_starting(texts["track"])
    device.label_starting(texts["play"])
    shot(9, dark)
    device.set_prefs(("boolean", "style_inverted", False))
    device.shell(f"am force-stop {PACKAGE}")


def main():
    parser = argparse.ArgumentParser(
        description="Retake the store screenshots on an emulator: the 824x1648, 360 dpi AVD (ink_a9_shots) with the "
                    "Ink Music debug build installed and ffmpeg on the PATH. The app's data and the Music and "
                    "Audiobooks folders of the emulator are replaced by silent sample tracks and books.",
    )
    parser.add_argument("locales", nargs="*", metavar="locale", help="en, ru; both by default")
    parser.add_argument("--serial", default="emulator-5554")
    args = parser.parse_args()
    locales = args.locales or list(LOCALES)
    unknown = [locale for locale in locales if locale not in LOCALES]
    if unknown:
        parser.error(f"unknown locale: {', '.join(unknown)}")
    device = Music(args.serial)
    for locale in locales:
        shoot(device, locale)


if __name__ == "__main__":
    main()
