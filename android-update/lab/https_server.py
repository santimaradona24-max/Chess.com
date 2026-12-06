"""Local loopback HTTPS endpoint, isolated to QA APKs. No public bind."""
import argparse
import functools
import hashlib
import http.server
import ssl
from pathlib import Path

p=argparse.ArgumentParser()
p.add_argument('directory',type=Path)
p.add_argument('--port',type=int,default=18443)
args=p.parse_args()
class Handler(http.server.SimpleHTTPRequestHandler):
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
