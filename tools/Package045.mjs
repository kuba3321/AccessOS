// Build and exercise the exact source payload locally. No credentials, uploads or deployment.
import { readFile, mkdir, writeFile, mkdtemp, readdir, lstat } from 'node:fs/promises'
import { once } from 'node:events'
import { randomBytes, createHash } from 'node:crypto'
import { fileURLToPath, pathToFileURL } from 'node:url'
import { join } from 'node:path'
import assert from 'node:assert/strict'

const root = fileURLToPath(new URL('../',import.meta.url))
const source = join(root,'backend42')
const allowed = ['Dockerfile','.dockerignore','server.mjs','plan.mjs','qwen.mjs','eleven.mjs'].sort()
const ignore = await readFile(join(source,'.gcloudignore'),'utf8')
assert.deepEqual(ignore.trim().split(/\r?\n/).sort(), ['*', ...allowed.map(f=>'!'+f)].sort())
await mkdir(join(root,'.local'), {recursive:true})
const folder = await mkdtemp(join(root,'.local','run045-'))
const manifest = {}
for (const file of allowed) {
  const path = join(source,file)
  assert((await lstat(path)).isFile())
  const bytes = await readFile(path)
  await writeFile(join(folder,file),bytes,{flag:'wx'})
  manifest[file] = createHash('sha256').update(bytes).digest('hex')
}
assert.deepEqual((await readdir(folder)).sort(),allowed)
const docker = await readFile(join(folder,'Dockerfile'),'utf8')
assert.match(docker,/^COPY server\.mjs qwen\.mjs plan\.mjs eleven\.mjs \.\/$/m)
assert.match(docker,/^USER node$/m)
const {makeServer,settings} = await import(pathToFileURL(join(folder,'server.mjs')))
const token = randomBytes(32).toString('base64url')
const config = settings({MAX_TURNS:'0',MAX_SPEECH_CHARS:'0',
  DEVICE_TOKEN_SHA256:createHash('sha256').update(token).digest('hex')})
const service = makeServer(config)
try {
  service.listen(0,'127.0.0.1')
  await once(service,'listening')
  const url = 'http://127.0.0.1:' + service.address().port
  const headers = {authorization:'Bearer '+token}
  assert.equal((await fetch(url+'/v1/voices')).status,401)
  const list = await fetch(url+'/v1/voices',{headers})
  assert.equal(list.headers.get('x-mila-mode'),'check')
  assert.deepEqual(await list.json(),{voices:['local']})
  for(const path of ['/v1/turn','/v2/turn','/v1/speech'])
    assert.equal((await fetch(url+path,{method:'POST',headers})).status,403)
} finally { service.close(); service.closeAllConnections() }
await writeFile(folder+'.sha256.json',JSON.stringify(manifest,null,2))
await writeFile(join(folder,'.gcloudignore'),ignore,{flag:'wx'})
console.log('PASS: six source files, token check and provider lock. Local folder',folder)
