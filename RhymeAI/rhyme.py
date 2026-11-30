"""Stress-aware rhyme retrieval with a small trainable neural ranking model."""
import argparse
import csv
import json
import random
import re
from collections import defaultdict
from functools import lru_cache
from pathlib import Path

import cmudict
import numpy as np

ROOT = Path(__file__).resolve().parent
AC = '\u0301'
RV = 'аеёиоуыэюя'
V = set('a e i o u ɨ ə ɑ æ ʌ ɔ ʊ ɪ ɛ ɜ ai au oi ei ou ər'.split())
RUS = dict(zip('абвгдезийклмнопрстуфхцчшщыэюяё', 'a b v g d e z i j k l m n o p r s t u f x ts tʃ ʂ ɕ ɨ e u a o'.split()))
DEVOICE = dict(zip('b v g d z ʐ'.split(), 'p f k t s ʂ'.split()))
RUS['ж'] = 'ʐ'
ARP = dict(zip('AA AE AH AO AW AY EH ER EY IH IY OW OY UH UW B CH D DH F G HH JH K L M N NG P R S SH T TH V W Y Z ZH'.split(), 'ɑ æ ʌ ɔ au ai ɛ ɜ ei ɪ i ou oi ʊ u b tʃ d ð f g h dʒ k l m n ŋ p r s ʃ t θ v w j z ʒ'.split()))


def bare(word):
    return word.lower().replace(AC, '').strip()


def ru_tail(marked):
    marked = marked.lower().strip()
    word = bare(marked)
    if not re.fullmatch('[а-яё]+', word):
        return None
    if AC in marked:
        if marked.count(AC) != 1:
            return None
        idx = marked.index(AC) - 1
        if idx < 0 or word[idx] not in RV:
            return None
    elif 'ё' in word:
        idx = word.index('ё')
    else:
        inds = [i for i, c in enumerate(word) if c in RV]
        if len(inds) != 1:
            return None
        idx = inds[0]
    if word == 'бог': return ('o','x')
    out = []
    for i in range(idx, len(word)):
        c = word[i]
        if c in 'ьъ':
            continue
        nxt = word[i+1:i+2]
        if c in RV:
            if i != idx and c in 'еёюя' and word[i-1] in RV+'ьъ':
                out.append('j')
            sound = RUS[c]
            if c == 'и' and i and word[i-1] in 'жшц': sound = 'ɨ'
            if i > idx:
                if c in 'ао': sound = 'ə'
                if c in 'ея': sound = 'i' if word[i-1] in 'чщй' or word[i-1] not in 'жшц' else 'ɨ'
            out.append(sound)
        else:
            sound = RUS[c]
            if nxt and nxt in 'еёиюяь' and c not in 'жшцчщй': sound += 'ʲ'
            # Final obstruent devoicing, including consonants before soft sign.
            if not word[i+1:].strip('ьъ') or nxt in ('п','ф','к','т','с','ш','х','ц','ч','щ'):
                sound = DEVOICE.get(sound.rstrip('ʲ'), sound.rstrip('ʲ')) + ('ʲ' if sound.endswith('ʲ') else '')
            out.append(sound)
    # Long doubled consonants are commonly shortened word-finally.
    if len(out)>1 and out[-1]==out[-2] and out[-1] not in V:
        out.pop()
    return tuple(out)


def en_tail(phones):
    stresses = [i for i,p in enumerate(phones) if p.endswith('1')]
    if not stresses: stresses = [i for i,p in enumerate(phones) if p.endswith('2')]
    if not stresses: return None
    return tuple('ə' if p == 'AH0' else 'ər' if p == 'ER0' else ARP[p.rstrip('012')] for p in phones[stresses[-1]:])


def russian_entries():
    seed = (ROOT/'data/ru.txt').read_text(encoding='utf-8').split()
    yield from seed
    external = ROOT/'data/ru_external.txt'
    if external.exists():
        known = {bare(w) for w in seed}
        with external.open(encoding='utf-8') as stream:
            for line in stream:
                w = line.strip()
                if bare(w) not in known:
                    yield w


@lru_cache(maxsize=1)
def lexicons():
    ru = defaultdict(set)
    for w in russian_entries():
        t = ru_tail(w)
        if t: ru[bare(w)].add(t)
    en = defaultdict(set)
    for w, variants in cmudict.dict().items():
        if not re.fullmatch('[a-z]+', w): continue
        for p in variants:
            t = en_tail(p)
            if t: en[w].add(t)
    common = set((ROOT/'data/en_common.txt').read_text().split())
    # 'Nice' (the French city) is not the ordinary adjective nice.
    en['nice'] = {en_tail(cmudict.dict()['nice'][0])}
    return ru, en, common


