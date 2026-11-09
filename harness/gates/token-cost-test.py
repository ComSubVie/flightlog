#!/usr/bin/env python3
"""Durable deterministic contract and index tests for token-cost closeout."""

import hashlib
import re
import subprocess
import tempfile
from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]
DISPLAY = re.compile(r"(?:[0-9][0-9,]* tokens \((?:actual|estimated)\)|not recorded)\Z")
DECLARED_TEST_PATH = "harness/gates/token-cost-test.py"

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
    lines = path.read_text(encoding="utf-8").splitlines()
    start = next(i for i, line in enumerate(lines) if line.startswith(header))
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


def test_plan_closeout_preservation():
    rows = table_rows(ROOT / "harness/plan.md", "| Ticket |")
    baseline = plan_preservation_rows(
        rows, (ROOT / "harness/tickets/Agent-T8.md").is_file(),
        (ROOT / "harness/tickets/done/Agent-T8.md").is_file())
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


def test_live_indexes_and_preservation():
    plan = ROOT / "harness/plan.md"
    run_index = ROOT / "harness/runs/archive/runs/README.md"
    audit_index = ROOT / "harness/runs/archive/audits/README.md"
    plan_rows = table_rows(plan, "| Ticket |")
    check_rows = table_rows(plan, "| Check |")
    run_rows = table_rows(run_index, "| Ticket ID |")
    audit_rows = table_rows(audit_index, "| Check ID |")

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
        plan_rows, (ROOT / "harness/tickets/Agent-T8.md").is_file(),
        (ROOT / "harness/tickets/done/Agent-T8.md").is_file())

    check(len(run_rows) == 15, "expected archived-run header, divider, and 13 rows")
    run_data = run_rows[2:]
    check(len(run_data) == 13, "all archived one-off runs must remain indexed")
    check({row[0]: row[6] for row in run_data} == ARCHIVE_COSTS,
          "archived run costs differ from reconstructed evidence fixture")
    check(all(len(row) == 7 and DISPLAY.fullmatch(row[6]) for row in run_data),
          "archived run cost uses an invalid display value")
    for row in run_data:
        evidence_link = re.search(r"\]\(([^)]+)\)", row[3])
        check(evidence_link is not None, f"{row[0]} has no evidence link")
        evidence_path = (run_index.parent / evidence_link.group(1)).resolve()
        check(evidence_path.is_file(), f"{row[0]} evidence link is missing")
        evidence = evidence_path.read_text(encoding="utf-8").lower()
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
    return aliases, set(actual_plan)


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
        evidence = (ROOT / "harness/runs" / relative_path).read_text(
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
    test_plan_closeout_preservation()
    canonical_ids.update({"Agent-T90", "Agent-T91", "Agent-T92", "Agent-T93"})
    test_contract_and_fixtures(aliases, canonical_ids)
    test_exact_scope_gate()
    test_incomplete_t6_t7_provenance()
    print("OK: token-cost index, provenance, aggregation, audit, and scope fixtures")


if __name__ == "__main__":
    main()
