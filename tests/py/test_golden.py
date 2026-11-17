"""The Python engines against golden output recorded from the original JavaScript engines (run in node, same inputs).

The golden files in golden/ were produced by tools/golden_*.js against the JS engines as they were before the port
(git history, commit before the python-backend branch). The compare_* scripts walk the golden structure and require the
Python result to agree (numbers to 1e-9 relative unless a script says otherwise; analysis: see its note).
"""
import subprocess
import sys
from pathlib import Path

import pytest

HERE = Path(__file__).parent


def run(script, golden, ok_marker):
    p = subprocess.run([sys.executable, "-I", str(HERE / "tools" / script), str(HERE / "golden" / golden)],
                       capture_output=True, text=True, timeout=600)
    assert p.returncode == 0, p.stdout[-2000:] + p.stderr[-2000:]
    assert ok_marker in p.stdout, p.stdout[-2000:]


def test_misc_engines():            # wind, shadow, auto, livewind, place, staad
    run("compare_misc.py", "golden_misc.json", "ALL OK")


def test_survey_family():           # survey, shading, struct3d, bom, sheet
    run("compare_svy.py", "golden_svy.json", "ALL OK")


def test_analysis_engine():         # frame builder, IS 800 checks, P-delta, anchors, piece rows
    run("compare_an.py", "golden_an.json", "ALL MATCH")
