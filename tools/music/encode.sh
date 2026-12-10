#!/bin/sh
# Usage: ./encode.sh out/trk13.wav "13 Foundry"
# Linear gain to -14 LUFS integrated (keeps the dynamics), light peak limit, writes .ogg (Minecraft) and .mp3 (preview).
set -e
in="$1"; name="$2"
I=$(ffmpeg -hide_banner -nostats -i "$in" -af ebur128=framelog=quiet -f null - 2>&1 | grep -E '^ +I:' | tail -1 | awk '{print $2}')
G=$(python3 -c "print(-14-($I))")
ffmpeg -hide_banner -loglevel error -y -i "$in" -af "volume=${G}dB,alimiter=limit=0.89:level=false" -c:a libvorbis -q:a 5 "out/$name.ogg"
ffmpeg -hide_banner -loglevel error -y -i "out/$name.ogg" -c:a libmp3lame -b:a 192k "out/$name.mp3"
echo "$name: $I LUFS -> gain $G dB"
