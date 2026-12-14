# Compatibility-map display

`make_endpoint_compatibility.py` draws the compatibility between cutting-rule endpoints.

An endpoint is one unique one-sided SMARTS from the active cutting rules (`CTR` lines). APClasses that share that SMARTS are the same endpoint: the compatibility matrix does not distinguish, for example, an amine nitrogen from a sulfonamide nitrogen when both are defined by the same SMARTS. Each endpoint is placed evenly around a circle, with a 2D drawing and a label. An arc joins two endpoints when any APClass of one is compatible with any APClass of the other. A self-compatible endpoint is drawn as a loop.

The script writes two files:

- `endpoint_compatibility.svg`, the static figure.
- `endpoint_compatibility.html`, the same figure in a page that can be zoomed and panned. Hovering a curve or a loop shows the two endpoints joined by the bond taken from the cutting rule. The new bond is highlighted. When more than one bond order is allowed, the most common one is drawn and the others are named.

## Usage

RDKit is required. With no arguments the script reads the defualt cutting rules and compatibility matrix shipped with the code.

```bash
python contrib/cpmap_display/make_endpoint_compatibility.py
```

Each path can be overridden:

```bash
python contrib/cpmap_display/make_endpoint_compatibility.py \
  --cutting-rules /path/to/cutting_rules \
  --compatibility-matrix /path/to/compatibility_matrix \
  --svg /path/to/figure.svg \
  --html /path/to/page.html
```

Then open the HTML file in a browser. Scroll to zoom, drag to pan, and use the **+**, **−**, and **Reset** buttons. Hover a curve to see the bond it forms.
