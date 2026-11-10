#!/usr/bin/env python3
"""Static ticket-type contract and synthetic Optimization token-cost regression."""

from __future__ import annotations

import importlib.util
import re
import sys
from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]
CONSUMERS = {
    "plan": "harness/plan.md",
    "template": "harness/templates/ticket.md",
    "auditor": "harness/roles/auditor.md",
    "ticket author": "harness/roles/ticket-author.md",
    "orchestrator": "harness/roles/orchestrator.md",
    "implementor": "harness/roles/implementor.md",
    "learner": "harness/roles/learner.md",
    "archiver": "harness/roles/archiver.md",
}
ONE_OFF_FORMS = (
    "Agent-T<n>",
    "Feature-T<n>",
    "Bug-T<n>",
    "Dev-T<n>",
    "Optimization-T<n>",
)
CLASSIFICATION = re.compile(
    r"Optimization(?:-T<n>)?\x60? improves performance, resource use, or "
    r"efficiency; correcting defective existing behavior remains Bug",
    re.IGNORECASE,
)


def load_documents() -> dict[str, str]:
    return {
        name: (ROOT / path).read_text(encoding="utf-8")
        for name, path in CONSUMERS.items()
    }


def contract_failures(documents: dict[str, str]) -> list[str]:
    failures: list[str] = []
    for name in CONSUMERS.keys() - {"archiver"}:
        text = documents.get(name, "")
        for ticket_form in ONE_OFF_FORMS:
            if ticket_form not in text:
                failures.append(f"{name}: missing explicit {ticket_form} identifier")
        if not CLASSIFICATION.search(text):
            failures.append(
                f"{name}: Optimization classification or Bug distinction is missing/conflicting"
            )
        lowered = text.lower()
        if "compliance" not in lowered:
            failures.append(f"{name}: Compliance lifecycle distinction is missing")

    plan = documents.get("plan", "")
    if "independently" not in plan or "next unused positive integer" not in plan:
        failures.append("plan: independent positive ID allocation rule is missing")
    if "Optimization ticket rows follow Dev rows" not in plan:
        failures.append("plan: Optimization group must follow the other one-off groups")

    for name in ("template", "auditor", "ticket author"):
        text = documents.get(name, "")
        if "independently" not in text or "positive integer" not in text:
            failures.append(f"{name}: independent positive ID allocation is missing")

    for name in ("orchestrator", "implementor", "learner"):
        text = documents.get(name, "")
        if "exact Optimization ID" not in text:
            failures.append(f"{name}: exact Optimization run/lesson identity is not preserved")

    archiver = documents.get("archiver", "")
    if not re.search(
        r"\(\(Agent\|Feature\|Bug\|Dev\|Optimization\|FL\)-T\[1-9\]\[0-9\]\*"
        r"\|Compliance-\[0-9\]\{2\}\)",
        archiver,
    ):
        failures.append("archiver: strict one-off/Compliance ID parser is inconsistent")
    if "ordinary one-off runs in the `runs` partition, not Compliance audits" not in archiver:
        failures.append("archiver: Optimization must remain in the one-off runs partition")
    return failures


def import_token_cost_helpers():
    sys.dont_write_bytecode = True
    path = ROOT / "harness/gates/token-cost-test.py"
    spec = importlib.util.spec_from_file_location("flightlog_token_cost_test", path)
    if spec is None or spec.loader is None:
        raise AssertionError("could not load token-cost helper module")
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


def test_synthetic_optimization_costs() -> None:
    helpers = import_token_cost_helpers()
    ticket_open = "Optimization-T902"
    ticket_done = "Optimization-T903"
    canonical_ids = {ticket_open, ticket_done}
    aliases: dict[str, str] = {}

    if helpers.resolve_ticket(ticket_open, aliases, canonical_ids) != ticket_open:
        raise AssertionError("open synthetic Optimization ID did not resolve canonically")
    if helpers.resolve_ticket(ticket_done, aliases, canonical_ids) != ticket_done:
        raise AssertionError("done synthetic Optimization ID did not resolve canonically")
    if helpers.resolve_ticket("Optimization-T904", aliases, canonical_ids) is not None:
        raise AssertionError("unknown synthetic Optimization ID resolved without a plan entry")

    records = [
        {
            "ticket_id": ticket_open,
            "run_id": f"{ticket_open}-20261110-0900",
            "count": 125,
            "unit": "tokens",
            "provenance": "actual",
            "source": "synthetic open run",
        },
        {
            "ticket_id": ticket_open,
            "run_id": f"{ticket_open}-20261110-0910",
            "count": 250,
            "unit": "tokens",
            "provenance": "estimate",
            "source": "synthetic continuation",
        },
        {
            "ticket_id": ticket_done,
            "run_id": f"{ticket_done}-20261110-0920",
            "count": 900,
            "unit": "tokens",
            "provenance": "actual",
            "source": "synthetic separate ticket",
        },
    ]
    total = helpers.display_total(records, ticket_open, aliases, canonical_ids)
    if total != "375 tokens (estimated)":
        raise AssertionError(f"synthetic Optimization aggregation returned {total!r}")
    other_total = helpers.display_total(records, ticket_done, aliases, canonical_ids)
    if other_total != "900 tokens (actual)":
        raise AssertionError("synthetic Optimization IDs were incorrectly combined")


def main() -> None:
    documents = load_documents()
    failures = contract_failures(documents)
    if failures:
        raise AssertionError("\n".join(failures))
    print("PASS: ticket types, classification, ID allocation, lifecycle, and parser are aligned")

    missing = dict(documents)
    missing["implementor"] = missing["implementor"].replace(
        "Optimization-T<n>", "Experimental-T<n>", 1
    )
    if not contract_failures(missing):
        raise AssertionError("negative control did not detect a missing Optimization declaration")
    conflicting = dict(documents)
    conflicting["ticket author"] = conflicting["ticket author"].replace(
        "correcting defective existing behavior remains Bug",
        "correcting defective existing behavior remains Optimization",
        1,
    )
    if not contract_failures(conflicting):
        raise AssertionError("negative control did not detect conflicting classification")
    print("PASS: negative controls reject missing and conflicting Optimization declarations")

    test_synthetic_optimization_costs()
    print("PASS: synthetic Optimization canonical-ID resolution and token aggregation")
    print(
        "LIMITATION: static contract checks and synthetic records do not prove live agent behavior."
    )
    print("OK: ticket-type contract regression")


if __name__ == "__main__":
    main()
