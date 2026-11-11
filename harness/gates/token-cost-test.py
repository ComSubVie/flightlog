#!/usr/bin/env python3
"""Durable deterministic contract and index tests for token-cost closeout."""

import hashlib
import posixpath
import re
import subprocess
import tempfile
from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]
DISPLAY = re.compile(r"(?:[0-9][0-9,]* tokens \((?:actual|estimated)\)|not recorded)\Z")
DECLARED_TEST_PATH = "harness/gates/token-cost-test.py"
HISTORICAL_REVISION = "7e0402f6fff8f4d81ef7bfcad927c7f2902afbc0"
PLAN_PATH = "harness/plan.md"
RUN_INDEX = "harness/archive/runs/README.md"
AUDIT_INDEX = "harness/archive/audits/README.md"
# The pinned revision predates the shared archive root.
HISTORICAL_RUN_INDEX = "harness/runs/archive/runs/README.md"
HISTORICAL_AUDIT_INDEX = "harness/runs/archive/audits/README.md"
ONE_OFF_ID = re.compile(r"(?:Agent|Feature|Bug|Dev|Optimization)-T[1-9][0-9]*\Z")

# Fingerprints preserve historical non-cost columns and the Compliance ledger
# as they stood before the token-cost revision. The plan normalizes only T8's
# validated closeout link/status; archive tables exclude only the cost column.
INTEGRITY_SHA256 = {
    "plan_ticket_fields": "6ac23645c59c8a8407187a9770d60d5a7f9b82e805d4bb585252cbaf0e064b65",
    "compliance_ledger": "4066e64224c81280f99477db965346b46a049069ccf35dc8062d5ca7bcf637a2",
    "archive_run_fields": "ba883b98c003c491492679b19dab1fb9f863b977387fa1428e27757de9bd343b",
    "archive_audit_fields": "01766aec98eca1a609c5071f893961e608bff7764a69f352c07b97297a9fc201",
}

# Exact historical expected indexes: ticket/run ID -> displayed cost.
PLAN_COSTS = {
    "Agent-T1": "6,000 tokens (estimated)",
    "Agent-T2": "10,000 tokens (estimated)",
    "Agent-T3": "12,000 tokens (estimated)",
    "Agent-T4": "22,000 tokens (estimated)",
    "Agent-T5": "18,000 tokens (estimated)",
    "Agent-T6": "not recorded",
    "Agent-T7": "not recorded",
    "Agent-T8": "not recorded",
    "Agent-T9": "not recorded",
    "Agent-T10": "not recorded",
    "Agent-T11": "not recorded",
    "Agent-T12": "not recorded",
    "Agent-T13": "not recorded",
    "Feature-T1": "9,000 tokens (estimated)",
    "Feature-T2": "not recorded",
    "Bug-T1": "18,000 tokens (estimated)",
    "Bug-T2": "11,000 tokens (estimated)",
    "Bug-T3": "12,000 tokens (estimated)",
    "Bug-T4": "12,000 tokens (estimated)",
    "Bug-T5": "8,000 tokens (estimated)",
    "Bug-T6": "11,000 tokens (estimated)",
    "Bug-T7": "40,000 tokens (estimated)",
    "Bug-T8": "30,000 tokens (estimated)",
    "Dev-T1": "not recorded",
    "Dev-T2": "not recorded",
}

ARCHIVE_COSTS = {
    "Agent-T1": "6,000 tokens (estimated)",
    "Agent-T2": "10,000 tokens (estimated)",
    "Agent-T3": "12,000 tokens (estimated)",
    "Agent-T4": "22,000 tokens (estimated)",
    "Agent-T5": "18,000 tokens (estimated)",
    "Bug-T1": "18,000 tokens (estimated)",
    "Bug-T2": "11,000 tokens (estimated)",
    "Bug-T3": "12,000 tokens (estimated)",
    "Bug-T4": "12,000 tokens (estimated)",
    "Bug-T5": "8,000 tokens (estimated)",
    "Bug-T6": "11,000 tokens (estimated)",
    "FL-T1": "9,000 tokens (estimated)",
    "FL-T2": "not recorded",
}

# Exact metrics/closeout fixture inputs. The 700-token failed attempt and
# 300-token continuation are both part of one ticket disposition.
METRICS_FIXTURE = [
    {"run_id": "Agent-T90-actual", "ticket_id": "Agent-T90", "outcome": "done",
     "count": 800, "unit": "tokens", "provenance": "actual",
     "source": "provider usage record"},
    {"run_id": "Agent-T91-estimate", "ticket_id": "Agent-T91", "outcome": "done",
     "count": 120, "unit": "tokens", "provenance": "estimate",
     "source": "Orchestrator estimate"},
    {"run_id": "Agent-T92-failed", "ticket_id": "Agent-T92", "outcome": "failed",
     "count": 700, "unit": "tokens", "provenance": "estimate",
     "source": "Orchestrator estimate"},
    {"run_id": "Agent-T92-continuation", "ticket_id": "Agent-T92", "outcome": "done",
     "count": 300, "unit": "tokens", "provenance": "actual",
     "source": "provider usage record"},
    {"run_id": "Agent-T93-missing", "ticket_id": "Agent-T93", "outcome": "stopped",
     "count": None, "unit": "tokens", "provenance": "not recorded",
     "source": "delegated usage unavailable"},
    {"run_id": "Agent-T94-audit", "ticket_id": "Compliance-01", "outcome": "clean",
     "count": None, "unit": "tokens", "provenance": "not recorded",
     "source": "audit usage unavailable", "kind": "audit"},
    {"run_id": "Agent-T90-audit-collision", "ticket_id": "Agent-T90",
     "outcome": "clean", "count": 500, "unit": "tokens",
     "provenance": "actual", "source": "separate audit usage fixture",
     "kind": "audit"},
    {"run_id": "Agent-T7-suffix-trap", "ticket_id": "Agent-T7", "outcome": "done",
     "count": 9900, "unit": "tokens", "provenance": "estimate",
     "source": "unrelated-ticket fixture"},
]

