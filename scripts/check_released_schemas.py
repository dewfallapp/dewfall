#!/usr/bin/env python3
"""Checks that the Room schema files of a public release never change.

Phones with a release have databases in the shape of its schema files, in
core/database/schemas/. docs/testing.md#database-migration-tests explains why
such a file is never changed, and what to do instead.

It asks GitHub for the public releases. Before the first one, every change
passes. From then on it fails when:
- a schema file of a public release is missing from HEAD, or has other content
  or another file mode there;
- a schema file that the base commit has, and no release yet, is changed or
  missing in HEAD.
A new file always passes, and so does a file that is put back as a release has
it, so a pull request that repairs a wrong file isn't blocked.

A public release is a published GitHub release, a pre-release included. A
draft, a tag with no release, and a release whose tag starts with "nightly"
don't count. Any other published release does, whatever its tag looks like,
because a release that it missed would let a change through that can't be
repaired on phones.

When GitHub can't be asked, it fails if a schema file differs from the base
commit, and passes with a warning if none does. It also fails when HEAD has no
schema file at all, so a folder that moved can't leave it with nothing to
check, and when it can't read a commit.

It needs gh, GitHub's command line tool, signed in or with a token in GH_TOKEN,
and Python 3.9 or later. The pull request workflow runs it with HEAD^1, which
is main without the pull request, and the pre-push gate uses its functions.

Usage: check_released_schemas.py <base commit>
"""

import json
import subprocess
import sys

# A constant, so that a fork's checkout asks about Dewfall's releases and not its own.
OWNER = "dewfallapp"
NAME = "dewfall"
SCHEMAS = "core/database/schemas"
NIGHTLY = "nightly"
SECONDS = 60

PASS = "PASS"
WARN = "WARN"
FAIL = "FAIL"

# Room writes core/database/schemas/<database class>/<version>.json, so this reads two levels.
QUERY = """
query($owner: String!, $name: String!, $path: String!, $endCursor: String) {
  repository(owner: $owner, name: $name) {
    releases(first: 50, after: $endCursor) {
      pageInfo { hasNextPage endCursor }
      nodes {
        tagName
        isDraft
        tagCommit { file(path: $path) { object { ... on Tree { entries {
          name mode type oid
          object { ... on Tree { entries { name mode type oid } } }
        } } } } }
      }
    }
  }
}
"""

WHAT_TO_DO = (
    "A schema file must not change after a public release. Put it back as the release has it, or "
    "as main has it if no release does, raise the version and write a migration. See "
    "docs/testing.md, "
    '"Changing the schema after the first public release".'
)


class CannotAsk(Exception):
    """GitHub gave no answer that this script can read. The message says why."""


def git(*arguments):
    result = subprocess.run(["git", *arguments], capture_output=True)
    if result.returncode != 0:
        raise RuntimeError("git " + arguments[0] + " failed")
    return result.stdout.decode("utf-8", errors="replace")


def schema_files(commit):
    """[commit]'s schema files, as {path: (file mode, Git hash)}."""
    files = {}
    # The -- and the path come after the commit, so a file's name can't be taken for one.
    for entry in git("ls-tree", "-r", "-z", "--full-tree", commit, "--", SCHEMAS).split("\0"):
        if entry:
            meta, path = entry.split("\t", 1)
            mode, _, blob = meta.split(" ")
            files[path] = (int(mode, 8), blob)
    return files


def differing_files(base, head="HEAD"):
    """The schema files that [base] has and [head] changes or lacks. A renamed file is missing."""
    before = schema_files(base)
    after = schema_files(head)
    return sorted(path for path in before if after.get(path) != before[path])


def ask_github():
    """GitHub's answer to QUERY, as the text of a JSON list of pages."""
    command = ["gh", "api", "graphql", "--paginate", "--slurp", "-f", "query=" + QUERY]
    command += ["-f", "owner=" + OWNER, "-f", "name=" + NAME, "-f", "path=" + SCHEMAS]
    try:
        result = subprocess.run(command, capture_output=True, timeout=SECONDS)
    except FileNotFoundError:
        raise CannotAsk("gh isn't installed")
    except subprocess.TimeoutExpired:
        raise CannotAsk(f"gh gave no answer in {SECONDS} seconds")
    if result.returncode != 0:
        words = result.stderr.decode("utf-8", errors="replace").strip().split("\n")[0][:200].rstrip(".")
        raise CannotAsk(f"gh ended with exit code {result.returncode}, {words or 'with no message'}")
    return result.stdout.decode("utf-8", errors="replace")


