"""Regenera el catálogo declarativo del INEI a partir de su capa DISTRITO.

Fuente: https://ide.inei.gob.pe/ (Descarga de capas cartográficas, Distrital 2023).
Archivo: https://ide.inei.gob.pe/files/Distrito.rar
SHA-256 del RAR: ae22428029000d801b3d68afd0914ba94ca40a789a9b56231f6131a75abb9654
Metadato de la capa: 2026-03-06T16:55:35.154Z.

Verifica el SHA-256, extrae DISTRITO.gpkg y ejecuta desde la raíz del repositorio móvil:
  python scripts/generate-ubigeo.py ruta/al/DISTRITO.gpkg
"""

import json
import re
import sqlite3
import sys
from contextlib import closing
from pathlib import Path


def catalogue(source):
    with closing(sqlite3.connect(f"{source.resolve().as_uri()}?mode=ro", uri=True)) as db:
        rows = db.execute(
            "SELECT ubigeo, nombdep, nombprov, nombdist FROM DISTRITO ORDER BY ubigeo"
        ).fetchall()
    departments = {}
    provinces = {}
    district_codes = set()
    for code, department_name, province_name, district_name in rows:
        if (not isinstance(code, str) or not re.fullmatch(r"[0-9]{6}", code)
                or code in district_codes
                or not all(isinstance(name, str) and name.strip()
                           for name in (department_name, province_name, district_name))):
            raise ValueError(f"Atributos distritales inválidos para el código {code!r}")
        district_codes.add(code)

        department_code, province_code = code[:2], code[:4]
        if department_code not in departments:
            departments[department_code] = {
                "code": department_code, "name": department_name, "provinces": [],
            }
        department = departments[department_code]
        if province_code not in provinces:
            provinces[province_code] = {"code": province_code, "name": province_name, "districts": []}
            department["provinces"].append(provinces[province_code])
        province = provinces[province_code]
        if department["name"] != department_name or province["name"] != province_name:
            raise ValueError(f"Nombres territoriales inconsistentes para el código {code!r}")
        province["districts"].append({"code": code, "name": district_name})

    if (len(departments), len(provinces), len(district_codes)) != (25, 196, 1890):
        raise ValueError("La cobertura difiere del catálogo fijado del INEI")
    return list(departments.values())


if __name__ == "__main__":
    target = Path(__file__).resolve().parents[1] / "composeApp" / "src" / "commonMain" / "composeResources" / "files" / "peru_ubigeo.json"
    departments = catalogue(Path(sys.argv[1]))
    with target.open("w", encoding="utf-8", newline="\n") as out:
        out.write("[\n")
        out.write(",\n".join(json.dumps(row, ensure_ascii=False, separators=(",", ":")) for row in departments))
        out.write("\n]\n")
