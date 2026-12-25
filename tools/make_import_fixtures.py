"""Create small CSV / XLSX files for manual import checks.

Usage: py -3 tools/make_import_fixtures.py <output_dir>
The XLSX is deliberately minimal but uses real sharedStrings and numeric
Excel time fractions so the same code paths as a normal spreadsheet are hit.
"""
from pathlib import Path
import sys
import zipfile


def escaped(text: str) -> str:
    return (text.replace("&", "&amp;").replace("<", "&lt;")
                .replace(">", "&gt;").replace('"', "&quot;"))


def main() -> None:
    out = Path(sys.argv[1] if len(sys.argv) > 1 else "import-fixtures")
    out.mkdir(parents=True, exist_ok=True)

    csv_text = (
        "星期,开始时间,结束时间,任务,完成标准\r\n"
        "周一至周六,08:00,08:40,CSV 数学,完成 10 题\r\n"
        "周日,09:00,10:00,CSV 周复盘,\r\n"
    )
    (out / "csv-test.csv").write_text(csv_text, encoding="utf-8-sig")

    shared = [
        "星期", "开始时间", "结束时间", "任务", "完成标准",
        "周一至周六", "Excel晚自习", "完成 1 节",
        "每天", "22:30", "Excel睡觉提醒",
    ]
    sst = (
        '<sst xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" '
        f'count="{len(shared)}" uniqueCount="{len(shared)}">'
        + "".join(f"<si><t>{escaped(s)}</t></si>" for s in shared)
        + "</sst>"
    )

    def sc(index: int) -> str:
        return f'<c t="s"><v>{index}</v></c>'

    sheet_rows = (
        "<row r=\"1\">" + sc(0) + sc(1) + sc(2) + sc(3) + sc(4) + "</row>"
        "<row r=\"2\">" + sc(5) + "<c><v>0.7916666667</v></c><c><v>0.8333333333</v></c>"
        + sc(6) + sc(7) + "</row>"
        "<row r=\"3\">" + sc(8) + sc(9) + '<c t="s"><v>10</v></c>' + "</row>"
    )
    sheet = (
        '<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">'
        f"<sheetData>{sheet_rows}</sheetData></worksheet>"
    )
    workbook = (
        '<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" '
        'xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">'
        '<sheets><sheet name="Sheet1" sheetId="1" r:id="rId1"/></sheets></workbook>'
    )
    wb_rels = (
        '<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">'
        '<Relationship Id="rId1" '
        'Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" '
        'Target="worksheets/sheet1.xml"/></Relationships>'
    )

    with zipfile.ZipFile(out / "xlsx-test.xlsx", "w", zipfile.ZIP_DEFLATED) as archive:
        archive.writestr("xl/sharedStrings.xml", sst)
        archive.writestr("xl/worksheets/sheet1.xml", sheet)
        archive.writestr("xl/workbook.xml", workbook)
        archive.writestr("xl/_rels/workbook.xml.rels", wb_rels)
    print(out)


if __name__ == "__main__":
    main()
