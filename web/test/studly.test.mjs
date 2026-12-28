import test from 'node:test'
import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import { runInNewContext } from 'node:vm'
import { startLogin, finishLogin, tokenValue } from '../../shared/build/pages/auth.mjs'
import { getStudentData } from '../../shared/build/pages/api.mjs'
import { agenda, grades, profile, absences, years } from '../../shared/build/pages/model.mjs'

const home = 'https://erwanlg0.github.io/Myges-Mobile/'
const nonce = 'a'.repeat(64)

test('OAuth binds one callback to the initiating page and expires it', () => {
    const url = startLogin(home, nonce)
    assert.equal(url.origin, 'https://authentication.kordis.fr')
    assert.equal(url.searchParams.get('redirect_uri'), home)
    assert.equal(url.searchParams.get('state'), nonce)
    const pending = { state: nonce, redirect: home, time: 1000 }
    const fragment = '#access_token=example&state=' + nonce
    assert.equal(finishLogin(home + fragment, pending, 1100), 'example')
    assert.throws(() => finishLogin(home + fragment, null, 1100))
    assert.throws(() => finishLogin(home + fragment, pending, 700000))
    assert.throws(() => finishLogin(home + fragment + '&state=second', pending, 1100))
    assert.throws(() => finishLogin(home + fragment, { ...pending, state: 'wrong' }, 1100))
    assert.throws(() => finishLogin(home + 'other/' + fragment, pending, 1100))
    assert.throws(() => startLogin('http://example.org/', nonce))
})

test('tokens reject control characters, empty strings and pasted URLs', () => {
    assert.equal(tokenValue('Bearer example'), 'example')
    for (const bad of ['', 'a\nb', 'https://example.org/#access_token=x', 'a'.repeat(9000)]) {
        assert.throws(() => tokenValue(bad))
    }
})

test('fetch confines credentials, disables redirects and cache, and handles empty data', async () => {
    const result = await getStudentData('profile', 'example', new AbortController().signal, async (url, options) => {
        assert.equal(String(url), 'https://api.kordis.fr/me/profile')
        assert.equal(options.headers.Authorization, 'Bearer example')
        assert.equal(options.redirect, 'error')
        assert.equal(options.cache, 'no-store')
        assert.equal(options.credentials, 'omit')
        return new Response(null, { status: 204 })
    })
    assert.deepEqual(result, [])
    await assert.rejects(getStudentData('../other', 'example', null, () => assert.fail()))
    await assert.rejects(getStudentData('https://example.org/', 'example', null, () => assert.fail()))
})

test('failures are not cached as empty collections', async () => {
    for (const status of [401, 403, 429, 503]) {
        await assert.rejects(getStudentData('profile', 'example', new AbortController().signal,
            async () => new Response(null, { status })), { status })
    }
    await assert.rejects(getStudentData('profile', 'example', new AbortController().signal,
        async () => new Response('invalid')))
})

test('cancellation reaches the HTTP request and oversized responses fail', async () => {
    const pending = new AbortController()
    const response = getStudentData('profile', 'example', pending.signal, (_, { signal }) =>
        new Promise((resolve, reject) => signal.addEventListener('abort', () => reject(signal.reason))))
    pending.abort()
    await assert.rejects(response, { name: 'AbortError' })
    await assert.rejects(getStudentData('profile', 'example', new AbortController().signal,
        async () => new Response(new Uint8Array(5 * 1024 * 1024 + 1))), /volumineuse/)
})

test('worker serves the offline shell only and leaves private and cross-origin requests alone', async () => {
    const handlers = new Map()
    const script = await readFile(new URL('../../shared/build/pages/sw.js', import.meta.url), 'utf8')
    runInNewContext(script, {
        URL,
        self: { registration: { scope: home }, addEventListener: (name, handler) => handlers.set(name, handler) },
        caches: { open: async () => ({ match: async path => path }) }
    })
    function intercept(url, options) {
        let response
        handlers.get('fetch')({ request: new Request(url, options), respondWith: result => { response = result } })
        return response
    }
    assert.equal(await intercept(home), home + 'index.html')
    assert.equal(intercept('https://api.kordis.fr/me/profile'), undefined)
    assert.equal(intercept(home + 'index.html', { headers: { Authorization: 'Bearer example' } }), undefined)
    assert.equal(intercept(home + 'app.mjs?user=1'), undefined)
    assert.equal(intercept(home, { method: 'POST' }), undefined)
})

test('the login response is consumed once and scrubbed before any request', async t => {
    const { consumeLogin } = await import('../../shared/build/pages/auth.mjs')
    const callback = new URL(home + '#access_token=example&state=' + nonce)
    let pending = JSON.stringify({ state: nonce, redirect: home, time: Date.now() })
    let cleared
    globalThis.location = callback
    globalThis.history = { replaceState: (_, __, path) => { cleared = path } }
    Object.defineProperty(globalThis, 'sessionStorage', { configurable: true, value: {
        getItem: () => pending, removeItem: () => { pending = null }
    } })
    t.after(() => {
        delete globalThis.location
        delete globalThis.history
        delete globalThis.sessionStorage
    })
    assert.equal(consumeLogin(), 'example')
    assert.equal(cleared, '/Myges-Mobile/')
    assert.equal(pending, null)
    assert.throws(() => consumeLogin())
})

