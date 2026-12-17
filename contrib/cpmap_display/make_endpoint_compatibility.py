#!/usr/bin/env python3
"""Circle diagram of endpoint compatibility.

Endpoints are the unique one-sided SMARTS of the active cutting rules.
APClasses that share a SMARTS are the same endpoint. An arc is drawn when
any APClass of one endpoint is compatible with any APClass of another.
"""

from __future__ import annotations

import argparse
import html
import json
import math
import re
from collections import Counter, defaultdict
from pathlib import Path

from rdkit import Chem, RDLogger
from rdkit.Chem import AllChem
from rdkit.Chem.Draw import rdMolDraw2D

RDLogger.DisableLog("rdApp.*")

ROOT = Path(__file__).resolve().parents[2]
RULES = ROOT / "src/main/resources/data/cutting_rules"
MATRIX = ROOT / "src/main/resources/data/compatibility_matrix"
OUT_SVG_NAME = "endpoint_compatibility.svg"
OUT_HTML_NAME = "endpoint_compatibility.html"

METAL_Z = set(list(range(21, 31)) + list(range(39, 49)) + [57] +
              list(range(72, 81)) + [89] + list(range(58, 72)) +
              list(range(90, 104)))


def split_top(s: str, sep: str = ",") -> list[str]:
    parts, buf, depth_sq, depth_par = [], [], 0, 0
    for ch in s:
        if ch == "[":
            depth_sq += 1
        elif ch == "]":
            depth_sq -= 1
        elif ch == "(":
            depth_par += 1
        elif ch == ")":
            depth_par -= 1
        if ch == sep and depth_sq == 0 and depth_par == 0:
            parts.append("".join(buf))
            buf = []
        else:
            buf.append(ch)
    if buf:
        parts.append("".join(buf))
    return parts


def match_paren(s: str, i: int) -> tuple[str, int]:
    """s[i] must be '(' . Return the interior and the index after ')'."""
    depth = 0
    for j in range(i, len(s)):
        if s[j] == "(":
            depth += 1
        elif s[j] == ")":
            depth -= 1
            if depth == 0:
                return s[i + 1:j], j + 1
    raise ValueError("unbalanced paren: " + s[i:i + 40])


def remove_neg_dollar(s: str) -> str:
    out = []
    i = 0
    while i < len(s):
        if s.startswith("!$(", i):
            _, end = match_paren(s, i + 2)
            i = end
            continue
        out.append(s[i])
        i += 1
    text = "".join(out)
    text = re.sub(r"[&;](?=[&;,\])])", "", text)
    text = re.sub(r"[&;]\]", "]", text)
    return text


def dollar_spans(s: str) -> list[tuple[int, int, str]]:
    spans = []
    i = 0
    while True:
        j = s.find("$(", i)
        if j < 0:
            break
        inner, end = match_paren(s, j + 1)
        spans.append((j, end, inner))
        i = j + 2
    return spans


def has_bond_char(s: str) -> bool:
    depth = 0
    for ch in s:
        if ch == "[":
            depth += 1
        elif ch == "]":
            depth -= 1
        elif depth == 0 and ch in "-=#:~":
            return True
    return False


def rough_atom_count(s: str) -> int:
    """Count atoms outside of nested brackets, including bare organic symbols."""
    n = 0
    depth = 0
    i = 0
    while i < len(s):
        ch = s[i]
        if ch == "[":
            close = s.find("]", i + 1)
            body = s[i + 1:close] if close > i else ""
            if depth == 0 and re.search(r"[A-Za-z#*]", body):
                n += 1
            depth += 1
            i += 1
            continue
        if ch == "]":
            depth = max(0, depth - 1)
            i += 1
            continue
        if depth == 0 and (ch.isupper() or ch in "cnos"):
            n += 1
            if s.startswith("Cl", i) or s.startswith("Br", i):
                i += 2
            else:
                i += 1
            continue
        i += 1
    return n


def outermost_dollars(s: str) -> list[tuple[int, int, str]]:
    spans = dollar_spans(s)
    return [sp for sp in spans
            if not any(o[0] < sp[0] and o[1] >= sp[1] and o is not sp for o in spans)]


def expand_structural_dollars(s: str) -> str:
    s = remove_neg_dollar(s)
    guard = 0
    while "$(" in s and guard < 20:
        guard += 1
        spans = [sp for sp in dollar_spans(s) if "$(" not in sp[2]]
        if not spans:
            break
        j, end, inner = spans[0]
        if has_bond_char(inner):
            lb = s.rfind("[", 0, j)
            rb = s.find("]", end - 1)
            if lb >= 0 and rb >= end - 1:
                outside = re.sub(r"\$\([^()]*\)", "", s[lb + 1:rb])
                if not has_bond_char(outside):
                    s = s[:lb] + inner + s[rb + 1:]
                    continue
        s = s[:j] + s[end:]
    return s


def simplify_atom_body(inner: str) -> str:
    inner = re.sub(r"\$\([^()]*\)", "", inner).strip()
    if not inner:
        return "C"
    if "*" in inner:
        return "*:7"
    nums_all = [int(n) for n in re.findall(r"#(\d+)", inner)]
    if nums_all and not re.search(r"[A-Za-z(]", inner):
        if len(nums_all) >= 6 and sum(n in METAL_Z for n in nums_all) >= 6:
            return "#26:8"
        prefer = [6, 7, 8, 16, 15, 14, 9, 17, 35, 53, 5, 1]
        chosen = next((z for z in prefer if z in nums_all), nums_all[0])
        if chosen == 6 and len(set(nums_all)) > 1:
            return "#6:9"
        return f"#{chosen}"
    parts0 = split_top(inner, ",")
    alt = parts0[0] if parts0 else inner
    nums = [int(n) for n in re.findall(r"#(\d+)", alt)]
    parts = re.split(r"[&;]", alt)
    token = None
    for p in parts:
        p = p.strip()
        if not p or p[0] in "!+-" or p[0].isdigit() or p in {"R", "r"}:
            continue
        elem = re.match(r"^(Cl|Br|[A-Z][a-z]?|[cnospaA*])", p)
        if elem:
            token = elem.group(1)
            break
        if re.fullmatch(r"#\d+", p):
            token = p
            break
    if token is None:
        if nums:
            token = "#" + str(nums[0])
        else:
            token = "C"
    if token == "a":
        token = "c"
    if token in {"A", "*"}:
        return "*:7"
    generic = token in {"#6", "#0"} or (
        token == "C" and ("#" in alt or "*" in alt or "," in inner)
        and not re.search(r"(^|[&;])C([&;]|$)", alt)
    )
    # A carbon taken from an atomic-number list or a comma-list is a generic substituent.
    if token == "#6" or (token == "C" and re.search(r"#6|\[C,", "[" + inner)):
        generic = True
    if token == "#26:8" or token.startswith("#"):
        shown = token
    else:
        shown = token
    if generic and shown in {"#6", "C", "c"}:
        return shown + ":9"
    return shown


def simplify_bond_queries(s: str) -> str:
    """Collapse bond expressions such as -,=,: to one bond, outside atoms."""
    out = []
    depth = 0
    i = 0
    while i < len(s):
        ch = s[i]
        if ch == "[":
            depth += 1
            out.append(ch)
            i += 1
            continue
        if ch == "]":
            depth = max(0, depth - 1)
            out.append(ch)
            i += 1
            continue
        if depth == 0 and ch in "-=#:~,!@":
            j = i
            while j < len(s) and s[j] not in "([0123456789" and not s[j].isalpha():
                j += 1
            token = s[i:j]
            if ":" in token:
                out.append(":")
            elif "#" in token:
                out.append("#")
            elif "=" in token:
                out.append("=")
            else:
                out.append("-")
            i = j if j > i else i + 1
            continue
        out.append(ch)
        i += 1
    return "".join(out)


