help() { printf '%s\n' "$PERSEID_HELP"; }
neofetch() {
    local y=$'\033[33m' g=$'\033[90m' r=$'\033[0m' os mem disk name up
    os=$(getprop ro.build.version.name | cut -d'(' -f1)
    [ -n "$os" ] || os="Android $(getprop ro.build.version.release)"
    mem=$(awk '/^MemTotal/ {t=$2} /^MemAvailable/ {a=$2} END {printf "%.1f / %.1f GB", (t-a)/1048576, t/1048576}' /proc/meminfo)
    disk=$(df -h "$HOME" | awk 'END {print $3 "B / " $2 "B"}')
    up=$(($(date +%s) - PERSEID_BOOT))
    name="perseid@$(getprop ro.product.model | tr ' ' '-')"
    # moon, stars, label, value
    printf "\n"
    printf "  $y%-14s$g%-9s$y%-9s$r%s\n" \
        '     _.-"".'   '   .'     "$name" '' \
        "   .'   .'"    ' *'       "$g$(printf %s "$name" | sed 's/./-/g')" '' \
        '  /    /'      '      .'  OS     "$os" \
        ' |    |'       '  .'      Kernel "$(uname -r | cut -d- -f1)" \
        ' |    |'       '     *'   CPU    "$(nproc) x $(uname -m)" \
        '  \    \'      ' .'       Memory "$mem" \
        "   '.   '._"   '     .'   Disk   "$disk" \
        '     `-.__.'   '  *'      Uptime "$((up / 86400))d $((up % 86400 / 3600))h $((up % 3600 / 60))m" \
        ''              ''         Home   "Perseid $PERSEID_VERSION"
    printf "\n"
}