EXPECTED_CLOSEOUTS = {
    "Agent-T90": "800 tokens (actual)",
    "Agent-T91": "120 tokens (estimated)",
    "Agent-T92": "1,000 tokens (estimated)",
    "Agent-T93": "not recorded",
    "Agent-T7": "9,900 tokens (estimated)",
}


def check(condition, message):
    if not condition:
        raise AssertionError(message)


def cells(line):
    return [cell.strip() for cell in line.strip().strip("|").split("|")]


def table_rows(path, header):
    return text_table_rows(path.read_text(encoding="utf-8"), header)


def text_table_rows(text, header):
    lines = text.splitlines()
    starts = [i for i, line in enumerate(lines) if line.startswith(header)]
    check(len(starts) == 1, f"expected exactly one table: {header}")
    start = starts[0]
    end = next((i for i in range(start + 1, len(lines))
                if not lines[i].startswith("|")), len(lines))
    return [cells(line) for line in lines[start:end]]


def fingerprint(rows):
    payload = "\n".join("|".join(row) for row in rows)
    return hashlib.sha256(payload.encode("utf-8")).hexdigest()


def plan_preservation_rows(plan_rows, open_exists, done_exists):
    check(open_exists != done_exists,
          "exactly one open or done Agent-T8 specification must exist")
    expected_path = ("tickets/Agent-T8.md" if open_exists
                     else "tickets/done/Agent-T8.md")
    expected_status = "in-progress" if open_exists else "done"
    t8_rows = [row for row in plan_rows if row[0].startswith("[Agent-T8]")]
    check(len(t8_rows) == 1, "expected exactly one Agent-T8 row")
    t8 = t8_rows[0]
    check(t8[0] == f"[Agent-T8]({expected_path})"
          and t8[1] == expected_status,
          "Agent-T8 link/status must match its open or done specification")
    # Normalize only the authorized transition after validating it. Keep T8's
    # specification title and every other ticket's identity/status untouched.
    return [(["[Agent-T8](tickets/Agent-T8.md)", "in-progress", row[2]]
             if row is t8 else row[:3]) for row in plan_rows]


def test_plan_closeout_preservation(snapshot):
    rows = text_table_rows(snapshot[PLAN_PATH], "| Ticket |")
    baseline = plan_preservation_rows(
        rows, "harness/tickets/Agent-T8.md" in snapshot,
        "harness/tickets/done/Agent-T8.md" in snapshot)
    for open_exists, done_exists in ((True, False), (False, True),
                                     (False, False), (True, True)):
        for status in ("in-progress", "done", "to-do"):
            for path in ("tickets/Agent-T8.md", "tickets/done/Agent-T8.md",
                         "tickets/Agent-T9.md"):
                fixture = [row[:] for row in baseline]
                t8 = next(row for row in fixture
                          if row[0].startswith("[Agent-T8]"))
                t8[:2] = [f"[Agent-T8]({path})", status]
                valid = (
                    (open_exists, done_exists, status, path)
                    in ((True, False, "in-progress", "tickets/Agent-T8.md"),
                        (False, True, "done", "tickets/done/Agent-T8.md")))
                try:
                    preserved = plan_preservation_rows(
                        fixture, open_exists, done_exists)
                except AssertionError:
                    check(not valid, "valid T8 lifecycle state was rejected")
                else:
                    check(valid, "invalid T8 lifecycle state was accepted")
                    check(preserved == baseline,
                          "authorized closeout changed preserved plan fields")

    for index, row in enumerate(baseline[2:], start=2):
        for column in range(3):
            if row[0].startswith("[Agent-T8]") and column < 2:
                continue  # These two fields are validated above, not ignored.
            fixture = [item[:] for item in baseline]
            fixture[index][column] += "-changed"
            check(fingerprint(plan_preservation_rows(fixture, True, False))
                  != INTEGRITY_SHA256["plan_ticket_fields"],
                  "non-closeout plan field escaped preservation")


def resolve_ticket(ticket_id, aliases, canonical_ids):
    if ticket_id in aliases:
        return aliases[ticket_id]
    if ticket_id.startswith("FL-"):
        return None
    return ticket_id if ticket_id in canonical_ids else None


def display_total(records, ticket_id, aliases, canonical_ids):
    matched = []
    seen = set()
    for record in records:
        if record.get("kind") == "audit":
            continue
        canonical = resolve_ticket(record["ticket_id"], aliases, canonical_ids)
        if canonical != ticket_id:
            continue
        if record["run_id"] in seen:
            raise ValueError(f"duplicate run: {record['run_id']}")
        seen.add(record["run_id"])
        matched.append(record)
    if not matched or any(record["count"] is None
                          or record["provenance"] == "not recorded"
                          for record in matched):
        return "not recorded"
    if any(record["unit"] != "tokens"
           or not isinstance(record["count"], int)
           or isinstance(record["count"], bool)
           or record["count"] < 0 for record in matched):
        return "not recorded"
    provenance = ("actual" if all(record["provenance"] == "actual"
                                  for record in matched) else "estimated")
    total = sum(record["count"] for record in matched)
    return f"{total:,} tokens ({provenance})"


