# Translations

Interface texts are written in English in the code: `tr("English text")`. Every other language, German included, has a
table `app/src/main/assets/i18n/<code>.json` (key = English text, inserted values as `{0}`, `{1}` …).

- `collect.py` finds all texts in the code (with `extras.py`: labels of enums, continents, model descriptions, warnings of
  the species list), appends new ones to `strings.json` and `en_list.txt` and marks those that are gone as `unused`.
- `en_list.txt`: the same texts with numbers, as a template for translating.
- `tr/<code>.txt`: the translation, one line per text in the form `number|text` (`\n` for line breaks).
- `python3 assemble.py de es fr …` checks placeholders, `%d`, line breaks and completeness and writes the JSON tables.

New texts: run `collect.py`, add the new numbers to every `tr/<code>.txt` (never renumber), run `assemble.py`.
Without a translation the app shows the English text. The translations were written by Claude (AI); corrections by native
speakers are welcome.
