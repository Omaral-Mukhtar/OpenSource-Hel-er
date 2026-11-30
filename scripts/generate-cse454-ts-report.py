#!/usr/bin/env python3
"""Generate the editable TypeScript-based CSE454 test report."""

from __future__ import annotations

import argparse
import re
import subprocess
from pathlib import Path

from docx import Document
from docx.enum.text import WD_ALIGN_PARAGRAPH
from docx.oxml import OxmlElement
from docx.oxml.ns import qn
from docx.shared import Inches, Pt, RGBColor

ROOT = Path(__file__).resolve().parents[1]
DOCS = ROOT / "docs"
OUT_DOCX = DOCS / "CSE454_Test_Report_TypeScript_Final.docx"
OUT_PDF = DOCS / "CSE454_Test_Report_TypeScript_Final.pdf"
REPO_URL = "https://github.com/Slim-Hady/OpenPath"
BRANCH = "qa/cse454-report-ci"
CI_RUNS = [
    (
        "Slim-Hady/OpenPath",
        "run #3",
        "9fca1de",
        "https://github.com/Slim-Hady/OpenPath/actions/runs/46537232928",
        ROOT / "screenshots" / "27-github-actions-typescript-success.png",
    ),
    (
        "Omaral-Mukhtar/OpenSource-Hel-er",
        "run #34",
        "2b7f31c",
        "https://github.com/Omaral-Mukhtar/OpenSource-Hel-er/actions/runs/46537266953",
        ROOT / "screenshots" / "28-github-actions-omar-main-success.png",
    ),
]
JEST_SCREENSHOTS = [
    (
        "23-jest-coverage-overview.png",
        "Jest/Istanbul overall API coverage: 15.52% lines and 12.96% branches.",
    ),
    (
        "24-jest-coverage-github.png",
        "Jest/Istanbul GitHub prerequisites module: 100% line and 87.5% branch coverage.",
    ),
    (
        "25-jest-coverage-ai.png",
        "Jest/Istanbul AI module coverage summary, including the guardrail service.",
    ),
    (
        "26-jest-coverage-selection.png",
        "Jest/Istanbul SelectionService module coverage: 36% lines and 48.14% branches.",
    ),
]
NAVY = "243B53"
BLUE = "D9E2EC"
LIGHT = "F0F4F8"
GREY = "52606D"
GREEN = "E3F9E5"
WHITE = "FFFFFF"

