#!/usr/bin/env bash
# Scripted record -> video export -> check (M5), on one node.
#   scripts/export-verify.sh <gradle-node> <run-dir> <logdir> [extra gradle args...]
# TASP_TICKRATE=N records at tick rate N (1.21.11 only) to test a low-tickrate recording; TASP_FPS sets the export fps.
set -u
node="$1"; rundir="$2"; logs="$3"; shift 3
mkdir -p "$logs"
rm -rf "$rundir/tasplayback"
rate=""
[ -n "${TASP_TICKRATE:-}" ] && rate="-Dtasplayback.devtestTickRate=$TASP_TICKRATE"
DEVTEST_TIMEOUT=${DEVTEST_TIMEOUT:-1500} scripts/devtest.sh "$node" "$logs/record.log" "-Dtasplayback.devtest=rec -Dtasplayback.autoRecord=true -Dtasplayback.cleanOutput=true $rate" "$@"
scripts/devtest.sh "$node" "$logs/export.log" "-Dtasplayback.exportVideo=latest -Dtasplayback.exportFps=${TASP_FPS:-60} -Dtasplayback.exportSyncTest=true -Dtasplayback.exitAfterReplay=true" "$@"
grep -h "Video export\|Sound export\|Export failed\|Exception" "$logs/export.log" | cut -c1-220 | head -8
video=$(ls "$rundir"/tasplayback/recordings/*.mp4 2>/dev/null | head -1)
[ -n "$video" ] || { echo "no video written"; exit 1; }
frames=$(grep -o "fps, [0-9]* frames" "$logs/export.log" | head -1 | grep -o "[0-9]* frames" | grep -o "[0-9]*")
python3 scripts/check-export.py "$video" --expect-frames "${frames:-0}"
