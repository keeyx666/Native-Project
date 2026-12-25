import unittest
from tools.pes_model.pes18_x360_phase400_gani_pose_decode import (
    Word16BEBitReader, decode_quaternion_track, dequantize_quaternion, quaternion_angle_degrees,
)

def pack_word16be_bits(fields):
    bits=[]
    for value,count in fields:
        bits.extend((value>>i)&1 for i in range(count))
    out=bytearray()
    for start in range(0,len(bits),16):
        word=sum(bit<<i for i,bit in enumerate(bits[start:start+16]))
        out.extend(word.to_bytes(2,"big"))
    return bytes(out)

class Word16BEQuaternionTests(unittest.TestCase):
    def test_reader_lsb_inside_be16(self):
        reader=Word16BEBitReader(pack_word16be_bits([(0x123,12),(0xA,4)]))
        self.assertEqual(reader.read(12),0x123)
        self.assertEqual(reader.read(4),0xA)

    def test_nm_driver_reference_is_120_degrees(self):
        q=dequantize_quaternion((2730,1365,1365),(0,0,1),12)
        self.assertAlmostEqual(quaternion_angle_degrees(q),120.0,places=5)
        for actual,expected in zip(q,(0.5,0.5,-0.5,0.5)):
            self.assertAlmostEqual(actual,expected,places=5)

    def test_dynamic_deltas_reach_frame_count(self):
        key0=[(151,12),(0,12),(0,12),(0,1),(0,1),(1,1)]
        key1=[(23,12),(0,12),(0,12),(0,1),(0,1),(0,1)]
        payload=pack_word16be_bits(key0+[(3,8)]+key1+[(3,8)]+key1)
        decoded=decode_quaternion_track(payload,12,static=False,frame_count=6)
        self.assertEqual(decoded["frames"],[0,3,6])
        self.assertLess(decoded["max_norm_error"],1e-6)

    def test_static_track_ignores_padding(self):
        key=[(34,12),(0,12),(0,12),(0,1),(0,1),(0,1)]
        decoded=decode_quaternion_track(pack_word16be_bits(key)+b"\xff"*8,12,static=True,frame_count=60)
        self.assertEqual(decoded["frames"],[0])

    def test_zero_delta_before_frame_count_rejected(self):
        key=[(1,12),(0,12),(0,12),(0,1),(0,1),(0,1)]
        with self.assertRaisesRegex(ValueError,"zero delta before frameCount"):
            decode_quaternion_track(pack_word16be_bits(key+[(0,8)]),12,static=False,frame_count=8)

    def test_key_after_frame_count_rejected(self):
        key=[(1,12),(0,12),(0,12),(0,1),(0,1),(0,1)]
        payload=pack_word16be_bits(key+[(9,8)]+key)
        with self.assertRaisesRegex(ValueError,"exceeds frameCount"):
            decode_quaternion_track(payload,12,static=False,frame_count=8)

if __name__=="__main__":
    unittest.main(verbosity=2)
