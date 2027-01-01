#!/usr/bin/env bash
# Prépare une version : tools/version.sh 1.1.0
# Change versionName, augmente versionCode et exige une rubrique dans CHANGELOG.md.
set -euo pipefail
cd "$(dirname "$0")/.."
new="${1:-}"
gradle=app/build.gradle.kts
[[ "$new" =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]] || { echo "Usage : tools/version.sh 1.1.0" >&2; exit 1; }
old=$(sed -n 's/.*versionName = "\(.*\)".*/\1/p' "$gradle")
code=$(sed -n 's/.*versionCode = \([0-9]*\).*/\1/p' "$gradle")
if [ "$old" = "$new" ] || [ "$(printf '%s\n%s\n' "$old" "$new" | sort -V | tail -1)" != "$new" ]; then
  echo "La version $new doit être supérieure à $old." >&2; exit 1
fi
grep -qxF "## $new" CHANGELOG.md || { echo "Ajoute d'abord une rubrique « ## $new » dans CHANGELOG.md." >&2; exit 1; }
sed -i.bak -e "s/versionName = \"$old\"/versionName = \"$new\"/" -e "s/versionCode = $code\$/versionCode = $((code + 1))/" "$gradle"
rm "$gradle.bak"
echo "Version $old ($code) -> $new ($((code + 1)))"
