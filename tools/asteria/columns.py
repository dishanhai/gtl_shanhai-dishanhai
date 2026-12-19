"""Lossless release encoding for the baked ASTERIA tables. Only the standard library is required."""
import lzma
import struct


# Keep the original big-endian eight-byte header. Store the first byte of every
# record together, then the second byte of every record, and so on. Record order
# (especially equal-time faces on the asteroid) must survive the round trip.
WIDTH = {b"ASR1": 16, b"ASD1": 6, b"ASB1": 7, b"ASC1": 8}


def dimensions(data):
    magic, count = struct.unpack_from(">4sI", data)
    width = WIDTH.get(magic)
    limit = 96**3 if magic == b"ASD1" else 512000
    if not width or not 0 < count <= limit or len(data) != 8 + width * count:
        raise ValueError("Invalid ASTERIA table")
    return width, count


def encode(rows):
    width, _ = dimensions(rows)
    columns = rows[:8] + b"".join(rows[8+i::width] for i in range(width))
    # The columns no longer have fixed-width record boundaries. One position
    # state also keeps this stream cheap to decode with the embedded XZ reader.
    return lzma.compress(columns, filters=[
        {"id": lzma.FILTER_LZMA2, "preset": 6, "dict_size": 1 << 20, "pb": 0},
    ])


def decode(packed):
    decoder = lzma.LZMADecompressor(format=lzma.FORMAT_XZ, memlimit=2 << 20)
    columns = decoder.decompress(packed, max_length=8 + 512000 * 16)
    if not decoder.eof or decoder.unused_data:
        raise ValueError("Invalid ASTERIA XZ stream")
    width, count = dimensions(columns)
    rows = bytearray(len(columns))
    rows[:8] = columns[:8]
    for i in range(width):
        rows[8+i::width] = columns[8+i*count:8+(i+1)*count]
    return bytes(rows)
