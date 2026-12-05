#!/usr/bin/env python3
# -*- coding: utf-8 -*-

import json
import os
import shutil
import tempfile
import unittest

try:
    from unittest import mock
except ImportError:
    import mock

import windows_login


class WindowsLoginTest(unittest.TestCase):

    def setUp(self):
        self.temp_dir = tempfile.mkdtemp()

    def tearDown(self):
        shutil.rmtree(self.temp_dir)

    def test_has_music_u(self):
        self.assertTrue(windows_login.has_music_u("appver=2; MUSIC_U=abc; __csrf=x"))
        self.assertTrue(windows_login.has_music_u("music_u=abc"))
        self.assertFalse(windows_login.has_music_u("MUSIC_U=; __csrf=x"))
        self.assertFalse(windows_login.has_music_u("OTHER=MUSIC_U=abc"))
        self.assertFalse(windows_login.has_music_u(None))

    def test_find_helper_in_app_or_login_directory(self):
        self.assertIsNone(windows_login.find_helper(self.temp_dir))
        nested = os.path.join(self.temp_dir, "login")
        os.makedirs(nested)
        helper = os.path.join(nested, "NetEaseLogin.exe")
        open(helper, "wb").close()
        self.assertEqual(helper, windows_login.find_helper(self.temp_dir))

    def _process(self, code, stdout=b"", stderr=b""):
        process = mock.Mock()
        process.returncode = code
        process.communicate.return_value = (stdout, stderr)
        return process

    def test_run_login_returns_cookie(self):
        payload = json.dumps({"cookie": "MUSIC_U=test; __csrf=token"}).encode("utf-8")
        process = self._process(0, payload)
        with mock.patch("windows_login.find_helper", return_value="helper.exe"), \
                mock.patch("windows_login.subprocess.Popen", return_value=process) as popen:
            self.assertEqual("MUSIC_U=test; __csrf=token", windows_login.run_login())
            self.assertEqual(["helper.exe"], popen.call_args[0][0])

    def test_run_login_cancelled(self):
        process = self._process(2)
        with mock.patch("windows_login.find_helper", return_value="helper.exe"), \
                mock.patch("windows_login.subprocess.Popen", return_value=process):
            self.assertIsNone(windows_login.run_login())

    def test_run_login_missing_runtime(self):
        process = self._process(3)
        with mock.patch("windows_login.find_helper", return_value="helper.exe"), \
                mock.patch("windows_login.subprocess.Popen", return_value=process):
            with self.assertRaisesRegex(windows_login.LoginError, "WebView2"):
                windows_login.run_login()

    def test_run_login_rejects_invalid_payload(self):
        process = self._process(0, b"not-json")
        with mock.patch("windows_login.find_helper", return_value="helper.exe"), \
                mock.patch("windows_login.subprocess.Popen", return_value=process):
            with self.assertRaises(windows_login.LoginError):
                windows_login.run_login()


if __name__ == "__main__":
    unittest.main()
