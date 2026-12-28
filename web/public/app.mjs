import { consumeLogin, signIn, tokenValue } from './auth.mjs'
import { getStudentData } from './api.mjs'
import { absences, agenda, grades, profile, years } from './model.mjs'

const byId = id => document.getElementById(id)
const status = byId('status')
const tabs = document.querySelectorAll('[data-tab]')
const year = byId('year')
const day = new Intl.DateTimeFormat('fr', { weekday: 'long', day: 'numeric', month: 'long' })
const hour = new Intl.DateTimeFormat('fr', { hour: '2-digit', minute: '2-digit' })
const decimal = new Intl.NumberFormat('fr', { maximumFractionDigits: 2 })
let session
let firstLoad = true
let request
let tab = 'agenda'
let offset = 0

function week() {
    const start = new Date()
    start.setHours(0, 0, 0, 0)
    start.setDate(start.getDate() - (start.getDay() + 6) % 7 + offset * 7)
    const end = new Date(start)
    end.setDate(start.getDate() + 7)
    return { start: start.getTime(), end: end.getTime() - 1 }
}

function element(tag, text) {
    const node = document.createElement(tag)
    node.textContent = text
    return node
}

function render(items, average) {
    const fragment = document.createDocumentFragment()
    if (average != null) fragment.append(element('h2', 'Moyenne · ' + decimal.format(average) + ' / 20'))
    if (!items.length) fragment.append(element('p', 'Aucun résultat pour cette période.'))
    let lastDate
    for (const item of items) {
        const card = document.createElement('article')
        const description = document.createElement('div')
        description.append(element('strong', item.title))
        if (item.detail) description.append(element('p', item.detail))
        card.append(description)
        if (item.time != null) {
            const date = day.format(item.time)
            if (lastDate !== date) fragment.append(element('h3', date))
            lastDate = date
            const range = item.end ? ' – ' + hour.format(item.end) : ''
            card.append(element('b', hour.format(item.time) + range))
        } else {
            const score = item.score == null ? item.letter || '—' : decimal.format(item.score) + ' / ' + item.scale
            card.append(element('b', score))
        }
        fragment.append(card)
    }
    byId('items').replaceChildren(fragment)
}

async function load(reset = true) {
    request?.abort()
    request = new AbortController()
    const { signal } = request
    const fetchData = path => getStudentData(path, session, signal)
    if (reset) byId('items').replaceChildren()
    const schedule = tab === 'agenda'
    byId('week').hidden = !schedule
    year.hidden = schedule
    byId('refresh').disabled = true
    status.textContent = firstLoad ? 'Première synchronisation en cours…' : 'Mise à jour en cours…'
    try {
        if (schedule) {
            const { start, end } = week()
            byId('period').textContent = day.format(start) + ' – ' + day.format(end)
            const data = await fetchData('agenda?start=' + start + '&end=' + end)
            if (!signal.aborted) render(agenda(data))
        } else {
            byId('period').textContent = tab === 'grades' ? 'Mes notes' : 'Mes absences'
            if (!year.value) {
                const options = years(await fetchData('years'))
                if (signal.aborted) return
                if (!options.length) throw new Error('Années indisponibles')
                year.replaceChildren(...options.map(y => new Option(y + ' – ' + (Number(y) + 1), y)))
            }
            const data = await fetchData(year.value + '/' + tab)
            if (signal.aborted) return
            if (tab === 'grades') {
                const summary = grades(data)
                render(summary.items, summary.average)
            } else render(absences(data))
        }
        if (!signal.aborted) {
            firstLoad = false
            status.textContent = ''
        }
    } catch (error) {
        if (signal.aborted) return
        if ([401, 403].includes(error.status)) logout('Session expirée. Reconnectez-vous.')
        else status.textContent = 'Chargement impossible. Utilisez Actualiser pour réessayer.'
    } finally {
        if (!signal.aborted) byId('refresh').disabled = false
    }
}

function logout(message = '') {
    request?.abort()
    session = undefined
    firstLoad = true
    byId('items').replaceChildren()
    byId('name').textContent = ''
    byId('token').value = ''
    year.replaceChildren()
    byId('account').hidden = byId('leave').hidden = true
    byId('welcome').hidden = false
    status.textContent = message
    offset = 0
}

function selectTab(name) {
    tab = name
    for (const button of tabs) button.setAttribute('aria-pressed', String(button.dataset.tab === tab))
    return load()
}

async function connect(token) {
    request?.abort()
    request = new AbortController()
    const { signal } = request
    status.textContent = 'Connexion à MyGES…'
    try {
        const name = profile(await getStudentData('profile', token, signal))
        if (signal.aborted) return
        session = token
        byId('name').textContent = name
        byId('account').hidden = byId('leave').hidden = false
        byId('welcome').hidden = true
        await selectTab('agenda')
    } catch (error) {
        if (signal.aborted) return
        logout([401, 403].includes(error.status) ? 'Accès refusé. Reconnectez-vous.' : 'MyGES est inaccessible. Réessayez.')
    }
}

byId('login').onclick = () => {
    try {
        signIn()
    } catch {
        status.textContent = 'La connexion nécessite HTTPS et le stockage de session.'
    }
}
byId('manual').onsubmit = async event => {
    event.preventDefault()
    const input = byId('token')
    const value = input.value
    input.value = ''
    try {
        await connect(tokenValue(value))
    } catch {
        status.textContent = 'Jeton invalide.'
    }
}
byId('leave').onclick = () => logout()
for (const button of tabs) button.onclick = () => selectTab(button.dataset.tab)
byId('refresh').onclick = () => load(false)
year.onchange = () => load()
byId('previous').onclick = () => { offset--; return load() }
byId('next').onclick = () => { offset++; return load() }
byId('today').onclick = () => { offset = 0; return load() }
window.addEventListener('pagehide', () => logout())
try {
    const token = consumeLogin()
    if (token) await connect(token)
} catch {
    status.textContent = 'Retour de connexion invalide. Relancez la connexion depuis cette page.'
}
if ('serviceWorker' in navigator) {
    navigator.serviceWorker.register('./sw.js').catch(() => {
        byId('offline').textContent = 'Le démarrage hors ligne est indisponible.'
        byId('offline').hidden = false
    })
}
window.addEventListener('offline', () => { byId('offline').hidden = false })
window.addEventListener('online', () => { byId('offline').hidden = true })
byId('offline').hidden = navigator.onLine
