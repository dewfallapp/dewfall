#!/usr/bin/env python3
"""The pre-push gate: checks every commit that a push would send, then the build.

Run it from the repository's folder before every push:

    python3 scripts/pre_push_gate.py

It acts on the repository of the folder it runs in, and finds its own files next
to itself, so a copy elsewhere can check another checkout. It fetches origin,
then checks every commit in origin/main..HEAD, not just the last one:

- the branch contains origin/main, and no commit is a merge;
- each commit's author and committer are this clone's local user.name and
  user.email, and never the global email when that differs;
- each subject has a conventional prefix, and the message has no trailer and no
  closing word before an issue;
- no commit adds a local.properties, .env, keystore or key file, or a line that
  holds a private key, a GitHub token, an AWS access key or a Google API key;
- each commit that changes the saved YouTube responses passes
  scan_saved_responses.py, on that commit's own files;
- each commit that changes a screenshot test folder, src/screenshotTest*,
  passes scan_screenshot_tests.py, on that commit's own files.

When the branch changes or removes a Room schema file that origin/main had
where the branch left it, it runs check_released_schemas.py's check, which asks
GitHub through gh whether a public release exists. A file that main gained
later doesn't count as removed (#417).

Then it checks that nothing is left uncommitted, runs the pull request
workflow's command, and checks again that the build changed no file. After a
build that passed, it reads every module's manifest merge reports and fails
when one names a path outside the checkout and outside Gradle's user home, or
when it finds no report or no path to check (#232). Its own tests run first, so
a broken check fails instead of passing. It prints rule names, commit hashes
and subjects, never an identity or a found value.

--remote-branch origin/<name>, or --remote-branch=origin/<name>, names the
branch on GitHub whose Renovate commits are exempt from the identity rule. It
must start with origin/ and have no .., or the gate stops with exit code 2.
Without it, the gate uses origin/ and the current branch's name, and a
detached HEAD has none, so nothing is exempt. The gate reads the branch under
refs/remotes/, so a local branch or tag with the same name can't stand in for
it.

--no-build skips the build. The gate then ends INCOMPLETE, with exit code 3,
when every other check passed, and FAIL, with exit code 1, when one didn't. It
never ends PASS without the build. It needs Python 3.9 or later.
docs/testing.md#the-pre-push-gate explains each rule.
"""

import os
import re
import shlex
import subprocess
import sys
import unittest

if sys.version_info < (3, 9):
    sys.exit("The pre-push gate needs Python 3.9 or later.")

# Python's compiled files would land in scripts/ as untracked files, which the
# check for uncommitted files would then refuse.
sys.dont_write_bytecode = True
SCRIPTS = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, SCRIPTS)

import check_released_schemas  # noqa: E402
import scan_saved_responses  # noqa: E402
import scan_screenshot_tests  # noqa: E402

SAVED_RESPONSES = "core/youtube/src/test/resources/youtube"
BUILD_COMMAND = [
    "./gradlew",
    "spotlessCheck",
    "detekt",
    "lint",
    "test",
    "testDebugScreenshotTestDefaultTestSuite",
    "assembleDebug",
    "--continue",
    "-Pandroid.builder.sdkDownload=false",
]
# Where AGP writes the manifest merge's report and blame files in each module's build folder.
# Both hold absolute paths, and lint reads the report (#230).
MERGE_REPORTS = os.path.join("outputs", "logs")
MERGE_REPORT = re.compile(r"^manifest-merger-.*-report\.txt$")
MERGE_BLAME = os.path.join("intermediates", "manifest_merge_blame_file")
# A location in a merge report follows "ADDED from ", "MERGED from [<coordinates>] " and the like.
# In a blame file it follows "<line>-->". The rest of a blame file is the merged manifest's XML.
REPORT_LOCATION = re.compile(r"\bfrom (?:\[[^\]]*\] )?(.*)$")
BLAME_LOCATION = re.compile(r"^\d+-->(?:\[[^\]]*\] )?(.*)$")
LINE_AND_COLUMN = re.compile(r"(?::\d+(?::\d+)?(?:-\d+(?::\d+)?)?)?$")
GRADLE_USER_HOME_PROPERTY = "-Dgradle.user.home="
# Where Java finds options for gradlew's JVM, in the order it applies them.
JAVA_OPTION_VARIABLES = ("JAVA_TOOL_OPTIONS", "JDK_JAVA_OPTIONS", "JAVA_OPTS", "GRADLE_OPTS")
# Renovate's commits on its own branches. A fix pushed to Renovate's branch, as
# docs/testing.md says to, sends them again, and they can't carry the clone's
# identity. They are exempt from the identity rule only, and only once they are
# on the remote branch, so the gate never lets a new commit through by name.
RENOVATE = "renovate[bot]"