def lookup(word):
    ru,en,_ = lexicons()
    w = bare(word)
    if re.fullmatch('[а-яё]+',w):
        explicit = ru_tail(word) if AC in word or 'ё' in word else None
        return {explicit} if explicit else ru.get(w) or ({ru_tail(w)} if ru_tail(w) else set())
    return en.get(w, set())


VG = [set('o ɔ ɑ ʌ'.split()),set('i ɪ e ɛ ei'.split()),set('u ʊ ou'.split()),set('a ɑ æ ʌ'.split()),set('ɨ ɪ i'.split())]
CG = [set('s z θ ð'.split()),set('ʂ ʃ ʒ ʐ ɕ'.split()),set('tʃ dʒ'.split()),set('r l'.split()),set('v w f'.split()),set('b p'.split()),set('g k'.split()),set('d t'.split())]


def cost(a,b):
    if a == b: return 0.
    if frozenset((a,b)) == frozenset(('o','ɔ')): return .15
    if frozenset((a,b)) == frozenset(('e','ɛ')): return .15
    if frozenset((a,b)) == frozenset(('e','i')): return .55
    if frozenset((a,b)) in (frozenset(('o','ɑ')),): return .25
    if frozenset((a,b)) in (frozenset(('o','ʌ')),frozenset(('o','ʊ')),frozenset(('o','u'))): return .65
    if a.rstrip('ʲ') == b.rstrip('ʲ'): return .25
    if any(a in g and b in g for g in VG+CG): return .35
    if (a,b) in [('ai','a'),('a','ai'),('ou','o'),('o','ou')]: return .5
    return 1.


def distance(a,b):
    row = list(range(len(b)+1))
    for i,x in enumerate(a,1):
        nr = [i]
        for j,y in enumerate(b,1): nr.append(min(row[j]+1,nr[-1]+1,row[j-1]+cost(x,y)))
        row = nr
    return row[-1]


def canonical(t):
    # Russian /aj/ vs English /aɪ/, etc. Only for approximate matching.
    if len(t)>1 and t[1]=='j' and t[0] in ('a','o','u','e'):
        return ({'a':'ai','o':'oi','u':'u','e':'ei'}[t[0]],)+t[2:]
    return t


def features(a,b):
    a,b = canonical(a),canonical(b)
    suffix = 0
    for x,y in zip(reversed(a),reversed(b)):
        if cost(x,y)>.35: break
        suffix += 1
    return [1-distance(a,b)/max(len(a),len(b)),1-cost(a[0],b[0]),1-cost(a[-1],b[-1]),min(len(a),len(b))/max(len(a),len(b)),suffix/max(len(a),len(b)),float(a==b)]


class Model:
    def __init__(self,path=None):
        p = Path(path or ROOT/'data/model.json')
        obj = json.loads(p.read_text())
        self.w,self.b,self.v,self.c = [np.asarray(obj[k],dtype=float) for k in ('w','b','v','c')]

    def score(self,x):
        return float(1/(1+np.exp(-np.clip(np.tanh(np.asarray(x)@self.w+self.b)@self.v+self.c,-40,40))))


def train(path=None):
    ru,en,common = lexicons()
    rng = random.Random(42)
    tails = sorted(set(t for d in (ru,{k:en[k] for k in common if k in en}) for ts in d.values() for t in ts))
    x,y = [],[]
    # Bound training time when a large external lexicon is installed.
    if len(tails)>4000: tails = rng.sample(tails,4000)
    for a in tails:
        x.append(features(a,a)); y.append(1.)
        for b in rng.sample(tails,min(7,len(tails))):
            f = features(a,b)
            x.append(f); y.append(float(np.clip(.65*f[0]+.2*f[1]+.15*f[2],0,1)) if f[0]>.45 else 0.)
    with (ROOT/'data/feedback.tsv').open(encoding='utf-8') as fh:
        for row in csv.DictReader(fh,delimiter='\t'):
            aa,bb = lookup(row['query']),lookup(row['candidate'])
            if not aa or not bb: raise ValueError(f"Unknown feedback word: {row}")
            ff = max((features(a,b) for a in aa for b in bb),key=lambda f:f[0])
            label = float(row['label'])
            if not 0<=label<=1: raise ValueError('Label must be 0..1')
            for _ in range(35): x.append(ff); y.append(label)
    x,y = np.asarray(x),np.asarray(y)
    gen = np.random.default_rng(42)
    w = gen.normal(0,.25,(6,12)); b=np.zeros(12); v=gen.normal(0,.25,12); c=np.array(0.)
    for _ in range(350):
        h=np.tanh(x@w+b); pred=1/(1+np.exp(-np.clip(h@v+c,-40,40)))
        error=(pred-y)/len(y); dh=error[:,None]*v*(1-h*h)
        w-=.16*(x.T@dh); b-=.16*dh.sum(axis=0); v-=.16*(h.T@error); c-=.16*error.sum()
    p=Path(path or ROOT/'data/model.json')
    p.write_text(json.dumps(dict(w=w.tolist(),b=b.tolist(),v=v.tolist(),c=c.tolist()),indent=2))
    print(f'Training examples (including repetitions): {len(y)}; training MAE: {np.mean(abs(pred-y)):.4f}')


