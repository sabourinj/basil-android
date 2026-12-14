"""
Rebuilds app/src/main/assets/plu_codes.tsv, the produce Basil offers on the Scan screen,
from the International Federation for Produce Standards (IFPS) PLU list: the same export
as "Export all" on https://www.ifpsglobal.com/plu-codes-search.

    python tools/update_plu_codes.py            # downloads the current list
    python tools/update_plu_codes.py plu.csv    # or uses an export saved earlier

Retailer-assigned codes (3170-3270, 4460-4469, and the ones set aside under each kind of
produce) are left out: they mean something different in every store.
"""
import csv
import io
import pathlib
import sys
import urllib.request

EXPORT_URL = "https://server-ifps.accurateig.com/plucodes/export?action=export_csv&language=EN"
ASSET = pathlib.Path(__file__).resolve().parent.parent / "app/src/main/assets/plu_codes.tsv"


def read_export() -> str:
    if len(sys.argv) > 1:
        return pathlib.Path(sys.argv[1]).read_text(encoding="utf-8-sig")
    request = urllib.request.Request(EXPORT_URL, headers={"User-Agent": "Basil PLU list update"})
    with urllib.request.urlopen(request, timeout=120) as response:
        return response.read().decode("utf-8-sig")


def clean(text: str) -> str:
    # One line per code: tabs and newlines inside a field become spaces. The export has
    # lost an accented letter or two along the way.
    text = (text or "").replace("MADRO�A", "MADROÑA").replace("�", "")
    return " ".join(text.split())


def main() -> None:
    rows = list(csv.DictReader(io.StringIO(read_export())))
    kept = []
    for row in rows:
        code = clean(row["Plu"])
        if not (code.isdigit() and len(code) == 4):
            continue
        if row.get("Status", "Approved") != "Approved" or clean(row.get("Deleted_at", "")):
            continue
        if row["Category"] == "Retailer Assigned Numbers" or row["Commodity"].startswith("FOR USE WITH ALL"):
            continue
        # Codes IFPS sets aside for each store to use as it likes ("Almonds, Retailer Assigned")
        if "retailer assigned" in row["Variety"].lower():
            continue
        size = clean(row["Size"])
        if size.lower() == "all sizes":
            size = ""
        kept.append((code, clean(row["Category"]), clean(row["Commodity"]), clean(row["Variety"]), size, clean(row["Aka"])))
    kept.sort()
    ASSET.parent.mkdir(parents=True, exist_ok=True)
    with ASSET.open("w", encoding="utf-8", newline="\n") as out:
        out.write("# IFPS PLU codes (ifpsglobal.com): code, category, commodity, variety, size, also known as\n")
        for fields in kept:
            out.write("\t".join(fields) + "\n")
    print(f"{len(kept)} codes of {len(rows)} written to {ASSET}")


if __name__ == "__main__":
    main()