CASES = [
    {
        "id": "TC-01",
        "title": "Verify account linking requires a verified email",
        "fr": "FR-1.1–1.11; US-1.1–1.5",
        "file": "apps/api/src/auth/auth.service.spec.ts",
        "description": "Check the account-linking rule for provider email claims.",
        "input": "Verified email at the top level, verified email in user metadata, false, or missing verification.",
        "expected": "Link only when the provider marks the email as verified.",
        "actual": "The true claims were accepted; false or absent verification was rejected.",
        "priority": "High",
        "steps": [
            ("Provide verified provider claims.", "Linking is allowed.", "The helper returned true for both supported verified claim shapes."),
            ("Provide false or missing verification.", "Linking is denied.", "The helper returned false."),
        ],
    },
    {
        "id": "TC-02",
        "title": "Protect encrypted GitHub tokens",
        "fr": "FR-1; NFR-3.4; US-1.1–1.5",
        "file": "apps/api/src/infra/encryption.service.spec.ts",
        "description": "Check token encryption round-trip and tamper rejection.",
        "input": "A test token and a modified encrypted payload.",
        "expected": "Encrypted output does not expose plaintext, decrypt restores the token, and tampering is rejected.",
        "actual": "Both encryption tests passed.",
        "priority": "High",
        "steps": [
            ("Encrypt and decrypt the test token.", "The value is recoverable and not present in the encrypted string.", "The round-trip and plaintext checks passed."),
            ("Modify the encrypted payload.", "Decryption throws rather than returning corrupted data.", "The tampered payload was rejected."),
        ],
    },
    {
        "id": "TC-03",
        "title": "Calculate developer profile completeness",
        "fr": "FR-2.1–2.9; US-2.1–2.3",
        "file": "apps/api/src/modules/profile/profile.service.spec.ts",
        "description": "Check profile completeness for incomplete and complete profiles.",
        "input": "A profile missing its experience level and a profile with all scored fields.",
        "expected": "The incomplete profile scores 30; the complete profile scores 100.",
        "actual": "Both expected completeness scores were returned.",
        "priority": "Medium",
        "steps": [
            ("Evaluate a profile with no experience level.", "The profile is incomplete and scores 30.", "The score was 30."),
            ("Evaluate a complete profile.", "All scored profile fields produce 100.", "The score was 100."),
        ],
    },
    {
        "id": "TC-04",
        "title": "Reject an oversized CV before storage",
        "fr": "FR-3.1–3.11; US-3.1–3.3",
        "file": "apps/api/src/modules/cv/cv.service.spec.ts",
        "description": "Check the upload size guard for a PDF larger than the configured maximum.",
        "input": "A PDF with size CV_MAX_BYTES + 1.",
        "expected": "The service rejects the upload with FILE_TOO_LARGE.",
        "actual": "The expected FILE_TOO_LARGE error was returned.",
        "priority": "High",
        "steps": [
            ("Submit a PDF whose size exceeds the limit by one byte.", "The upload is rejected with FILE_TOO_LARGE.", "The expected error was observed."),
        ],
    },
    {
        "id": "TC-05",
        "title": "Rank issue recommendations and enforce AI limits",
        "fr": "FR-5.1–5.11; FR-20.1–20.10; US-5.1–5.3; US-20.1–20.3",
        "file": "apps/api/src/modules/discovery/discovery.service.spec.ts",
        "description": "Check heuristic ranking and propagation of a user's AI token-limit error.",
        "input": "Issues with matching and non-matching skills/languages, plus a mocked token-limit error.",
        "expected": "Matching skill/language issues rank first; a 429 token-limit error is propagated, not hidden by a fallback.",
        "actual": "All ranking and limit-propagation tests passed.",
        "priority": "High",
        "steps": [
            ("Rank issues against a matching skill.", "The issue matching the skill ranks first.", "The matching issue ranked first."),
            ("Rank issues against language and level.", "The compatible issue ranks first.", "The TypeScript issue ranked first."),
            ("Make the AI usage service reject with a token-limit error.", "The service propagates code AI_TOKEN_LIMIT and status 429.", "The expected error was propagated."),
        ],
    },
    {
        "id": "TC-06",
        "title": "Generate repository-appropriate start commands",
        "fr": "FR-10.1–10.9; US-10.1–10.3",
        "file": "apps/api/src/modules/discovery/start-commands.spec.ts",
        "description": "Check generated setup commands for Node, npm, Python, and repositories without a manifest.",
        "input": "Repository file lists and package scripts for four repository shapes.",
        "expected": "Commands match the detected ecosystem and do not invent a test command when no manifest exists.",
        "actual": "All four command-generation tests passed.",
        "priority": "Medium",
        "steps": [
            ("Provide a pnpm Node repository.", "Clone, branch, install, and test commands use pnpm.", "The expected pnpm sequence was produced."),
            ("Provide an npm lockfile.", "Install uses npm ci and no missing npm test script is suggested.", "Both assertions passed."),
            ("Provide a Python project.", "Virtual environment, requirements install, and pytest are suggested.", "All expected commands were present."),
            ("Provide a repository with no manifest.", "The command list stops after branching.", "Exactly three commands were returned."),
        ],
    },
    {
        "id": "TC-07",
        "title": "Build prerequisites from repository metadata",
        "fr": "FR-9.1–9.9; US-9.1–9.3",
        "file": "apps/api/src/modules/github/prerequisites.spec.ts",
        "description": "Check repository language, branch, documentation labels, and unknown-language fallback.",
        "input": "Python repository metadata with different branches/labels and a repository with no known language.",
        "expected": "Prerequisites use repository context; documentation-only issues get documentation guidance; unknown language points to the README.",
        "actual": "All five prerequisite tests passed.",
        "priority": "Medium",
        "steps": [
            ("Provide Python repository metadata.", "The prerequisites use Python, repository name, and default branch.", "The expected values were present."),
            ("Vary documentation and code labels.", "Docs-only issues use the docs toolchain; code labels retain the runtime.", "Both label cases passed."),
            ("Provide an unknown language.", "The README is used as the toolchain source.", "The fallback text matched."),
        ],
    },
    {
        "id": "TC-08",
        "title": "Notify only when contribution status changes",
        "fr": "FR-6.1–6.10; FR-8.1–8.10; FR-13.1–13.10; US-6.1–6.4; US-8.1–8.3; US-13.1–13.3",
        "file": "apps/api/src/modules/selection/selection.service.spec.ts",
        "description": "Check progress update notification behavior.",
        "input": "A PR_OPEN status update and a note-only update.",
        "expected": "A status change creates an in-app notification; changing only a note does not.",
        "actual": "The status-change notification was created and the note-only update did not notify.",
        "priority": "High",
        "steps": [
            ("Update status to PR_OPEN.", "An in-app notification describes the new status and issue.", "The expected notification was created."),
            ("Update only the note.", "No notification is created.", "The notification mock was not called."),
        ],
    },
    {
        "id": "TC-09",
        "title": "Apply notification frequency and event preferences",
        "fr": "FR-13.1–13.10; US-13.1–13.3",
        "file": "apps/api/src/modules/notifications/notifications.service.spec.ts",
        "description": "Check email queueing for frequency preferences and suppression of disabled event types.",
        "input": "INSTANT, DAILY, and WEEKLY preferences; a disabled SYSTEM event.",
        "expected": "INSTANT queues email immediately; DAILY/WEEKLY do not; disabled event types are suppressed before insert.",
        "actual": "All frequency and suppression tests passed.",
        "priority": "Medium",
        "steps": [
            ("Create a notification with INSTANT frequency.", "Email work is queued immediately.", "The queue received one job."),
            ("Create notifications with DAILY and WEEKLY frequency.", "No immediate email job is queued.", "Neither queue received a job."),
            ("Disable the event type.", "No notification row is inserted.", "The service returned null and did not insert."),
        ],
    },
    {
        "id": "TC-10",
        "title": "Keep AI guide responses within the guardrail",
        "fr": "FR-11.1–11.10; NFR-4.1–4.3; US-11.1–11.4",
        "file": "apps/api/src/modules/ai/guardrail.service.spec.ts",
        "description": "Run the guardrail fixtures and check solution refusal, concept questions, and removal of implementation code.",
        "input": "Defined guardrail fixtures, a direct request for a solution, a concept question, and an unfenced code answer.",
        "expected": "Solution requests are refused; concept questions remain allowed; unsafe implementation text is removed.",
        "actual": "The guardrail fixture cases and direct behavior checks passed.",
        "priority": "High",
        "steps": [
            ("Run each shared guardrail case.", "The finalized response matches the expected outcome.", "Every fixture assertion passed."),
            ("Ask for a complete solution.", "The fixed refusal response is returned.", "The response was refused."),
            ("Ask a concept question.", "The question is not classified as a solution request.", "The concept question remained allowed."),
            ("Provide an unfenced implementation in a safe-answer path.", "The implementation is not returned.", "The unsafe API name was absent."),
        ],
    },
    {
        "id": "TC-11",
        "title": "Award the first pull request badge",
        "fr": "FR-16.1–16.9; US-16.1–16.3",
        "file": "apps/api/src/modules/achievements/achievements.service.spec.ts",
        "description": "Check the FIRST_PR badge condition when a developer has an open pull request.",
        "input": "One open pull request, no prior badge, and mocked persistence/notification services.",
        "expected": "FIRST_PR is stored and a BADGE_EARNED notification is created without requiring a merge.",
        "actual": "The badge and notification calls matched the expected arguments.",
        "priority": "Medium",
        "steps": [
            ("Evaluate achievements for a user with an open PR.", "FIRST_PR is persisted and a deduplicated badge notification is created.", "Both expected calls were verified."),
        ],
    },
]


