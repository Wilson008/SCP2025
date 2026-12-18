#!/usr/bin/env python3
"""Compare two EAST-ADL .eaxml files semantically.

Usage: python compare_eaxml.py ORIGINAL.eaxml ROUNDTRIP.eaxml

Each model element is identified by its SHORT-NAME path, which is the same path
that EAXML references use. The script reports five categories of difference:

  elements    model elements (anything with a SHORT-NAME) added, removed or changed in type
  attributes  leaf values of an element (e.g. ACCURACY, DIRECTION, SYMBOL)
  references  *-REF / *-TREF values: the target path and its TYPE
  uuids       the UUID attribute of each element
  order       the order of elements *within* each containment feature (e.g. the PORTS of a
              type). The order *between* features (PORTS before or after CONNECTORS) is not
              part of an EMF model; the EATOP serializer always writes features in a fixed order.

It also reports the "empty" leaves (absent, <X></X> or <X xsi:nil="true"/>).
These all mean "no value" in EAST-ADL, so they are listed separately and are not
counted as semantic differences. Exit code: 0 if no semantic difference, 1 otherwise.
"""
import sys
import xml.etree.ElementTree as ET

NS = "{http://east-adl.info/2.2.0}"
XSI_NIL = "{http://www.w3.org/2001/XMLSchema-instance}nil"


def local(tag):
    return tag[len(NS):] if tag.startswith(NS) else tag


def is_ref(tag):
    return tag.endswith("-REF") or tag.endswith("-TREF")


def is_empty_leaf(el):
    return len(el) == 0 and not (el.text or "").strip()


def canonicalise(path):
    root = ET.parse(path).getroot()
    elements, attributes, references, uuids, empties, order = {}, {}, {}, {}, set(), {}

    def walk(el, owner, container):
        """owner: SHORT-NAME path of the nearest named ancestor; container: tag chain below it."""
        tag = local(el.tag)
        short = el.find(NS + "SHORT-NAME")
        if short is not None and len(el) > 0:
            order.setdefault((owner, container), []).append(short.text or "")
            owner = owner + "/" + (short.text or "")
            elements[owner] = tag
            if el.attrib.get("UUID"):
                uuids[owner] = el.attrib["UUID"]
            elif "UUID" in el.attrib:  # UUID="" carries no identity: same as no UUID
                empties.add((owner, "@UUID"))
            container = ""
            for child in el:
                walk(child, owner, container)
            return
        if len(el) == 0:  # leaf value
            if tag == "SHORT-NAME":
                return
            key = (owner, container + tag)
            if is_ref(tag):
                references.setdefault(key, []).append((el.attrib.get("TYPE"), (el.text or "").strip()))
            elif is_empty_leaf(el):
                empties.add(key)
            else:
                attributes.setdefault(key, []).append((el.text or "").strip())
            return
        # structural, unnamed container (e.g. PORTS, PORT-IREF): descend
        if not list(el) and el.attrib.get(XSI_NIL) == "true":
            empties.add((owner, container + tag))
            return
        for child in el:
            walk(child, owner, container + tag + "/")

    walk(root, "", "")
    return elements, attributes, references, uuids, order, empties


def diff_maps(name, a, b, out):
    n = 0
    for k in sorted(set(a) | set(b), key=str):
        if a.get(k) != b.get(k):
            n += 1
            out.append(f"  [{name}] {k}: {a.get(k)!r} -> {b.get(k)!r}")
    return n


def main(orig, rt):
    A, B = canonicalise(orig), canonicalise(rt)
    out, total = [], 0
    for i, name in enumerate(["elements", "attributes", "references", "uuids", "order"]):
        n = diff_maps(name, A[i], B[i], out)
        total += n
        ca = sum(len(v) if isinstance(v, list) else 1 for v in A[i].values())
        cb = sum(len(v) if isinstance(v, list) else 1 for v in B[i].values())
        print(f"{name:11s}: {ca:4d} in original, {cb:4d} after round-trip, {n} differ")
    ea, eb = A[5], B[5]
    print(f"empty leaves: {len(ea)} in original, {len(eb)} after round-trip "
          f"({len(ea - eb)} only in original, {len(eb - ea)} only after round-trip; not semantic)")
    if out:
        print("Semantic differences:")
        print("\n".join(out))
    print("RESULT:", "EQUIVALENT" if total == 0 else f"{total} SEMANTIC DIFFERENCE(S)")
    return 0 if total == 0 else 1


if __name__ == "__main__":
    sys.exit(main(sys.argv[1], sys.argv[2]))
