"""Sert yuzey (hard-surface) duzeltmesi: voksel/marching-cubes agini duz paneller + keskin kenarlara oturtur.

Yontem (Sun ve ark. 2007, "Fast and effective feature-preserving mesh denoising" yaklasimi):
  1. Yuz normalleri iki tarafli (bilateral) filtrelenir: komsu yuzlerin normalleri, birbirine yakinsa
     ortalanir, uzaksa (kenar/kose) karistirilmaz. Boylece duz yuzeylerdeki basamak/dalga gider,
     keskin kenarlar korunur.
  2. Koseler, filtrelenmis normallere uyacak sekilde tasinir -> yuzeyler gercekten duzlesir.
Ayrica renkler silah basina birkac duz renge indirilir (k-means) ve tek tuk lekeler komsu cogunluguyla
temizlenir: CS2'deki gibi temiz, lekesiz paneller.
"""
import numpy as np
from scipy import sparse


def face_data(V, F):
    a, b, c = V[F[:, 0]], V[F[:, 1]], V[F[:, 2]]
    n = np.cross(b - a, c - a)
    ar = np.linalg.norm(n, axis=1)
    n = n / np.maximum(ar, 1e-12)[:, None]
    return n, (a + b + c) / 3.0, ar * 0.5


def face_neighbors(F, nv):
    """Ortak kosesi olan yuzler (seyrek, simetrik), kendisi haric."""
    nf = len(F)
    rows = np.repeat(np.arange(nf), 3)
    M = sparse.csr_matrix((np.ones(nf * 3, np.float32), (rows, F.ravel())), shape=(nf, nv))
    A = (M @ M.T).tocoo()
    keep = A.row != A.col
    return A.row[keep], A.col[keep]


def denoise(V, F, normal_iters=20, vertex_iters=20, sigma_r=0.30):
    V = V.astype(np.float64).copy()
    nv = len(V)
    ri, ci = face_neighbors(F, nv)
    n, cen, ar = face_data(V, F)
    el = np.mean(np.linalg.norm(V[F[:, 0]] - V[F[:, 1]], axis=1))
    sigma_s = 2.0 * el
    nf = len(F)
    for _ in range(normal_iters):
        ws = np.exp(-np.sum((cen[ri] - cen[ci]) ** 2, axis=1) / (2 * sigma_s ** 2))
        wr = np.exp(-np.sum((n[ri] - n[ci]) ** 2, axis=1) / (2 * sigma_r ** 2))
        w = ar[ci] * ws * wr
        acc = np.zeros((nf, 3))
        for k in range(3):
            acc[:, k] = np.bincount(ri, weights=w * n[ci, k], minlength=nf)
        acc += n * ar[:, None]          # kendisi
        n = acc / np.maximum(np.linalg.norm(acc, axis=1), 1e-12)[:, None]
    # koseleri filtrelenmis normallere oturt
    vf_v = F.ravel(); vf_f = np.repeat(np.arange(nf), 3)
    cnt = np.bincount(vf_v, minlength=nv).astype(np.float64)
    for _ in range(vertex_iters):
        _, cen, _ = face_data(V, F)
        d = np.einsum("ij,ij->i", n[vf_f], cen[vf_f] - V[vf_v])     # her (kose,yuz) icin duzleme uzaklik
        mv = n[vf_f] * d[:, None]
        delta = np.zeros((nv, 3))
        for k in range(3):
            delta[:, k] = np.bincount(vf_v, weights=mv[:, k], minlength=nv)
        V += delta / np.maximum(cnt, 1)[:, None]
    return V


def kmeans_palette(cols, weights, k=8, iters=25, seed=3):
    rng = np.random.default_rng(seed)
    X = cols.astype(np.float64)
    k = min(k, len(np.unique(np.round(X), axis=0)))
    C = X[rng.choice(len(X), k, replace=False, p=weights / weights.sum())]
    for _ in range(iters):
        lab = np.argmin(((X[:, None, :] - C[None]) ** 2).sum(-1), axis=1)
        for j in range(k):
            m = lab == j
            if m.any():
                C[j] = np.average(X[m], axis=0, weights=weights[m])
    lab = np.argmin(((X[:, None, :] - C[None]) ** 2).sum(-1), axis=1)
    return C, lab


def clean_labels(F, nv, lab, iters=3):
    """Tek tuk farkli renkli yuzleri komsularin cogunluk rengine cevir (leke temizligi)."""
    ri, ci = face_neighbors(F, nv)
    k = lab.max() + 1
    for _ in range(iters):
        votes = np.zeros((len(F), k))
        np.add.at(votes, (ri, lab[ci]), 1.0)
        votes[np.arange(len(F)), lab] += 1.5
        lab = votes.argmax(axis=1)
    return lab
