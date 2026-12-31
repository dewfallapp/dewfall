"""Tests of check_released_schemas.py, with a repository of their own and GitHub's answers made here.

None of them reaches GitHub: each test gives the check the answer that gh would print.
"""

import contextlib
import io
import json
import os
import subprocess
import sys
import tempfile
import unittest
from unittest import mock

sys.dont_write_bytecode = True
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), ".."))

import check_released_schemas as schemas  # noqa: E402
from test_gate_with_git import GitRepository  # noqa: E402

FOLDER = schemas.SCHEMAS + "/a.b.Database"
ONE = FOLDER + "/1.json"
TWO = FOLDER + "/2.json"

# What gh printed for dewfallapp/dewfall on December 31, 2026, when it had no release.
NO_RELEASE = (
    '[{"data":{"repository":{"releases":{"pageInfo":{"hasNextPage":false,"endCursor":null},'
    '"nodes":[]}}}}]'
)
# One release from what it printed for TeamNewPipe/NewPipe that day, with one of its files.
REAL_RELEASE = {
    "tagName": "v0.29.4",
    "isDraft": False,
    "tagCommit": {"file": {"object": {"entries": [{
        "name": "org.schabi.newpipe.database.AppDatabase",
        "mode": 16384,
        "type": "tree",
        "oid": "afcf3b4149d13dada80a8c3ddc57f1f35014aed7",
        "object": {"entries": [{
            "name": "9.json",
            "mode": 33188,
            "type": "blob",
            "oid": "b9a618638e72617e784e07665ac3b48c378d50de",
        }]},
    }]}}},
}


def answer(*pages):
    """GitHub's answer with [pages], each a list of releases."""
    return json.dumps([
        {"data": {"repository": {"releases": {
            "pageInfo": {"hasNextPage": index < len(pages) - 1, "endCursor": "x"},
            "nodes": page,
        }}}}
        for index, page in enumerate(pages)
    ])


