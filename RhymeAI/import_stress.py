"""Import a local Wiktionary-derived TSV.gz without downloading at runtime."""
import argparse
import gzip
from pathlib import Path
from rhyme import ROOT, AC, RV, ru_tail


def convert(lines):
    for line in lines:
        fields = line.strip().split('\t')
        if len(fields) != 2:
            continue
        word, raw = fields
        try:
            index = int(raw)
        except ValueError:
            continue
        if 0 < index <= len(word) and word[index-1] in RV:
            marked = word[:index]+AC+word[index:]
            if ru_tail(marked):
                yield marked


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('source', type=Path)
    parser.add_argument('--limit', type=int, default=100000)
    args = parser.parse_args()
    if args.limit < 1: parser.error('limit must be positive')
    # Keep the external derivative separate from the seed; no redistribution by default.
    from itertools import islice
    opener = gzip.open if args.source.suffix == '.gz' else open
    target = ROOT/'data/ru_external.txt'
    with opener(args.source,'rt',encoding='utf-8') as src, target.open('w',encoding='utf-8') as dst:
        count = 0
        for word in islice(convert(src),args.limit):
            dst.write(word+'\n'); count += 1
    print(f'Imported {count} rows. Source: Wiktionary contributors; CC BY-SA 4.0. See DATA_SOURCES.md.')

if __name__=='__main__': main()
