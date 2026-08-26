from io import BytesIO

import pytest
from PIL import Image

from ai_mod_creator.textures.processor import TextureProcessor, TextureValidationError


def test_texture_conversion(png_bytes):
    result = TextureProcessor().process(png_bytes)
    with Image.open(BytesIO(result)) as image:
        assert image.mode == "RGBA"
        assert image.size == (32, 32)
        assert image.format == "PNG"


def test_invalid_png_is_rejected():
    with pytest.raises(TextureValidationError):
        TextureProcessor().process(b"not a png")


def test_fully_transparent_image_is_rejected():
    stream = BytesIO()
    Image.new("RGBA", (16, 16), (0, 0, 0, 0)).save(stream, "PNG")
    with pytest.raises(TextureValidationError, match="fully transparent"):
        TextureProcessor().process(stream.getvalue())

