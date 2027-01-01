# %% [markdown]
# # Offline plant and mushroom ID: a starting point
#
# 6,044 finds, and for each one the vector of BioCLIP 2. We name the species, count how often a warning is missing, and try one improvement.
# Rule of the game: choose on `tune`, report `test`. No species is in both halves.
# %%
import glob, numpy as np, pandas as pd
D = (glob.glob("/kaggle/input/**/finds.csv", recursive=True) + ["finds.csv"])[0][:-len("finds.csv")]
finds = pd.read_csv(D + "finds.csv"); species = pd.read_csv(D + "species.csv")
z = np.load(D + "image_vectors.npz"); image = pd.Series(list(z["v"].astype("f4")), index=z["id"])
finds = finds[finds.id.isin(image.index)].reset_index(drop=True); X = np.stack(image[finds.id]); S = np.load(D + "species_vectors.npz")["v"].astype("f4")
print(X.shape, S.shape); finds.groupby(["group", "poisonous", "half"]).size().unstack()
# %% [markdown]
# ## Name the species
#
# A photo and a species name are close when their vectors point the same way. We begin with nothing but that.
# %%
names = species.species.to_numpy(); severity = species.severity.to_numpy(); prior = species.prior.to_numpy("f4"); tune = (finds.half == "tune").to_numpy()
def identify(scale=100.0, weight=0.5, k=20, part=None):
    "the k most likely species of each find, and their probabilities"
    rows = np.arange(len(X)) if part is None else np.flatnonzero(part); top, prob = [], []
    for i in range(0, len(rows), 256):
        l = scale * X[rows[i:i + 256]] @ S.T + weight * prior; l -= l.max(1, keepdims=True); p = np.exp(l); p /= p.sum(1, keepdims=True)
        t = np.argpartition(-p, k, axis=1)[:, :k]; q = np.take_along_axis(p, t, 1); o = np.argsort(-q, axis=1); top.append(np.take_along_axis(t, o, 1)); prob.append(np.take_along_axis(q, o, 1))
    return np.concatenate(top), np.concatenate(prob)
top, prob = identify(weight=0)
# %% [markdown]
# ## Count what matters
#
# Accuracy is half of the story. The app shows a danger card when the first guess is poisonous, or when a poisonous species is among the 20 most likely ones with at least 1% (deadly: 0.2%).
# %%
def score(top, prob, part):
    f = finds[part]; right = names[top[:, 0]] == f.species.to_numpy(); s = severity[top]
    card = ((s > 0) & ((prob >= np.where(s == 2, .002, .01)) | (np.arange(top.shape[1]) == 0))).any(1); bad = f.poisonous.to_numpy() == 1; sure = prob[:, 0] >= .95
    return pd.Series({"species right": right.mean(), "right when 95% sure": right[sure].mean(), "says 95% sure": sure.mean(), "warning missing": (~card[bad]).mean(), "needless warning": card[~bad].mean()})
pd.DataFrame({"first try": score(top[~tune], prob[~tune], ~tune)}).style.format("{:.1%}")
# %% [markdown]
# ## One improvement
#
# Common species could get a small head start. How much, and how sharp should the probabilities be? We pick both on `tune` by log loss.
# %%
index = {n: i for i, n in enumerate(names)}; y = finds.species.map(index).fillna(-1).astype(int).to_numpy()
def loss(scale, weight):
    t, p = identify(scale, weight, 200, tune); hit = (t == y[tune][:, None]); return -np.log(np.maximum((p * hit).sum(1), 1e-4))[y[tune] >= 0].mean()
grid = {(s, w): loss(s, w) for s in (70, 85, 100) for w in (0, .25, .5, .75)}; best = min(grid, key=grid.get); print(best, grid[best])
t2, p2 = identify(*best); pd.DataFrame({"first try": score(top[~tune], prob[~tune], ~tune), "tuned": score(t2[~tune], p2[~tune], ~tune)}).style.format("{:.1%}")
# %% [markdown]
# ## The app
#
# Rucksage 0.3.0 also knows which species grow in the country of the photo. Can you beat it?
# %%
app = pd.read_csv(D + "rucksage_0.3.0_results.csv"); a = app[app.half == "test"]; bad = a.poisonous == 1; sure = a.probability >= .95
print(f"species right {(a['first'] == a.species).mean():.1%} | right when sure {(a['first'] == a.species)[sure].mean():.1%} | warning missing {(a.warning[bad] == 0).mean():.1%} | needless {(a.warning[~bad] > 0).mean():.1%}")
# %% [markdown]
# ## Ideas
#
# - Use `lat`, `lon` and `month`: what grows there, and when?
# - Learn a small correction of the vectors on `tune`. Remember that the test species are new.
# - Which warnings are still missing, and why?
# - Try another model. The photo links are in `finds.csv`; please download slowly and keep the attribution.