SUBJECT = re.compile(r"^(feat|fix|docs|test|refactor|build|ci|chore)(\([a-z0-9-]+\))?!?: \S")
TRAILER_NAME = re.compile(
    r"^(co-authored-by|signed-off-by|reviewed-by|acked-by|tested-by|reported-by|"
    r"suggested-by|helped-by|change-id|generated-by)\s*:",
    re.IGNORECASE | re.MULTILINE,
)
CLOSING_WORD = r"\b(?:close[sd]?|fix(?:e[sd])?|resolve[sd]?)\b[\s:]*"
CLOSING = re.compile(
    CLOSING_WORD
    + r"(?:(?:[\w.-]+/[\w.-]+)?#\d+|https?://github\.com/[\w.-]+/[\w.-]+/(?:issues|pull)/\d+)",
    re.IGNORECASE,
)
SECRET_FILE = re.compile(
    r"(?:^|/)(?:local\.properties|\.env(?:\..*)?|[^/]*\.(?:jks|keystore|p12|pfx|pem|key))$",
    re.IGNORECASE,
)
SECRET_CONTENT = [
    ("PRIVATE_KEY", re.compile(r"-----BEGIN [A-Z ]*PRIVATE KEY-----")),
    ("GITHUB_TOKEN", re.compile(r"\b(?:gh[pousr]_[A-Za-z0-9]{36,}|github_pat_[A-Za-z0-9_]{22,})")),
    ("AWS_ACCESS_KEY", re.compile(r"\b(?:AKIA|ASIA)[0-9A-Z]{16}\b")),
    ("GOOGLE_API_KEY", re.compile(r"AIza[0-9A-Za-z_\-]{35}")),
]


def subject_problems(message):
    subject = message.split("\n", 1)[0]
    return [] if SUBJECT.match(subject) else ["SUBJECT_NOT_CONVENTIONAL"]


def trailer_problems(message, parsed_trailers):
    """[parsed_trailers] is what git interpret-trailers --parse printed for [message]."""
    body = message.split("\n", 1)[1] if "\n" in message else ""
    if parsed_trailers.strip() or TRAILER_NAME.search(body):
        return ["TRAILER"]
    return []


def closing_problems(message):
    return ["CLOSING_WORD"] if CLOSING.search(message) else []


def identity_problems(author, committer, local, global_email):
    """Each of [author], [committer] and [local] is (name, email). [global_email] may be None."""
    if not local[0] or not local[1]:
        return ["NO_LOCAL_IDENTITY"]
    problems = []
    for role, (name, email) in (("AUTHOR", author), ("COMMITTER", committer)):
        if (name, email) != local:
            problems.append(role + "_NOT_LOCAL_IDENTITY")
        if global_email and global_email != local[1] and email == global_email:
            problems.append(role + "_IS_GLOBAL_IDENTITY")
    return problems


def secret_file_problems(paths):
    return ["SECRET_FILE " + path for path in paths if SECRET_FILE.search(path)]


def secret_content_problems(added_lines):
    found = []
    for name, pattern in SECRET_CONTENT:
        if any(pattern.search(line) for line in added_lines):
            found.append(name)
    return found


def git(*arguments, check=True):
    result = subprocess.run(
        ["git", *arguments], capture_output=True, text=True, errors="replace"
    )
    if check and result.returncode != 0:
        raise RuntimeError("git " + arguments[0] + " failed")
    return result.stdout


def git_config(scope, key):
    result = subprocess.run(["git", "config", scope, key], capture_output=True, text=True)
    return result.stdout.strip() or None


def tree_id(commit, path):
    result = subprocess.run(
        ["git", "rev-parse", "--verify", "--quiet", commit + ":" + path],
        capture_output=True,
        text=True,
    )
    return result.stdout.strip() or None


def saved_files(commit):
    """Each (path in the folder, bytes) of [commit]'s saved responses, read from Git itself.

    Reading the blobs, instead of an archive, ignores export-ignore and any filter that the
    commit's .gitattributes names, so every file is scanned as the commit holds it.
    """
    listing = subprocess.run(
        ["git", "ls-tree", "-r", "-z", commit, "--", SAVED_RESPONSES],
        capture_output=True,
        check=True,
    ).stdout
    for entry in listing.split(b"\0"):
        if not entry:
            continue
        meta, path = entry.split(b"\t", 1)
        _, kind, blob = meta.split(b" ")
        if kind != b"blob":
            continue
        data = subprocess.run(
            ["git", "cat-file", "blob", blob.decode()], capture_output=True, check=True
        ).stdout
        relative = path.decode("utf-8", errors="replace")[len(SAVED_RESPONSES) + 1 :]
        yield relative, data