def unwrap_endpoint(s: str) -> str:
    """Keep the outermost chemical environment of a one-sided SMARTS."""
    s = remove_neg_dollar(s).strip()
    alts = [a.strip() for a in split_top(s, ",") if a.strip()]
    if len(alts) > 1:
        s = alts[0]
    for _ in range(8):
        if s.startswith("$(") and s.endswith(")"):
            inner, end = match_paren(s, 1)
            if end == len(s):
                s = inner.strip()
                continue
        if not (s.startswith("[") and s.endswith("]")):
            break
        depth = 0
        match_end = None
        for i, ch in enumerate(s):
            if ch == "[":
                depth += 1
            elif ch == "]":
                depth -= 1
                if depth == 0:
                    match_end = i
                    break
        if match_end != len(s) - 1:
            break
        spans = outermost_dollars(s)
        if not spans:
            break
        if len(spans) > 1:
            outside = s
            for j, end, _inner in reversed(spans):
                outside = outside[:j] + outside[end:]
            if rough_atom_count(outside) == 0 and not has_bond_char(outside):
                s = spans[0][2].strip()
                continue
            break
        j, end, inner = spans[0]
        outside = s[:j] + s[end:]
        if has_bond_char(outside) and rough_atom_count(outside) > 0:
            break
        if rough_atom_count(inner) >= 1 and (
                rough_atom_count(inner) > 1 or has_bond_char(inner)
                or rough_atom_count(outside) <= 1):
            # A recursive query that carries the environment replaces the wrapper.
            if rough_atom_count(inner) > rough_atom_count(outside) or rough_atom_count(outside) <= 1:
                s = inner.strip()
                continue
        break
    return s


def simplify_fragment(s: str) -> str:
    s = unwrap_endpoint(s)
    s = s.replace("!@", "")
    s = s.replace(";@", "")
    s = s.replace("~", "-")
    s = simplify_bond_queries(s)
    s = re.sub(r"@+", "", s)

    def repl(m):
        body = simplify_atom_body(m.group(1))
        if body in {"#26:8", "*:7"}:
            return "[" + body + "]"
        if re.fullmatch(r"#\d+(:9)?", body):
            z = body.split(":")[0]
            mapped = ":9" if body.endswith(":9") else ""
            return f"[{z}{mapped}]"
        if body.endswith(":9"):
            return "[" + body + "]"
        if re.fullmatch(r"[A-Z][a-z]?", body) or re.fullmatch(r"[cnospa]", body):
            return body
        return "[" + body + "]"

    s = re.sub(r"\[([^\[\]]*)\]", repl, s)
    s = re.sub(r"-;", "-", s)
    s = re.sub(r"=;", "=", s)
    s = re.sub(r"#;", "#", s)
    s = re.sub(r":;", ":", s)
    return s


def score_mol(mol: Chem.Mol) -> int:
    if mol is None:
        return -1
    rings = 0
    try:
        rings = mol.GetRingInfo().NumRings()
    except Exception:
        pass
    doubles = sum(1 for b in mol.GetBonds()
                  if b.GetBondType() in (Chem.BondType.DOUBLE, Chem.BondType.TRIPLE,
                                         Chem.BondType.AROMATIC))
    return mol.GetNumBonds() * 10 + mol.GetNumAtoms() + rings * 8 + doubles * 3


def candidate_strings(smarts: str) -> list[str]:
    found = [smarts]
    found.extend(split_top(smarts, ","))
    found.extend(sp[2] for sp in dollar_spans(smarts))
    # also inners of each alternative
    extra = []
    for c in found:
        extra.extend(sp[2] for sp in dollar_spans(c))
    found.extend(extra)
    out, seen = [], set()
    for c in found:
        c = c.strip()
        if c and c not in seen:
            seen.add(c)
            out.append(c)
    return out


def parse_query(simp: str) -> Chem.Mol | None:
    if not simp or simp == "[M]" or simp == "M":
        return None
    mol = Chem.MolFromSmarts(simp)
    return mol


EL = {
    1: "H", 5: "B", 6: "C", 7: "N", 8: "O", 9: "F", 14: "Si", 15: "P",
    16: "S", 17: "Cl", 35: "Br", 53: "I",
}


def to_concrete(qmol: Chem.Mol) -> tuple[Chem.Mol, int]:
    rw = Chem.RWMol()
    for a in qmol.GetAtoms():
        amap = a.GetAtomMapNum()
        z = a.GetAtomicNum()
        if amap == 8:
            z = 26
        elif z <= 0:
            z = 6
        atom = Chem.Atom(z)
        atom.SetIsAromatic(a.GetIsAromatic() or amap == 0 and False)
        if a.GetIsAromatic():
            atom.SetIsAromatic(True)
        rw.AddAtom(atom)
        made = rw.GetAtomWithIdx(rw.GetNumAtoms() - 1)
        if amap == 9:
            made.SetProp("generic", "1")
        elif amap == 7:
            made.SetProp("anyatom", "1")
        elif amap == 8:
            made.SetProp("metal", "1")
            made.SetProp("atomLabel", "M")
        if z == 1:
            made.SetProp("atomLabel", "H")
    for b in qmol.GetBonds():
        bt = b.GetBondType()
        i, j = b.GetBeginAtomIdx(), b.GetEndAtomIdx()
        if bt == Chem.BondType.AROMATIC:
            order = Chem.BondType.AROMATIC
            rw.GetAtomWithIdx(i).SetIsAromatic(True)
            rw.GetAtomWithIdx(j).SetIsAromatic(True)
        elif bt in (Chem.BondType.SINGLE, Chem.BondType.DOUBLE,
                    Chem.BondType.TRIPLE):
            order = bt
        else:
            order = Chem.BondType.SINGLE
        rw.AddBond(i, j, order)
    return rw.GetMol(), 0


def mark_generic_carbons(mol: Chem.Mol, idxs: list[int]) -> None:
    for i in idxs:
        atom = mol.GetAtomWithIdx(i)
        if atom.GetAtomicNum() == 6:
            atom.SetProp("generic", "1")


def mol_from_smiles(smiles: str, ep: int, generic: list[int] | None = None
                    ) -> tuple[Chem.Mol, int]:
    mol = Chem.MolFromSmiles(smiles)
    if mol is None:
        raise ValueError(smiles)
    if generic:
        mark_generic_carbons(mol, generic)
    return mol, ep


def aromatic_template(qmol: Chem.Mol) -> tuple[Chem.Mol, int]:
    syms = []
    for a in qmol.GetAtoms():
        z = a.GetAtomicNum()
        if a.GetIsAromatic() and z == 6:
            syms.append("c")
        elif a.GetIsAromatic() and z == 7:
            syms.append("n")
        elif a.GetIsAromatic() and z == 8:
            syms.append("o")
        elif a.GetIsAromatic() and z == 16:
            syms.append("s")
        else:
            syms.append(EL.get(z, "C"))
    ep = syms[0] if syms else "c"
    neigh = set(syms[1:])
    if ep == "n":
        return mol_from_smiles("n1ccccc1", 0)
    if ep == "o":
        return mol_from_smiles("o1cccc1", 0)
    if ep == "s":
        return mol_from_smiles("s1cccc1", 0)
    if "n" in neigh:
        return mol_from_smiles("n1ccccc1", 1)
    if "o" in neigh:
        return mol_from_smiles("o1cccc1", 1)
    if "s" in neigh:
        return mol_from_smiles("s1cccc1", 1)
    return mol_from_smiles("c1ccccc1", 0)


