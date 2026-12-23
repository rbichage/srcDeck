#!/bin/sh
# Installs ScrDeck for the current user. No root needed.
#   sh ScrDeck-<version>-linux-x64.sh              install or update
#   sh ScrDeck-<version>-linux-x64.sh --uninstall  remove
set -eu

data="${XDG_DATA_HOME:-$HOME/.local/share}"
app="$data/scrdeck"
entry="$data/applications/scrdeck.desktop"
command="$HOME/.local/bin/scrdeck"

if [ "${1:-}" = "--uninstall" ]; then
    rm -rf "$app"
    rm -f "$entry" "$command"
    echo "ScrDeck is removed."
    exit 0
fi

mkdir -p "$data/applications" "$HOME/.local/bin"
new=$(mktemp -d "$data/scrdeck.XXXXXX")
trap 'rm -rf "$new"' EXIT
# The app is packed at the end of this file, after the last line of the script.
start=$(awk '/^__APP__$/ { print NR + 1; exit }' "$0")
tail -n "+$start" "$0" | tar -xz -C "$new"
rm -rf "$app"
mv "$new/ScrDeck" "$app"

ln -sf "$app/bin/ScrDeck" "$command"
cat > "$entry" <<ENTRY
[Desktop Entry]
Type=Application
Name=ScrDeck
Comment=Mirror and control an Android phone
Exec="$app/bin/ScrDeck"
Icon=$app/lib/ScrDeck.png
Categories=Utility;
ENTRY

echo "ScrDeck is installed. Open it from your apps, or run $command"
command -v scrcpy > /dev/null || echo "It also needs scrcpy: https://github.com/Genymobile/scrcpy/blob/master/doc/linux.md"
exit 0
__APP__
