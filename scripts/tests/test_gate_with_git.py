"""Tests of pre_push_gate.py against real commits, in a repository of its own.

Each test builds a small repository, with a bare one as its origin, in a
temporary folder, and runs the gate's functions there. The user's own Git
configuration is left out, so a setting such as signing or a colour can't
change the result.
"""

import contextlib
import io
import os
import subprocess
import sys
import tempfile
import unittest
from unittest import mock

sys.dont_write_bytecode = True
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), ".."))

import check_released_schemas  # noqa: E402
import pre_push_gate  # noqa: E402

LOCAL = ("A Maintainer", "maintainer@example.com")
SAVED = pre_push_gate.SAVED_RESPONSES
SCREENSHOT_KOTLIN = "feature/x-ui/src/screenshotTest/kotlin/a/b/XScreenshots.kt"


class GitRepository:
    """A repository with a bare origin, whose main has one commit."""

    def __init__(self, folder):
        self.path = os.path.join(folder, "work")
        origin = os.path.join(folder, "origin.git")
        self.run_git("init", "--quiet", "--bare", origin, cwd=folder)
        self.run_git("init", "--quiet", "-b", "main", self.path, cwd=folder)
        self.run_git("config", "--local", "user.name", LOCAL[0])
        self.run_git("config", "--local", "user.email", LOCAL[1])
        self.run_git("remote", "add", "origin", origin)
        self.write(SAVED + "/set/01-a.json", '{"gl":"GB"}')
        self.commit("test: add a saved set")
        self.run_git("push", "--quiet", "origin", "main")
        self.run_git("checkout", "--quiet", "-b", "work")

    def run_git(self, *arguments, cwd=None, name=None, email=None):
        environment = dict(os.environ)
        if name:
            environment.update(
                GIT_AUTHOR_NAME=name,
                GIT_AUTHOR_EMAIL=email,
                GIT_COMMITTER_NAME=name,
                GIT_COMMITTER_EMAIL=email,
            )
        return subprocess.run(
            ["git", *arguments],
            cwd=cwd or self.path,
            env=environment,
            capture_output=True,
            text=True,
            check=True,
        ).stdout.strip()

    def write(self, path, text):
        full = os.path.join(self.path, path)
        os.makedirs(os.path.dirname(full), exist_ok=True)
        with open(full, "w") as file:
            file.write(text)

    def commit(self, message, name=None, email=None):
        self.run_git("add", "-A")
        self.run_git("commit", "--quiet", "-m", message, name=name, email=email)
        return self.run_git("rev-parse", "HEAD")


