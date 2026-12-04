#!/usr/bin/env bash
# Compile l'application et dépose EDL.apk dans ce dossier.
# Seul Docker est nécessaire : le SDK Android et Gradle sont fournis par l'image.
#   ./build-apk.sh                 -> EDL.apk (version « release », signée)
#   EDL_DOCKER_IMAGE=... ./build-apk.sh   pour utiliser une autre image Android
set -euo pipefail
cd "$(dirname "$0")"

IMAGE="${EDL_DOCKER_IMAGE:-ghcr.io/cirruslabs/android-sdk:34}"
echo "Image Docker : $IMAGE"
echo "(le premier lancement télécharge l'image et Gradle : comptez quelques minutes)"

docker run --rm \
  -v "$PWD":/projet -w /projet \
  -v edl-gradle-cache:/root/.gradle \
  "$IMAGE" \
  bash -c "chmod +x gradlew && ./gradlew --no-daemon assembleRelease; s=\$?; chown -R $(id -u):$(id -g) /projet; exit \$s"

cp app/build/outputs/apk/release/app-release.apk ./EDL.apk
echo
echo "APK prêt : $PWD/EDL.apk"
echo "Copiez-le sur le téléphone et ouvrez-le pour l'installer."
