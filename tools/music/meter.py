import sys, numpy as np
SR=44100
f=np.load(sys.argv[1]); bpm=float(sys.argv[2]); sections=eval(sys.argv[3])
bar=4*60/bpm
def db(x): return 20*np.log10(np.sqrt(np.mean(x**2))+1e-12)
print('stem    '+' '.join(f'{n:>7s}' for n,_,_ in sections))
for k in f.files:
    v=f[k]; print(f'{k:7s} '+' '.join(f'{db(v[int(a*bar*SR):int(b*bar*SR)]):7.1f}' for _,a,b in sections))
