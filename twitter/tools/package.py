#!/usr/bin/env python3
"""Create a PLE v1 package from a DEX and manifest using a locally controlled Ed25519 key."""
from pathlib import Path
import argparse,base64,hashlib,os,zipfile,json
from cryptography.hazmat.primitives.asymmetric.ed25519 import Ed25519PrivateKey, Ed25519PublicKey
from cryptography.hazmat.primitives import serialization
p=argparse.ArgumentParser()
p.add_argument('--key',required=True,type=Path)
p.add_argument('--output',required=True,type=Path)
p.add_argument('--pub',type=Path)
p.add_argument('--generate',action='store_true')
a=p.parse_args()
if a.generate:
    a.key.parent.mkdir(parents=True,exist_ok=True)
    k=Ed25519PrivateKey.generate()
    raw=k.private_bytes(serialization.Encoding.Raw,serialization.PrivateFormat.Raw,serialization.NoEncryption())
    fd=os.open(a.key,os.O_WRONLY|os.O_CREAT|os.O_EXCL,0o600)
    with os.fdopen(fd,'w') as f:f.write('ple-secretkey-v1 '+base64.b64encode(raw).decode()+'\n')
line=a.key.read_text().split()
assert len(line)==2 and line[0]=='ple-secretkey-v1'
k=Ed25519PrivateKey.from_private_bytes(base64.b64decode(line[1],validate=True))
pub=k.public_key().public_bytes(serialization.Encoding.Raw,serialization.PublicFormat.Raw)
id=hashlib.sha256(pub).hexdigest()[:16]
payload={'manifest.json':Path('manifest.json').read_bytes(),'classes.dex':Path('build/dex/classes.dex').read_bytes()}
assert payload['classes.dex'].startswith(b'dex\n035\0')
checks=''.join(f'{hashlib.sha256(payload[name]).hexdigest()}  {name}\n' for name in sorted(payload)).encode()
sig=k.sign(b'ple:checksums:v1\0'+checks)
signature=f'ple-signature-v1\nalgorithm: ed25519\nkey-id: {id}\nsignature: {base64.b64encode(sig).decode()}\n'.encode()
a.output.parent.mkdir(parents=True,exist_ok=True)
with zipfile.ZipFile(a.output,'w',zipfile.ZIP_DEFLATED) as z:
    for name,data in {**payload,'CHECKSUMS':checks,'SIGNATURE':signature}.items():z.writestr(name,data)
with zipfile.ZipFile(a.output) as z:
    assert z.testzip() is None and set(z.namelist())=={'manifest.json','classes.dex','CHECKSUMS','SIGNATURE'}
    for line in z.read('CHECKSUMS').decode().splitlines():
        sha,path=line.split('  ',1);assert hashlib.sha256(z.read(path)).hexdigest()==sha
    s=z.read('SIGNATURE').decode().splitlines()
    Ed25519PublicKey.from_public_bytes(pub).verify(base64.b64decode(s[3].split(' ',1)[1]),b'ple:checksums:v1\0'+z.read('CHECKSUMS'))
    assert json.loads(z.read('manifest.json'))['entryPoint']=='cl.revival.twitter.TwitterRevival'
if a.pub:a.pub.write_text('ple-pubkey-v1 '+base64.b64encode(pub).decode()+' TwitterRevival\n')
print('PLE verified:',a.output,'key-id:',id)
