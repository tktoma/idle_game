#!/bin/sh
# Version 0.337 : construit le jeu final (exécutable et Java compris, sans bots ni outils de test).
# Le zip arrive dans app/build/distributions/Idle-<version>-linux.zip (ou -macos.zip sur un Mac).
cd "$(dirname "$0")" && ./gradlew :app:jeuFinal
