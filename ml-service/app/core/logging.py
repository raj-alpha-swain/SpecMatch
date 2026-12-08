"""One log format for the whole service (structured JSON logging is a Day 8 upgrade)."""

import logging


def configure_logging(level: str) -> None:
    logging.basicConfig(
        level=level.upper(),
        format="%(asctime)s %(levelname)-5s [%(name)s] %(message)s",
    )