def assert_rejected(action, diagnostic):
    try:
        action()
    except AssertionError as error:
        check(diagnostic in str(error),
              f"expected {diagnostic!r}, got {str(error)!r}")
    else:
        raise AssertionError(f"invalid fixture accepted: {diagnostic}")


def specification_inventory(root):
    """Discover canonical membership independently of the plan under test."""
    inventory = {}
    for folder in ("harness/tickets", "harness/tickets/done"):
        for path in sorted((root / folder).glob("*.md")):
            if not path.is_file() or not ONE_OFF_ID.fullmatch(path.stem):
                continue  # Compliance definitions and retired FL aliases.
            check(path.stem not in inventory,
                  f"duplicate canonical specification: {path.stem}")
            inventory[path.stem] = path.relative_to(root / "harness").as_posix()
    check(inventory, "canonical specification inventory is empty")
    return inventory


def validate_table(rows, width, header):
    check(len(rows) >= 2 and rows[0] == header,
          "unexpected table header")
    check(all(len(row) == width for row in rows), "invalid table shape")
    check(all(re.fullmatch(r":?-+:?", cell) for cell in rows[1]),
          "invalid table divider")


def ticket_section_table_span(text, source_path):
    """Locate only the one-off ticket table in the complete Tickets section."""
    lines = text.splitlines()
    sections = [index for index, line in enumerate(lines)
                if line == "## Tickets"]
    check(len(sections) == 1,
          f"{source_path}: expected exactly one Tickets section")
    section_start = sections[0]
    section_end = next(
        (index for index in range(section_start + 1, len(lines))
         if lines[index].startswith("## ")), len(lines))
    headers = [index for index in range(section_start + 1, section_end)
               if lines[index].startswith("| Ticket |")]
    check(len(headers) == 1,
          f"{source_path}: expected exactly one ticket table header")
    header = headers[0]
    end = header + 1
    while end < section_end:
        line = lines[end]
        if not line.strip():
            end += 1
            continue
        if line.startswith("|"):
            end += 1
            continue
        break
    return lines, header, end


def ticket_table_rows_from_source(text, source_path):
    """Read grouped continuation rows without treating other plan tables as tickets."""
    lines, header, end = ticket_section_table_span(text, source_path)
    rows = []
    for line in lines[header:end]:
        if not line.strip() or line.strip() == "|":
            continue
        rows.append(cells(line))
    check(rows, f"{source_path}: ticket table is empty")
    return rows


def validate_live_plan(rows, inventory):
    validate_table(rows, 4, ["Ticket", "Status", "Specification", "Token cost"])
    seen = set()
    for row in rows[2:]:
        link = re.fullmatch(r"\[([^]]+)\]\(([^)]+)\)", row[0])
        check(link is not None, "missing or wrong specification link")
        ticket_id, path = link.groups()
        check(ticket_id not in seen, "duplicate canonical ID")
        seen.add(ticket_id)
        check(ticket_id in inventory, "unexpected row without a specification")
        check(path == inventory[ticket_id], "missing or wrong specification link")
        check((row[1] == "done") == path.startswith("tickets/done/"),
              "specification link/status mismatch")
        check(DISPLAY.fullmatch(row[3]) is not None, "invalid cost display")
    check(seen == set(inventory), "missing ticket row")


def linked_path(index, cell):
    link = re.search(r"\]\(([^)]+)\)", cell)
    check(link is not None, f"{index}: missing evidence link")
    return posixpath.normpath(posixpath.join(posixpath.dirname(index), link.group(1)))


def validate_live_archive(rows, index, read):
    first = "Check ID" if index == AUDIT_INDEX else "Ticket ID"
    validate_table(rows, 7, [first, "Run date/time", "Original location",
                            "Archived evidence", "Outcome", "Learner lesson",
                            "Token cost"])
    for row in rows[2:]:
        check(DISPLAY.fullmatch(row[6]) is not None, "invalid archive cost display")
        read(linked_path(index, row[3]))


def live_fixture():
    inventory = specification_inventory(ROOT)
    source = (ROOT / PLAN_PATH).read_text(encoding="utf-8")
    rows = ticket_table_rows_from_source(source, PLAN_PATH)
    validate_live_plan(rows, inventory)
    return rows, inventory


def grouped_plan_source_fixture(template, groups, source_path=PLAN_PATH):
    """Replace only the one-off rows, retaining full plan and adjacent context."""
    lines, header, end = ticket_section_table_span(template, source_path)
    rendered = []
    for group_index, group_rows in enumerate(groups):
        if group_index:
            rendered.append("")
        rendered.extend("| " + " | ".join(row) + " |" for row in group_rows)
    rendered.append("|")
    fixture = "\n".join(lines[:header + 2] + rendered + lines[end:])
    check("### Legacy ticket ID mapping" in fixture
          and "## Compliance checks" in fixture,
          "grouped fixture lost adjacent legacy or Compliance context")
    return fixture


def grouped_plan_fixture_rows():
    specs = {
        "Agent-T901": "tickets/Agent-T901.md",
        "Feature-T901": "tickets/Feature-T901.md",
        "Bug-T901": "tickets/Bug-T901.md",
        "Dev-T901": "tickets/Dev-T901.md",
        "Optimization-T901": "tickets/Optimization-T901.md",
    }
    rows = [
        [f"[{ticket_id}]({path})", "to-do", "Grouped fixture",
         "not recorded"]
        for ticket_id, path in specs.items()
    ]
    return rows, specs


