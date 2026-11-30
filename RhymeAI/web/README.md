# RhymeAI Web

Интерфейс работает в браузере без API-ключей. Он использует веса data/model.json и фонетические словари, экспортированные из Python.

Из каталога RhymeAI:

    python -m pip install -r requirements.txt
    python export_web.py
    node --test web/engine.test.mjs
    python -m http.server 8000 --directory site

Откройте http://localhost:8000. В исходном web/ нет сгенерированных JSON-файлов; открывать index.html напрямую недостаточно.

GitHub Actions RhymeAI Web собирает сайт, проверяет JavaScript и загружает артефакт. Для публикации в Settings → Pages выберите Source: GitHub Actions, если автоматическая настройка не сработала. Ожидаемый адрес: https://dhsjsjs721-collab.github.io/TargetClaim/ после успешного deployment.

Обучение остаётся в Python; после обновления model.json новый экспорт использует новые веса. Оценка рядом с созвучием — балл ранжирования, не вероятность. Полный английский словарь загружается по требованию.
