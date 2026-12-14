"""Tests for tools/aeroclub_sync.py. Every input is synthetic; no network access beyond 127.0.0.1."""

import contextlib
import http.server
import io
import json
import os
import subprocess
import sys
import tempfile
import threading
import time
import unittest

sys.dont_write_bytecode = True
HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import aeroclub_sync as tool  # noqa: E402

CLI = os.path.join(HERE, "aeroclub_sync.py")
SENTINEL = "SENTINEL-PRIVATE-VALUE-9f3a"
FORBIDDEN_FRAGMENTS = (SENTINEL, "iban", "email", "telefon")


def club(club_id, name, lat, lng, **extra):
    data = {"id": club_id, "vereinsnummer": "V" + str(club_id), "zvr": "Z" + str(club_id), "vereinsname": name,
            "oda_lat": lat, "oda_lng": lng, "oda_link": None, "homepage": None,
            "iban": SENTINEL, "email": SENTINEL, "telefon": SENTINEL, "kontoinhaber": SENTINEL}
    data.update(extra)
    # The marker position is a fallback that must never be used.
    return {"lat": "11.111", "lng": "22.222", "venue": "Venue " + name, "data": data}


def source_response():
    return [
        club("0001", "Alpha Club", "47.5", "13.5", oda_link="https://oda.example/alpha"),
        club("0002", "Beta Club", "48.0", "14.0", oda_link="https://oda.example/beta",
             homepage="https://beta.example"),
        club("0003", "Gamma Club", "", ""),
        club("0004", "Delta Club", "0", "0"),
        club("0005", "Epsilon Club", "95", "13"),
        club("0006", "Zeta Club", "abc", "13"),
        club("0007", "Eta Club", "47.0", "13.0", homepage="https://eta.example"),
        club("0008", "Theta Club", "46.5", "13.1", homepage="javascript:alert(1)"),
        club("0008", "Theta Club Second Site", "46.6", "13.2"),
    ]


def airfield(key, name, lat, lng, **extra):
    record = {"key": key, "name": name, "latitude": lat, "longitude": lng, "elevationMeters": None, "types": [],
              "websiteUrl": None, "madbId": None, "ownerPilotKey": "pilot-secret", "visibility": "PRIVATE",
              "sharedPilotKeys": ["pilot-x"], "aeroclub": None}
    record.update(extra)
    if extra.get("aeroclub") and "visibility" not in extra:
        record["visibility"] = "PUBLIC"  # a linked airfield is always public
    return record


def linked(club_id, name, lat, lng, website=None, **identity):
    return {"clubId": club_id, "vereinsnummer": identity.get("vereinsnummer", "V" + club_id),
            "zvr": identity.get("zvr", "Z" + club_id), "odaLink": website, "homepage": None,
            "baseline": {"name": name, "latitude": lat, "longitude": lng, "websiteUrl": website}}


def backup_document(airfields):
    document = {"formatVersion": 1}
    for name in tool.COLLECTIONS:
        document[name] = []
    document["users"] = [{"username": "admin", "passwordHash": SENTINEL}]
    document["flights"] = [{"note": SENTINEL}]
    document["airfields"] = airfields
    return document


class Workspace:
    def __init__(self, test):
        self.directory = tempfile.mkdtemp(prefix="aeroclub-sync-test-")
        test.addCleanup(self.cleanup)

    def cleanup(self):
        for name in os.listdir(self.directory):
            os.unlink(os.path.join(self.directory, name))
        os.rmdir(self.directory)

    def path(self, name):
        return os.path.join(self.directory, name)

    def raw(self, name, text):
        with open(self.path(name), "w", encoding="utf-8") as handle:
            handle.write(text)

    def write(self, name, value):
        with open(self.path(name), "w", encoding="utf-8") as handle:
            json.dump(value, handle)
        return self.path(name)

    def read(self, name):
        with open(self.path(name), encoding="utf-8") as handle:
            return json.load(handle)

    def names(self):
        return sorted(os.listdir(self.directory))


def run(*args):
    result = subprocess.run([sys.executable, CLI] + [str(a) for a in args], capture_output=True, text=True,
                            timeout=60)
    return result


def run_with_env(env_extra, *args):
    env = dict(os.environ, **env_extra)
    return subprocess.run([sys.executable, CLI] + [str(a) for a in args], capture_output=True, env=env,
                          timeout=60)


def strict_json(text):
    """Parse like a strict (RFC 8259) consumer: NaN, Infinity and -Infinity are errors."""
    def refuse(token):
        raise ValueError("non-standard JSON token " + token)
    return json.loads(text, parse_constant=refuse)


def assert_sanitized_failure(test, result, *secrets):
    """A failure through the tool's own error channel: exit 1, an error line, no traceback, no values."""
    test.assertEqual(1, result.returncode, result.stdout + result.stderr)
    test.assertTrue(result.stderr.startswith("error: "), result.stderr)
    test.assertNotIn("Traceback", result.stderr)
    test.assertEqual("", result.stdout)
    for secret in (SENTINEL,) + secrets:
        test.assertNotIn(secret, result.stdout + result.stderr)
    return result


class Flow:
    """Drives the real CLI for one review."""

    def __init__(self, test, airfields, response=None):
        self.test = test
        self.ws = Workspace(test)
        self.response = response or source_response()
        self.ws.write("response.json", self.response)
        self.backup = self.ws.write("backup.json", backup_document(airfields))
        self.snapshot = self.ws.path("snapshot.json")
        self.review = self.ws.path("review.json")
        self.out = self.ws.path("merge.json")
        self.ok(run("snapshot", "--response-file", self.ws.path("response.json"), "--out", self.snapshot))
        self.ok(run("review", "start", "--snapshot", self.snapshot, "--backup", self.backup, "--out", self.review))

    def ok(self, result):
        self.test.assertEqual(0, result.returncode, result.stderr)
        return result

    def fail(self, result, fragment):
        self.test.assertEqual(1, result.returncode, result.stdout + result.stderr)
        self.test.assertIn(fragment, result.stderr)
        return result

    def decide(self, entry, action, *extra):
        return run("review", "decide", self.review, "--entry", entry, "--action", action, *extra)

    def skip_all_except(self, keep=()):
        for entry in self.ws.read("review.json")["entries"]:
            if entry["id"] not in keep:
                self.ok(self.decide(entry["id"], "skip"))

    def finalize(self, confirm=True):
        args = ["review", "finalize", self.review, "--snapshot", self.snapshot, "--backup", self.backup]
        return run(*(args + (["--confirm"] if confirm else [])))

    def generate(self, out=None):
        return run("generate", "--review", self.review, "--snapshot", self.snapshot, "--backup", self.backup,
                   "--out", out or self.out)


