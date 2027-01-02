#!/bin/sh
# Re-renders every piece in the music download, then packages it.
#   ./render_all.sh 1.1.0
# Needs python3 with numpy + scipy, and ffmpeg with libvorbis/libmp3lame. Runs one render at a time on purpose:
# the layered tracks (R1, 30, 31) need ~3 GB each and two at once ran out of memory on a 7 GB machine.
# Roughly an hour on 2 cores. Output: out/light-vs-blight-music-<version>.jar
set -e
cd "$(dirname "$0")"
mkdir -p out
run() { python3 "$@" > "out/render-$2.log" 2>&1 || { echo "FAILED: $*"; tail -5 "out/render-$2.log"; exit 1; }; echo "rendered $*"; }
for t in 13 14 16 17 18 vic def start; do run tracks3.py $t; done
for t in R1 R2 R3 R4 R5 R6 R7 R8 R9; do run remaster.py $t; done
for t in 19 20 21 22 23 24 25; do run tracks4.py $t; done
for t in 26 27 28 29 30 31 32 33 cues; do run tracks5.py $t; done
for t in 44 45 46 47 48; do run tracks7.py $t; done
for t in 49 50 55 57; do run tracks8.py $t; done
for t in 60 61 65; do run tracks9.py $t; done
for t in 67 68 69 70; do run tracks10.py $t; done
for t in 71 73 74 75 76 77 78 81 82; do run tracks13.py $t; done
run tracks11.py all
run tracks12.py all
python3 package_pack.py "${1:-1.1.0}"
