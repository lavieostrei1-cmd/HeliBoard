#!/usr/bin/env python3
"""Build and evaluate a local Hebrew lexicon from pinned, licensed sources.
No user text is accepted or included. Requires msgpack for wordfreq input.
"""
import argparse
import gzip
import hashlib
import json
import math
import re
import unicodedata
from collections import Counter, defaultdict
from pathlib import Path

import msgpack

ROOT = Path(__file__).resolve().parents[2]
WORDFREQ = "b68a4d94dbda037255c3992d4c3ae7250ac6a67aedcf90246afc020681a462e5"
TRAIN = "29b143ddbbad01d119c721868de534fbad0a56da3fa0dbbc40d55eac64c71b9e"
TEST = "57af21391a7e031d1581256fa5dc3fd7b97de81356ff782e613705ae5ac52e07"
KNESSET_TRAIN = "0f79ee553b5314e4c603ebbcef08e2f8a41280ab805860a48aa56d56ceda986c"
KNESSET_TEST = "9f646c1af22f58ca404be2be92481b3395683dfcb6d8cc31dbb4a530a6d3bd55"
FINALS = frozenset("ךםןףץ")
WORD = re.compile(r"[א-ת]{1,32}\Z")
# Match Hebrew surface words; punctuation or other scripts terminate a context.
TOKENS = re.compile(r"[א-ת]+|[^\s]")

def check_hash(path, expected):
    found = hashlib.sha256(path.read_bytes()).hexdigest()
    if found != expected:
        raise ValueError(f"Unexpected source checksum for {path.name}: {found}")

def valid(word):
    return bool(WORD.fullmatch(word)) and not any(c in FINALS for c in word[:-1])

def load_seed(path):
    words, grams = {}, defaultdict(dict)
    left = None
    for line in path.read_text(encoding="utf-8").splitlines():
        line = line.strip()
        if line.startswith("word="):
            left, score = line[5:].split(",f=")
            words[left] = int(score)
        elif line.startswith("bigram="):
            right, score = line[7:].split(",f=")
            grams[left][right] = int(score)
    return words, grams

def load_frequencies(path, limit):
    data = msgpack.unpackb(gzip.open(path, "rb").read(), raw=False)
    if data[0] != {"format": "cB", "version": 1}:
        raise ValueError("Unknown wordfreq format")
    # The index is the negative centibel value. Map Zipf 3..7 to 45..225
    # on a bounded AOSP unigram scale. These are ranking heuristics, not probabilities.
    scores = {}
    for cost, bucket in enumerate(data[1:]):
        zipf = (900 - cost) / 100
        score = max(1, min(245, round(45 + (zipf - 3) * 45)))
        for word in bucket:
            if valid(word):
                scores.setdefault(word, score)
                if len(scores) >= limit:
                    return scores
    return scores

def sentence_tokens(path):
    with path.open(encoding="utf-8") as f:
        for line in f:
            if line.startswith("# text = "):
                text = unicodedata.normalize("NFD", line[9:].strip())
                text = "".join(c for c in text if not unicodedata.combining(c))
                yield TOKENS.findall(text)

def collect_pairs(path, words):
    counts = defaultdict(Counter)
    for tokens in sentence_tokens(path):
        for left, right in zip(tokens, tokens[1:]):
            if left in words and right in words:
                counts[left][right] += 1
    return counts

def build(freq_path, train_path, seed_path, limit=20000, extra_train_paths=()):
    seed_words, seed_grams = load_seed(seed_path)
    words = load_frequencies(freq_path, limit)
    for word, score in seed_words.items():
        # Keep the initial hand-written vocabulary but use corpus rank when present.
        words.setdefault(word, min(75, score))
    counts = collect_pairs(train_path, words)
    for path in extra_train_paths:
        for left, counter in collect_pairs(path, words).items():
            counts[left].update(counter)
    grams = defaultdict(dict)
    def boost(target, strength):
        # The combined-file encoder takes 0..255, then compresses the boost
        # relative to target's unigram into four bits. Passing 0..15 here
        # would clamp almost every contextual score to its unigram.
        base = words[target]
        return min(255, max(base+1, round(base + (255 - base) * strength)))

    for left, pairs in seed_grams.items():
        grams[left].update({right: boost(right, score / 15 * 0.55)
                            for right, score in pairs.items()})
    for left, counter in counts.items():
        total = sum(counter.values())
        best = sorted(counter.items(), key=lambda x: (-x[1], x[0]))
        for right, count in best:
            if len(grams[left]) >= max(8, len(seed_grams.get(left, {}))):
                break
            if count < 2 or count / total < 0.01:
                continue
            # Transfer count-based conditional strength into the representable
            # region above the target unigram. The encoder compresses this.
            score = boost(right, math.sqrt(count / total))
            grams[left].setdefault(right, score)
    return words, grams

def write_dictionary(path, words, grams):
    with path.open("w", encoding="utf-8", newline="\n") as f:
        f.write("# Derived statistical data: CC BY-SA 4.0. See assets/lavie_licenses/hebrew-data.md.\n")
        f.write("dictionary=main:he,locale=he,description=Lavie-Type Hebrew statistical preview,version=2\n")
        for word in sorted(words, key=lambda w: (-words[w], w)):
            f.write(f" word={word},f={words[word]}\n")
            for right, score in sorted(grams.get(word, {}).items(), key=lambda x: (-x[1], x[0])):
                f.write(f"  bigram={right},f={score}\n")

