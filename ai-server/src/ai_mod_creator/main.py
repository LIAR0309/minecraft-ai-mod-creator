from __future__ import annotations

import logging

import uvicorn

from ai_mod_creator.api.app import create_app
from ai_mod_creator.config.settings import get_settings


def run() -> None:
    settings = get_settings()
    logging.basicConfig(
        level=logging.INFO,
        format="%(asctime)s %(levelname)s %(name)s %(message)s",
    )
    uvicorn.run(
        create_app(settings),
        host=settings.host,
        port=settings.port,
        log_config=None,
    )


app = create_app()


if __name__ == "__main__":
    run()

