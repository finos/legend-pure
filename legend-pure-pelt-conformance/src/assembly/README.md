# PELT conformance corpus ${project.version}

Pure modules, the PELT files that legend-pure ${project.version} compiles them to, and the content of those files as
text. An implementation of the PELT format, in any language, can be tested against it. `pelt-format.md` specifies the
format.

- **`synthetic`** has small cases, each made to cover a part of the format. `synthetic/README.md` lists them, and says
  what they leave out.
- **`modules`** has legend-pure's own modules, a case for each. `platform` is the largest, and has the Pure language's
  own metamodel and functions.

## Files of a case

Every case, of either kind, is a directory with the files that `synthetic/README.md` describes: `sources`,
`files-element<E>-metadata<M>.zip`, `text.json`, and `content-digests.txt`. For the cases in `modules`:

- A module can depend on others. Its definition, `sources/<module>.definition.json`, names them, and each of them is a
  case here too.
- There are files only for the element version and metadata version that legend-pure writes by default. They are the
  same files that are in the module's jar.
- `text.json` can be large. That of `platform` is almost 200 MB, so a parser that reads one form at a time is best.

## Tests for an implementation

| Test | What it checks |
|---|---|
| Decoding each file gives its form in `text.json` | The reader |
| The content digest of each element's form is the one in `content-digests.txt` | The digest encoding |
| Encoding each form with the versions of a zip file gives the file in it | The writer, compression included |
| Compiling `sources` gives the files with the default versions | The compiler |

For the last test, compile the case's module with the modules it depends on. Each release has a corpus of its own, since
another release may compile the same sources to other content.

## License

The corpus is licensed under the Apache License, Version 2.0. See `LICENSE` and `NOTICE`.
