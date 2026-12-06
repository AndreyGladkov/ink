import json
import tempfile
import unittest
import xml.etree.ElementTree as ElementTree
from pathlib import Path

from PIL import Image

import make_screenshots as shots

PREFS = """<?xml version='1.0' encoding='utf-8' standalone='yes' ?>
<map>
    <string name="music_tree">content://tree/Music</string>
    <long name="playback_position_ms" value="1234" />
</map>
"""


class BooksTest(unittest.TestCase):
    def test_a_book_is_left_at_its_chapter_and_minute_finished_or_not_started(self):
        books = [
            ("Dune", "Frank Herbert", "Chapter {}", 10, (3, 6, 1.5)),
            ("Emma.m4b", "Jane Austen", None, 60, "finished"),
            ("Ulysses", "James Joyce", "Part {}", 10, None),
        ]
        self.assertEqual({
            "Dune": dict(chapter="Dune/03 Chapter 3.mp3", position_ms=360_000, speed=1.5, finished=False),
            "Emma.m4b": dict(chapter="Emma.m4b", position_ms=0, speed=1.0, finished=True),
        }, json.loads(shots.book_places(books)))

    def test_the_opened_book_is_one_being_listened_to(self):
        for texts in shots.LOCALES.values():
            book = next(book for book in texts["books_list"] if shots.book_title(book) == texts["book"])
            self.assertIsInstance(book[4], tuple)

    def test_a_single_file_is_its_own_chapter(self):
        self.assertEqual(["Каштанка.m4b"], shots.chapter_files(("Каштанка.m4b", "Антон Чехов", None, 58, None)))
        self.assertEqual("Каштанка", shots.book_title(("Каштанка.m4b", "Антон Чехов", None, 58, None)))


class MusicTest(unittest.TestCase):
    def test_a_file_name_keeps_to_what_shared_storage_allows(self):
        self.assertEqual("04 Summer - I. Allegro.mp3", shots.track_file(4, "Summer: I. Allegro"))

    def test_the_playlist_names_tracks_that_are_there(self):
        for texts in shots.LOCALES.values():
            files = {f"{folder}/{shots.track_file(number, title)}"
                     for folder, _, _, _, tracks in texts["albums_list"]
                     for number, (title, _) in enumerate(tracks, start=1)}
            _, entries = texts["playlist"]
            self.assertLessEqual(set(entries), files)
            self.assertTrue(shots.playlist_m3u(entries).startswith("#EXTM3U\n"))

    def test_the_opened_album_track_and_search_are_there(self):
        for texts in shots.LOCALES.values():
            album = next(album for album in texts["albums_list"] if album[2] == texts["album"])
            self.assertIn(texts["track"], [title for title, _ in album[4]])
            titles = [title for *_, tracks in texts["albums_list"] for title, _ in tracks]
            self.assertIn(texts["found"], titles)
            self.assertIn(texts["query"], texts["found"])
            self.assertTrue(texts["query"].isascii(), "adb input text types ASCII only")

    def test_every_cover_is_drawn_in_colour(self):
        styles = {album[3] for texts in shots.LOCALES.values() for album in texts["albums_list"]} | {"book"}
        with tempfile.TemporaryDirectory() as folder:
            for style in styles:
                path = Path(folder) / f"{style}.png"
                shots.draw_cover(style, path)
                self.assertGreater(len(Image.open(path).getcolors(1 << 16)), 1, style)


class PrefsTest(unittest.TestCase):
    def test_an_entry_is_replaced_and_others_are_kept(self):
        xml = shots.with_pref(PREFS, "long", "playback_position_ms", 83_000)
        xml = shots.with_pref(xml, "boolean", "style_inverted", True)
        xml = shots.with_pref(xml, "string", "book_places", '{"Война & мир":1}')
        root = ElementTree.fromstring(xml)
        self.assertEqual(["83000"], [e.get("value") for e in root.findall("long[@name='playback_position_ms']")])
        self.assertEqual("true", root.find("boolean[@name='style_inverted']").get("value"))
        self.assertEqual('{"Война & мир":1}', root.find("string[@name='book_places']").text)
        self.assertEqual("content://tree/Music", root.find("string[@name='music_tree']").text)

    def test_a_string_is_replaced_too(self):
        xml = shots.with_pref(shots.with_pref(PREFS, "string", "last_tab", "BOOKS"), "string", "last_tab", "FOLDERS")
        self.assertEqual(["FOLDERS"], [e.text for e in ElementTree.fromstring(xml).findall("string[@name='last_tab']")])


if __name__ == "__main__":
    unittest.main()
