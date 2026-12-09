#!/usr/bin/env bash
# Sourced only by disposable-emulator QA; never reset the global ADB server.
qa_wait_for_boot(){
    local serial="$1" log="$2" max_wait="${3:-180}"
    [[ "$serial" == emulator-* && "$max_wait" =~ ^[0-9]+$ ]] || return 2
    local deadline=$((SECONDS+max_wait)) attempt=0 state boot rc
    while (( SECONDS < deadline )); do
        attempt=$((attempt+1))
        rc=0
        state="$(timeout --kill-after=2s 5s adb -s "$serial" get-state 2>&1)" || rc=$?
        state="${state//$'\r'/}"
        boot=""
        if [[ "$rc" == 0 && "$state" == device ]]; then
            boot="$(timeout --kill-after=2s 5s adb -s "$serial" shell getprop sys.boot_completed 2>&1)" || boot=""
            boot="${boot//$'\r'/}"
        fi
        printf 'attempt=%s rc=%s state=%q boot=%q\n' "$attempt" "$rc" "$state" "$boot" | tee -a "$log"
        if [[ "$rc" == 0 && "$state" == device && "$boot" == 1 ]]; then return 0; fi
        # A stale/offline transport may survive the emulator reboot. Ask ADB
        # to reconnect this transport only; never restart the entire server.
        if (( attempt % 5 == 0 )) && [[ "$state" != device ]]; then
            timeout --kill-after=2s 5s adb -s "$serial" reconnect >> "$log" 2>&1 || true
        fi
        sleep 2
    done
    echo "Timed out waiting for $serial to reconnect and finish boot" | tee -a "$log" >&2
    return 1
}