def extract_test_blocks(path: Path, case_id: str) -> list[tuple[int, str]]:
    lines = path.read_text(encoding="utf-8").splitlines()
    blocks: list[tuple[int, str]] = []
    start = None
    for index, line in enumerate(lines):
        if start is None and re.match(r"\s{2}it(?:\.each\([^)]*\))?\(", line) and case_id in line:
            start = index
        elif start is not None and re.match(r"\s{2}\}\);$", line):
            blocks.append((start + 1, "\n".join(lines[start : index + 1])))
            start = None
    if start is not None:
        raise RuntimeError(f"Unclosed test block for {case_id} in {path}")
    return blocks


def set_cell(cell, text: str, *, bold=False, fill=None, color="1F2933", size=8.5) -> None:
    cell.text = ""
    paragraph = cell.paragraphs[0]
    paragraph.paragraph_format.space_after = Pt(0)
    run = paragraph.add_run(str(text))
    run.bold = bold
    run.font.name = "Calibri"
    run.font.size = Pt(size)
    run.font.color.rgb = RGBColor.from_string(color)
    if fill:
        from docx.oxml import OxmlElement
        from docx.oxml.ns import qn

        shading = OxmlElement("w:shd")
        shading.set(qn("w:fill"), fill)
        cell._tc.get_or_add_tcPr().append(shading)


