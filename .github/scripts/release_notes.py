"""Prepare the same bilingual Markdown for GitHub and the configured mod platforms.

Use a version file or a '## [version]' section in the branch changelog.
Write each change as a Chinese bullet with an indented English translation.
Use verified authors and commit IDs. Separate multiple IDs with commas:

### Added / 新增
- 中文说明。（by @author in abcdef12, 12345678）
  - English description.
"""

import json
import os
from pathlib import Path
import re
import sys

HEADINGS = (
    "⚠️ Upgrade Notes / 升级须知",
    "Added / 新增",
    "Changed / 变更",
    "Fixed / 修复",
    "Performance / 性能",
)


def version_notes(path, tag):
    if not path.is_file():
        return ""
    text = path.read_text(encoding="utf-8-sig")
    if path.name != "CHANGELOG.md":
        return text.strip()

    # Accept both '## [21.3.2]' and the existing '## 21.3.2 (date)' style.
    parts = re.split(r"^##[ \t]+(.+)$", text, flags=re.MULTILINE)
    for header, body in zip(parts[1::2], parts[2::2]):
        if header.strip() and header.split()[0] in (tag, f"[{tag}]"):
            return body.strip()
    return ""


def link_credit(match):
    author, commits = match.groups()
    repo = os.environ["GITHUB_REPOSITORY"]
    links = "、".join(
        f"[{sha}](https://github.com/{repo}/commit/{sha})"
        for sha in re.split(r"[,、]\s*", commits)
    )
    return f"by [@{author}](https://github.com/{author}) in {links}"


def format_notes(text):
    sections = re.split(r"^###[ \t]+(.+)$", text, flags=re.MULTILINE)
    groups = {heading: [] for heading in HEADINGS}
    for title, body in zip(sections[1::2], sections[2::2]):
        title = title.strip()
        title = next((h for h in HEADINGS if title == h.split(" / ")[1]), title)
        if title not in groups:
            # Keep custom headings and legacy notes intact.
            return text
        if body.strip():
            groups[title].append(body.strip())
    result = [sections[0].strip()] if sections[0].strip() else []
    for title, entries in groups.items():
        if entries:
            result.append(f"### {title}\n" + "\n".join(entries))
    return re.sub(
        r"by @([\w-]+) in ([0-9a-f]{7,40}(?:[,、]\s*[0-9a-f]{7,40})*)(?=[）)])",
        link_credit, "\n\n".join(result),
    )


if __name__ == "__main__":
    release = json.loads(Path(os.environ["GITHUB_EVENT_PATH"]).read_text(encoding="utf-8")).get("release", {})
    tag = release.get("tag_name") or os.environ["RELEASE_TAG"]
    if not re.fullmatch(r"[0-9][0-9A-Za-z.+_-]*", tag):
        raise ValueError("Unexpected release tag")
    source = Path(sys.argv[1].replace("{version}", tag))
    original = (release.get("body") or "").strip()
    source_text = version_notes(source, tag)
    if not release and not source_text:
        raise ValueError(f"Missing changelog section for {tag}")
    notes = format_notes(source_text or original)
    if not notes:
        raise ValueError(f"Provide release notes for {tag} in {source} or the GitHub release body")
    legacy = "## 中文" in notes and "## English" in notes
    if not legacy and (source_text or any(f"### {title}" in notes for title in HEADINGS)):
        if not re.search(r"(?m)^- .*[\u4e00-\u9fff]", notes) or not re.search(r"(?m)^  - .*[A-Za-z]", notes):
            raise ValueError("Both Chinese and English release notes are required")
    Path(".github/release-notes.md").write_text(notes + "\n", encoding="utf-8")
    with open(os.environ["GITHUB_OUTPUT"], "a", encoding="utf-8") as output:
        print(f"update={str(notes != original).lower()}", file=output)
