#!/bin/bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
# Makes the key that signs Michiru for the Play Store. Run it once, in a terminal: it asks for a password (typing shows nothing).
# KEEP A COPY of the .jks file and the password somewhere safe.
set -e
cd "$(dirname "$0")/.."
KEY=$HOME/michiru_signing/michiru-upload.jks
[ -e "$KEY" ] || [ -e keystore.properties ] && { echo "A key already exists ($KEY or keystore.properties): nothing changed."; exit 1; }
KEYTOOL=$(command -v keytool || echo /snap/android-studio/current/jbr/bin/keytool)
while true; do
    read -rsp "Choose a password (at least 8 letters or digits): " PW; echo
    read -rsp "Again: " PW2; echo
    [ "$PW" = "$PW2" ] && [[ "$PW" =~ ^[A-Za-z0-9]{8,}$ ]] && break
    echo "They differ, are too short, or have other characters. Try again."
done
umask 077
mkdir -p "$(dirname "$KEY")"
export PW
"$KEYTOOL" -genkeypair -keystore "$KEY" -storetype PKCS12 -alias upload -keyalg RSA -keysize 4096 -validity 10950 \
    -dname "CN=Michiru" -storepass:env PW -keypass:env PW
printf 'storeFile=%s\nkeyAlias=upload\nstorePassword=%s\n' "$KEY" "$PW" > keystore.properties
echo "Done. Back up $KEY and the password."
