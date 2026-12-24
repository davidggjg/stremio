"""Turns failed JUnit results into GitHub annotations, so the cause is visible on the run page."""
import glob
import sys
import xml.etree.ElementTree as ET

for pattern in sys.argv[1:]:
    for path in glob.glob(pattern, recursive=True):
        for case in ET.parse(path).getroot().iter("testcase"):
            for failure in case.findall("failure") + case.findall("error"):
                text = (failure.text or failure.get("message") or "")[:3500]
                escaped = text.replace("%", "%25").replace("\r", "").replace("\n", "%0A")
                print(f"::error title={case.get('name')}::{escaped}")