test('Kordis envelopes and dates produce ordered events and valid years', () => {
    assert.equal(profile({ result: { firstname: 'Ada', name: 'Lovelace' } }), 'Ada Lovelace')
    assert.throws(() => profile({ result: {} }))
    assert.deepEqual(years({ result: [2025, { year: '2026' }, 2026, '../'] }), ['2026', '2025'])
    const items = agenda({ result: { items: [
        { start_date: 1800000000000, name: 'B' },
        { start_date: 1700000000000, discipline: { name: 'A' }, rooms: [{ name: 'S1' }] },
        { start_date: 'invalid' }
    ] } })
    assert.deepEqual(items.map(item => item.title), ['A', 'B'])
    assert.equal(items[0].detail, 'S1')
    assert.equal(absences([{ course_name: 'Algo', start: 1700000000000, justified: false }])[0].title, 'Algo')
})

test('shared grade calculator handles structured grades, zero and excluded weights', () => {
    const summary = grades({ result: [
        { course: 'Algo', grades: [10, { value: 14 }], exam: 18, coefficient: 2 },
        { courseName: 'TD', value: 0, scale: 10, coefficient: 1 },
        { courseName: 'Bonus', value: 19, coefficient: 'NC' },
        { courseName: 'TOEIC', value: 900 }
    ] })
    assert.equal(summary.items[0].score, 15)
    assert.equal(summary.average, 10)
    assert.equal(grades([]).average, null)
})

test('installable assets use relative paths and all precached files exist', async () => {
    const root = new URL('../../shared/build/pages/', import.meta.url)
    const manifest = JSON.parse(await readFile(new URL('app.webmanifest', root)))
    assert.equal(manifest.start_url, './')
    assert.equal(manifest.display, 'standalone')
    const worker = await readFile(new URL('sw.js', root), 'utf8')
    const files = [...worker.matchAll(/'([.][/][^']+)'/g)].map(match => match[1])
    assert.ok(files.includes('./index.html'))
    assert.ok(files.includes('./Studly-shared.mjs'))
    for (const path of [...files, ...manifest.icons.map(icon => icon.src)]) {
        assert.ok((await readFile(new URL(path, root))).length > 0)
    }
})

test('sign-in reveals the profile before the agenda, refresh keeps entries and logout ignores late results', async t => {
    class Element {
        children = []
        append(...nodes) { this.children.push(...nodes) }
        replaceChildren(...nodes) { this.children = nodes }
        setAttribute(name, value) { this[name] = value }
    }
    const root = new URL('../../shared/build/pages/', import.meta.url)
    const html = await readFile(new URL('index.html', root), 'utf8')
    const nodes = new Map([...html.matchAll(/ id="([^"]+)"/g)].map(([, id]) => [id, new Element()]))
    const agendaStarted = Promise.withResolvers()
    const first = Promise.withResolvers()
    const later = Promise.withResolvers()
    const originalFetch = globalThis.fetch
    globalThis.document = {
        getElementById: id => nodes.get(id),
        querySelectorAll: () => [],
        createElement: () => new Element(),
        createDocumentFragment: () => new Element()
    }
    globalThis.window = { addEventListener() {} }
    globalThis.location = new URL(home)
    globalThis.fetch = async url => {
        if (url.endsWith('profile')) return Response.json({ result: { displayName: 'Ada' } })
        assert.match(url, /me\/agenda\?start=\d+&end=\d+/)
        agendaStarted.resolve()
        return first.promise
    }
    t.after(() => {
        first.resolve(Response.json([]))
        later.resolve(Response.json([]))
        globalThis.fetch = originalFetch
        delete globalThis.document
        delete globalThis.window
        delete globalThis.location
    })
    await import(new URL('app.mjs', root))
    nodes.get('token').value = 'example'
    const connecting = nodes.get('manual').onsubmit({ preventDefault() {} })
    await agendaStarted.promise
    assert.equal(nodes.get('token').value, '')
    assert.equal(nodes.get('name').textContent, 'Ada')
    assert.equal(nodes.get('account').hidden, false)
    assert.match(nodes.get('status').textContent, /Première synchronisation/)
    first.resolve(Response.json([{ name: 'Maths', start: 1700000000000 }]))
    await connecting
    const entries = nodes.get('items').children
    assert.equal(entries[0].children[1].children[0].children[0].textContent, 'Maths')
    globalThis.fetch = () => later.promise
    const refreshing = nodes.get('refresh').onclick()
    assert.match(nodes.get('status').textContent, /Mise à jour/)
    assert.equal(nodes.get('items').children, entries)
    nodes.get('leave').onclick()
    later.resolve(Response.json([{ name: 'Late', start: 1700000000000 }]))
    await refreshing
    assert.equal(nodes.get('account').hidden, true)
    assert.equal(nodes.get('name').textContent, '')
    assert.equal(nodes.get('items').children.length, 0)
})
