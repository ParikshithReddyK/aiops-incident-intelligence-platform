import re


UUID_PATTERN = re.compile(
    r"\b[0-9a-f]{8}-"
    r"[0-9a-f]{4}-"
    r"[0-9a-f]{4}-"
    r"[0-9a-f]{4}-"
    r"[0-9a-f]{12}\b"
)

NUMBER_PATTERN = re.compile(r"\d+")

WHITESPACE_PATTERN = re.compile(r"\s+")


def normalize_message(message: str) -> str:
    """
    Convert a raw log message into a normalized template.

    Normalization reduces variation caused by UUIDs,
    numeric identifiers, letter casing, and whitespace.
    """

    normalized = message.casefold()

    normalized = UUID_PATTERN.sub(
        "[uuid]",
        normalized,
    )

    normalized = NUMBER_PATTERN.sub(
        "[num]",
        normalized,
    )

    normalized = WHITESPACE_PATTERN.sub(
        " ",
        normalized,
    )

    return normalized.strip()