def add_table(doc, headers: list[str], rows: list[list[str]], *, size=8.0) -> None:
    table = doc.add_table(rows=1, cols=len(headers))
    table.style = "Table Grid"
    table.autofit = True
    for cell, header in zip(table.rows[0].cells, headers):
        set_cell(cell, header, bold=True, fill=NAVY, color=WHITE, size=size)
    for row_index, values in enumerate(rows):
        cells = table.add_row().cells
        for cell, value in zip(cells, values):
            set_cell(cell, value, fill=WHITE if row_index % 2 == 0 else LIGHT, size=size)
    doc.add_paragraph()


def add_code(doc, code: str) -> None:
    for line in code.splitlines():
        paragraph = doc.add_paragraph()
        paragraph.paragraph_format.space_after = Pt(0)
        paragraph.paragraph_format.keep_together = True
        paragraph.paragraph_format.left_indent = Inches(0.08)
        run = paragraph.add_run(line or " ")
        run.font.name = "Consolas"
        run.font.size = Pt(7.5)
        run.font.color.rgb = RGBColor.from_string("263238")


def add_hyperlink(paragraph, text: str, url: str) -> None:
    relation_id = paragraph.part.relate_to(
        url,
        "http://schemas.openxmlformats.org/officeDocument/2006/relationships/hyperlink",
        is_external=True,
    )
    hyperlink = OxmlElement("w:hyperlink")
    hyperlink.set(qn("r:id"), relation_id)
    run = OxmlElement("w:r")
    properties = OxmlElement("w:rPr")
    color = OxmlElement("w:color")
    color.set(qn("w:val"), "0563C1")
    underline = OxmlElement("w:u")
    underline.set(qn("w:val"), "single")
    properties.append(color)
    properties.append(underline)
    run.append(properties)
    text_node = OxmlElement("w:t")
    text_node.text = text
    run.append(text_node)
    hyperlink.append(run)
    paragraph._p.append(hyperlink)


