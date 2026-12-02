@echo off
rem Version 0.337 : construit le jeu final (executable et Java compris, sans bots ni outils de test).
rem Le zip arrive dans app\build\distributions\Idle-<version>-windows.zip ; le jeu se lance par Idle\Idle.exe.
cd /d "%~dp0"
call gradlew.bat :app:jeuFinal
pause
