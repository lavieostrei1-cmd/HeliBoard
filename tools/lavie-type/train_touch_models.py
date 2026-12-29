#!/usr/bin/env python3
"""Train tiny Hebrew touch-decoding models on pinned public text and synthetic taps.

No personal data. Generated numeric weights are CC BY-SA 4.0 (see Hebrew-data notice).
Requires numpy and scikit-learn; inference has no dependency on Python or network.
"""
import argparse
from collections import Counter, defaultdict
from pathlib import Path
import hashlib
import json
import numpy as np
from sklearn.neural_network import MLPClassifier
from sklearn.metrics import log_loss
from build_hebrew_lexicon import sentence_tokens, valid

ROOT = Path(__file__).resolve().parents[2]
HASHES = {
    "wiki-train": "29b143ddbbad01d119c721868de534fbad0a56da3fa0dbbc40d55eac64c71b9e",
    "wiki-dev": "88b1182a41a51bb34912782b1568c6f28d5290e41cab2dcf0cb001449c929ed8",
    "wiki-test": "57af21391a7e031d1581256fa5dc3fd7b97de81356ff782e613705ae5ac52e07",
    "knesset-train": "0f79ee553b5314e4c603ebbcef08e2f8a41280ab805860a48aa56d56ceda986c",
    "knesset-dev": "ffee3b58c597de17ae934be4521a7e7d1955392d72a1eb6542c35a0ac8089d0c",
    "knesset-test": "9f646c1af22f58ca404be2be92481b3395683dfcb6d8cc31dbb4a530a6d3bd55",
}
N = 27
PAD = 27
WINDOW = 4
ROWS = ("'-קראטוןםפ", "שדגכעיחלךף", "זסבהנמצתץ")


def sequences(paths):
    xx, yy = [], []
    for path in paths:
        for sent in sentence_tokens(path):
            for word in sent:
                if not valid(word):
                    continue
                seq = [PAD] * WINDOW + [ord(c)-ord("א") for c in word]
                for i in range(WINDOW, len(seq)):
                    xx.append(seq[i-WINDOW:i])
                    yy.append(seq[i])
    return np.array(xx, dtype=np.int32), np.array(yy, dtype=np.int32)


def onehot(x):
    result = np.zeros((len(x), WINDOW*(N+1)), dtype=np.float32)
    for i in range(WINDOW):
        result[np.arange(len(x)), i*(N+1)+x[:, i]] = 1
    return result


def metrics(p, y):
    return {"top1": round(float(np.mean(p.argmax(1)==y)), 5),
            "top3": round(float(np.mean(np.any(np.argsort(p, axis=1)[:, -3:]==y[:, None], axis=1))), 5),
            "nll": round(float(log_loss(y,p,labels=list(range(N)))), 5)}


def backoff(train_x, train_y, test_x):
    counts=[defaultdict(Counter) for _ in range(WINDOW+1)]
    for x,y in zip(train_x, train_y):
        for k in range(WINDOW+1):
            counts[k][tuple(x[-k:]) if k else ()][int(y)]+=1
    res=np.empty((len(test_x),N),dtype=np.float32)
    for i,x in enumerate(test_x):
        p=np.full(N,1/N)
        for k in range(WINDOW+1):
            ctr=counts[k].get(tuple(x[-k:]) if k else ())
            if not ctr:continue
            n=sum(ctr.values())
            row=np.array([ctr.get(j,0) for j in range(N)])
            p=(row+8*p)/(n+8)
        res[i]=p
    return res


def spatial_data(seed, count):
    rng=np.random.default_rng(seed)
    fast=rng.integers(0,2,count).astype(float)
    noise=0.17+0.09*fast
    dx=rng.normal(0,noise);dy=rng.normal(0,noise)
    # Balanced positive and nearby negative candidates; use absolute normalized
    # residuals so learned likelihood is symmetric around the adapted center.
    nx=[]; labels=[]
    for i in range(count):
        nx.append([abs(dx[i]),abs(dy[i]),fast[i]]); labels.append(1)
        off=[(1,0),(-1,0),(0,1),(0,-1),(1,1),(-1,-1)][int(rng.integers(6))]
        nx.append([abs(dx[i]+off[0]),abs(dy[i]+off[1]),fast[i]]);labels.append(0)
    return np.array(nx,dtype=np.float32),np.array(labels)


