#!/usr/bin/env python3
"""Small CPU-only LSTM vs single-block causal Transformer language-prior experiment.

Train on public pinned train splits, select via dev, report held-out test only.
No device input. NumPy only; no Android runtime or third-party model weights.
"""
import argparse
import hashlib
import json
from pathlib import Path
import re
import time
import numpy as np
from train_touch_models import HASHES, metrics, java_array
from build_hebrew_lexicon import sentence_tokens, valid

N=27; SPACE=27; PAD=28; VOCAB=29; W=12; EMB=16; H=24
ROOT=Path(__file__).resolve().parents[2]

def data(paths):
    x=[]; prefix=[]; y=[]; eligible=[]
    for p in paths:
        for tokens in sentence_tokens(p):
            context=[PAD]*W
            for word in tokens:
                if not valid(word):
                    context=[PAD]*W
                    continue
                partial=[27]*4
                for i,c in enumerate(word):
                    letter=ord(c)-ord('א')
                    x.append(context[-W:]);prefix.append(partial[-4:])
                    y.append(letter);eligible.append(i>=2)
                    context.append(letter);partial.append(letter)
                    if len(context)>W:context=context[-W:]
                context.append(SPACE);context=context[-W:]
    return np.asarray(x,np.int32), np.asarray(prefix,np.int32), np.asarray(y,np.int32),np.asarray(eligible,bool)

def softmax(z):
    z=z-z.max(axis=-1,keepdims=True)
    p=np.exp(z)
    return p/p.sum(axis=-1,keepdims=True)

def sigmoid(z):return 1/(1+np.exp(-np.clip(z,-25,25)))

def initialize(rng,shape,scale=None):
    return (rng.normal(0,scale or np.sqrt(2/(shape[0]+shape[-1])),shape)).astype(np.float32)

class LSTM:
    def __init__(self,seed):
        r=np.random.default_rng(seed)
        self.p=dict(E=initialize(r,(VOCAB,EMB),.15),W=initialize(r,(EMB+H,4*H)),b=np.zeros(4*H,np.float32),O=initialize(r,(H,N)),ob=np.zeros(N,np.float32))
        self.p['b'][H:2*H]=1
    def forward(self,x,save=False):
        p=self.p; h=np.zeros((len(x),H),np.float32);c=np.zeros_like(h);cache=[]
        for t in range(W):
            z=np.concatenate((p['E'][x[:,t]],h),axis=1)
            a=z@p['W']+p['b']
            i,f,o=sigmoid(a[:,:3*H]).reshape(len(x),3,H).transpose(1,0,2)
            g=np.tanh(a[:,3*H:])
            old=c;c=f*c+i*g;h=o*np.tanh(c)
            if save:cache.append((z,old,c,i,f,o,g))
        return h@p['O']+p['ob'],(h,cache)
    def gradient(self,x,y):
        p=self.p;z,(h,cache)=self.forward(x,True);q=softmax(z)
        loss=-np.log(np.maximum(q[np.arange(len(y)),y],1e-9)).mean()
        q[np.arange(len(y)),y]-=1;q/=len(y)
        d={k:np.zeros_like(v) for k,v in p.items()}
        d['O']=h.T@q;d['ob']=q.sum(0);dh=q@p['O'].T;dc=np.zeros_like(dh)
        for t in reversed(range(W)):
            z,old,c,i,f,o,g=cache[t]
            tc=np.tanh(c);do=dh*tc;dc=dc+dh*o*(1-tc*tc)
            df=dc*old;di=dc*g;dg=dc*i
            da=np.concatenate((di*i*(1-i),df*f*(1-f),do*o*(1-o),dg*(1-g*g)),axis=1)
            d['W']+=z.T@da;d['b']+=da.sum(0)
            dz=da@p['W'].T;np.add.at(d['E'],x[:,t],dz[:,:EMB]);dh=dz[:,EMB:];dc=dc*f
        return loss,d

def norm(x):
    centered=x-x.mean(-1,keepdims=True)
    inv=1/np.sqrt((centered*centered).mean(-1,keepdims=True)+1e-5)
    return centered*inv,inv
def normgrad(g,n,inv):return inv*(g-g.mean(-1,keepdims=True)-n*(g*n).mean(-1,keepdims=True))