def screenshot_files(commit):
    """Each (path, bytes, is_link) of [commit]'s screenshot test folders, read from Git itself.

    Anything other than a plain file, such as a symbolic link or a submodule, counts as a link,
    which the scan refuses.
    """
    listing = subprocess.run(
        ["git", "ls-tree", "-r", "-z", commit], capture_output=True, check=True
    ).stdout
    for entry in listing.split(b"\0"):
        if not entry:
            continue
        meta, raw_path = entry.split(b"\t", 1)
        mode, kind, blob = meta.split(b" ")
        path = raw_path.decode("utf-8", errors="replace")
        if not scan_screenshot_tests.SCREENSHOT_FOLDER.search(path):
            continue
        if kind != b"blob" or mode not in (b"100644", b"100755"):
            yield path, b"", True
            continue
        data = subprocess.run(
            ["git", "cat-file", "blob", blob.decode()], capture_output=True, check=True
        ).stdout
        yield path, data, False


def scan_commit(commit):
    """The findings of the saved-response scan on [commit]'s own files, and how many it read."""
    return scan_saved_responses.scan_files(saved_files(commit))


def check_commit(commit, local, global_email, on_remote_branch):
    """The problems of one commit, as rule names."""
    parents = git("rev-list", "--parents", "-n", "1", commit).split()[1:]
    if len(parents) > 1:
        return ["MERGE_COMMIT: rebase onto origin/main instead"]
    fields = git("log", "-1", "--no-mailmap", "--format=%an%x00%ae%x00%cn%x00%ce", commit)
    author_name, author_email, committer_name, committer_email = fields.rstrip("\n").split("\0")
    message = git("log", "-1", "--format=%B", commit)
    problems = []
    is_renovate = RENOVATE in (author_name, committer_name)
    if not (is_renovate and commit in on_remote_branch):
        problems += identity_problems(
            (author_name, author_email), (committer_name, committer_email), local, global_email
        )
    problems += subject_problems(message)
    parsed = subprocess.run(
        ["git", "interpret-trailers", "--parse"], input=message, capture_output=True, text=True
    ).stdout
    problems += trailer_problems(message, parsed)
    problems += closing_problems(message)
    paths = git(
        "diff-tree", "--no-commit-id", "--name-only", "-r", "--no-renames", "--diff-filter=d",
        commit,
    ).split("\n")
    problems += secret_file_problems([path for path in paths if path])
    # Colours, external diff tools and text conversions from the user's configuration would
    # change the lines, so a secret could hide from the check.
    diff = git(
        "show", "--format=", "--text", "--no-color", "--no-ext-diff", "--no-textconv",
        "--no-renames", "--diff-filter=d", "-U0", commit,
    )
    added = [line[1:] for line in diff.split("\n") if line.startswith("+") and not line.startswith("+++")]
    problems += secret_content_problems(added)
    after = tree_id(commit, SAVED_RESPONSES)
    # A commit that deletes the folder leaves nothing to scan.
    if after is not None and after != tree_id(commit + "^", SAVED_RESPONSES):
        findings, count = scan_commit(commit)
        if count == 0:
            problems.append("SAVED_RESPONSE no file was read")
        for relative, line, depth, kind, key in findings:
            problems.append(f"SAVED_RESPONSE {relative}:{line} depth={depth} {kind} {key}")
    # A commit that only deletes from the folders adds nothing to check.
    if any(scan_screenshot_tests.SCREENSHOT_FOLDER.search(path) for path in paths):
        findings, _ = scan_screenshot_tests.check_files(screenshot_files(commit))
        for path, location, rule in findings:
            problems.append(f"SCREENSHOT_TEST {path}:{location} {rule}")
    return problems


