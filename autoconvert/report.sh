#!/bin/bash
# report.sh — сгенерировать отчёт о прогрессе и сохранить на Desktop

PROGRESS_FILE="/Users/evgeniy/Documents/android-meetway/autoconvert/progress.json"
REPORT_FILE="/Users/evgeniy/Desktop/STATUS_MEETWAY_CONVERT.txt"

if [ ! -f "$PROGRESS_FILE" ]; then
  echo "❌ Нет файла прогресса" > "$REPORT_FILE"
  exit 1
fi

COMPLETED=$(grep -o '"status": "completed"' "$PROGRESS_FILE" 2>/dev/null | wc -l || echo "0")
FAILED=$(grep -o '"status": "failed"' "$PROGRESS_FILE" 2>/dev/null | wc -l || echo "0")
TOTAL=$(grep -o '"total_files": [0-9]*' "$PROGRESS_FILE" | awk '{print $2}' || echo "36")
CURRENT=$(grep -o '"current_index": [0-9]*' "$PROGRESS_FILE" | awk '{print $2}' || echo "0")
STATUS=$(grep -o '"status": "[^"]*"' "$PROGRESS_FILE" | head -1 | awk -F'"' '{print $4}' || echo "unknown")
PERCENT=$(( COMPLETED * 100 / TOTAL ))

cat > "$REPORT_FILE" << EOF
╔═══════════════════════════════════════════════════════╗
║ MeetWay iOS → Android — СТАТУС КОНВЕРТАЦИИ           ║
║ $(date)              ║
╚═══════════════════════════════════════════════════════╝

Общий прогресс: $COMPLETED / $TOTAL файлов ($PERCENT%)
Статус: $STATUS
Ошибок: $FAILED

─── ЗАВЕРШЕННЫЕ ФАЙЛЫ ───
$(grep -B1 '"status": "completed"' "$PROGRESS_FILE" 2>/dev/null | grep '"ios"' | awk -F'"' '{print "✅ " $4}')

─── ОСТАЛОСЬ ───
$(grep -B1 '"status": "pending"' "$PROGRESS_FILE" 2>/dev/null | grep '"ios"' | awk -F'"' '{print "⏳ " $4}')

─── ОШИБКИ ───
$(grep -A2 '"status": "failed"' "$PROGRESS_FILE" 2>/dev/null | grep '"ios"' | awk -F'"' '{print "❌ " $4}')

EOF

echo "✅ Отчет сохранен: $REPORT_FILE"
