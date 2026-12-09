/** Validación de DNI y RUC peruanos. */
export const Documentos = {
  esDniValido: (dni: string) => /^\d{8}$/.test(dni),

  /** RUC: 11 dígitos, empieza en 10/15/17/20 y el último es el verificador (módulo 11). */
  esRucValido(ruc: string): boolean {
    if (!/^\d{11}$/.test(ruc)) return false
    if (!['10', '15', '17', '20'].includes(ruc.slice(0, 2))) return false
    const pesos = [5, 4, 3, 2, 7, 6, 5, 4, 3, 2]
    const suma = pesos.reduce((s, p, i) => s + p * Number(ruc[i]), 0)
    let verificador = 11 - (suma % 11)
    if (verificador === 10) verificador = 0
    if (verificador === 11) verificador = 1
    return verificador === Number(ruc[10])
  }
}

/** Formato y lectura de montos en soles (guardados en céntimos). */
export const Montos = {
  /** 259050 -> "S/ 2,590.50" */
  soles: (centimos: number) => 'S/ ' + Montos.numero(centimos),

  /** 259050 -> "2,590.50" */
  numero(centimos: number): string {
    const signo = centimos < 0 ? '-' : ''
    const abs = Math.abs(Math.round(centimos))
    const enteros = String(Math.floor(abs / 100)).replace(/\B(?=(\d{3})+(?!\d))/g, ',')
    return `${signo}${enteros}.${String(abs % 100).padStart(2, '0')}`
  },

  /** Para campos de texto: 2590 -> "25.90" (sin separador de miles). */
  editable: (centimos: number) => Montos.numero(centimos).replace(/,/g, ''),

  /** "25.9" -> 2590; "25,90" -> 2590; null si no es un monto válido. */
  leer(texto: string): number | null {
    const limpio = texto.trim().replace('S/', '').replace(/\s/g, '').replace(',', '.')
    if (!/^\d+(\.\d{1,2})?$/.test(limpio)) return null
    const [ent, dec = ''] = limpio.split('.')
    return Number(ent) * 100 + Number(dec.padEnd(2, '0'))
  },

  /** Monto en letras para el comprobante: "CIENTO VEINTE CON 50/100 SOLES". */
  enLetras: (centimos: number) =>
    `${numeroEnLetras(Math.floor(centimos / 100))} CON ${String(centimos % 100).padStart(2, '0')}/100 SOLES`
}

const UNIDADES = ['', 'UNO', 'DOS', 'TRES', 'CUATRO', 'CINCO', 'SEIS', 'SIETE', 'OCHO', 'NUEVE', 'DIEZ', 'ONCE', 'DOCE',
  'TRECE', 'CATORCE', 'QUINCE', 'DIECISÉIS', 'DIECISIETE', 'DIECIOCHO', 'DIECINUEVE', 'VEINTE', 'VEINTIUNO', 'VEINTIDÓS',
  'VEINTITRÉS', 'VEINTICUATRO', 'VEINTICINCO', 'VEINTISÉIS', 'VEINTISIETE', 'VEINTIOCHO', 'VEINTINUEVE']
const DECENAS = ['', '', '', 'TREINTA', 'CUARENTA', 'CINCUENTA', 'SESENTA', 'SETENTA', 'OCHENTA', 'NOVENTA']
const CENTENAS = ['', 'CIENTO', 'DOSCIENTOS', 'TRESCIENTOS', 'CUATROCIENTOS', 'QUINIENTOS', 'SEISCIENTOS', 'SETECIENTOS',
  'OCHOCIENTOS', 'NOVECIENTOS']

export function numeroEnLetras(n: number): string {
  if (n === 0) return 'CERO'
  return sinCero(n).trim()
}

function sinCero(n: number): string {
  if (n >= 1_000_000) {
    const m = Math.floor(n / 1_000_000)
    const r = n % 1_000_000
    return (m === 1 ? 'UN MILLÓN' : `${apocopar(sinCero(m))} MILLONES`) + (r > 0 ? ' ' + sinCero(r) : '')
  }
  if (n >= 1000) {
    const m = Math.floor(n / 1000)
    const r = n % 1000
    return (m === 1 ? 'MIL' : `${apocopar(sinCero(m))} MIL`) + (r > 0 ? ' ' + sinCero(r) : '')
  }
  if (n === 100) return 'CIEN'
  const partes: string[] = []
  const c = Math.floor(n / 100)
  const r = n % 100
  if (c > 0) partes.push(CENTENAS[c])
  if (r >= 1 && r <= 29) partes.push(UNIDADES[r])
  else if (r >= 30) partes.push(r % 10 === 0 ? DECENAS[r / 10] : `${DECENAS[Math.floor(r / 10)]} Y ${UNIDADES[r % 10]}`)
  return partes.join(' ')
}

/** "VEINTIUNO MIL" -> "VEINTIÚN MIL", "UNO MIL" -> "UN MIL". */
function apocopar(t: string): string {
  if (t.endsWith('VEINTIUNO')) return t.slice(0, -9) + 'VEINTIÚN'
  if (t.endsWith('UNO')) return t.slice(0, -3) + 'UN'
  return t
}