def java_array(name, arr):
    flat=arr.astype(np.float32).reshape(-1)
    lines=[]
    for i in range(0,len(flat),12):
        lines.append("        "+", ".join(f"{float(v):.8g}f" for v in flat[i:i+12]))
    return "    static final float[] "+name+" = {\n"+",\n".join(lines)+"\n    };\n"


def main():
    ap=argparse.ArgumentParser()
    ap.add_argument("--data",type=Path,required=True)
    ap.add_argument("--prefixes",type=Path, help="Optional local temporary public test prefixes for host benchmark")
    ap.add_argument("--output",type=Path, default=ROOT/"app/src/main/java/helium314/keyboard/latin/touch/HebrewTouchWeights.java")
    args=ap.parse_args()
    for name, sha in HASHES.items():
        if hashlib.sha256((args.data/name).read_bytes()).hexdigest()!=sha:
            raise ValueError("invalid corpus hash: "+name)
    if args.prefixes is not None:
        with args.prefixes.open("w", encoding="utf-8") as f:
            for name in ("wiki-test","knesset-test"):
                for sent in sentence_tokens(args.data/name):
                    for word in sent:
                        if valid(word):
                            for i in range(2,len(word)):
                                f.write(word[:i]+"\t"+word[i]+"\n")
    x,y=sequences([args.data/n for n in ("wiki-train","knesset-train")])
    devx,devy=sequences([args.data/n for n in ("wiki-dev","knesset-dev")])
    ts,ty=sequences([args.data/n for n in ("wiki-test","knesset-test")])
    X=onehot(x)
    # Compare compact hidden sizes on development data, then evaluate chosen
    # model once on test. No selection by test results.
    models=[]
    for width in (16,32):
        lm=MLPClassifier(hidden_layer_sizes=(width,),activation="relu",solver="adam",
                         batch_size=1024, max_iter=14, random_state=37,alpha=0.0005,
                         learning_rate_init=0.005,tol=0.00001)
        lm.fit(X,y)
        assert list(lm.classes_)==list(range(N))
        dev=metrics(lm.predict_proba(onehot(devx)),devy)
        models.append((dev["nll"],lm,width,dev))
    _,lm,width,_=min(models,key=lambda row:row[0])
    sx,sy=spatial_data(79,30000)
    sp=MLPClassifier(hidden_layer_sizes=(8,),activation="relu",solver="adam",
                     batch_size=512,max_iter=15,random_state=42,learning_rate_init=.004)
    sp.fit(sx,sy)
    sv, st=spatial_data(83,5000)
    report={"lm_dev_candidates":[{"width":w,"metrics":m} for _,_,w,m in models],
            "lm_hidden":width,"neural_test":metrics(lm.predict_proba(onehot(ts)),ty),
            "backoff_test":metrics(backoff(x,y,ts),ty),
            "spatial_binary_synthetic_accuracy":float(sp.score(sv,st)),
            "train_characters":len(y),"test_characters":len(ty)}
    code="// SPDX-License-Identifier: CC-BY-SA-4.0\n// Generated by tools/lavie-type/train_touch_models.py.\npackage helium314.keyboard.latin.touch;\n\nfinal class HebrewTouchWeights {\n"
    code+=f"    static final int LM_HIDDEN = {width};\n"
    for model, prefix in ((lm,"LM"),(sp,"SP")):
        for layer,(coef,bias) in enumerate(zip(model.coefs_,model.intercepts_)):
            code+=java_array(prefix+"_W"+str(layer),coef)
            code+=java_array(prefix+"_B"+str(layer),bias)
    code+="    private HebrewTouchWeights() {}\n}\n"
    args.output.write_text(code)
    print(json.dumps(report,indent=2))

if __name__=="__main__":
    main()