def released_files(release):
    """The schema files at [release]'s tag, as {path: (file mode, Git hash)}."""
    files = {}
    for entry in release["tagCommit"]["file"]["object"]["entries"]:
        path = SCHEMAS + "/" + entry["name"]
        if entry["type"] == "blob":
            files[path] = (int(entry["mode"]), str(entry["oid"]))
            continue
        for inner in entry["object"]["entries"]:
            if entry["type"] != "tree" or inner["type"] != "blob":
                raise ValueError("a folder deeper than the request reads")
            files[path + "/" + inner["name"]] = (int(inner["mode"]), str(inner["oid"]))
    if not files:
        raise ValueError("a release without schema files")
    return files


def public_releases(answer):
    """Each public release in [answer], as (tag, schema files), newest first as GitHub sends them.

    Raises CannotAsk when [answer] isn't what QUERY asks for, so that no answer is ever taken for
    "no release".
    """
    try:
        pages = json.loads(answer)
        if not isinstance(pages, list) or not pages:
            raise ValueError("no page")
        releases = []
        for page in pages:
            listed = page["data"]["repository"]["releases"]
            if not isinstance(listed["nodes"], list):
                raise ValueError("no list of releases")
            for release in listed["nodes"]:
                if not isinstance(release["isDraft"], bool):
                    raise ValueError("isDraft is missing")
                if release["isDraft"] or release["tagName"].startswith(NIGHTLY):
                    continue
                releases.append((release["tagName"], released_files(release)))
        if listed["pageInfo"]["hasNextPage"] is not False:
            raise ValueError("a page is missing")
        return releases
    except (ValueError, KeyError, TypeError, AttributeError):
        raise CannotAsk("its answer has another shape than expected")


def problems(files, differing, releases):
    """What is wrong with HEAD's schema [files], given the public [releases]."""
    released = {}
    for tag, at_tag in releases:
        for path, content in at_tag.items():
            # Releases with different contents of a file would leave phones with either.
            released.setdefault(path, []).append((tag, content))
    found = []
    for path in sorted(released):
        if files.get(path) not in [content for _, content in released[path]]:
            how = "differs from" if path in files else "is gone, and is in"
            found.append(f"{path} {how} the public release {released[path][0][0]}")
    for path in differing:
        if path not in released:
            how = "changed" if path in files else "is gone"
            found.append(f"{path} is on main and {how}, and a public release exists")
    return found


def check(base, ask=None):
    """Checks HEAD against [base] and the releases. Returns (PASS, WARN or FAIL, lines to print)."""
    try:
        files = schema_files("HEAD")
        differing = differing_files(base)
    except RuntimeError as error:
        return FAIL, [f"Can't read the commits: {error}."]
    if not files:
        return FAIL, [f"HEAD has no file in {SCHEMAS}, so there is nothing to check."]
    try:
        releases = public_releases((ask or ask_github)())
    except CannotAsk as error:
        reason = f"Can't ask GitHub for the public releases: {error}."
        if differing:
            return FAIL, [reason + " Run this check again. These schema files differ:", *differing]
        return WARN, [reason + " No schema file differs from the base commit."]
    if not releases:
        lines = ["No public release exists yet, so a schema file may still change."]
        return PASS, lines + [f"{path} differs from the base commit" for path in differing]
    found = problems(files, differing, releases)
    if found:
        return FAIL, [WHAT_TO_DO, *found]
    return PASS, [f"No released schema file changed. Public releases: {len(releases)}."]


def main(arguments, ask=None):
    if len(arguments) != 1 or arguments[0].startswith("-"):
        print("Usage: check_released_schemas.py <base commit>")
        return 2
    result, lines = check(arguments[0], ask)
    # GitHub shows these two on the run's page.
    print({FAIL: "::error::", WARN: "::warning::", PASS: "PASS "}[result] + lines[0])
    for line in lines[1:]:
        print("  " + line)
    return 1 if result == FAIL else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
