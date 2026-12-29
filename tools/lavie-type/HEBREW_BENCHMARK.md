# Hebrew statistical preview — reproducible evaluation

Data provenance and full attribution: [bundled notice](../../app/src/main/assets/lavie_licenses/hebrew-data.md).
The wordfreq snapshot is a frequency lexicon (not a morphologically validated spelling dictionary).
Training uses only the published IAHLTWiki and IAHLTknesset training splits.
Evaluation uses the distinct published test splits, not private text.

| Measure | Initial seed | Wiki-only model | Wiki + spoken model |
| --- | ---: | ---: | ---: |
| Distinct word forms | 324 | 20,004 | 35,001 |
| Adjacent-word pairs | 71 | 2,986 | 4,770 |
| Wikipedia held-out exact token coverage | 854/6656 (12.8%) | 5188/6656 (77.9%) | 5604/6656 (84.2%) |
| Wikipedia top-3 next-word context proxy | 0/5296 | 335/5296 (6.3%) | 350/5296 (6.6%) |
| Spoken held-out exact token coverage | 1134/4044 (28.0%) | 3530/4044 (87.3%) | 3682/4044 (91.0%) |
| Spoken top-3 next-word context proxy | 22/3290 (0.7%) | 139/3290 (4.2%) | 285/3290 (8.7%) |
| Spoken top-3 conditional on context available | 22/293 (7.5%) | 139/1509 (9.2%) | 285/1990 (14.3%) |

35k vocabulary and eight context candidates were chosen using separate development splits
(comparing 20k, 35k and 50k and caps 8, 12 and 16), not the Knesset test split.
35k balances coverage and dictionary size; larger dictionaries also recognize more
synthetic misspellings as existing words, which the conservative policy deliberately
protects. The new combined asset is 911,065 bytes (previously 521,939 bytes).
No new runtime dependency, storage of user text, or remote inference is introduced.

These are **offline lexical/context proxies**, not measured accuracy or latency of the Android
keyboard. Candidate ranking approximates the v2 encoder's relative bigram quantization.
Parliamentary speech is more conversational than encyclopedia prose but is still not chat.
Neither held-out corpus is a real typing-typo benchmark or evidence of commercial quality.

### Synthetic typo proxy
The generator additionally samples one deterministic adjacent-key substitution per
eligible Wikipedia test token (5,676 cases). Inverse adjacent candidates are ranked
by dictionary frequency only, not by native keyboard confidence or context.

| Measure | 20k | 35k |
| --- | ---: | ---: |
| Intended word known | 4211/5676 | 4626/5676 |
| Intended word in frequency-only top 3 | 4158/5676 (73.3%) | 4563/5676 (80.4%) |
| Mistyped token also in lexicon | 385/5676 (6.8%) | 498/5676 (8.8%) |
| Top 3 for unknown mistyped tokens | 3824/5291 (72.3%) | 4122/5178 (79.6%) |

The increased collision rate is an explicit tradeoff: a known mistyped token may
remain uncorrected under the valid-word protection. It is not automatically rewritten.
Neither the synthetic retrieval score nor the collision rate measures actual device accuracy.

The native engine computes physical-key proximity and local learned history.
The conservative Hebrew gate protects dictionary-valid words and requires a plausible
single edit. More distant corrections remain selectable suggestions.
17 standalone Java cases and the prior 20k dictionary's Android encoder test passed
in CI run 52499861194. The expanded 35k dictionary still needs the Android encoder/load
and device checks; no native performance claim. Full test run 52507654932 assembled
the APK but timed out after unrelated CharacterIteratorTest failures; not a green suite.

## Reproduction
The generator verifies source hashes. Download the pinned files below and pass explicit
paths (Python and msgpack). Never use private chat text in benchmark data.
- Wordfreq: https://raw.githubusercontent.com/rspeer/wordfreq/05bb72ed0b15bd76017456218eeac9fa845e4283/wordfreq/data/small_he.msgpack.gz
- Wiki train: https://raw.githubusercontent.com/UniversalDependencies/UD_Hebrew-IAHLTwiki/0ee303409ce24e833fb2656d905b3d73b38e5a22/he_iahltwiki-ud-train.conllu
- Wiki test: https://raw.githubusercontent.com/UniversalDependencies/UD_Hebrew-IAHLTwiki/0ee303409ce24e833fb2656d905b3d73b38e5a22/he_iahltwiki-ud-test.conllu
- Knesset train: https://raw.githubusercontent.com/UniversalDependencies/UD_Hebrew-IAHLTknesset/e6d6866bd3697560fcda095e63bac42e35e41731/he_iahltknesset-ud-train.conllu
- Knesset test: https://raw.githubusercontent.com/UniversalDependencies/UD_Hebrew-IAHLTknesset/e6d6866bd3697560fcda095e63bac42e35e41731/he_iahltknesset-ud-test.conllu

```sh
python tools/lavie-type/build_hebrew_lexicon.py --wordfreq small_he.msgpack.gz --train he_iahltwiki-ud-train.conllu --test he_iahltwiki-ud-test.conllu --knesset-train he_iahltknesset-ud-train.conllu --knesset-test he_iahltknesset-ud-test.conllu
python tools/lavie-type/check_preview.py
javac -encoding UTF-8 -d /tmp/lavie-policy app/src/main/java/helium314/keyboard/latin/suggestions/HebrewCorrectionPolicy.java tools/lavie-type/test/HebrewCorrectionPolicyTest.java
java -cp /tmp/lavie-policy HebrewCorrectionPolicyTest
```
Expected dictionary SHA-256: ec2b7249cd62b2557337451bd79631e2e80c62d5bb71ff4d61ca7c05e90bf403.