class TinyAttention:
    """One causal attention head at the final query, residual and normalized FF block."""
    def __init__(self,seed):
        r=np.random.default_rng(seed);d=EMB;f=32
        self.p=dict(E=initialize(r,(VOCAB,d),.15),P=initialize(r,(W,d),.08),
            Q=initialize(r,(d,d)),K=initialize(r,(d,d)),V=initialize(r,(d,d)),A=initialize(r,(d,d)),
            F=initialize(r,(d,f)),fb=np.zeros(f,np.float32),G=initialize(r,(f,d)),gb=np.zeros(d,np.float32),
            O=initialize(r,(d,N)),ob=np.zeros(N,np.float32))
    def forward(self,x,save=False):
        p=self.p; v0=p['E'][x]+p['P'][None,:,:];last=v0[:,-1,:]
        q=last@p['Q'];k=v0@p['K'];v=v0@p['V']
        a=softmax(np.einsum('bd,btd->bt',q,k)/np.sqrt(EMB))
        ctx=np.einsum('bt,btd->bd',a,v)
        r,inv1=norm(last+ctx@p['A'])
        ff0=r@p['F']+p['fb'];ff=np.maximum(ff0,0)
        h,inv2=norm(r+ff@p['G']+p['gb'])
        return h@p['O']+p['ob'],(v0,last,q,k,v,a,ctx,r,inv1,ff0,ff,h,inv2)
    def gradient(self,x,y):
        p=self.p;z,c=self.forward(x,True);prob=softmax(z)
        loss=-np.log(np.maximum(prob[np.arange(len(y)),y],1e-9)).mean()
        prob[np.arange(len(y)),y]-=1;prob/=len(y)
        v0,last,q,k,v,a,ctx,r,inv1,ff0,ff,h,inv2=c
        d={key:np.zeros_like(vv) for key,vv in p.items()}
        d['O']=h.T@prob;d['ob']=prob.sum(0)
        dg=normgrad(prob@p['O'].T,h,inv2)
        d['G']=ff.T@dg;d['gb']=dg.sum(0);df=(dg@p['G'].T)*(ff0>0)
        d['F']=r.T@df;d['fb']=df.sum(0)
        dr=normgrad(dg+df@p['F'].T,r,inv1)
        d['A']=ctx.T@dr;dc=dr@p['A'].T
        da=np.einsum('bd,btd->bt',dc,v);dv=a[:,:,None]*dc[:,None,:]
        ds=a*(da-(da*a).sum(1,keepdims=True))/np.sqrt(EMB)
        dq=np.einsum('bt,btd->bd',ds,k);dk=ds[:,:,None]*q[:,None,:]
        d['Q']=last.T@dq;d['K']=v0.reshape(-1,EMB).T@dk.reshape(-1,EMB)
        d['V']=v0.reshape(-1,EMB).T@dv.reshape(-1,EMB)
        dx=dk@p['K'].T+dv@p['V'].T;dx[:,-1,:]+=dr+dq@p['Q'].T
        d['P']=dx.sum(0);np.add.at(d['E'],x.reshape(-1),dx.reshape(-1,EMB))
        return loss,d

def score(model,x,y):
    out=[]
    for i in range(0,len(y),512):out.append(softmax(model.forward(x[i:i+512])[0]))
    return metrics(np.concatenate(out),y)

def train(model,x,y,dx,dy,epochs,seed):
    rng=np.random.default_rng(seed);p=model.p
    m={k:np.zeros_like(v) for k,v in p.items()};v={k:np.zeros_like(w) for k,w in p.items()}
    step=0; best=None; best_loss=float('inf')
    for ep in range(epochs):
        start=time.monotonic();order=rng.permutation(len(y));loss=0;n=0
        for i in range(0,len(y),512):
            idx=order[i:i+512];l,g=model.gradient(x[idx],y[idx]);step+=1;loss+=l*len(idx);n+=len(idx)
            gn=np.sqrt(sum(np.sum(a*a) for a in g.values()))
            if not np.isfinite(gn):raise ValueError('nonfinite gradient')
            scale=min(1,5/max(gn,1e-9))
            for k,w in p.items():
                gg=g[k]*scale;m[k]=.9*m[k]+.1*gg;v[k]=.999*v[k]+.001*gg*gg
                w-=.004*(m[k]/(1-.9**step))/(np.sqrt(v[k]/(1-.999**step))+1e-8)
        dev=score(model,dx,dy);print(type(model).__name__,ep+1,round(loss/n,4),dev,"seconds",round(time.monotonic()-start,2),flush=True)
        if dev['nll']<best_loss:best_loss=dev['nll'];best={k:w.copy() for k,w in p.items()}
    model.p=best
    return score(model,dx,dy)

def existing_mlp(prefix,y):
    java=(ROOT/'app/src/main/java/helium314/keyboard/latin/touch/HebrewTouchWeights.java').read_text()
    def a(name):
        raw=re.search(r'\b'+name+r'\s*=\s*\{([^}]*)\}',java,re.S).group(1)
        return np.array([float(v.strip()[:-1]) for v in raw.split(',') if v.strip()],dtype=np.float32)
    w0=a('LM_W0').reshape(112,-1);b0=a('LM_B0');w1=a('LM_W1').reshape(len(b0),27);b1=a('LM_B1')
    h=np.maximum(w0[(np.arange(4)*28)[None,:]+prefix].sum(1)+b0,0)
    return metrics(softmax(h@w1+b1),y)