def configure(doc) -> None:
    section = doc.sections[0]
    section.top_margin = Inches(0.65)
    section.bottom_margin = Inches(0.65)
    section.left_margin = Inches(0.68)
    section.right_margin = Inches(0.68)
    normal = doc.styles["Normal"]
    normal.font.name = "Calibri"
    normal.font.size = Pt(9.5)
    normal.font.color.rgb = RGBColor.from_string("1F2933")
    for name, size in (("Title", 28), ("Heading 1", 18), ("Heading 2", 13), ("Heading 3", 10)):
        style = doc.styles[name]
        style.font.name = "Calibri"
        style.font.size = Pt(size)
        style.font.bold = True
        style.font.color.rgb = RGBColor.from_string(NAVY)
    header = section.header.paragraphs[0]
    header.text = "OpenSource Helper | CSE454 TypeScript Test Report"
    header.alignment = WD_ALIGN_PARAGRAPH.RIGHT
    for run in header.runs:
        run.font.size = Pt(8)
        run.font.color.rgb = RGBColor.from_string(GREY)
    footer = section.footer.paragraphs[0]
    footer.alignment = WD_ALIGN_PARAGRAPH.CENTER
    footer.add_run("CSE454 Test Report — TypeScript").font.size = Pt(8)
    doc.core_properties.title = "CSE454 TypeScript Test Report — OpenSource Helper"
    doc.core_properties.subject = "Testing requirements, cases, TypeScript code, and results"
    doc.core_properties.author = ""
    doc.core_properties.keywords = "CSE454, TypeScript, Jest, Vitest, GitHub Actions"


def add_cover(doc) -> None:
    title = doc.add_paragraph(style="Title")
    title.alignment = WD_ALIGN_PARAGRAPH.CENTER
    title.add_run("CSE454 Test Report")
    subtitle = doc.add_paragraph()
    subtitle.alignment = WD_ALIGN_PARAGRAPH.CENTER
    run = subtitle.add_run("OpenSource Helper — TypeScript Tests")
    run.bold = True
    run.font.size = Pt(19)
    run.font.color.rgb = RGBColor.from_string(NAVY)
    metadata = doc.add_paragraph()
    metadata.alignment = WD_ALIGN_PARAGRAPH.CENTER
    metadata.add_run("Course: CSE454\n")
    metadata.add_run("Report date: 1 December 2026\n")
    metadata.add_run("Tools: TypeScript, Jest, Vitest, GitHub Actions")
    add_table(
        doc,
        ["Report section", "Contents", "Evidence"],
        [
            ["1. Testing Requirements", "11 tested requirements / behaviors", "FR-1, FR-2, FR-3, FR-5, FR-6, FR-8, FR-9, FR-10, FR-11, FR-13, FR-16, FR-20"],
            ["2. Test Cases", "11 case groups with inputs, expected/actual results, steps and status", "TC-01 to TC-11"],
            ["3. Testing Code", "TypeScript tests for every case", "Jest test source files and repository paths"],
            ["4. Testing Results", "Local API/web runs, Jest coverage, and pipeline evidence", "42 API tests + 24 web tests passed"],
        ],
        size=8.5,
    )
    note = doc.add_paragraph()
    note.alignment = WD_ALIGN_PARAGRAPH.CENTER
    note.add_run(
        "Tool choice: at your request, this report uses Jest/Vitest for the project's TypeScript implementation rather than "
        "the JUnit/Mockito tools named in the brief. The code and results below come from the repository."
    )


