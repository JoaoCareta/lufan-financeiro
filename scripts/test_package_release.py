import tarfile
import unittest

from package_release import build_bundle
from test_deploy_release import Host


class PackageReleaseTest(Host):
    def contents(self, folder):
        build_bundle(folder / "api", folder / "web", folder / "release.tar.gz")
        with tarfile.open(folder / "release.tar.gz") as bundle:
            return {entry.name: bundle.extractfile(entry).read() for entry in bundle if entry.isfile()}

    def test_the_package_has_the_whole_api_and_the_page_without_the_local_warning(self):
        self.assertEqual({"api/lib/lufan-financeiro.jar": b"um", "api/lib/finance-titles.jar": b"titulos", "api/bin/lufan-financeiro": b"sh",
                          "web/index.html": b'<script src="/assets/app-um.js"></script>', "web/favicon.svg": b"um", "web/assets/app-um.js": b"um"},
                         self.contents(self.built("um", jars={"lib/finance-titles.jar": b"titulos"})))

    def test_an_incomplete_or_unknown_build_is_refused_before_it_reaches_the_server(self):
        for change, message in [(lambda folder: (folder / "web/index.html").unlink(), "página compilada"),
                                (lambda folder: (folder / "api/outra.tar").write_bytes(b""), "num .tar só"),
                                (lambda folder: (folder / "web/robots.txt").write_bytes(b""), "robots.txt")]:
            folder = self.built("um")
            change(folder)
            with self.subTest(message=message), self.assertRaisesRegex(ValueError, message):
                self.contents(folder)


if __name__ == "__main__":
    unittest.main()
