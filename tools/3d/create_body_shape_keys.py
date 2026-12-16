"""Experimental Blender helper for authoring body shape keys on a GLB mesh.

Usage:
  blender --background --python create_body_shape_keys.py -- input.glb output.glb

This creates conservative, heuristic shape keys on the first skinned mesh. It does
NOT infer real anatomy or guarantee good results for arbitrary topology. Inspect
and correct the keys in Blender before shipping. Keep the original GLB untouched.
"""
import bpy, sys, math
from mathutils import Vector

args = sys.argv[sys.argv.index('--') + 1:] if '--' in sys.argv else []
if len(args) != 2:
    raise SystemExit('Expected input.glb output.glb')
source, destination = args
bpy.ops.object.select_all(action='SELECT')
bpy.ops.object.delete(use_global=False)
bpy.ops.import_scene.gltf(filepath=source)
meshes = [o for o in bpy.context.scene.objects if o.type == 'MESH' and len(o.data.vertices)]
if not meshes:
    raise SystemExit('No mesh found in GLB')
# Choose largest mesh; the source should be inspected if it contains separate accessories.
obj = max(meshes, key=lambda o: len(o.data.vertices))
obj.select_set(True); bpy.context.view_layer.objects.active = obj
if obj.data.shape_keys is None:
    obj.shape_key_add(name='Basis', from_mix=False)
verts = obj.data.vertices
zs = [v.co.z for v in verts]
xs = [v.co.x for v in verts]
ys = [v.co.y for v in verts]
z0, z1 = min(zs), max(zs)
xmid = (min(xs)+max(xs))*0.5
zspan = max(1e-6, z1-z0)
# Soft masks avoid hard seams. Axis assumptions: Z up, X left/right, Y front/back.
def smooth(a,b,x):
    t=max(0.0,min(1.0,(x-a)/(b-a)))
    return t*t*(3-2*t)
def band(z, lo, hi, feather=0.08):
    h=zspan
    return smooth(lo-feather,lo+feather,z)* (1.0-smooth(hi-feather,hi+feather,z))
def add_key(name, fn):
    key=obj.shape_key_add(name=name, from_mix=False)
    for i,v in enumerate(verts):
        delta=fn(v.co.copy(), i)
        key.data[i].co = v.co + delta
    return key
# These are authoring controls, not a replacement for sculpted/weighted anatomy.
add_key('KX_Torso_Wider', lambda p,i: Vector(((p.x-xmid)*0.10*band(p.z, z0+0.43*zspan,z0+0.70*zspan),0,0)))
add_key('KX_Torso_Thicker', lambda p,i: Vector((0,p.y*0.08*band(p.z,z0+0.43*zspan,z0+0.70*zspan),0)))
add_key('KX_Shoulder_Wider', lambda p,i: Vector(((p.x-xmid)*0.12*band(p.z,z0+0.68*zspan,z0+0.82*zspan),0,0)))
add_key('KX_Thigh_Fuller', lambda p,i: Vector(((p.x-xmid)*0.06*band(p.z,z0+0.20*zspan,z0+0.43*zspan),0,0)))
# Set all new shape keys to neutral; UI can expose them after visual review.
for key in obj.data.shape_keys.key_blocks:
    key.value = 0.0
bpy.ops.object.select_all(action='DESELECT')
obj.select_set(True); bpy.context.view_layer.objects.active=obj
bpy.ops.export_scene.gltf(filepath=destination, export_format='GLB', use_selection=False, export_morph=True)
print('Created experimental shape keys on', obj.name, '->', destination)
