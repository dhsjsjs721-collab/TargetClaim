# Sources

The bundled Russian seed is manually generated and not proofread by a linguist. The English lexicon is supplied by the installed CMUdict package: https://github.com/cmusphinx/cmudict/blob/master/LICENSE.

Optional external stress data: https://github.com/eugenysilin/russian-ukrainian-stress-data (derived from Wiktionary by Wiktionary contributors, CC BY-SA 4.0: https://creativecommons.org/licenses/by-sa/4.0/). `import_stress.py` converts code-point positions to combining accents, filters unsupported rows and selects a bounded prefix of the input. The resulting `data/ru_external.txt` is a modified derivative under CC BY-SA 4.0, excluded from the source archive and git. If redistributing, preserve attribution, modification notice and the license. The upstream dataset preserves only one reading for many homographs; the manually supplied seed takes precedence. A prefix of an alphabetical table is NOT a representative sample of common Russian words.