def fixture_groups(rows):
    groups = []
    current_type = None
    for row in rows:
        ticket = re.search(
            r"(Agent|Feature|Bug|Dev|Optimization)-T[1-9][0-9]*", row[0])
        check(ticket is not None, "group fixture row lost its ticket type")
        ticket_type = ticket.group(1)
        if ticket_type != current_type:
            groups.append([])
            current_type = ticket_type
        groups[-1].append(row[:])
    return groups


def test_live_plan_growth():
    rows, inventory = live_fixture()
    rows = [row[:] for row in rows]
    inventory = dict(inventory)
    # Allocate fixture-only IDs from the independent inventory, not a live maximum.
    for prefix in ("Agent", "Optimization"):
        number = 1
        while f"{prefix}-T{number}" in inventory:
            number += 1
        ticket_id = f"{prefix}-T{number}"
        path = f"tickets/{ticket_id}.md"
        inventory[ticket_id] = path
        rows.append([f"[{ticket_id}]({path})", "to-do", "Growth fixture",
                     "not recorded"])
        validate_live_plan(rows, inventory)
        inventory[ticket_id] = f"tickets/done/{ticket_id}.md"
        rows[-1][:2] = [f"[{ticket_id}]({inventory[ticket_id]})", "done"]
        validate_live_plan(rows, inventory)
        check(rows[-1][3] == "not recorded", "unknown usage became zero")
    return rows, inventory


def test_live_plan_rejections():
    rows, inventory = test_live_plan_growth()

    def reject(mutate, diagnostic):
        fixture = [row[:] for row in rows]
        mutate(fixture)
        assert_rejected(lambda: validate_live_plan(fixture, inventory), diagnostic)

    reject(lambda fixture: fixture.pop(), "missing ticket row")
    reject(lambda fixture: fixture.append(fixture[-1][:]), "duplicate canonical ID")
    reject(lambda fixture: fixture.append(
        ["[Feature-T999999](tickets/Feature-T999999.md)", "to-do", "Unexpected",
         "not recorded"]), "unexpected row without a specification")
    reject(lambda fixture: fixture[-1].__setitem__(0, "missing link"),
           "missing or wrong specification link")
    reject(lambda fixture: fixture[-1].__setitem__(
        0, fixture[-1][0].replace("tickets/done/", "tickets/")),
        "missing or wrong specification link")
    reject(lambda fixture: fixture[-1].pop(), "invalid table shape")
    reject(lambda fixture: fixture[-1].__setitem__(3, ""), "invalid cost display")
    reject(lambda fixture: fixture[-1].__setitem__(3, "0"), "invalid cost display")
    validate_live_plan(rows, inventory)


def test_grouped_plan_source_fidelity():
    source = (ROOT / PLAN_PATH).read_text(encoding="utf-8")
    source_path = PLAN_PATH
    inventory = specification_inventory(ROOT)
    rows = ticket_table_rows_from_source(source, source_path)
    validate_live_plan(rows, inventory)
    row_ids = {re.search(r"\[([^]]+)\]", row[0]).group(1)
               for row in rows[2:]}
    check(row_ids == set(inventory),
          "complete current plan lost ticket rows from a group")
    live_groups = {ticket_id.split("-T", 1)[0] for ticket_id in row_ids}
    inventory_groups = {ticket_id.split("-T", 1)[0] for ticket_id in inventory}
    check(live_groups == inventory_groups
          and {"Agent", "Feature", "Bug", "Dev"} <= live_groups
          and live_groups <= {"Agent", "Feature", "Bug", "Dev", "Optimization"},
          "current grouped plan did not retain every present one-off type")

    lines = source.splitlines()
    _, header, end = ticket_section_table_span(source, source_path)
    separator_lines = [
        index for index in range(header + 2, end)
        if not lines[index].strip() and index + 1 < end
        and lines[index + 1].startswith("| ")
    ]
    check(separator_lines,
          "current ticket groups must retain their blank-separated layout")

    synthetic_rows, synthetic_inventory = grouped_plan_fixture_rows()
    synthetic_source = grouped_plan_source_fixture(
        source, fixture_groups(synthetic_rows), source_path)
    synthetic_table = ticket_table_rows_from_source(synthetic_source, source_path)
    validate_live_plan(synthetic_table, synthetic_inventory)
    check(len(synthetic_table) == 2 + len(synthetic_inventory)
          and synthetic_source.splitlines()[
              ticket_section_table_span(synthetic_source, source_path)[2] - 1
          ].strip() == "|",
          "all five grouped types and the standalone trailing separator must parse")
    check({re.search(r"\[([^]]+)\]", row[0]).group(1)
           for row in synthetic_table[2:]} == set(synthetic_inventory),
          "grouped fixture rows were not all retained")
    check(not any("Compliance-" in " ".join(row) or "FL-T" in " ".join(row)
                  for row in synthetic_table),
          "legacy or Compliance content leaked into one-off ticket rows")

    growth_inventory = dict(synthetic_inventory)
    extra_id = "Optimization-T902"
    growth_inventory[extra_id] = f"tickets/{extra_id}.md"
    growth_rows = [row[:] for row in synthetic_rows]
    growth_rows.append([f"[{extra_id}]({growth_inventory[extra_id]})",
                        "to-do", "Growth fixture", "not recorded"])
    growth_source = grouped_plan_source_fixture(
        source, fixture_groups(growth_rows), source_path)
    growth_rows = ticket_table_rows_from_source(growth_source, source_path)
    validate_live_plan(growth_rows, growth_inventory)
    growth_inventory[extra_id] = f"tickets/done/{extra_id}.md"
    transitioned_rows = [row[:] for row in growth_rows[2:]]
    transitioned = next(row for row in transitioned_rows
                        if f"[{extra_id}]" in row[0])
    transitioned[:2] = [f"[{extra_id}]({growth_inventory[extra_id]})", "done"]
    transitioned_source = grouped_plan_source_fixture(
        source, fixture_groups(transitioned_rows), source_path)
    transitioned_rows = ticket_table_rows_from_source(
        transitioned_source, source_path)
    validate_live_plan(transitioned_rows, growth_inventory)
    transitioned = next(row for row in transitioned_rows
                        if f"[{extra_id}]" in row[0])
    check(transitioned[3] == "not recorded",
          "unknown usage became zero during grouped lifecycle transition")
    print("OK: test_grouped_plan_source_fidelity")


