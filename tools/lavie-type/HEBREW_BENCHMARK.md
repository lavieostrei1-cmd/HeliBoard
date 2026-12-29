# Hebrew statistical preview — reproducible evaluation

Data provenance and full attribution: [bundled notice](../../app/src/main/assets/lavie_licenses/hebrew-data.md).
The wordfreq snapshot is a frequency lexicon (not a morphologically validated spelling dictionary).
Training uses only the IAHLTWiki training split. Test uses the distinct published test split,
393 original sentences, no user text, no text stored in results.

| Measure | Initial seed | Expanded preview |
| --- | ---: | ---: |
| Distinct word forms | 324 | 20,004 |
| Adjacent-word pairs | 71 | 2,986 |
| Exact Hebrew token coverage on held-out test | 854 / 6,656 (12.8%) | 5,188 / 6,656 (77.9%) |
| Next word in top 3 known context candidates, all held-out pairs | 0 / 5,296 | 335 / 5,296 (6.3%) |
| Next word top 3 when at least one context candidate exists | 0 / 64 | 335 / 2,203 (15.2%) |

These are **offline lexical/context proxies**, not measured accuracy or latency of the Android
keyboard. Candidate ranking approximates the v2 encoder's relative bigram quantization.
The wiki test distribution is unlike conversational messages. The held-out corpus is not a
typing-typo benchmark and the numbers do not establish a commercial level of quality.

The native engine still computes physical-key proximity and local learned history. A new
conservative gate on its Hebrew auto-correction protects dictionary-valid words and limits
forced corrections to a plausible single edit (adjacent substitution, final-letter variant,
insertion/deletion or adjacent transposition). More distant corrections remain selectable
suggestions. The helper is tested with 17 synthetic cases, standalone Java; Android integration,
native dictionary binary generation and latency remain to be tested on-device.

## Reproduction
The generator verifies source hashes. Download the pinned files listed below and pass explicit
paths (build requires Python and msgpack). Never use private chat text in benchmark data.
- Wordfreq: https://raw.githubusercontent.com/rspeer/wordfreq/05bb72ed0b15bd76017456218eeac9fa845e4283/wordfreq/data/small_he.msgpack.gz
- Train: https://raw.githubusercontent.com/UniversalDependencies/UD_Hebrew-IAHLTwiki/0ee303409ce24e833fb2656d905b3d73b38e5a22/he_iahltwiki-ud-train.conllu
- Test: https://raw.githubusercontent.com/UniversalDependencies/UD_Hebrew-IAHLTwiki/0ee303409ce24e833fb2656d905b3d73b38e5a22/he_iahltwiki-ud-test.conllu

```sh
python tools/lavie-type/build_hebrew_lexicon.py --wordfreq small_he.msgpack.gz --train he_iahltwiki-ud-train.conllu --test he_iahltwiki-ud-test.conllu
python tools/lavie-type/check_preview.py
javac -encoding UTF-8 -d /tmp/lavie-policy app/src/main/java/helium314/keyboard/latin/suggestions/HebrewCorrectionPolicy.java tools/lavie-type/test/HebrewCorrectionPolicyTest.java
java -cp /tmp/lavie-policy HebrewCorrectionPolicyTest
```

CI coordination: integration run 52493777672 successfully assembled and uploaded its APK,
but failed at the absent Gradle task `testRunTestsUnitTest`. The integration developer should
resolve the test task (inspect `./gradlew tasks --all`) before declaring a fully verified APK.
No workflow changes are made in this Hebrew PR.
