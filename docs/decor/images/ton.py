import numpy as np
def ton(x, expo=1., sat=1.05):
    """Courbe de film douce, qui garde la couleur de l'or."""
    x = np.maximum(x * expo, 0)
    L = (x * [.25, .6, .15]).sum(-1, keepdims=True)
    f = lambda v: (v * (2.51 * v + .03)) / (v * (2.43 * v + .59) + .14)      # ACES simple
    a = f(x * .75); b = x * (f(L * .75) / np.maximum(L, 1e-5))
    y = np.clip(.62 * a + .38 * np.clip(b, 0, 1.4), 0, 1)
    g = (y * [.3, .59, .11]).sum(-1, keepdims=True); y = np.clip(g + (y - g) * sat, 0, 1)
    return np.where(y <= .0031308, y * 12.92, 1.055 * y ** (1 / 2.4) - .055)