def encoded_score(unigram, bigram):
    # Mirror BinaryDictEncoderUtils.getBigramFrequencyDiff and v2 reconstruction.
    step = (255 - unigram) / 16.5
    if step <= 0:
        return unigram
    first = 1 + unigram + step / 2
    quantized = max(0, min(15, int((max(unigram, bigram) - first) / step)))
    return unigram + (quantized + 1) * step

def evaluate(test_path, words, grams):
    all_tokens = known = pairs = top3 = context_pairs = context_top3 = 0
    for tokens in sentence_tokens(test_path):
        for token in tokens:
            if valid(token):
                all_tokens += 1
                known += token in words
        for left, right in zip(tokens, tokens[1:]):
            if not valid(left) or not valid(right):
                continue
            pairs += 1
            candidates = sorted(grams.get(left, {}).items(),
                                key=lambda x: (-encoded_score(words[x[0]], x[1]), x[0]))[:3]
            hit = right in {word for word, _ in candidates}
            top3 += hit
            if candidates:
                context_pairs += 1
                context_top3 += hit
    return dict(vocabulary=len(words), bigrams=sum(map(len, grams.values())),
                heldout_tokens=all_tokens, known_tokens=known, heldout_pairs=pairs,
                top3_hits=top3, pairs_with_context=context_pairs, context_top3_hits=context_top3)

# Synthetic adjacent-key errors. This is a distinct offline proxy, not a native
# engine benchmark. Use the standard physical rows and same rectangular
# adjacency approximation as HebrewCorrectionPolicy. No personal text.
STANDARD_ROWS = ("'-קראטוןםפ", "שדגכעיחלךף", "זסבהנמצתץ")
POSITIONS = {c: (y, x) for y, row in enumerate(STANDARD_ROWS)
             for x, c in enumerate(row) if "א" <= c <= "ת"}
NEIGHBORS = {c: tuple(sorted(d for d, (dy, dx) in POSITIONS.items()
                            if d != c and abs(dy-y) <= 1 and abs(dx-x) <= 1))
             for c, (y, x) in POSITIONS.items()}


def adjacent_variants(word):
    return [word[:i] + d + word[i+1:] for i, c in enumerate(word)
            for d in NEIGHBORS.get(c, ())]


def evaluate_synthetic_typos(test_path, words):
    cases = target_known = known_collision = top3 = unknown_cases = unknown_top3 = 0
    for sentence in sentence_tokens(test_path):
        for word in sentence:
            if not valid(word) or len(word) < 3:
                continue
            variants = adjacent_variants(word)
            if not variants:
                continue
            # Deterministic and independent of model vocabulary/score.
            idx = int.from_bytes(hashlib.sha256(f"{cases}:{word}".encode()).digest()[:8], "big")
            typed = variants[idx % len(variants)]
            cases += 1
            target_known += word in words
            known_collision += typed in words
            candidates = sorted({v for v in adjacent_variants(typed) if v in words},
                                key=lambda v: (-words[v], v))[:3]
            hit = word in candidates
            top3 += hit
            if typed not in words:
                unknown_cases += 1
                unknown_top3 += hit
    return dict(cases=cases, target_known=target_known, known_collision=known_collision,
                frequency_only_top3=top3, unknown_cases=unknown_cases,
                unknown_top3=unknown_top3)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--wordfreq", type=Path, required=True)
    parser.add_argument("--train", type=Path, required=True)
    parser.add_argument("--test", type=Path, required=True)
    parser.add_argument("--knesset-train", type=Path, required=True)
    parser.add_argument("--knesset-test", type=Path, required=True)
    parser.add_argument("--output", type=Path, default=ROOT / "app/src/main/assets/dicts/main_he.combined")
    args = parser.parse_args()
    for path, expected in [(args.wordfreq, WORDFREQ), (args.train, TRAIN), (args.test, TEST),
                           (args.knesset_train, KNESSET_TRAIN), (args.knesset_test, KNESSET_TEST)]:
        check_hash(path, expected)
    seed = ROOT / "lavie-assets/hebrew-starter.combined"
    previous_words, previous_grams = build(args.wordfreq, args.train, seed)
    words, grams = build(args.wordfreq, args.train, seed, limit=35000,
                         extra_train_paths=(args.knesset_train,))
    write_dictionary(args.output, words, grams)
    base_words, base_grams = load_seed(seed)
    print(json.dumps({
        "wiki": {"seed": evaluate(args.test, base_words, base_grams),
                 "previous": evaluate(args.test, previous_words, previous_grams),
                 "expanded": evaluate(args.test, words, grams)},
        "spoken": {"seed": evaluate(args.knesset_test, base_words, base_grams),
                   "previous": evaluate(args.knesset_test, previous_words, previous_grams),
                   "expanded": evaluate(args.knesset_test, words, grams)},
        "wiki_synthetic_adjacent_typos": {
            "previous": evaluate_synthetic_typos(args.test, previous_words),
            "expanded": evaluate_synthetic_typos(args.test, words),
        },
        "asset_bytes": args.output.stat().st_size,
    }, ensure_ascii=False, indent=2))

if __name__ == "__main__":
    main()
