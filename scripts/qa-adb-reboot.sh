#!/usr/bin/env bash
# Sourced only by disposable-emulator QA; never reset the global ADB server.
qa_wait_for_boot(){
    local serial="$1" log="$2" max_wait="${3:-180}"
    [[ "$serial" == emulator-* && "$max_wait" =~ ^[0-9]+$ ]] || return 2
    local deadline=$((SECONDS+max_wait)) attempt=0 state boot rc boot_rc boot_output shell_failures=0
    while (( SECONDS < deadline )); do
        attempt=$((attempt+1))
        rc=0
        state="$(timeout --kill-after=2s 5s adb -s "$serial" get-state 2>&1)" || rc=$?
        state="${state//$'\r'/}"
        boot=""; boot_rc=0; boot_output=""
        if [[ "$rc" == 0 && "$state" == device ]]; then
            boot_output="$(timeout --kill-after=2s 5s adb -s "$serial" shell getprop sys.boot_completed 2>&1)" || boot_rc=$?
            boot_output="${boot_output//$'\r'/}"
            if [[ "$boot_rc" == 0 ]]; then
                boot="$boot_output"
                shell_failures=0
            else
                shell_failures=$((shell_failures+1))
            fi
        else
            shell_failures=0
        fi
        printf 'attempt=%s rc=%s state=%q boot=%q boot_rc=%s boot_output=%q\n' "$attempt" "$rc" "$state" "$boot" "$boot_rc" "$boot_output" | tee -a "$log"
        if [[ "$rc" == 0 && "$state" == device && "$boot_rc" == 0 && "$boot" == 1 ]]; then return 0; fi
        # get-state=device alone does not establish a working shell transport.
        # Recover an offline transport or two consecutive failed shell probes.
        # Never reset the global ADB server or accept an incomplete boot.
        if { (( attempt % 5 == 0 )) && [[ "$rc" != 0 || "$state" != device ]]; } || (( shell_failures >= 2 )); then
            printf 'reconnect attempt=%s shell_failures=%s\n' "$attempt" "$shell_failures" >> "$log"
            timeout --kill-after=2s 5s adb -s "$serial" reconnect >> "$log" 2>&1 || true
            shell_failures=0
        fi
        sleep 2
    done
    echo "Timed out waiting for $serial to reconnect and finish boot" | tee -a "$log" >&2
    return 1
}
