#!/usr/bin/env bash
# Makes Shane's Google Play UPLOAD key for the RBSB-Weather Watch private beta, on his own computer
# (Linux Mint). Run it once. See docs/PLAY_BETA.md, step 3.
#
#   bash make-upload-key.sh
#
# What it makes, in ~/RBSB-Keys (a folder only you can read):
#   rbsb-watch-upload.p12         the upload key (PKCS12 keystore). BACK IT UP. Never put it in Git.
#   rbsb-watch-upload.p12.base64  the same file as text, to paste into the GitHub secret, then delete
#   rbsb-watch-upload-cert.txt    its certificate fingerprint (not secret), for checking later
#
# The upload key only proves to Google Play that an upload came from you. Google Play signs the
# app your watch receives with its own key, so this key is NOT your production key and never
# replaces it. If it's ever lost, Google can reset it (Play Console > App integrity).
#
# Created By Shane BlackbuRn

set -eu
DIR="$HOME/RBSB-Keys"
KS="$DIR/rbsb-watch-upload.p12"
ALIAS="rbsb-watch-upload"

if ! command -v keytool > /dev/null 2>&1; then
  echo "keytool (part of Java) isn't installed. Install it with:"
  echo "    sudo apt install openjdk-17-jre-headless"
  echo "then run this script again."
  exit 1
fi
if [ -e "$KS" ]; then
  echo "STOPPED: $KS already exists. This script never overwrites a key."
  echo "If you really want a new one, move the old file somewhere safe first."
  exit 1
fi

mkdir -p "$DIR"; chmod 700 "$DIR"
umask 077
echo "Making your upload key in $DIR"
echo "Choose a long password (12 characters or more) and write it down somewhere safe"
echo "(a password manager is best). Nothing shows while you type it."
while :; do
  read -r -s -p "Password: " P1; echo
  read -r -s -p "Same password again: " P2; echo
  if [ "$P1" != "$P2" ]; then echo "They don't match. Try again."; continue; fi
  if [ "${#P1}" -lt 12 ]; then echo "Please use at least 12 characters."; continue; fi
  break
done
export RBSB_UPLOAD_PW="$P1"; unset P1 P2
keytool -genkeypair -storetype PKCS12 -keystore "$KS" -alias "$ALIAS" \
  -storepass:env RBSB_UPLOAD_PW -keypass:env RBSB_UPLOAD_PW \
  -keyalg RSA -keysize 4096 -validity 10950 \
  -dname "CN=Shane BlackbuRn, OU=RBSB-Weather Watch upload key, O=RBSB-Weather, C=NZ"
keytool -list -v -keystore "$KS" -alias "$ALIAS" -storepass:env RBSB_UPLOAD_PW \
  | grep -E "Owner:|SHA256:" > "$DIR/rbsb-watch-upload-cert.txt"
unset RBSB_UPLOAD_PW
base64 -w 0 "$KS" > "$KS.base64"
chmod 600 "$KS" "$KS.base64" "$DIR/rbsb-watch-upload-cert.txt"

echo
echo "Done. Your upload key:"
cat "$DIR/rbsb-watch-upload-cert.txt"
echo
echo "Next (docs/PLAY_BETA.md, step 3):"
echo "  1. Back up $KS and its password (for example on a USB stick kept somewhere safe)."
echo "  2. Paste the contents of $KS.base64 into the GitHub secret RBSB_UPLOAD_KEYSTORE_B64,"
echo "     then delete that .base64 file:   rm \"$KS.base64\""
echo "  3. Never send the key or its password to anyone, including Claude."
echo "The secret RBSB_UPLOAD_STORE_PASSWORD is the password you just chose, and"
echo "RBSB_UPLOAD_KEY_ALIAS is:  $ALIAS"
