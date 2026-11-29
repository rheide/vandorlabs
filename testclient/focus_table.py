#!/usr/bin/env python3
"""Print the JVM property and PASS marker run_windows.py uses for a focus, so the Linux harness runs the same checks.

Usage: focus_table.py FOCUS  ->  "<property> <marker>" (marker may contain spaces), WINDOWS_ONLY, or nothing if unknown.
"""
import ast,sys
from pathlib import Path
# These need run_windows.py's extra per-focus setup (scene filters, client options) or a dedicated server.
WINDOWS_ONLY={'gear-animations','canopy-animations','large-canopy','pulse-screen','ramps','vehicle-network'}
def tables():
    source=(Path(__file__).resolve().parent/'run_windows.py').read_text()
    found=[]
    for node in ast.walk(ast.parse(source)):
        if isinstance(node,ast.Dict) and node.keys and all(isinstance(k,ast.Constant) for k in node.keys):
            keys=[k.value for k in node.keys]
            if 'display-arm' in keys:
                found.append((node.lineno,dict(zip(keys,[v.value if isinstance(v,ast.Constant) else None for v in node.values]))))
    found.sort()
    markers=next(d for _,d in found if any(isinstance(v,str) and 'PASS' in v for v in d.values()))
    properties=next(d for _,d in found if d is not markers)
    return properties,markers
if __name__=='__main__':
    properties,markers=tables()
    focus=sys.argv[1]
    if focus in WINDOWS_ONLY:print('WINDOWS_ONLY');sys.exit(0)
    if properties.get(focus) and markers.get(focus):print(properties[focus],markers[focus])
