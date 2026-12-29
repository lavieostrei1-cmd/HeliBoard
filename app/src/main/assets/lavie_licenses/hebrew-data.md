# Lavie-Type Hebrew statistical dictionary
The generated `dicts/main_he.combined` is an adaptation of the datasets below,
distributed under CC BY-SA 4.0 International:
https://creativecommons.org/licenses/by-sa/4.0/legalcode

- wordfreq, Copyright 2022 Robyn Speer. Word frequency data, including the Hebrew
  small cBpack list, is CC BY-SA 4.0. Upstream source:
  https://github.com/rspeer/wordfreq/tree/05bb72ed0b15bd76017456218eeac9fa845e4283
  See the bundled wordfreq-NOTICE.md and wordfreq-LICENSE.txt for full
  attribution and upstream data-source terms. Google Books Ngram Viewer:
  https://books.google.com/ngrams; OpenSubtitles: https://www.opensubtitles.org/.
  SUBTLEX is freely available data by Marc Brysbaert and collaborators.
- UD Hebrew-IAHLTWiki, Israeli Association of Human Language Technologies
  (IAHLT) and Universal Dependencies contributors Amir Zeldes, Avner Algom,
  Noam Ordan, Yifat Ben Moshe, Shira Wigderson. Current data derived from Hebrew
  Wikipedia. Source: https://github.com/UniversalDependencies/UD_Hebrew-IAHLTwiki/tree/0ee303409ce24e833fb2656d905b3d73b38e5a22
  License CC BY-SA 4.0 (see IAHLTWiki-LICENSE.txt).
  Citation: Amir Zeldes, Nick Howell, Noam Ordan, Yifat Ben Moshe (2022),
  A Second Wave of UD Hebrew Treebanking and Cross-Domain Parsing,
  EMNLP, pp. 4331–4344. https://aclanthology.org/2022.emnlp-main.292/

- UD Hebrew-IAHLTknesset, Israeli Association of Human Language Technologies
  and Universal Dependencies contributors: Amir Zeldes, Avner Algom, Noam
  Ordan, Yifat Ben Moshe, Nick Howell, Shira Wigderson, Omer Strass, Israel
  Landau, Netanel Dahan, Yael Minerbi, Hilla Merhav, Emmanuelle Kowner,
  Shuly Wintner, Gili Goldin, Ella Rabinovich, Vladimir Gurevich.
  Source: https://github.com/UniversalDependencies/UD_Hebrew-IAHLTknesset/tree/e6d6866bd3697560fcda095e63bac42e35e41731
  License CC BY-SA 4.0 (see IAHLTknesset-LICENSE.txt). Underlying corpus:
  Gili Goldin, Nick Howell, Noam Ordan, Ella Rabinovich and Shuly Wintner
  (2024), The Knesset Corpus: An Annotated Corpus of Hebrew Parliamentary
  Proceedings. https://arxiv.org/abs/2405.18115
  Treebank citation: Zeldes et al. (2022), as above.

Modifications: filtered surface words, bounded frequency quantization, counted
adjacent surface-word pairs from the two training splits only, quantized and capped
next-word candidates per context, and retained the project's initial seed pairs.
The source corpora are not bundled or transmitted from the app. The held-out
test splits are for evaluation only. See tools/lavie-type/build_hebrew_lexicon.py.

App code remains under its existing GPL-3.0 and other applicable notices.

The generated HebrewTouchWeights.java and HebrewLstmWeights.java numeric model weights are also distributed
under CC BY-SA 4.0, trained on the same two pinned public training corpora plus
synthetic touch points. See tools/lavie-type/TOUCH_DECODER.md and
tools/lavie-type/train_touch_models.py and benchmark_neural_context.py for training and evaluation.
