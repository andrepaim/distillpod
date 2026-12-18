"""Run with uv run --with pillow python -m unittest discover -s store/play."""
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest
from unittest.mock import patch

from PIL import Image, ImageDraw, ImageFont

import compose


class ScreenshotTest(unittest.TestCase):
    def render(self, height=2316, **options):
        with TemporaryDirectory() as folder:
            root = Path(folder)
            source = Image.new("RGB", (1080, height), "blue")
            draw = ImageDraw.Draw(source)
            draw.rectangle((0, 0, 1079, 99), fill="red")  # private status bar
            draw.rectangle((0, height - 50, 1079, height - 1), fill="lime")
            source.save(root / "test.png")
            shot = dict(id="example", img="test.png", head="Now playing", **options)
            with patch.multiple(compose, RAW=root, O=root,
                                font=lambda name, size: ImageFont.load_default(size=size),
                                glow=lambda image, *args: image):
                with Image.open(compose.screenshot(shot, 1)) as image:
                    return image.copy()

    def test_short_and_long_captions_keep_the_same_complete_phone(self):
        bounds = []
        for caption in ("One line", "Line one\nLine two"):
            image = self.render(sub=caption)
            self.assertEqual(("RGB", (1080, 1920)), (image.mode, image.size))
            column = [image.getpixel((540, y)) for y in range(image.height)]
            self.assertNotIn((255, 0, 0), column)
            self.assertTrue((0, 255, 0) in column, "missing bottom of screen")
            self.assertEqual(column[-64:], [(15, 14, 13)] * 64)
            bounds.append((column.index((0, 0, 255)), column.index((0, 255, 0))))
        self.assertEqual(bounds[0], bounds[1])

    def test_taller_capture_fits_even_with_a_large_requested_width(self):
        image = self.render(height=2800, phone_w=900, sub="One\nTwo\nThree")
        self.assertTrue(any(image.getpixel((540, y)) == (0, 255, 0) for y in range(image.height)),
                        "missing bottom of tall screen")

    def test_reject_caption_that_leaves_no_space(self):
        with self.assertRaises(ValueError):
            self.render(sub="More text\n" * 40)
