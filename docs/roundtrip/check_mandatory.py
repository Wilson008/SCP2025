#!/usr/bin/env python3
"""List EAXML elements that lack a feature the EAST-ADL 2.2 metamodel declares mandatory.

Usage: python check_mandatory.py METAMODEL.ecore MODEL.eaxml

The EATXT grammar enforces the metamodel's lower bounds (e.g. FunctionFlowPort.type [1..1]),
so *Convert to EAtxt* cannot serialise a model that violates them. Every reported violation
would make the conversion fail.

The XML name of a feature is derived the way EAXML does it: CamelCase -> UPPER-HYPHEN, plus
-REF/-TREF/-IREF(S) for references. Features of the abstract base classes that every element has
(shortName, uuid, ...) are only checked if present in the XML at all.
"""
import re
import sys
import xml.etree.ElementTree as ET
from collections import Counter

NS = "{http://east-adl.info/2.2.0}"
XSI_TYPE = "{http://www.w3.org/2001/XMLSchema-instance}type"


def hyphen(name):
    return re.sub(r"(?<=[a-z0-9])(?=[A-Z])", "-", name).upper()


def load_metamodel(path):
    root = ET.parse(path).getroot()
    classes = {}
    for pkg in root.iter():
        for c in pkg.findall("eClassifiers"):
            if c.get(XSI_TYPE, "").endswith("EClass"):
                supers = [s.split("#//")[-1].split("/")[-1] for s in (c.get("eSuperTypes") or "").split()]
                feats = [(f.get("name"), int(f.get("lowerBound", "0"))) for f in c.findall("eStructuralFeatures")]
                classes[c.get("name")] = (supers, feats)
    return classes


def mandatory(cls, classes, seen=None):
    seen = seen or set()
    if cls in seen or cls not in classes:
        return []
    seen.add(cls)
    supers, feats = classes[cls]
    out = [f for f, lb in feats if lb >= 1]
    for s in supers:
        out += mandatory(s, classes, seen)
    return out


def main(mm, model):
    classes = load_metamodel(mm)
    by_tag = {hyphen(n): n for n in classes}
    root = ET.parse(model).getroot()
    issues = Counter()
    examples = {}
    for el in root.iter():
        tag = el.tag.replace(NS, "")
        cls = by_tag.get(tag)
        if cls is None or el.find(NS + "SHORT-NAME") is None:
            continue
        children = {c.tag.replace(NS, "") for c in el}
        for feat in mandatory(cls, classes):
            h = hyphen(feat)
            if feat in ("shortName",):
                continue
            if not any(c == h or c.startswith(h + "-") or c == h + "S" for c in children):
                key = f"{cls}.{feat}"
                issues[key] += 1
                examples.setdefault(key, el.find(NS + "SHORT-NAME").text)
    if not issues:
        print("No missing mandatory features found.")
        return 0
    for key, n in issues.most_common():
        print(f"{n:4d} x {key:45s} e.g. {examples[key]}")
    return 1


if __name__ == "__main__":
    sys.exit(main(sys.argv[1], sys.argv[2]))