def gradient_check(model):
    rng=np.random.default_rng(21)
    x=rng.integers(0,VOCAB,(4,W)); y=rng.integers(0,N,4)
    _,grad=model.gradient(x,y)
    def loss():
        p=softmax(model.forward(x)[0])
        return float(-np.log(p[np.arange(len(y)),y]).mean())
    for key,w in model.p.items():
        idx=np.unravel_index(np.argmax(np.abs(grad[key])),w.shape)
        value=w[idx].copy(); eps=.001
        w[idx]=value+eps;left=loss()
        w[idx]=value-eps;right=loss()
        w[idx]=value
        if abs(float(grad[key][idx])-(left-right)/(2*eps))>.004:
            raise AssertionError("gradient mismatch: "+key)


def export_lstm(model,path):
    code="// SPDX-License-Identifier: CC-BY-SA-4.0\n// Generated from the pinned public corpora by benchmark_neural_context.py.\npackage helium314.keyboard.latin.touch;\n\nfinal class HebrewLstmWeights {\n"
    for key in ("E","W","b","O","ob"):
        code+=java_array("LSTM_"+key.upper(),model.p[key])
    code+="    private HebrewLstmWeights() {}\n}\n"
    path.write_text(code)


def fixtures(data_dir,out):
    out.mkdir(parents=True,exist_ok=True)
    for split in ("dev","test"):
        with (out/("actual-context-"+split+".tsv")).open("w",encoding="utf-8") as f:
            for lang in ("wiki","knesset"):
                for sentence in sentence_tokens(data_dir/(lang+"-"+split)):
                    prev=[]
                    for word in sentence:
                        if not valid(word):
                            prev=[];continue
                        for i in range(2,len(word)):
                            prefix=word[:i]
                            context=("#"*12+(" ".join(prev[-3:])+" " if prev else "")+prefix)[-12:]
                            older=(prev[::-1]+["","",""])[:3]
                            f.write(prefix+"\t"+word[i]+"\t"+context+"\t"+"\t".join(older)+"\n")
                        prev.append(word)


def main():
    ap=argparse.ArgumentParser();ap.add_argument('--data',type=Path,required=True);ap.add_argument('--samples',type=int,default=120000);ap.add_argument('--epochs',type=int,default=6);ap.add_argument('--out',type=Path);ap.add_argument('--java-lstm',type=Path,
            help="Optional selected LSTM Java weights output");ap.add_argument("--fixtures-dir",type=Path);args=ap.parse_args()
    for name,h in HASHES.items():
        if hashlib.sha256((args.data/name).read_bytes()).hexdigest()!=h:raise ValueError('invalid data '+name)
    if args.fixtures_dir:fixtures(args.data,args.fixtures_dir)
    tr,_,ty,_=data([args.data/n for n in ('wiki-train','knesset-train')])
    d,dp,dy,de=data([args.data/n for n in ('wiki-dev','knesset-dev')])
    te,tp,ey,ee=data([args.data/n for n in ('wiki-test','knesset-test')])
    ids=np.random.default_rng(902).permutation(len(ty))[:args.samples];tr=tr[ids];ty=ty[ids]
    print('samples',len(ty),'dev eligible',int(de.sum()),'test eligible',int(ee.sum()),flush=True)
    report={"existing_mlp_dev":existing_mlp(dp[de],dy[de]),"existing_mlp_test":existing_mlp(tp[ee],ey[ee])}
    models=[LSTM(12),TinyAttention(12)]
    for model in models:
        gradient_check(model)
        name=type(model).__name__
        dev=train(model,tr,ty,d[de],dy[de],args.epochs,88)
        test=score(model,te[ee],ey[ee])
        # batch-one warm timing on host excludes feature construction and I/O
        for row in te[:100]:model.forward(row[None,:])
        ns=[]
        for row in te[:1000]:
            s=time.perf_counter_ns();model.forward(row[None,:]);ns.append(time.perf_counter_ns()-s)
        report[name]={"dev":dev,"test":test,"params":sum(a.size for a in model.p.values()),
                      "batch1_host_p50_us":round(float(np.median(ns))/1000,2),"batch1_host_p95_us":round(float(np.percentile(ns,95))/1000,2)}
        if args.out:np.savez(args.out.with_name(args.out.name+'-'+name+'.npz'),**model.p)
        if args.java_lstm and isinstance(model,LSTM):export_lstm(model,args.java_lstm)
    print(json.dumps(report,indent=2),flush=True)
if __name__=='__main__': main()
