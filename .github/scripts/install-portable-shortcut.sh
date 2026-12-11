#!/bin/sh
set -eu

app_dir=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd -P)
launcher="$app_dir/bin/NatMP3"
icon="$app_dir/lib/NatMP3.png"
if [ ! -x "$launcher" ] || [ ! -f "$icon" ]; then
    echo "NatMP3 launcher or icon not found in $app_dir" >&2
    exit 1
fi

cr=$(printf '\r')
case "$app_dir" in
    *'
'*|*"$cr"*) echo "Paths containing line breaks are not supported." >&2; exit 1 ;;
esac
case "${XDG_DATA_HOME:-}" in
    /*) data_home=$XDG_DATA_HOME ;;
    *) data_home="${HOME:?HOME is not set}/.local/share" ;;
esac

exec_path=$(printf '%s' "$launcher" | sed -e 's/\\/\\\\\\\\/g' -e 's/"/\\\\"/g' \
    -e 's/\$/\\\\$/g' -e 's/`/\\\\`/g' -e 's/%/%%/g')
icon_path=$(printf '%s' "$icon" | sed 's/\\/\\\\/g')
desktop_dir="$data_home/applications"
mkdir -p "$desktop_dir"
desktop_file="$desktop_dir/org.natmp3.NatMP3.desktop"
temporary=$(mktemp "$desktop_dir/.natmp3-desktop.XXXXXX")
trap 'rm -f -- "$temporary"' EXIT
trap 'exit 1' HUP INT TERM
{
    printf '%s\n' '[Desktop Entry]' 'Type=Application' 'Name=NatMP3'
    printf 'Exec="%s"\nIcon=%s\n' "$exec_path" "$icon_path"
    printf '%s\n' 'Terminal=false' 'Categories=AudioVideo;Audio;'
} > "$temporary"
chmod 644 "$temporary"
mv -f -- "$temporary" "$desktop_file"
if command -v update-desktop-database >/dev/null 2>&1; then
    update-desktop-database "$desktop_dir"
fi
printf 'Shortcut installed: %s\n' "$desktop_file"
