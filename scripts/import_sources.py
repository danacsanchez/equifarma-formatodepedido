#!/usr/bin/env python3
"""Import the supplied customer workbook and catalog PDF into local JSON.

The XLSX parser uses Python's standard library so credentials and source
workbooks are never rewritten. The PDF needs PyMuPDF for table coordinates.
The generated runtime data is intentionally kept out of version control.
"""

from __future__ import annotations

import argparse
import json
import re
import unicodedata
import zipfile
from collections import Counter
from pathlib import Path
from typing import Any
from xml.etree import ElementTree as ET

NS = {
    "m": "http://schemas.openxmlformats.org/spreadsheetml/2006/main",
    "r": "http://schemas.openxmlformats.org/officeDocument/2006/relationships",
    "p": "http://schemas.openxmlformats.org/package/2006/relationships",
}


def clean(value: Any) -> str:
    return re.sub(r"\s+", " ", str(value or "")).strip()


def search_key(value: str) -> str:
    normalized = unicodedata.normalize("NFKD", value)
    return "".join(ch for ch in normalized if not unicodedata.combining(ch)).upper()


def xlsx_sheets(path: Path) -> dict[str, list[dict[str, str]]]:
    with zipfile.ZipFile(path) as book:
        workbook = ET.fromstring(book.read("xl/workbook.xml"))
        relationships = ET.fromstring(book.read("xl/_rels/workbook.xml.rels"))
        targets = {rel.attrib["Id"]: rel.attrib["Target"] for rel in relationships}
        shared: list[str] = []
        if "xl/sharedStrings.xml" in book.namelist():
            strings = ET.fromstring(book.read("xl/sharedStrings.xml"))
            shared = [
                "".join(node.text or "" for node in item.findall(".//m:t", NS))
                for item in strings.findall("m:si", NS)
            ]

        result: dict[str, list[dict[str, str]]] = {}
        for sheet in workbook.findall("m:sheets/m:sheet", NS):
            name = sheet.attrib["name"]
            target = targets[sheet.attrib[f"{{{NS['r']}}}id"]]
            target = target.lstrip("/")
            if not target.startswith("xl/"):
                target = "xl/" + target
            xml = ET.fromstring(book.read(target))
            rows: list[dict[str, str]] = []
            for row in xml.findall(".//m:sheetData/m:row", NS):
                values: dict[str, str] = {}
                for cell in row.findall("m:c", NS):
                    column = re.sub(r"\d+$", "", cell.attrib["r"])
                    cell_type = cell.attrib.get("t")
                    if cell_type == "inlineStr":
                        value = "".join(
                            node.text or "" for node in cell.findall(".//m:t", NS)
                        )
                    else:
                        value_node = cell.find("m:v", NS)
                        value = value_node.text if value_node is not None else ""
                        if cell_type == "s" and value:
                            value = shared[int(value)]
                    values[column] = clean(value)
                rows.append(values)
            result[name] = rows
        return result


def import_agents_and_clients(workbook_path: Path) -> tuple[list[dict], list[dict], dict]:
    sheets = xlsx_sheets(workbook_path)
    if "CLIENTES" not in sheets or "AGENTES" not in sheets:
        raise ValueError("El Excel debe contener las hojas CLIENTES y AGENTES.")

    agent_rows = sheets["AGENTES"]
    if not agent_rows:
        raise ValueError("La hoja AGENTES está vacía.")
    agent_headers = {search_key(v): col for col, v in agent_rows[0].items() if v}
    code_col = agent_headers.get("NO.") or agent_headers.get("NO")
    name_col = agent_headers.get("AGENTE")
    branch_col = agent_headers.get("SUCURSAL")
    if not code_col or not name_col:
        raise ValueError("No se encontraron las columnas NO. y AGENTE en AGENTES.")

    agents: list[dict] = []
    for row_number, row in enumerate(agent_rows[1:], start=2):
        code = clean(row.get(code_col))
        name = clean(row.get(name_col))
        if not code or not name:
            continue
        agents.append(
            {
                "code": code,
                "name": name,
                "branch": clean(row.get(branch_col)) if branch_col else "",
                "sourceRow": row_number,
                "unclassified": search_key(name) == "POR CLASIFICAR" or code == "99999",
            }
        )

    client_rows = sheets["CLIENTES"]
    client_headers = {search_key(v): col for col, v in client_rows[0].items() if v}
    id_col = client_headers.get("CVE")
    name_col = client_headers.get("NOMBRE")
    rfc_col = client_headers.get("RFC")
    client_agent_col = client_headers.get("AGENTE") or client_headers.get("AGENTES")
    if not all((id_col, name_col, client_agent_col)):
        raise ValueError("Faltan CVE, NOMBRE o AGENTE en la hoja CLIENTES.")

    agent_codes = {agent["code"] for agent in agents}
    clients: list[dict] = []
    duplicate_ids = 0
    seen_ids: set[str] = set()
    missing_assignment = 0
    unmatched_codes: Counter[str] = Counter()
    for row_number, row in enumerate(client_rows[1:], start=2):
        client_id = clean(row.get(id_col))
        name = clean(row.get(name_col))
        if not client_id and not name:
            continue
        if not client_id or not name:
            continue
        if client_id in seen_ids:
            duplicate_ids += 1
            continue
        seen_ids.add(client_id)
        agent_code = clean(row.get(client_agent_col))
        if not agent_code:
            missing_assignment += 1
        elif agent_code not in agent_codes:
            unmatched_codes[agent_code] += 1
        clients.append(
            {
                "id": client_id,
                "name": name,
                "rfc": clean(row.get(rfc_col)) if rfc_col else "",
                "agentCode": agent_code,
                "searchKey": search_key(f"{client_id} {name} {row.get(rfc_col, '')}"),
                "sourceRow": row_number,
            }
        )

    summary = {
        "workbook": workbook_path.name,
        "clientRowsImported": len(clients),
        "clientDuplicateIdsSkipped": duplicate_ids,
        "clientMissingAssignment": missing_assignment,
        "unmatchedAgentCodes": dict(unmatched_codes),
        "agentRowsImported": len(agents),
        "salesAgentCountExcludingManagerAndUnclassified": max(
            0, sum(not a["unclassified"] for a in agents) - 1
        ),
        "credentialColumnsIgnored": True,
    }
    return agents, clients, summary