def add_requirements(doc) -> None:
    doc.add_page_break()
    doc.add_heading("1. Testing Requirements", level=1)
    doc.add_paragraph(
        "These tests exercise selected TypeScript services and helpers from the product. A pass means the stated input produced "
        "the expected value, error, persistence interaction, queue interaction, or notification behavior in the unit test."
    )
    rows = [
        ["R1", "FR-1; US-1.1–1.5", "Account linking", "Only provider-verified email claims allow linking.", "TC-01"],
        ["R2", "FR-1; NFR-3.4; US-1.1–1.5", "Token protection", "Encrypted provider tokens can be decrypted; tampering is rejected.", "TC-02"],
        ["R3", "FR-2; US-2.1–2.3", "Profile completeness", "Completeness score reflects required and scored profile fields.", "TC-03"],
        ["R4", "FR-3; US-3.1–3.3", "CV upload limit", "An over-limit file is rejected with FILE_TOO_LARGE.", "TC-04"],
        ["R5", "FR-5; FR-20; US-5.1–5.3; US-20.1–20.3", "Issue matching and AI limits", "Compatible issues rank appropriately; AI quota errors are not hidden.", "TC-05"],
        ["R6", "FR-10; US-10.1–10.3", "Start commands", "Guidance matches detected manifests, package managers, and runtimes.", "TC-06"],
        ["R7", "FR-9; US-9.1–9.3", "Prerequisites", "Guidance uses repository language, branch, labels, and README fallback.", "TC-07"],
        ["R8", "FR-6; FR-8; FR-13; US-6.1–6.4; US-8.1–8.3; US-13.1–13.3", "Progress update", "Status changes notify; note-only changes do not.", "TC-08"],
        ["R9", "FR-13; US-13.1–13.3", "Notification preferences", "Frequency and event preferences govern queueing and insertion.", "TC-09"],
        ["R10", "FR-11; NFR-4; US-11.1–11.4", "AI guardrail", "Solution requests are refused while concept questions remain allowed.", "TC-10"],
        ["R11", "FR-16; US-16.1–16.3", "Achievements", "An open PR can award FIRST_PR and notify once.", "TC-11"],
    ]
    add_table(doc, ["Req ID", "Traceability", "Area", "Pass condition", "Cases"], rows, size=7.6)
    doc.add_heading("Boundary and exclusions", level=2)
    for item in [
        "These are automated unit tests. Mocked database, queue, storage, and provider collaborators are not live integrations.",
        "The tests do not prove GitHub OAuth, Supabase email delivery, a real CV extraction job, or live GitHub synchronization.",
        "The report covers the listed cases only; it is not a claim that every product requirement has been tested.",
    ]:
        doc.add_paragraph(item, style="List Bullet")


def add_test_cases(doc) -> None:
    doc.add_page_break()
    doc.add_heading("2. Test Cases", level=1)
    doc.add_paragraph(
        "The matrix summarizes each case. Detailed entries include test title, ID, priority, test conditions, inputs, expected and "
        "actual results, execution status, and steps. The test executor is the repository's Jest runner."
    )
    add_table(
        doc,
        ["ID", "Case", "Requirement", "Actual result", "Status"],
        [[
            case["id"], case["title"], case["fr"], case["actual"], "PASS"
        ] for case in CASES],
        size=7.6,
    )
    for number, case in enumerate(CASES, 1):
        doc.add_page_break()
        doc.add_heading(f"{case['id']} — {case['title']}", level=2)
        add_table(
            doc,
            ["Field", "Value"],
            [
                ["Test case ID / number", f"{case['id']} / {number:02d}"],
                ["Priority", case["priority"]],
                ["Requirements", case["fr"]],
                ["Description", case["description"]],
                ["Test input", case["input"]],
                ["Expected result", case["expected"]],
                ["Actual result", case["actual"]],
                ["Status", "PASS — local Jest test run"],
                ["Test dependencies", "TypeScript service/helper and Jest mocks/fixtures where applicable"],
                ["Test conditions", "Automated unit tests; external services are mocked or not contacted."],
                ["Test control", "Assertions compare returned values/errors and expected side effects."],
                ["Test author", "Not specified"],
                ["Test executor", "Jest"],
                ["Source file", case["file"]],
            ],
            size=8.0,
        )
        doc.add_heading("Steps and results", level=3)
        add_table(
            doc,
            ["Step", "Action", "Expected result", "Actual result", "Pass / fail"],
            [[str(i), step[0], step[1], step[2], "PASS"] for i, step in enumerate(case["steps"], 1)],
            size=7.5,
        )


