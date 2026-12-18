"""Discover regression suites and run the production guidance checker."""

import subprocess
import sys
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]


if __name__ == "__main__":
    suites = unittest.TestSuite(
        unittest.TestLoader().discover(str(ROOT / directory))
        for directory in (".github", "src/test/python", "tools/afdian")
    )
    result = unittest.TextTestRunner(verbosity=2).run(suites)
    guidance = subprocess.run(
        [sys.executable, "-B", str(ROOT / ".github/check_guidance_text.py")],
        cwd=ROOT,
        check=False,
    )
    sys.exit(0 if result.wasSuccessful() and guidance.returncode == 0 else 1)
