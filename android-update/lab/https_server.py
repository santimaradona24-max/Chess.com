"""Local loopback HTTPS endpoint, isolated to QA APKs. No public bind."""
import argparse
import functools
import hashlib
import hmac
import http.server
import ssl
from pathlib import Path

p=argparse.ArgumentParser()
p.add_argument('directory',type=Path)
p.add_argument('--port',type=int,default=18443)
args=p.parse_args()
key_file=args.directory/'qa-channel-key'
token='Bearer '+key_file.read_text().strip() if key_file.is_file() else None
class Handler(http.server.SimpleHTTPRequestHandler):
    def authorized(self):
        provided=self.headers.get('Authorization','')
        if token is None or hmac.compare_digest(provided,token):
            return True
        self.send_error(404)
        return False
    def do_GET(self):
        if self.authorized():
            return super().do_GET()
    def do_HEAD(self):
        if self.authorized():
            return super().do_HEAD()
    def copyfile(self,source,output):
        if self.path!='/v2.apk':
            return super().copyfile(source,output)
        digest=hashlib.sha256()
        count=0
        while chunk:=source.read(65536):
            output.write(chunk)
            count+=len(chunk)
            digest.update(chunk)
        output.flush()
        print(f'PAYLOAD_COMPLETE {count} {digest.hexdigest()}',flush=True)

factory=functools.partial(Handler,directory=args.directory/'www')
server=http.server.ThreadingHTTPServer(('127.0.0.1',args.port),factory)
context=ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
context.minimum_version=ssl.TLSVersion.TLSv1_2
context.load_cert_chain(args.directory/'qa-tls.crt',args.directory/'qa-tls.key')
server.socket=context.wrap_socket(server.socket,server_side=True)
print('QA HTTPS ready',flush=True)
server.serve_forever()