def add_testing_code(doc) -> None:
    doc.add_page_break()
    doc.add_heading("3. Testing Code", level=1)
    doc.add_paragraph(
        "The code below is extracted from the TypeScript test files in the workspace. Each Jest test name contains its matching "
        "TC ID. Test setup helpers remain in their linked source files; the code blocks show each test body."
    )
    folder = doc.add_paragraph()
    folder.add_run("Test source tree: ").bold = True
    add_hyperlink(
        folder,
        f"{REPO_URL}/tree/{BRANCH}/apps/api/src",
        f"{REPO_URL}/tree/{BRANCH}/apps/api/src",
    )
    folder.add_run(
        "\nThe TC-ID name edits are local working-tree changes and must be committed/pushed before these repository links display them."
    )
    for case in CASES:
        source = ROOT / case["file"]
        blocks = extract_test_blocks(source, case["id"])
        if not blocks:
            raise RuntimeError(f"No {case['id']} test code found in {case['file']}")
        doc.add_heading(f"{case['id']} code — {case['title']}", level=2)
        doc.add_paragraph(f"Requirement: {case['fr']}")
        source_paragraph = doc.add_paragraph()
        source_paragraph.add_run("Source: ").bold = True
        add_hyperlink(
            source_paragraph,
            case["file"],
            f"{REPO_URL}/blob/{BRANCH}/{case['file']}",
        )
        for method_number, (line_number, code) in enumerate(blocks, 1):
            doc.add_heading(f"Test method {method_number} (line {line_number})", level=3)
            add_code(doc, code)
        if case["id"] == "TC-10":
            doc.add_paragraph(
                "The parameterized guardrail cases are defined in "
                "apps/api/src/modules/ai/guardrail.cases.ts and are executed by the TC-10 parameterized test."
            )


def add_tool_screenshots(doc) -> None:
    doc.add_heading("Jest / Istanbul coverage report screenshots", level=2)
    doc.add_paragraph(
        "These images are direct browser captures of the HTML coverage reports generated by the local Jest run. "
        "They show the report tool's real values; they are not mockups. Overall coverage is low because the API "
        "suite includes many files outside the focused test cases."
    )
    for filename, caption_text in JEST_SCREENSHOTS:
        image_path = ROOT / "screenshots" / filename
        if not image_path.exists():
            raise FileNotFoundError(image_path)
        doc.add_picture(str(image_path), width=Inches(6.5))
        caption = doc.add_paragraph(caption_text)
        caption.alignment = WD_ALIGN_PARAGRAPH.CENTER
        for run in caption.runs:
            run.italic = True
            run.font.size = Pt(8)
            run.font.color.rgb = RGBColor.from_string(GREY)