def single_atom_template(z: int, aromatic: bool) -> tuple[Chem.Mol, int]:
    if aromatic and z == 6:
        return mol_from_smiles("c1ccccc1", 0)
    if aromatic and z == 7:
        return mol_from_smiles("n1ccccc1", 0)
    if aromatic and z == 8:
        return mol_from_smiles("o1cccc1", 0)
    if aromatic and z == 16:
        return mol_from_smiles("s1cccc1", 0)
    if z == 6:
        return mol_from_smiles("CC", 0, [1])
    if z == 7:
        return mol_from_smiles("CN(C)C", 1, [0, 2, 3])
    if z == 8:
        return mol_from_smiles("COC", 1, [0, 2])
    if z == 16:
        return mol_from_smiles("CSC", 1, [0, 2])
    if z == 15:
        return mol_from_smiles("CP(C)C", 1, [0, 2, 3])
    if z == 14:
        return mol_from_smiles("C[Si](C)(C)C", 1, [0, 2, 3, 4])
    if z in EL:
        mol = Chem.MolFromSmiles(f"[{EL[z]}]")
        return mol, 0
    mol = Chem.MolFromSmiles("[Fe]")
    mol.GetAtomWithIdx(0).SetProp("atomLabel", "M")
    return mol, 0


def prepare_for_draw(mol: Chem.Mol, ep: int) -> Chem.Mol:
    """Return a kekulized, labeled mol suitable for depiction."""
    rw = Chem.RWMol(mol)
    try:
        Chem.SanitizeMol(rw)
    except Exception:
        try:
            Chem.SanitizeMol(rw, sanitizeOps=Chem.SanitizeFlags.SANITIZE_ALL
                             ^ Chem.SanitizeFlags.SANITIZE_KEKULIZE)
        except Exception:
            pass
    for atom in rw.GetAtoms():
        if atom.HasProp("anyatom"):
            atom.SetProp("atomLabel", "R")
        elif atom.HasProp("metal"):
            atom.SetProp("atomLabel", "M")
        elif (atom.HasProp("generic") and atom.GetAtomicNum() == 6
              and atom.GetIdx() != ep):
            atom.SetProp("atomLabel", "R")
        elif atom.GetAtomicNum() == 1:
            atom.SetProp("atomLabel", "H")
    try:
        AllChem.Compute2DCoords(rw)
    except Exception:
        pass
    return rw.GetMol()


def element_of_smarts(smarts: str) -> str:
    if is_metal_list(smarts):
        return "M"
    simp = simplify_fragment(smarts)
    if simp.startswith("[*"):
        return "R"
    if simp.startswith("["):
        body = simp[1:simp.find("]")]
        if body.startswith("#26:8"):
            return "M"
        if body.startswith("#") and not body.startswith("#1"):
            z = int(re.match(r"#(\d+)", body).group(1))
            return "M" if z in METAL_Z else EL.get(z, str(z))
        if re.match(r"[A-Z][a-z]?", body):
            return re.match(r"[A-Z][a-z]?", body).group(0)
        if body.startswith("#1"):
            rest = simp[simp.find("]") + 1:]
            m = re.search(r"[A-Z][a-z]?|[cnos]|#(\d+)", rest)
            if m and not (m.group(0).startswith("#1")):
                tok = m.group(0)
                if tok[0] == "#":
                    z = int(m.group(1))
                    return EL.get(z, str(z))
                return tok.upper() if tok in {"c", "n", "o", "s"} else tok
            return "H"
    m = re.match(r"(Cl|Br|[A-Z][a-z]?|[cnos])", simp)
    if not m:
        return "?"
    tok = m.group(1)
    return tok.upper() if tok in {"c", "n", "o", "s"} else tok


def is_metal_list(smarts: str) -> bool:
    nums = [int(n) for n in re.findall(r"#(\d+)", smarts)]
    return len(nums) >= 8 and sum(n in METAL_Z for n in nums) >= 8 and "$" not in smarts


def metal_mol() -> tuple[Chem.Mol, int]:
    mol = Chem.MolFromSmiles("[Fe]")
    mol.GetAtomWithIdx(0).SetProp("atomLabel", "M")
    mol.GetAtomWithIdx(0).SetProp("metal", "1")
    return mol, 0


def any_atom_mol() -> tuple[Chem.Mol, int]:
    mol = Chem.MolFromSmiles("C")
    mol.GetAtomWithIdx(0).SetProp("atomLabel", "R")
    mol.GetAtomWithIdx(0).SetProp("anyatom", "1")
    return mol, 0


def trim_hydrogens(mol: Chem.Mol, ep: int) -> tuple[Chem.Mol, int]:
    """Drop explicit H, keeping a single H only on an otherwise bare heteroatom."""
    rw = Chem.RWMol(mol)
    drop = []
    for atom in rw.GetAtoms():
        if atom.GetAtomicNum() != 1 or atom.GetIdx() == ep:
            continue
        nbrs = list(atom.GetNeighbors())
        if len(nbrs) != 1:
            drop.append(atom.GetIdx())
            continue
        parent = nbrs[0]
        heavy = [n for n in parent.GetNeighbors() if n.GetAtomicNum() != 1]
        hydrogens = sorted(n.GetIdx() for n in parent.GetNeighbors()
                           if n.GetAtomicNum() == 1)
        if heavy or atom.GetIdx() != hydrogens[0]:
            drop.append(atom.GetIdx())
    for idx in sorted(set(drop), reverse=True):
        rw.RemoveAtom(idx)
    shift = sum(1 for idx in set(drop) if idx < ep)
    return rw.GetMol(), ep - shift


def has_ring(mol: Chem.Mol) -> bool:
    try:
        return len(Chem.GetSymmSSSR(mol)) > 0
    except Exception:
        return False


