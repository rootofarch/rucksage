#!/bin/bash
# Creates the permanent signing key of the app and, if the GitHub CLI is signed in, stores it as repository secrets.
# Keep the folder ~/rucksage-key safe and back it up: without this key no update can be installed over the old app.
set -euo pipefail
DIR="$HOME/rucksage-key"; KS="$DIR/rucksage.jks"
# Homebrew does not put its Java on the PATH, and macOS has a placeholder "keytool" that only prints an error
for d in /opt/homebrew/opt/openjdk/bin /usr/local/opt/openjdk/bin "/Applications/Android Studio.app/Contents/jbr/Contents/Home/bin"; do
  [ -x "$d/keytool" ] && PATH="$d:$PATH"
done
keytool -help >/dev/null 2>&1 || { echo "Java is missing. Install it first, e.g.: brew install openjdk"; exit 1; }
[ -e "$KS" ] && { echo "A key already exists: $KS – nothing changed."; exit 1; }
mkdir -p "$DIR"; chmod 700 "$DIR"
read -r -s -p "New password for the key (at least 8 characters): " PW; echo
read -r -s -p "Once more: " PW2; echo
[ "$PW" = "$PW2" ] && [ ${#PW} -ge 8 ] || { echo "The passwords differ or are too short."; exit 1; }
export PW
keytool -genkeypair -keystore "$KS" -storetype PKCS12 -alias rucksage -keyalg RSA -keysize 4096 -validity 12000 \
  -storepass:env PW -keypass:env PW -dname "CN=Rucksage"
chmod 600 "$KS"
echo "Key created: $KS"
if command -v gh >/dev/null && gh auth status >/dev/null 2>&1; then
  base64 < "$KS" | tr -d '\n' | gh secret set RUCKSAGE_KEYSTORE_BASE64 -R rootofarch/rucksage
  printf %s "$PW" | gh secret set RUCKSAGE_KEYSTORE_PASSWORD -R rootofarch/rucksage
  printf %s "$PW" | gh secret set RUCKSAGE_KEY_PASSWORD -R rootofarch/rucksage
  printf %s rucksage | gh secret set RUCKSAGE_KEY_ALIAS -R rootofarch/rucksage
  echo "The four secrets are stored on GitHub."
else
  base64 < "$KS" | tr -d '\n' > "$DIR/RUCKSAGE_KEYSTORE_BASE64.txt"; chmod 600 "$DIR/RUCKSAGE_KEYSTORE_BASE64.txt"
  echo "GitHub CLI is not signed in. Add these secrets by hand (repository > Settings > Secrets and variables > Actions):"
  echo "  RUCKSAGE_KEYSTORE_BASE64   = content of $DIR/RUCKSAGE_KEYSTORE_BASE64.txt"
  echo "  RUCKSAGE_KEYSTORE_PASSWORD = your password"
  echo "  RUCKSAGE_KEY_PASSWORD      = your password"
  echo "  RUCKSAGE_KEY_ALIAS         = rucksage"
fi
echo "Now back up the folder $DIR and the password, e.g. in your password manager."
