import { tokenValue } from './auth.mjs'

const paths = /^(?:profile|years|agenda\?start=\d+&end=\d+|\d{4}\/(?:grades|absences))$/
const maxBytes = 5 * 1024 * 1024

async function readJson(response) {
    if (response.status === 204) return []
    const reader = response.body.getReader()
    const decoder = new TextDecoder()
    let bytes = 0
    let text = ''
    try {
        while (true) {
            const { done, value } = await reader.read()
            if (done) return JSON.parse(text + decoder.decode())
            bytes += value.byteLength
            if (bytes > maxBytes) {
                await reader.cancel()
                throw new Error('Réponse trop volumineuse.')
            }
            text += decoder.decode(value, { stream: true })
        }
    } finally {
        reader.releaseLock()
    }
}

export async function getStudentData(path, token, signal, request = fetch) {
    if (!paths.test(path)) throw new Error('Ressource inconnue.')
    const controller = new AbortController()
    const abort = () => controller.abort()
    if (signal.aborted) abort()
    signal.addEventListener('abort', abort, { once: true })
    const timer = setTimeout(abort, 30000)
    try {
        const response = await request('https://api.kordis.fr/me/' + path, {
            signal: controller.signal, credentials: 'omit', redirect: 'error', cache: 'no-store',
            headers: { Accept: 'application/json', Authorization: 'Bearer ' + tokenValue(token) }
        })
        if (!response.ok) {
            throw Object.assign(new Error('Échec de la requête MyGES.'), { status: response.status })
        }
        return await readJson(response)
    } finally {
        clearTimeout(timer)
        signal.removeEventListener('abort', abort)
    }
}
