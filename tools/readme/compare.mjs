// Compares READMEs in the app with github.com, both drawn by the same browser at the width of a phone.
//
// First write the pages with the read-only proxy running:  tools/build.sh :core:markup:jvmTest --tests '*ReadmePageLiveTest*'
// Then:  CHROME=/usr/bin/google-chrome node tools/readme/compare.mjs [dark|light] [owner/name ...]
//
// Puts three pictures next to each other into build/readmes: github.com, the app, and what differs.
import { spawn } from 'node:child_process'
import { mkdtempSync, readFileSync, readdirSync, rmSync, writeFileSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { dirname, join } from 'node:path'
import { fileURLToPath } from 'node:url'

const folder = join(dirname(fileURLToPath(import.meta.url)), '../../core/markup/build/readmes')
const [scheme = 'dark', ...wanted] = process.argv.slice(2)
const repos = wanted.length
  ? wanted
  : readdirSync(folder).filter((name) => name.endsWith(`.${scheme}.html`)).map((name) => name.replace(`.${scheme}.html`, '').replace('~', '/'))
const longest = 6000

const profile = mkdtempSync(join(tmpdir(), 'compare-readmes-'))
const chrome = spawn(process.env.CHROME ?? 'google-chrome', ['--headless=new', '--remote-debugging-port=0', `--user-data-dir=${profile}`, '--hide-scrollbars'])
const address = await new Promise((resolve) => chrome.stderr.on('data', (text) => {
  const match = /ws:\S+/.exec(text)
  if (match) resolve(match[0])
}))
const socket = new WebSocket(address)
await new Promise((resolve) => { socket.onopen = resolve })
const answers = new Map()
let count = 0
socket.onmessage = ({ data }) => {
  const { id, result, error, method, params, sessionId } = JSON.parse(data)
  if (method === 'Fetch.requestPaused') answerWithPage(params, sessionId)
  answers.get(id)?.(result ?? { error })
  answers.delete(id)
}
const send = (method, params = {}, sessionId) => new Promise((resolve) => {
  answers.set(++count, resolve)
  socket.send(JSON.stringify({ id: count, method, params, sessionId }))
})

// In the app the pages belong to github.com, which the frames with diagrams insist on.
const appAddress = 'https://github.com/app-page/'
function answerWithPage({ requestId, request }, sessionId) {
  const body = readFileSync(join(folder, request.url.slice(appAddress.length))).toString('base64')
  send('Fetch.fulfillRequest', { requestId, responseCode: 200, responseHeaders: [{ name: 'Content-Type', value: 'text/html' }], body }, sessionId)
}

const sleep = (time) => new Promise((resolve) => setTimeout(resolve, time))

async function withPage(width, action) {
  const { targetId } = await send('Target.createTarget', { url: 'about:blank', newWindow: true })
  const { sessionId } = await send('Target.attachToTarget', { targetId, flatten: true })
  const page = (method, params) => send(method, params, sessionId)
  const run = async (expression) => {
    const { result, error, exceptionDetails } = await page('Runtime.evaluate', { expression, awaitPromise: true, returnByValue: true })
    if (error || exceptionDetails) throw Error(error?.message ?? exceptionDetails.exception?.description ?? exceptionDetails.text)
    return result.value
  }
  await page('Page.enable')
  await page('Emulation.setFocusEmulationEnabled', { enabled: true })
  await page('Emulation.setDeviceMetricsOverride', { width, height: 915, deviceScaleFactor: 1, mobile: true })
  await page('Emulation.setTouchEmulationEnabled', { enabled: true })
  await page('Emulation.setEmulatedMedia', { features: [{ name: 'prefers-color-scheme', value: scheme }] })
  try {
    return await action(page, run)
  } finally {
    await send('Target.closeTarget', { targetId })
  }
}

/** Waits for images and until nothing moves anymore, then takes a picture of only the text column. */
async function picture(page, run) {
  await run(`(async () => {
    const images = [...document.querySelectorAll('.markdown-body img')]
    images.forEach((image) => { image.loading = 'eager' })
    const loaded = Promise.all(images.map((image) => image.complete || new Promise((done) => { image.onload = image.onerror = done })))
    await Promise.race([loaded, new Promise((done) => setTimeout(done, 8000))])
  })()`)
  const height = () => run(`document.querySelector('article.markdown-body')?.getBoundingClientRect().height ?? 0`)
  for (let wait = 0, last = 0, calm = 0; wait < 40 && calm < 6; wait++) {
    await sleep(250)
    const now = await height()
    calm = now && now === last ? calm + 1 : 0
    last = now
  }
  const box = await run(`(() => {
    const article = document.querySelector('article.markdown-body')
    const box = article.getBoundingClientRect(), style = getComputedStyle(article)
    const left = parseFloat(style.paddingLeft)
    return { x: box.left + left, y: box.top + scrollY, width: box.width - 2 * left, height: box.height }
  })()`)
  const clip = { ...box, height: Math.min(box.height, longest), scale: 1 }
  const { data } = await page('Page.captureScreenshot', { format: 'png', captureBeyondViewport: true, clip })
  return { data, ...box }
}

async function compare(repo) {
  const file = repo.replace('/', '~')
  const [owner, name] = repo.split('/')
  const url = owner === name ? `https://github.com/${owner}` : `https://github.com/${repo}`
  const site = await withPage(412, async (page, run) => {
    await page('Page.navigate', { url })
    for (let wait = 0; wait < 40 && !(await run(`document.readyState === 'complete' && !!document.querySelector('article.markdown-body')`)); wait++) await sleep(250)
    // Scripts of github.com put the document into the page a second time.
    await sleep(4000)
    return picture(page, run)
  })
  const app = await withPage(Math.round(site.width) + 48, async (page, run) => {
    await page('Fetch.enable', { patterns: [{ urlPattern: `${appAddress}*` }] })
    await page('Page.navigate', { url: `${appAddress}${file}.${scheme}.html` })
    await sleep(500)
    // Text and images are only drawn alike if they start at the same part of a pixel.
    await run(`document.querySelector('article.markdown-body').style.marginTop = '${site.y % 1}px'`)
    return picture(page, run)
  })
  const result = await withPage(1200, (page, run) => run(`(async () => {
    const load = async (data) => { const image = new Image(); image.src = 'data:image/png;base64,' + data; await image.decode(); return image }
    const [site, app] = await Promise.all([load('${site.data}'), load('${app.data}')])
    const width = Math.max(site.width, app.width), height = Math.max(site.height, app.height)
    const canvas = Object.assign(document.createElement('canvas'), { width: 3 * width + 40, height })
    const context = canvas.getContext('2d', { willReadFrequently: true })
    context.fillStyle = '#808080'
    context.fillRect(0, 0, canvas.width, height)
    context.drawImage(site, 0, 0)
    context.drawImage(app, width + 20, 0)
    const one = context.getImageData(0, 0, width, height).data, two = context.getImageData(width + 20, 0, width, height).data
    const difference = context.createImageData(width, height)
    let different = 0, first = -1
    for (let i = 0; i < one.length; i += 4) {
      const isDifferent = Math.abs(one[i] - two[i]) + Math.abs(one[i + 1] - two[i + 1]) + Math.abs(one[i + 2] - two[i + 2]) > 48
      if (isDifferent) { different++; if (first < 0) first = Math.floor(i / 4 / width) }
      difference.data.set(isDifferent ? [255, 0, 80, 255] : [one[i] / 4, one[i + 1] / 4, one[i + 2] / 4, 255], i)
    }
    context.putImageData(difference, 2 * width + 40, 0)
    return { share: 400 * different / one.length, first, data: canvas.toDataURL('image/png').slice(22) }
  })()`))
  writeFileSync(join(folder, `${file}.${scheme}.png`), Buffer.from(result.data, 'base64'))
  console.log(`${repo}: ${result.share.toFixed(2)} % differs, first at ${result.first}, heights ${site.height.toFixed(1)} and ${app.height.toFixed(1)}`)
}

const queue = [...repos]
await Promise.all([1, 2, 3, 4].map(async () => {
  while (queue.length) {
    const repo = queue.shift()
    await compare(repo).catch((error) => console.log(`${repo}: ${error.message}`))
  }
}))
chrome.kill()
await sleep(300)
rmSync(profile, { recursive: true, force: true })
process.exit()
