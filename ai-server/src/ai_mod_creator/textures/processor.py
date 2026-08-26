from __future__ import annotations

from io import BytesIO

from PIL import Image, ImageChops, UnidentifiedImageError


class TextureValidationError(ValueError):
    code = "TEXTURE_INVALID"


class TextureProcessor:
    MAX_INPUT_BYTES = 25 * 1024 * 1024
    MAX_INPUT_PIXELS = 4096 * 4096
    OUTPUT_SIZE = 32

    def process(self, source: bytes) -> bytes:
        if not source or len(source) > self.MAX_INPUT_BYTES:
            raise TextureValidationError("Texture input has an unsafe file size")
        try:
            with Image.open(BytesIO(source)) as opened:
                opened.verify()
            with Image.open(BytesIO(source)) as opened:
                if opened.width * opened.height > self.MAX_INPUT_PIXELS:
                    raise TextureValidationError("Texture dimensions are too large")
                image = opened.convert("RGBA")
        except (UnidentifiedImageError, OSError) as error:
            raise TextureValidationError("Texture is not a valid image") from error

        image = self._square_with_transparent_padding(self._trim_transparent_border(image))
        image = image.resize((self.OUTPUT_SIZE, self.OUTPUT_SIZE), Image.Resampling.NEAREST)
        output = BytesIO()
        image.save(output, format="PNG", optimize=False)
        result = output.getvalue()
        if not result.startswith(b"\x89PNG\r\n\x1a\n"):
            raise TextureValidationError("Texture encoder did not produce PNG")
        return result

    @staticmethod
    def _trim_transparent_border(image: Image.Image) -> Image.Image:
        alpha = image.getchannel("A")
        bbox = ImageChops.difference(alpha, Image.new("L", alpha.size, 0)).getbbox()
        if bbox is None:
            raise TextureValidationError("Texture is fully transparent")
        return image.crop(bbox)

    @staticmethod
    def _square_with_transparent_padding(image: Image.Image) -> Image.Image:
        side = max(image.size)
        padding = max(2, side // 10)
        canvas_side = side + (padding * 2)
        canvas = Image.new("RGBA", (canvas_side, canvas_side), (0, 0, 0, 0))
        x = (canvas_side - image.width) // 2
        y = (canvas_side - image.height) // 2
        canvas.alpha_composite(image, (x, y))
        return canvas

