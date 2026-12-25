#!/usr/bin/env python3
"""Evidence-only Word16-BE quaternion decoder for PES2018 X360 Face GANI."""
from __future__ import annotations
import argparse, hashlib, json, math
from pathlib import Path
try:
    from .pes18_x360_phase400_gani_audit import parse_gani_bytes
except ImportError:
    from pes18_x360_phase400_gani_audit import parse_gani_bytes

class PoseDecodeError(ValueError):
    pass

class Word16BEBitReader:
    """Read low-to-high bits inside successive big-endian uint16 words."""
    def __init__(self,data:bytes):
        self.data=data; self.bit=0
    @property
    def remaining(self):
        return len(self.data)*8-self.bit
    def read(self,count:int)->int:
        if count<0: raise PoseDecodeError("negative bit count")
        value=0
        for index in range(count):
            offset=(self.bit//16)*2
            if offset+2>len(self.data): raise PoseDecodeError(f"truncated BE16 word at bit {self.bit}")
            word=int.from_bytes(self.data[offset:offset+2],"big")
            value|=((word>>(self.bit%16))&1)<<index
            self.bit+=1
        return value

def dequantize_quaternion(raw,signs,bits:int):
    theta,axis_y,axis_z=raw
    mask=float((1<<bits)-1)
    x=axis_y/mask; y=axis_z/mask; z=(1.0-x)-y
    length=math.sqrt(x*x+y*y+z*z)
    if not math.isfinite(length) or length<1e-12: raise PoseDecodeError("degenerate packed quaternion axis")
    half_angle=(theta/mask)*(math.pi*0.5); scale=math.sin(half_angle)/length
    q=(x*scale*(-1.0 if signs[0] else 1.0),
       y*scale*(-1.0 if signs[1] else 1.0),
       z*scale*(-1.0 if signs[2] else 1.0),math.cos(half_angle))
    if not all(math.isfinite(v) for v in q): raise PoseDecodeError("non-finite decoded quaternion")
    return q

def decode_quaternion_track(payload:bytes,component_bits:int,*,static:bool,frame_count:int):
    if component_bits not in (12,20): raise PoseDecodeError(f"unsupported quaternion component width {component_bits}")
    reader=Word16BEBitReader(payload); frames=[]; quaternions=[]; raw_keys=[]; tick=0
    def read_key():
        raw=tuple(reader.read(component_bits) for _ in range(3))
        signs=tuple(reader.read(1) for _ in range(3))
        quaternions.append(dequantize_quaternion(raw,signs,component_bits))
        raw_keys.append({"theta_raw":raw[0],"axis_y_raw":raw[1],"axis_z_raw":raw[2],"sign_bits":list(signs)})
        frames.append(tick)
    read_key()
    if not static:
        guard=0
        while tick<frame_count:
            delta=reader.read(8)
            if delta==0: raise PoseDecodeError(f"zero delta before frameCount ({tick} < {frame_count})")
            tick+=delta
            if tick>frame_count: raise PoseDecodeError(f"key tick {tick} exceeds frameCount {frame_count}")
            read_key(); guard+=1
            if guard>frame_count+1: raise PoseDecodeError("unreasonable quaternion key count")
        if tick!=frame_count: raise PoseDecodeError(f"last key tick {tick} != frameCount {frame_count}")
    norm_error=max((abs(math.sqrt(sum(v*v for v in q))-1.0) for q in quaternions),default=0.0)
    if norm_error>1e-5: raise PoseDecodeError(f"quaternion norm error {norm_error:g}")
    return {"frames":frames,"quaternions_xyzw":[list(q) for q in quaternions],"raw_keys":raw_keys,
            "bits_consumed":reader.bit,"trailing_bits":reader.remaining,"max_norm_error":norm_error,"static":static}

def quaternion_angle_degrees(q):
    scalar=max(-1.0,min(1.0,abs(float(q[3]))))
    return math.degrees(2.0*math.acos(scalar))

def decode_gani_quaternion_channels(blob:bytes,label:str="<memory>"):
    parsed=parse_gani_bytes(blob,label); channels=sorted(parsed["channels"],key=lambda row:row["start"]); rows=[]
    for index,ch in enumerate(channels):
        if ch["type"] not in (0,5): continue
        end=channels[index+1]["start"] if index+1<len(channels) else len(blob)
        if end<=ch["start"]: raise PoseDecodeError(f"channel {ch['index']}: empty payload")
        decoded=decode_quaternion_track(blob[ch["start"]:end],ch["component_bits"],
            static=bool(ch["unit_flags"]&4),frame_count=parsed["frame_count"])
        rows.append({"unit_index":ch["group"],"channel_index":ch["index"],"segment_type":ch["type"],
            "component_bits":ch["component_bits"],"unit_flags":ch["unit_flags"],**decoded})
    return {"label":label,"sha256":hashlib.sha256(blob).hexdigest(),"frame_count":parsed["frame_count"],
        "group_count":parsed["group_count"],"channel_count":parsed["channel_count"],"quaternion_channels":rows}

def _track(clip,unit):
    matches=[r for r in clip["quaternion_channels"] if r["unit_index"]==unit]
    if len(matches)!=1: raise PoseDecodeError(f"{clip['label']}: unit {unit} has {len(matches)} quaternion tracks")
    return matches[0]

def audit_directory(directory:Path,expected_clips:int=181):
    paths=sorted(directory.rglob("*.gani"))
    if expected_clips is not None and len(paths)!=expected_clips:
        raise PoseDecodeError(f"expected {expected_clips} Face GANI clips, found {len(paths)}")
    clips=[]; errors=[]; dynamic=static=total_keys=0
    for path in paths:
        label=path.relative_to(directory).as_posix()
        try:
            clip=decode_gani_quaternion_channels(path.read_bytes(),label)
            dynamic+=sum(not r["static"] for r in clip["quaternion_channels"])
            static+=sum(r["static"] for r in clip["quaternion_channels"])
            total_keys+=sum(len(r["frames"]) for r in clip["quaternion_channels"])
            clips.append(clip)
        except Exception as exc: errors.append({"path":label,"error":str(exc)})
    if errors:
        return {"format":"keeyx-pes18-x360-phase400-gani-word16be-quaternion-candidate-v1",
            "status":"partial","clip_count":len(paths),"decoded_clip_count":len(clips),
            "decode_error_count":len(errors),"errors":errors[:100]}
    by_name={Path(c["label"]).name:c for c in clips}
    def sample(filename,unit):
        clip=by_name.get(filename)
        if clip is None: return None
        row=_track(clip,unit); angles=[quaternion_angle_degrees(q) for q in row["quaternions_xyzw"]]
        return {"clip":filename,"unit_index":unit,"channel_index":row["channel_index"],"static":row["static"],
            "key_count":len(row["frames"]),"first_tick":row["frames"][0],"last_tick":row["frames"][-1],
            "min_angle_degrees":min(angles),"max_angle_degrees":max(angles),
            "first_quaternion_xyzw":row["quaternions_xyzw"][0],"first_raw_key":row["raw_keys"][0]}
    normal=by_name.get("base_normal.gani")
    nm_angles=[] if normal is None else [quaternion_angle_degrees(q) for q in _track(normal,31)["quaternions_xyzw"]]
    return {"format":"keeyx-pes18-x360-phase400-gani-word16be-quaternion-candidate-v1",
        "status":"all_quaternion_channels_decoded_exact_frame_span",
        "bit_order":"LSB-first within big-endian 16-bit words",
        "quaternion_dequantization":"theta/mask * pi/2 half-angle; two stored axis components plus complement; three sign bits",
        "clip_count":len(paths),"decoded_clip_count":len(clips),"decode_error_count":0,
        "dynamic_quaternion_channels":dynamic,"static_quaternion_channels":static,"total_quaternion_keys":total_keys,
        "dynamic_tracks_ending_exactly_at_frame_count":dynamic,"dynamic_tracks_with_non_exact_end":0,
        "base_normal":{"jaw_unit_2":sample("base_normal.gani",2),
            "upper_eyelids_units_15_16":[sample("base_normal.gani",15),sample("base_normal.gani",16)],
            "lower_eyelids_units_17_18":[sample("base_normal.gani",17),sample("base_normal.gani",18)],
            "NMdriverB_unit_31":sample("base_normal.gani",31)},
        "controlled_clip_samples":{"jaw_open_base_g_head_kutiake":sample("base_g_head_kutiake.gani",2),
            "blink_add_eyeblink_single_upper_right":sample("add_eyeblink_single.gani",15),
            "blink_add_eyeblink_single_lower_right":sample("add_eyeblink_single.gani",17)},
        "NMdriverB_base_normal_max_angle_degrees":max(nm_angles,default=None),
        "translation_tracks_applied":False,"actual_face_skinning_validated":False,
        "production_playback_approved":False,
        "clips":[{"path":c["label"],"sha256":c["sha256"],"frame_count":c["frame_count"],
            "group_count":c["group_count"],"channel_count":c["channel_count"],
            "quaternion_channel_count":len(c["quaternion_channels"]),
            "quaternion_key_count":sum(len(r["frames"]) for r in c["quaternion_channels"])} for c in clips]}

def main():
    ap=argparse.ArgumentParser(description=__doc__)
    ap.add_argument("input_dir",type=Path); ap.add_argument("--output",type=Path,required=True)
    ap.add_argument("--expected-clips",type=int,default=181); args=ap.parse_args()
    report=audit_directory(args.input_dir,args.expected_clips)
    args.output.parent.mkdir(parents=True,exist_ok=True)
    args.output.write_text(json.dumps(report,indent=2,ensure_ascii=False)+"\n",encoding="utf-8")
    print(json.dumps({k:report.get(k) for k in ("status","clip_count","decoded_clip_count","decode_error_count",
        "dynamic_quaternion_channels","static_quaternion_channels","total_quaternion_keys",
        "dynamic_tracks_ending_exactly_at_frame_count","base_normal","controlled_clip_samples",
        "NMdriverB_base_normal_max_angle_degrees","translation_tracks_applied","actual_face_skinning_validated")},
        indent=2,ensure_ascii=False))
    return 0 if report.get("status")=="all_quaternion_channels_decoded_exact_frame_span" else 2

if __name__=="__main__":
    raise SystemExit(main())
