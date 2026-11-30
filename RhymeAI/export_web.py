"""Build the self-contained static site and phonetic dictionaries."""
import argparse
import json
import shutil
from pathlib import Path
import cmudict
from rhyme import ROOT, lexicons

def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--output', type=Path, default=ROOT / 'site')
    out = parser.parse_args().output.resolve()
    if out == ROOT or out in ROOT.parents or out == ROOT / 'web':
        parser.error('Choose a separate output directory')
    out.mkdir(parents=True, exist_ok=True)
    shutil.copytree(ROOT / 'web', out, dirs_exist_ok=True, ignore=shutil.ignore_patterns('*.test.mjs'))
    ru, en, common = lexicons()
    def pack(source):
        return {word: [list(t) for t in sorted(tails)] for word, tails in sorted(source.items())}
    def write(name, data):
        (out / name).write_text(json.dumps(data, ensure_ascii=False, separators=(',', ':')), encoding='utf-8')
    write('lexicon.json', {'ru': pack(ru), 'en': pack({w: en[w] for w in common if w in en}), 'model': json.loads((ROOT / 'data/model.json').read_text())})
    write('english-full.json', pack(en))
    (out / '.nojekyll').touch()
    (out / 'CMUDICT-LICENSE.txt').write_text(cmudict.license_string(), encoding='utf-8')
    print(f'Exported {len(ru)} Russian and {len(en)} English words')

if __name__ == '__main__':
    main()