class SourceBoundaryTest(unittest.TestCase):
    def test_mapping_flags_and_exclusion(self):
        snapshot = tool.sanitize_source(source_response())
        by_id = {entry["id"]: entry for entry in snapshot["entries"]}
        self.assertEqual("Alpha Club", by_id["0001"]["name"])
        self.assertEqual((47.5, 13.5), (by_id["0001"]["latitude"], by_id["0001"]["longitude"]))
        self.assertEqual("0001", by_id["0001"]["clubId"])
        self.assertEqual("V0001", by_id["0001"]["vereinsnummer"])
        self.assertEqual("missing", by_id["0003"]["coordinateProblem"])
        self.assertEqual("zero_zero", by_id["0004"]["coordinateProblem"])
        self.assertEqual("out_of_range", by_id["0005"]["coordinateProblem"])
        self.assertEqual("malformed", by_id["0006"]["coordinateProblem"])
        self.assertEqual("https://oda.example/beta", by_id["0002"]["odaLink"])
        self.assertEqual("https://beta.example", by_id["0002"]["homepage"])
        self.assertIsNone(by_id["0008"]["homepage"])
        self.assertIn("unsafe_url", by_id["0008"]["sourceFlags"])
        self.assertIn("0008#2", by_id)
        serialized = json.dumps(snapshot)
        for fragment in FORBIDDEN_FRAGMENTS:
            self.assertNotIn(fragment, serialized.lower() if fragment != SENTINEL else serialized)
        self.assertNotIn("11.111", serialized)
        self.assertNotIn("Venue", serialized)

    def test_malformed_and_incomplete_responses_fail(self):
        for payload in ({}, [], "text", [1], [{"data": {"vereinsname": "x"}}], [{"data": {"id": "1"}}],
                        [{"data": {"id": True, "vereinsname": "x"}}], [{"data": {"id": "1", "vereinsname": 5}}]):
            with self.assertRaises(tool.ToolError):
                tool.sanitize_source(payload)

    def test_snapshot_command_failures_leave_no_files(self):
        ws = Workspace(self)
        ws.write("bad.json", {"unexpected": True})
        result = run("snapshot", "--response-file", ws.path("bad.json"), "--out", ws.path("snapshot.json"))
        assert_sanitized_failure(self, result)
        self.assertEqual(["bad.json"], ws.names())
        with open(ws.path("garbage.json"), "w") as handle:
            handle.write("not json " + SENTINEL)
        result = run("snapshot", "--response-file", ws.path("garbage.json"), "--out", ws.path("snapshot.json"))
        assert_sanitized_failure(self, result)
        self.assertNotIn("snapshot.json", ws.names())

    def test_existing_output_is_never_overwritten(self):
        ws = Workspace(self)
        ws.write("response.json", source_response())
        ws.write("snapshot.json", {"keep": "me"})
        result = run("snapshot", "--response-file", ws.path("response.json"), "--out", ws.path("snapshot.json"))
        self.assertEqual(1, result.returncode)
        self.assertEqual({"keep": "me"}, ws.read("snapshot.json"))
        self.assertEqual(["response.json", "snapshot.json"], ws.names())

    def test_url_safety(self):
        for good in ("https://example.org/a", "http://example.org:8080/x?y=1", "HTTPS://Example.org",
                     "https://x.example/\u00e4", "https://x.example/%C3%A4", "https://x.example/p?q=[1]#f[1]",
                     "https://example.org./", "https://x.example:/"):
            self.assertEqual(good, tool.safe_url(good))
        for bad in ("javascript:alert(1)", "ftp://example.org", "https://user:pw@example.org", "https://",
                    "https://exa mple.org", "https://example.org/\x00", "https://example.org:99999",
                    "https://example.org/" + "a" * 3000, None, 5):
            self.assertIsNone(tool.safe_url(bad), bad)

    def test_url_safety_matches_the_backend_uri_rule(self):
        # Each value is accepted by urllib.parse but rejected by java.net.URI in
        # AirfieldMetadata.normalizeWebsiteUrl, which the backup validator applies to every source link.
        for bad in ("https://mfc-k\u00f6flach.at/", "https://my_club.at/", "https://x.example/a|b",
                    "https://x.example/%zz", "https://x.example/%4", "https://x.example/{a}",
                    "https://x.example/a[1]", "https://x.example/a^b", "https://x.example/a\\b",
                    'https://x.example/a"b', "https://x.example/a`b", "https://x.example/<a>",
                    "https://x.example/p?q=a|b", "https://x.example/p#a#b", "https://a.1/",
                    "http://999.1.1.1/", "http://-a.example/", "http://a-.example/", "http://[zz]/",
                    "https://x.example:80a/", "http:x.example"):
            self.assertIsNone(tool.safe_url(bad), bad)

    def test_ip_literal_source_links_are_unsafe_and_domain_names_are_accepted(self):
        for bad in ("http://127.0.0.1:8080/x", "http://10.0.0.1/", "http://[::1]/x", "http://[2001:db8::1]:8080/",
                    "https://[fe80::1%en0]/", "https://[fe80::1%en-0]/", "https://[fe80::1%\u00e4]/",
                    "https://[fe80::1%]/", "http://123/", "http://1.2.3.4./"):
            self.assertIsNone(tool.safe_url(bad), bad)
        for good in ("https://example.org/", "http://localhost:8080/x", "https://sub.mfc-club.example/a"):
            self.assertEqual(good, tool.safe_url(good))
        snapshot = tool.sanitize_source([{"id": "1", "vereinsname": "Ip Club", "oda_lat": "47", "oda_lng": "13",
                                           "oda_link": "http://127.0.0.1/", "homepage": "https://ok.example/"}])
        entry = snapshot["entries"][0]
        self.assertIsNone(entry["odaLink"])
        self.assertEqual("https://ok.example/", entry["homepage"])
        self.assertIn("unsafe_url", entry["sourceFlags"])

    def test_an_existing_local_ip_website_is_untouched_by_the_source_link_rule(self):
        local = airfield("local-ip", "Alpha Club", 47.5, 13.5, websiteUrl="http://local.example:8080/field")
        flow = Flow(self, [local], [club("0001", "Alpha Club", "47.5", "13.5", oda_link="https://oda.example/alpha")])
        flow.ok(flow.decide("0001", "link", "--airfield", "local-ip", "--ack", "make_public",
                              "--resolve", "websiteUrl=local"))
        flow.ok(flow.finalize())
        flow.ok(flow.generate())
        record = flow.ws.read("merge.json")["airfields"][0]
        self.assertEqual("http://local.example:8080/field", record["websiteUrl"])
        self.assertEqual("https://oda.example/alpha", record["aeroclub"]["odaLink"])

    def test_utf16_lengths_follow_the_backend(self):
        emoji = "\U0001F600"
        prefix = "https://x.example/"
        for good in (prefix + "a" * (2048 - len(prefix)), prefix + emoji * ((2048 - len(prefix)) // 2)):
            self.assertEqual(good, tool.safe_url(good))
        for bad in (prefix + "a" * (2049 - len(prefix)), prefix + emoji * 1016, prefix + emoji * 1100):
            self.assertIsNone(tool.safe_url(bad), bad[:60])
        self.assertEqual(2048, tool.utf16_length(prefix + emoji * 1015))
        self.assertEqual(2, tool.utf16_length(emoji))

    def test_names_and_identifiers_are_measured_in_utf16_units(self):
        emoji = "\U0001F600"

        def name(value):
            return tool.sanitize_source([{"id": "1", "vereinsname": value}])["entries"][0]["name"]

        for good in ("a" * 120, emoji * 60):
            self.assertEqual(good, name(good))
        for good in ("a" * 64, emoji * 32):
            self.assertEqual(good, tool.identifier(good, False))
        for bad in ("a" * 121, emoji * 61, "a" * 119 + emoji):
            self.assertIsNone(name(bad))
        for bad in ("a" * 65, emoji * 33, "a" * 63 + emoji):
            self.assertIsNone(tool.identifier(bad, False))
            with self.assertRaises(tool.ToolError):
                tool.identifier(bad, True)

    def test_unauthorized_host_is_refused_without_a_request(self):
        for url in ("https://evil.example/ws_php/filialfinder/gmap_vereine.php",
                    "http://aeroclub.at/ws_php/filialfinder/gmap_vereine.php", "http://127.0.0.1:1/x"):
            with self.assertRaises(tool.ToolError) as caught:
                tool.fetch_source(url)
            self.assertIn("unauthorized", str(caught.exception))

    def test_http_failure_timeout_oversize_and_request_shape(self):
        seen = []

        class Handler(http.server.BaseHTTPRequestHandler):
            def log_message(self, *args):
                pass

            def do_POST(self):
                length = int(self.headers.get("Content-Length", "0"))
                seen.append((self.path, self.rfile.read(length).decode()))
                if self.path == "/fail":
                    self.send_response(503)
                    self.end_headers()
                    self.wfile.write(SENTINEL.encode())
                elif self.path == "/slow":
                    time.sleep(1.5)
                    self.send_response(200)
                    self.end_headers()
                elif self.path == "/big":
                    self.send_response(200)
                    self.end_headers()
                    self.wfile.write(b"[" + b" " * 5000 + b"]")
                elif self.path == "/redirect":
                    self.send_response(302)
                    self.send_header("Location", "http://127.0.0.1:1/")
                    self.end_headers()
                else:
                    self.send_response(200)
                    self.end_headers()
                    self.wfile.write(json.dumps(source_response()).encode())

        server = http.server.ThreadingHTTPServer(("127.0.0.1", 0), Handler)
        thread = threading.Thread(target=server.serve_forever, daemon=True)
        thread.start()
        self.addCleanup(server.server_close)
        self.addCleanup(server.shutdown)
        base = "http://127.0.0.1:%d" % server.server_port

        def fetch(path, **kwargs):
            return tool.fetch_source(base + path, allow_local_test_url=True, **kwargs)

        self.assertEqual(9, len(fetch("/ok")))
        self.assertEqual("/ok", seen[0][0])
        self.assertEqual("sparte=modellflug&bundesland=&vereinsname=", seen[0][1])
        with self.assertRaises(tool.ToolError) as caught:
            fetch("/fail")
        self.assertIn("HTTP status 503", str(caught.exception))
        self.assertNotIn(SENTINEL, str(caught.exception))
        with self.assertRaises(tool.ToolError) as caught:
            fetch("/slow", timeout=0.3)
        self.assertIn("timed out", str(caught.exception))
        with self.assertRaises(tool.ToolError) as caught:
            fetch("/big", max_bytes=1000)
        self.assertIn("larger", str(caught.exception))
        with self.assertRaises(tool.ToolError):
            fetch("/redirect")
        with self.assertRaises(tool.ToolError) as caught:
            tool.fetch_source("http://127.0.0.1:9/x", allow_local_test_url=True, timeout=1)
        self.assertIn("source", str(caught.exception))

    def test_no_madb_reference_and_help(self):
        with open(CLI, encoding="utf-8") as handle:
            text = handle.read().lower()
        self.assertNotIn("ma-db.com", text)
        self.assertNotIn("madb.", text)
        result = run("--help")
        self.assertEqual(0, result.returncode)
        for word in ("snapshot", "review", "generate", "Workflow"):
            self.assertIn(word, result.stdout)
        for sub in (["review", "decide"], ["review", "finalize"], ["generate"], ["snapshot"]):
            self.assertEqual(0, run(*(sub + ["--help"])).returncode)


SECRET_NAME = "SECRET-NAME-PART"
SECRET_ID = "SECRET-ID-PART"


class InvalidInputTest(unittest.TestCase):
    """Malformed text, unchecked snapshots and damaged decisions fail explicitly, safely and without output."""

    def snapshot_of(self, ws, response=None):
        ws.write("response.json", response or source_response())
        self.assertEqual(0, run("snapshot", "--response-file", ws.path("response.json"),
                                "--out", ws.path("snapshot.json")).returncode)
        return ws.read("snapshot.json")

    def test_unpaired_surrogates_in_the_source_response_are_handled_explicitly(self):
        for value in (SECRET_ID + "\ud800", "\udfff"):
            ws = Workspace(self)
            ws.write("response.json", [club(value, "Alpha", "47.5", "13.5")])
            result = run("snapshot", "--response-file", ws.path("response.json"), "--out", ws.path("s.json"))
            assert_sanitized_failure(self, result, SECRET_ID, "ud800", "udfff")
            self.assertIn("identifier", result.stderr)
            self.assertEqual(["response.json"], ws.names())
        # A bad name is flagged like any other unusable name; the entry stays reviewable and unselectable.
        ws = Workspace(self)
        ws.write("response.json", [club("1", SECRET_NAME + " \ud800 end", "47.5", "13.5"),
                                   club("2", "Fine", "47.6", "13.6", vereinsnummer="V\udfff", zvr="Z2")])
        result = run("snapshot", "--response-file", ws.path("response.json"), "--out", ws.path("s.json"))
        self.assertEqual(0, result.returncode, result.stderr)
        by_id = {e["id"]: e for e in ws.read("s.json")["entries"]}
        self.assertIsNone(by_id["1"]["name"])
        self.assertEqual(["invalid_name"], by_id["1"]["sourceFlags"])
        self.assertIsNone(by_id["2"]["vereinsnummer"])
        self.assertNotIn(SECRET_NAME, json.dumps(by_id))
        # The unflagged valid control still works with the full review flow.
        ws.write("backup.json", backup_document([]))
        self.assertEqual(0, run("review", "start", "--snapshot", ws.path("s.json"), "--backup", ws.path("backup.json"),
                                "--out", ws.path("r.json")).returncode)

    def test_unpaired_surrogates_in_the_backup_are_rejected(self):
        ws = Workspace(self)
        self.snapshot_of(ws)
        for name, record in (("name.json", airfield("x", "PRIVATE-FIELD-NAME \ud800", 1, 1)),
                             ("key.json", airfield("k\udfff", "Plain", 1, 1)),
                             ("nested.json", airfield("y", "Plain", 1, 1, types=["\ud800"]))):
            ws.write(name, backup_document([record]))
            result = run("review", "start", "--snapshot", ws.path("snapshot.json"), "--backup", ws.path(name),
                         "--out", ws.path("review.json"))
            assert_sanitized_failure(self, result, "PRIVATE-FIELD-NAME", "ud800")
            self.assertIn("backup", result.stderr)
        self.assertNotIn("review.json", ws.names())
        self.assertFalse([n for n in ws.names() if n.startswith(".aeroclub-sync-")])

    def test_unchecked_snapshots_are_refused_by_every_command(self):
        ws = Workspace(self)
        valid = self.snapshot_of(ws)
        ws.write("backup.json", backup_document([airfield("af-1", "Local", 1, 1,
                                                          websiteUrl="http://local.example:8080/field")]))
        mutations = {
            "ipv4": lambda e: e.update(odaLink="http://127.0.0.1/"),
            "ipv6": lambda e: e.update(homepage="http://[::1]:8080/"),
            "unsafe": lambda e: e.update(homepage="javascript:alert(1)"),
            "long-name": lambda e: e.update(name="N" * 121),
            "control-name": lambda e: e.update(name="A\nB"),
            "surrogate-name": lambda e: e.update(name="A\ud800"),
            "padded-name": lambda e: e.update(name=" Alpha"),
            "string-latitude": lambda e: e.update(latitude=SECRET_NAME),
            "bool-longitude": lambda e: e.update(longitude=True),
            "range": lambda e: e.update(latitude=95.0),
            "zero": lambda e: e.update(latitude=0, longitude=0),
            "problem-with-coordinates": lambda e: e.update(coordinateProblem="missing"),
            "unknown-problem": lambda e: e.update(coordinateProblem="x"),
            "flags": lambda e: e.update(sourceFlags="unsafe_url"),
            "unknown-flag": lambda e: e.update(sourceFlags=["x"]),
            "null-name-without-flag": lambda e: e.update(name=None),
            "long-id": lambda e: e.update(id="1" * 65, clubId="1" * 65),
            "surrogate-id": lambda e: e.update(id="1\udfff", clubId="1\udfff"),
            "mismatched-id": lambda e: e.update(id="other"),
            "bad-zvr": lambda e: e.update(zvr=5),
            "entry-not-object": None,
        }
        for label, mutate in mutations.items():
            snapshot = json.loads(json.dumps(valid))
            if mutate is None:
                snapshot["entries"][0] = "x"
            else:
                mutate(snapshot["entries"][0])
            ws.write("bad.json", snapshot)
            result = run("review", "start", "--snapshot", ws.path("bad.json"), "--backup", ws.path("backup.json"),
                         "--out", ws.path("review.json"))
            assert_sanitized_failure(self, result, SECRET_NAME, "127.0.0.1", "[::1]", "ud800")
            self.assertEqual(["backup.json", "bad.json", "response.json", "snapshot.json"], ws.names(), label)

    def test_a_snapshot_changed_to_carry_ip_links_cannot_reach_a_merge_file(self):
        flow = Flow(self, [airfield("af-1", "Local", 1, 1, websiteUrl="http://local.example:8080/field")])
        flow.ok(flow.decide("0001", "create", "--website", "oda"))
        flow.skip_all_except(("0001",))
        flow.ok(flow.finalize())
        snapshot = flow.ws.read("snapshot.json")
        snapshot["entries"][0]["odaLink"] = "http://127.0.0.1/"
        snapshot["entries"][0]["homepage"] = "http://[::1]:8080/"
        flow.ws.write("snapshot.json", snapshot)
        for result in (flow.finalize(), flow.generate()):
            assert_sanitized_failure(self, result, "127.0.0.1", "[::1]")
        self.assertNotIn("merge.json", flow.ws.names())

    def test_valid_snapshots_and_local_ip_websites_are_preserved(self):
        flow = Flow(self, [airfield("af-1", "Local", 1, 1, websiteUrl="http://local.example:8080/field")])
        entries = {e["id"]: e for e in flow.ws.read("snapshot.json")["entries"]}
        self.assertEqual("missing", entries["0003"]["coordinateProblem"])
        self.assertIn("unsafe_url", entries["0008"]["sourceFlags"])
        flow.skip_all_except(("0001",))
        flow.ok(flow.decide("0001", "create"))
        flow.ok(flow.finalize())
        flow.ok(flow.generate())
        merge = flow.ws.read("merge.json")
        self.assertEqual("https://oda.example/alpha", merge["airfields"][0]["websiteUrl"])
        # Linking keeps the local IP website when the source has no change for it.
        flow = Flow(self, [airfield("af-1", "Local", 47.5, 13.5, websiteUrl="http://local.example:8080/field")])
        flow.skip_all_except(("0001",))
        flow.ok(flow.decide("0001", "link", "--airfield", "af-1", "--website", "none",
                            "--resolve", "name=local", "--resolve", "websiteUrl=local", "--ack", "make_public"))
        flow.ok(flow.finalize())
        flow.ok(flow.generate())
        record = flow.ws.read("merge.json")["airfields"][0]
        self.assertEqual("http://local.example:8080/field", record["websiteUrl"])
        self.assertEqual("https://oda.example/alpha", record["aeroclub"]["odaLink"])

    def test_damaged_decisions_are_refused_without_changing_the_review(self):
        flow = Flow(self, [airfield("af-1", "Local", 47.5, 13.5)])
        flow.skip_all_except(("0001",))
        flow.ok(flow.decide("0001", "link", "--airfield", "af-1", "--ack", "make_public",
                            "--resolve", "name=local"))
        flow.ok(flow.finalize())
        review = flow.ws.read("review.json")
        damaged = {
            "resolutions": {"action": "link", "airfieldKey": "af-1", "resolutions": "x"},
            "action": {"action": "merge"},
            "not-object": "skip",
            "acknowledged": {"action": "skip", "acknowledged": "make_public"},
            "ack-code": {"action": "skip", "acknowledged": [SECRET_NAME]},
            "website": {"action": "create", "website": 5},
            "latitude": {"action": "create", "latitude": SECRET_NAME, "longitude": 1},
            "key": {"action": "create", "key": ["x"]},
            "surrogate": {"action": "link", "airfieldKey": "af\ud800"},
            "unknown-field": {"action": "skip", SECRET_NAME: 1},
        }
        for label, decision in damaged.items():
            changed = json.loads(json.dumps(review))
            changed["decisions"]["0001"] = decision
            flow.ws.write("changed.json", changed)
            before = flow.ws.names()
            for args in (["review", "show", flow.ws.path("changed.json")],
                         ["review", "decide", flow.ws.path("changed.json"), "--entry", "0001", "--action", "skip"],
                         ["review", "finalize", flow.ws.path("changed.json"), "--snapshot", flow.snapshot,
                          "--backup", flow.backup, "--confirm"],
                         ["generate", "--review", flow.ws.path("changed.json"), "--snapshot", flow.snapshot,
                          "--backup", flow.backup, "--out", flow.out]):
                result = assert_sanitized_failure(self, run(*args), SECRET_NAME, "ud800")
                self.assertIn("malformed decision", result.stderr, label)
            self.assertEqual(before, flow.ws.names(), label)
            self.assertEqual(changed, flow.ws.read("changed.json"), label)
        for field in ("entries", "decisions"):
            changed = json.loads(json.dumps(review))
            changed[field] = "x"
            flow.ws.write("changed.json", changed)
            assert_sanitized_failure(self, run("review", "show", flow.ws.path("changed.json")))
        changed = json.loads(json.dumps(review))
        changed["entries"] = [{"id": "0001"}]
        flow.ws.write("changed.json", changed)
        result = assert_sanitized_failure(self, run("review", "show", flow.ws.path("changed.json")))
        self.assertIn("review file contains a malformed entry", result.stderr)

    def test_oversized_numbers_and_non_finite_manual_coordinates_fail_explicitly(self):
        ws = Workspace(self)
        with open(ws.path("response.json"), "w") as handle:
            handle.write('[{"data": {"id": "1", "vereinsname": "A", "oda_lat": 1' + "0" * 400 + ', "oda_lng": 1}}]')
        run("snapshot", "--response-file", ws.path("response.json"), "--out", ws.path("snapshot.json"))
        self.assertEqual("malformed", ws.read("snapshot.json")["entries"][0]["coordinateProblem"])
        flow = Flow(self, [])
        assert_sanitized_failure(self, flow.decide("0003", "create", "--latitude", "nan", "--longitude", "1"))


BACKUP_TOKENS = ("NaN", "Infinity", "-Infinity", "1e400", "-1e400", "1" + "0" * 400, "500", "-90.0001", "90.0000001")


class NumericAndTimeoutTest(unittest.TestCase):
    """Invalid numbers in a backup, damaged review entries and invalid timeouts fail with a specific error."""

    def raw_backup(self, ws, name, record, token):
        text = json.dumps(backup_document([record]))
        ws.raw(name, text.replace('"@@NUMBER@@"', token))
        return ws.path(name)

    def snapshot(self, ws):
        ws.write("response.json", source_response())
        self.assertEqual(0, run("snapshot", "--response-file", ws.path("response.json"),
                                "--out", ws.path("snapshot.json")).returncode)
        return ws.path("snapshot.json")

    def test_invalid_backup_numbers_are_refused_for_selected_and_unselected_records(self):
        ws = Workspace(self)
        snapshot = self.snapshot(ws)
        records = {
            "latitude": lambda: airfield("x", "Plain", "@@NUMBER@@", 13.5),
            "longitude": lambda: airfield("x", "Plain", 47.5, "@@NUMBER@@"),
            "elevation": lambda: airfield("x", "Plain", 47.5, 13.5, elevationMeters="@@NUMBER@@"),
            "baseline-latitude": lambda: airfield(
                "x", "Plain", 47.5, 13.5, aeroclub=dict(linked("0001", "Plain", 47.5, 13.5), baseline={
                    "name": "Plain", "latitude": "@@NUMBER@@", "longitude": 13.5, "websiteUrl": None})),
            "baseline-longitude": lambda: airfield(
                "x", "Plain", 47.5, 13.5, aeroclub=dict(linked("0001", "Plain", 47.5, 13.5), baseline={
                    "name": "Plain", "latitude": 47.5, "longitude": "@@NUMBER@@", "websiteUrl": None})),
        }
        tokens = BACKUP_TOKENS + ("91", "-181", "181")
        for label, make in records.items():
            for index, token in enumerate(tokens):
                if label == "elevation" and token in ("1" + "0" * 400, "500", "-90.0001", "90.0000001", "91",
                                                       "-181", "181"):
                    continue  # finite elevations are legitimate
                if label.endswith("longitude") or label == "longitude":
                    if token in ("91", "-90.0001", "90.0000001", "500"):
                        continue  # in range for a longitude
                name = "%s-%d.json" % (label, index)
                backup = self.raw_backup(ws, name, make(), token)
                before = ws.names()
                result = run("review", "start", "--snapshot", snapshot, "--backup", backup,
                             "--out", ws.path("review.json"))
                assert_sanitized_failure(self, result)
                self.assertRegex(result.stderr, r"backup contains (an airfield|malformed airfield)", (label, token))
                self.assertNotIn(token.lstrip("-"), result.stderr)
                self.assertEqual(before, ws.names(), (label, token))

    def test_a_backup_with_an_invalid_unselected_record_never_reaches_a_review_or_merge_file(self):
        # The invalid record is not decided in any way; it would still be listed as a candidate.
        ws = Workspace(self)
        snapshot = self.snapshot(ws)
        backup = self.raw_backup(ws, "backup.json", airfield("far", "Far", "@@NUMBER@@", 13.5), "NaN")
        result = run("review", "start", "--snapshot", snapshot, "--backup", backup, "--out", ws.path("review.json"))
        assert_sanitized_failure(self, result)
        self.assertIn("coordinate", result.stderr)
        self.assertNotIn("review.json", ws.names())

    def test_valid_extreme_backup_numbers_stay_strict_json_end_to_end(self):
        local = [airfield("north", "North", 90, 180, elevationMeters=8848.5),
                 airfield("south", "South", -90.0, -180.0),
                 airfield("held", "Held", 47.5, 13.5, visibility="PUBLIC",
                          aeroclub=linked("0001", "Held", 47.5, 13.5, "https://oda.example/alpha"))]
        flow = Flow(self, local)
        flow.skip_all_except(("0001",))
        flow.ok(flow.decide("0001", "link", "--airfield", "held"))
        flow.ok(flow.finalize())
        flow.ok(flow.generate())
        for name in ("snapshot.json", "review.json", "merge.json"):
            with open(flow.ws.path(name), encoding="utf-8") as handle:
                strict_json(handle.read())
        merge = flow.ws.read("merge.json")
        self.assertEqual(["held"], [r["key"] for r in merge["airfields"]])
        self.assertEqual(47.5, merge["airfields"][0]["latitude"])

    def test_the_writer_refuses_non_finite_numbers(self):
        for value in (float("nan"), float("inf"), float("-inf")):
            with self.assertRaises(tool.ToolError) as caught:
                tool.dump({"latitude": value})
            self.assertIn("not valid JSON", str(caught.exception))
        self.assertEqual(b'{\n  "latitude": 1.5\n}\n', tool.dump({"latitude": 1.5}))

    def test_damaged_review_entries_are_refused_with_a_specific_error(self):
        flow = Flow(self, [airfield("af-1", "Local", 47.5, 13.5)])
        review = flow.ws.read("review.json")
        first = review["entries"][0]
        damaged = {
            "unhashable-id": lambda r: r["entries"][0].update(id=["0001"]),
            "missing-fields": lambda r: r.update(entries=[{"id": "0001"}]),
            "missing-club": lambda r: r["entries"][0].pop("clubId"),
            "flags-not-list": lambda r: r["entries"][0].update(flags="x"),
            "candidates-not-list": lambda r: r["entries"][0].update(candidates={}),
            "candidate-not-object": lambda r: r["entries"][0].update(candidates=["x"]),
            "candidate-missing-key": lambda r: r["entries"][0]["candidates"][0].pop("key"),
            "candidate-latitude-text": lambda r: r["entries"][0]["candidates"][0].update(latitude=SECRET_NAME),
            "latitude-text": lambda r: r["entries"][0].update(latitude=SECRET_NAME),
            "surrogate-id": lambda r: r["entries"][0].update(id="a\ud800"),
            "duplicate-id": lambda r: r["entries"].append(dict(first)),
            "entry-not-object": lambda r: r.update(entries=["x"]),
            "finalized-text": lambda r: r.update(finalized="yes"),
        }
        for label, mutate in damaged.items():
            changed = json.loads(json.dumps(review))
            mutate(changed)
            flow.ws.write("changed.json", changed)
            before, content = flow.ws.names(), flow.ws.read("changed.json")
            for args in (["review", "show", flow.ws.path("changed.json")],
                         ["review", "decide", flow.ws.path("changed.json"), "--entry", "0001", "--action", "skip"],
                         ["review", "finalize", flow.ws.path("changed.json"), "--snapshot", flow.snapshot,
                          "--backup", flow.backup, "--confirm"],
                         ["generate", "--review", flow.ws.path("changed.json"), "--snapshot", flow.snapshot,
                          "--backup", flow.backup, "--out", flow.out]):
                result = assert_sanitized_failure(self, run(*args), SECRET_NAME, "ud800")
                self.assertRegex(result.stderr, "review file (is malformed|contains a malformed entry)", label)
                self.assertNotIn("the command failed", result.stderr)
            self.assertEqual(before, flow.ws.names(), label)
            self.assertEqual(content, flow.ws.read("changed.json"), label)
        # The undamaged review is a valid control for every command that read it above.
        self.assertEqual(0, run("review", "show", flow.review).returncode)

    def test_invalid_timeouts_are_refused_before_any_work(self):
        ws = Workspace(self)
        ws.write("response.json", source_response())
        for value in ("-1", "0", "nan", "inf", "-inf", "1e400", "3601", "1e300"):
            for extra in ([], ["--response-file", ws.path("response.json")]):
                out = ws.path("snapshot.json")
                result = run("snapshot", "--timeout=" + value, "--out", out, *extra)
                assert_sanitized_failure(self, result)
                self.assertIn("--timeout must be a number of seconds greater than 0", result.stderr)
                self.assertEqual(["response.json"], ws.names(), (value, extra))
        # Valid controls, including the largest accepted value, still work.
        for value in ("0.5", "20", "3600"):
            out = ws.path("snapshot-%s.json" % value)
            result = run("snapshot", "--timeout", value, "--response-file", ws.path("response.json"), "--out", out)
            self.assertEqual(0, result.returncode, result.stderr)
            self.assertTrue(os.path.exists(out))


class WriteStateReportingTest(unittest.TestCase):
    """An error message about output never denies a write that already happened."""

    def test_ascii_output_encoding_after_a_write_still_succeeds_and_escapes_text(self):
        flow = Flow(self, [airfield("af-1", "Local", 1, 1)])
        flow.skip_all_except(("0001",))
        flow.ok(flow.decide("0001", "create"))
        flow.ok(flow.finalize())
        out = flow.ws.path("merge-s\u00fcd.json")
        result = run_with_env({"PYTHONIOENCODING": "ascii"}, "generate", "--review", flow.review,
                              "--snapshot", flow.snapshot, "--backup", flow.backup, "--out", out)
        stdout = result.stdout.decode("ascii")
        self.assertEqual(0, result.returncode, result.stderr)
        self.assertIn("wrote merge file", stdout)
        self.assertIn("\\xfc", stdout)
        self.assertEqual(b"", result.stderr)
        with open(out, encoding="utf-8") as handle:
            self.assertEqual(1, len(strict_json(handle.read())["airfields"]))

    def test_ascii_output_encoding_with_a_non_ascii_entry_id_after_a_replace(self):
        flow = Flow(self, [airfield("af-1", "Local", 1, 1)], response=[club("s\u00fcd-1", "Alpha", "47.5", "13.5")])
        before = flow.ws.read("review.json")
        result = run_with_env({"PYTHONIOENCODING": "ascii"}, "review", "decide", flow.review,
                              "--entry", "s\u00fcd-1", "--action", "skip")
        self.assertEqual(0, result.returncode, result.stderr)
        self.assertIn("recorded decision", result.stdout.decode("ascii"))
        after = flow.ws.read("review.json")
        self.assertNotEqual(before, after)
        self.assertEqual({"action": "skip"}, after["decisions"]["s\u00fcd-1"])

    def invoke(self, *args):
        class Broken(io.StringIO):
            encoding = "utf-8"

            def write(self, text):
                raise OSError("simulated output failure")

        class Readable(io.StringIO):
            encoding = "utf-8"

        stderr = Readable()
        with contextlib.redirect_stdout(Broken()), contextlib.redirect_stderr(stderr):
            code = tool.main([str(a) for a in args])
        return code, stderr.getvalue()

    def test_an_output_failure_after_each_write_reports_that_the_file_exists(self):
        flow = Flow(self, [airfield("af-1", "Local", 1, 1)])
        flow.skip_all_except(("0001",))
        flow.ok(flow.decide("0001", "create"))
        before = flow.ws.read("review.json")
        code, error = self.invoke("review", "decide", flow.review, "--entry", "0002", "--action", "create")
        self.assertEqual(1, code)
        self.assertIn("output file was written", error)
        self.assertNotIn("nothing was written", error)
        self.assertEqual({"action": "create"}, flow.ws.read("review.json")["decisions"]["0002"])
        self.assertTrue(before != flow.ws.read("review.json"))
        code, error = self.invoke("review", "finalize", flow.review, "--snapshot", flow.snapshot,
                                  "--backup", flow.backup, "--confirm")
        self.assertEqual(1, code)
        self.assertIn("error: the review is not complete", error)
        flow.skip_all_except(("0001",))
        code, error = self.invoke("review", "finalize", flow.review, "--snapshot", flow.snapshot,
                                  "--backup", flow.backup, "--confirm")
        self.assertEqual(1, code)
        self.assertEqual("cannot write the output", error.strip()[len("error: "):])
        self.assertIsNone(flow.ws.read("review.json")["finalized"])
        flow.ok(flow.finalize())
        code, error = self.invoke("generate", "--review", flow.review, "--snapshot", flow.snapshot,
                                  "--backup", flow.backup, "--out", flow.out)
        self.assertEqual(1, code)
        self.assertIn("output file was written", error)
        self.assertNotIn("nothing was written", error)
        with open(flow.out, encoding="utf-8") as handle:
            strict_json(handle.read())
        code, error = self.invoke("snapshot", "--response-file", flow.ws.path("response.json"),
                                  "--out", flow.ws.path("again.json"))
        self.assertEqual(1, code)
        self.assertIn("output file was written", error)
        self.assertTrue(os.path.exists(flow.ws.path("again.json")))


def run_without_stdout(*args, close_stderr=False):
    """Run the real CLI with file descriptor 1 closed, so that sys.stdout is None in the child."""
    redirect = ">&- 2>&-" if close_stderr else ">&-"
    return subprocess.run(["sh", "-c", 'exec "$0" "$@" ' + redirect, sys.executable, CLI] + [str(a) for a in args],
                          stderr=subprocess.PIPE, timeout=60)


def run_with_dead_pipe(*args):
    """Run the real CLI with stdout connected to a pipe that has no reader."""
    reader, writer = os.pipe()
    os.close(reader)
    try:
        return subprocess.run([sys.executable, CLI] + [str(a) for a in args], stdout=writer,
                              stderr=subprocess.PIPE, timeout=60)
    finally:
        os.close(writer)


class OutputStreamFailureTest(unittest.TestCase):
    """A stdout that is closed or has no reader ends in the tool's own message and exit status 1."""

    def assert_clean_failure(self, result, fragment):
        stderr = result.stderr.decode("utf-8")
        self.assertEqual(1, result.returncode, stderr)
        self.assertTrue(stderr.startswith("error: "), stderr)
        self.assertIn(fragment, stderr)
        self.assertNotIn("Traceback", stderr)
        self.assertNotIn("Exception ignored", stderr)
        self.assertNotIn("nothing was written", stderr)
        self.assertNotIn(SENTINEL, stderr)

    def ready_flow(self):
        flow = Flow(self, [airfield("af-1", "Local", 1, 1)])
        flow.skip_all_except(("0001",))
        flow.ok(flow.decide("0001", "create"))
        flow.ok(flow.finalize())
        return flow

    def test_a_closed_stdout_after_a_write_reports_the_written_file(self):
        flow = self.ready_flow()
        out = flow.ws.path("closed-merge.json")
        result = run_without_stdout("generate", "--review", flow.review, "--snapshot", flow.snapshot,
                                    "--backup", flow.backup, "--out", out)
        self.assert_clean_failure(result, "the output file was written (")
        with open(out, encoding="utf-8") as handle:
            self.assertEqual(1, len(strict_json(handle.read())["airfields"]))
        snapshot = flow.ws.path("closed-snapshot.json")
        result = run_without_stdout("snapshot", "--response-file", flow.ws.path("response.json"), "--out", snapshot)
        self.assert_clean_failure(result, "the output file was written (")
        with open(snapshot, encoding="utf-8") as handle:
            self.assertEqual(9, len(strict_json(handle.read())["entries"]))
        before = flow.ws.read("review.json")
        result = run_without_stdout("review", "decide", flow.review, "--entry", "0002", "--action", "skip")
        self.assert_clean_failure(result, "the output file was written (")
        self.assertNotEqual(before, flow.ws.read("review.json"))
        self.assertEqual([], [n for n in flow.ws.names() if n.startswith(".aeroclub-sync-")])

    def test_a_closed_stdout_during_review_show_says_nothing_was_written_by_the_command(self):
        flow = self.ready_flow()
        before = flow.ws.read("review.json")
        result = run_without_stdout("review", "show", flow.review)
        self.assert_clean_failure(result, "error: cannot write the output")
        self.assertEqual(before, flow.ws.read("review.json"))

    def test_closed_stdout_and_stderr_still_exit_1_after_the_write(self):
        flow = self.ready_flow()
        out = flow.ws.path("silent-merge.json")
        result = run_without_stdout("generate", "--review", flow.review, "--snapshot", flow.snapshot,
                                    "--backup", flow.backup, "--out", out, close_stderr=True)
        self.assertEqual(1, result.returncode)
        self.assertEqual(b"", result.stderr)
        with open(out, encoding="utf-8") as handle:
            strict_json(handle.read())

    def test_a_dead_pipe_after_a_write_exits_1_without_an_interpreter_shutdown_message(self):
        flow = self.ready_flow()
        out = flow.ws.path("pipe-merge.json")
        result = run_with_dead_pipe("generate", "--review", flow.review, "--snapshot", flow.snapshot,
                                    "--backup", flow.backup, "--out", out)
        self.assert_clean_failure(result, "the output file was written (")
        with open(out, encoding="utf-8") as handle:
            strict_json(handle.read())
        before = flow.ws.read("review.json")
        result = run_with_dead_pipe("review", "decide", flow.review, "--entry", "0002", "--action", "skip")
        self.assert_clean_failure(result, "the output file was written (")
        self.assertNotEqual(before, flow.ws.read("review.json"))

    def test_a_dead_pipe_during_review_show_exits_1_without_an_interpreter_shutdown_message(self):
        flow = self.ready_flow()
        before = flow.ws.read("review.json")
        result = run_with_dead_pipe("review", "show", flow.review)
        self.assert_clean_failure(result, "error: cannot write the output")
        self.assertEqual(before, flow.ws.read("review.json"))

    def test_an_open_stdout_is_not_redirected(self):
        # Valid control: the same commands with a readable stdout print their result and exit 0.
        flow = self.ready_flow()
        result = run("review", "show", flow.review)
        self.assertEqual(0, result.returncode, result.stderr)
        self.assertIn("finalized: yes", result.stdout)
        self.assertEqual("", result.stderr)


class LocalBackupFieldTest(unittest.TestCase):
    """Every backup airfield, selected or not, must hold values the backend accepts."""

    def start(self, ws, records):
        snapshot = ws.path("snapshot.json")
        if not os.path.exists(snapshot):
            ws.write("response.json", source_response())
            self.assertEqual(0, run("snapshot", "--response-file", ws.path("response.json"),
                                    "--out", snapshot).returncode)
        backup = ws.write("backup.json", backup_document(records))
        review = ws.path("review.json")
        if os.path.exists(review):
            os.unlink(review)
        return run("review", "start", "--snapshot", snapshot, "--backup", backup, "--out", review)

    def test_invalid_names_websites_visibilities_and_elevations_are_refused_before_any_review(self):
        ws = Workspace(self)
        wide = "\U0001F600"  # two UTF-16 code units
        cases = [
            ("name-blank", {"name": "   "}, "airfield name"),
            ("name-empty", {"name": ""}, "airfield name"),
            ("name-121", {"name": "N" * 121}, "airfield name"),
            ("name-supplementary-122-units", {"name": wide * 61}, "airfield name"),
            ("name-tab", {"name": "\t"}, "airfield name"),
            ("name-separator-1c", {"name": "\u001c"}, "airfield name"),
            ("name-ideographic-space", {"name": "\u3000"}, "airfield name"),
            ("name-mixed-java-blank", {"name": " \t\u2003\u3000\u2028"}, "airfield name"),
            ("name-121-nbsp", {"name": "\u00a0" * 121}, "airfield name"),
            ("name-number", {"name": 5}, "malformed airfield record"),
            ("website-port-2147483648", {"websiteUrl": "http://a.example:2147483648/"}, "has a website that is not allowed"),
            ("website-port-11-digits", {"websiteUrl": "http://a.example:99999999999/"}, "has a website that is not allowed"),
            ("website-port-40-nines", {"websiteUrl": "http://a.example:" + "9" * 40 + "/"}, "has a website that is not allowed"),
            ("website-port-padded-2147483648", {"websiteUrl": "http://a.example:" + "0" * 60 + "2147483648/"},
             "has a website that is not allowed"),
            ("website-number", {"websiteUrl": 123}, "has a website that is not allowed"),
            ("website-list", {"websiteUrl": ["http://a.example/"]}, "has a website that is not allowed"),
            ("website-ftp", {"websiteUrl": "ftp://a.example/"}, "has a website that is not allowed"),
            ("website-relative", {"websiteUrl": "/a/b"}, "has a website that is not allowed"),
            ("website-no-host", {"websiteUrl": "http://"}, "has a website that is not allowed"),
            ("website-userinfo", {"websiteUrl": "http://user@a.example/"}, "has a website that is not allowed"),
            ("website-underscore-host", {"websiteUrl": "http://a_b/"}, "has a website that is not allowed"),
            ("website-ipv4-part-over-255", {"websiteUrl": "http://1.2.3.256/"}, "has a website that is not allowed"),
            ("website-ipv6-broken", {"websiteUrl": "http://[1:2:3:4:5:6:7]/"}, "has a website that is not allowed"),
            ("website-space", {"websiteUrl": "http://a.example/a b"}, "has a website that is not allowed"),
            ("website-2049", {"websiteUrl": "http://a.example/" + "a" * (2049 - 17)}, "has a website that is not allowed"),
            ("visibility-number", {"visibility": 5}, "airfield visibility"),
            ("visibility-lowercase", {"visibility": "private"}, "airfield visibility"),
            ("visibility-null", {"visibility": None}, "airfield visibility"),
            ("visibility-other", {"visibility": "SHARED"}, "airfield visibility"),
            ("elevation-high", {"elevationMeters": 100000.5}, "airfield elevation"),
            ("elevation-low", {"elevationMeters": -100001}, "airfield elevation"),
            ("elevation-text", {"elevationMeters": "5"}, "airfield elevation"),
        ]
        for label, change, fragment in cases:
            for position in ("selected", "unselected"):
                # "selected" is the only airfield that matches a source entry by name; the other is far away.
                bad = airfield("bad", "Alpha Club" if position == "selected" else "Far Away", 47.5, 13.5)
                bad.update(change)
                good = airfield("good", "Zzz", 10, 10)
                result = self.start(ws, [good, bad] if position == "unselected" else [bad, good])
                assert_sanitized_failure(self, result, "123", "ftp://", "user@", "SHARED")
                self.assertIn(fragment, result.stderr, (label, position))
                self.assertNotIn("review.json", ws.names(), (label, position))
        no_visibility = airfield("bad", "Alpha Club", 47.5, 13.5)
        del no_visibility["visibility"]
        result = self.start(ws, [no_visibility])
        assert_sanitized_failure(self, result)
        self.assertIn("airfield visibility", result.stderr)
        self.assertEqual(["backup.json", "response.json", "snapshot.json"], ws.names())

    def test_valid_local_values_at_every_boundary_still_start_a_review(self):
        ws = Workspace(self)
        wide = "\U0001F600"
        valid = [
            {"name": "N" * 120}, {"name": wide * 60}, {"name": " padded "},
            {"name": "\u00a0"}, {"name": "\u2007"}, {"name": "\u202f"}, {"name": "\u0085"},
            {"name": "\u00a0" * 120}, {"name": " \u00a0\u3000"},
            {"websiteUrl": "http://a.example:2147483647/"}, {"websiteUrl": "http://localhost:99999/"},
            {"websiteUrl": "http://a.example:" + "0" * 60 + "2147483647/"}, {"websiteUrl": "http://a.example:0080/"},
            {"websiteUrl": None}, {"websiteUrl": ""}, {"websiteUrl": "   "},
            {"websiteUrl": "http://localhost/"}, {"websiteUrl": "https://123.example/"},
            {"websiteUrl": "http://local.example:8080/field"}, {"websiteUrl": "https://example.org./"},
            {"websiteUrl": "HTTPS://Example.org"}, {"websiteUrl": "https://xn--kflach-wxa.at/"},
            {"websiteUrl": "  https://local.example/x?y=1#z  "}, {"websiteUrl": "https://local.example"},
            {"websiteUrl": "http://a.example/" + "a" * (2048 - 17)},
            {"visibility": "PUBLIC"}, {"visibility": "PRIVATE"},
            {"elevationMeters": 100000}, {"elevationMeters": -100000.0}, {"elevationMeters": None},
        ]
        for change in valid:
            record = airfield("local", "Alpha Club", 47.5, 13.5)
            record.update(change)
            result = self.start(ws, [record])
            self.assertEqual(0, result.returncode, (change, result.stderr))
            self.assertIn("review.json", ws.names())

    def test_a_kept_local_ip_website_is_still_written_unchanged(self):
        local = airfield("af-1", "Alpha Club", 47.5, 13.5, websiteUrl="http://local.example:8080/field",
                         visibility="PRIVATE")
        flow = Flow(self, [local])
        flow.skip_all_except(("0001",))
        flow.ok(flow.decide("0001", "link", "--airfield", "af-1", "--ack", "make_public",
                            "--resolve", "websiteUrl=local"))
        flow.ok(flow.finalize())
        flow.ok(flow.generate())
        merge = flow.ws.read("merge.json")
        self.assertEqual("http://local.example:8080/field", merge["airfields"][0]["websiteUrl"])
        self.assertEqual("PUBLIC", merge["airfields"][0]["visibility"])

    def test_a_kept_local_name_that_only_java_calls_non_blank_is_written_unchanged(self):
        for name in ("\u00a0", "\u2007", "\u202f", "\u0085"):
            local = airfield("af-1", name, 47.5, 13.5)
            unselected = airfield("af-2", name, 10, 10)
            flow = Flow(self, [local, unselected])
            flow.skip_all_except(("0001",))
            flow.ok(flow.decide("0001", "link", "--airfield", "af-1", "--ack", "make_public",
                                "--resolve", "name=local"))
            flow.ok(flow.finalize())
            result = flow.ok(flow.generate())
            self.assertEqual("", result.stderr)
            merge = flow.ws.read("merge.json")
            self.assertEqual(name, merge["airfields"][0]["name"], repr(name))

    def test_kept_local_websites_at_the_port_limit_are_written_unchanged(self):
        for url in ("http://a.example:2147483647/f", "http://local.example:8080/f",
                    "http://a.example:" + "0" * 40 + "2147483647/"):
            flow = Flow(self, [airfield("af-1", "Alpha Club", 47.5, 13.5, websiteUrl=url, visibility="PRIVATE")])
            flow.skip_all_except(("0001",))
            flow.ok(flow.decide("0001", "link", "--airfield", "af-1", "--ack", "make_public",
                                "--resolve", "websiteUrl=local"))
            flow.ok(flow.finalize())
            flow.ok(flow.generate())
            self.assertEqual(url, flow.ws.read("merge.json")["airfields"][0]["websiteUrl"])

    def test_a_provenance_baseline_name_that_only_java_calls_non_blank_is_accepted(self):
        ws = Workspace(self)
        ws.write("response.json", source_response())
        self.assertEqual(0, run("snapshot", "--response-file", ws.path("response.json"),
                                "--out", ws.path("snapshot.json")).returncode)
        for name in ("\u00a0", "\u2007", "\u202f", "\u0085"):
            record = airfield("af-1", "Alpha Club", 47.5, 13.5, aeroclub=linked("0001", name, 47.5, 13.5))
            result = self.start(ws, [record])
            self.assertEqual(0, result.returncode, (name, result.stderr))
        for name in ("\t", "\u001c", "\u3000"):
            record = airfield("af-1", "Alpha Club", 47.5, 13.5, aeroclub=linked("0001", name, 47.5, 13.5))
            result = self.start(ws, [record])
            assert_sanitized_failure(self, result)
            self.assertIn("malformed airfield provenance", result.stderr)
            self.assertNotIn("review.json", ws.names())

    def test_a_lowercase_private_airfield_cannot_skip_the_public_confirmation(self):
        flow = Flow(self, [airfield("af-1", "Alpha Club", 47.5, 13.5)])
        backup = flow.ws.read("backup.json")
        backup["airfields"][0]["visibility"] = "private"
        flow.ws.write("backup.json", backup)
        result = run("review", "start", "--snapshot", flow.snapshot, "--backup", flow.backup,
                     "--out", flow.ws.path("second-review.json"))
        assert_sanitized_failure(self, result)
        self.assertIn("airfield visibility", result.stderr)
        self.assertNotIn("second-review.json", flow.ws.names())


IP_WEBSITES = [
    "http://127.0.0.1/", "http://192.168.0.5:8080/field", "http://127.0.0.0001/", "http://123/",
    "http://2130706433/", "  http://10.0.0.1/  ",
    "http://[::1]/", "https://[2001:db8::1]:8443/a", "https://[fe80::1%en0]/", "https://[fe80::1%25en0]/",
    "http://[::ffff:192.168.0.1]/", "http://[::1.2.3.4]/", "http://[::1.2.3.04]/",
    "http://[::ffff:192.168.000.001]:8080/", "http://[fe80::01.2.3.4%eth0]/",
]
DOMAIN_WEBSITES = [
    "https://example.org/a", "  https://example.org/a  ", "HTTPS://Example.org", "https://example.org./",
    "http://localhost:8080/", "https://123.example/", "https://xn--kflach-wxa.at/",
    "https://a.example:2147483647/",
]
OTHER_INVALID_WEBSITES = [
    "javascript:alert(1)", "https://user:pass@example.org/", "https://example.org/" + "a" * 2030,
    "http://1.2.3.4./", "http://999.1.1.1/", "https://a.example:2147483648/",
]
WEBSITE_RULE = "it must be an absolute HTTP(S) URL with a domain name (not an IP address), no credentials"


class DomainOnlyWebsiteTest(unittest.TestCase):
    """The tool and the backend accept the same local websites: domain names only, never IP addresses."""

    def start(self, ws, records, **env):
        snapshot = ws.path("snapshot.json")
        if not os.path.exists(snapshot):
            ws.write("response.json", source_response())
            self.assertEqual(0, run("snapshot", "--response-file", ws.path("response.json"),
                                    "--out", snapshot).returncode)
        backup = ws.write("backup.json", backup_document(records))
        review = ws.path("review.json")
        if os.path.exists(review):
            os.unlink(review)
        args = ("review", "start", "--snapshot", snapshot, "--backup", backup, "--out", review)
        if env:
            result = run_with_env(env, *args)
            return subprocess.CompletedProcess(result.args, result.returncode, result.stdout.decode(),
                                               result.stderr.decode())
        return run(*args)

    def test_every_ip_website_is_refused_for_selected_and_unselected_airfields(self):
        ws = Workspace(self)
        for url in IP_WEBSITES:
            for selected in (True, False):
                bad = airfield("secret-key-9", "Alpha Club" if selected else "Far Away", 47.5, 13.5,
                               websiteUrl=url)
                good = airfield("good", "Zzz", 10, 10)
                result = self.start(ws, [good, bad])
                assert_sanitized_failure(self, result, "secret-key-9", url.strip(), "127.0.0.1", "::1")
                self.assertTrue(result.stderr.startswith("error: airfield 2 in the backup"), result.stderr)
                self.assertIn(WEBSITE_RULE, result.stderr)
                self.assertIn("at most 2048 characters", result.stderr)
                self.assertNotIn("review.json", ws.names(), url)
                self.assertEqual(["backup.json", "response.json", "snapshot.json"], ws.names(), url)

    def test_other_invalid_websites_still_get_the_same_refusal(self):
        ws = Workspace(self)
        for url in OTHER_INVALID_WEBSITES:
            result = self.start(ws, [airfield("af-1", "Alpha Club", 47.5, 13.5, websiteUrl=url)])
            assert_sanitized_failure(self, result, url)
            self.assertIn("airfield 1 in the backup", result.stderr)
            self.assertNotIn("review.json", ws.names(), url)

    def test_every_domain_website_starts_a_review_and_the_tool_matches_the_backend_rule(self):
        ws = Workspace(self)
        for url in DOMAIN_WEBSITES:
            self.assertTrue(tool.valid_local_website(url), url)
            result = self.start(ws, [airfield("af-1", "Alpha Club", 47.5, 13.5, websiteUrl=url)])
            self.assertEqual(0, result.returncode, (url, result.stderr))
        for url in IP_WEBSITES + OTHER_INVALID_WEBSITES:
            self.assertFalse(tool.valid_local_website(url), url)
        self.assertTrue(tool.valid_local_website(None))
        self.assertTrue(tool.valid_local_website("   "))

    def test_a_kept_local_domain_website_is_written_unchanged_and_no_ip_reaches_any_file(self):
        flow = Flow(self, [airfield("af-1", "Alpha Club", 47.5, 13.5, websiteUrl="https://example.org./a",
                                    visibility="PRIVATE")])
        flow.skip_all_except(("0001",))
        flow.ok(flow.decide("0001", "link", "--airfield", "af-1", "--ack", "make_public",
                            "--resolve", "websiteUrl=local"))
        flow.ok(flow.finalize())
        flow.ok(flow.generate())
        self.assertEqual("https://example.org./a", flow.ws.read("merge.json")["airfields"][0]["websiteUrl"])
        for name in ("snapshot.json", "review.json", "merge.json"):
            with open(flow.ws.path(name), encoding="utf-8") as handle:
                text = handle.read()
            for ip in ("127.0.0.1", "192.168", "[::", "10.0.0.1"):
                self.assertNotIn(ip, text, name)

    def test_a_hand_edited_review_entry_with_an_ip_link_is_refused(self):
        for field in ("odaLink", "homepage"):
            for url in IP_WEBSITES[:1] + IP_WEBSITES[6:8] + IP_WEBSITES[10:11]:
                flow = Flow(self, [airfield("af-1", "Local", 47.5, 13.5)])
                review = flow.ws.read("review.json")
                review["entries"][0][field] = url
                flow.ws.write("review.json", review)
                for result in (run("review", "show", flow.review), flow.decide("0001", "skip"),
                               flow.finalize()):
                    assert_sanitized_failure(self, result, url)
                    self.assertIn("review file contains a malformed entry", result.stderr)

    def test_a_long_zero_padded_port_is_judged_without_error_when_python_limits_integer_digits(self):
        ws = Workspace(self)
        padded = "0" * 2000
        accepted = ["http://a.example:" + padded + "8080/", "http://a.example:" + padded + "2147483647/"]
        rejected = ["http://a.example:" + padded + "2147483648/", "http://a.example:" + "9" * 2000 + "/"]
        for url in accepted + rejected:
            result = self.start(ws, [airfield("af-1", "Alpha Club", 47.5, 13.5, websiteUrl=url)],
                                PYTHONINTMAXSTRDIGITS="640")
            self.assertNotIn("Traceback", result.stderr, url[:40])
            if url in accepted:
                self.assertEqual(0, result.returncode, result.stderr)
            else:
                assert_sanitized_failure(self, result)
        self.assertTrue(tool.valid_local_website(accepted[1]) and not tool.valid_local_website(rejected[0]))


class OverlongIntegerTest(unittest.TestCase):
    """A hand-edited file with a 401-digit integer is refused explicitly by every loader."""

    BIG = 10 ** 400

    def test_snapshot_coordinates_with_401_digits_are_refused(self):
        ws = Workspace(self)
        ws.write("response.json", source_response())
        self.assertEqual(0, run("snapshot", "--response-file", ws.path("response.json"),
                                "--out", ws.path("snapshot.json")).returncode)
        valid = ws.read("snapshot.json")
        backup = ws.write("backup.json", backup_document([airfield("af-1", "Local", 1, 1)]))
        for field in ("latitude", "longitude"):
            snapshot = json.loads(json.dumps(valid))
            for sign in (1, -1):
                snapshot["entries"][0][field] = sign * self.BIG
                ws.write("bad.json", snapshot)
                result = run("review", "start", "--snapshot", ws.path("bad.json"), "--backup", backup,
                             "--out", ws.path("review.json"))
                assert_sanitized_failure(self, result, "1" + "0" * 20)
                self.assertIn("snapshot contains an invalid entry", result.stderr)
                self.assertEqual(["backup.json", "bad.json", "response.json", "snapshot.json"], ws.names())

    def test_review_decisions_and_entries_with_401_digits_are_refused(self):
        flow = Flow(self, [airfield("af-1", "Local", 47.5, 13.5)])
        review = flow.ws.read("review.json")
        review["decisions"]["0001"] = {"action": "create", "latitude": self.BIG, "longitude": 13}
        flow.ws.write("changed.json", review)
        before = flow.ws.read("changed.json")
        for args in (["review", "show", flow.ws.path("changed.json")],
                     ["review", "decide", flow.ws.path("changed.json"), "--entry", "0002", "--action", "skip"],
                     ["review", "finalize", flow.ws.path("changed.json"), "--snapshot", flow.snapshot,
                      "--backup", flow.backup, "--confirm"]):
            result = assert_sanitized_failure(self, run(*args), "1" + "0" * 20)
            self.assertIn("review file contains a malformed decision", result.stderr)
        self.assertEqual(before, flow.ws.read("changed.json"))


class ReviewWorkflowTest(unittest.TestCase):
    def local_fields(self):
        return [
            airfield("local-alpha", "Alpha Club", 47.5, 13.5),
            airfield("dup-beta-1", "Beta Club", 48.0, 14.0),
            airfield("dup-beta-2", "Beta Club", 40.0, 10.0),
            airfield("linked-eta", "Eta Local", 47.1, 13.1, websiteUrl="https://local.example",
                     aeroclub=linked("0007", "Eta Club", 47.0, 13.0, "https://eta.example")),
        ]

    def complete(self, flow):
        flow.ok(flow.decide("0001", "link", "--airfield", "local-alpha", "--ack", "make_public"))
        flow.ok(flow.decide("0002", "create", "--website", "homepage", "--ack", "ambiguous_match"))
        flow.ok(flow.decide("0003", "create", "--latitude", "47.9", "--longitude", "13.9"))
        for entry in ("0004", "0005", "0006", "0008", "0008#2"):
            flow.ok(flow.decide(entry, "skip"))
        flow.ok(flow.decide("0007", "link", "--airfield", "linked-eta", "--resolve", "name=local"))

    def test_review_lists_context_flags_and_candidates(self):
        flow = Flow(self, self.local_fields())
        entries = {e["id"]: e for e in flow.ws.read("review.json")["entries"]}
        self.assertIn("ambiguous_match", entries["0002"]["flags"])
        self.assertIn("coordinates_zero_zero", entries["0004"]["flags"])
        self.assertIn("multiple_locations", entries["0008"]["flags"])
        self.assertEqual("linked-eta", entries["0007"]["linkedAirfieldKey"])
        self.assertEqual(4, len(entries["0001"]["candidates"]))
        self.assertEqual("local-alpha", entries["0001"]["candidates"][0]["key"])
        self.assertEqual({"dup-beta-1", "dup-beta-2"},
                         {c["key"] for c in entries["0002"]["candidates"] if c["sameName"]})
        shown = run("review", "show", flow.review)
        self.assertEqual(0, shown.returncode)
        self.assertIn("PENDING", shown.stdout)
        self.assertNotIn("pilot-secret", shown.stdout + json.dumps(flow.ws.read("review.json")))
        for fragment in FORBIDDEN_FRAGMENTS:
            self.assertNotIn(fragment, (shown.stdout + json.dumps(flow.ws.read("review.json"))).lower()
                             if fragment != SENTINEL else shown.stdout)

    def test_incomplete_decisions_block_finalize_and_generate(self):
        flow = Flow(self, self.local_fields())
        flow.fail(flow.finalize(), "not complete")
        flow.fail(flow.generate(), "not finalized")
        flow.ok(flow.decide("0004", "create"))
        result = flow.finalize()
        self.assertIn("has no decision", result.stderr)
        self.assertIn("zero_zero", result.stderr)

    def test_decision_rules(self):
        flow = Flow(self, self.local_fields())
        flow.skip_all_except({"0001", "0002", "0003", "0004", "0007", "0008"})
        rules = [
            (("0002", "create"), "choose website"),
            (("0002", "create", "--website", "none"), "acknowledge ambiguous_match"),
            (("0003", "create"), "supply valid"),
            (("0004", "create", "--latitude", "0", "--longitude", "0"), "supply valid"),
            (("0001", "create", "--latitude", "1", "--longitude", "1"), "only accepted when"),
            (("0001", "link", "--airfield", "missing"), "does not exist"),
            (("0007", "create"), "already linked"),
            (("0007", "link", "--airfield", "local-alpha"), "never rebound"),
            (("0008", "create", "--ack", "multiple_locations", "--website", "none"), None),
        ]
        for args, fragment in rules:
            flow.ok(flow.decide(*args))
            result = flow.finalize()
            if fragment:
                self.assertEqual(1, result.returncode)
                self.assertIn(fragment, result.stderr, args)
        self.assertEqual(1, flow.decide("0001", "link").returncode)
        self.assertEqual(1, flow.decide("0001", "skip", "--website", "none").returncode)
        self.assertEqual(1, flow.decide("nope", "skip").returncode)
        self.assertEqual(1, flow.decide("0001", "create", "--resolve", "bad=local").returncode)

    def test_link_to_other_clubs_airfield_and_repeated_club_are_rejected(self):
        fields = [airfield("held", "Held", 47.0, 13.0, aeroclub=linked("0009", "Held", 47.0, 13.0))]
        flow = Flow(self, fields)
        flow.skip_all_except({"0001", "0008", "0008#2"})
        flow.ok(flow.decide("0001", "link", "--airfield", "held"))
        flow.ok(flow.decide("0008", "create", "--ack", "multiple_locations", "--website", "none"))
        flow.ok(flow.decide("0008#2", "create", "--ack", "multiple_locations"))
        result = flow.finalize()
        self.assertIn("different club", result.stderr)
        self.assertIn("skip all but one location", result.stderr)

    def test_identity_change_requires_acknowledgement(self):
        fields = [airfield("held", "Held", 47.5, 13.5, aeroclub=linked("0001", "Alpha Club", 47.5, 13.5,
                                                                    vereinsnummer="OLD"))]
        flow = Flow(self, fields)
        flow.skip_all_except({"0001"})
        flow.ok(flow.decide("0001", "link", "--airfield", "held", "--website", "oda"))
        self.assertIn("acknowledge identity_changed", flow.finalize().stderr)
        flow.ok(flow.decide("0001", "link", "--airfield", "held", "--website", "oda", "--ack", "identity_changed"))
        flow.ok(flow.finalize())

    def test_local_clear_and_source_removal_of_the_website(self):
        base = "https://oda.example/alpha"
        # F1: local cleared the website, the source still equals the baseline -> keep the clear, explicitly null.
        flow = Flow(self, [airfield("a", "Alpha Club", 47.5, 13.5, websiteUrl=None,
                                    aeroclub=linked("0001", "Alpha Club", 47.5, 13.5, base))])
        flow.skip_all_except({"0001"})
        flow.ok(flow.decide("0001", "link", "--airfield", "a", "--website", "oda"))
        flow.ok(flow.finalize())
        flow.ok(flow.generate())
        record = flow.ws.read("merge.json")["airfields"][0]
        self.assertIn("websiteUrl", record)
        self.assertIsNone(record["websiteUrl"])
        self.assertEqual(base, record["aeroclub"]["baseline"]["websiteUrl"])
        # Local cleared and the source changed the website -> conflict, both resolutions.
        changed = [airfield("a", "Alpha Club", 47.5, 13.5, websiteUrl=None,
                            aeroclub=linked("0001", "Alpha Club", 47.5, 13.5, "https://old.example"))]
        flow = Flow(self, changed)
        flow.skip_all_except({"0001"})
        flow.ok(flow.decide("0001", "link", "--airfield", "a", "--website", "oda"))
        self.assertIn("conflict on websiteUrl", flow.finalize().stderr)
        flow.ok(flow.decide("0001", "link", "--airfield", "a", "--website", "oda", "--resolve", "websiteUrl=local"))
        flow.ok(flow.finalize())
        flow.ok(flow.generate())
        self.assertIsNone(flow.ws.read("merge.json")["airfields"][0]["websiteUrl"])
        flow.ok(flow.decide("0001", "link", "--airfield", "a", "--website", "oda", "--resolve", "websiteUrl=source"))
        flow.ok(flow.finalize())
        flow.ok(flow.generate(flow.ws.path("source.json")))
        self.assertEqual(base, flow.ws.read("source.json")["airfields"][0]["websiteUrl"])

    def test_source_removal_of_the_website_is_applied_or_conflicts(self):
        # F2: the source has no website now (club 0001 has only an oda link; use --website none as removal).
        unchanged = [airfield("a", "Alpha Club", 47.5, 13.5, websiteUrl="https://old.example",
                              aeroclub=linked("0001", "Alpha Club", 47.5, 13.5, "https://old.example"))]
        flow = Flow(self, unchanged)
        flow.skip_all_except({"0001"})
        flow.ok(flow.decide("0001", "link", "--airfield", "a", "--website", "none"))
        flow.ok(flow.finalize())
        flow.ok(flow.generate())
        record = flow.ws.read("merge.json")["airfields"][0]
        self.assertIn("websiteUrl", record)
        self.assertIsNone(record["websiteUrl"])
        self.assertIsNone(record["aeroclub"]["baseline"]["websiteUrl"])
        # Local edited the website and the source removed it -> conflict; keep-local keeps it, baseline updated.
        edited = [airfield("a", "Alpha Club", 47.5, 13.5, websiteUrl="https://local.example",
                           aeroclub=linked("0001", "Alpha Club", 47.5, 13.5, "https://old.example"))]
        flow = Flow(self, edited)
        flow.skip_all_except({"0001"})
        flow.ok(flow.decide("0001", "link", "--airfield", "a", "--website", "none"))
        self.assertIn("conflict on websiteUrl", flow.finalize().stderr)
        flow.ok(flow.decide("0001", "link", "--airfield", "a", "--website", "none", "--resolve",
                            "websiteUrl=local"))
        flow.ok(flow.finalize())
        flow.ok(flow.generate())
        record = flow.ws.read("merge.json")["airfields"][0]
        self.assertEqual("https://local.example", record["websiteUrl"])
        self.assertIsNone(record["aeroclub"]["baseline"]["websiteUrl"])
        # Initial link: operator choice "neither" against a local website needs a decision and can clear it.
        initial = [airfield("a", "Alpha Club", 47.5, 13.5, websiteUrl="https://local.example", visibility="PUBLIC")]
        flow = Flow(self, initial)
        flow.skip_all_except({"0001"})
        flow.ok(flow.decide("0001", "link", "--airfield", "a", "--website", "none"))
        self.assertIn("conflict on websiteUrl", flow.finalize().stderr)
        flow.ok(flow.decide("0001", "link", "--airfield", "a", "--website", "none", "--resolve",
                            "websiteUrl=source"))
        flow.ok(flow.finalize())
        flow.ok(flow.generate())
        self.assertIsNone(flow.ws.read("merge.json")["airfields"][0]["websiteUrl"])

    def test_create_key_cannot_take_over_an_existing_airfield(self):
        fields = [airfield("taken", "Private Field", 40.0, 10.0)]
        flow = Flow(self, fields)
        flow.skip_all_except({"0001", "0002"})
        # Rejected at decision time.
        result = flow.decide("0001", "create", "--key", "taken", "--website", "oda")
        self.assertEqual(1, result.returncode)
        self.assertIn("already belongs to an airfield", result.stderr)
        self.assertIsNone(flow.ws.read("review.json")["decisions"].get("0001"))
        # Rejected again at finalize and generate when the review file was edited by hand.
        flow.ok(flow.decide("0001", "create", "--website", "oda"))
        flow.ok(flow.decide("0002", "create", "--website", "none", "--key", "fresh-key"))
        review = flow.ws.read("review.json")
        review["decisions"]["0001"]["key"] = "taken"
        flow.ws.write("review.json", review)
        self.assertIn("already belongs to an airfield", flow.finalize().stderr)
        review["decisions"]["0001"]["key"] = "fresh-key"  # collides with the other decision's key
        flow.ws.write("review.json", review)
        self.assertIn("already belongs to an airfield", flow.finalize().stderr)
        review["decisions"]["0001"].pop("key")
        flow.ws.write("review.json", review)
        flow.ok(flow.finalize())
        flow.ok(flow.generate())
        keys = [r["key"] for r in flow.ws.read("merge.json")["airfields"]]
        self.assertEqual(["aeroclub-0001", "fresh-key"], keys)
        # A finalized review edited to a taken key is rejected by generate.
        review = flow.ws.read("review.json")
        review["decisions"]["0001"]["key"] = "taken"
        flow.ws.write("review.json", review)
        self.assertEqual(1, flow.generate(flow.ws.path("second.json")).returncode)
        self.assertNotIn("second.json", flow.ws.names())

    def test_identity_collision_is_flagged_and_blocks_selection(self):
        fields = [airfield("one", "One", 47.5, 13.5, aeroclub=linked("0001", "Alpha Club", 47.5, 13.5)),
                  airfield("two", "Two", 47.6, 13.6, aeroclub=linked("0001", "Alpha Club", 47.6, 13.6))]
        flow = Flow(self, fields)
        entry = next(e for e in flow.ws.read("review.json")["entries"] if e["id"] == "0001")
        self.assertIn("identity_collision", entry["flags"])
        flow.skip_all_except({"0001"})
        flow.ok(flow.decide("0001", "link", "--airfield", "one", "--website", "oda"))
        self.assertIn("linked to several airfields", flow.finalize().stderr)
        flow.ok(flow.decide("0001", "skip"))
        flow.ok(flow.finalize())

    def test_changed_club_id_with_same_secondary_identifiers_needs_review(self):
        # The airfield is linked to the old club ID 0099 but the source entry 0001 carries the same
        # vereinsnummer and zvr. The tool must flag it and never rebind.
        fields = [airfield("held", "Alpha Club", 47.5, 13.5,
                           aeroclub=linked("0099", "Alpha Club", 47.5, 13.5, vereinsnummer="V0001", zvr="Z0001"))]
        flow = Flow(self, fields)
        entry = next(e for e in flow.ws.read("review.json")["entries"] if e["id"] == "0001")
        self.assertIn("identity_changed", entry["flags"])
        self.assertEqual(["held"], entry["identityRelatedKeys"])
        # A different club (0002) shares neither identifier.
        other = next(e for e in flow.ws.read("review.json")["entries"] if e["id"] == "0002")
        self.assertNotIn("identity_changed", other["flags"])
        flow.skip_all_except({"0001"})
        flow.ok(flow.decide("0001", "create", "--website", "oda"))
        self.assertIn("acknowledge identity_changed", flow.finalize().stderr)
        result = flow.decide("0001", "link", "--airfield", "held", "--website", "oda", "--ack", "identity_changed")
        flow.ok(result)
        self.assertIn("linked to a different club", flow.finalize().stderr)
        flow.ok(flow.decide("0001", "create", "--website", "oda", "--ack", "identity_changed"))
        flow.ok(flow.finalize())
        flow.ok(flow.generate())
        records = flow.ws.read("merge.json")["airfields"]
        self.assertEqual(["aeroclub-0001"], [r["key"] for r in records])

    def test_linking_a_private_airfield_needs_confirmation_and_makes_it_public(self):
        fields = [airfield("p", "Alpha Club", 47.5, 13.5),
                  airfield("q", "Other Name", 47.5, 13.5, visibility="PUBLIC")]
        flow = Flow(self, fields)
        flow.skip_all_except({"0001"})
        flow.ok(flow.decide("0001", "link", "--airfield", "p", "--website", "none"))
        flow.fail(flow.finalize(), "acknowledge make_public")
        flow.fail(flow.decide("0001", "create", "--ack", "make_public"), "only applies when linking")
        flow.ok(flow.decide("0001", "link", "--airfield", "p", "--website", "none", "--ack", "make_public"))
        flow.ok(flow.finalize())
        flow.ok(flow.generate())
        merge = flow.ws.read("merge.json")
        record = merge["airfields"][0]
        self.assertEqual("PUBLIC", record["visibility"])
        self.assertNotIn("ownerPilotKey", record)
        self.assertNotIn("sharedPilotKeys", record)
        expected = {e["key"]: e for e in merge["airfieldMergePrecondition"]["airfields"]}["p"]
        self.assertEqual("PRIVATE", expected["state"]["visibility"])
        shown = run("review", "show", flow.review).stdout
        self.assertIn("PRIVATE (linking makes it public)", shown)
        # A public target needs no confirmation and stays public.
        flow.ok(flow.decide("0001", "link", "--airfield", "q", "--website", "none", "--resolve", "name=source"))
        flow.ok(flow.finalize())
        flow.ok(flow.generate(flow.ws.path("second.json")))
        self.assertEqual("PUBLIC", flow.ws.read("second.json")["airfields"][0]["visibility"])

    def test_generates_complete_merge_file(self):
        flow = Flow(self, self.local_fields())
        self.complete(flow)
        flow.fail(flow.finalize(confirm=False), "--confirm")
        flow.fail(flow.generate(), "not finalized")
        flow.ok(flow.finalize())
        flow.ok(flow.generate())
        merge = flow.ws.read("merge.json")
        self.assertEqual(1, merge["formatVersion"])
        for name in tool.COLLECTIONS:
            self.assertIn(name, merge)
            if name != "airfields":
                self.assertEqual([], merge[name])
        text = json.dumps(merge)
        self.assertNotIn(SENTINEL, text)
        self.assertNotIn("passwordHash", text)
        records = {r["key"]: r for r in merge["airfields"]}
        self.assertEqual({"local-alpha", "aeroclub-0002", "aeroclub-0003", "linked-eta"}, set(records))
        created = records["aeroclub-0002"]
        self.assertEqual("PUBLIC", created["visibility"])
        self.assertEqual("https://beta.example", created["websiteUrl"])
        self.assertEqual("https://beta.example", created["aeroclub"]["baseline"]["websiteUrl"])
        self.assertEqual("https://oda.example/beta", created["aeroclub"]["odaLink"])
        self.assertEqual((47.9, 13.9), (records["aeroclub-0003"]["latitude"], records["aeroclub-0003"]["longitude"]))
        matched = records["local-alpha"]
        self.assertEqual("PUBLIC", matched["visibility"])  # a linked private airfield becomes public
        self.assertNotIn("ownerPilotKey", matched)
        self.assertEqual("0001", matched["aeroclub"]["clubId"])
        # initial link without differing fields is conflict free; website candidate oda is proposed
        self.assertEqual("https://oda.example/alpha", matched["websiteUrl"])
        # local-only edit kept: local name differs from baseline and source name differs from baseline
        kept = records["linked-eta"]
        self.assertEqual("Eta Local", kept["name"])
        self.assertEqual("Eta Club", kept["aeroclub"]["baseline"]["name"])
        self.assertEqual("https://local.example", kept["websiteUrl"])
        precondition = merge["airfieldMergePrecondition"]
        expectations = {e["key"]: e for e in precondition["airfields"]}
        self.assertTrue(expectations["local-alpha"]["exists"])
        self.assertEqual(self.local_fields()[0], expectations["local-alpha"]["state"])
        self.assertFalse(expectations["aeroclub-0002"]["exists"])
        self.assertIsNone(expectations["aeroclub-0002"]["state"])
        links = {l["clubId"]: l["airfieldKey"] for l in precondition["sourceLinks"]}
        self.assertEqual({"0001": None, "0002": None, "0003": None, "0007": "linked-eta"}, links)

    def test_source_update_and_conflict_choices(self):
        fields = [airfield("a", "Alpha Old", 47.5, 13.5, aeroclub=linked("0001", "Alpha Old", 47.5, 13.5)),
                  airfield("b", "Beta Edited", 48.5, 14.5, aeroclub=linked("0002", "Beta Club", 48.0, 14.0))]
        flow = Flow(self, fields)
        flow.skip_all_except({"0001", "0002"})
        flow.ok(flow.decide("0001", "link", "--airfield", "a", "--website", "oda"))
        flow.ok(flow.decide("0002", "link", "--airfield", "b", "--website", "none"))
        # b: local name differs from baseline, source equals baseline -> local kept; latitude/longitude
        # local differs from baseline while source equals baseline -> local kept. No conflict.
        flow.ok(flow.finalize())
        flow.ok(flow.generate())
        records = {r["key"]: r for r in flow.ws.read("merge.json")["airfields"]}
        self.assertEqual("Alpha Club", records["a"]["name"])  # unedited local follows the source
        self.assertEqual("Beta Edited", records["b"]["name"])
        self.assertEqual(48.5, records["b"]["latitude"])
        self.assertEqual("Beta Club", records["b"]["aeroclub"]["baseline"]["name"])

        conflict = [airfield("c", "Gamma Local", 47.2, 13.0, aeroclub=linked("0001", "Alpha Old", 47.0, 13.0))]
        flow = Flow(self, conflict)
        flow.skip_all_except({"0001"})
        flow.ok(flow.decide("0001", "link", "--airfield", "c", "--website", "none"))
        self.assertIn("conflict on name", flow.finalize().stderr)
        flow.ok(flow.decide("0001", "link", "--airfield", "c", "--website", "none", "--resolve", "name=source",
                            "--resolve", "latitude=local", "--resolve", "longitude=source"))
        flow.ok(flow.finalize())
        flow.ok(flow.generate())
        record = flow.ws.read("merge.json")["airfields"][0]
        self.assertEqual("Alpha Club", record["name"])
        self.assertEqual(47.2, record["latitude"])
        self.assertEqual(13.5, record["longitude"])

    def test_initial_link_conflict_needs_decision_and_unchanged_rerun_is_stable(self):
        fields = [airfield("a", "Alpha Local", 47.6, 13.5, visibility="PUBLIC")]
        flow = Flow(self, fields)
        flow.skip_all_except({"0001"})
        flow.ok(flow.decide("0001", "link", "--airfield", "a", "--website", "none"))
        result = flow.finalize()
        self.assertIn("conflict on name", result.stderr)
        self.assertIn("conflict on latitude", result.stderr)
        flow.ok(flow.decide("0001", "link", "--airfield", "a", "--website", "none", "--resolve", "name=local",
                            "--resolve", "latitude=source"))
        flow.ok(flow.finalize())
        flow.ok(flow.generate())
        first = flow.ws.read("merge.json")["airfields"][0]
        self.assertEqual(("Alpha Local", 47.5), (first["name"], first["latitude"]))
        self.assertEqual("Alpha Club", first["aeroclub"]["baseline"]["name"])
        # Rerun against the state after applying the first file: nothing differs from the baseline.
        applied = dict(first)
        applied.update({"ownerPilotKey": None, "visibility": "PUBLIC", "sharedPilotKeys": [], "types": [],
                        "elevationMeters": None, "madbId": None, "websiteUrl": None})
        again = Flow(self, [applied])
        again.skip_all_except({"0001"})
        again.ok(again.decide("0001", "link", "--airfield", "a", "--website", "none"))
        again.ok(again.finalize())
        again.ok(again.generate())
        second = again.ws.read("merge.json")["airfields"][0]
        self.assertEqual(first, second)

    def test_no_website_and_both_choices(self):
        flow = Flow(self, [])
        flow.skip_all_except({"0002", "0003"})
        flow.ok(flow.decide("0003", "skip"))
        for choice, expected in (("oda", "https://oda.example/beta"), ("homepage", "https://beta.example"),
                                 ("none", None)):
            flow.ok(flow.decide("0002", "create", "--website", choice))
            flow.ok(flow.finalize())
            out = flow.ws.path("merge-%s.json" % choice)
            flow.ok(flow.generate(out))
            record = flow.ws.read("merge-%s.json" % choice)["airfields"][0]
            self.assertEqual(expected, record.get("websiteUrl"))
            self.assertEqual(expected, record["aeroclub"]["baseline"]["websiteUrl"])
            self.assertEqual("https://beta.example", record["aeroclub"]["homepage"])

    def test_inputs_and_decisions_are_bound_after_confirmation(self):
        def confirmed():
            flow = Flow(self, self.local_fields())
            self.complete(flow)
            flow.ok(flow.finalize())
            return flow

        flow = confirmed()
        flow.ok(flow.generate(flow.ws.path("first.json")))

        flow = confirmed()
        changed = source_response()
        changed[0]["data"]["homepage"] = "https://new.example"
        flow.ws.write("snapshot-b.json", tool.sanitize_source(changed))
        result = run("generate", "--review", flow.review, "--snapshot", flow.ws.path("snapshot-b.json"),
                     "--backup", flow.backup, "--out", flow.out)
        flow.fail(result, "snapshot changed")
        self.assertNotIn("merge.json", flow.ws.names())

        flow = confirmed()
        edited = flow.ws.read("backup.json")
        edited["airfields"][0]["name"] = "Edited after review"
        flow.ws.write("backup-b.json", edited)
        result = run("generate", "--review", flow.review, "--snapshot", flow.snapshot,
                     "--backup", flow.ws.path("backup-b.json"), "--out", flow.out)
        flow.fail(result, "backup changed")
        self.assertNotIn("merge.json", flow.ws.names())

        for args in (("0001", "link", "--airfield", "dup-beta-1"),        # selected match
                     ("0003", "create", "--latitude", "10", "--longitude", "10"),  # coordinates
                     ("0002", "create", "--website", "oda", "--ack", "ambiguous_match"),  # website
                     ("0007", "link", "--airfield", "linked-eta", "--resolve", "name=source")):  # conflict
            flow = confirmed()
            flow.ok(flow.decide(*args))
            flow.fail(flow.generate(), "not finalized")
            self.assertNotIn("merge.json", flow.ws.names())

        flow = confirmed()
        review = flow.ws.read("review.json")
        review["decisions"]["0003"]["latitude"] = 10.0
        flow.ws.write("review.json", review)
        flow.fail(flow.generate(), "decisions changed after confirmation")
        self.assertNotIn("merge.json", flow.ws.names())

    def test_generation_never_overwrites_and_leaves_no_partial_file(self):
        flow = Flow(self, self.local_fields())
        self.complete(flow)
        flow.ok(flow.finalize())
        flow.ws.write("merge.json", {"precious": True})
        flow.fail(flow.generate(), "already exists")
        self.assertEqual({"precious": True}, flow.ws.read("merge.json"))
        self.assertFalse([n for n in flow.ws.names() if n.startswith(".aeroclub-sync-")])

    def test_invalid_backups_are_rejected_without_leaking_content(self):
        ws = Workspace(self)
        ws.write("response.json", source_response())
        run("snapshot", "--response-file", ws.path("response.json"), "--out", ws.path("snapshot.json"))
        cases = {"legacy.json": {"formatVersion": 2, "airfields": []},
                 "noairfields.json": {"formatVersion": 1, "users": [{"passwordHash": SENTINEL}]},
                 "precondition.json": dict(backup_document([]), airfieldMergePrecondition={}),
                 "dupes.json": backup_document([airfield("x", "A", 1, 1), airfield("x", "B", 2, 2)]),
                 "badfield.json": backup_document([{"key": "x", "name": "A", "latitude": "1", "longitude": 1}])}
        for name, value in cases.items():
            ws.write(name, value)
            result = run("review", "start", "--snapshot", ws.path("snapshot.json"), "--backup", ws.path(name),
                         "--out", ws.path("review.json"))
            assert_sanitized_failure(self, result)
        self.assertNotIn("review.json", ws.names())

    def test_help_documents_the_workflow(self):
        result = run("review", "--help")
        self.assertEqual(0, result.returncode)
        for step in ("start", "show", "decide", "finalize"):
            self.assertIn(step, result.stdout)
        with open(os.path.join(HERE, "README.md"), encoding="utf-8") as handle:
            readme = handle.read()
        for command in ("snapshot", "review start", "review decide", "review finalize", "generate"):
            self.assertIn("aeroclub_sync.py " + command, readme)


if __name__ == "__main__":
    unittest.main()