def add_results(doc) -> None:
    doc.add_page_break()
    doc.add_heading("4. Testing Results", level=1)
    doc.add_paragraph(
        "The local TypeScript API Jest suite and web Vitest suite were run on 1 December 2026. The API case suite completed "
        "successfully after the test names were prefixed with TC IDs. The web suite also passed as supplementary regression evidence."
    )
    add_table(
        doc,
        ["Suite", "Command", "Suites / files", "Tests", "Result"],
        [
            ["API (Jest)", "pnpm --filter @osh/api test -- --coverage", "11 suites", "42 passed", "PASS"],
            ["Web (Vitest)", "pnpm --filter @osh/web test", "5 files", "24 passed", "PASS"],
            ["Combined local run", "API + web commands above", "16 suites/files", "66 passed", "PASS"],
        ],
        size=8.2,
    )
    doc.add_heading("Coverage", level=2)
    add_table(
        doc,
        ["Scope", "Line coverage", "Branch coverage", "Interpretation"],
        [
            ["11 API files selected for this report", "44.53%", "33.26%", "Scoped to the report's tested service/helper files."],
            ["Entire API source tree", "15.52%", "12.96%", "Includes many API modules not exercised by these unit tests."],
            ["Web tests", "Not measured", "Not measured", "Vitest coverage provider is not installed; no web percentage is claimed."],
        ],
        size=8.0,
    )
    doc.add_paragraph(
        "The focused API result is 44.53% line coverage and 33.26% branch coverage across the 11 selected files. The full API "
        "source-tree result is lower because this unit suite exercises only part of the application. These figures are reported "
        "as measured; no coverage threshold was defined in the supplied assignment."
    )
    add_tool_screenshots(doc)
    doc.add_heading("Commands and reproducibility", level=2)
    add_code(
        doc,
        "pnpm --filter @osh/api test -- --coverage --coverageReporters=text --coverageReporters=html --coverageReporters=lcov "
        "--collectCoverageFrom='src/{auth/auth.service,infra/encryption.service,modules/profile/profile.service,"
        "modules/cv/cv.service,modules/discovery/discovery.service,modules/discovery/start-commands,"
        "modules/github/prerequisites,modules/selection/selection.service,modules/notifications/notifications.service,"
        "modules/ai/guardrail.service,modules/achievements/achievements.service}.ts'",
    )
    add_code(doc, "pnpm --filter @osh/api test -- --coverage --coverageReporters=text")
    add_code(doc, "pnpm --filter @osh/web test")
    doc.add_heading("Pipeline screenshot", level=2)
    doc.add_paragraph(
        "These genuine GitHub Actions screenshots show successful CI for the pushed TypeScript test/report commits on both branches. "
        "The runs passed lint/typecheck, contract tests, API and web tests, integration tests, and all three Docker builds."
    )
    for index, (repository, run_number, commit, url, screenshot) in enumerate(CI_RUNS, 1):
        if not screenshot.exists():
            raise FileNotFoundError(screenshot)
        doc.add_picture(str(screenshot), width=Inches(6.5))
        caption = doc.add_paragraph(
            f"Figure {index}. {repository} {run_number}, commit {commit}: all required jobs passed. Source: {url}."
        )
        caption.alignment = WD_ALIGN_PARAGRAPH.CENTER
        for run in caption.runs:
            run.italic = True
            run.font.size = Pt(8)
            run.font.color.rgb = RGBColor.from_string(GREY)
    doc.add_heading("Conclusion and limitations", level=2)
    doc.add_paragraph(
        "All 42 API Jest tests and 24 web Vitest tests passed locally. The report's 11 API case groups map to FR-1, FR-2, "
        "FR-3, FR-5, FR-6, FR-8, FR-9, FR-10, FR-11, FR-13, FR-16, and FR-20. Results apply only to the tested inputs and mocked boundaries. "
        "Provider-dependent and end-to-end behaviors still require separate manual or integration evidence."
    )
    doc.add_paragraph(
        "Submission evidence: both branch screenshots are real captures from successful CI runs on commits containing the reported "
        "TypeScript tests. The fork run is commit 9fca1de; Omar's main run is commit 2b7f31c. CI does not establish that the tests "
        "cover every behavior or replace the assignment's manual checks."
    )


def build_report() -> None:
    doc = Document()
    configure(doc)
    add_cover(doc)
    add_requirements(doc)
    add_test_cases(doc)
    add_testing_code(doc)
    add_results(doc)
    doc.save(OUT_DOCX)
    print(f"Wrote {OUT_DOCX}")


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--pdf", action="store_true", help="Export the DOCX to PDF with LibreOffice")
    args = parser.parse_args()
    build_report()
    if args.pdf:
        subprocess.run(
            ["libreoffice", "--headless", "--convert-to", "pdf", "--outdir", str(DOCS), str(OUT_DOCX)],
            cwd=ROOT,
            check=True,
        )
        if not OUT_PDF.exists():
            raise RuntimeError(f"PDF export failed: {OUT_PDF}")
        print(f"Wrote {OUT_PDF}")


if __name__ == "__main__":
    main()
