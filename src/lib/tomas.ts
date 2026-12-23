/* Reparto de la meta de un hábito en tomas (5 potes de 0,6 litros), para el
   widget de la pantalla de inicio.

   El cálculo del widget vive en Kotlin (TomasLogica.kt), que corre sin la app
   abierta. Aquí solo está lo que necesita el formulario: los valores por
   defecto, que tienen que ser los mismos allí, y el resumen de lo elegido. */
import { formatNumero } from './formato'

export const TOMA_DESDE = '07:00'
export const TOMA_HASTA = '21:00'
const TOMAS_MAXIMO = 99

/** Unidad y cantidad de una toma cuando el hábito no las tiene puestas. */
export function tomaPorDefecto(unidadHabito: string, metaDiaria: number): { unidad: string; cantidad: number } {
  const unidad = unidadHabito.trim().toLowerCase()
  if (['litros', 'litro', 'l'].includes(unidad)) return { unidad: 'pote', cantidad: 0.6 }
  if (['mililitros', 'ml'].includes(unidad)) return { unidad: 'pote', cantidad: 600 }
  return { unidad: 'toma', cantidad: metaDiaria <= 12 ? 1 : metaDiaria / 5 }
}

export function pluralDe(unidad: string): string {
  const ultima = unidad.slice(-1).toLowerCase()
  if (ultima === '' || ultima === 's') return unidad
  if ('aeiouáéíóú'.includes(ultima)) return `${unidad}s`
  if (ultima === 'z') return `${unidad.slice(0, -1)}ces`
  return `${unidad}es`
}

/** Número escrito a mano: acepta coma o punto. null si está vacío o no vale. */
export function parseCantidad(texto: string): number | null {
  const n = Number(texto.trim().replace(',', '.'))
  return texto.trim() !== '' && Number.isFinite(n) && n > 0 ? n : null
}

function minutos(hora: string): number {
  const [h, m] = hora.split(':').map(Number)
  return h * 60 + m
}

export function horarioValido(desde: string, hasta: string): boolean {
  return minutos(hasta) > minutos(desde)
}

/** "5 potes de 0,6 litros, uno cada 2 h 48 min". */
export function describirTomas(
  metaDiaria: number,
  unidadHabito: string,
  unidad: string,
  cantidad: number,
  desde: string,
  hasta: string,
): string {
  const total = Math.min(TOMAS_MAXIMO, Math.max(1, Math.ceil(metaDiaria / cantidad - 1e-6)))
  const nombre = total === 1 ? unidad : pluralDe(unidad)
  const cada = Math.round((minutos(hasta) - minutos(desde)) / total)
  const h = Math.floor(cada / 60)
  const m = cada % 60
  const tiempo = [h > 0 ? `${h} h` : '', m > 0 ? `${m} min` : ''].filter(Boolean).join(' ')
  const articulo = unidad.endsWith('a') ? 'una' : 'uno'
  return `${total} ${nombre} de ${formatNumero(cantidad)} ${unidadHabito}, ${articulo} cada ${tiempo}`
}
