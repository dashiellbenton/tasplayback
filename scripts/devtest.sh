#!/usr/bin/env bash
# Runs one scripted dev-client session headless and waits for it to exit.
#   scripts/devtest.sh <gradle-node> <log> "<client JVM args>" [extra gradle args...]
set -u
node="$1"; log="$2"; jvm="$3"; shift 3
# Display, in order: TASP_NO_XVFB=1 uses the real display (windows open on the desktop); otherwise Xvfb with
# software rendering if installed; otherwise a virtual KWin session (kwin_wayland --virtual + Xwayland), which is
# headless but renders on the real GPU. TASP_DISPLAY=xvfb|kwin|real forces one.
mode="${TASP_DISPLAY:-}"
if [ -z "$mode" ]; then
  if [ "${TASP_NO_XVFB:-0}" = 1 ]; then mode=real
  elif command -v Xvfb >/dev/null; then mode=xvfb
  elif command -v kwin_wayland >/dev/null; then mode=kwin
  else echo "no headless display (install Xvfb, or set TASP_NO_XVFB=1)" >&2; exit 2
  fi
fi
display="${DISPLAY:-}"
if [ "$mode" = xvfb ]; then
  display=":$((50 + RANDOM % 9))"
  rm -f "/tmp/.X${display#:}-lock" "/tmp/.X11-unix/X${display#:}" 2>/dev/null
  Xvfb "$display" -screen 0 1280x720x24 -nolisten tcp >/dev/null 2>&1 &
  xvfb=$!
  trap 'kill $xvfb 2>/dev/null' EXIT
  for _ in $(seq 1 50); do [ -S "/tmp/.X11-unix/X${display#:}" ] && break; sleep 0.2; done
  export LIBGL_ALWAYS_SOFTWARE=1 SDL_VIDEO_FORCE_EGL=1
fi
# Audio: by default OpenAL Soft's "wave" backend renders the game's output to <log>.wav (no speakers needed,
# and the file is what the game would have played). TASP_AUDIO=device uses the real audio device.
if [ "${TASP_AUDIO:-wave}" = wave ]; then
  conf="$(mktemp)"
  printf '[general]\ndrivers = wave\n[wave]\nfile = %s\n' "$(realpath -m "$log").wav" >"$conf"
  export ALSOFT_CONF="$conf" ALSOFT_DRIVERS=wave
fi
if [ "$mode" = kwin ]; then
  # KWin runs the given program inside its session (DISPLAY points at its Xwayland) but does not exit when the
  # program does, so wait for the program's exit code and then stop KWin.
  run="$(mktemp)"; rc="$(mktemp)"; rm -f "$rc"
  { echo '#!/usr/bin/env bash'
    printf 'cd %q\n' "$PWD"
    printf 'timeout %q ./gradlew' "${DEVTEST_TIMEOUT:-900}"; printf ' %q' "$@" "$node:runClient" "-PtaspJvm=$jvm" --console=plain
    printf ' >%q 2>&1\necho $? >%q\n' "$log" "$rc"; } >"$run"
  chmod +x "$run"
  env -u DISPLAY -u WAYLAND_DISPLAY kwin_wayland --virtual --no-lockscreen --xwayland --socket "tasp-$$" \
    --width 1280 --height 720 "$run" >"$log.kwin" 2>&1 &
  kwin=$!
  trap 'kill $kwin 2>/dev/null' EXIT
  limit=$(( ${DEVTEST_TIMEOUT:-900} + 60 ))
  for _ in $(seq 1 "$limit"); do
    [ -s "$rc" ] && break
    kill -0 "$kwin" 2>/dev/null || break
    sleep 1
  done
  kill "$kwin" 2>/dev/null; wait "$kwin" 2>/dev/null
  echo "exit $(cat "$rc" 2>/dev/null || echo 'none (kwin failed, see '"$log"'.kwin)')"
  rm -f "$run" "$rc"
else
  DISPLAY="$display" timeout "${DEVTEST_TIMEOUT:-900}" ./gradlew "$@" "$node:runClient" -PtaspJvm="$jvm" --console=plain >"$log" 2>&1
  echo "exit $?"
fi