def embed_open_aromatic(mol: Chem.Mol, ep: int) -> tuple[Chem.Mol, int]:
    """Close an aromatic fragment that was written without ring numbers."""
    arom = [a.GetIdx() for a in mol.GetAtoms() if a.GetIsAromatic()]
    if not arom or has_ring(mol):
        return mol, ep
    zset = {mol.GetAtomWithIdx(i).GetAtomicNum() for i in arom}
    if 8 in zset:
        template = "o1cccc1"
    elif 16 in zset:
        template = "s1cccc1"
    elif 7 in zset:
        template = "n1ccccc1"
    else:
        template = "c1ccccc1"
    ring = Chem.MolFromSmiles(template)
    start = ep if ep in arom else arom[0]
    seen, order = set(), []
    stack = [start]
    while stack:
        cur = stack.pop()
        if cur in seen or cur not in arom:
            continue
        seen.add(cur)
        order.append(cur)
        for nbr in mol.GetAtomWithIdx(cur).GetNeighbors():
            if nbr.GetIdx() not in seen and nbr.GetIsAromatic():
                stack.append(nbr.GetIdx())
    for i in arom:
        if i not in seen:
            order.append(i)
    start_z = mol.GetAtomWithIdx(start).GetAtomicNum()
    offset = 0
    for i in range(ring.GetNumAtoms()):
        if ring.GetAtomWithIdx(i).GetAtomicNum() == start_z:
            offset = i
            break
    res = Chem.RWMol(ring)
    mapping = {}
    for k, old in enumerate(order):
        if k >= ring.GetNumAtoms():
            break
        mapping[old] = (offset + k) % ring.GetNumAtoms()
    nonmap = {}
    for a in mol.GetAtoms():
        if a.GetIdx() in mapping:
            continue
        ni = res.AddAtom(Chem.Atom(a.GetAtomicNum()))
        nonmap[a.GetIdx()] = ni
        made = res.GetAtomWithIdx(ni)
        for prop in ("generic", "anyatom", "metal", "atomLabel"):
            if a.HasProp(prop):
                made.SetProp(prop, a.GetProp(prop))
    for b in mol.GetBonds():
        i, j = b.GetBeginAtomIdx(), b.GetEndAtomIdx()
        if i in mapping and j in mapping:
            continue
        ni = mapping.get(i, nonmap.get(i))
        nj = mapping.get(j, nonmap.get(j))
        if ni is None or nj is None or res.GetBondBetweenAtoms(ni, nj):
            continue
        order_b = b.GetBondType()
        if order_b == Chem.BondType.AROMATIC:
            order_b = Chem.BondType.SINGLE
        res.AddBond(ni, nj, order_b)
    new_ep = mapping.get(ep, nonmap.get(ep, 0))
    return res.GetMol(), new_ep


def realize(smarts: str) -> tuple[Chem.Mol, int]:
    if is_metal_list(smarts):
        return metal_mol()
    simp = simplify_fragment(smarts)
    qmol = Chem.MolFromSmarts(simp) if simp else None
    if qmol is None or qmol.GetNumAtoms() == 0:
        z = 6
        m = re.search(r"#(\d+)", smarts)
        if m and int(m.group(1)) not in METAL_Z:
            z = int(m.group(1))
        return single_atom_template(z, False)
    if qmol.GetNumAtoms() == 1:
        a0 = qmol.GetAtomWithIdx(0)
        if a0.GetAtomMapNum() == 7:
            return any_atom_mol()
        if a0.GetAtomMapNum() == 8:
            return metal_mol()
        return single_atom_template(a0.GetAtomicNum() or 6, a0.GetIsAromatic())
    concrete, ep = to_concrete(qmol)
    concrete, ep = trim_hydrogens(concrete, ep)
    if any(a.GetIsAromatic() for a in concrete.GetAtoms()) and not has_ring(concrete):
        concrete, ep = embed_open_aromatic(concrete, ep)
    return concrete, ep


# Hand-tuned cartoons for the endpoints whose SMARTS is mostly a constraint
# and whose automatic fragment would hide the functional group the rules name.
OVERRIDES = {
    "L1": ("CC(=O)O", 1, [0]),
    "L3": ("COC", 1, [0, 2]),
    "L4": ("CCC", 1, [0, 2]),
    "L5": ("CN(C)C", 1, [0, 2, 3]),
    "L6": ("CC(=O)C", 1, [0, 3]),
    "L7": ("CC=CC", 1, [0, 3]),
    "L8": ("CCC", 1, [0, 2]),
    "L9": ("n1ccccc1", 0, []),
    "rL9": ("n1ccccc1", 0, []),
    "L10": ("O=C1CCCN1", 5, []),
    "L11": ("CSC", 1, [0, 2]),
    "L12": ("CS(=O)(=O)C", 1, [0, 4]),
    "L13": ("C1COCCC1", 1, []),
    "L14": ("n1ccccc1", 1, []),
    "L15": ("C1CCCCC1", 0, []),
    "L16": ("c1ccccc1", 0, []),
    "L17": ("CC(C)(C)C", 1, [0, 2, 3, 4]),
    "L18": ("C12CCCCC1CCCC2", 0, []),
    "L19": ("C1CCCC1", 0, []),
    "L30": ("CC#N", 1, [0]),
    "L51": ("CNO", 1, []),
    "L81": ("CC(=N)C", 1, [0, 3]),
    "rL9": ("N1CCCCC1", 0, []),
}


def apply_override(label: str, mol: Chem.Mol, ep: int) -> tuple[Chem.Mol, int]:
    if label not in OVERRIDES:
        return mol, ep
    smiles, ep, generic = OVERRIDES[label]
    return mol_from_smiles(smiles, ep, generic)


def load_rules(path: Path):
    rules = []
    with path.open() as fh:
        for line in fh:
            if not line.startswith("CTR "):
                continue
            parts = line.split()
            rules.append((parts[1], parts[3], parts[4], parts[5], parts[6:]))
    return rules


KIND_RANK = {"single": 0, "double": 1, "triple": 2, "hapto": 3, "any": 4}
KIND_PHRASE = {
    "single": "a single bond",
    "double": "a double bond",
    "triple": "a triple bond",
    "hapto": "a hapto interaction",
    "any": "a single or double bond",
}
KIND_BOND = {
    "single": Chem.BondType.SINGLE,
    "double": Chem.BondType.DOUBLE,
    "triple": Chem.BondType.TRIPLE,
    "hapto": Chem.BondType.DATIVE,
    "any": Chem.BondType.SINGLE,
}


def bond_kind(token: str, options: list[str]) -> str:
    """Bond drawn when the two endpoints of a cutting rule are joined."""
    if "HAPTO" in options:
        return "hapto"
    core = re.sub(r"[!@;]", "", token)
    orders = []
    if "-" in core:
        orders.append("single")
    if "=" in core:
        orders.append("double")
    if "#" in core:
        orders.append("triple")
    if len(orders) == 1 and "~" not in core:
        return orders[0]
    return "any"


def primary_kind(counter: Counter) -> str:
    best, best_key = "single", None
    for kind, n in counter.items():
        key = (-n, KIND_RANK.get(kind, 9))
        if best_key is None or key < best_key:
            best_key = key
            best = kind
    return best


def kind_sentence(counter: Counter) -> str:
    primary = primary_kind(counter)
    others = [k for k, _n in counter.most_common() if k != primary]
    sentence = "Joined by " + KIND_PHRASE[primary]
    if others:
        sentence += "; also " + ", ".join(KIND_PHRASE[k] for k in others)
    return sentence


def endpoint_token(rule: str, side: int) -> str | None:
    m = re.fullmatch(r"(r?L\d+)-(r?L\d+)", rule)
    if not m:
        return None
    return m.group(1) if side == 0 else m.group(2)


