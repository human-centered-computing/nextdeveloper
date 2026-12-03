import json
import threading
import unittest
import urllib.error
import urllib.request
from http.server import HTTPServer
from src.server import Handler


class HealthTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.server = HTTPServer(('127.0.0.1', 0), Handler)
        cls.thread = threading.Thread(target=cls.server.serve_forever, daemon=True)
        cls.thread.start()

    @classmethod
    def tearDownClass(cls):
        cls.server.shutdown()
        cls.server.server_close()

    def test_health_is_json_and_unknown_routes_are_not_successful(self):
        base = 'http://127.0.0.1:' + str(self.server.server_port)
        with urllib.request.urlopen(base + '/health') as response:
            self.assertEqual(response.status, 200)
            self.assertEqual(json.load(response), {'status': 'ok'})
        with self.assertRaises(urllib.error.HTTPError) as error:
            urllib.request.urlopen(base + '/missing')
        self.assertEqual(error.exception.code, 404)
