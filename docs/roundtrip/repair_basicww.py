#!/usr/bin/env python3
"""Make the upstream example BasicWW_Fcn+HW_Subset_2.2.eaxml conform to the metamodel.

Usage: python repair_basicww.py IN.eaxml OUT.eaxml

The original lacks three references that EAST-ADL 2.2 declares mandatory (see
check_mandatory.py), so EATXT cannot convert it. This script adds exactly those three,
each pointing at an existing, type-compatible element of the same model. Every other
byte of the file is left unchanged. It is used only to produce round-trip test input.
"""
import sys

DT = "/CoreFcnHw/Structure/DesignPkg/DataTypes/"
# (element tag, short name, insert after this closing tag, text to insert)
REPAIRS = [
    ("RANGEABLE-VALUE-TYPE", "Real_float64", "</SIGNIFICANT-DIGITS>",
     f'<BASE-RANGEABLE-REF TYPE="EA-NUMERICAL">{DT}Numerical</BASE-RANGEABLE-REF>'),
    ("FUNCTION-FLOW-PORT", "Wiping_HMI_rqst", "</DIRECTION>",
     f'<TYPE-TREF TYPE="EA-BOOLEAN">{DT}Boolean</TYPE-TREF>'),
    ("FUNCTION-FLOW-PORT", "WiperParkStatus_Global", "</DIRECTION>",
     f'<TYPE-TREF TYPE="EA-BOOLEAN">{DT}Boolean</TYPE-TREF>'),
]


def main(src, dst):
    text = open(src, encoding="utf-8", newline="").read()
    eol = "\r\n" if "\r\n" in text else "\n"
    for tag, name, anchor, insert in REPAIRS:
        ref_tag = insert[1:insert.index(" ")]
        marker = f"<SHORT-NAME>{name}</SHORT-NAME>"
        hits = []
        i = text.find(marker)
        while i >= 0:
            opening = text.rfind("<", 0, i)  # SHORT-NAME is the first child: this is its owner's tag
            owner = text[opening + 1:].split(None, 1)[0].rstrip(">")
            end = text.find(f"</{tag}>", i)
            if owner == tag and ref_tag not in text[i:end]:
                hits.append(i)
            i = text.find(marker, i + 1)
        assert len(hits) == 1, f"{name}: expected exactly one {tag} lacking {ref_tag}, found {len(hits)}"
        a = text.index(anchor, hits[0])
        line_start = text.rfind("\n", 0, a) + 1
        indent = text[line_start:a][:len(text[line_start:a]) - len(text[line_start:a].lstrip())]
        pos = a + len(anchor)
        text = text[:pos] + eol + indent + insert + text[pos:]
        print(f"repaired {tag} {name}: {insert}")
    open(dst, "w", encoding="utf-8", newline="").write(text)


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2])