def parse_price(value: str) -> str | None:
    value = clean(value).replace("$", "").replace(",", "")
    if not value or re.search(r"[A-Za-z]", value):
        return None
    match = re.search(r"(?<!\d)(\d+(?:\.\d{1,4})?)(?!\d)", value)
    return match.group(1) if match else None


def extract_catalog(pdf_path: Path) -> tuple[list[dict], dict]:
    try:
        import fitz  # type: ignore
    except ImportError as exc:
        raise RuntimeError("Falta PyMuPDF; instala las dependencias indicadas en requirements.txt.") from exc

    document = fitz.open(pdf_path)
    products: list[dict] = []
    skipped: Counter[str] = Counter()
    for page_number, page in enumerate(document, start=1):
        words = page.get_text("words")
        code_words = []
        for word in words:
            x0, y0, x1, y1, text = word[:5]
            text = clean(text)
            # The product code column ends before x=79; descriptions start at
            # x≈79.9, so keep a narrow gap to avoid treating product names as
            # barcodes when the first word is uppercase.
            if x0 >= 78.5 or y0 < 60 or search_key(text) in {"C.B", "C.B."}:
                continue
            if re.fullmatch(r"[A-Za-z0-9][A-Za-z0-9./-]{4,}", text):
                code_words.append((float(x0), float(y0), float(y1), text))

        seen_page_codes: Counter[str] = Counter()
        for x_code, y0, y1, code in code_words:
            y_mid = (y0 + y1) / 2
            row_words = [
                word
                for word in words
                if abs(((float(word[1]) + float(word[3])) / 2) - y_mid) < 2.0
            ]
            row_words.sort(key=lambda word: float(word[0]))

            def column_text(left: float, right: float) -> str:
                return clean(
                    " ".join(
                        clean(word[4])
                        for word in row_words
                        if left <= float(word[0]) < right
                    )
                )

            description = column_text(79, 360)
            brand = column_text(360, 423)
            reference = column_text(423, 489)
            price_text = column_text(546, 612)
            if not description:
                skipped["no_description"] += 1
                continue
            seen_page_codes[code] += 1
            products.append(
                {
                    "sourceId": f"{page_number}:{y_mid:.1f}:{seen_page_codes[code]}",
                    "barcode": code,
                    "description": description,
                    "brand": brand,
                    "reference": reference,
                    "priceList": parse_price(price_text),
                    "taxType": None,
                    "sourcePage": page_number,
                    "searchKey": search_key(f"{code} {description} {brand} {reference}"),
                }
            )

    barcode_counts = Counter(item["barcode"] for item in products)
    summary = {
        "pdf": pdf_path.name,
        "pdfPages": len(document),
        "catalogRowsImported": len(products),
        "duplicateBarcodes": sum(count - 1 for count in barcode_counts.values() if count > 1),
        "rowsSkipped": dict(skipped),
        "taxClassificationImported": False,
        "priceSourceColumn": "P. L. / P. LISTA, extracted from the final price column",
    }
    return products, summary


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--root", type=Path, default=Path(__file__).resolve().parents[1])
    parser.add_argument("--output", type=Path, default=None)
    args = parser.parse_args()
    root = args.root.resolve()
    output = (args.output or root / "runtime-data" / "seed.json").resolve()
    workbook_path = root / "EQUIFARMA.xlsx"
    pdf_path = root / "CATALOGO EQUIFARMA_2026_101126_PL.pdf"
    for required in (workbook_path, pdf_path):
        if not required.exists():
            raise FileNotFoundError(f"No se encontró la fuente requerida: {required.name}")

    agents, clients, workbook_summary = import_agents_and_clients(workbook_path)
    products, catalog_summary = extract_catalog(pdf_path)
    output.parent.mkdir(parents=True, exist_ok=True)
    payload = {
        "agents": agents,
        "clients": clients,
        "catalog": products,
        "importReport": {**workbook_summary, **catalog_summary},
    }
    output.write_text(json.dumps(payload, ensure_ascii=False), encoding="utf-8")
    print(json.dumps(payload["importReport"], ensure_ascii=False, indent=2))
    print(f"Datos locales generados en {output.relative_to(root) if output.is_relative_to(root) else output}")


if __name__ == "__main__":
    main()