def test_grouped_plan_rejections():
    source = (ROOT / PLAN_PATH).read_text(encoding="utf-8")
    source_path = PLAN_PATH
    base_rows, inventory = grouped_plan_fixture_rows()

    def source_for(rows):
        return grouped_plan_source_fixture(
            source, fixture_groups(rows), source_path)

    def reject_fixture(mutator, diagnostic):
        fixture_rows = [row[:] for row in base_rows]
        mutator(fixture_rows)
        candidate = source_for(fixture_rows)
        assert_rejected(
            lambda: validate_live_plan(
                ticket_table_rows_from_source(candidate, source_path), inventory),
            diagnostic)

    reject_fixture(lambda rows: rows.pop(1), "missing ticket row")
    reject_fixture(lambda rows: rows.append(rows[0][:]), "duplicate canonical ID")
    reject_fixture(
        lambda rows: rows.append([
            "[Feature-T999999](tickets/Feature-T999999.md)", "to-do",
            "Unexpected", "not recorded"]),
        "unexpected row without a specification")
    reject_fixture(lambda rows: rows[1].__setitem__(0, "Feature-T901"),
                   "missing or wrong specification link")
    reject_fixture(
        lambda rows: rows[1].__setitem__(
            0, rows[1][0].replace(
                "tickets/Feature-T901.md", "tickets/done/Feature-T901.md")),
        "missing or wrong specification link")
    reject_fixture(lambda rows: rows[1].pop(), "invalid table shape")
    reject_fixture(lambda rows: rows[1].append("extra"), "invalid table shape")
    reject_fixture(lambda rows: rows[1].__setitem__(3, "0"), "invalid cost display")
    reject_fixture(lambda rows: rows[1].__setitem__(1, "done"),
                   "specification link/status mismatch")

    full_fixture = source_for(base_rows)
    full_lines, full_header, full_end = ticket_section_table_span(
        full_fixture, source_path)
    first_group_end = next(
        index for index in range(full_header + 2, full_end)
        if not full_lines[index].strip() and index + 1 < full_end
        and full_lines[index + 1].startswith("| "))
    truncated = "\n".join(
        full_lines[:first_group_end] + full_lines[full_end:])
    assert_rejected(
        lambda: validate_live_plan(
            ticket_table_rows_from_source(truncated, source_path), inventory),
        "missing ticket row")

    wrong_section_rows = [row[:] for row in base_rows if not row[0].startswith("[Bug-")]
    wrong_section = grouped_plan_source_fixture(
        source, fixture_groups(wrong_section_rows), source_path)
    wrong_section = wrong_section.replace(
        "## Compliance checks\n\n",
        "## Compliance checks\n\n"
        "| [Bug-T901](tickets/Bug-T901.md) | to-do | Outside Tickets | not recorded |\n\n",
        1)
    assert_rejected(
        lambda: validate_live_plan(
            ticket_table_rows_from_source(wrong_section, source_path), inventory),
        "missing ticket row")
    print("OK: test_grouped_plan_rejections")


def test_grouped_plan_history_and_boundaries():
    source = (ROOT / PLAN_PATH).read_text(encoding="utf-8")
    _, live_inventory = live_fixture()
    _, synthetic_inventory = grouped_plan_fixture_rows()
    extra_id = "Optimization-T903"
    extra_path = f"tickets/{extra_id}.md"
    synthetic_inventory[extra_id] = extra_path
    synthetic_rows, _ = grouped_plan_fixture_rows()
    synthetic_rows.append([f"[{extra_id}]({extra_path})", "to-do",
                           "History boundary fixture", "not recorded"])
    grown_source = grouped_plan_source_fixture(
        source, fixture_groups(synthetic_rows), PLAN_PATH)
    grown_rows = ticket_table_rows_from_source(grown_source, PLAN_PATH)
    validate_live_plan(grown_rows, synthetic_inventory)
    check(HISTORICAL_REVISION == "7e0402f6fff8f4d81ef7bfcad927c7f2902afbc0"
          and live_inventory
          and PLAN_COSTS["Agent-T6"] == "not recorded"
          and PLAN_COSTS["Agent-T7"] == "not recorded",
          "live grouped rows changed historical revision or incomplete provenance")
    validate_historical_snapshot(historical_snapshot())
    print("OK: test_grouped_plan_history_and_boundaries")


def historical_file(path, revision=HISTORICAL_REVISION):
    result = subprocess.run(["git", "show", f"{revision}:{path}"], cwd=ROOT,
                            text=True, capture_output=True, check=False)
    check(result.returncode == 0,
          f"required historical input unavailable: {revision}:{path}; "
          "restore the pinned Git objects (do not substitute HEAD): "
          + result.stderr.strip())
    return result.stdout