class GateWithGitTest(unittest.TestCase):
    def setUp(self):
        self.folder = tempfile.TemporaryDirectory()
        self.saved_directory = os.getcwd()
        self.saved_environment = dict(os.environ)
        # Leave the user's global and system Git configuration out.
        os.environ["GIT_CONFIG_GLOBAL"] = os.path.join(self.folder.name, "no-global-config")
        os.environ["GIT_CONFIG_NOSYSTEM"] = "1"
        self.repository = GitRepository(self.folder.name)
        os.chdir(self.repository.path)

    def tearDown(self):
        os.chdir(self.saved_directory)
        os.environ.clear()
        os.environ.update(self.saved_environment)
        self.folder.cleanup()

    def problems_of(self, commit, on_remote_branch=frozenset()):
        return pre_push_gate.check_commit(commit, LOCAL, None, set(on_remote_branch))

    def run_gate(self):
        output = io.StringIO()
        with contextlib.redirect_stdout(output):
            code = pre_push_gate.main(["--no-build"], own_tests=False)
        return code, output.getvalue()

    def test_a_good_commit_has_no_problems(self):
        self.repository.write("docs/notes.md", "Notes\n")
        commit = self.repository.commit("docs: add notes")

        self.assertEqual([], self.problems_of(commit))

    def test_a_merge_commit_is_refused(self):
        self.repository.run_git("checkout", "--quiet", "-b", "side")
        self.repository.write("docs/side.md", "Side\n")
        self.repository.commit("docs: add a side note")
        self.repository.run_git("checkout", "--quiet", "work")
        self.repository.write("docs/work.md", "Work\n")
        self.repository.commit("docs: add a work note")
        self.repository.run_git("merge", "--quiet", "--no-ff", "-m", "Merge side", "side")
        merge = self.repository.run_git("rev-parse", "HEAD")

        problems = self.problems_of(merge)

        self.assertEqual(1, len(problems))
        self.assertTrue(problems[0].startswith("MERGE_COMMIT"))

    def test_renovate_is_exempt_from_the_identity_rule_only_once_on_the_remote_branch(self):
        self.repository.write("gradle/libs.versions.toml", "[versions]\n")
        commit = self.repository.commit(
            "build: update a library", name="renovate[bot]", email="bot@example.com"
        )

        self.assertEqual([], self.problems_of(commit, on_remote_branch={commit}))
        self.assertIn("AUTHOR_NOT_LOCAL_IDENTITY", self.problems_of(commit))

    def test_a_commit_that_changes_saved_responses_is_scanned(self):
        self.repository.write(SAVED + "/set/02-b.json", '{"a":"8.8.8.8"}')
        commit = self.repository.commit("test: save another answer")

        problems = self.problems_of(commit)

        self.assertEqual(["SAVED_RESPONSE set/02-b.json:1 depth=0 IPV4_ADDRESS -"], problems)

    def test_a_commit_that_leaves_saved_responses_alone_isnt_scanned(self):
        # Main's own saved set would fail the scan, so a scan here would show.
        self.repository.write(SAVED + "/set/01-a.json", '{"a":"8.8.8.8"}')
        self.repository.commit("test: plant an address")
        self.repository.write("docs/notes.md", "Notes\n")
        commit = self.repository.commit("docs: add notes")

        self.assertEqual([], self.problems_of(commit))

    def test_a_commit_that_deletes_the_saved_responses_passes(self):
        self.repository.run_git("rm", "--quiet", "-r", SAVED)
        commit = self.repository.commit("test: remove the saved sets")

        self.assertEqual([], self.problems_of(commit))

    def test_a_commit_that_changes_screenshot_tests_is_scanned(self):
        self.repository.write(SCREENSHOT_KOTLIN, 'package a.b\n\nprintln("x")\n')
        commit = self.repository.commit("test: add a screenshot test")

        self.assertEqual(
            [f"SCREENSHOT_TEST {SCREENSHOT_KOTLIN}:3 LINE_NOT_ALLOWED"], self.problems_of(commit)
        )

    def test_a_commit_with_good_screenshot_wrappers_passes(self):
        self.repository.write(
            SCREENSHOT_KOTLIN,
            "package a.b\n\n@PreviewTest\n@Preview(name = \"Light\")\n@Composable\n"
            "private fun AScreenshot() = APreview()\n",
        )
        commit = self.repository.commit("test: add a screenshot test")

        self.assertEqual([], self.problems_of(commit))

    def test_a_commit_that_leaves_screenshot_tests_alone_isnt_scanned(self):
        # This file would fail the scan, so a scan of the second commit would show.
        self.repository.write(SCREENSHOT_KOTLIN, 'println("x")\n')
        self.repository.commit("test: plant a call")
        self.repository.write("docs/notes.md", "Notes\n")
        commit = self.repository.commit("docs: add notes")

        self.assertEqual([], self.problems_of(commit))

    def test_a_linked_screenshot_file_is_refused(self):
        self.repository.write("elsewhere/B.kt", 'println("x")\n')
        link = os.path.join(self.repository.path, SCREENSHOT_KOTLIN)
        os.makedirs(os.path.dirname(link))
        os.symlink(os.path.join(self.repository.path, "elsewhere/B.kt"), link)
        commit = self.repository.commit("test: link a screenshot test")

        self.assertEqual(
            [f"SCREENSHOT_TEST {SCREENSHOT_KOTLIN}:0 SYMBOLIC_LINK"], self.problems_of(commit)
        )

    def test_a_link_in_place_of_a_screenshot_folder_is_refused(self):
        self.repository.write("elsewhere/kotlin/a/B.kt", 'println("x")\n')
        folder = os.path.join(self.repository.path, "feature/x-ui/src")
        os.makedirs(folder)
        os.symlink(
            os.path.join(self.repository.path, "elsewhere"), os.path.join(folder, "screenshotTest")
        )
        commit = self.repository.commit("test: link a screenshot folder")

        self.assertEqual(
            ["SCREENSHOT_TEST feature/x-ui/src/screenshotTest:0 SYMBOLIC_LINK"],
            self.problems_of(commit),
        )

    def test_a_secret_file_is_refused(self):
        self.repository.write("local.properties", "sdk.dir=/somewhere\n")
        commit = self.repository.commit("chore: add a file")

        self.assertEqual(["SECRET_FILE local.properties"], self.problems_of(commit))

    def test_the_gate_ends_incomplete_without_the_build_when_every_commit_passes(self):
        self.repository.write("docs/notes.md", "Notes\n")
        self.repository.commit("docs: add notes")

        code, output = self.run_gate()

        self.assertEqual(3, code)
        self.assertIn("INCOMPLETE", output)

    def test_the_gate_fails_without_the_build_when_a_commit_fails(self):
        self.repository.write("docs/notes.md", "Notes\n")
        self.repository.commit("Add notes")

        code, output = self.run_gate()

        self.assertEqual(1, code)
        self.assertIn("SUBJECT_NOT_CONVENTIONAL", output)
        self.assertNotIn("INCOMPLETE", output)

    def test_the_gate_fails_when_a_file_isnt_committed(self):
        self.repository.write("docs/notes.md", "Notes\n")
        self.repository.commit("docs: add notes")
        self.repository.write("docs/draft.md", "Draft\n")

        code, output = self.run_gate()

        self.assertEqual(1, code)
        self.assertIn("FAIL nothing uncommitted", output)

    def test_a_detached_head_exempts_no_renovate_commit_unless_the_branch_is_named(self):
        self.repository.write("gradle/libs.versions.toml", "[versions]\n")
        self.repository.commit("build: update a library", name="renovate[bot]", email="bot@example.com")
        self.repository.run_git("push", "--quiet", "origin", "work")
        self.repository.run_git("checkout", "--quiet", "--detach")

        code, output = self.run_gate()
        self.assertEqual(1, code)
        self.assertIn("AUTHOR_NOT_LOCAL_IDENTITY", output)

        named = io.StringIO()
        with contextlib.redirect_stdout(named):
            code = pre_push_gate.main(
                ["--no-build", "--remote-branch", "origin/work"], own_tests=False
            )
        self.assertEqual(3, code)
        self.assertNotIn("AUTHOR_NOT_LOCAL_IDENTITY", named.getvalue())

        with_equals = io.StringIO()
        with contextlib.redirect_stdout(with_equals):
            code = pre_push_gate.main(["--no-build", "--remote-branch=origin/work"], own_tests=False)
        self.assertEqual(3, code)
        self.assertNotIn("AUTHOR_NOT_LOCAL_IDENTITY", with_equals.getvalue())

    def test_a_local_branch_named_like_the_remote_one_exempts_nothing(self):
        self.repository.write("gradle/libs.versions.toml", "[versions]\n")
        self.repository.commit("build: update a library", name="renovate[bot]", email="bot@example.com")
        self.repository.run_git("branch", "origin/unpushed")
        self.repository.run_git("checkout", "--quiet", "--detach")

        output = io.StringIO()
        with contextlib.redirect_stdout(output):
            code = pre_push_gate.main(
                ["--no-build", "--remote-branch", "origin/unpushed"], own_tests=False
            )

        self.assertEqual(1, code)
        self.assertIn("AUTHOR_NOT_LOCAL_IDENTITY", output.getvalue())

    def test_the_remote_branch_must_be_under_origin(self):
        for arguments in (
            ["--remote-branch", "HEAD"],
            ["--remote-branch=main"],
            ["--remote-branch", "origin/"],
            ["--remote-branch", "origin/../main"],
            ["--remote-branch"],
        ):
            with self.subTest(arguments=arguments):
                output = io.StringIO()
                with contextlib.redirect_stdout(output):
                    code = pre_push_gate.main(["--no-build"] + arguments, own_tests=False)
                self.assertEqual(2, code)
                self.assertIn("--remote-branch must name a branch under origin/", output.getvalue())

    def test_the_gate_has_nothing_to_check_without_new_commits(self):
        self.repository.run_git("checkout", "--quiet", "main")

        code, output = self.run_gate()

        self.assertEqual(0, code)
        self.assertIn("Nothing to push", output)

    def run_gate_on_a_changed_schema(self, answer):
        """Runs the gate on a branch that changes a schema file, with [answer] as GitHub's."""
        schema = check_released_schemas.SCHEMAS + "/a.Database/1.json"
        self.repository.write(schema, "one\n")
        self.repository.commit("feat: add the database")
        self.repository.run_git("push", "--quiet", "origin", "work:main")
        self.repository.write(schema, "two\n")
        self.repository.commit("feat: change a table")
        with mock.patch.object(check_released_schemas, "ask_github", return_value=answer):
            return self.run_gate()

    def test_a_changed_schema_file_passes_before_the_first_public_release(self):
        code, output = self.run_gate_on_a_changed_schema(
            '[{"data":{"repository":{"releases":{"pageInfo":{"hasNextPage":false,'
            '"endCursor":null},"nodes":[]}}}}]'
        )

        self.assertEqual(3, code)
        self.assertIn("PASS released Room schemas", output)

    def test_a_changed_schema_file_fails_when_the_check_does(self):
        code, output = self.run_gate_on_a_changed_schema("not an answer")

        self.assertEqual(1, code)
        self.assertIn("FAIL released Room schemas", output)
        self.assertIn("a.Database/1.json", output)

    def test_a_branch_that_leaves_the_schema_files_alone_never_asks_github(self):
        self.repository.write("docs/notes.md", "Notes\n")
        self.repository.commit("docs: add notes")
        with mock.patch.object(check_released_schemas, "ask_github") as ask:
            code, output = self.run_gate()

        self.assertEqual(3, code)
        self.assertNotIn("released Room schemas", output)
        ask.assert_not_called()

    def main_gains_a_schema_file(self):
        """Commits a schema file on origin/main that the current branch lacks, 2.json."""
        branch = self.repository.run_git("rev-parse", "--abbrev-ref", "HEAD").strip()
        self.repository.run_git("checkout", "--quiet", "--detach", "origin/main")
        self.repository.write(check_released_schemas.SCHEMAS + "/a.Database/2.json", "new\n")
        self.repository.commit("feat: add a table")
        self.repository.run_git("push", "--quiet", "origin", "HEAD:main")
        self.repository.run_git("checkout", "--quiet", branch)

    def test_a_branch_only_behind_a_new_schema_file_isnt_blamed_for_it(self):
        self.repository.write("docs/notes.md", "Notes\n")
        self.repository.commit("docs: add notes")
        self.main_gains_a_schema_file()
        with mock.patch.object(check_released_schemas, "ask_github") as ask:
            code, output = self.run_gate()

        self.assertEqual(1, code)
        self.assertEqual(
            ["FAIL branch contains origin/main", "FAIL: the gate failed."],
            [line for line in output.splitlines() if line.startswith("FAIL")],
        )
        self.assertNotIn("released Room schemas", output)
        ask.assert_not_called()

    def test_a_changed_schema_file_fails_on_a_branch_behind_main_too(self):
        schema = check_released_schemas.SCHEMAS + "/a.Database/1.json"
        self.repository.write(schema, "one\n")
        self.repository.commit("feat: add the database")
        self.repository.run_git("push", "--quiet", "origin", "work:main")
        released = check_released_schemas.schema_files("HEAD")
        self.repository.write(schema, "two\n")
        self.repository.commit("feat: change a table")
        self.main_gains_a_schema_file()
        with mock.patch.object(check_released_schemas, "ask_github", return_value="[]"):
            with mock.patch.object(
                check_released_schemas, "public_releases", return_value=[("v1.0.0", released)]
            ):
                code, output = self.run_gate()

        self.assertEqual(1, code)
        self.assertIn("FAIL released Room schemas", output)
        self.assertIn("a.Database/1.json differs from the public release v1.0.0", output)
        self.assertNotIn("2.json", output)

    def test_a_branch_without_a_common_commit_with_main_fails_with_the_reason(self):
        self.repository.run_git("checkout", "--quiet", "--orphan", "unrelated")
        self.repository.commit("docs: start again")
        code, output = self.run_gate()

        self.assertEqual(1, code)
        self.assertIn("FAIL released Room schemas", output)
        self.assertIn("no commit in common with origin/main", output)

    def run_gate_with_build(self, report_path):
        """Runs the whole gate, with a build that does nothing, on a commit that ignores build/.

        The app's merge report names [report_path].
        """
        self.repository.write(".gitignore", "build/\n")
        self.repository.commit("chore: ignore build folders")
        self.repository.write(
            "app/build/outputs/logs/manifest-merger-debug-report.txt",
            "manifest\nADDED from " + report_path + ":2:1-67:12\n",
        )
        os.environ["GRADLE_USER_HOME"] = os.path.join(self.folder.name, "gradle-home")
        output = io.StringIO()
        with mock.patch.object(pre_push_gate, "BUILD_COMMAND", ["true"]):
            with contextlib.redirect_stdout(output):
                code = pre_push_gate.main([], own_tests=False)
        return code, output.getvalue()

    def test_the_gate_passes_when_the_merge_report_names_this_checkout(self):
        root = self.repository.run_git("rev-parse", "--show-toplevel")

        code, output = self.run_gate_with_build(root + "/app/src/main/AndroidManifest.xml")

        self.assertEqual(0, code)
        self.assertIn("PASS manifest merge reports name only this checkout", output)
        self.assertIn("PASS: the gate passed.", output)

    def test_the_gate_fails_when_the_merge_report_names_another_checkout(self):
        other = os.path.join(self.folder.name, "other-checkout")

        code, output = self.run_gate_with_build(other + "/app/src/main/AndroidManifest.xml")

        self.assertEqual(1, code)
        self.assertIn("FAIL manifest merge reports name only this checkout", output)
        self.assertIn(
            "    FOREIGN_PATH app/build/outputs/logs/manifest-merger-debug-report.txt:2", output
        )
        self.assertNotIn(other, output)
        self.assertIn("FAIL: the gate failed.", output)

    def test_the_gate_skips_the_report_check_when_the_build_fails(self):
        self.repository.write(".gitignore", "build/\n")
        self.repository.commit("chore: ignore build folders")
        output = io.StringIO()
        with mock.patch.object(pre_push_gate, "BUILD_COMMAND", ["false"]):
            with contextlib.redirect_stdout(output):
                code = pre_push_gate.main([], own_tests=False)

        self.assertEqual(1, code)
        self.assertIn("FAIL full build and every test", output.getvalue())
        self.assertNotIn("manifest merge reports", output.getvalue())


if __name__ == "__main__":
    unittest.main()
