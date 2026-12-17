#!/usr/bin/env python3
"""Read-only FTEX header inventory. Raw fields are retained; no codec is assumed."""
from pathlib import Path
import argparse, json, struct, hashlib

HEADER = struct.Struct('<4sIHHHHBBBBII')

def inspect(p: Path, root: Path):
    b=p.read_bytes()
    row={'file':p.relative_to(root).as_posix(),'size_bytes':len(b),'sha256':hashlib.sha256(b).hexdigest()}
    if len(b)<HEADER.size:
        row['status']='truncated_header'; row['header_bytes_available']=len(b); return row
    magic, word1, field2, width, height, depth, field6, field7, field8, field9, field10, field11=HEADER.unpack_from(b)
    row.update({'magic':magic.decode('ascii','replace'),'header_size':HEADER.size,
      'raw_header_fields':{'u32_at_4':word1,'u16_at_8':field2,'width_candidate':width,
      'height_candidate':height,'u16_at_16':depth,'u8_at_18':field6,'u8_at_19':field7,
      'u8_at_20':field8,'u8_at_21':field9,'u32_at_22':field10,'u32_at_26':field11},
      'dimensions_candidate':[width,height,depth],
      'status':'header_observed_codec_unverified' if magic==b'FTEX' else 'unexpected_magic'})
    return row

def main():
    ap=argparse.ArgumentParser(); ap.add_argument('asset_root',type=Path); ap.add_argument('--output',type=Path,required=True); a=ap.parse_args()
    root=a.asset_root.resolve(); rows=[inspect(p,root) for p in sorted(root.rglob('*.ftex'))]
    report={'tool':'KeeyX Phase 157 FTEX header inventory','scope':'Read-only FTEX magic/header/dimension-candidate/size/hash inventory. Raw fields are not interpreted as a verified pixel format or mip layout. No texture payload decoding or material binding.',
      'ftex_total':len(rows),'valid_magic':sum(x.get('magic')=='FTEX' for x in rows),'truncated':sum(x.get('status')=='truncated_header' for x in rows),
      'total_bytes':sum(x['size_bytes'] for x in rows),'files':rows,
      'gate':{'header_inventory_complete':True,'pixel_codec_verified':False,'mip_layout_verified':False,'texture_payload_decoded':False,'fmdl_material_binding_verified':False,'reason':'No verified FTEX codec implementation or material/shader association parser is available in this project snapshot.'}}
    a.output.parent.mkdir(parents=True,exist_ok=True); a.output.write_text(json.dumps(report,indent=2)+'\n')
    print(json.dumps({k:report[k] for k in ('ftex_total','valid_magic','truncated','total_bytes')},indent=2))
if __name__=='__main__': main()
