#!/usr/bin/env python3
"""Offline DQN experiment on native Minecraft transitions. Never drives a client."""
import argparse, base64, json, re
from pathlib import Path
import numpy as np

def load(path):
    rows=[]
    with open(path, encoding="utf-8") as file:
        for line in file:
            r=json.loads(line)
            x=np.asarray(r["state"],dtype=np.float32)
            y=np.asarray(r["next"],dtype=np.float32)
            a=int(r["action"]); reward=float(r["reward"])
            if x.shape!=(10,) or y.shape!=(10,) or not np.isfinite(x).all() or not np.isfinite(y).all() or not 0<=a<11 or not np.isfinite(reward) or type(r["done"]) is not bool:
                raise ValueError("Invalid native transition")
            rows.append((int(r["round"]),x,a,reward,y,r["done"]))
    if not rows: raise ValueError("Empty dataset")
    # Last 20% of complete episodes held out; never split an episode.
    completed={r[0] for r in rows if r[5]}
    rounds=sorted(completed)
    if len(rounds)<5: raise ValueError("At least five completed rounds required")
    cutoff=rounds[max(1,int(len(rounds)*.8))]
    def arrays(data):
        return tuple(np.asarray(a) for a in zip(*[r[1:] for r in data]))
    return arrays([r for r in rows if r[0] in completed and r[0]<cutoff]),arrays([r for r in rows if r[0] in completed and r[0]>=cutoff])

def forward(w,x):
    h=np.maximum(0,x@w[:80].reshape(8,10).T+w[80:88])
    q=h@w[88:176].reshape(11,8).T+w[176:]
    return h,q

def update(w,target,data,indices,lr=.0005):
    x,a,r,y,d=(v[indices] for v in data)
    h,q=forward(w,x)
    expected=r+.97*(1-d)*forward(target,y)[1].max(axis=1)
    error=q[np.arange(len(a)),a]-expected
    dq=np.zeros_like(q); dq[np.arange(len(a)),a]=np.clip(error,-1,1)/len(a)
    dh=(dq@w[88:176].reshape(11,8))*(h>0)
    gradient=np.concatenate(((dh.T@x).ravel(),dh.sum(axis=0),(dq.T@h).ravel(),dq.sum(axis=0)))
    w-=lr*np.clip(gradient,-5,5).astype(np.float32)
    return float(np.mean(np.abs(error)))

def held_error(w,target,data):
    x,a,r,y,d=data
    q=forward(w,x)[1]
    expected=r+.97*(1-d)*forward(target,y)[1].max(axis=1)
    return float(np.mean(np.abs(q[np.arange(len(a)),a]-expected)))

def main():
    parser=argparse.ArgumentParser()
    parser.add_argument("dataset",type=Path); parser.add_argument("--agent",type=int,choices=range(4),default=2)
    parser.add_argument("--steps",type=int,default=2000); parser.add_argument("--output",type=Path,default=Path("native_candidate.bin"))
    args=parser.parse_args()
    source=(Path(__file__).parent/"src/main/java/pvp/ModelCatalog.java").read_text()
    models=re.findall(r'"([A-Za-z0-9+/=]{1000})"',source)
    w=np.frombuffer(base64.b64decode(models[args.agent]),dtype="<f4").copy()
    if w.shape!=(187,): raise ValueError("Invalid model")
    train,test=load(args.dataset); rng=np.random.default_rng(2603)
    target=w.copy(); fixed_target=w.copy()
    print("train transitions",len(train[0]),"held-out transitions",len(test[0]))
    print("initial held-out TD MAE against fixed target",held_error(w,fixed_target,test))
    for step in range(args.steps):
        update(w,target,train,rng.integers(0,len(train[0]),size=64))
        if (step+1)%200==0: target=w.copy()
    if not np.isfinite(w).all(): raise ValueError("Non-finite weights")
    print("candidate held-out TD MAE against fixed target",held_error(w,fixed_target,test))
    args.output.write_bytes(w.astype("<f4").tobytes())
    print("Candidate saved. TD error is not win rate; validate in native arena before any deployment.")

if __name__=="__main__": main()
