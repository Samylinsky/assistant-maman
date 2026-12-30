import OpenEXR, numpy as np
def lire(p):
    with OpenEXR.File(p) as f:
        c = f.channels()
        if 'RGBA' in c: return np.asarray(c['RGBA'].pixels, np.float32)
        if 'RGB' in c: return np.asarray(c['RGB'].pixels, np.float32)
        return np.dstack([np.asarray(c[k].pixels, np.float32) for k in ('R', 'G', 'B', 'A') if k in c])
