import { describe, expect, it } from 'vitest'

import { describirTomas, horarioValido, parseCantidad, pluralDe, tomaPorDefecto } from '../tomas'

describe('tomas', () => {
  // Los mismos casos que TomasLogicaTest.kt: los valores por defecto están en
  // los dos lados y tienen que coincidir.
  it('usa potes de 600 ml para líquidos', () => {
    expect(tomaPorDefecto('litros', 3)).toEqual({ unidad: 'pote', cantidad: 0.6 })
    expect(tomaPorDefecto('ml', 3000)).toEqual({ unidad: 'pote', cantidad: 600 })
    expect(tomaPorDefecto('veces', 1)).toEqual({ unidad: 'toma', cantidad: 1 })
    expect(tomaPorDefecto('minutos', 30)).toEqual({ unidad: 'toma', cantidad: 6 })
  })

  it('describe el reparto', () => {
    expect(describirTomas(3, 'litros', 'pote', 0.6, '07:00', '21:00')).toBe(
      '5 potes de 0,6 litros, uno cada 2 h 48 min',
    )
    expect(describirTomas(2, 'litros', 'botella', 0.5, '08:00', '20:00')).toBe(
      '4 botellas de 0,5 litros, una cada 3 h',
    )
  })

  it('acepta coma o punto y rechaza lo que no vale', () => {
    expect(parseCantidad('0,6')).toBe(0.6)
    expect(parseCantidad(' 0.25 ')).toBe(0.25)
    expect(parseCantidad('')).toBeNull()
    expect(parseCantidad('0')).toBeNull()
    expect(parseCantidad('abc')).toBeNull()
  })

  it('plurales y horario', () => {
    expect(['pote', 'vez', 'botella', 'potes'].map(pluralDe)).toEqual(['potes', 'veces', 'botellas', 'potes'])
    expect(horarioValido('07:00', '21:00')).toBe(true)
    expect(horarioValido('21:00', '07:00')).toBe(false)
  })
})
