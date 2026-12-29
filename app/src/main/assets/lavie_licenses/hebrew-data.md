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

Modifications: filtered surface words, bounded frequency quantization, counted
adjacent surface-word pairs from the training split only, quantized and capped
next-word candidates per context, and retained the project's initial seed pairs.
The source corpora are not bundled or transmitted from the app. The held-out
test split is for evaluation only. See tools/lavie-type/build_hebrew_lexicon.py.

App code remains under its existing GPL-3.0 and other applicable notices.
