import sys, numpy as np
from scipy.io import wavfile
sys.path.insert(0,'.')
from synth import master
name=sys.argv[1]; gains=eval(sys.argv[2]); calm_keys=sys.argv[3].split(',')
f=np.load(f'out/{name}_stems.npz')
st={k: f[k]*gains.get(k,1.0) for k in f.files}
n=len(next(iter(st.values()))); fade=np.ones(n); fl=int(2.5*44100); fade[-fl:]=np.linspace(1,0,fl)**2
st={k:v*fade[:,None] for k,v in st.items()}
full=master(sum(st.values()))
calm=master(sum(st[k] for k in calm_keys))
for tag,x in (('',full),('_calm',calm)):
    wavfile.write(f'out/{name}{tag}.wav',44100,(x*32767).astype(np.int16))
