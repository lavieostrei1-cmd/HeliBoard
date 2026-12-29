# Adaptive Hebrew touch decoder — experiment 1 (draft)

## Architecture and scope

HeliBoard's KeyDetector selects a key from physical hitboxes; PointerTracker forwards
coordinates through Event and WordComposer. The native dictionary/proximity decoder
already analyzes coordinates and word/previous-word context. Do not replace it.
This PR adds a distinct physical-tap callback between PointerTracker and the
existing listener, **before** WordComposer sees the codepoint. Press/haptics, UI,
popups, swipes, repeat and hardware paths are unchanged. Actual key geometry,
including gaps, is taken from the current keyboard; no fixed OnePlus pixel sizes.

The new local decoder combines:
- adaptive Gaussian likelihood using normalized distance to each candidate center;
- 32-unit ReLU character MLP (last four prefix characters, 27 Hebrew outputs)
  trained from pinned licensed Wiki and Knesset training text; local Java inference;
- previous-word/context information from matching, fresh native suggestions,
  including native personal history; no synchronous dictionary lookup;
- bounded center offsets learned only from explicit same-length manual picks,
  never from passwords or unconfirmed guesses, with shrinkage toward zero and
  shared posture/location bias. Speed changes spatial variance. Geometry change,
  field start/end or incognito transition clears the in-memory model. This first
  version does not persist learned offsets across fields or classify hands.

The default is **Gaussian spatial + neural language** because the measured
candidate with fully neural spatial scoring produced more erroneous switches.
An 8-unit neural spatial MLP trained on synthetic taps remains available for
controlled tests. The models are not downloaded at runtime. The 4-character
neural prior is deliberately capped. Do not rewrite deliberate center taps,
first two letters, non-Hebrew, mixed input, secure/locked/no-learning fields,
URL/email fields, gesture/hardware/popup/repeat events, selections or resumed
compositions; autocorrection/suggestions off disables this feature. Actual
raw coordinates still flow to HeliBoard's existing proximity/word decoder.
The N-best hypotheses for the current ambiguous tap can be inspected in the
decoder; this is not yet a separate neural beam across the whole sentence.

Research: Gary Sivek & Michael D. Riley, [Spatial model personalization in Gboard](https://research.google/pubs/spatial-model-personalization-in-gboard/);
Zhang et al., [Neural Search Space in Gboard Decoder](https://arxiv.org/abs/2410.15575);
[Effects of Language Modeling and its Personalization on Touchscreen Typing Performance](https://research.google/pubs/effects-of-language-modeling-and-its-personalization-on-touchscreen-typing-performance/).
Independent implementation, no proprietary code/weights. See bundled data notice.
LiteRT is a deployment option ([Android documentation](https://ai.google.dev/edge/litert/android),
[benchmark procedure](https://ai.google.dev/edge/litert/models/measurement)); with
4,507 language parameters and this host latency, a dependency would add complexity
without evidence of improvement. LSTM/Tiny Transformer/LiteRT not yet benchmarked
on device. The character backoff model is still stronger on character prediction
alone, so the neural network is an experimental spatial fusion prior, not a
replacement for existing language decoding.

## Measured host comparison

Train: 486,990 labeled characters from two training splits. Selection of hidden
width on separate dev splits: 16 hidden top3 .47378 / NLL 2.5512; 32 hidden
top3 .49675 / NLL 2.47786. Held-out text 47,951 characters: MLP top3 .50007,
NLL 2.47166 vs count backoff top3 .58649, NLL 2.16205. Neural spatial binary
synthetic classification accuracy 96.75%; this is not tap or word accuracy.

The actual Java decoder was run on 26,812 public text prefixes per simulated
posture, seed 290127, test text plus synthetic independent Gaussian noise
(slow sigma .19 key widths, fast .29; separate 500 labeled calibration touches).
Three profiles: no horizontal shift, left/right shift .18 key widths.
The hitbox proxy uses a nearest-center grid of the standard Hebrew layout,
not Android's real KeyDetector or an end-to-end comparison. No real user data.
Model-selection comparison on these three profiles, not an independent final
test of the selected architecture; no device claim.

| Algorithm | Centered | Left shift | Right shift |
| --- | ---: | ---: | ---: |
| Literal hitbox proxy | 92.906% | 88.278% | 88.080% |
| Adaptive Gaussian spatial only | 92.850% | 91.329% | 91.478% |
| Adaptive neural spatial only | 92.623% | 91.653% | 91.821% |
| Neural spatial+LM unadapted | 93.357% | 88.852% | 88.774% |
| Adaptive neural spatial+LM | 93.369% | 93.171% | 93.216% |
| **Adaptive Gaussian+neural LM (selected)** | **93.454%** | **93.298%** | **93.462%** |

Selected model wrong-letter rescues 152/1392/1482; wrong overrides of correct
literal taps 5/46/39 (90/72,195 correct literal taps = 0.125%). Some switches
convert one wrong letter to another; net gain is 2936/80,436 simulated taps.
Selected model host CPU p95 4.78/0.68/0.70 microseconds, warmed JVM, model-only.
This is not OnePlus end-to-end latency, real-world error rate, battery testing,
or evidence of commercial performance. Full Android compile and touch-path
integration tests are pending; no production merge. The native context prior
was disabled in this simulation; test it with the native engine separately.

## Reproduction

Use the pinned Wiki and Knesset files from HEBREW_BENCHMARK.md. In a temporary
data directory name each file wiki-train, wiki-dev, wiki-test, knesset-train,
knesset-dev, knesset-test. Dev URLs have -ud-dev.conllu in place of -ud-test.conllu.
The training script verifies all six hashes. This experiment used numpy 2.3.5
and scikit-learn 1.8.0, one CPU BLAS thread; optimization stopped at its specified
iteration budget. The corpus text, test prefixes and raw synthetic taps are not
packaged in the APK or committed.

```sh
OPENBLAS_NUM_THREADS=1 OMP_NUM_THREADS=1 python tools/lavie-type/train_touch_models.py --data /tmp/touch-data --prefixes /tmp/touch-prefixes.tsv
mkdir -p /tmp/touch-test
javac -encoding UTF-8 -d /tmp/touch-test app/src/main/java/helium314/keyboard/latin/touch/HebrewTouchWeights.java app/src/main/java/helium314/keyboard/latin/touch/HebrewTouchDecoder.java tools/lavie-type/test/HebrewTouchDecoderTest.java
java -cp /tmp/touch-test HebrewTouchDecoderTest /tmp/touch-prefixes.tsv
```

Next gates: successful Android build + focused JVM JUnit test, native decoder
A/B with real layout and Hebrew test prompts, secure-field/undo/name/intentional
near-edge tests, actual user-calibrated shifts with opt-in reset, measured
end-to-end p50/p95 under 10 ms, long-context LSTM/Tiny Transformer vs direct MLP
and native language baseline. Persist bounded aggregate offsets only with clear
reset/retention options; keep personal raw touch and text ephemeral.
