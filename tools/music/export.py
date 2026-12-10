import sys, numpy as np
from scipy.io import wavfile
name = sys.argv[1]
x = np.load(f'out/{name}.npy')
wavfile.write(f'out/{name}.wav', 44100, (x * 32767).astype(np.int16))
