@echo off
set "PATH=C:\Users\sriji\Downloads\mingit\cmd;C:\Users\sriji\Downloads\gh;%PATH%"
cd /d C:\Users\sriji\.gemini\antigravity\scratch\pixel_launcher_custom

git add -A
git commit -m "LW Launcher v5.1: Liquid Glass Widget Picker, Lawnchair parity & real showcase site"
git push origin main

gh release create v5.1 "release\LW_Launcher_v5.1.aab" "release\LW_Launcher_v5.1.apk" "release\LW_Launcher.aab" "release\LW_Launcher.apk" --title "LW Launcher v5.1 - Liquid Glass, Widget Picker & Lawnchair Parity" --notes-file "release_notes_v51.md"
gh release view v5.1