def gradle_user_home(environment):
    """Gradle's user home, as Gradle decides it from [environment].

    The gradle.user.home system property comes first, then GRADLE_USER_HOME, then ~/.gradle.
    Java takes the property from JAVA_TOOL_OPTIONS, then JDK_JAVA_OPTIONS, then the command
    line, where gradlew puts JAVA_OPTS and then GRADLE_OPTS, and the last value wins. Gradle
    takes the property and the variable as they are, with no ~ expanded, and a relative one is
    relative to the folder that gradlew runs in, which is the checkout.
    """
    options = []
    for name in JAVA_OPTION_VARIABLES:
        try:
            options += shlex.split(environment.get(name, ""))
        except ValueError:
            pass
    named = [
        option[len(GRADLE_USER_HOME_PROPERTY) :]
        for option in options
        if option.startswith(GRADLE_USER_HOME_PROPERTY)
    ]
    if named:
        return named[-1]
    # Gradle checks only that the variable is set, so an empty one names the checkout.
    if environment.get("GRADLE_USER_HOME") is not None:
        return environment["GRADLE_USER_HOME"]
    return os.path.join(os.path.expanduser("~"), ".gradle")


def merge_report_files(root):
    """The manifest merge reports and blame files in the module build folders under [root], and
    the other checkouts inside it.

    A folder below [root] with its own .git is another checkout, such as a worktree inside the
    main checkout, so its reports are skipped.
    """
    found = []
    nested = []
    for folder, children, files in os.walk(root):
        if folder != root and ".git" in children + files:
            nested.append(folder)
            children[:] = []
            continue
        # The checkout's own folder may be named build too, and it isn't a module's.
        if folder != root and os.path.basename(folder) == "build":
            children[:] = []
            logs = os.path.join(folder, MERGE_REPORTS)
            if os.path.isdir(logs):
                found += [
                    os.path.join(logs, name)
                    for name in sorted(os.listdir(logs))
                    if MERGE_REPORT.match(name)
                ]
            for blame_folder, blame_children, blame_files in os.walk(
                os.path.join(folder, MERGE_BLAME)
            ):
                blame_children.sort()
                found += [os.path.join(blame_folder, name) for name in sorted(blame_files)]
            continue
        children[:] = sorted(name for name in children if name not in (".git", ".gradle"))
    return found, nested


def folder_prefixes(folders):
    """Each of [folders] with a trailing separator, as given and with its links resolved."""
    prefixes = set()
    for folder in folders:
        for form in (os.path.abspath(folder), os.path.realpath(folder)):
            prefixes.add(form.rstrip(os.sep) + os.sep)
    return prefixes


def report_locations(path):
    """Each (line number, location) in the merge report or blame file at [path]."""
    blame = os.sep + MERGE_BLAME + os.sep in path
    pattern = BLAME_LOCATION if blame else REPORT_LOCATION
    with open(path, encoding="utf-8", errors="replace") as file:
        for number, line in enumerate(file, start=1):
            match = pattern.search(line.rstrip("\n"))
            if match:
                yield number, LINE_AND_COLUMN.sub("", match.group(1), count=1)


def manifest_report_problems(root, gradle_home):
    """The problems of the manifest merge reports under [root], as rule names.

    An absolute path passes when it is under [root] or under [gradle_home], and not under another
    checkout inside [root], such as a worktree inside the main checkout, nor under [root]'s .git
    folder. Each path is judged by where it leads, with its .. parts removed and its symbolic
    links resolved, so a link inside [root] can't hide another checkout. The problems name the
    report and the line, never the path found.
    """
    files, nested = merge_report_files(root)
    allowed = folder_prefixes([root, gradle_home])
    # The main checkout's .git folder can hold worktrees too, such as the maintainer subagent's
    # in .git/maintainer-check/, and nothing else in it is a source file.
    other_checkouts = folder_prefixes(nested + [os.path.join(root, ".git")])
    problems = []
    # Lint reads the report in outputs/logs, so blame files alone don't count.
    if not any(os.sep + MERGE_REPORTS + os.sep in path for path in files):
        problems.append("NO_MANIFEST_MERGE_REPORT")
    if not files:
        return problems
    paths_read = 0
    for path in files:
        for number, location in report_locations(path):
            if not location.startswith("/"):
                continue
            paths_read += 1
            resolved = os.path.realpath(location)
            inside = any(resolved.startswith(prefix) for prefix in allowed)
            in_other = any(resolved.startswith(prefix) for prefix in other_checkouts)
            if not inside or in_other:
                problems.append(f"FOREIGN_PATH {os.path.relpath(path, root)}:{number}")
    if paths_read == 0:
        problems.append("NO_PATH_READ")
    return problems


def run_own_tests():
    suite = unittest.defaultTestLoader.discover(os.path.join(SCRIPTS, "tests"))
    result = unittest.TextTestRunner(stream=open(os.devnull, "w")).run(suite)
    return result.wasSuccessful(), result.testsRun


def uncommitted():
    return git("status", "--porcelain", "--untracked-files=all").strip()


