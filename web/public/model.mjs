import { courseAverage, GradeCalculator } from './Studly-shared.mjs'

function rows(data, key) {
    for (let depth = 0; depth < 5; depth++) {
        if (Array.isArray(data)) return data
        if (!data || typeof data !== 'object') break
        data = data.result ?? data[key] ?? data.items ?? data.data ?? data.content
    }
    throw new Error('Données MyGES illisibles.')
}

function label(value) {
    if (typeof value === 'string') return value.trim()
    return typeof value?.name === 'string' ? value.name.trim() : ''
}

function number(value) {
    if (typeof value === 'string' && value.trim()) value = Number(value.replace(',', '.'))
    return Number.isFinite(value) ? value : null
}

function date(value) {
    const n = number(value)
    const time = n === null ? Date.parse(value) : n < 1e10 ? n * 1000 : n
    return Number.isFinite(new Date(time).getTime()) ? time : null
}

export function profile(data) {
    const row = data?.result ?? data?.data ?? data
    const name = label(row?.displayName ?? row?.fullName) ||
        [label(row?.firstName ?? row?.firstname), label(row?.lastName ?? row?.name)].filter(Boolean).join(' ')
    if (!name && !row?.id && !row?.uid) throw new Error('Profil invalide.')
    return name || 'Mon espace'
}

export function years(data) {
    const values = rows(data, 'years').map(value => String(value?.year ?? value?.value ?? value?.id ?? value))
    return [...new Set(values.filter(year => /^\d{4}$/.test(year)))].sort().reverse()
}

function datedRows(data, key, describe) {
    const items = []
    for (const row of rows(data, key)) {
        if (!row) continue
        const time = date(row.startsAt ?? row.start ?? row.start_date ?? row.startDate ?? row.dateStart ?? row.date)
        if (time === null) continue
        const end = date(row.endsAt ?? row.end ?? row.end_date ?? row.endDate ?? row.dateEnd)
        items.push({ time, end, ...describe(row) })
    }
    return items.sort((a, b) => a.time - b.time)
}

export function agenda(data) {
    return datedRows(data, 'agenda', row => ({
        title: label(row.title ?? row.name ?? row.courseName ?? row.discipline) || 'Cours',
        detail: [label(row.rooms?.[0] ?? row.room), label(row.teacher ?? row.discipline?.teacher)]
            .filter(Boolean).join(' · ')
    }))
}

export function absences(data) {
    return datedRows(data, 'absences', row => ({
        title: label(row.course_name ?? row.courseName ?? row.course ?? row.module) || 'Absence',
        detail: label(row.status) || ([true, 1, '1', 'true'].includes(row.justified ?? row.isJustified)
            ? 'Justifiée' : 'Non justifiée')
    })).reverse()
}

function finalScore(row) {
    if (!Array.isArray(row.grades) && row.exam == null) return number(row.value ?? row.grade ?? row.note)
    const controls = (row.grades ?? []).map(item => number(item?.value ?? item?.grade ?? item?.note ?? item))
        .filter(value => value !== null)
    const mean = controls.length ? controls.reduce((sum, score) => sum + score, 0) / controls.length : null
    return courseAverage(mean, number(row.exam ?? row.examen)) ?? (number(row.average ?? row.moyenne) || null)
}

export function grades(data) {
    const calculator = new GradeCalculator()
    const items = []
    for (const row of rows(data, 'grades')) {
        if (!row || typeof row !== 'object') continue
        const title = label(row.courseName ?? row.course_name ?? row.course ?? row.module) || 'Évaluation'
        const detail = label(row.subject ?? row.trimester_name ?? row.title)
        const score = finalScore(row)
        const toeic = /toeic/i.test(title + ' ' + detail) && score > 20
        const scale = toeic ? 990 : number(row.scale ?? row.outOf ?? row.bareme) ?? 20
        const weight = row.coefficient ?? row.coef
        const coefficient = /^n\.?\s*c\.?$/i.test(label(weight)) ? -1 : number(weight)
        if (!toeic) calculator.add(score, scale, coefficient)
        items.push({ title, detail, score, scale, letter: label(row.gradeLetter ?? row.letter ?? row.letter_mark) })
    }
    return { items, average: calculator.average() }
}
