import sys
import xml.etree.ElementTree as ET
from pathlib import Path

REPORT_DIR = Path("backend/target/surefire-reports")

EXPECTED = {
    (
        "com.edurite.ai.research.ResearchNarrativeLiveTest",
        "realGeminiGuidancePassesTheResearchValidator",
    ),
    (
        "com.edurite.ai.research.CareerIntelligenceServiceTest",
        "liveGeminiRoadmapPassesProductionValidation",
    ),
    (
        "com.edurite.student.CertificateGeminiLiveTest",
        "syntheticScannedCertificateToRealGeminiGuidance",
    ),
    (
        "com.edurite.ai.service.TutorProviderLiveIntegrationTest",
        "simpleQuestionCompletes",
    ),
    (
        "com.edurite.ai.service.TutorProviderLiveIntegrationTest",
        "followupUsesEarlierAnswer",
    ),
    (
        "com.edurite.ai.service.TutorProviderLiveIntegrationTest",
        "researchedQuestionIncludesRetrievedSources",
    ),
    (
        "com.edurite.ai.service.TutorProviderLiveIntegrationTest",
        "multiStepMathematicsCompletes",
    ),
}

def fail(message):
    print(f"ERROR: {message}")
    sys.exit(1)

if not REPORT_DIR.is_dir():
    fail(f"Surefire report directory does not exist: {REPORT_DIR}")

reports = sorted(REPORT_DIR.glob("TEST-*.xml"))
if not reports:
    fail("No Surefire XML reports were found.")

found = set()
executed = set()
problems = []

for report in reports:
    try:
        root = ET.parse(report).getroot()
    except ET.ParseError as exc:
        fail(f"Invalid XML report {report}: {exc}")

    for case in root.iter("testcase"):
        classname = case.get("classname", "")
        name = case.get("name", "")
        identity = (classname, name)

        if identity in found:
            fail(f"Duplicate report entry for {classname}#{name}")

        found.add(identity)

        skipped = case.find("skipped")
        failure = case.find("failure")
        error = case.find("error")

        if identity in EXPECTED:
            if skipped is not None:
                problems.append(f"Skipped: {classname}#{name}")
            elif failure is not None:
                problems.append(f"Failed: {classname}#{name}")
            elif error is not None:
                problems.append(f"Errored: {classname}#{name}")
            else:
                executed.add(identity)
        else:
            problems.append(
                f"Unexpected test selected: {classname}#{name}"
            )

missing = EXPECTED - found
if missing:
    problems.extend(
        f"Missing report entry: {classname}#{name}"
        for classname, name in sorted(missing)
    )

if problems:
    for problem in problems:
        print(f"ERROR: {problem}")
    fail("Live Gemini test report validation failed.")

if executed != EXPECTED:
    fail("Not all seven expected live Gemini tests executed successfully.")

print("PASS: All seven expected live Gemini tests executed.")
for classname, name in sorted(executed):
    print(f"  PASS: {classname}#{name}")