def historical_snapshot():
    result = subprocess.run(
        ["git", "ls-tree", "-r", "--name-only", HISTORICAL_REVISION],
        cwd=ROOT, text=True, capture_output=True, check=False)
    check(result.returncode == 0,
          f"pinned revision unavailable: {HISTORICAL_REVISION}; restore Git objects")
    available = set(result.stdout.splitlines())
    snapshot = {path: historical_file(path)
                for path in (PLAN_PATH, HISTORICAL_RUN_INDEX, HISTORICAL_AUDIT_INDEX)}
    for row in text_table_rows(snapshot[PLAN_PATH], "| Ticket |")[2:]:
        path = linked_path(PLAN_PATH, row[0])
        snapshot[path] = historical_file(path)
    for index, header in ((HISTORICAL_RUN_INDEX, "| Ticket ID |"),
                          (HISTORICAL_AUDIT_INDEX, "| Check ID |")):
        for row in text_table_rows(snapshot[index], header)[2:]:
            path = linked_path(index, row[3])
            snapshot[path] = historical_file(path)
    for path in ("harness/tickets/Agent-T8.md", "harness/tickets/done/Agent-T8.md"):
        if path in available:
            snapshot[path] = historical_file(path)
    return snapshot


def snapshot_read(snapshot, path):
    check(path in snapshot,
          f"required historical input unavailable: {HISTORICAL_REVISION}:{path}")
    return snapshot[path]


def validate_historical_snapshot(snapshot):
    read = lambda path: snapshot_read(snapshot, path)
    plan_rows = text_table_rows(read(PLAN_PATH), "| Ticket |")
    check_rows = text_table_rows(read(PLAN_PATH), "| Check |")
    run_rows = text_table_rows(read(HISTORICAL_RUN_INDEX), "| Ticket ID |")
    audit_rows = text_table_rows(read(HISTORICAL_AUDIT_INDEX), "| Check ID |")

    check(len(plan_rows) == 27, "expected ticket header, divider, and 25 ticket rows")
    ticket_data = plan_rows[2:]
    check(len(ticket_data) == 25, "all one-off plan rows must remain present")
    check(len({row[0] for row in ticket_data}) == 25, "duplicate/missing ticket row")
    check(all(len(row) == 4 and DISPLAY.fullmatch(row[3]) for row in ticket_data),
          "every plan cost must use the exact display convention")
    actual_plan = {re.search(r"\[([^]]+)\]", row[0]).group(1): row[3]
                   for row in ticket_data}
    check(actual_plan == PLAN_COSTS, "historical ticket costs differ from evidence fixture")
    preserved_plan = plan_preservation_rows(
        plan_rows, "harness/tickets/Agent-T8.md" in snapshot,
        "harness/tickets/done/Agent-T8.md" in snapshot)
    for row in ticket_data:
        read(linked_path(PLAN_PATH, row[0]))

    check(len(run_rows) == 15, "expected archived-run header, divider, and 13 rows")
    run_data = run_rows[2:]
    check(len(run_data) == 13, "all archived one-off runs must remain indexed")
    check({row[0]: row[6] for row in run_data} == ARCHIVE_COSTS,
          "archived run costs differ from reconstructed evidence fixture")
    check(all(len(row) == 7 and DISPLAY.fullmatch(row[6]) for row in run_data),
          "archived run cost uses an invalid display value")
    for row in run_data:
        evidence = read(linked_path(HISTORICAL_RUN_INDEX, row[3])).lower()
        indexed_cost = row[6]
        if indexed_cost == "not recorded":
            check(not re.search(r"(?:token estimate|estimated tokens|tokens \(estimate\))",
                                evidence),
                  f"{row[0]} is unrecorded despite an explicit run estimate")
        else:
            expected_count = indexed_cost.split()[0].replace(",", "")
            check(expected_count in evidence.replace(",", "")
                  and "estimate" in evidence,
                  f"{row[0]} cost/provenance is not supported by linked run evidence")

    check(len(audit_rows) == 6, "expected audit header, divider, and four audit rows")
    check(all(len(row) == 7 and row[6] == "not recorded" for row in audit_rows[2:]),
          "audit costs must remain separate and unrecorded")
    for row in audit_rows[2:]:
        read(linked_path(HISTORICAL_AUDIT_INDEX, row[3]))
    check(fingerprint(preserved_plan)
          == INTEGRITY_SHA256["plan_ticket_fields"],
          "plan ticket identity/status/specification fields changed")
    check(fingerprint(check_rows) == INTEGRITY_SHA256["compliance_ledger"],
          "Compliance ledger fields changed")
    check(fingerprint([row[:-1] for row in run_rows])
          == INTEGRITY_SHA256["archive_run_fields"],
          "archived-run non-cost fields changed")
    check(fingerprint([row[:-1] for row in audit_rows])
          == INTEGRITY_SHA256["archive_audit_fields"],
          "archived-audit non-cost fields changed")