def build(rules_path: Path, matrix_path: Path):
    rules = load_rules(rules_path)
    order = []
    seen = {}
    sources = defaultdict(list)  # smarts -> (rule, token or rule:side)
    apc = {}
    rule_kind = {}
    for name, s0, s1, bond, options in rules:
        rule_kind[name] = bond_kind(bond, options)
    for name, s0, s1, bond, _options in rules:
        for side, smarts in ((0, s0), (1, s1)):
            if smarts not in seen:
                seen[smarts] = len(order)
                order.append(smarts)
            tok = endpoint_token(name, side)
            sources[smarts].append((name, tok if tok else f"{name}:{side}"))
            apc[f"{name}:{side}"] = smarts

    # Labels.
    labels = {}
    taken = set()
    # Canonical plain L{n} first, from rules whose name does not start with r.
    plain_owner = {}
    for smarts, entries in sources.items():
        cans = [tok for rule, tok in entries
                if tok and re.fullmatch(r"L\d+", tok) and not rule.startswith("r")]
        if cans:
            plain_owner[smarts] = Counter(cans).most_common(1)[0][0]
    for smarts, lab in plain_owner.items():
        labels[smarts] = lab
        taken.add(lab)

    for smarts in order:
        if smarts in labels:
            continue
        if is_metal_list(smarts):
            labels[smarts] = "M"
            taken.add("M")
            continue
        entries = sources[smarts]
        rev = [tok for _, tok in entries if tok and re.fullmatch(r"rL\d+", tok)]
        plain = [tok for _, tok in entries if tok and re.fullmatch(r"L\d+", tok)]
        if rev or plain:
            num = int(re.search(r"(\d+)", (rev or plain)[0]).group(1))
            prefer = f"L{num}"
            lab = prefer if prefer not in taken else f"rL{num}"
            if lab in taken:
                lab = f"rL{num}"
            labels[smarts] = lab
            taken.add(lab)
            continue
        names = [rule for rule, _ in entries]
        lab = Counter(names).most_common(1)[0][0]
        labels[smarts] = lab

    # Disambiguate non-unique labels with the endpoint element, then side.
    by_label = defaultdict(list)
    for smarts in order:
        by_label[labels[smarts]].append(smarts)
    for lab, group in by_label.items():
        if len(group) == 1:
            continue
        for smarts in group:
            el = element_of_smarts(smarts)
            labels[smarts] = f"{lab}:{el}"
        # If still colliding, append the rule side token.
        again = defaultdict(list)
        for smarts in group:
            again[labels[smarts]].append(smarts)
        for lab2, group2 in again.items():
            if len(group2) == 1:
                continue
            for smarts in group2:
                side = "?"
                for _rule, tok in sources[smarts]:
                    found = re.search(r":(\d)$", tok)
                    if found:
                        side = found.group(1)
                        break
                labels[smarts] = f"{lab2}:{side}"

    rcn = {}
    with matrix_path.open() as fh:
        for line in fh:
            line = line.strip()
            if not line.startswith("RCN "):
                continue
            left, right = line.split(None, 2)[1:]
            rcn[left] = [x for x in right.split(",") if x]

    edges = set()
    loops = set()
    pair_kinds = defaultdict(Counter)
    for left, rights in rcn.items():
        if left not in apc:
            continue
        rule = left.rsplit(":", 1)[0]
        kind = rule_kind.get(rule, "single")
        e1 = seen[apc[left]]
        for right in rights:
            if right not in apc:
                continue
            e2 = seen[apc[right]]
            if e1 == e2:
                loops.add(e1)
                pair_kinds[(e1, e1)][kind] += 1
            else:
                a, b = (e1, e2) if e1 < e2 else (e2, e1)
                edges.add((a, b))
                pair_kinds[(a, b)][kind] += 1

    endpoints = []
    for i, smarts in enumerate(order):
        mol, ep = realize(smarts)
        mol, ep = apply_override(labels[smarts], mol, ep)
        mol = prepare_for_draw(mol, ep)
        endpoints.append({
            "i": i,
            "smarts": smarts,
            "label": labels[smarts],
            "mol": mol,
            "ep": ep,
            "sources": sources[smarts],
            "loop": i in loops,
        })
    return endpoints, edges, loops, pair_kinds


def draw_mol_svg(mol: Chem.Mol, ep: int) -> tuple[str, tuple[float, float], list[tuple[float, float]]]:
    d = rdMolDraw2D.MolDraw2DSVG(220, 160)
    opts = d.drawOptions()
    opts.clearBackground = False
    opts.bondLineWidth = 1.15
    opts.fixedBondLength = 16
    opts.padding = 0.02
    opts.fixedFontSize = 13
    opts.maxFontSize = 15
    opts.minFontSize = 11
    opts.additionalAtomLabelPadding = 0.05
    font = "/System/Library/Fonts/Supplemental/Times New Roman.ttf"
    if Path(font).exists():
        opts.fontFile = font
    rdMolDraw2D.PrepareAndDrawMolecule(d, mol)
    d.FinishDrawing()
    svg = d.GetDrawingText()
    svg = re.sub(r"<\?xml[^>]*\?>", "", svg)
    svg = re.sub(r"</?svg[^>]*>", "", svg)
    svg = re.sub(r"<rect[^>]*/>", "", svg)
    coords = []
    for i in range(mol.GetNumAtoms()):
        p = d.GetDrawCoords(i)
        coords.append((p.x, p.y))
    return svg, coords[ep], coords