def named_remote_branch(arguments):
    """The branch that --remote-branch names, or None without it.

    Raises ValueError unless it names a branch under origin/, because any other
    ref, such as HEAD, would exempt Renovate commits that aren't on GitHub.
    """
    named = None
    for index, argument in enumerate(arguments):
        if argument == "--remote-branch":
            named = arguments[index + 1] if index + 1 < len(arguments) else ""
        elif argument.startswith("--remote-branch="):
            named = argument.split("=", 1)[1]
    if named is not None and (
        not named.startswith("origin/") or named == "origin/" or ".." in named
    ):
        raise ValueError("--remote-branch must name a branch under origin/, such as origin/feat/x.")
    return named


def remote_branch_of(named, branch):
    """The [named] remote branch, else origin/[branch], as a full ref, or None if detached."""
    if named is not None:
        return "refs/remotes/" + named
    return None if branch == "HEAD" else "refs/remotes/origin/" + branch


def where_the_branch_left_main():
    """The newest commit that HEAD and origin/main share, or None if they share none."""
    command = ["git", "merge-base", "origin/main", "HEAD"]
    return subprocess.run(command, capture_output=True, text=True).stdout.strip() or None


def main(arguments, own_tests=True):
    """Runs the gate and returns its exit code. [own_tests] is false only in the gate's tests."""
    build = "--no-build" not in arguments
    failed = False
    try:
        named = named_remote_branch(arguments)
    except ValueError as error:
        print("FAIL " + str(error))
        return 2

    def verdict(name, passed, detail=""):
        nonlocal failed
        failed = failed or not passed
        print(("PASS " if passed else "FAIL ") + name + (" " + detail if detail else ""))

    if own_tests:
        passed, count = run_own_tests()
        verdict("gate's own tests", passed, f"tests={count}")
        if not passed:
            return 1

    root = git("rev-parse", "--show-toplevel").strip()
    os.chdir(root)
    git("fetch", "--quiet", "origin")
    verdict(
        "branch contains origin/main",
        subprocess.run(["git", "merge-base", "--is-ancestor", "origin/main", "HEAD"]).returncode
        == 0,
    )
    commits = git("rev-list", "--reverse", "origin/main..HEAD").split()
    if not commits:
        print("Nothing to push: HEAD has no commit that origin/main lacks.")
        return 1 if failed else 0

    local = (git_config("--local", "user.name"), git_config("--local", "user.email"))
    global_email = git_config("--global", "user.email")
    branch = git("rev-parse", "--abbrev-ref", "HEAD").strip()
    remote_branch = remote_branch_of(named, branch)
    on_remote_branch = set()
    if remote_branch is not None and tree_id(remote_branch, "") is not None:
        on_remote_branch = set(git("rev-list", remote_branch).split())

    for commit in commits:
        subject = git("log", "-1", "--format=%s", commit).strip()
        problems = check_commit(commit, local, global_email, on_remote_branch)
        verdict("commit " + commit[:7] + " " + subject, not problems)
        for problem in problems:
            print("    " + problem)

    # Only a branch that touches these files asks GitHub, so the gate needs gh only then. The base
    # is where the branch left main, so one that is only behind isn't blamed for main's new files.
    left_main = where_the_branch_left_main()
    if left_main is None:
        verdict("released Room schemas", False, "HEAD has no commit in common with origin/main")
    elif check_released_schemas.differing_files(left_main):
        result, lines = check_released_schemas.check(left_main)
        verdict("released Room schemas", result == check_released_schemas.PASS)
        for line in lines:
            print("    " + line)

    left = uncommitted()
    verdict("nothing uncommitted", not left, "" if not left else "commit or stash every change")
    if not build:
        if failed:
            print("FAIL: the gate failed.")
            return 1
        print("INCOMPLETE: the build didn't run, so the gate didn't pass.")
        return 3
    if left:
        print("FAIL: the build would check files that the push doesn't send.")
        return 1
    built = subprocess.run(BUILD_COMMAND).returncode == 0
    verdict("full build and every test", built)
    left = uncommitted()
    verdict("the build changed no file", not left)
    # A build that failed may not have merged the manifests, so the reports could be missing or old.
    if built:
        problems = manifest_report_problems(root, gradle_user_home(os.environ))
        verdict(
            "manifest merge reports name only this checkout",
            not problems,
            "" if not problems else "see docs/testing.md#manifest-merge-reports",
        )
        for problem in problems:
            print("    " + problem)
    print("PASS: the gate passed." if not failed else "FAIL: the gate failed.")
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
