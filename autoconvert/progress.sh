#!/bin/bash
# Loader для автономного переноса MeetWay iOS → Android
# Показывает прогресс в терминале

PROGRESS_FILE="/Users/evgeniy/Documents/android-meetway/autoconvert/progress.json"
LOG_FILE="/Users/evgeniy/Documents/android-meetway/autoconvert/log.txt"
ANDROID_DIR="/Users/evgeniy/Documents/android-meetway"
SPINNER=("⠋" "⠙" "⠹" "⠸" "⠼" "⠴" "⠦" "⠧" "⠇" "⠏")

mkdir -p "/Users/evgeniy/Documents/android-meetway/autoconvert"

echo "" > "$LOG_FILE"
echo "╔═══════════════════════════════════════════════════════════╗" >> "$LOG_FILE"
echo "║ MeetWay iOS → Android — АВТОНОМНЫЙ ПЕРЕНОС             ║" >> "$LOG_FILE"
echo "║ Старт: $(date)                              ║" >> "$LOG_FILE"
echo "╚═══════════════════════════════════════════════════════════╝" >> "$LOG_FILE"
echo "" >> "$LOG_FILE"

i=0
while true; do
  clear
  
  # Читаем прогресс
  if [ -f "$PROGRESS_FILE" ]; then
    CURRENT=$(grep -o '"current_index": [0-9]*' "$PROGRESS_FILE" | awk '{print $2}' || echo "0")
    TOTAL=$(grep -o '"total_files": [0-9]*' "$PROGRESS_FILE" | awk '{print $2}' || echo "36")
    STATUS=$(grep -o '"status": "[^"]*"' "$PROGRESS_FILE" | head -1 | awk -F'"' '{print $4}' || echo "running")
    CURRENT_FILE=$(grep -o '"current_file": "[^"]*"' "$PROGRESS_FILE" | awk -F'"' '{print $4}' || echo "инициализация...")
  else
    CURRENT=0
    TOTAL=36
    STATUS="initializing"
    CURRENT_FILE="создание плана..."
  fi

  # Считаем completed
  COMPLETED=$(grep -o '"status": "completed"' "$PROGRESS_FILE" 2>/dev/null | wc -l || echo "0")
  FAILED=$(grep -o '"status": "failed"' "$PROGRESS_FILE" 2>/dev/null | wc -l || echo "0")
  PERCENT=$(( COMPLETED * 100 / TOTAL ))
  
  SPINNER_IDX=$(( i % 10 ))
  SPIN="${SPINNER[$SPINNER_IDX]}"

  # Прогресс-бар
  BAR_WIDTH=40
  FILLED=$(( COMPLETED * BAR_WIDTH / TOTAL ))
  BAR=""
  for ((b=0; b<BAR_WIDTH; b++)); do
    if [ $b -lt $FILLED ]; then
      BAR="${BAR}█"
    else
      BAR="${BAR}░"
    fi
  done

  echo ""
  echo "  ╔══════════════════════════════════════════════════════╗"
  echo "  ║   MeetWay iOS → Android  •  АВТОНОМНЫЙ ПЕРЕНОС     ║"
  echo "  ║   $(date '+%H:%M:%S')                                      ║"
  echo "  ╚══════════════════════════════════════════════════════╝"
  echo ""
  echo "    $SPIN Прогресс: [${BAR}] $PERCENT%"
  echo ""
  echo "    ✅ Завершено: $COMPLETED / $TOTAL файлов"
  echo "    ❌ Ошибок:    $FAILED"
  echo "    📂 Сейчас:    $CURRENT_FILE"
  echo "    🔄 Статус:    $STATUS"
  echo ""
  echo "  ────────────────── ПОСЛЕДНИЕ ДЕЙСТВИЯ ────────────────"
  tail -10 "$LOG_FILE" 2>/dev/null
  echo ""
  echo "  ⏎ Для остановки: Ctrl+C"
  
  sleep 5
  i=$(( i + 1 ))
done
