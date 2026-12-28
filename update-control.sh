#!/usr/bin/env bash
set -euo pipefail

FILE="update.json"

ensure_file() {
  if [ ! -f "$FILE" ]; then
    cat > "$FILE" << 'JSON'
{
  "enableUpdate": true,
  "title": "Versi baru tersedia",
  "versionCode": 500,
  "versionName": "1.0.0",
  "forceUpdate": false,
  "changelog": "- Perbaikan bug\n- Peningkatan performa"
}
JSON
  fi
}

push_github() {
  local msg="${1:-chore(update): update update.json}"
  echo ""
  echo "Mengirim update.json ke GitHub..."
  git add "$FILE"
  if git diff --cached --quiet; then
    echo "Tidak ada perubahan baru pada $FILE."
    return 0
  fi
  git commit -m "$msg"
  git pull --rebase origin main
  git push origin main
  echo "Berhasil! update.json sudah aktif di GitHub."
}

show_status() {
  python3 - "$FILE" << 'PY'
import json, sys
with open(sys.argv[1], "r", encoding="utf-8") as f:
    d = json.load(f)
enabled = d.get("enableUpdate", d.get("enabled", True))
print("========================================")
print("   VALORA UPDATE CONTROL (GitHub/Termux)")
print("========================================")
print(f"  enableUpdate  : {'true (AKTIF)' if enabled else 'false (NONAKTIF)'}")
print(f"  title         : {d.get('title', 'Versi baru tersedia')}")
print(f"  versionName   : {d.get('versionName', '1.0.0')}")
print(f"  versionCode   : {d.get('versionCode', 500)}")
print(f"  forceUpdate   : {'true (Wajib)' if d.get('forceUpdate', False) else 'false (Bisa Nanti)'}")
cl = d.get("changelog", "")
if isinstance(cl, list):
    lines = cl
else:
    lines = [x.strip() for x in str(cl).splitlines() if x.strip()]
print("  changelog     :")
for line in lines:
    print(f"    {line}")
print("========================================")
PY
}

release_new_version() {
  echo ""
  read -r -p "Judul popup (Enter = Versi baru tersedia): " title_in
  read -r -p "versionName baru (contoh 1.0.1): " vname
  read -r -p "versionCode baru (contoh 501): " vcode
  read -r -p "forceUpdate / wajib update? (y/n) [n]: " force_in
  echo "Masukkan poin changelog satu per baris (baris kosong + Enter untuk selesai):"
  local lines=""
  while true; do
    read -r -p "  - " line
    [ -z "$line" ] && break
    if [ -z "$lines" ]; then
      lines="- $line"
    else
      lines="${lines}"$'\n'"- ${line}"
    fi
  done

  python3 - "$FILE" "$title_in" "$vname" "$vcode" "$force_in" "$lines" << 'PY'
import json, sys
path, title_in, vname, vcode, force_in, lines = sys.argv[1:7]
with open(path, "r", encoding="utf-8") as f:
    d = json.load(f)
d["enableUpdate"] = True
d.pop("enabled", None)
if title_in.strip():
    d["title"] = title_in.strip()
elif not d.get("title"):
    d["title"] = "Versi baru tersedia"
if vname.strip():
    d["versionName"] = vname.strip()
if vcode.strip().isdigit():
    d["versionCode"] = int(vcode.strip())
d["forceUpdate"] = force_in.strip().lower() in ("y", "yes", "ya")
if lines.strip():
    d["changelog"] = lines.strip()
with open(path, "w", encoding="utf-8") as f:
    json.dump(d, f, indent=2, ensure_ascii=False)
    f.write("\n")
PY
  push_github "chore(update): release v${vname:-update}"
}

toggle_enabled() {
  python3 - "$FILE" << 'PY'
import json, sys
path = sys.argv[1]
with open(path, "r", encoding="utf-8") as f:
    d = json.load(f)
cur = bool(d.get("enableUpdate", d.get("enabled", True)))
d["enableUpdate"] = not cur
d.pop("enabled", None)
with open(path, "w", encoding="utf-8") as f:
    json.dump(d, f, indent=2, ensure_ascii=False)
    f.write("\n")
print("enableUpdate diubah menjadi:", d["enableUpdate"])
PY
  push_github "chore(update): toggle enableUpdate"
}

toggle_force() {
  python3 - "$FILE" << 'PY'
import json, sys
path = sys.argv[1]
with open(path, "r", encoding="utf-8") as f:
    d = json.load(f)
d["forceUpdate"] = not bool(d.get("forceUpdate", False))
with open(path, "w", encoding="utf-8") as f:
    json.dump(d, f, indent=2, ensure_ascii=False)
    f.write("\n")
print("forceUpdate diubah menjadi:", d["forceUpdate"])
PY
  push_github "chore(update): toggle forceUpdate"
}

edit_changelog() {
  echo ""
  echo "Masukkan poin changelog satu per baris (baris kosong + Enter untuk selesai):"
  local lines=""
  while true; do
    read -r -p "  - " line
    [ -z "$line" ] && break
    if [ -z "$lines" ]; then
      lines="- $line"
    else
      lines="${lines}"$'\n'"- ${line}"
    fi
  done
  if [ -z "$lines" ]; then
    echo "Changelog tidak diubah."
    return 0
  fi
  python3 - "$FILE" "$lines" << 'PY'
import json, sys
path, lines = sys.argv[1:3]
with open(path, "r", encoding="utf-8") as f:
    d = json.load(f)
d["changelog"] = lines.strip()
with open(path, "w", encoding="utf-8") as f:
    json.dump(d, f, indent=2, ensure_ascii=False)
    f.write("\n")
PY
  push_github "chore(update): update changelog"
}

ensure_file

while true; do
  echo ""
  show_status
  echo " [1] Rilis versi baru (title, versionName, versionCode, changelog + push)"
  echo " [2] Nyalakan / Matikan enableUpdate (true/false)"
  echo " [3] Ubah mode forceUpdate (Wajib / Bisa Nanti)"
  echo " [4] Edit changelog (YANG BARU)"
  echo " [5] Push update.json ke GitHub sekarang"
  echo " [0] Keluar"
  echo ""
  read -r -p "Pilih menu [0-5]: " choice
  case "$choice" in
    1) release_new_version ;;
    2) toggle_enabled ;;
    3) toggle_force ;;
    4) edit_changelog ;;
    5) push_github "chore(update): sync update.json" ;;
    0) echo "Selesai."; exit 0 ;;
    *) echo "Pilihan tidak valid." ;;
  esac
done
