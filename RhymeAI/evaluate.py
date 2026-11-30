"""Small manually authored holdout: paired preference, not production accuracy."""
import csv
from rhyme import ROOT, Model, lookup, features


def evaluate():
    model=Model()
    def score(query,candidate,neural):
        aa,bb=lookup(query),lookup(candidate)
        if not aa or not bb: raise ValueError((query,candidate))
        return max((model.score(f)*.7+f[0]*.3 if neural else f[0]) for f in (features(a,b) for a in aa for b in bb))
    with (ROOT/'data/holdout.tsv').open(encoding='utf-8') as stream:
        rows=list(csv.DictReader(stream,delimiter='\t'))
    results={}
    for neural in (False,True):
        correct=0
        for row in rows:
            good=score(row['query'],row['good'],neural); bad=score(row['query'],row['bad'],neural)
            correct += good>bad
        results['MLP hybrid' if neural else 'phonetic baseline']=(correct,len(rows))
    for k,(a,b) in results.items(): print(f'{k}: {a}/{b} preferred pairs')
    return results

if __name__=='__main__': evaluate()