def test_historical_snapshot_integrity():
    check(HISTORICAL_RUN_INDEX != RUN_INDEX and HISTORICAL_AUDIT_INDEX != AUDIT_INDEX,
          "pinned and live archive index paths must stay distinct")
    snapshot = historical_snapshot()
    check(HISTORICAL_RUN_INDEX in snapshot and HISTORICAL_AUDIT_INDEX in snapshot
          and RUN_INDEX not in snapshot and AUDIT_INDEX not in snapshot,
          "historical snapshot must use pinned pre-relocation index paths")
    validate_historical_snapshot(snapshot)
    test_plan_closeout_preservation(snapshot)
    cost_change = dict(snapshot)
    cost_change[PLAN_PATH] = cost_change[PLAN_PATH].replace(
        "6,000 tokens (estimated)", "6,001 tokens (estimated)", 1)
    assert_rejected(lambda: validate_historical_snapshot(cost_change),
                    "historical ticket costs differ")
    field_change = dict(snapshot)
    rows = text_table_rows(snapshot[HISTORICAL_RUN_INDEX], "| Ticket ID |")
    field_change[HISTORICAL_RUN_INDEX] = field_change[HISTORICAL_RUN_INDEX].replace(
        rows[2][1], "2099-01-01 00:00", 1)
    assert_rejected(lambda: validate_historical_snapshot(field_change),
                    "archived-run non-cost fields changed")
    assert_rejected(
        lambda: historical_file(PLAN_PATH, "0" * 40),
        "required historical input unavailable")
    assert_rejected(
        lambda: historical_file("harness/runs/missing-token-cost-evidence.md"),
        "required historical input unavailable")
    missing = dict(snapshot)
    evidence_path = linked_path(HISTORICAL_RUN_INDEX, rows[2][3])
    del missing[evidence_path]
    assert_rejected(lambda: validate_historical_snapshot(missing),
                    "required historical input unavailable")

    # Disposable live growth/ledger updates must not rebase frozen expectations.
    live_rows = table_rows(ROOT / RUN_INDEX, "| Ticket ID |")
    extra = live_rows[2][:]
    extra[1] = "2099-01-01 00:00"
    extra[6] = "not recorded"
    validate_live_archive(live_rows + [extra], RUN_INDEX,
                          lambda path: (ROOT / path).read_text(encoding="utf-8"))
    ledger = table_rows(ROOT / PLAN_PATH, "| Check |")
    ledger = [row[:] for row in ledger]
    ledger[2][-1] += " (ordinary live update)"
    live_plan = (ROOT / PLAN_PATH).read_text(encoding="utf-8")
    updated = live_plan.replace(
        "\n".join("| " + " | ".join(row) + " |" for row in
                  table_rows(ROOT / PLAN_PATH, "| Check |")),
        "\n".join("| " + " | ".join(row) + " |" for row in ledger))
    check(text_table_rows(updated, "| Check |") == ledger,
          "live ledger update fixture did not apply")
    validate_live_plan(ticket_table_rows_from_source(updated, PLAN_PATH),
                       specification_inventory(ROOT))
    validate_historical_snapshot(snapshot)
    test_incomplete_t6_t7_provenance()


def test_live_indexes_and_preservation():
    rows, inventory = live_fixture()
    for index, header in ((RUN_INDEX, "| Ticket ID |"),
                          (AUDIT_INDEX, "| Check ID |")):
        validate_live_archive(
            table_rows(ROOT / index, header), index,
            lambda path: (ROOT / path).read_text(encoding="utf-8"))
    plan = ROOT / PLAN_PATH
    aliases = {}
    for row in table_rows(plan, "| Retired ID and former path"):
        if row[0].startswith("`FL-"):
            retired = re.match(r"`([^`]+)`", row[0]).group(1)
            canonical = re.search(r"\[([^]]+)\]", row[1]).group(1)
            aliases[retired] = canonical
    check(aliases == {
        "FL-T1": "Feature-T1", "FL-T2": "Feature-T2", "FL-T3": "Bug-T1",
        "FL-T4": "Bug-T2", "FL-T5": "Bug-T3", "FL-T6": "Bug-T4",
        "FL-T7": "Bug-T5",
    }, "legacy resolution must come only from the explicit plan mapping")
    return aliases, set(inventory)


def test_contract_and_fixtures(aliases, canonical_ids):
    contract = (ROOT / "harness/roles/orchestrator.md").read_text(encoding="utf-8")
    required_contract = (
        'Use exactly one `token_usage` object with `count`, `unit: "tokens"`, '
        '`provenance`, and a concise `source`',
        "every associated implementation run exactly once",
        "If any associated run's value is absent or ambiguous",
        "Keep audit costs in the separate audit index only",
        "Resolve retired run IDs only through the explicit mapping",
    )
    check(all(text in contract for text in required_contract),
          "Orchestrator closeout contract is missing a tested rule")

    for record in METRICS_FIXTURE:
        check(record["unit"] == "tokens" and isinstance(record["source"], str)
              and record["source"], "fixture metrics lack unit/source provenance")
        if record["count"] is None:
            check(record["provenance"] == "not recorded",
                  "missing usage must be explicitly not recorded")
        else:
            check(record["provenance"] in {"actual", "estimate"}
                  and isinstance(record["count"], int),
                  "recorded fixture count must be an integer with provenance")
    check(display_total(METRICS_FIXTURE, "Agent-T90", aliases, canonical_ids)
          == EXPECTED_CLOSEOUTS["Agent-T90"], "actual closeout fixture mismatch")
    check(display_total(METRICS_FIXTURE, "Agent-T91", aliases, canonical_ids)
          == EXPECTED_CLOSEOUTS["Agent-T91"], "estimate closeout fixture mismatch")
    check(display_total(METRICS_FIXTURE, "Agent-T92", aliases, canonical_ids)
          == EXPECTED_CLOSEOUTS["Agent-T92"],
          "failed attempt plus continuation must aggregate exactly once")
    check(display_total(METRICS_FIXTURE, "Agent-T93", aliases, canonical_ids)
          == EXPECTED_CLOSEOUTS["Agent-T93"], "missing usage must not become zero")
    check(display_total(METRICS_FIXTURE, "Agent-T7", aliases, canonical_ids)
          == EXPECTED_CLOSEOUTS["Agent-T7"],
          "similar ticket suffixes must not combine")
    check(resolve_ticket("FL-T1", aliases, canonical_ids) == "Feature-T1",
          "explicit legacy alias did not resolve")
    check(resolve_ticket("FL-T9", aliases, canonical_ids) is None,
          "unknown legacy ID must not be inferred")
    check(display_total(METRICS_FIXTURE, "Compliance-01", aliases, canonical_ids)
          == "not recorded", "audit usage must not enter one-off aggregation")

    duplicate = METRICS_FIXTURE + [METRICS_FIXTURE[0]]
    try:
        display_total(duplicate, "Agent-T90", aliases, canonical_ids)
    except ValueError:
        pass
    else:
        raise AssertionError("a duplicate retry/run ID was counted twice")

    ambiguous = [dict(METRICS_FIXTURE[0], count=None, provenance="not recorded",
                      source="conflicting source data")]
    check(display_total(ambiguous, "Agent-T90", aliases, canonical_ids)
          == "not recorded", "ambiguous usage must not produce a partial total")


