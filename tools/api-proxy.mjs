// A read-only door to api.github.com for tests and previews.
//
// Requests are answered through the GitHub CLI, so the token never leaves it. Anything that could change something on
// GitHub is refused: only GET requests, GraphQL queries and Markdown rendering get through. Answers are kept for a while
// to be kind to the rate limit.
//
// Usage: node tools/api-proxy.mjs [port]
// The tokens of GitHub Actions belong to nobody. PROXY_USER names whose public profile to show as the own one there.
import { spawn } from 'node:child_process'
import { createHash } from 'node:crypto'
import { createServer } from 'node:http'

const port = Number(process.argv[2] ?? 8787)
const keepFor = 15 * 60 * 1000
// Addresses of uploaded images expire after five minutes.
const keepSignedFor = 60 * 1000
const signed = 'https://private-user-images.githubusercontent.com/'
const answers = new Map()
let running = 0
const waiting = []

function isReadOnly(method, path, body) {
  if (method === 'GET') return true
  if (method !== 'POST') return false
  if (path === '/markdown') return true
  if (path !== '/graphql') return false
  try {
    const query = JSON.parse(body).query.replace(/#.*$/gm, '')
    return !/\b(mutation|subscription)\b\s*[\w({@]/.test(query.replace(/"(?:[^"\\]|\\.)*"/g, '""'))
  } catch {
    return false
  }
}

async function gh(method, path, accept, body) {
  if (running >= 6) await new Promise((resolve) => waiting.push(resolve))
  running++
  try {
    return await new Promise((resolve, reject) => {
      // Job logs contain ANSI colors, which gh refuses to print without the flag.
      const args = ['api', '--allow-escape-sequences', '-i', '-X', method, '-H', `Accept: ${accept}`, path.slice(1)]
      if (body) args.push('--input', '-')
      const child = spawn('gh', args)
      const chunks = []
      child.stdout.on('data', (chunk) => chunks.push(chunk))
      child.on('error', reject)
      child.on('close', () => resolve(Buffer.concat(chunks)))
      child.stdin.end(body)
    })
  } finally {
    running--
    waiting.shift()?.()
  }
}

function parse(raw) {
  const separator = raw.indexOf('\r\n\r\n')
  const end = separator >= 0 ? separator : raw.indexOf('\n\n')
  if (end < 0) return { status: 502, headers: {}, body: Buffer.from('{"message":"gh returned no response"}') }
  const [statusLine, ...lines] = raw.subarray(0, end).toString().split(/\r?\n/)
  const keep = ['content-type', 'link', 'etag', 'x-ratelimit-limit', 'x-ratelimit-remaining', 'x-ratelimit-reset', 'x-oauth-scopes', 'x-accepted-oauth-scopes']
  const headers = {}
  for (const line of lines) {
    const name = line.slice(0, line.indexOf(':')).toLowerCase()
    if (keep.includes(name)) headers[name] = line.slice(line.indexOf(':') + 1).trim()
  }
  return { status: Number(statusLine.split(' ')[1]), headers, body: raw.subarray(end + (separator >= 0 ? 4 : 2)) }
}

createServer((request, response) => {
  const chunks = []
  request.on('data', (chunk) => chunks.push(chunk))
  request.on('end', async () => {
    const body = Buffer.concat(chunks).toString()
    const path = request.url.split('?')[0]
    if (!isReadOnly(request.method, path, body)) {
      console.log(`refused ${request.method} ${request.url}`)
      response.writeHead(403, { 'content-type': 'application/json' }).end('{"message":"This proxy is read-only."}')
      return
    }
    // gh swallows binary files that are announced as JSON.
    const accept = (request.headers.accept ?? 'application/vnd.github+json').replace('.raw+json', '.raw')
    const key = createHash('sha256').update([request.method, request.url, accept, body].join('\n')).digest('hex')
    const address = path === '/user' && process.env.PROXY_USER ? `/users/${process.env.PROXY_USER}` : request.url
    let answer = answers.get(key)
    if (!answer || answer.until < Date.now()) {
      try {
        const loaded = parse(await gh(request.method, address, accept, body))
        answer = { ...loaded, until: Date.now() + (loaded.body.includes(signed) ? keepSignedFor : keepFor) }
        if (answer.status < 500 && answer.status !== 403 && answer.status !== 202) answers.set(key, answer)
      } catch (error) {
        answer = { status: 502, headers: {}, body: Buffer.from(JSON.stringify({ message: String(error) })) }
      }
    }
    response.writeHead(answer.status, answer.headers).end(answer.body)
  })
}).listen(port, '127.0.0.1', () => console.log(`Read-only GitHub proxy on http://127.0.0.1:${port}`))
