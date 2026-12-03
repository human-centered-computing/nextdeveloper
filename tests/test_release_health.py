import importlib.util
from pathlib import Path
import threading
import unittest
import urllib.error
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

spec=importlib.util.spec_from_file_location('release_docker_driver',Path(__file__).resolve().parents[1]/'scripts/release_docker_driver.py')
driver=importlib.util.module_from_spec(spec);spec.loader.exec_module(driver)


class ReleaseHealthTests(unittest.TestCase):
    def test_host_probe_does_not_follow_product_redirects(self):
        visited=[]
        class Handler(BaseHTTPRequestHandler):
            def do_GET(self):
                visited.append(self.path)
                self.send_response(302 if self.path=='/redirect' else 200)
                if self.path=='/redirect':self.send_header('Location','/elsewhere')
                self.end_headers()
            def log_message(self,*args):pass
        server=ThreadingHTTPServer(('127.0.0.1',0),Handler)
        thread=threading.Thread(target=server.serve_forever,daemon=True);thread.start()
        try:
            base='http://127.0.0.1:'+str(server.server_port)
            self.assertTrue(driver.local_health(base+'/health'))
            with self.assertRaises(urllib.error.HTTPError):driver.local_health(base+'/redirect')
            self.assertNotIn('/elsewhere',visited)
        finally:server.shutdown();server.server_close()