def find(word,limit=12,all_english=False,near=False):
    ru,en,common=lexicons(); target=lookup(word)
    if not target: raise ValueError('Слово неизвестно: укажите ударение (например, пото́к) или добавьте его в словарь.')
    model=Model(); is_ru=bool(re.fullmatch('[а-яё]+',bare(word)))
    result={}
    for name,source in [('ru',ru),('en',en if all_english else {k:en[k] for k in common if k in en})]:
        same=(name=='ru')==is_ru
        exact=[]; approx=[]; cache={}
        for candidate,ts in source.items():
            if candidate==bare(word): continue
            if same and target.intersection(ts):
                exact.append(candidate); continue
            if same and not near: continue
            best=0.
            for t in ts:
                if t not in cache:
                    fs=[features(a,t) for a in target]
                    cache[t]=max((model.score(f)*.7+f[0]*.3 for f in fs if f[0]>=.60 and f[1]>=.65 and f[2]>=.65 and (same or max(f[1],f[2])>=.85)),default=0.)
                best=max(best,cache[t])
            if best>=.52: approx.append((candidate,best))
        syllables = sum(c in RV for c in bare(word))
        exact.sort(key=lambda w:(name=='en' and w not in common,abs(sum(c in RV for c in w)-syllables) if name=='ru' and is_ru else 0,len(w),w))
        approx.sort(key=lambda x:(-x[1],name=='en' and x[0] not in common,len(x[0]),x[0]))
        result[name]={'exact':exact[:limit],'near':approx[:limit]}
    return result


def main():
    parser=argparse.ArgumentParser(description=__doc__)
    sub=parser.add_subparsers(dest='cmd',required=True)
    q=sub.add_parser('find'); q.add_argument('word'); q.add_argument('-n',type=int,default=12); q.add_argument('--all-english',action='store_true'); q.add_argument('--near',action='store_true'); q.add_argument('--json',action='store_true')
    sub.add_parser('train')
    fb=sub.add_parser('feedback'); fb.add_argument('query'); fb.add_argument('candidate'); fb.add_argument('label',type=float)
    args=parser.parse_args()
    if args.cmd=='train': train(); return
    if args.cmd=='feedback':
        if not 0<=args.label<=1 or not lookup(args.query) or not lookup(args.candidate): parser.error('Use known or stress-marked words and a label from 0 to 1.')
        with (ROOT/'data/feedback.tsv').open('a',encoding='utf-8',newline='') as fh:
            csv.writer(fh,delimiter='\t',lineterminator='\n').writerow([args.query,args.candidate,args.label])
        print('Saved. Run python rhyme.py train to update the model.'); return
    if not 1<=args.n<=100: parser.error('-n must be 1..100')
    try: result=find(args.word,args.n,args.all_english,args.near)
    except ValueError as e: parser.error(str(e))
    if args.json: print(json.dumps(result,ensure_ascii=False,indent=2)); return
    langs=[('ru','Русские'),('en','Английские')]
    if not re.fullmatch('[а-яё]+',bare(args.word)): langs.reverse()
    for lang,label in langs:
        r=result[lang]
        if (lang=='ru')==bool(re.fullmatch('[а-яё]+',bare(args.word))):
            print(f'{label} точные: '+(', '.join(r['exact']) or '—'))
        if r['near'] or (lang=='ru')!=bool(re.fullmatch('[а-яё]+',bare(args.word))) or args.near:
            print(f'{label} созвучия: '+(', '.join(f'{w} ({s:.2f})' for w,s in r['near']) or '—'))

if __name__=='__main__': main()
