"""Download pinned compile/test dependencies for the unobfuscated 26.4.1 client."""
import concurrent.futures
import hashlib
import json
from pathlib import Path
import subprocess
import zipfile

build = Path(__file__).resolve().parent / 'build'
lib = build / 'lib'
lib.mkdir(parents=True, exist_ok=True)


def fetch(path, url, digest):
    def valid():
        algorithm = 'sha1' if len(digest) == 40 else 'sha256'
        return path.exists() and hashlib.new(algorithm, path.read_bytes()).hexdigest() == digest
    if not valid():
        subprocess.run(['curl', '-fsSL', '--retry', '2', url, '-o', path], check=True)
        if not valid():
            raise ValueError('Checksum mismatch: ' + str(path))
    return path


version = '2e78ccd27d8b41f8450ba452a9d47689ee544578'
manifest = fetch(build/'mc.json',
                 f'https://piston-meta.mojang.com/v1/packages/{version}/26.4.1.json', version)
mc = json.loads(manifest.read_bytes())


def artifact(entry):
    fetch(lib/entry['url'].split('/')[-1], entry['url'], entry['sha1'])


with concurrent.futures.ThreadPoolExecutor(6) as pool:
    entries = [mc['downloads']['client']] + [
        item['downloads']['artifact'] for item in mc['libraries'] if 'natives-' not in item['name']]
    list(pool.map(artifact, entries))

repo = 'https://maven.fabricmc.net/net/fabricmc/'
fetch(lib/'loader.jar', repo+'fabric-loader/0.20.1/fabric-loader-0.20.1.jar',
      'd0c5a082e07410aaff9de7ab196aa6b4236002870f9ba3ad5c1260fcce5110ad')
fetch(lib/'mixin.jar', repo+'sponge-mixin/0.17.5+mixin.0.8.7/sponge-mixin-0.17.5+mixin.0.8.7.jar',
      '03f0065023bfc3045d71bfb99872451d9ad5a0800a5a0dac34ab8c7d5c134f5d')
api = '0.170.1+26.4.1'
bundle = fetch(build/'api.jar', repo+f'fabric-api/fabric-api/{api}/fabric-api-{api}.jar',
               'f12968c58ba86ada3840f3cab59db7e695974498b7aa85f7b8c759201a1f977b')
with zipfile.ZipFile(bundle) as archive:
    for item in archive.namelist():
        if item.startswith('META-INF/jars/') and item.endswith('.jar'):
            archive.extract(item, build)
