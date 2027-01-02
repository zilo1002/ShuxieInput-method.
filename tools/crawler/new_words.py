"""Word extraction: jieba segmentation plus statistical new-word discovery."""
from __future__ import annotations

import math
import re
from collections import Counter, defaultdict

try:
    import jieba
except ImportError:  # pragma: no cover
    jieba = None

RUN_RE = re.compile(r"[\u3400-\u9fff\U00020000-\U000323af]+")
# Function characters that rarely start or end a real word
EDGE_CHARS = set("的了是在和就也都而着与及或把被这那个吗呢吧啊")


def _entropy(neighbors: Counter) -> float:
    total = sum(neighbors.values())
    return -sum(c / total * math.log(c / total) for c in neighbors.values())


def discover(texts, min_count=5, max_len=4, min_pmi=3.0, min_entropy=1.0) -> dict[str, int]:
    """Find strings that stick together (PMI) and appear in varied contexts (entropy)."""
    runs = [r for t in texts for r in RUN_RE.findall(t)]
    freq = Counter()
    left, right = defaultdict(Counter), defaultdict(Counter)
    for i, run in enumerate(runs):
        for n in range(1, max_len + 1):
            for s in range(len(run) - n + 1):
                gram = run[s:s + n]
                freq[gram] += 1
                if n > 1:
                    # each sentence edge counts as its own context
                    left[gram][run[s - 1] if s else f"^{i}"] += 1
                    right[gram][run[s + n] if s + n < len(run) else f"${i}"] += 1

    total = sum(len(r) for r in runs)
    found = {}
    for gram, count in freq.items():
        if len(gram) < 2 or count < min_count:
            continue
        if gram[0] in EDGE_CHARS or gram[-1] in EDGE_CHARS:
            continue
        pmi = min(math.log(count * total / (freq[gram[:k]] * freq[gram[k:]]))
                  for k in range(1, len(gram)))
        if pmi >= min_pmi and min(_entropy(left[gram]), _entropy(right[gram])) >= min_entropy:
            found[gram] = count
    return found


def extract_words(texts, lex_filter, known=frozenset(), **options) -> dict[str, int]:
    """Segmented words plus discovered words, minus the ones you already have."""
    counts = Counter()
    if jieba is not None:
        for text in texts:
            for run in RUN_RE.findall(text):
                counts.update(jieba.cut(run, HMM=False))
    else:
        print("[warn] jieba not installed: using new-word discovery only")
    for word, count in discover(texts, **options).items():
        counts[word] = max(counts[word], count)
    return {w: c for w, c in counts.items()
            if w not in known and lex_filter.is_valid_term(w)}