def test_exact_scope_gate():
    gate = ROOT / "harness/gates/commit-scope.java"
    gate_text = gate.read_text(encoding="utf-8")
    check(f'"{DECLARED_TEST_PATH}"' in gate_text,
          "durable test path is not exactly declared by commit-scope")
    with tempfile.TemporaryDirectory(prefix="token-cost-scope-") as directory:
        temporary = Path(directory)
        changed = temporary / "changed.txt"
        allowances = temporary / "allowances.txt"

        changed.write_text(DECLARED_TEST_PATH + "\n", encoding="utf-8")
        allowances.write_text(DECLARED_TEST_PATH + "\n", encoding="utf-8")
        accepted = subprocess.run(
            ["java", str(gate), str(changed), str(allowances)],
            cwd=ROOT, text=True, capture_output=True, check=False)
        check(accepted.returncode == 0,
              "exact declared test path was rejected: " + accepted.stderr)

        allowances.write_text("", encoding="utf-8")
        rejected = subprocess.run(
            ["java", str(gate), str(changed), str(allowances)],
            cwd=ROOT, text=True, capture_output=True, check=False)
        check(rejected.returncode != 0,
              "test path was accepted without its exact ticket allowance")

        allowances.write_text("harness/gates/\n", encoding="utf-8")
        prefix = subprocess.run(
            ["java", str(gate), str(changed), str(allowances)],
            cwd=ROOT, text=True, capture_output=True, check=False)
        check(prefix.returncode != 0,
              "directory-prefix allowance broadened the scope declaration")

        changed.write_text("harness/gates/token-cost-test-neighbor.py\n",
                           encoding="utf-8")
        allowances.write_text("harness/gates/token-cost-test-neighbor.py\n",
                              encoding="utf-8")
        neighbor = subprocess.run(
            ["java", str(gate), str(changed), str(allowances)],
            cwd=ROOT, text=True, capture_output=True, check=False)
        check(neighbor.returncode != 0,
              "unrelated neighboring path broadened the scope declaration")


def test_incomplete_t6_t7_provenance():
    # These are all associated T6/T7 runs currently present. Each count is a
    # partial Orchestrator-session estimate; delegated or full-run usage is
    # absent, so none can support a complete ticket aggregate.
    run_estimates = {
        "Agent-T6-20261109-1101/run.md": 10000,
        "Agent-T6-20261109-1113/run.md": 90000,
        "Agent-T6-20261109-1231/run.md": 18000,
        "Agent-T7-20261109-1257/log.md": 8000,
        "Agent-T7-20261109-1303/log.md": 5000,
        "Agent-T7-20261109-1306/log.md": 6000,
        "Agent-T7-20261109-1312/log.md": 13000,
        "Agent-T7-20261109-1408/run.log": 12000,
    }
    for relative_path, expected_count in run_estimates.items():
        evidence = (ROOT / "harness/archive/runs" / relative_path).read_text(
            encoding="utf-8").lower()
        check(str(expected_count) in evidence.replace(",", ""),
              f"missing associated-run estimate evidence: {relative_path}")
        check("estimate" in evidence,
              f"associated run is not explicitly an estimate: {relative_path}")
    check(PLAN_COSTS["Agent-T6"] == "not recorded"
          and PLAN_COSTS["Agent-T7"] == "not recorded",
          "partial Orchestrator estimates cannot be ticket totals")


def main():
    aliases, canonical_ids = test_live_indexes_and_preservation()
    print("OK: live plan membership and archive structure/evidence/cost displays")
    for scenario in (test_live_plan_growth, test_live_plan_rejections,
                     test_historical_snapshot_integrity,
                     test_grouped_plan_source_fidelity,
                     test_grouped_plan_rejections,
                     test_grouped_plan_history_and_boundaries):
        scenario()
        if scenario not in (test_grouped_plan_source_fidelity,
                            test_grouped_plan_rejections,
                            test_grouped_plan_history_and_boundaries):
            print(f"OK: {scenario.__name__}")
    canonical_ids.update({"Agent-T90", "Agent-T91", "Agent-T92", "Agent-T93"})
    test_contract_and_fixtures(aliases, canonical_ids)
    test_exact_scope_gate()
    print("OK: token-cost index, provenance, aggregation, audit, and scope fixtures")


if __name__ == "__main__":
    main()
