# PELT corpus

Small Pure modules, the PELT files they compile to, and the content of those files as text. An implementation of the
[PELT format](https://github.com/finos/legend-pure/blob/master/docs/reference/pelt-format.md), in any language, can be
tested against it. `TestPeltCorpus` tests legend-pure's.

Each release of legend-pure publishes these cases, with cases for its own modules and the version of the format's
specification that they follow, in the zip file `legend-pure-pelt-conformance`.

## Cases

Each directory is a case:

| Case | What it covers |
|---|---|
| `collections` | Empty and large collections; an enumeration with more instances than one byte can count, and more strings than one byte can hold the IDs of; multiplicities |
| `dates` | Every precision of a date and a time, time zones, years, `%latest`, and milestoning |
| `elements` | Classes, associations, enumerations, profiles, measures, primitive types, functions, and native functions, with their annotations, constraints, and parameters; class projections; many kinds of expressions; and a source with no elements |
| `forms` | What no source compiles to, or none in the other cases does: Byte values, the root package and the root module, every compile state, extreme positions, and every kind of back reference. It has no sources |
| `line_endings` | The same source with LF and with CRLF |
| `modules` | A module that depends on another, back references from one to the other, a package in both, and a module with nothing in it |
| `names` | Names that are cut and hashed in file names, and names on either side of the limits |
| `numbers` | Integers of every width, Floats, Decimals and their scales, and negative numbers |
| `strings` | Escapes, characters outside ASCII, the order and the parts of strings in the string index, and lengths on either side of the limits |

## Files of a case

- **`sources`** has the modules of the case, if it has sources: for each, its definition, `<module>.definition.json`,
  and a directory of its sources, unless it has none. A module depends on nothing outside its case but legend-pure's
  `platform` module.
- **`files-element<E>-metadata<M>.zip`** has the PELT files of the case, at the paths that the format gives them, written
  with element version `E` and metadata version `M`. There is one for the versions that legend-pure writes by default.
  Some cases have others, which hold the same forms.
- **`text.json`** has the serializable form of each file: a JSON object with the paths of the files, in order, as its
  keys, and the text encoding of each form (the format's section 11) as its value. Each form is laid out as if it were
  alone.
- **`content-digests.txt`** has a line for each element file: the content digest of the element (the format's section
  10.2) in hexadecimal, two spaces, and the path of the file.

The files are in zip files because some of their paths are too long for a checkout on Windows.

## Tests for an implementation

| Test | What it checks |
|---|---|
| Decoding each file gives its form in `text.json` | The reader |
| The content digest of each element's form is the one in `content-digests.txt` | The digest encoding |
| Encoding each form with the versions of a zip file gives the file in it | The writer, compression included |
| Compiling `sources` gives the files with the default versions | The compiler |

The cases can be compiled together or one at a time. The files say what legend-pure's compiler does now. Another release
may compile the same sources to other content, and then the corpus changes with it. The forms that an existing file holds
never change, and neither do the bytes that a version gives a form.

## What it leaves out

- **String IDs of three and four bytes, and internal IDs of four.** They need an element with more than 65,448 strings or
  32,767 instances. The format's section 13 has test vectors for the string IDs.
- **Sources with characters outside the Basic Multilingual Plane that are not escaped, with a byte order mark, or with
  lines that end in CR alone.** How positions in them are counted may change.

## Changing it

Add or change sources, or the text of a case without sources, and then write the expected files again. From the root of
the repository, with legend-pure built (the two commands cannot be one, since `exec.args` would apply to the build too):

```
mvn test-compile -pl legend-pure-core/legend-pure-m3-core
mvn exec:java -pl legend-pure-core/legend-pure-m3-core \
    -Dexec.mainClass=org.finos.legend.pure.m3.serialization.compiler.file.PeltCorpusUpdater \
    -Dexec.classpathScope=test \
    -Dexec.args=legend-pure-core/legend-pure-m3-core/src/test/resources/pelt-corpus
```

Files that are already right are left alone. To write a case with other versions too, first add an empty file with the
name that the zip file should have. Metadata version 1 cannot hold a module's dependencies.

Do the same after a change to the compiler that is meant to change content, and review what it changes in `text.json`.
If a test fails because of encoding alone, the change has broken a version of the format, and must be made in a new one.
