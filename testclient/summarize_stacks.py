#!/usr/bin/env python3
"""Summarize collapsed stacks from SceneProfile: self, inclusive and Vandor Labs entry frames.

Usage: summarize_stacks.py STACKS.txt [--mcp mcp_snapshot.zip] [--top N]
Vanilla SRG method names (func_NNN_x) are shown with their MCP names when a snapshot is given.
"""
import argparse, collections, csv, io, re, zipfile

ap = argparse.ArgumentParser()
ap.add_argument("stacks")
ap.add_argument("--mcp", default="")
ap.add_argument("--top", type=int, default=30)
a = ap.parse_args()

names = {}
if a.mcp:
    with zipfile.ZipFile(a.mcp) as z, z.open("methods.csv") as f:
        for row in csv.DictReader(io.TextIOWrapper(f, "utf-8")):
            names[row["searge"]] = row["name"]

def label(frame):
    cls, _, method = frame.rpartition(".")
    m = names.get(method)
    return "%s.%s" % (cls, m + "/" + re.sub(r"^func_(\d+)_.*$", r"\1", method) if m else method)

total = 0
self_c, incl, outer, inner = (collections.Counter() for _ in range(4))
vandor = 0
with open(a.stacks, encoding="utf-8") as f:
    for line in f:
        stack, _, count = line.rstrip("\n").rpartition(" ")
        if not stack:
            continue
        n = int(count)
        frames = [label(x) for x in stack.split(";")]
        total += n
        self_c[frames[-1]] += n
        for fr in set(frames):
            incl[fr] += n
        v = [fr for fr in frames if fr.startswith("com.vandorlabs.") and ".SceneProfile" not in fr]
        if v:
            vandor += n
            outer[v[0]] += n
            inner[v[-1]] += n

def show(title, counter, limit):
    print("-- " + title)
    for k, v in counter.most_common(limit):
        print("%6.2f%% %6d  %s" % (100.0 * v / max(1, total), v, k))

print("=== %s: %d samples, %.1f%% with Vandor Labs frames" % (a.stacks, total, 100.0 * vandor / max(1, total)))
show("self", self_c, a.top)
show("inclusive", incl, a.top + 20)
show("outermost Vandor Labs frame (entry from other code)", outer, a.top)
show("innermost Vandor Labs frame", inner, a.top)
