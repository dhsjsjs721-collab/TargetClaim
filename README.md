# TargetClaim — Projects

Два независимых проекта в одном репозитории.

| Проект | Содержание |
| --- | --- |
| [Minecraft](Minecraft/) | TargetClaim, плагины Minecraft, сборки Gradle, ресурсы, скрипты. |
| [RhymeAI](RhymeAI/) | Русско-английский фонетический помощник для рэпа с обучаемым ранжированием. |

### Minecraft

Старый README находится в [Minecraft/README.md](Minecraft/README.md). Сборки запускаются из Minecraft. GitHub Actions расположены в корневом .github/workflows. Старый URL общего ресурс-пака сохранён через совместимую копию в resourcepacks/; редактируйте канонический пакет в Minecraft/resourcepacks/.

### RhymeAI

Документация: [RhymeAI/README.md](RhymeAI/README.md).

```bash
cd RhymeAI
python -m pip install -r requirements.txt
python rhyme.py find поток
```

Резервная копия структуры до переноса: ветка backup-before-project-split.