def compose(endpoints, edges, svg_path: Path):
    # Order around the circle: BRICS-like labels first, then the rest by file order.
    def sort_key(ep):
        lab = ep["label"]
        m = re.fullmatch(r"L(\d+)", lab)
        if m:
            return (0, int(m.group(1)), ep["i"])
        m = re.fullmatch(r"rL(\d+)", lab)
        if m:
            return (1, int(m.group(1)), ep["i"])
        return (2, ep["i"], 0)

    ordered = sorted(endpoints, key=sort_key)
    n = len(ordered)
    place = {ep["i"]: k for k, ep in enumerate(ordered)}

    drawings = []
    for ep in ordered:
        svg, origin, coords = draw_mol_svg(ep["mol"], ep["ep"])
        drawings.append((svg, origin, coords))

    R = 4680.0
    cx = cy = 5600.0
    # Precompute oriented geometry so the label radius clears every structure.
    geom = []
    for k, ep in enumerate(ordered):
        svg, origin, coords = drawings[k]
        theta = -math.pi / 2 + 2 * math.pi * k / n
        ox, oy = origin
        rel = [(x - ox, y - oy) for x, y in coords]
        others = [p for i, p in enumerate(rel) if i != ep["ep"]]
        phi = 0.0
        if others:
            best, best_score = 0.0, -1e9
            for step in range(72):
                ang = step * math.pi / 36
                ca, sa = math.cos(ang), math.sin(ang)
                projs = [x * sa + y * ca for x, y in others]
                # +Y (screen down) is the local outward axis before we align it.
                score = min(projs) + 0.01 * (sum(projs) / len(projs))
                if score > best_score:
                    best_score = score
                    best = ang
            phi = best
        ca, sa = math.cos(phi), math.sin(phi)
        turned = [(x * ca - y * sa, x * sa + y * ca) for x, y in rel]
        # Scale so the drawing stays inside the angular gap.
        gap = 2 * R * math.sin(math.pi / n)
        max_abs_x = max((abs(x) for x, _ in turned), default=0.0)
        max_y = max((y for _, y in turned), default=0.0)
        min_y = min((y for _, y in turned), default=0.0)
        sx = (gap * 0.42) / max_abs_x if max_abs_x > 1 else 1.0
        sy = 150.0 / max_y if max_y > 150 else 1.0
        scale = min(1.0, sx, sy)
        # Keep a floor so tiny molecules do not vanish.
        if max_y * scale < 28 and max_y > 1:
            scale = min(scale * (28 / (max_y * scale)), 1.15)
        turned = [(x * scale, y * scale) for x, y in turned]
        min_y = min((y for _, y in turned), default=0.0)
        shift = 8 - min_y if min_y < 8 else 0.0
        extent = max((y + shift for _, y in turned), default=0.0)
        # Room for atom labels such as R, Cl, O.
        extent += 16
        geom.append({
            "theta": theta,
            "phi": phi,
            "scale": scale,
            "shift": shift,
            "extent": extent,
            "svg": svg,
            "origin": origin,
        })

    parts = []
    parts.append(
        f"<svg xmlns='http://www.w3.org/2000/svg' "
        f"width='11200' height='11200' viewBox='0 0 11200 11200'>"
    )
    parts.append(
        "<title>Endpoint compatibility</title>"
        "<desc>Unique one-sided SMARTS endpoints from the cutting rules. "
        "An arc joins endpoints that the compatibility matrix allows to combine. "
        "A loop is a self-compatible endpoint.</desc>"
    )
    parts.append("<rect width='100%' height='100%' fill='white'/>")
    parts.append("<g id='arcs' fill='none' stroke='#1a1a1a' stroke-width='0.9' "
                 "stroke-opacity='0.5' stroke-linecap='round'>")
    arc_specs = []

    def node_xy(k):
        th = geom[k]["theta"]
        return cx + R * math.cos(th), cy + R * math.sin(th)

    # Long chords first, so short ones stay visible on top.
    def span(pair):
        k1, k2 = place[pair[0]], place[pair[1]]
        d = abs(k1 - k2)
        return min(d, n - d)

    for a, b in sorted(edges, key=span, reverse=True):
        k1, k2 = place[a], place[b]
        x1, y1 = node_xy(k1)
        x2, y2 = node_xy(k2)
        th1, th2 = geom[k1]["theta"], geom[k2]["theta"]
        da = abs((th2 - th1 + math.pi) % (2 * math.pi) - math.pi)
        mx, my = (x1 + x2) / 2, (y1 + y2) / 2
        vx, vy = mx - cx, my - cy
        kpull = 0.12 + 0.78 * (1 - da / math.pi)
        qx, qy = cx + vx * kpull, cy + vy * kpull
        d = f"M {x1:.1f},{y1:.1f} Q {qx:.1f},{qy:.1f} {x2:.1f},{y2:.1f}"
        key = f"{a}-{b}"
        arc_specs.append({"key": key, "d": d})
        parts.append(f"<path id='v-{key}' d='{d}'/>")
    parts.append("</g>")

    parts.append("<g id='loops' fill='none' stroke='#111' stroke-width='1.5' "
                 "stroke-linejoin='round'>")
    loop_specs = []
    for ep, g in zip(ordered, geom):
        if not ep["loop"]:
            continue
        x, y = node_xy(place[ep["i"]])
        th = g["theta"]
        # Tangent unit (clockwise).
        tx, ty = -math.sin(th), math.cos(th)
        ox, oy = math.cos(th), math.sin(th)
        # Loop bulges sideways into the gap and a little outward.
        r = 36
        lx, ly = x + tx * r * 0.92 + ox * 8, y + ty * r * 0.92 + oy * 8
        key = f"{ep['i']}-{ep['i']}"
        loop_specs.append({"key": key, "cx": lx, "cy": ly, "r": r})
        parts.append(
            f"<circle cx='{lx:.1f}' cy='{ly:.1f}' r='{r:.1f}' "
            f"stroke='white' stroke-width='7'/>"
        )
        parts.append(
            f"<circle id='v-{key}' cx='{lx:.1f}' cy='{ly:.1f}' r='{r:.1f}' "
            f"stroke-width='2.2'/>"
        )
    parts.append("</g>")

    parts.append("<g id='dots'>")
    for k in range(n):
        x, y = node_xy(k)
        parts.append(f"<circle cx='{x:.1f}' cy='{y:.1f}' r='2.6' fill='#111'/>")
    parts.append("</g>")

    parts.append("<g id='structures'>")
    for ep, g in zip(ordered, geom):
        x, y = node_xy(place[ep["i"]])
        th = g["theta"]
        ox, oy = g["origin"]
        # Local +Y is aligned to outward (theta) by rotating by theta - pi/2,
        # after the in-drawing rotation phi that sent the substituents to +Y.
        rot = math.degrees(th - math.pi / 2 + g["phi"])
        # shift along local +Y, which the rotation carries onto the outward axis.
        parts.append(
            f"<g transform='translate({x:.2f},{y:.2f}) rotate({rot:.3f}) "
            f"translate(0,{g['shift']:.2f}) scale({g['scale']:.4f}) "
            f"translate({-ox:.2f},{-oy:.2f})'>"
        )
        tip = html.escape(
            ep["label"] + " — " + ", ".join(
                f"{rule}:{tok}" for rule, tok in ep["sources"][:12]
            ),
            quote=True,
        )
        parts.append(f"<title>{html.escape(ep['label'])}</title>")
        parts.append(f"<desc>{tip}</desc>")
        parts.append(g["svg"])
        parts.append("</g>")
    parts.append("</g>")

    parts.append("<g id='labels' font-family=\"Times, 'Times New Roman', serif\" "
                 "fill='#111'>")
    for ep, g in zip(ordered, geom):
        th = g["theta"]
        rad = R + g["extent"] + 18
        x = cx + rad * math.cos(th)
        y = cy + rad * math.sin(th)
        if math.cos(th) >= -1e-9:
            rot = math.degrees(th)
            anchor = "start"
        else:
            rot = math.degrees(th) + 180
            anchor = "end"
        size = 15 if len(ep["label"]) <= 14 else 12
        lab = html.escape(ep["label"])
        parts.append(
            f"<text x='{x:.1f}' y='{y:.1f}' font-size='{size}' "
            f"text-anchor='{anchor}' dominant-baseline='middle' "
            f"transform='rotate({rot:.2f},{x:.1f},{y:.1f})' "
            f"stroke='white' stroke-width='4' paint-order='stroke fill'>"
            f"{lab}</text>"
        )
    parts.append("</g>")

    n_loops = sum(1 for ep in endpoints if ep["loop"])
    caption = (f"{n} endpoints from unique one-sided SMARTS · "
               f"{len(edges)} compatibilities · {n_loops} self-compatible")
    parts.append(
        f"<text x='{cx:.0f}' y='10940' text-anchor='middle' "
        f"font-family=\"Times, 'Times New Roman', serif\" font-size='28' "
        f"fill='#333'>{html.escape(caption)}</text>"
    )
    parts.append("</svg>")
    svg_path.parent.mkdir(parents=True, exist_ok=True)
    svg_path.write_text("\n".join(parts))
    return ordered, arc_specs, loop_specs


def _orient_fragment(mol: Chem.Mol, ep: int, face: float) -> list[tuple[float, float]]:
    """Place the endpoint at the origin and the rest of the fragment toward face (+1 right, -1 left).

    Coordinates are recomputed on a copy. The circle drawing overwrites the
    conformer with pixel positions, which are the wrong scale for a new layout.
    """
    copy = Chem.Mol(mol)
    copy.RemoveAllConformers()
    AllChem.Compute2DCoords(copy)
    if copy.GetNumConformers() == 0 and mol.GetNumConformers():
        copy = mol
    conf = copy.GetConformer()
    origin = conf.GetAtomPosition(ep)
    pts = []
    for i in range(mol.GetNumAtoms()):
        p = conf.GetAtomPosition(i)
        pts.append((p.x - origin.x, p.y - origin.y))
    others = [p for i, p in enumerate(pts) if i != ep]
    if not others:
        return pts
    cx = sum(p[0] for p in others) / len(others)
    cy = sum(p[1] for p in others) / len(others)
    ang = math.atan2(cy, cx)
    target = 0.0 if face > 0 else math.pi
    ca, sa = math.cos(target - ang), math.sin(target - ang)
    return [(x * ca - y * sa, x * sa + y * ca) for x, y in pts]


