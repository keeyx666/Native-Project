import struct
import zlib
import pytest

from dt_cpk_face_dif_bone_palette_centroid_crosscheck import decode_wesys, pearson, rms


def wrapped(payload: bytes, model: bool = False) -> bytes:
    prefix = b"\x01\x10\x01WESYS"
    compressed = zlib.compress(payload)
    return prefix + struct.pack(">II", len(compressed), len(payload)) + compressed


def test_decode_wesys_xml_and_model_signatures():
    payload = b"FACE payload"
    assert decode_wesys(wrapped(payload), model=False) == payload
    assert decode_wesys(wrapped(payload), model=True) == payload


def test_decode_wesys_rejects_truncated_stream():
    raw = bytearray(wrapped(b"FACE payload"))
    raw = raw[:-2]
    struct.pack_into(">I", raw, 8, len(raw) - 16)
    with pytest.raises(ValueError, match="incomplete"):
        decode_wesys(bytes(raw), model=False)


def test_pearson_positive_and_constant_control():
    assert pearson([1.0, 2.0, 3.0], [2.0, 4.0, 6.0]) == pytest.approx(1.0)
    assert pearson([1.0, 1.0, 1.0], [2.0, 3.0, 4.0]) is None


def test_rms_identical_and_separated_vectors():
    a = [(1.0, 2.0, 3.0), (4.0, 5.0, 6.0)]
    assert rms(a, a) == pytest.approx(0.0)
    b = [(2.0, 2.0, 3.0), (4.0, 5.0, 6.0)]
    assert rms(a, b) == pytest.approx((1.0 / 6.0) ** 0.5)
