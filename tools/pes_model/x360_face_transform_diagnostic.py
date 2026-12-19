#!/usr/bin/env python3
"""Diagnostic-only evaluator for PES X360 face 3x4 bone matrices.

Input JSON:
{
  "coordinate_system": "source_model",
  "bones": [
    {"name":"sk_head","matrix":[12 row-major float values]},
    ...
  ],
  "parent_edges": [
    {"child":"sk_head","parent":"sk_neck","provenance":"PES2018_render_reference","confidence":"hypothesis"}
  ]
}
Only edges with confidence="confirmed_x360" are used in the confirmed graph.
Hypothesis edges are evaluated in a separate graph and never silently promoted.
Missing parents remain explicit roots. This tool does not export GLB.
"""
from __future__ import annotations
import argparse
import json
import math
from pathlib import Path


class InvalidInput(ValueError):
    pass


def mat4(values):
    if not isinstance(values, list) or len(values) != 12:
        raise InvalidInput("each bone matrix must contain exactly 12 row-major values")
    vals = [float(x) for x in values]
    if not all(math.isfinite(x) for x in vals):
        raise InvalidInput("matrix contains a non-finite value")
    return [vals[0:4], vals[4:8], vals[8:12], [0.0, 0.0, 0.0, 1.0]]


def mul(a, b):
    return [[sum(a[i][k] * b[k][j] for k in range(4)) for j in range(4)] for i in range(4)]


def validate_edges(names, edges, allowed_confidence):
    parents = {}
    ignored = []
    for edge in edges:
        child, parent = edge.get("child"), edge.get("parent")
        confidence = edge.get("confidence", "hypothesis")
        if confidence not in allowed_confidence:
            ignored.append({"edge": edge, "reason": "confidence_not_allowed"})
            continue
        if child not in names:
            ignored.append({"edge": edge, "reason": "unknown_child"})
            continue
        if parent is not None and parent not in names:
            ignored.append({"edge": edge, "reason": "unknown_parent"})
            continue
        if child == parent:
            raise InvalidInput(f"self-parent edge for {child}")
        if child in parents and parents[child] != parent:
            raise InvalidInput(f"multiple parents for {child}")
        parents[child] = parent
    for start in parents:
        seen, node = set(), start
        while node in parents and parents[node] is not None:
            if node in seen:
                raise InvalidInput(f"parent cycle detected at {node}")
            seen.add(node)
            node = parents[node]
    return parents, ignored


def evaluate(bones, edges, allowed_confidence):
    by_name = {b["name"]: mat4(b["matrix"]) for b in bones}
    if len(by_name) != len(bones):
        raise InvalidInput("bone names must be unique")
    parents, ignored = validate_edges(set(by_name), edges, allowed_confidence)
    result, visiting = {}, set()

    def world(name):
        if name in result:
            return result[name]
        if name in visiting:
            raise InvalidInput(f"parent cycle detected at {name}")
        visiting.add(name)
        local = by_name[name]
        parent = parents.get(name)
        value = mul(world(parent), local) if parent else local
        visiting.remove(name)
        result[name] = value
        return value

    for name in by_name:
        world(name)
    rows = []
    for name in by_name:
        rows.append({
            "name": name,
            "parent": parents.get(name),
            "parent_status": "edge_present" if name in parents and parents[name] else "explicit_root_or_unknown",
            "world_matrix": [round(v, 9) for row in result[name][:3] for v in row[:4]],
        })
    return {
        "bones": len(by_name),
        "edges_used": len(parents),
        "roots_or_unknown": sum(x["parent_status"] == "explicit_root_or_unknown" for x in rows),
        "ignored_edges": ignored,
        "transforms": rows,
    }


def main():
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("input", type=Path)
    ap.add_argument("--output", type=Path, default=Path("x360-face-transform-diagnostic.json"))
    args = ap.parse_args()
    data = json.loads(args.input.read_text(encoding="utf-8"))
    bones, edges = data.get("bones", []), data.get("parent_edges", [])
    confirmed = evaluate(bones, edges, {"confirmed_x360"})
    hypothesis = evaluate(bones, edges, {"confirmed_x360", "hypothesis", "reference_only"})
    report = {
        "mode": "diagnostic_only_no_glb_export",
        "coordinate_system": data.get("coordinate_system", "unspecified"),
        "matrix_convention": "row-major 3x4 embedded in affine 4x4; parent_world * local",
        "confirmed_x360_graph": confirmed,
        "hypothesis_graph": hypothesis,
        "warning": "Hypothesis/reference edges are kept separate and are not evidence of X360 hierarchy. Verify multiplication order and coordinate conversion independently."
    }
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(report, indent=2), encoding="utf-8")
    print(json.dumps({
        "status": "diagnostic_report_written",
        "bones": len(bones),
        "confirmed_edges": confirmed["edges_used"],
        "hypothesis_edges": hypothesis["edges_used"],
        "output": str(args.output),
    }, indent=2))


if __name__ == "__main__":
    main()
