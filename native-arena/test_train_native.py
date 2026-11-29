"""Synthetic fixture only; no native-game performance claims."""
import json, tempfile, subprocess, sys
from pathlib import Path
import numpy as np
from train_native import load

with tempfile.TemporaryDirectory() as temp:
    root=Path(temp); dataset=root/"test.jsonl"; out=root/"candidate.bin"
    rng=np.random.default_rng(2603)
    with dataset.open("w") as f:
        for episode in range(10):
            for step in range(10):
                for side in range(2):
                    state=rng.random(10).tolist()
                    after=rng.random(10).tolist()
                    row=dict(round=episode,side=side,state=state,action=step%11,reward=.1,next=after,done=step==9)
                    f.write(json.dumps(row)+"\n")
    train,test=load(dataset)
    assert len(train[0])==160 and len(test[0])==40
    subprocess.run([sys.executable,str(Path(__file__).parent/"train_native.py"),str(dataset),"--steps","40","--output",str(out)],check=True)
    data=np.fromfile(out,dtype="<f4")
    assert data.shape==(187,) and np.isfinite(data).all()
print("Synthetic offline trainer smoke test passed (not a native duel)")
