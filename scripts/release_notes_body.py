#!/usr/bin/env python3
"""Format only the exact signed candidate's bilingual notes for GitHub Releases."""
import json
import pathlib
import sys

data = json.loads(pathlib.Path(sys.argv[1]).read_text(encoding="utf-8"))
entry = data["history"][-1]
assert entry["code"] == data["versionCode"] and entry["version"] == data["versionName"]
tag = data["tag"]
assert tag == "v" + entry["version"]
development = "-dev." in entry["version"]
base = "https://github.com/dpsmpx/DP_Launcher/blob/" + tag + "/docs/"
print("## English")
if development:
    print("\n**Prerelease.** Export a backup before installing. Going back to an older version may require uninstalling the app, which erases local data.\n")
for line in entry["en"]:
    print("- " + line)
print("\n[Full changelog](" + base + "CHANGELOG.en.md)")
print("\nSigned APK for Android 8.0 and later. CI and upgrade tests on API 26 and 35 emulators passed. Physical device testing is still pending.")
print("\n## Русский")
if development:
    print("\n**Пререлиз.** Перед установкой сохраните резервную копию. Для возврата к старой версии может потребоваться удаление приложения вместе с локальными данными.\n")
for line in entry["ru"]:
    print("- " + line)
print("\n[Полная история изменений](" + base + "CHANGELOG.md)")
print("\nПодписанный APK для Android 8.0 и новее. CI и проверка обновления на эмуляторах API 26 и 35 прошли успешно. Проверка на физических устройствах ещё предстоит.")
print(f'\nSHA-256 · `{data["apk"]}`\n\n`{data["sha256"]}`')