def _copy_fragment(rw: Chem.RWMol, mol: Chem.Mol) -> int:
    offset = rw.GetNumAtoms()
    for atom in mol.GetAtoms():
        na = Chem.Atom(atom.GetAtomicNum())
        na.SetIsAromatic(atom.GetIsAromatic())
        na.SetFormalCharge(atom.GetFormalCharge())
        idx = rw.AddAtom(na)
        if atom.HasProp("atomLabel"):
            rw.GetAtomWithIdx(idx).SetProp("atomLabel", atom.GetProp("atomLabel"))
    for bond in mol.GetBonds():
        b = bond.GetBeginAtomIdx() + offset
        e = bond.GetEndAtomIdx() + offset
        rw.AddBond(b, e, bond.GetBondType())
        rw.GetBondBetweenAtoms(b, e).SetIsAromatic(bond.GetIsAromatic())
    return offset


def joined_svg(mol_a, ep_a, mol_b, ep_b, kind: str,
               label_a: str, label_b: str) -> str:
    """Draw the two endpoint cartoons linked by the bond the cutting rule specifies."""
    rw = Chem.RWMol()
    _copy_fragment(rw, mol_a)
    off = _copy_fragment(rw, mol_b)
    pts_a = _orient_fragment(mol_a, ep_a, face=-1)
    pts_b = _orient_fragment(mol_b, ep_b, face=+1)
    begin, end = ep_a, off + ep_b
    if kind == "hapto":
        if label_a == "M" and label_b != "M":
            begin, end = off + ep_b, ep_a
        elif label_b == "M" and label_a != "M":
            begin, end = ep_a, off + ep_b
    rw.AddBond(begin, end, KIND_BOND[kind])
    bond_idx = rw.GetNumBonds() - 1
    # Keep each cartoon's layout and put a normal bond length between the endpoints.
    gap = 1.5
    conf = Chem.Conformer(rw.GetNumAtoms())
    for i, (x, y) in enumerate(pts_a):
        conf.SetAtomPosition(i, (x, y, 0.0))
    for i, (x, y) in enumerate(pts_b):
        conf.SetAtomPosition(off + i, (x + gap, y, 0.0))
    rw.AddConformer(conf, assignId=True)
    mol = rw.GetMol()

    drawer = rdMolDraw2D.MolDraw2DSVG(480, 220)
    opts = drawer.drawOptions()
    opts.clearBackground = False
    opts.bondLineWidth = 1.6
    opts.fixedBondLength = 32
    opts.padding = 0.06
    opts.fixedFontSize = 16
    opts.maxFontSize = 18
    opts.minFontSize = 12
    opts.additionalAtomLabelPadding = 0.08
    opts.highlightBondWidthMultiplier = 8
    font = "/System/Library/Fonts/Supplemental/Times New Roman.ttf"
    if Path(font).exists():
        opts.fontFile = font
    drawer.DrawMolecule(
        mol,
        highlightAtoms=[],
        highlightBonds=[bond_idx],
        highlightBondColors={bond_idx: (0.78, 0.08, 0.10)},
    )
    drawer.FinishDrawing()
    svg = drawer.GetDrawingText()
    svg = re.sub(r"<\?xml[^>]*\?>", "", svg)
    svg = re.sub(r"<rect[^>]*/>", "", svg)
    return re.sub(r">\s+<", "><", svg).strip()


def product_cards(endpoints, pair_kinds) -> dict[str, str]:
    by_i = {ep["i"]: ep for ep in endpoints}
    cards = {}
    for (a, b), counter in pair_kinds.items():
        ea, eb = by_i[a], by_i[b]
        kind = primary_kind(counter)
        try:
            drawing = joined_svg(
                ea["mol"], ea["ep"], eb["mol"], eb["ep"], kind,
                ea["label"], eb["label"],
            )
        except Exception:
            drawing = ""
        if a == b:
            title = f"{ea['label']} with itself"
        else:
            title = f"{ea['label']} with {eb['label']}"
        body = (
            f"<p class='cap'>{html.escape(title)}</p>"
            f"<p class='sub'>{html.escape(kind_sentence(counter))}</p>"
        )
        if drawing:
            body += drawing
        else:
            body += "<p class='sub'>This connection could not be drawn.</p>"
        cards[f"{a}-{b}"] = body
    return cards