class ReleasedSchemasTest(unittest.TestCase):
    def setUp(self):
        self.folder = tempfile.TemporaryDirectory()
        self.saved_directory = os.getcwd()
        self.saved_environment = dict(os.environ)
        os.environ["GIT_CONFIG_GLOBAL"] = os.path.join(self.folder.name, "no-global-config")
        os.environ["GIT_CONFIG_NOSYSTEM"] = "1"
        self.repository = GitRepository(self.folder.name)
        os.chdir(self.repository.path)
        self.base = self.commit({ONE: "one\n"})

    def tearDown(self):
        os.chdir(self.saved_directory)
        os.environ.clear()
        os.environ.update(self.saved_environment)
        self.folder.cleanup()

    def commit(self, files):
        for path, text in files.items():
            self.repository.write(path, text)
        return self.repository.commit("test: write files")

    def release(self, tag="v1.0.0", commit=None, draft=False):
        """A release of [commit], by default the first one, as GitHub lists it."""
        entries = {}
        listing = self.repository.run_git("ls-tree", "-r", commit or self.base, schemas.SCHEMAS)
        for line in listing.split("\n"):
            meta, path = line.split("\t")
            mode, kind, blob = meta.split(" ")
            _, folder, name = path.rsplit("/", 2)
            entries.setdefault(folder, []).append(
                {"name": name, "mode": int(mode, 8), "type": kind, "oid": blob}
            )
        return {"tagName": tag, "isDraft": draft, "tagCommit": {"file": {"object": {"entries": [
            {"name": folder, "mode": 16384, "type": "tree", "oid": "x", "object": {"entries": files}}
            for folder, files in entries.items()
        ]}}}}

    def result(self, reply, base=None):
        return schemas.check(base or self.base, lambda: reply)

    def assert_fails(self, reply, *words, base=None):
        result, lines = self.result(reply, base)
        self.assertEqual(schemas.FAIL, result, lines)
        for word in words:
            self.assertIn(word, "\n".join(lines))

    def assert_passes(self, reply, base=None):
        result, lines = self.result(reply, base)
        self.assertEqual(schemas.PASS, result, lines)
        return lines

    # Files that differ from the base commit.

    def test_a_new_file_doesnt_differ(self):
        self.commit({TWO: "two\n", "docs/notes.md": "Notes\n"})

        self.assertEqual([], schemas.differing_files(self.base))
        self.assert_passes(answer([self.release()]))

    def test_a_change_outside_the_folder_doesnt_differ(self):
        self.commit({"docs/notes.md": "Notes\n", schemas.SCHEMAS + "-old/1.json": "x\n"})

        self.assertEqual([], schemas.differing_files(self.base))

    def test_every_way_to_change_a_file_differs(self):
        full = os.path.join(self.repository.path, ONE)

        def link():
            os.remove(full)
            os.symlink("elsewhere.json", full)

        changes = {
            "changed": lambda: self.repository.write(ONE, "other\n"),
            "deleted": lambda: self.repository.run_git("rm", "--quiet", ONE),
            "renamed": lambda: self.repository.run_git("mv", ONE, TWO),
            "folder moved": lambda: self.repository.run_git("mv", FOLDER, FOLDER + "2"),
            "file mode": lambda: os.chmod(full, 0o755),
            "link": link,
        }
        for name, change in changes.items():
            with self.subTest(name):
                self.repository.run_git("reset", "--quiet", "--hard", self.base)
                change()
                # Keeps the folder from being empty, which fails for another reason.
                self.commit({FOLDER + "/3.json": "three\n"})

                self.assertEqual([ONE], schemas.differing_files(self.base))
                self.assert_fails(answer([self.release()]), ONE, "v1.0.0")
                self.assert_passes(NO_RELEASE)

    def test_a_folder_without_schema_files_fails(self):
        self.repository.run_git("rm", "--quiet", "-r", schemas.SCHEMAS)
        self.commit({"docs/notes.md": "Notes\n"})

        self.assert_fails(NO_RELEASE, "HEAD has no file in " + schemas.SCHEMAS)

    def test_a_base_that_cant_be_read_fails(self):
        self.assert_fails(NO_RELEASE, "Can't read the commits", base="0" * 40)

    # Files of a public release.

    def test_a_wrong_file_fails_also_when_the_base_already_has_it(self):
        wrong = self.commit({ONE: "wrong\n"})
        self.commit({"docs/notes.md": "Notes\n"})

        self.assert_fails(answer([self.release()]), ONE + " differs from", base=wrong)

    def test_a_missing_file_fails_also_when_the_base_already_lacks_it(self):
        self.repository.run_git("rm", "--quiet", ONE)
        wrong = self.commit({TWO: "two\n"})

        self.assert_fails(answer([self.release()]), ONE + " is gone", base=wrong)

    def test_only_the_released_content_repairs_a_wrong_file(self):
        reply = answer([self.release()])
        wrong = self.commit({ONE: "wrong\n"})

        self.commit({ONE: "also wrong\n"})
        self.assert_fails(reply, ONE, base=wrong)
        self.commit({ONE: "one\n"})
        self.assert_passes(reply, base=wrong)

    def test_releases_with_different_contents_accept_either(self):
        other = self.commit({ONE: "other\n"})
        reply = answer([self.release("v2", other), self.release("v1")])

        self.assert_passes(reply)
        self.commit({ONE: "one\n"})
        self.assert_passes(reply, base=other)
        self.commit({ONE: "third\n"})
        self.assert_fails(reply, ONE, base=other)

    # A file on main that no release has yet.

    def test_a_file_on_main_without_a_release_is_frozen_once_any_release_exists(self):
        main = self.commit({TWO: "two\n"})
        self.commit({TWO: "changed\n"})

        self.assert_fails(answer([self.release()]), TWO + " is on main and changed", base=main)
        lines = self.assert_passes(NO_RELEASE, base=main)
        self.assertIn(TWO + " differs from the base commit", lines)

    # Which releases count.

    def test_which_releases_are_public(self):
        pre_release = dict(self.release("v1.0.0-beta.1"), isPrerelease=True)
        nightly = self.release("nightly-20270101")
        draft = self.release("v1", draft=True)
        cases = {
            "none": (NO_RELEASE, []),
            "release": (answer([self.release("v1")]), ["v1"]),
            "pre-release": (answer([pre_release]), ["v1.0.0-beta.1"]),
            "draft": (answer([draft]), []),
            "nightly": (answer([nightly]), []),
            "nightly and release": (answer([nightly, self.release("v1")]), ["v1"]),
            "second page": (answer([nightly, draft], [self.release("v1")]), ["v1"]),
            "another tag": (answer([self.release("dewfall_one")]), ["dewfall_one"]),
        }
        for name, (reply, tags) in cases.items():
            with self.subTest(name):
                self.assertEqual(tags, [tag for tag, _ in schemas.public_releases(reply)])

    def test_githubs_file_mode_and_hash_are_read_as_git_writes_them(self):
        path = schemas.SCHEMAS + "/org.schabi.newpipe.database.AppDatabase/9.json"

        self.assertEqual(
            [("v0.29.4", {path: (0o100644, "b9a618638e72617e784e07665ac3b48c378d50de")})],
            schemas.public_releases(answer([REAL_RELEASE])),
        )
        self.assertEqual(0o100644, schemas.schema_files("HEAD")[ONE][0])

    # Answers that can't be used.

    def unusable_answers(self):
        no_commit = dict(self.release(), tagCommit=None)
        no_folder = dict(self.release(), tagCommit={"file": None})
        empty = dict(self.release(), tagCommit={"file": {"object": {"entries": []}}})
        no_draft = self.release()
        del no_draft["isDraft"]
        deeper = json.loads(json.dumps(REAL_RELEASE))
        folder = deeper["tagCommit"]["file"]["object"]["entries"][0]
        folder["object"]["entries"][0]["type"] = "tree"
        cut_off = json.loads(answer([], []))[:1]
        return {
            "no text": "",
            "not JSON": "<html>",
            "no page": "[]",
            "another shape": '{"message": "Not Found"}',
            "no repository": '[{"data":{"repository":null}}]',
            "no list": '[{"data":{"repository":{"releases":{"nodes":null}}}}]',
            "no commit": answer([no_commit]),
            "no folder": answer([no_folder]),
            "empty folder": answer([empty]),
            "no isDraft": answer([no_draft]),
            "isDraft is null": answer([dict(self.release(), isDraft=None)]),
            "a deeper folder": answer([deeper]),
            "a page is missing": json.dumps(cut_off),
        }

    def test_an_unusable_answer_fails_only_when_a_file_differs(self):
        for name, reply in self.unusable_answers().items():
            with self.subTest(name):
                self.repository.run_git("reset", "--quiet", "--hard", self.base)
                self.assertEqual(schemas.WARN, self.result(reply)[0])
                self.commit({ONE: "changed\n"})
                self.assert_fails(reply, "Can't ask GitHub", "Run this check again", ONE)

    def test_gh_that_doesnt_answer_cant_be_asked(self):
        failed = subprocess.CompletedProcess([], 1, b"[]", b"gh: Not Found.\n")
        cases = {
            "isn't installed": mock.Mock(side_effect=FileNotFoundError()),
            "no answer in 60 seconds": mock.Mock(side_effect=subprocess.TimeoutExpired("gh", 60)),
            "exit code 1, gh: Not Found$": mock.Mock(return_value=failed),
        }
        for words, run in cases.items():
            with self.subTest(words):
                with mock.patch.object(schemas.subprocess, "run", run):
                    with self.assertRaisesRegex(schemas.CannotAsk, words):
                        schemas.ask_github()

    # The script's own exit code and first line, as the workflow sees them.

    def run_script(self, reply, *arguments):
        output = io.StringIO()
        with contextlib.redirect_stdout(output):
            code = schemas.main(list(arguments) or [self.base], lambda: reply)
        return code, output.getvalue()

    def test_the_exit_code_and_the_mark_for_github(self):
        released = answer([self.release()])
        for reply, code, start in (
            (NO_RELEASE, 0, "PASS No public release"),
            (released, 0, "PASS No released schema file changed"),
            ("", 0, "::warning::Can't ask GitHub"),
        ):
            with self.subTest(start):
                actual, output = self.run_script(reply)
                self.assertEqual(code, actual)
                self.assertTrue(output.startswith(start), output)
        self.commit({ONE: "changed\n"})
        for reply, code, start in (
            (NO_RELEASE, 0, "PASS No public release"),
            (released, 1, "::error::A schema file must not change"),
            ("", 1, "::error::Can't ask GitHub"),
        ):
            with self.subTest("changed, " + start):
                actual, output = self.run_script(reply)
                self.assertEqual(code, actual)
                self.assertTrue(output.startswith(start), output)
                self.assertIn(ONE, output)

    def test_the_script_takes_one_commit(self):
        for arguments in (["a", "b"], ["--help"]):
            with self.subTest(arguments):
                self.assertEqual(2, self.run_script(NO_RELEASE, *arguments)[0])


if __name__ == "__main__":
    unittest.main()
