"""Minimal NBT codec (Java edition, big-endian, gzip) for structure templates. No third-party dependency."""
import gzip
import struct

END, BYTE, SHORT, INT, LONG, FLOAT, DOUBLE, BYTE_ARRAY, STRING, LIST, COMPOUND, INT_ARRAY, LONG_ARRAY = range(13)


class Typed:
    """A value with an explicit tag type, for the numbers Python cannot type on its own (byte, short, float...)."""

    def __init__(self, tag, value):
        self.tag = tag
        self.value = value


def byte(v):
    return Typed(BYTE, v)


def short(v):
    return Typed(SHORT, v)


def float_(v):
    return Typed(FLOAT, v)


def double(v):
    return Typed(DOUBLE, v)


def ints(v):
    return Typed(INT_ARRAY, list(v))


def typed_list(tag, items):
    return Typed(LIST, (tag, list(items)))


def _tag_of(value):
    if isinstance(value, Typed):
        return value.tag
    if isinstance(value, bool):
        return BYTE
    if isinstance(value, int):
        return INT
    if isinstance(value, float):
        return DOUBLE
    if isinstance(value, str):
        return STRING
    if isinstance(value, dict):
        return COMPOUND
    if isinstance(value, list):
        return LIST
    raise TypeError(f"no NBT tag for {type(value)}")


def _write_payload(out, tag, value):
    if isinstance(value, Typed):
        value = value.value
    if tag == BYTE:
        out += struct.pack(">b", int(value))
    elif tag == SHORT:
        out += struct.pack(">h", value)
    elif tag == INT:
        out += struct.pack(">i", value)
    elif tag == LONG:
        out += struct.pack(">q", value)
    elif tag == FLOAT:
        out += struct.pack(">f", value)
    elif tag == DOUBLE:
        out += struct.pack(">d", value)
    elif tag == STRING:
        raw = value.encode("utf-8")
        out += struct.pack(">H", len(raw)) + raw
    elif tag == INT_ARRAY:
        out += struct.pack(">i", len(value)) + struct.pack(f">{len(value)}i", *value)
    elif tag == LIST:
        if isinstance(value, tuple):
            item_tag, items = value
        else:
            items = value
            item_tag = _tag_of(items[0]) if items else END
        out += struct.pack(">bi", item_tag, len(items))
        for item in items:
            _write_payload(out, item_tag, item)
    elif tag == COMPOUND:
        for key, item in value.items():
            item_tag = _tag_of(item)
            out += struct.pack(">b", item_tag)
            _write_payload(out, STRING, key)
            _write_payload(out, item_tag, item)
        out += b"\x00"
    else:
        raise ValueError(f"unsupported tag {tag}")


def write(path, root):
    out = bytearray()
    out += b"\x0a"
    _write_payload(out, STRING, "")
    _write_payload(out, COMPOUND, root)
    with open(path, "wb") as raw, gzip.GzipFile(fileobj=raw, mode="wb", compresslevel=9, mtime=0, filename="") as f:
        f.write(bytes(out))


def _read_payload(buf, pos, tag):
    if tag == BYTE:
        return struct.unpack_from(">b", buf, pos)[0], pos + 1
    if tag == SHORT:
        return struct.unpack_from(">h", buf, pos)[0], pos + 2
    if tag == INT:
        return struct.unpack_from(">i", buf, pos)[0], pos + 4
    if tag == LONG:
        return struct.unpack_from(">q", buf, pos)[0], pos + 8
    if tag == FLOAT:
        return struct.unpack_from(">f", buf, pos)[0], pos + 4
    if tag == DOUBLE:
        return struct.unpack_from(">d", buf, pos)[0], pos + 8
    if tag == BYTE_ARRAY:
        n = struct.unpack_from(">i", buf, pos)[0]
        return bytes(buf[pos + 4:pos + 4 + n]), pos + 4 + n
    if tag == STRING:
        n = struct.unpack_from(">H", buf, pos)[0]
        return buf[pos + 2:pos + 2 + n].decode("utf-8"), pos + 2 + n
    if tag == LIST:
        item_tag, n = struct.unpack_from(">bi", buf, pos)
        pos += 5
        items = []
        for _ in range(n):
            item, pos = _read_payload(buf, pos, item_tag)
            items.append(item)
        return items, pos
    if tag == COMPOUND:
        result = {}
        while True:
            item_tag = buf[pos]
            pos += 1
            if item_tag == END:
                return result, pos
            key, pos = _read_payload(buf, pos, STRING)
            result[key], pos = _read_payload(buf, pos, item_tag)
    if tag == INT_ARRAY:
        n = struct.unpack_from(">i", buf, pos)[0]
        return list(struct.unpack_from(f">{n}i", buf, pos + 4)), pos + 4 + 4 * n
    if tag == LONG_ARRAY:
        n = struct.unpack_from(">i", buf, pos)[0]
        return list(struct.unpack_from(f">{n}q", buf, pos + 4)), pos + 4 + 8 * n
    raise ValueError(f"unsupported tag {tag}")


def read(path):
    with gzip.open(path, "rb") as f:
        buf = f.read()
    if buf[0] != COMPOUND:
        raise ValueError("root is not a compound")
    _, pos = _read_payload(buf, 1, STRING)
    root, _ = _read_payload(buf, pos, COMPOUND)
    return root