def write_html(svg_text: str, arc_specs, loop_specs, cards: dict[str, str],
               html_path: Path) -> None:
    hits = ["<g id='hits'>"]
    for spec in arc_specs:
        hits.append(
            f"<path class='arc-hit' data-key='{spec['key']}' d='{spec['d']}'/>"
        )
    for spec in loop_specs:
        hits.append(
            f"<circle class='loop-hit' data-key='{spec['key']}' "
            f"cx='{spec['cx']:.1f}' cy='{spec['cy']:.1f}' r='{spec['r']:.1f}'/>"
        )
    hits.append("</g>")
    page_svg = svg_text.replace(
        "<g id='structures'>",
        "<g id='structures' pointer-events='none'>",
        1,
    ).replace(
        "<g id='labels'",
        "<g id='labels' pointer-events='none'",
        1,
    ).replace("</svg>", "\n" + "\n".join(hits) + "\n</svg>", 1)
    # Drop the fixed pixel size so the figure fills the window.
    page_svg = re.sub(r"\swidth='11200'\sheight='11200'", "", page_svg, count=1)
    payload = json.dumps(cards, ensure_ascii=True).replace("<", "\\u003c")
    page = f"""<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>Endpoint compatibility</title>
<style>
  html, body {{
    margin: 0;
    height: 100%;
    background: #f3f2ef;
    overflow: hidden;
    font-family: Times, "Times New Roman", serif;
  }}
  #stage {{
    width: 100%;
    height: 100%;
    cursor: grab;
    touch-action: none;
  }}
  #stage.drag {{ cursor: grabbing; }}
  #stage svg {{ width: 100%; height: 100%; display: block; background: white; }}
  .arc-hit, .loop-hit {{
    fill: none;
    stroke: transparent;
    stroke-width: 12px;
    stroke-linecap: round;
    pointer-events: stroke;
    vector-effect: non-scaling-stroke;
    cursor: pointer;
  }}
  .loop-hit {{ fill: transparent; pointer-events: all; }}
  .arc-hit:hover, .loop-hit:hover {{
    stroke: #c81e1e;
    stroke-width: 3.5px;
  }}
  #card {{
    position: fixed;
    display: none;
    pointer-events: none;
    background: #fff;
    border: 1px solid #d9d4cc;
    border-radius: 10px;
    box-shadow: 0 10px 32px rgba(40, 30, 20, 0.18);
    padding: 10px 14px 8px;
    z-index: 5;
    max-width: 520px;
  }}
  #card .cap {{
    margin: 0;
    font-size: 17px;
    color: #1c1c1c;
  }}
  #card .sub {{
    margin: 2px 0 4px;
    font-size: 13px;
    color: #5c564e;
  }}
  #card svg {{ width: 480px; height: 210px; display: block; }}
  #tools {{
    position: fixed;
    top: 14px;
    left: 14px;
    display: flex;
    gap: 6px;
    z-index: 4;
  }}
  #tools button {{
    font: 15px/1 Times, "Times New Roman", serif;
    background: white;
    border: 1px solid #d0cbc3;
    border-radius: 6px;
    padding: 7px 11px;
    cursor: pointer;
    color: #222;
  }}
  #tools button:hover {{ background: #faf8f5; }}
  #hud {{
    position: fixed;
    left: 14px;
    bottom: 12px;
    color: #5c564e;
    font-size: 13px;
    pointer-events: none;
  }}
</style>
</head>
<body>
<div id="tools">
  <button id="zin" type="button" title="Zoom in">+</button>
  <button id="zout" type="button" title="Zoom out">&minus;</button>
  <button id="zreset" type="button" title="Reset view">Reset</button>
</div>
<div id="stage">
{page_svg}
</div>
<div id="card"></div>
<p id="hud">Scroll to zoom, drag to pan, hover a curve to see the bond it forms.</p>
<script id="products" type="application/json">{payload}</script>
<script>
const stage = document.getElementById("stage");
const svg = stage.querySelector("svg");
const card = document.getElementById("card");
const products = JSON.parse(document.getElementById("products").textContent);
const full = {{x: 0, y: 0, w: 11200, h: 11200}};
const vb = {{...full}};
const minW = 280;
function apply() {{
  svg.setAttribute("viewBox", vb.x + " " + vb.y + " " + vb.w + " " + vb.h);
}}
function zoomAt(px, py, factor) {{
  const nw = Math.min(full.w, Math.max(minW, vb.w * factor));
  const nh = nw;
  const used = nw / vb.w;
  vb.x += (vb.w - vb.w * used) * px;
  vb.y += (vb.h - vb.h * used) * py;
  vb.w = nw;
  vb.h = nh;
  if (vb.w >= full.w - 0.5) {{
    vb.x = full.x;
    vb.y = full.y;
    vb.w = full.w;
    vb.h = full.h;
  }}
  apply();
}}
stage.addEventListener("wheel", (e) => {{
  e.preventDefault();
  const rect = svg.getBoundingClientRect();
  const px = (e.clientX - rect.left) / rect.width;
  const py = (e.clientY - rect.top) / rect.height;
  const factor = Math.min(1.35, Math.max(0.74, Math.exp(e.deltaY * 0.0016)));
  zoomAt(px, py, factor);
}}, {{passive: false}});
document.getElementById("zin").addEventListener("click", () => zoomAt(0.5, 0.5, 0.8));
document.getElementById("zout").addEventListener("click", () => zoomAt(0.5, 0.5, 1.25));
document.getElementById("zreset").addEventListener("click", () => {{
  Object.assign(vb, full);
  apply();
}});
let drag = null;
stage.addEventListener("pointerdown", (e) => {{
  if (e.button !== 0) return;
  drag = {{x: e.clientX, y: e.clientY, ox: vb.x, oy: vb.y, moved: false}};
  stage.classList.add("drag");
  stage.setPointerCapture(e.pointerId);
}});
stage.addEventListener("pointermove", (e) => {{
  if (!drag) return;
  const rect = svg.getBoundingClientRect();
  const dx = e.clientX - drag.x;
  const dy = e.clientY - drag.y;
  if (Math.abs(dx) + Math.abs(dy) > 3) drag.moved = true;
  vb.x = drag.ox - dx * vb.w / rect.width;
  vb.y = drag.oy - dy * vb.h / rect.height;
  apply();
  if (drag.moved) card.style.display = "none";
}});
function endDrag() {{
  drag = null;
  stage.classList.remove("drag");
}}
stage.addEventListener("pointerup", endDrag);
stage.addEventListener("pointercancel", endDrag);
function placeCard(e) {{
  const pad = 14;
  let x = e.clientX + 18;
  let y = e.clientY + 18;
  const w = card.offsetWidth;
  const h = card.offsetHeight;
  if (x + w > window.innerWidth - pad) x = e.clientX - w - 18;
  if (y + h > window.innerHeight - pad) y = e.clientY - h - 18;
  if (x < pad) x = pad;
  if (y < pad) y = pad;
  card.style.left = x + "px";
  card.style.top = y + "px";
}}
stage.querySelectorAll(".arc-hit, .loop-hit").forEach((el) => {{
  el.addEventListener("pointerenter", (e) => {{
    if (drag && drag.moved) return;
    const html = products[el.dataset.key];
    if (!html) return;
    card.innerHTML = html;
    card.style.display = "block";
    placeCard(e);
  }});
  el.addEventListener("pointermove", (e) => {{
    if (card.style.display !== "block") return;
    placeCard(e);
  }});
  el.addEventListener("pointerleave", () => {{
    card.style.display = "none";
  }});
}});
</script>
</body>
</html>
"""
    html_path.parent.mkdir(parents=True, exist_ok=True)
    html_path.write_text(page)
    print("html", html_path, "bytes", html_path.stat().st_size)


def parse_args(argv=None):
    cwd = Path.cwd()
    parser = argparse.ArgumentParser(
        description="Draw the compatibility between cutting-rule endpoints."
    )
    parser.add_argument(
        "-c", "--cutting-rules", type=Path, default=RULES,
        help="cutting-rules file (default: %(default)s)",
    )
    parser.add_argument(
        "-m", "--compatibility-matrix", type=Path, default=MATRIX,
        help="compatibility matrix (default: %(default)s)",
    )
    parser.add_argument(
        "--svg", type=Path, default=cwd / OUT_SVG_NAME,
        help="static figure (default: %(default)s)",
    )
    parser.add_argument(
        "--html", type=Path, default=cwd / OUT_HTML_NAME,
        help="interactive page (default: %(default)s)",
    )
    return parser.parse_args(argv)


def main(argv=None):
    args = parse_args(argv)
    for path, label in (
        (args.cutting_rules, "cutting rules"),
        (args.compatibility_matrix, "compatibility matrix"),
    ):
        if not path.is_file():
            raise SystemExit(f"error: {label} not found: {path}")
    endpoints, edges, loops, pair_kinds = build(
        args.cutting_rules, args.compatibility_matrix)

    print(f"endpoints {len(endpoints)}")
    print(f"edges {len(edges)}")
    print(f"self {sorted(ep['label'] for ep in endpoints if ep['loop'])}")
    kind_tally = Counter(primary_kind(c) for c in pair_kinds.values())
    multi = sum(1 for c in pair_kinds.values() if len(c) > 1)
    print(f"bond kinds {dict(kind_tally)}  mixed {multi}")
    ordered, arcs, loop_specs = compose(endpoints, edges, args.svg)
    print("svg", args.svg, "bytes", args.svg.stat().st_size)
    cards = product_cards(endpoints, pair_kinds)
    missing = [s["key"] for s in arcs + loop_specs if s["key"] not in cards]
    print(f"products {len(cards)} missing {missing[:8]}")
    write_html(args.svg.read_text(), arcs, loop_specs, cards, args.html)
    for ep in ordered:
        smi = ""
        try:
            smi = Chem.MolToSmiles(ep["mol"])
        except Exception:
            smi = "?"
        flag = " LOOP" if ep["loop"] else ""
        print(f"{ep['label']:28s} atoms={ep['mol'].GetNumAtoms():2d} {smi}{flag}")


if __name__ == "__main__":
    main()
