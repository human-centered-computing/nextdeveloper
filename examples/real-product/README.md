# Minimal delivery example

[English](README.md) · [Türkçe](README.tr.md) · [Deutsch](README.de.md) · [العربية](README.ar.md)

Copy this directory into a separately authorized product repository, commit it, and use its
exact commit in a scoped NextDeveloper delivery task. It is a small demonstration, not an
institution service. Python 3 standard library; no external application dependencies.

Run: `python3 src/server.py` (HTTP port 8080, `/health`).
Test: `python3 -m unittest discover -s tests -v`.
Build and run through the reviewed Docker release profile described in
[the NextDeveloper delivery guide](../../docs/END-TO-END-DELIVERY.md).
The parent repository's source license applies to this example.
